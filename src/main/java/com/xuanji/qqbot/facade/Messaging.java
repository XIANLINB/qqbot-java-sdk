package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.api.MessageApi;
import com.xuanji.qqbot.event.Event;
import com.xuanji.qqbot.event.Events;
import com.xuanji.qqbot.exception.ApiException;
import com.xuanji.qqbot.exception.ErrorCodes;
import com.xuanji.qqbot.log.LogConfig;
import com.xuanji.qqbot.log.LogDomain;
import com.xuanji.qqbot.log.SdkLog;
import com.xuanji.qqbot.model.keyboard.Keyboard;
import com.xuanji.qqbot.model.media.Scope;
import com.xuanji.qqbot.model.message.ArkMsg;
import com.xuanji.qqbot.model.message.ImageTextCard;
import com.xuanji.qqbot.model.message.InputNotify;
import com.xuanji.qqbot.model.message.MessageIdResult;
import com.xuanji.qqbot.model.message.MsgSeqAllocator;
import com.xuanji.qqbot.model.message.MsgType;
import com.xuanji.qqbot.model.message.OutgoingMessage;
import com.xuanji.qqbot.model.message.PostMessage;
import com.xuanji.qqbot.model.message.ReplyTarget;
import com.xuanji.qqbot.model.message.StreamMessage;
import com.xuanji.qqbot.model.message.StreamMessageResult;
import com.xuanji.qqbot.model.message.SuggestPrompt;
import com.xuanji.qqbot.reply.ReplyRouter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 消息能力门面：被动回复、主动发送、撤回、输入中、流式。
 * <p>
 * 这是从 Bot 拆出的领域入口，新代码建议使用 {@code bot.messaging()}；
 * 门面只依赖 API / 事件 / 日志，不反向依赖 Bot。
 */
public final class Messaging {
    private static final Logger log = LoggerFactory.getLogger(Messaging.class);
    /** 流式分片长度（字符）：单帧不宜过长，800 字符约等于一段 Markdown */
    private static final int STREAM_CHUNK = 800;
    private final ReplyRouter replyRouter;
    private final MessageApi messageApi;
    private final MsgSeqAllocator seqAllocator;
    private final Events events;
    private final LogConfig logConfig;

    /**
     * @param replyRouter  被动回复路由器
     * @param messageApi   群/单聊消息 API
     * @param seqAllocator 被动回复 msg_seq 分配器
     * @param events       事件总线（仅用于日志标签）
     * @param logConfig    Bot 级日志配置
     */
    public Messaging(ReplyRouter replyRouter, MessageApi messageApi, MsgSeqAllocator seqAllocator,
                     Events events, LogConfig logConfig) {
        this.replyRouter = replyRouter;
        this.messageApi = messageApi;
        this.seqAllocator = seqAllocator;
        this.events = events;
        this.logConfig = logConfig;
    }

    /**
     * @param event   收到的事件
     * @param content 文本回复
     * @return 发送结果
     */
    public MessageIdResult reply(Event event, String content) {
        return reply(event, PostMessage.text(content));
    }

    /**
     * @param event 收到的事件
     * @param body  消息体
     * @return 发送结果
     */
    public MessageIdResult reply(Event event, PostMessage body) {
        return replyRouter.reply(event, OutgoingMessage.of(body));
    }

    /**
     * @param event 收到的事件
     * @param msg   统一消息体
     * @return 发送结果
     */
    public MessageIdResult reply(Event event, OutgoingMessage msg) {
        return replyRouter.reply(event, msg);
    }

    /**
     * @param event    收到的事件
     * @param markdown Markdown
     * @return 发送结果
     */
    public MessageIdResult replyMarkdown(Event event, String markdown) {
        return reply(event, PostMessage.markdown(markdown));
    }

    /**
     * @param event                    事件
     * @param markdown                 Markdown
     * @param forceVerifyImageResource true=图片转存失败时返回错误且不发送
     * @return 发送结果
     */
    public MessageIdResult replyMarkdown(Event event, String markdown,
                                         boolean forceVerifyImageResource) {
        return reply(event, PostMessage.markdown(markdown, forceVerifyImageResource));
    }

