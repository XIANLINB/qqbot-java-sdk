package com.xuanji.qqbot.reply;

import com.xuanji.qqbot.api.ChannelApi;
import com.xuanji.qqbot.api.MessageApi;
import com.xuanji.qqbot.event.Event;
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
 * 论坛/表态/频道成员事件按官方「发送子频道消息」文档走 {@code event_id} 被动回复；
 * 若事件既没有 {@code msg_id} 也没有 {@code event_id}，会明确抛错，不会静默变成主动消息。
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
        String eventId = event.eventId();
        String guildId = event.guildId();
        boolean direct = event.type() != null && event.type().startsWith("DIRECT_MESSAGE");
        boolean dm = direct && guildId != null && !guildId.isBlank();

        // 官方频道发送接口支持 msg_id 或 event_id，二者任意一个即被动消息。
        // 普通频道消息优先 msg_id；论坛、表态和频道成员事件官方要求用 event_id。
        boolean preferEventId = event instanceof com.xuanji.qqbot.event.ForumEvent
                || (event instanceof com.xuanji.qqbot.event.ChannelRawEvent raw
                && isEventIdReplyType(raw.type()));
        String passiveMsgId = !preferEventId && msgId != null && !msgId.isBlank() ? msgId : null;
        String passiveEventId = passiveMsgId == null && eventId != null && !eventId.isBlank()
                ? eventId : null;
        if (passiveMsgId == null && passiveEventId == null) {
            throw new IllegalArgumentException("频道事件既没有 msg_id 也没有信封 event_id，"
                    + "无法按官方被动回复发送；type=" + event.type());
        }

        var post = msg.post();
        if (post != null && post.media() != null) {
            throw new UnsupportedOperationException(
                    "频道域不支持 file_info 富媒体：用 OutgoingMessage.image(图片URL)，"
                            + "或用 sendMessage(channelId, Map) 自行组织 image/embed/ark 字段；type=" + event.type());
        }

        if (msg.embed() != null) {
            var sent = dm
                    ? (passiveEventId != null
                    ? channelApi.sendDmEmbedByEvent(guildId, msg.embed(), passiveEventId)
                    : channelApi.sendDmEmbed(guildId, msg.embed(), passiveMsgId))
                    : (passiveEventId != null
                    ? channelApi.sendEmbedByEvent(channelId, msg.embed(), passiveEventId)
                    : channelApi.sendEmbed(channelId, msg.embed(), passiveMsgId));
            return id(sent);
        }
        if (msg.imageUrl() != null) {
            var sent = dm
                    ? (passiveEventId != null
                    ? channelApi.sendDmImageByEvent(guildId, msg.imageUrl(), passiveEventId)
                    : channelApi.sendDmImage(guildId, msg.imageUrl(), passiveMsgId))
                    : (passiveEventId != null
                    ? channelApi.sendImageByEvent(channelId, msg.imageUrl(), passiveEventId)
                    : channelApi.sendImage(channelId, msg.imageUrl(), passiveMsgId));
            return id(sent);
        }
        if (post != null && post.ark() != null) {
            var sent = dm
                    ? (passiveEventId != null
                    ? channelApi.sendDmArkByEvent(guildId, post.ark(), passiveEventId)
                    : channelApi.sendDmArk(guildId, post.ark(), passiveMsgId))
                    : (passiveEventId != null
                    ? channelApi.sendArkByEvent(channelId, post.ark(), passiveEventId)
                    : channelApi.sendArk(channelId, post.ark(), passiveMsgId));
            return id(sent);
        }
        if (post != null && post.messageReference() != null
                && post.messageReference().messageId() != null) {
            var sent = dm
                    ? (passiveEventId != null
                    ? channelApi.sendDmReferenceByEvent(guildId, msg.text() == null ? "" : msg.text(),
                    post.messageReference().messageId(), passiveEventId)
                    : channelApi.sendDmReference(guildId, msg.text() == null ? "" : msg.text(),
                    post.messageReference().messageId(), passiveMsgId))
                    : (passiveEventId != null
                    ? channelApi.sendReferenceByEvent(channelId, msg.text() == null ? "" : msg.text(),
                    post.messageReference().messageId(), passiveEventId)
                    : channelApi.sendReference(channelId, msg.text() == null ? "" : msg.text(),
                    post.messageReference().messageId(), passiveMsgId));
            return id(sent);
        }
        if (msg.markdown() != null && msg.text() == null) {
            var sent = dm
                    ? (passiveEventId != null
                    ? channelApi.sendDmMarkdownByEvent(guildId, msg.markdown(), passiveEventId)
                    : channelApi.sendDmMarkdown(guildId, msg.markdown(), passiveMsgId))
                    : (passiveEventId != null
                    ? channelApi.sendMarkdownByEvent(channelId, msg.markdown(), passiveEventId)
                    : channelApi.sendMarkdown(channelId, msg.markdown(), passiveMsgId));
            return id(sent);
        }
        String text = msg.text();
        if (text == null) {
            throw new IllegalArgumentException(
                    "频道域支持文本 / Markdown / 图片(URL) / Embed / Ark / 引用，当前消息体不在此列, type="
                            + event.type());
        }
        var sent = dm
                ? (passiveEventId != null
                ? channelApi.sendDmTextByEvent(guildId, text, passiveEventId)
                : channelApi.sendDmMessage(guildId, text, passiveMsgId))
                : (passiveEventId != null
                ? channelApi.sendTextByEvent(channelId, text, passiveEventId)
                : channelApi.sendText(channelId, text, passiveMsgId));
        return id(sent);
    }

    /**
     * 官方「发送子频道消息」文档列出的 event_id 被动回复事件：
     * 频道成员、表情表态、论坛主题/帖子/回复。
     */
    private static boolean isEventIdReplyType(String type) {
        if (type == null) {
            return false;
        }
        return type.startsWith("MESSAGE_REACTION_")
                || type.startsWith("FORUM_")
                || type.startsWith("GUILD_MEMBER_");
    }

    private static MessageIdResult id(com.xuanji.qqbot.model.channel.ChannelModels.ChannelMessage sent) {
        return new MessageIdResult(sent == null ? null : sent.id(),
                sent == null ? null : sent.timestamp(), null);
    }
}
