package com.xuanji.qqbot;

import com.xuanji.qqbot.api.GatewayApi;
import com.xuanji.qqbot.api.GroupAdminApi;
import com.xuanji.qqbot.api.MediaApi;
import com.xuanji.qqbot.api.MediaLibraryApi;
import com.xuanji.qqbot.api.JoinApprovalStrategyApi;
import com.xuanji.qqbot.api.MenuPanelApi;
import com.xuanji.qqbot.api.MessageApi;
import com.xuanji.qqbot.api.UserApi;
import com.xuanji.qqbot.exception.ApiException;
import com.xuanji.qqbot.exception.ErrorCodes;
import com.xuanji.qqbot.log.LogDomain;
import com.xuanji.qqbot.log.SdkLog;
import com.xuanji.qqbot.model.user.UserInfo;
import com.xuanji.qqbot.throttle.ProactiveThrottle;
import com.xuanji.qqbot.model.message.*;
import com.xuanji.qqbot.event.Events;
import com.xuanji.qqbot.event.Intents;
import com.xuanji.qqbot.http.ApiCall;
import com.xuanji.qqbot.http.TokenSource;
import com.xuanji.qqbot.http.Transport;
import com.xuanji.qqbot.event.Event;
import com.xuanji.qqbot.model.media.FileInfo;
import com.xuanji.qqbot.model.media.FileType;
import com.xuanji.qqbot.model.media.Scope;
import com.xuanji.qqbot.ws.GatewaySupervisor;
import com.xuanji.qqbot.ws.ConnectListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.Executor;

/**
 * QQ 机器人「动作」门面：只封装对官方 OpenAPI 的行为调用。
 * <p>
 * <b>业务能力（动作）</b>：
 * <ul>
 *   <li>机器人信息：{@link #getBotInfo()}</li>
 *   <li>主动消息：{@code proactiveMsgGroup / proactiveMsgC2c ...}</li>
 *   <li>被动回复：{@code reply / replyMarkdown / replyMedia ...}</li>
 *   <li>富媒体：{@code upload* / sendMedia}</li>
 *   <li>群管理：{@link #group()} — 成员/禁言/黑名单/入群审批/群信息等</li>
 * </ul>
 * <p>
 * <b>以下不是业务能力，而是基础设施（由框架/启动器使用，业务一般不直接碰）</b>：
 * <ul>
 *   <li>构建与生命周期：{@code builder()} / {@link #close()} — 创建与释放客户端</li>
 *   <li>{@link #events()} — 事件总线，供监听注册</li>
 *   <li>{@link #connectGateway(long)} — 建立 WebSocket 收事件；业务在监听里再调动作方法</li>
 * </ul>
 * 实现 {@link AutoCloseable}。
 */