    /**
     * @param event    收到的事件
     * @param markdown Markdown
     * @param keyboard 键盘
     * @return 发送结果
     */
    public MessageIdResult replyMarkdown(Event event, String markdown, Keyboard keyboard) {
        return reply(event, PostMessage.markdownWithKeyboard(markdown, keyboard));
    }

    /**
     * @param event    收到的事件
     * @param fileInfo 上传返回的 file_info
     * @return 发送结果
     */
    public MessageIdResult replyMedia(Event event, String fileInfo) {
        return reply(event, PostMessage.media(fileInfo));
    }

    /**
     * @param event 收到的事件
     * @param ark   Ark
     * @return 发送结果
     */
    public MessageIdResult replyArk(Event event, ArkMsg ark) {
        return reply(event, PostMessage.ark(ark));
    }

    /**
     * @param event 收到的事件
     * @param card  图文卡片
     * @return 发送结果
     */
    public MessageIdResult replyCard(Event event, ImageTextCard card) {
        return reply(event, PostMessage.card(card));
    }

    /**
     * @param event 收到的事件
     * @param embed 频道 Embed
     * @return 发送结果
     */
    public MessageIdResult replyEmbed(Event event, com.xuanji.qqbot.model.channel.Embed embed) {
        return replyRouter.reply(event, OutgoingMessage.embed(embed));
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param content     文本
     * @return 发送结果
     */
    public MessageIdResult proactiveGroup(String groupOpenid, String content) {
        return messageApi.postGroup(groupOpenid, PostMessage.text(content));
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param markdown    Markdown
     * @return 发送结果
     */
    public MessageIdResult proactiveGroupMarkdown(String groupOpenid, String markdown) {
        return messageApi.postGroup(groupOpenid, PostMessage.markdown(markdown));
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param markdown    Markdown
     * @param keyboard    键盘
     * @return 发送结果
     */
    public MessageIdResult proactiveGroupMarkdown(String groupOpenid, String markdown, Keyboard keyboard) {
        return messageApi.postGroup(groupOpenid, PostMessage.markdownWithKeyboard(markdown, keyboard));
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param ark         Ark
     * @return 发送结果
     */
    public MessageIdResult proactiveGroupArk(String groupOpenid, ArkMsg ark) {
        return messageApi.postGroup(groupOpenid, PostMessage.ark(ark));
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param card        图文卡片
     * @return 发送结果
     */
    public MessageIdResult proactiveGroupCard(String groupOpenid, ImageTextCard card) {
        return messageApi.postGroup(groupOpenid, PostMessage.card(card));
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param fileInfo    富媒体 file_info
     * @return 发送结果
     */
    public MessageIdResult proactiveGroupMedia(String groupOpenid, String fileInfo) {
        return messageApi.postGroup(groupOpenid, PostMessage.media(fileInfo));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param content    文本
     * @return 发送结果
     */
    public MessageIdResult proactiveC2c(String userOpenid, String content) {
        return messageApi.postC2c(userOpenid, PostMessage.text(content));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param markdown   Markdown
     * @return 发送结果
     */
    public MessageIdResult proactiveC2cMarkdown(String userOpenid, String markdown) {
        return messageApi.postC2c(userOpenid, PostMessage.markdown(markdown));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param markdown   Markdown
     * @param keyboard   键盘
     * @return 发送结果
     */
    public MessageIdResult proactiveC2cMarkdown(String userOpenid, String markdown, Keyboard keyboard) {
        return messageApi.postC2c(userOpenid, PostMessage.markdownWithKeyboard(markdown, keyboard));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param ark        Ark
     * @return 发送结果
     */
    public MessageIdResult proactiveC2cArk(String userOpenid, ArkMsg ark) {
        return messageApi.postC2c(userOpenid, PostMessage.ark(ark));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param card       图文卡片
     * @return 发送结果
     */
    public MessageIdResult proactiveC2cCard(String userOpenid, ImageTextCard card) {
        return messageApi.postC2c(userOpenid, PostMessage.card(card));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param fileInfo   富媒体 file_info
     * @return 发送结果
     */
    public MessageIdResult proactiveC2cMedia(String userOpenid, String fileInfo) {
        return messageApi.postC2c(userOpenid, PostMessage.media(fileInfo));
    }

    /**
     * @param scope  场景
     * @param openid 对方 OpenID
     * @param body   消息体
     * @return 发送结果
     */
    public MessageIdResult proactive(Scope scope, String openid, PostMessage body) {
        return scope == Scope.GROUP
                ? messageApi.postGroup(openid, body)
                : messageApi.postC2c(openid, body);
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param content    文本
     * @return 发送结果
     */
    public MessageIdResult wakeupC2c(String userOpenid, String content) {
        return messageApi.postC2c(userOpenid, PostMessage.wakeupText(content));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param markdown   Markdown
     * @return 发送结果
     */
    public MessageIdResult wakeupC2cMarkdown(String userOpenid, String markdown) {
        return messageApi.postC2c(userOpenid, new PostMessage(
                MsgType.MARKDOWN.code(), null, com.xuanji.qqbot.model.message.Markdown.of(markdown),
                null, null, null, null, null, null, Boolean.TRUE, null, null, null));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param seconds    1~60 秒
     * @return 发送结果
     */
    public MessageIdResult typingC2c(String userOpenid, int seconds) {
        int sec = Math.max(1, Math.min(seconds, 60));
        return messageApi.postC2c(userOpenid, new PostMessage(
                MsgType.INPUT_NOTIFY.code(), null, null, null, null, null, null, null, null, null,
                InputNotify.typing(sec), null, null));
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param msgId       原消息 id
     * @param content     文本
     * @param msgSeq      序号
     * @return 发送结果
     */
    public MessageIdResult passiveGroup(String groupOpenid, String msgId, String content, int msgSeq) {
        return messageApi.postGroup(groupOpenid, PostMessage.text(content).reply(msgId, msgSeq));
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param msgId       原消息 id
     * @param markdown    Markdown
     * @param msgSeq      序号
     * @return 发送结果
     */
    public MessageIdResult passiveGroupMarkdown(String groupOpenid, String msgId, String markdown, int msgSeq) {
        return messageApi.postGroup(groupOpenid, PostMessage.markdown(markdown).reply(msgId, msgSeq));
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param msgId       原消息 id
     * @param markdown    Markdown
     * @param keyboard    键盘
     * @param msgSeq      序号
     * @return 发送结果
     */
    public MessageIdResult passiveGroupMarkdown(String groupOpenid, String msgId, String markdown,
                                                Keyboard keyboard, int msgSeq) {
        return messageApi.postGroup(groupOpenid,
                PostMessage.markdownWithKeyboard(markdown, keyboard).reply(msgId, msgSeq));
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param msgId       原消息 id
     * @param ark         Ark
     * @param msgSeq      序号
     * @return 发送结果
     */
    public MessageIdResult passiveGroupArk(String groupOpenid, String msgId, ArkMsg ark, int msgSeq) {
        return messageApi.postGroup(groupOpenid, PostMessage.ark(ark).reply(msgId, msgSeq));
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param msgId       原消息 id
     * @param card        图文卡片
     * @param msgSeq      序号
     * @return 发送结果
     */
    public MessageIdResult passiveGroupCard(String groupOpenid, String msgId, ImageTextCard card, int msgSeq) {
        return messageApi.postGroup(groupOpenid, PostMessage.card(card).reply(msgId, msgSeq));
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param msgId       原消息 id
     * @param msgSeq      序号
     * @param fileInfo    富媒体 file_info
     * @return 发送结果
     */
    public MessageIdResult passiveGroupMedia(String groupOpenid, String msgId, int msgSeq, String fileInfo) {
        return messageApi.postGroup(groupOpenid, PostMessage.media(fileInfo).reply(msgId, msgSeq));
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param body        已带 msg_id/event_id 的消息体
     * @return 发送结果
     */
    public MessageIdResult passiveGroup(String groupOpenid, PostMessage body) {
        return messageApi.postGroup(groupOpenid, body);
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param msgId      原消息 id
     * @param content    文本
     * @param msgSeq     序号
     * @return 发送结果
     */
    public MessageIdResult passiveC2c(String userOpenid, String msgId, String content, int msgSeq) {
        return messageApi.postC2c(userOpenid, PostMessage.text(content).reply(msgId, msgSeq));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param msgId      原消息 id
     * @param markdown   Markdown
     * @param msgSeq     序号
     * @return 发送结果
     */
    public MessageIdResult passiveC2cMarkdown(String userOpenid, String msgId, String markdown, int msgSeq) {
        return messageApi.postC2c(userOpenid, PostMessage.markdown(markdown).reply(msgId, msgSeq));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param msgId      原消息 id
     * @param markdown   Markdown
     * @param keyboard   键盘
     * @param msgSeq     序号
     * @return 发送结果
     */
    public MessageIdResult passiveC2cMarkdown(String userOpenid, String msgId, String markdown,
                                              Keyboard keyboard, int msgSeq) {
        return messageApi.postC2c(userOpenid,
                PostMessage.markdownWithKeyboard(markdown, keyboard).reply(msgId, msgSeq));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param msgId      原消息 id
     * @param ark        Ark
     * @param msgSeq     序号
     * @return 发送结果
     */
    public MessageIdResult passiveC2cArk(String userOpenid, String msgId, ArkMsg ark, int msgSeq) {
        return messageApi.postC2c(userOpenid, PostMessage.ark(ark).reply(msgId, msgSeq));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param msgId      原消息 id
     * @param card       图文卡片
     * @param msgSeq     序号
     * @return 发送结果
     */
    public MessageIdResult passiveC2cCard(String userOpenid, String msgId, ImageTextCard card, int msgSeq) {
        return messageApi.postC2c(userOpenid, PostMessage.card(card).reply(msgId, msgSeq));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param body       已带 msg_id/event_id 的消息体
     * @return 发送结果
     */
    public MessageIdResult passiveC2c(String userOpenid, PostMessage body) {
        return messageApi.postC2c(userOpenid, body);
    }

    /**
     * @param userOpenid 发送者 OpenID
     * @param groupMsgId 群消息 id
     * @param content    文本
     * @return 发送结果
     */
    public MessageIdResult replyC2cToGroupSender(String userOpenid, String groupMsgId, String content) {
        return replyC2cToGroupSender(userOpenid, groupMsgId, PostMessage.text(content));
    }

    /**
     * @param userOpenid 发送者 OpenID
     * @param groupMsgId 群消息 id
     * @param body       消息体
     * @return 发送结果
     */
    public MessageIdResult replyC2cToGroupSender(String userOpenid, String groupMsgId, PostMessage body) {
        if (userOpenid == null || userOpenid.isBlank()) {
            throw new IllegalArgumentException("userOpenid 不能为空");
        }
        if (groupMsgId == null || groupMsgId.isBlank()) {
            throw new IllegalArgumentException("groupMsgId 不能为空");
        }
        java.util.Objects.requireNonNull(body, "body");
        return messageApi.postC2c(userOpenid, body.reply(groupMsgId, seqAllocator.next(groupMsgId)));
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param eventId     事件信封 id
     * @param content     文本
     * @return 发送结果
     */
    public MessageIdResult passiveGroupByEvent(String groupOpenid, String eventId, String content) {
        return messageApi.postGroup(groupOpenid, PostMessage.text(content).replyByEvent(eventId));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param eventId    事件信封 id
     * @param content    文本
     * @return 发送结果
     */
    public MessageIdResult passiveC2cByEvent(String userOpenid, String eventId, String content) {
        return messageApi.postC2c(userOpenid, PostMessage.text(content).replyByEvent(eventId));
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param msgId       消息 id，可 null
     * @param eventId     事件信封 id，可 null
     * @param content     文本
     * @param msgSeq      序号
     * @return 发送结果
     */
    public MessageIdResult passiveGroupAuto(String groupOpenid, String msgId, String eventId,
                                            String content, int msgSeq) {
        PostMessage body = PostMessage.text(content);
        if (msgId != null && !msgId.isBlank()) {
            body = body.reply(msgId, msgSeq);
        } else if (eventId != null && !eventId.isBlank()) {
            body = body.replyByEvent(eventId);
        }
        return messageApi.postGroup(groupOpenid, body);
    }

    /**
     * @param groupOpenid  群 OpenID
     * @param replyMsgId   被回复消息 id
     * @param msgSeq       序号
     * @param content      文本
     * @param referenceIdx 引用索引
     * @return 发送结果
     */
    public MessageIdResult passiveGroupWithReference(String groupOpenid, String replyMsgId, int msgSeq,
                                                     String content, String referenceIdx) {
        return messageApi.postGroup(groupOpenid,
                PostMessage.text(content).reply(replyMsgId, msgSeq).withReference(referenceIdx));
    }

    /**
     * @param scope  场景
     * @param openid OpenID
     * @param body   消息体
     * @param target 回复目标
     * @return 发送结果
     */
    public MessageIdResult send(Scope scope, String openid, PostMessage body, ReplyTarget target) {
        PostMessage msg = target == null ? body : target.apply(body);
        return scope == Scope.GROUP
                ? messageApi.postGroup(openid, msg)
                : messageApi.postC2c(openid, msg);
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param messageId   消息 id
     */
    public void recallGroup(String groupOpenid, String messageId) {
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
     * @param userOpenid 用户 OpenID
     * @param messageId  消息 id
     */
    public void recallC2c(String userOpenid, String messageId) {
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
     * @param userOpenid 用户 OpenID
     * @param msgId      原消息 id
     * @param content    首片内容
     * @return 流式结果
     */
    public StreamMessageResult streamFirst(String userOpenid, String msgId, String content) {
        return messageApi.postC2cStream(userOpenid,
                StreamMessage.first(content, StreamMessage.CONTENT_MARKDOWN, msgId, 1));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param streamMsgId 流式消息 id
     * @param index      分片序号
     * @param content    追加内容
     * @param msgId      原消息 id
     * @return 流式结果
     */
    public StreamMessageResult streamAppend(String userOpenid, String streamMsgId, int index,
                                            String content, String msgId) {
        return messageApi.postC2cStream(userOpenid,
                StreamMessage.append(streamMsgId, index, content, StreamMessage.CONTENT_MARKDOWN, msgId, 1));
    }

    /**
     * @param userOpenid  用户 OpenID
     * @param streamMsgId 流式消息 id
     * @param index       分片序号
     * @param content     结束片增量内容，可为空串（正文已发完时只收尾）
     * @param msgId       原消息 id
     * @return 流式结果
     */
    public StreamMessageResult streamFinishAppend(String userOpenid, String streamMsgId, int index,
                                                  String content, String msgId) {
        return messageApi.postC2cStream(userOpenid,
                StreamMessage.finishAppend(streamMsgId, index, content, StreamMessage.CONTENT_MARKDOWN, msgId, 1));
    }

    /**
     * 结束片（replace 全量）：content 必须是完整正文，且以已下发内容开头。
     *
     * @param userOpenid  用户 OpenID
     * @param streamMsgId 流式消息 id；单帧完成时可为 null
     * @param index       分片序号
     * @param content     完整正文
     * @param msgId       原消息 id
     * @return 流式结果
     */
    public StreamMessageResult streamFinish(String userOpenid, String streamMsgId, int index,
                                            String content, String msgId) {
        return messageApi.postC2cStream(userOpenid,
                StreamMessage.finishReplace(streamMsgId, index, content, StreamMessage.CONTENT_MARKDOWN, msgId, 1));
    }

    /**
     * 发送带自动建议的流式结束消息（{@code input_state=20}）。
     *
     * @param userOpenid  用户 OpenID
     * @param streamMsgId 流式消息 id
     * @param index       分片序号
     * @param content     本片增量内容，通常为空串
     * @param msgId       原消息 id
     * @param suggestions 自动建议，最多 3 项
     * @return 流式结果
     */
    public StreamMessageResult streamFinishWithSuggestions(String userOpenid, String streamMsgId, int index,
                                                           String content, String msgId,
                                                           List<SuggestPrompt> suggestions) {
        return messageApi.postC2cStream(userOpenid, StreamMessage.finishWithSuggestions(
                streamMsgId, index, content, StreamMessage.CONTENT_MARKDOWN, msgId, 1, suggestions));
    }

    /**
     * 把整段 Markdown 拆片流式发出：首片 replace（全量=第一片），中间片 append 增量，
     * 结束片 append（只带最后一段增量，没有剩余内容时为空串）。
     * <p>
     * 空文本没有可追加内容，直接发一帧 replace + state=10 完成整条流
     * （此前未下发任何分片，replace 的全量即空串，不违反前缀约束）。
     *
     * @param userOpenid 用户 OpenID
     * @param msgId      被回复消息 id
     * @param markdown   完整 Markdown
     * @return 结束片结果
     */
    public StreamMessageResult streamText(String userOpenid, String msgId, String markdown) {
        return streamText(userOpenid, msgId, markdown, null);
    }

    /**
     * 把整段 Markdown 拆片流式发出，并以 {@code input_state=20} 携带自动建议结束。
     * <p>
     * 官方要求需要自动建议时，正文发送完成后不能发送状态 10，必须发送状态 20 的建议消息。
     *
     * @param userOpenid  用户 OpenID
     * @param msgId       被回复消息 id
     * @param markdown    完整 Markdown
     * @param suggestions 自动建议；null 或空列表与普通 {@link #streamText(String, String, String)} 相同
     * @return 结果
     */
    public StreamMessageResult streamText(String userOpenid, String msgId, String markdown,
                                          List<SuggestPrompt> suggestions) {
        if (suggestions == null || suggestions.isEmpty()) {
            return streamTextWithoutSuggestions(userOpenid, msgId, markdown);
        }
        if (markdown == null || markdown.isEmpty()) {
            throw new IllegalArgumentException("带自动建议的流式消息需要非空正文");
        }
        List<String> chunks = StreamTextChunker.splitMarkdown(markdown, STREAM_CHUNK);
        StreamMessageResult first = streamFirst(userOpenid, msgId, chunks.get(0));
        String streamId = first == null ? null : first.id();
        if (streamId == null || streamId.isBlank()) {
            throw new com.xuanji.qqbot.exception.QqBotException("流式消息首片未返回 stream_msg_id，无法续发");
        }
        for (int i = 1; i < chunks.size(); i++) {
            streamAppend(userOpenid, streamId, i, chunks.get(i), msgId);
        }
        return streamFinishWithSuggestions(userOpenid, streamId, chunks.size(), "", msgId, suggestions);
    }

    private StreamMessageResult streamTextWithoutSuggestions(String userOpenid, String msgId, String markdown) {
        if (markdown == null || markdown.isEmpty()) {
            return messageApi.postC2cStream(userOpenid, StreamMessage.finishReplace(null, 0, "",
                    StreamMessage.CONTENT_MARKDOWN, msgId, 1));
        }
        List<String> chunks = StreamTextChunker.splitMarkdown(markdown, STREAM_CHUNK);
        StreamMessageResult first = streamFirst(userOpenid, msgId, chunks.get(0));
        String streamId = first == null ? null : first.id();
        if (streamId == null || streamId.isBlank()) {
            throw new com.xuanji.qqbot.exception.QqBotException("流式消息首片未返回 stream_msg_id，无法续发");
        }
        for (int i = 1; i < chunks.size(); i++) {
            if (i == chunks.size() - 1) {
                return streamFinishAppend(userOpenid, streamId, i, chunks.get(i), msgId);
            }
            streamAppend(userOpenid, streamId, i, chunks.get(i), msgId);
        }
        return streamFinishAppend(userOpenid, streamId, chunks.size(), "", msgId);
    }
}
