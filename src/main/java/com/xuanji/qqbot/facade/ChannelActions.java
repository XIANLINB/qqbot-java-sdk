package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.api.ChannelApi;
import com.xuanji.qqbot.event.Event;
import com.xuanji.qqbot.model.message.MessageIdResult;
import com.xuanji.qqbot.model.message.OutgoingMessage;
import com.xuanji.qqbot.reply.ReplyRouter;

/**
 * 频道域能力门面：子频道文本/Markdown/图片/Embed、撤回、论坛。
 */
public final class ChannelActions {
    private final ChannelApi channelApi;
    private final ReplyRouter replyRouter;

    /**
     * @param channelApi  频道 API
     * @param replyRouter 被动回复路由器
     */
    public ChannelActions(ChannelApi channelApi, ReplyRouter replyRouter) {
        this.channelApi = channelApi;
        this.replyRouter = replyRouter;
    }

    /**
     * @param event 频道事件
     * @param msg   统一消息体
     * @return 发送结果
     */
    public MessageIdResult reply(Event event, OutgoingMessage msg) {
        return replyRouter.reply(event, msg);
    }

    /**
     * @param event 频道事件
     * @param text  文本
     * @return 发送结果
     */
    public MessageIdResult reply(Event event, String text) {
        return replyRouter.reply(event, OutgoingMessage.text(text));
    }

    /**
     * @param channelId 子频道 ID
     * @param content   文本
     * @return 发送结果
     */
    public MessageIdResult sendText(String channelId, String content) {
        return sendText(channelId, content, null);
    }

    /**
     * @param channelId 子频道 ID
     * @param content   文本
     * @param msgId     被动消息 ID，可 null
     * @return 发送结果
     */
    public MessageIdResult sendText(String channelId, String content, String msgId) {
        var sent = channelApi.sendText(channelId, content, msgId);
        return new MessageIdResult(sent == null ? null : sent.id(),
                sent == null ? null : sent.timestamp(), null);
    }

    /**
     * @param channelId 子频道 ID
     * @param markdown  Markdown
     * @param msgId     被动消息 ID，可 null
     * @return 发送结果
     */
    public MessageIdResult sendMarkdown(String channelId, String markdown, String msgId) {
        var sent = channelApi.sendMarkdown(channelId, markdown, msgId);
        return new MessageIdResult(sent == null ? null : sent.id(),
                sent == null ? null : sent.timestamp(), null);
    }

    /**
     * @param channelId 子频道 ID
     * @param markdown  Markdown
     * @return 发送结果
     */
    public MessageIdResult sendMarkdown(String channelId, String markdown) {
        return sendMarkdown(channelId, markdown, null);
    }

    /**
     * @param channelId 子频道 ID
     * @param embed     Embed
     * @return 发送结果
     */
    public MessageIdResult sendEmbed(String channelId, com.xuanji.qqbot.model.channel.Embed embed) {
        var sent = channelApi.sendEmbed(channelId, embed, null);
        return new MessageIdResult(sent == null ? null : sent.id(),
                sent == null ? null : sent.timestamp(), null);
    }

    /**
     * @return 频道 API（成员/身份组/权限/公告/精华/日程等）
     */
    public ChannelApi api() {
        return channelApi;
    }
}
