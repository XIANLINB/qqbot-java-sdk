package com.xuanji.qqbot.reply;

import com.xuanji.qqbot.api.ChannelApi;
import com.xuanji.qqbot.api.MessageApi;
import com.xuanji.qqbot.event.Event;
import com.xuanji.qqbot.event.ForumEvent;
import com.xuanji.qqbot.model.message.MessageIdResult;
import com.xuanji.qqbot.model.message.MsgSeqAllocator;
import com.xuanji.qqbot.model.message.OutgoingMessage;
import com.xuanji.qqbot.model.message.PostMessage;

import java.util.Objects;

/**
 * 被动回复路由器：按事件所属的域选择正确的发送接口，并补齐被动回复字段。
 * <p>
 * 四种路由：
 * <ul>
 *   <li>群聊：{@code POST /v2/groups/{group_openid}/messages}，自动补 msg_id + 自增 msg_seq</li>
 *   <li>单聊：{@code POST /v2/users/{user_openid}/messages}，同上</li>
 *   <li>频道：{@code POST /channels/{channel_id}/messages}，只带 msg_id（平台无 msg_seq）</li>
 *   <li>频道私信：{@code POST /dms/{guild_id}/messages}，同上</li>
 * </ul>
 * 论坛事件无「回复」能力（官方只开放发新帖），会抛 {@link UnsupportedOperationException} 并给出替代写法。
 * <p>
 * 一般通过 {@code Bot.reply(...)} 使用；独立出来的目的是让路由逻辑可单测、可替换。
 */
public final class ReplyRouter {

    private final MessageApi messageApi;
    private final ChannelApi channelApi;
    private final MsgSeqAllocator seqAllocator;

    /**
     * @param messageApi   群聊 / 单聊消息 API
     * @param channelApi   频道域 API
     * @param seqAllocator 被动回复 msg_seq 分配器
     */
    public ReplyRouter(MessageApi messageApi, ChannelApi channelApi, MsgSeqAllocator seqAllocator) {
        this.messageApi = Objects.requireNonNull(messageApi, "messageApi");
        this.channelApi = Objects.requireNonNull(channelApi, "channelApi");
        this.seqAllocator = Objects.requireNonNull(seqAllocator, "seqAllocator");
    }

    /**
     * 被动回复：按事件所属域路由。
     *
     * @param event 事件
     * @param msg   统一消息体
     * @return 发送结果
     */
    public MessageIdResult reply(Event event, OutgoingMessage msg) {
        Objects.requireNonNull(event, "event");
        Objects.requireNonNull(msg, "msg");
        if (event instanceof ForumEvent) {
            throw new UnsupportedOperationException(
                    "论坛事件无法\"回复\"：官方只提供发表帖子接口，没有评论/回复接口。"
                            + "要发新帖用 channel().createForumThread(channelId, title, content)；type=" + event.type());
        }
        String channelId = event.channelId();
        if (channelId != null && !channelId.isBlank()) {
            return replyChannel(event, msg, channelId);
        }

        PostMessage out = msg.post();
        if (out == null) {
            throw new IllegalArgumentException("该消息体不适用于群聊/单聊（image / embed 是频道专有），type="
                    + event.type());
        }
        String msgId = event.messageId();
        String eventId = event.eventId();
        if (msgId != null && !msgId.isBlank()) {
            out = out.reply(msgId, seqAllocator.next(msgId));
        } else if (eventId != null && !eventId.isBlank()) {
            out = out.replyByEvent(eventId);
        }
        String groupOpenid = event.groupOpenid();
        if (groupOpenid != null && !groupOpenid.isBlank()) {
            return messageApi.postGroup(groupOpenid, out);
        }
        String userOpenid = event.userOpenid();
        if (userOpenid != null && !userOpenid.isBlank()) {
            return messageApi.postC2c(userOpenid, out);
        }
        throw new IllegalArgumentException(
                "事件无法确定回复目标：groupOpenid/userOpenid 均为空, type=" + event.type());
    }

    /**
     * 频道域路由：普通子频道与频道私信分流。
     *
     * @param event     频道事件
     * @param msg       统一消息体
     * @param channelId 子频道 id
     * @return 发送结果
     */
    private MessageIdResult replyChannel(Event event, OutgoingMessage msg, String channelId) {
        String msgId = event.messageId();
        String guildId = event.guildId();
        boolean direct = event.type() != null && event.type().startsWith("DIRECT_MESSAGE");

        // Embed：频道 / 频道私信专有
        if (msg.embed() != null) {
            com.xuanji.qqbot.model.channel.ChannelModels.ChannelMessage sent =
                    direct && guildId != null && !guildId.isBlank()
                            ? channelApi.sendDmEmbed(guildId, msg.embed(), msgId)
                            : channelApi.sendEmbed(channelId, msg.embed(), msgId);
            return id(sent);
        }
        // 图片：image 字段传公网 URL
        if (msg.imageUrl() != null) {
            var sent = direct && guildId != null && !guildId.isBlank()
                    ? channelApi.sendDmImage(guildId, msg.imageUrl(), msgId)
                    : channelApi.sendImage(channelId, msg.imageUrl(), msgId);
            return id(sent);
        }
        // file_info 富媒体：频道消息接口没有 msg_type/media 字段
        if (msg.post() != null && msg.post().media() != null) {
            throw new UnsupportedOperationException(
                    "频道域不支持 file_info 富媒体：用 OutgoingMessage.image(图片URL)，"
                            + "或用 sendMessage(channelId, Map) 自行组织 image/embed/ark 字段；type=" + event.type());
        }
        if (msg.markdown() != null && msg.text() == null) {
            // 频道消息没有 msg_type，Markdown 走 markdown 字段；不能再当 content 发送，
            // 否则用户会看到字面量 "# 标题"，无异常也无日志。
            var sent = direct && guildId != null && !guildId.isBlank()
                    ? channelApi.sendDmMarkdown(guildId, msg.markdown(), msgId)
                    : channelApi.sendMarkdown(channelId, msg.markdown(), msgId);
            return id(sent);
        }
        String text = msg.text();
        if (text == null) {
            throw new IllegalArgumentException("频道域支持文本 / Markdown / 图片(URL) / Embed，当前消息体不在此列, type="
                    + event.type());
        }
        var sent = direct && guildId != null && !guildId.isBlank()
                ? channelApi.sendDmMessage(guildId, text, msgId)
                : channelApi.sendText(channelId, text, msgId);
        return id(sent);
    }

    private static MessageIdResult id(com.xuanji.qqbot.model.channel.ChannelModels.ChannelMessage sent) {
        return new MessageIdResult(sent == null ? null : sent.id(),
                sent == null ? null : sent.timestamp(), null);
    }
}
