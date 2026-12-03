package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.Bot;
import com.xuanji.qqbot.api.ChannelApi;
import com.xuanji.qqbot.event.Event;
import com.xuanji.qqbot.model.message.MessageIdResult;
import com.xuanji.qqbot.model.message.OutgoingMessage;

/**
 * 频道域能力门面：子频道文本/Markdown/图片/Embed、撤回、论坛。
 */
public final class ChannelActions {
    private final Bot bot;

    /**
     * @param bot 所属机器人
     */
    public ChannelActions(Bot bot) {
        this.bot = bot;
    }

    /**
     * @param event 频道事件
     * @param msg   统一消息体
     * @return 发送结果
     */
    public MessageIdResult reply(Event event, OutgoingMessage msg) {
        return bot.reply(event, msg);
    }

    /**
     * @param channelId 子频道 ID
     * @param content   文本
     * @param msgId     被动消息 ID，可 null
     * @return 发送结果
     */
    public MessageIdResult sendText(String channelId, String content, String msgId) {
        return bot.channelSendText(channelId, content, msgId);
    }

    /**
     * @param channelId 子频道 ID
     * @param markdown  Markdown
     * @param msgId     被动消息 ID，可 null
     * @return 发送结果
     */
    public MessageIdResult sendMarkdown(String channelId, String markdown, String msgId) {
        return bot.channelSendMarkdown(channelId, markdown, msgId);
    }

    /**
     * @return 频道 API（成员/身份组/权限/公告/精华/日程等）
     */
    public ChannelApi api() {
        return bot.channel();
    }
}