public class Bot implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(Bot.class);

    private final QqBotOptions options;
    private final Transport transport;
    /** 富媒体专用通道：与主通道共享 HttpClient，仅请求超时不同 */
    private final Transport mediaTransport;
    private final boolean ownsTransport;
    private final TokenSource tokenSource;
    private final ApiCall apiCall;
    private final MessageApi messageApi;
    /** 频道域 API（guild / channel） */
    private final com.xuanji.qqbot.api.ChannelApi channelApi;
    private final MediaApi mediaApi;
    private final GroupAdminApi groupAdminApi;
    private final MenuPanelApi menuPanelApi;
    private final JoinApprovalStrategyApi joinApprovalApi;
    private final com.xuanji.qqbot.api.InteractionApi interactionApi;
    private final GatewayApi gatewayApi;
    private final UserApi userApi;
    private final MediaLibraryApi mediaLibraryApi;
    private final ProactiveThrottle proactiveThrottle = new ProactiveThrottle();
    private final Events events;
    /** 运行时事件订阅开关（本地过滤 + intents 记录） */
    private final com.xuanji.qqbot.event.Subscriptions subscriptions;
    /** 平台侧机器人昵称：连接后由 /users/@me 获取 */
    private volatile String platformName;
    /** 机器人自身 id（懒加载缓存，见 {@link #botId()}） */
    private volatile String botId;
    /** 惰性创建的异步门面 */
    private volatile AsyncBot async;
    /** 异步池大小（由 Builder 注入） */
    private int asyncPoolSize = 8;
    private final Executor ownedExecutor;
    private final MsgSeqAllocator seqAllocator = new MsgSeqAllocator();
    /** 被动回复路由（按事件所属域分流） */
    private final com.xuanji.qqbot.reply.ReplyRouter replyRouter;
    /** 连接内核：网关接入 / 状态 / 关闭 */
    private final com.xuanji.qqbot.runtime.BotRuntime runtime;
    /** 领域能力门面（推荐新代码使用，Bot 上的方法保留兼容） */
    private final com.xuanji.qqbot.facade.Messaging messaging;
    private final com.xuanji.qqbot.facade.MediaActions mediaActions;
    private final com.xuanji.qqbot.facade.GroupActions groupActions;
    private final com.xuanji.qqbot.facade.ChannelActions channelActions;
    private final com.xuanji.qqbot.facade.MenuActions menuActions;
    private final com.xuanji.qqbot.facade.ConnectionActions connectionActions;
    /** Bot 级日志配置（成功开关/慢阈值/raw 截断/sink） */
    private final com.xuanji.qqbot.log.LogConfig logConfig;

    protected Bot(QqBotOptions options, Transport transport, boolean ownsTransport, Executor ownedExecutor) {
        this(options, transport, ownsTransport, ownedExecutor, null);
    }

    protected Bot(QqBotOptions options, Transport transport, boolean ownsTransport, Executor ownedExecutor,
                  com.xuanji.qqbot.log.LogConfig logConfig) {
        this.options = options;
        this.ownsTransport = ownsTransport;
        this.ownedExecutor = ownedExecutor;
        this.logConfig = logConfig;
        MediaSpec mediaSpec = options.media() == null ? MediaSpec.defaults() : options.media();
        if (ownsTransport) {
            // 主通道与媒体通道共享同一个 HttpClient（连接池/selector 线程），
            // 只给媒体通道换请求超时，避免每个 Bot 创建两个 client 且媒体通道从不关闭。
            java.net.http.HttpClient shared = java.net.http.HttpClient.newBuilder()
                    .connectTimeout(options.connectTimeout())
                    .version(java.net.http.HttpClient.Version.HTTP_1_1)
                    .followRedirects(java.net.http.HttpClient.Redirect.NORMAL)
                    .build();
            this.transport = new Transport.JdkTransport(shared, options.requestTimeout(), true);
            this.mediaTransport = new Transport.JdkTransport(shared, mediaSpec.requestTimeout(), false);
        } else {
            // 调用方注入自定义 transport（如测试替身）时，媒体通道复用它，保证可测性。
            this.transport = transport;
            this.mediaTransport = transport;
        }
        this.tokenSource = new TokenSource(this.transport, options, this.logConfig);
        this.subscriptions = new com.xuanji.qqbot.event.Subscriptions();
        this.events = new Events(options.eventExecutor(), subscriptions, this.logConfig);
        this.apiCall = new ApiCall(this.transport, options.baseUri(), tokenSource::accessToken,
                events::botTag, events::logRawPayload, tokenSource::invalidate, this.logConfig);
        // 富媒体上传走独立 transport：超时可单独配置（默认 60s/60s）。
        ApiCall mediaCall = new ApiCall(this.mediaTransport, options.baseUri(), tokenSource::accessToken,
                events::botTag, events::logRawPayload, tokenSource::invalidate, this.logConfig);
        this.messageApi = new MessageApi(apiCall);
        this.channelApi = new com.xuanji.qqbot.api.ChannelApi(apiCall);
        this.mediaApi = new MediaApi(mediaCall, mediaSpec, events::botTag, this.logConfig);
        this.mediaLibraryApi = new MediaLibraryApi(mediaCall, mediaSpec.connectTimeout(),
                mediaSpec.requestTimeout(), events::botTag, this.logConfig);
        this.userApi = new UserApi(apiCall);
        this.groupAdminApi = new GroupAdminApi(apiCall);
        this.menuPanelApi = new MenuPanelApi(apiCall);
        this.joinApprovalApi = new JoinApprovalStrategyApi(apiCall);
        this.interactionApi = new com.xuanji.qqbot.api.InteractionApi(apiCall);
        this.gatewayApi = new GatewayApi(apiCall);
        this.replyRouter = new com.xuanji.qqbot.reply.ReplyRouter(messageApi, channelApi, seqAllocator);
        this.runtime = new com.xuanji.qqbot.runtime.BotRuntime(options, gatewayApi, tokenSource, events,
                this.logConfig);
        this.messaging = new com.xuanji.qqbot.facade.Messaging(this);
        this.mediaActions = new com.xuanji.qqbot.facade.MediaActions(this);
        this.groupActions = new com.xuanji.qqbot.facade.GroupActions(this);
        this.channelActions = new com.xuanji.qqbot.facade.ChannelActions(this);
        this.menuActions = new com.xuanji.qqbot.facade.MenuActions(this);
        this.connectionActions = new com.xuanji.qqbot.facade.ConnectionActions(this);
    }

    /**
     * @return 构建器
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * @param options 配置
     * @return Bot 实例
     */
    public static Bot create(QqBotOptions options) {
        return builder().options(options).build();
    }

    // ==================== 动作 API ====================
    //
    // 官方发送群/单聊消息关键字段：
    //   msg_id    被动：事件 d.id（群 60 分钟 / 5 次；开发者为群主或管理员时 50 次；
    //             单聊 60 分钟 / 4 次）。群消息的 msg_id 也可用于发单聊消息，私聊回复该发送者
    //   event_id  被动：事件最外层 id；与 msg_id 二选一
    //             支持：INTERACTION_CREATE / GROUP_ADD_ROBOT / GROUP_MSG_RECEIVE 等
    //   msg_seq   与 msg_id 联用，默认 1；同 msg_id+msg_seq 重复会失败
    //   message_reference  引用回复（展示为引用气泡，≠ msg_id 被动）
    //   media     富媒体 file_info
    // 主动 = 不带 msg_id/event_id；被动 = 必须带其一（msg 消息建议再带 msg_seq）

    /**
     * 获取机器人自身信息（GET /users/@me）。
     *
     * @return 机器人资料
     */
    public GatewayApi.BotProfile getBotInfo() {
        return gatewayApi.me();
    }

    /**
     * 获取用户基本信息（GET /v2/users/{user_openid}/info，10 QPS）。
     * <p>
     * 返回昵称、头像、union_openid 与「是否允许主动推送」。要求该用户与机器人是好友关系，
     * 否则抛 {@link ApiException}，errCode={@link ErrorCodes#NO_FRIEND_RELATION}。
     *
     * @param userOpenid 用户 OpenID
     * @return 用户信息
     */
    public UserInfo getUserInfo(String userOpenid) {
        return userApi.getUserInfo(userOpenid);
    }

    /**
     * 生成机器人分享链接（POST /v2/generate_url_link）。
     *
     * @return 分享链接
     */
    public MenuPanelApi.ShareUrlLink generateShareUrl() {
        return menuPanelApi.generateShareUrl();
    }

    /**
     * 生成带 callback_data 的分享链接（最长 32 字符）。
     *
     * @param callbackData 添加机器人时透传的自定义数据
     * @return 分享链接
     */
    public MenuPanelApi.ShareUrlLink generateShareUrl(String callbackData) {
        return menuPanelApi.generateShareUrl(callbackData);
    }

    /**
     * 自定义菜单 / 指令面板 API。
     *
     * @return 菜单与面板
     */
    public MenuPanelApi menuPanel() {
        return menuPanelApi;
    }

    /**
     * 被动回复事件（推荐）：自动填 msg_id 或 event_id，并自动分配 msg_seq。
     * <ul>
     *   <li>消息事件（群@ / 全量 / 单聊）：自动写 msg_id + 自增 msg_seq</li>
     *   <li>进群等：自动写 event_id</li>
     * </ul>
     *
     * @param event   触发本次业务的事件
     * @param content 回复文本
     * @return 发送结果
     */
    public MessageIdResult reply(Event event, String content) {
        return reply(event, PostMessage.text(content));
    }

    /**
     * 被动回复任意消息体，自动补齐被动字段。
     *
     * @param event 事件
     * @param body  消息体
     * @return 发送结果
     */
    public MessageIdResult reply(Event event, PostMessage body) {
        return replyRouter.reply(event, com.xuanji.qqbot.model.message.OutgoingMessage.of(body));
    }

    /**
     * 被动回复统一消息体（同一入口覆盖群聊 / 单聊 / 频道 / 频道私信）。
     *
     * @param event 事件
     * @param msg   统一消息体
     * @return 发送结果
     */
    public MessageIdResult reply(Event event, com.xuanji.qqbot.model.message.OutgoingMessage msg) {
        return replyRouter.reply(event, msg);
    }

    /**
     * 被动回复富媒体，自动 msg_id/event_id + msg_seq。
     *
     * @param event    事件
     * @param fileInfo 上传返回的 file_info
     * @return 发送结果
     */
    public MessageIdResult replyMedia(Event event, String fileInfo) {
        return reply(event, PostMessage.media(fileInfo));
    }

    /**
     * 被动回复 Markdown（原生语法）。
     *
     * @param event 事件
     * @param markdown Markdown 全文
     * @return 发送结果
     */
    public MessageIdResult replyMarkdown(Event event, String markdown) {
        return reply(event, PostMessage.markdown(markdown));
    }

    /**
     * 被动回复 Markdown + 内嵌键盘（≤5×5）。
     *
     * @param event 事件
     * @param markdown Markdown
     * @param keyboard 键盘
     * @return 发送结果
     */
    public MessageIdResult replyMarkdown(Event event, String markdown, com.xuanji.qqbot.model.keyboard.Keyboard keyboard) {
        return reply(event, PostMessage.markdownWithKeyboard(markdown, keyboard));
    }

    /**
     * 被动回复 Ark 卡片（msg_type=3）。
     *
     * @param event 事件
     * @param ark ArkMsg
     * @return 发送结果
     */
    public MessageIdResult replyArk(Event event, com.xuanji.qqbot.model.message.ArkMsg ark) {
        return reply(event, PostMessage.ark(ark));
    }

    /**
     * 被动回复图文卡片（msg_type=8）。
     *
     * @param event 事件
     * @param card ImageTextCard
     * @return 发送结果
     */
    public MessageIdResult replyCard(Event event, com.xuanji.qqbot.model.message.ImageTextCard card) {
        return reply(event, PostMessage.card(card));
    }

    /**
     * 被动回复频道 Embed（仅频道与频道私信支持，单聊/群聊不支持 Embed）。
     * <p>
     * 走通道：普通子频道 {@code POST /channels/{cid}/messages}，频道私信 {@code POST /dms/{gid}/messages}，
     * 自动带上被动回复所需的 {@code msg_id}。
     *
     * @param event 频道事件
     * @param embed Embed 内容
     * @return 发送结果
     */
    public MessageIdResult replyEmbed(Event event, com.xuanji.qqbot.model.channel.Embed embed) {
        Objects.requireNonNull(event, "event");
        Objects.requireNonNull(embed, "embed");
        return replyRouter.reply(event, com.xuanji.qqbot.model.message.OutgoingMessage.embed(embed));
    }

    /**
     * 主动发频道 Embed（无 msg_id）。
     *
     * @param channelId 子频道 ID
     * @param embed     Embed 内容
     * @return 发送结果
     */
    public MessageIdResult sendChannelEmbed(String channelId, com.xuanji.qqbot.model.channel.Embed embed) {
        var sent = channelApi.sendEmbed(channelId, embed, null);
        return new MessageIdResult(sent == null ? null : sent.id(), null, null);
    }

    // ---- 主动消息（无 msg_id / event_id，内容类型与被动一致）----

    /**
     * 主动发群文本。
     *
     * @param groupOpenid 群 OpenID
     * @param content 文本
     * @return 发送结果
     */
    public MessageIdResult proactiveMsgGroup(String groupOpenid, String content) {
        return messageApi.postGroup(groupOpenid, PostMessage.text(content));
    }

    /**
     * 主动发群 Markdown（可选键盘）。
     *
     * @param groupOpenid 群
     * @param markdown Markdown
     * @return 发送结果
     */
    public MessageIdResult proactiveMsgGroupMarkdown(String groupOpenid, String markdown) {
        return messageApi.postGroup(groupOpenid, PostMessage.markdown(markdown));
    }

    /**
     * 主动发群 Markdown + 内嵌键盘（≤5×5）。
     *
     * @param groupOpenid 群
     * @param markdown Markdown
     * @param keyboard 键盘
     * @return 发送结果
     */
    public MessageIdResult proactiveMsgGroupMarkdown(String groupOpenid, String markdown,
                                                     com.xuanji.qqbot.model.keyboard.Keyboard keyboard) {
        return messageApi.postGroup(groupOpenid, PostMessage.markdownWithKeyboard(markdown, keyboard));
    }

    /**
     * 主动发群 Ark 卡片（msg_type=3）。
     *
     * @param groupOpenid 群
     * @param ark ArkMsg
     * @return 发送结果
     */
    public MessageIdResult proactiveMsgGroupArk(String groupOpenid, com.xuanji.qqbot.model.message.ArkMsg ark) {
        return messageApi.postGroup(groupOpenid, PostMessage.ark(ark));
    }

    /**
     * 主动发群图文卡片（msg_type=8）。
     *
     * @param groupOpenid 群
     * @param card ImageTextCard
     * @return 发送结果
     */
    public MessageIdResult proactiveMsgGroupCard(String groupOpenid, com.xuanji.qqbot.model.message.ImageTextCard card) {
        return messageApi.postGroup(groupOpenid, PostMessage.card(card));
    }

    /**
     * 主动发群富媒体。
     *
     * @param groupOpenid 群
     * @param fileInfo file_info
     * @return 发送结果
     */
    public MessageIdResult proactiveMsgGroupMedia(String groupOpenid, String fileInfo) {
        return messageApi.postGroup(groupOpenid, PostMessage.media(fileInfo));
    }

    /**
     * 主动发单聊文本。
     *
     * @param userOpenid 用户
     * @param content 文本
     * @return 发送结果
     */
    public MessageIdResult proactiveMsgC2c(String userOpenid, String content) {
        return messageApi.postC2c(userOpenid, PostMessage.text(content));
    }

    /**
     * 主动发单聊 Markdown。
     *
     * @param userOpenid 用户
     * @param markdown Markdown
     * @return 发送结果
     */
    public MessageIdResult proactiveMsgC2cMarkdown(String userOpenid, String markdown) {
        return messageApi.postC2c(userOpenid, PostMessage.markdown(markdown));
    }

    /**
     * 主动发单聊 Markdown + 键盘。
     *
     * @param userOpenid 用户
     * @param markdown Markdown
     * @param keyboard 键盘
     * @return 发送结果
     */
    public MessageIdResult proactiveMsgC2cMarkdown(String userOpenid, String markdown,
                                                   com.xuanji.qqbot.model.keyboard.Keyboard keyboard) {
        return messageApi.postC2c(userOpenid, PostMessage.markdownWithKeyboard(markdown, keyboard));
    }

    /**
     * 主动发单聊 Ark。
     *
     * @param userOpenid 用户
     * @param ark ArkMsg
     * @return 发送结果
     */
    public MessageIdResult proactiveMsgC2cArk(String userOpenid, com.xuanji.qqbot.model.message.ArkMsg ark) {
        return messageApi.postC2c(userOpenid, PostMessage.ark(ark));
    }

    /**
     * 主动发单聊图文卡片。
     *
     * @param userOpenid 用户
     * @param card ImageTextCard
     * @return 发送结果
     */
    public MessageIdResult proactiveMsgC2cCard(String userOpenid, com.xuanji.qqbot.model.message.ImageTextCard card) {
        return messageApi.postC2c(userOpenid, PostMessage.card(card));
    }

    /**
     * 主动发单聊富媒体。
     *
     * @param userOpenid 用户
     * @param fileInfo file_info
     * @return 发送结果
     */
    public MessageIdResult proactiveMsgC2cMedia(String userOpenid, String fileInfo) {
        return messageApi.postC2c(userOpenid, PostMessage.media(fileInfo));
    }

    /**
     * 主动发送任意消息体到群/单聊。
     *
     * @param scope GROUP 或 C2C
     * @param openid 对方 OpenID
     * @param body 消息体（不带被动字段）
     * @return 发送结果
     */
    public MessageIdResult proactiveMsg(Scope scope, String openid, PostMessage body) {
        return scope == Scope.GROUP
                ? messageApi.postGroup(openid, body)
                : messageApi.postC2c(openid, body);
    }

    /**
     * 主动发送单聊互动召回文本（is_wakeup=true）。
     *
     * @param userOpenid 用户
     * @param content 文本
     * @return 发送结果
     */
    public MessageIdResult wakeupMsgC2c(String userOpenid, String content) {
        return messageApi.postC2c(userOpenid, PostMessage.wakeupText(content));
    }

    /**
     * 主动发单聊 Markdown 召回（is_wakeup=true）。
     *
     * @param userOpenid 用户
     * @param markdown Markdown
     * @return 发送结果
     */
    public MessageIdResult wakeupMsgC2cMarkdown(String userOpenid, String markdown) {
        return messageApi.postC2c(userOpenid, new PostMessage(
                MsgType.MARKDOWN.code(), null, com.xuanji.qqbot.model.message.Markdown.of(markdown),
                null, null, null, null, null, null, Boolean.TRUE, null, null, null));
    }

    /**
     * 主动发单聊「正在输入」（msg_type=6，最长 60s）。
     *
     * @param userOpenid 用户
     * @param seconds 1-60
     * @return 发送结果
     */
    public MessageIdResult typingC2c(String userOpenid, int seconds) {
        int sec = Math.max(1, Math.min(seconds, 60));
        PostMessage body = new PostMessage(
                MsgType.INPUT_NOTIFY.code(),
                null, null, null, null, null, null, null, null, null,
                InputNotify.typing(sec), null, null);
        return messageApi.postC2c(userOpenid, body);
    }

    // ---- 流式单聊 ----

    /**
     * 流式单聊：首片（index=0，生成中）。
     *
     * @param userOpenid 用户 OpenID
     * @param msgId      被回复消息 id
     * @param content    Markdown 正文
     * @return 含 stream_msg_id 的结果
     */
    public StreamMessageResult streamC2cFirst(String userOpenid, String msgId, String content) {
        return messageApi.postC2cStream(userOpenid,
                StreamMessage.first(content, StreamMessage.CONTENT_MARKDOWN, msgId, 1));
    }

    /**
     * 流式单聊：续片（追加正文）。
     *
     * @param userOpenid  用户 OpenID
     * @param streamMsgId 首片返回的 id
     * @param index       分片序号，从 1 起递增
     * @param content     本片内容
     * @param msgId       被回复消息 id
     * @return 结果
     */
    public StreamMessageResult streamC2cAppend(String userOpenid, String streamMsgId,
                                               int index, String content, String msgId) {
        return messageApi.postC2cStream(userOpenid,
                StreamMessage.append(streamMsgId, index, content, StreamMessage.CONTENT_MARKDOWN, msgId, 1));
    }

    /**
     * 流式单聊：结束片（input_state=10）。
     *
     * @param userOpenid  用户 OpenID
     * @param streamMsgId 流式消息 id
     * @param index       分片序号
     * @param content     最终正文（replace 模式通常为全量）
     * @param msgId       被回复消息 id
     * @return 结果
     */
    public StreamMessageResult streamC2cFinish(String userOpenid, String streamMsgId,
                                               int index, String content, String msgId) {
        return messageApi.postC2cStream(userOpenid,
                StreamMessage.finish(streamMsgId, index, content, StreamMessage.CONTENT_MARKDOWN, msgId, 1));
    }

    /**
     * 流式发送整段文本：自动拆首片+续片+结束（每片约 limit 字符）。
     *
     * @param userOpenid 用户 OpenID
     * @param msgId      被回复消息 id
     * @param markdown   完整 Markdown
     * @return 结束片结果
     */
    public StreamMessageResult streamC2cText(String userOpenid, String msgId, String markdown) {
        if (markdown == null || markdown.isEmpty()) {
            return streamC2cFinish(userOpenid, null, 0, "", msgId);
        }
        final int chunk = 800;
        StreamMessageResult first = streamC2cFirst(userOpenid, msgId, markdown.substring(0, Math.min(chunk, markdown.length())));
        String streamId = first == null ? null : first.id();
        int idx = 1;
        for (int i = chunk; i < markdown.length(); i += chunk) {
            int to = Math.min(markdown.length(), i + chunk);
            boolean last = to >= markdown.length();
            if (last) {
                return streamC2cFinish(userOpenid, streamId, idx, markdown.substring(i, to), msgId);
            }
            streamC2cAppend(userOpenid, streamId, idx, markdown.substring(i, to), msgId);
            idx++;
        }
        return streamC2cFinish(userOpenid, streamId, idx, "", msgId);
    }

    /**
     * 入群自动审批策略 API。
     *
     * @return 策略接口
     */
    public JoinApprovalStrategyApi joinApproval() {
        return joinApprovalApi;
    }

    /**
     * 互动事件响应（type=11/12 必须调用，否则客户端一直 loading）。
     * <p>
     * <b>响应超时：指令回调类场景为 3 秒</b>，请在收到事件后立即响应；
     * 同一 interaction_id 只能回应一次。
     *
     * @param interactionId 互动 id（事件 d.id，不带事件名前缀）
     * @param code 0=成功 1=失败 2=频繁 3=重复 4=无权限 5=仅管理员
     */
    public void respondInteraction(String interactionId, int code) {
        long start = System.nanoTime();
        try {
            interactionApi.respond(interactionId, code);
            SdkLog.of(log, LogDomain.ACT, events.botTag(), logConfig)
                    .field("interaction_id", interactionId)
                    .field("code", code)
                    .cost((System.nanoTime() - start) / 1_000_000L)
                    .success("响应互动");
        } catch (ApiException e) {
            SdkLog.of(log, LogDomain.ACT, events.botTag(), logConfig)
                    .field("interaction_id", interactionId)
                    .errCode(e.errCode(), e.detail(), e.hint())
                    .cost((System.nanoTime() - start) / 1_000_000L)
                    .failed("响应互动");
            throw e;
        }
    }

    /**
     * 以成功码响应互动事件（3 秒超时，尽快调用）。
     *
     * @param interactionId 互动 id
     */
    public void respondInteractionSuccess(String interactionId) {
        interactionApi.respondSuccess(interactionId);
    }

    /**
     * 以事件对象响应（取 d.id，3 秒超时，尽快调用）。
     *
     * @param event INTERACTION_CREATE 事件
     */
    public void respondInteractionSuccess(com.xuanji.qqbot.event.InteractionCreate event) {
        interactionApi.respondSuccess(event.id());
    }

    // ---- 被动：按 msg_id（用户消息回复）----
    // msg_id 取事件 d.id；msg_seq 同一原消息多次回复时递增

    /**
     * 被动回群文本（msg_id + msg_seq）。
     *
     * @param groupOpenid 群 OpenID
     * @param msgId       事件中的消息 id（d.id）
     * @param content     文本
     * @param msgSeq      序号；不填业务可传 1；同 id 再回需 2、3…
     * @return 发送结果
     */
    public MessageIdResult passiveMsgGroup(String groupOpenid, String msgId, String content, int msgSeq) {
        return messageApi.postGroup(groupOpenid, PostMessage.text(content).reply(msgId, msgSeq));
    }

    /**
     * 被动回群 Markdown（msg_id + msg_seq）。
     *
     * @param groupOpenid 群
     * @param msgId 消息 id
     * @param markdown Markdown
     * @param msgSeq 序号
     * @return 发送结果
     */
    public MessageIdResult passiveMsgGroupMarkdown(String groupOpenid, String msgId, String markdown, int msgSeq) {
        return messageApi.postGroup(groupOpenid, PostMessage.markdown(markdown).reply(msgId, msgSeq));
    }

    /**
     * 被动回群 Markdown + 键盘。
     *
     * @param groupOpenid 群
     * @param msgId 消息 id
     * @param markdown Markdown
     * @param keyboard 键盘
     * @param msgSeq 序号
     * @return 发送结果
     */
    public MessageIdResult passiveMsgGroupMarkdown(String groupOpenid, String msgId, String markdown,
                                                   com.xuanji.qqbot.model.keyboard.Keyboard keyboard, int msgSeq) {
        return messageApi.postGroup(groupOpenid,
                PostMessage.markdownWithKeyboard(markdown, keyboard).reply(msgId, msgSeq));
    }

    /**
     * 被动回群 Ark。
     *
     * @param groupOpenid 群
     * @param msgId 消息 id
     * @param ark ArkMsg
     * @param msgSeq 序号
     * @return 发送结果
     */
    public MessageIdResult passiveMsgGroupArk(String groupOpenid, String msgId,
                                              com.xuanji.qqbot.model.message.ArkMsg ark, int msgSeq) {
        return messageApi.postGroup(groupOpenid, PostMessage.ark(ark).reply(msgId, msgSeq));
    }

    /**
     * 被动回群图文卡片。
     *
     * @param groupOpenid 群
     * @param msgId 消息 id
     * @param card ImageTextCard
     * @param msgSeq 序号
     * @return 发送结果
     */
    public MessageIdResult passiveMsgGroupCard(String groupOpenid, String msgId,
                                               com.xuanji.qqbot.model.message.ImageTextCard card, int msgSeq) {
        return messageApi.postGroup(groupOpenid, PostMessage.card(card).reply(msgId, msgSeq));
    }

    /**
     * 被动回单聊文本（msg_id + msg_seq）。
     *
     * @param userOpenid 用户
     * @param msgId 消息 id
     * @param content 文本
     * @param msgSeq 序号
     * @return 发送结果
     */
    public MessageIdResult passiveMsgC2c(String userOpenid, String msgId, String content, int msgSeq) {
        return messageApi.postC2c(userOpenid, PostMessage.text(content).reply(msgId, msgSeq));
    }

    /**
     * 被动回单聊 Markdown（msg_id + msg_seq）。
     *
     * @param userOpenid 用户
     * @param msgId 消息 id
     * @param markdown Markdown
     * @param msgSeq 序号
     * @return 发送结果
     */
    public MessageIdResult passiveMsgC2cMarkdown(String userOpenid, String msgId, String markdown, int msgSeq) {
        return messageApi.postC2c(userOpenid, PostMessage.markdown(markdown).reply(msgId, msgSeq));
    }

    /**
     * 被动回单聊 Markdown + 键盘。
     *
     * @param userOpenid 用户
     * @param msgId 消息 id
     * @param markdown Markdown
     * @param keyboard 键盘
     * @param msgSeq 序号
     * @return 发送结果
     */
    public MessageIdResult passiveMsgC2cMarkdown(String userOpenid, String msgId, String markdown,
                                                 com.xuanji.qqbot.model.keyboard.Keyboard keyboard, int msgSeq) {
        return messageApi.postC2c(userOpenid,
                PostMessage.markdownWithKeyboard(markdown, keyboard).reply(msgId, msgSeq));
    }

    /**
     * 被动回单聊 Ark。
     *
     * @param userOpenid 用户
     * @param msgId 消息 id
     * @param ark ArkMsg
     * @param msgSeq 序号
     * @return 发送结果
     */
    public MessageIdResult passiveMsgC2cArk(String userOpenid, String msgId,
                                            com.xuanji.qqbot.model.message.ArkMsg ark, int msgSeq) {
        return messageApi.postC2c(userOpenid, PostMessage.ark(ark).reply(msgId, msgSeq));
    }

    /**
     * 被动回单聊图文卡片。
     *
     * @param userOpenid 用户
     * @param msgId 消息 id
     * @param card ImageTextCard
     * @param msgSeq 序号
     * @return 发送结果
     */
    public MessageIdResult passiveMsgC2cCard(String userOpenid, String msgId,
                                             com.xuanji.qqbot.model.message.ImageTextCard card, int msgSeq) {
        return messageApi.postC2c(userOpenid, PostMessage.card(card).reply(msgId, msgSeq));
    }

    /**
     * 被动发送任意消息体到群（需已带 msg_id/event_id）。
     *
     * @param groupOpenid 群
     * @param body 消息体
     * @return 发送结果
     */
    public MessageIdResult passiveMsgGroup(String groupOpenid, PostMessage body) {
        return messageApi.postGroup(groupOpenid, body);
    }

    /**
     * 被动发送任意消息体到单聊。
     *
     * @param userOpenid 用户
     * @param body 消息体
     * @return 发送结果
     */
    public MessageIdResult passiveMsgC2c(String userOpenid, PostMessage body) {
        return messageApi.postC2c(userOpenid, body);
    }

    // ---- 被动：群消息私聊回复（2026-11-17 新增能力）----
    //
    // 群消息的 msg_id 可直接用于 POST /v2/users/{user_openid}/messages，私聊回复该群消息发送者。
    // 前提：该用户与机器人为好友；有效时间按群消息（60 分钟）；
    // 注意：回复次数与群内回复共用同一个 msg_id 的上限（5 次，群主或管理员 50 次）。
    // 走的是被动额度，不占主动消息配额，适合「群里不便刷屏 → 引导私聊继续」的场景。

    /**
     * 用群消息的 msg_id 私聊回复该群消息的发送者。
     *
     * @param userOpenid 发送者的 user_openid（须与机器人是好友）
     * @param groupMsgId 群消息事件的 d.id
     * @param content    文本
     * @return 发送结果
     */
    public MessageIdResult replyC2cToGroupSender(String userOpenid, String groupMsgId, String content) {
        return replyC2cToGroupSender(userOpenid, groupMsgId, PostMessage.text(content));
    }

    /**
     * 用群消息的 msg_id 私聊回复该群消息的发送者（自定义消息体）。
     *
     * @param userOpenid 发送者的 user_openid（须与机器人是好友）
     * @param groupMsgId 群消息事件的 d.id
     * @param body       消息体（自动补 msg_id + msg_seq）
     * @return 发送结果
     */
    public MessageIdResult replyC2cToGroupSender(String userOpenid, String groupMsgId, PostMessage body) {
        if (userOpenid == null || userOpenid.isBlank()) {
            throw new IllegalArgumentException("userOpenid 不能为空");
        }
        if (groupMsgId == null || groupMsgId.isBlank()) {
            throw new IllegalArgumentException("groupMsgId 不能为空");
        }
        Objects.requireNonNull(body, "body");
        return messageApi.postC2c(userOpenid, body.reply(groupMsgId, seqAllocator.next(groupMsgId)));
    }

    // ---- 被动：按 event_id（系统事件回复；与 msg_id 二选一）----
    // 官方支持 event_id 的事件含：INTERACTION_CREATE、GROUP_ADD_ROBOT、GROUP_MSG_RECEIVE 等
    // event_id 取自事件信封最外层 id（Events 解析出的 eventId()）

    /**
     * 被动回群文本（event_id）。用于 GROUP_ADD_ROBOT 等仅有信封 id 的事件。
     *
     * @param groupOpenid 群 OpenID
     * @param eventId     事件信封 id（event.eventId()）
     * @param content     文本
     * @return 发送结果
     */
    public MessageIdResult passiveMsgGroupByEvent(String groupOpenid, String eventId, String content) {
        return messageApi.postGroup(groupOpenid, PostMessage.text(content).replyByEvent(eventId));
    }

    /**
     * 被动回单聊文本（event_id）。
     *
     * @param userOpenid 用户 OpenID
     * @param eventId    事件信封 id
     * @param content    文本
     * @return 发送结果
     */
    public MessageIdResult passiveMsgC2cByEvent(String userOpenid, String eventId, String content) {
        return messageApi.postC2c(userOpenid, PostMessage.text(content).replyByEvent(eventId));
    }

    /**
     * 按事件对象被动回群：有 id 用 msg_id+seq，否则用 event_id。
     *
     * @param groupOpenid 群 OpenID
     * @param msgId       消息 id，可 null
     * @param eventId     事件信封 id，可 null
     * @param content     文本
     * @param msgSeq      msg_id 模式下的序号
     * @return 发送结果
     */
    public MessageIdResult passiveMsgGroupAuto(String groupOpenid, String msgId, String eventId,
                                               String content, int msgSeq) {
        PostMessage body = PostMessage.text(content);
        if (msgId != null && !msgId.isBlank()) {
            body = body.reply(msgId, msgSeq);
        } else if (eventId != null && !eventId.isBlank()) {
            body = body.replyByEvent(eventId);
        }
        return messageApi.postGroup(groupOpenid, body);
    }

    // ---- 组合：引用 / 富媒体 ----

    /**
     * 被动回群并「引用」某条消息（message_reference，展示为引用气泡）。
     * <p>
     * reference 的 message_id：他人消息用 message_scene.ext 中 msg_idx；
     * 机器人自己的消息用响应 ext_info.ref_idx。
     * 注意：引用 ≠ msg_id 被动回复；两者可同时使用。
     *
     * @param groupOpenid 群 OpenID
     * @param replyMsgId  被回复消息 id（写入 msg_id）
     * @param msgSeq      序号
     * @param content     文本
     * @param referenceIdx 引用索引 REFIDX…（写入 message_reference）
     * @return 发送结果
     */
    public MessageIdResult passiveMsgGroupWithReference(String groupOpenid, String replyMsgId, int msgSeq,
                                                        String content, String referenceIdx) {
        PostMessage body = PostMessage.text(content)
                .reply(replyMsgId, msgSeq)
                .withReference(referenceIdx);
        return messageApi.postGroup(groupOpenid, body);
    }

    /**
     * 被动回群富媒体（file_info + msg_id/seq）。
     *
     * @param groupOpenid 群 OpenID
     * @param msgId       被回复消息 id
     * @param msgSeq      序号
     * @param fileInfo    上传返回的 file_info
     * @return 发送结果
     */
    public MessageIdResult passiveMsgGroupMedia(String groupOpenid, String msgId, int msgSeq, String fileInfo) {
        return messageApi.postGroup(groupOpenid, PostMessage.media(fileInfo).reply(msgId, msgSeq));
    }

    /**
     * 按回复目标发送任意消息体（含 Markdown/Keyboard）。
     *
     * @param scope   C2C 或 GROUP
     * @param openid  对方 OpenID
     * @param body    消息体（不含被动字段亦可）
     * @param target  回复目标（msgId / eventId）
     * @return 发送结果
     */
    public MessageIdResult send(Scope scope, String openid, PostMessage body, ReplyTarget target) {
        PostMessage msg = target == null ? body : target.apply(body);
        return scope == Scope.GROUP
                ? messageApi.postGroup(openid, msg)
                : messageApi.postC2c(openid, msg);
    }

    /**
     * 撤回群消息。
     * <p>
     * 官方限制：发送超过 2 分钟不可撤回。消息已处于撤回状态时（err_code 40064009 已被其他成员撤回 /
     * 40064010 已被本机器人撤回）视为成功，不抛异常，便于幂等重试。
     *
     * @param groupOpenid 群 OpenID
     * @param messageId   消息 id
     */
    public void recallGroupMsg(String groupOpenid, String messageId) {
        try {
            messageApi.recallGroup(groupOpenid, messageId);
            SdkLog.of(log, LogDomain.ACT, events.botTag(), logConfig)
                    .field("群", groupOpenid)
                    .field("msg_id", messageId)
                    .success("撤回群消息");
        } catch (ApiException e) {
            if (ErrorCodes.isAlreadyRecalled(e.errCode())) {
                log.info("[{}][撤回] 消息已处于撤回状态，忽略重复撤回: {}", events.botTag(), messageId);
                return;
            }
            throw e;
        }
    }

    /**
     * 撤回单聊消息（同样对「已撤回」幂等）。
     *
     * @param userOpenid 用户 OpenID
     * @param messageId  消息 id
     */
    public void recallC2cMsg(String userOpenid, String messageId) {
        try {
            messageApi.recallC2c(userOpenid, messageId);
            SdkLog.of(log, LogDomain.ACT, events.botTag(), logConfig)
                    .field("用户", userOpenid)
                    .field("msg_id", messageId)
                    .success("撤回单聊消息");
        } catch (ApiException e) {
            if (ErrorCodes.isAlreadyRecalled(e.errCode())) {
                log.info("[{}][撤回] 消息已处于撤回状态，忽略重复撤回: {}", events.botTag(), messageId);
                return;
            }
            throw e;
        }
    }

    /**
     * URL 上传群富媒体。
     *
     * @param groupOpenid 群 OpenID
     * @param fileType    类型
     * @param url         公网 URL
     * @return file_info
     */
    public FileInfo uploadGroupMediaUrl(String groupOpenid, FileType fileType, String url) {
        return mediaApi.uploadUrl(Scope.GROUP, groupOpenid, fileType, url);
    }

    /**
     * URL 上传单聊富媒体。
     *
     * @param userOpenid 用户 OpenID
     * @param fileType   类型
     * @param url        公网 URL
     * @return file_info
     */
    public FileInfo uploadC2cMediaUrl(String userOpenid, FileType fileType, String url) {
        return mediaApi.uploadUrl(Scope.C2C, userOpenid, fileType, url);
    }

    /**
     * 上传本地文件（小文件 Base64 / 大文件分片）。
     *
     * @param scope    场景
     * @param openid   OpenID
     * @param fileType 类型
     * @param file     本地路径
     * @return file_info
     */
    public FileInfo uploadMedia(Scope scope, String openid, FileType fileType, Path file) {
        return mediaApi.uploadFile(scope, openid, fileType, file);
    }

    /**
     * 发送富媒体消息。
     *
     * @param scope    场景
     * @param openid   OpenID
     * @param fileInfo 上传结果 file_info
     * @param target   被动回复目标，可 null 表示主动
     * @return 发送结果
     */
    public MessageIdResult sendMedia(Scope scope, String openid, String fileInfo, ReplyTarget target) {
        PostMessage body = PostMessage.media(fileInfo);
        if (target != null) {
            body = target.apply(body);
        }
        return scope == Scope.GROUP
                ? messageApi.postGroup(openid, body)
                : messageApi.postC2c(openid, body);
    }

    // ==================== 事件与连接 ====================

    /**
     * @return 事件总线
     */
    /**
     * 消息能力门面（新代码推荐入口）。
     *
     * @return 消息门面
     */
    public com.xuanji.qqbot.facade.Messaging messaging() {
        return messaging;
    }

    /**
     * @return 富媒体门面
     */
    public com.xuanji.qqbot.facade.MediaActions mediaActions() {
        return mediaActions;
    }

    /**
     * @return 群管理门面
     */
    public com.xuanji.qqbot.facade.GroupActions groups() {
        return groupActions;
    }

    /**
     * @return 频道域门面
     */
    public com.xuanji.qqbot.facade.ChannelActions channels() {
        return channelActions;
    }

    /**
     * @return 菜单/面板门面
     */
    public com.xuanji.qqbot.facade.MenuActions menus() {
        return menuActions;
    }

    /**
     * @return 连接生命周期门面
     */
    public com.xuanji.qqbot.facade.ConnectionActions connection() {
        return connectionActions;
    }

    public Events events() {
        return events;
    }

    /**
     * 运行时事件订阅：查看全部事件、单选/批量订阅或取消订阅。
     * <p>
     * 这是<b>本地过滤层</b>，即时生效、不影响平台推送；协议级 intents 见 {@link #intents()}。
     *
     * @return 订阅开关
     */
    public com.xuanji.qqbot.event.Subscriptions subscriptions() {
        return subscriptions;
    }

    /**
     * 平台侧机器人昵称。
     * <p>
     * 只能在用 AppID/AppSecret 连通平台后拿到（GET /users/@me），启动时 {@link #refreshBotName()} 会尝试拉取。
     *
     * @return 昵称；尚未获取到为 null
     */
    public String platformName() {
        return platformName;
    }

    /**
     * 机器人自身 id（频道域用它比对 {@code author_id}，判断事件是不是自己发的，避免自问自答死循环）。
     * <p>
     * 首次调用会请求 {@code GET /users/@me} 并缓存；取不到返回 null。
     *
     * @return 机器人 id
     */
    public String botId() {
        String cached = botId;
        if (cached != null) {
            return cached;
        }
        try {
            GatewayApi.BotProfile p = getBotInfo();
            if (p != null && p.id() != null && !p.id().isBlank()) {
                botId = p.id();
                return botId;
            }
        } catch (RuntimeException e) {
            SdkLog.of(log, LogDomain.BOOT, events.botTag(), logConfig)
                    .exception(e)
                    .warn("获取机器人 id", "拿不到自身 id，无法过滤自己发出的事件");
        }
        return null;
    }

    /**
     * @param event 事件
     * @return true 表示该事件是机器人自己触发的（如自己发的帖子/频道消息）
     */
    public boolean isSelfEvent(Event event) {
        if (event == null) {
            return false;
        }
        String self = botId();
        return self != null && self.equals(event.authorId());
    }

    /**
     * 拉取并缓存机器人昵称（失败不抛异常，只记日志）。
     *
     * @return 昵称；取不到返回 null
     */
    public String refreshBotName() {
        try {
            GatewayApi.BotProfile p = getBotInfo();
            if (p != null && p.username() != null && !p.username().isBlank()) {
                platformName = p.username();
                SdkLog.of(log, LogDomain.BOOT, events.botTag(), logConfig)
                        .field("名称", platformName)
                        .field("appId", options.credentials().appId())
                        .success("获取机器人昵称");
            }
        } catch (RuntimeException e) {
            SdkLog.of(log, LogDomain.BOOT, events.botTag(), logConfig)
                    .field("appId", options.credentials().appId())
                    .exception(e)
                    .warn("获取机器人昵称", "启动期拿不到昵称，不影响收消息");
        }
        return platformName;
    }

    /**
     * @return 当前生效的协议级 intents（记录值）
     */
    public long intents() {
        return subscriptions.intents();
    }

    /**
     * 异步门面：把阻塞动作提交到独立线程池，返回 {@link java.util.concurrent.CompletableFuture}。
     * <p>
     * 适合并行编排、给单次调用设超时、或在非事件线程批量发送。同步 API 不受影响，两者共用同一连接。
     *
     * @return 异步门面（惰性创建，线程池随 {@link #close()} 关闭）
     */
    public synchronized AsyncBot async() {
        if (async == null) {
            async = new AsyncBot(this, asyncPoolSize);
        }
        return async;
    }

    /**
     * 连接官方网关（自动重连），阻塞至就绪；失败抛异常。
     *
     * @param intents 事件位，见 {@link Intents}
     * @return 网关守护
     */
    public GatewaySupervisor connectGateway(long intents) {
        return connectGateway(intents, true);
    }

    /**
     * 连接官方网关（自动重连）。
     *
     * @param intents  事件位，见 {@link Intents}
     * @param failFast true=就绪前阻塞，失败抛异常；false=失败转后台退避重试
     * @return 网关守护
     */
    public GatewaySupervisor connectGateway(long intents, boolean failFast) {
        return connectGateway(intents, failFast, options.shard());
    }

    /**
     * 连接官方网关（自动重连），使用指定分片。
     *
     * @param intents 事件位，见 {@link Intents}
     * @param shard  WebSocket 分片 [index, num]，如 [0,1]（单分片）或 [n, N]（多分片）
     * @return 网关守护
     */
    public GatewaySupervisor connectGateway(long intents, int[] shard) {
        return connectGateway(intents, true, shard);
    }

    /**
     * 连接官方网关（自动重连）。
     *
     * @param intents   事件位，见 {@link Intents}
     * @param failFast  true=就绪前阻塞，失败抛异常；false=失败转后台退避重试
     * @param shard     WebSocket 分片 [index, num]，如 [0,1]（单分片）或 [n, N]（多分片）
     * @return 网关守护
     */
    public GatewaySupervisor connectGateway(long intents, boolean failFast, int[] shard) {
        subscriptions.setIntents(intents);
        return runtime.connect(intents, failFast, shard);
    }

    /**
     * 当前接入状态。
     * <p>
     * WebSocket：NOT_STARTED / CONNECTING / CONNECTED / RECONNECTING / CLOSED；
     * Webhook：恒为 WEBHOOK（没有长连接，别当掉线处理）。
     * 需要知道 CLOSED 的原因、close code、重连倒计时，用 {@link #connectionInfo()}。
     *
     * @return 接入状态
     */
    public com.xuanji.qqbot.ws.ConnectState connectState() {
        return runtime.state();
    }

    /**
     * 接入状态快照：状态 + 接入方式 + 最后断开原因 + 下次重连倒计时。
     *
     * @return 快照（永不返回 null）
     */
    public com.xuanji.qqbot.ws.ConnectionInfo connectionInfo() {
        return runtime.info();
    }

    /**
     * 声明本机器人以 webhook 方式接入：此后 {@link #connectState()} 返回 WEBHOOK 而不是 NOT_STARTED。
     * <p>
     * 纯 SDK 用法下不调用也不影响收事件（webhook 由你的 Servlet 收包），
     * 只是让状态查询能区分「webhook 正常」与「还没启动」。Spring 自动配置会自行调用。
     */
    public void markWebhookMode() {
        runtime.markWebhookMode();
    }

    /**
     * @return 是否标记为 webhook 接入
     */
    public boolean isWebhookMode() {
        return runtime.isWebhookMode();
    }

    // ==================== 进阶：分组 API ====================

    /**
     * @return 消息 API
     */
    public MessageApi message() {
        return messageApi;
    }

    /**
     * 频道域 API：频道 / 子频道 / 消息 / 成员 / 身份组 / 权限 / 公告 / 精华 / 日程 / 表态 / 私信 / 论坛 / 音频。
     * <p>
     * 频道与群聊是两套体系：频道用 guild_id / channel_id 与数字 user_id，不做 openid 隔离。
     *
     * @return 频道 API
     */
    public com.xuanji.qqbot.api.ChannelApi channel() {
        return channelApi;
    }

    /**
     * 发送子频道文本消息（便捷方法，等价于 {@code channel().sendText(...)} 并转成统一结果）。
     *
     * @param channelId 子频道 ID
     * @param content   文本
     * @param msgId     被动消息 ID，可 null
     * @return 发送结果
     */
    public MessageIdResult channelSendText(String channelId, String content, String msgId) {
        var sent = channelApi.sendText(channelId, content, msgId);
        return new MessageIdResult(sent == null ? null : sent.id(),
                sent == null ? null : sent.timestamp(), null);
    }

    /**
     * 发送子频道 Markdown 消息（便捷方法）。
     *
     * @param channelId 子频道 ID
     * @param markdown  Markdown
     * @param msgId     被动消息 ID，可 null
     * @return 发送结果
     */
    public MessageIdResult channelSendMarkdown(String channelId, String markdown, String msgId) {
        var sent = channelApi.sendMarkdown(channelId, markdown, msgId);
        return new MessageIdResult(sent == null ? null : sent.id(),
                sent == null ? null : sent.timestamp(), null);
    }

    /**
     * @return 富媒体 API
     */
    public MediaApi media() {
        return mediaApi;
    }

    /**
     * @return 素材管理 API（平台托管图片，换取 {@code qqbot-media://} 引用）
     */
    public MediaLibraryApi mediaLibrary() {
        return mediaLibraryApi;
    }

    /**
     * @return 用户信息 API
     */
    public UserApi user() {
        return userApi;
    }

    /**
     * @return 主动消息本地限速器（默认不参与发送流程，需自行 {@code acquire}）
     */
    public ProactiveThrottle proactiveThrottle() {
        return proactiveThrottle;
    }

    /**
     * @return 群管理 API
     */
    public GroupAdminApi group() {
        return groupAdminApi;
    }

    /**
     * @return 网关 API
     */
    public GatewayApi gateway() {
        return gatewayApi;
    }

    /**
     * @return 带鉴权的底层调用
     */
    public ApiCall apiCall() {
        return apiCall;
    }

    /**
     * @return 当前 access_token
     */
    public String accessToken() {
        return tokenSource.accessToken();
    }

    /**
     * @return 配置
     */
    public QqBotOptions options() {
        return options;
    }

    /**
     * @return Bot 级日志配置；null 表示使用 SdkLog 静态默认
     */
    public com.xuanji.qqbot.log.LogConfig logConfig() {
        return logConfig;
    }

    /**
     * @return HTTP 传输
     */
    public Transport transport() {
        return transport;
    }

    @Override
    public void close() {
        if (async != null) {
            try {
                async.close();
            } catch (Exception ignored) {
                // 忽略
            }
            async = null;
        }
        runtime.shutdown();
        if (!events.isInEventThread()) {
            // 先停收包，再给已排队/执行中的 handler 一小段 drain 时间；
            // handler 内调用 close 时跳过，避免等待自己。
            events.awaitIdle(java.time.Duration.ofSeconds(5));
        }
        try {
            mediaLibraryApi.close();
        } catch (RuntimeException ignored) {
            // 素材直传通道关闭失败不阻断主通道清理
        }
        if (ownsTransport) {
            try {
                transport.close();
            } catch (Exception ignored) {
                // 忽略
            }
            if (mediaTransport != transport) {
                try {
                    mediaTransport.close();
                } catch (Exception ignored) {
                    // 忽略
                }
            }
        }
        if (ownedExecutor instanceof AutoCloseable ac) {
            try {
                ac.close();
            } catch (Exception ignored) {
                // 忽略
            }
        }
        SdkLog.of(log, LogDomain.BOOT, events.botTag(), logConfig)
                .field("状态", connectState())
                .info("机器人已关闭");
    }

    /**
     * {@link Bot} 构建器。
     */
    public static final class Builder {
        private String appId;
        private String appSecret;
        private QqBotOptions options;
        private Transport transport;
        private Executor eventExecutor;
        private MediaSpec media;
        private ConnectListener connectListener;
        private int asyncPoolSize = 8;
        private com.xuanji.qqbot.log.LogConfig logConfig;

        /**
         * @param appId AppID
         * @return this
         */
        public Builder appId(String appId) {
            this.appId = appId;
            return this;
        }

        /**
         * @param appSecret AppSecret
         * @return this
         */
        public Builder appSecret(String appSecret) {
            this.appSecret = appSecret;
            return this;
        }

        /**
         * @param media 富媒体上传配置（超时/重试），null 用默认
         * @return this
         */
        public Builder media(MediaSpec media) {
            this.media = media;
            return this;
        }

        /**
         * @param options 完整配置
         * @return this
         */
        public Builder options(QqBotOptions options) {
            this.options = options;
            return this;
        }

        /**
         * @param transport 自定义传输
         * @return this
         */
        public Builder transport(Transport transport) {
            this.transport = transport;
            return this;
        }

        /**
         * @param eventExecutor 事件线程池
         * @return this
         */
        public Builder eventExecutor(Executor eventExecutor) {
            this.eventExecutor = eventExecutor;
            return this;
        }

        /**
         * @param connectListener WebSocket 连接生命周期监听（见 {@link ConnectListener}）
         * @return this
         */
        public Builder connectListener(ConnectListener connectListener) {
            this.connectListener = connectListener;
            return this;
        }

        /**
         * 注册结构化日志出口（控制台日志中心 / 监控）。
         * <p>
         * 实现方必须非阻塞：回调可能发生在 WS 收包线程上。
         *
         * @param logSink 出口；null 表示不注册
         * @return this
         */
        public Builder logSink(com.xuanji.qqbot.log.SdkLogSink logSink) {
            com.xuanji.qqbot.log.LogConfig base = logConfig == null
                    ? com.xuanji.qqbot.log.LogConfig.defaults() : logConfig;
            this.logConfig = base.withSink(logSink);
            return this;
        }

        /**
         * Bot 级日志配置（成功开关/慢阈值/raw 截断/sink）。不配置时使用静态默认。
         *
         * @param logConfig 配置
         * @return this
         */
        public Builder logConfig(com.xuanji.qqbot.log.LogConfig logConfig) {
            this.logConfig = logConfig;
            return this;
        }

        /**
         * 异步门面线程池大小（{@link Bot#async()}）。
         *
         * @param size 线程数，默认 8
         * @return this
         */
        public Builder asyncPoolSize(int size) {
            this.asyncPoolSize = Math.max(1, size);
            return this;
        }

        /**
         * @return Bot
         */
        public Bot build() {
            QqBotOptions opts = this.options;
            if (opts == null) {
                if (appId == null || appSecret == null) {
                    throw new IllegalArgumentException("需要提供 appId/appSecret");
                }
                opts = QqBotOptions.defaults(new com.xuanji.qqbot.auth.Credentials(appId, appSecret));
            }
        if (eventExecutor != null || this.media != null || this.connectListener != null) {
            opts = new QqBotOptions(
                    opts.credentials(),
                    opts.baseUri(),
                    opts.connectTimeout(),
                    opts.requestTimeout(),
                    opts.tokenRefreshMargin(),
                    eventExecutor != null ? eventExecutor : opts.eventExecutor(),
                    opts.shard(),
                    this.media != null ? this.media : opts.media(),
                    this.connectListener != null ? this.connectListener : opts.connectListener()
            );
        }
            boolean own = transport == null;
            Bot created = new Bot(opts, transport, own, null, logConfig);
            created.asyncPoolSize = this.asyncPoolSize;
            return created;
        }
    }
}
