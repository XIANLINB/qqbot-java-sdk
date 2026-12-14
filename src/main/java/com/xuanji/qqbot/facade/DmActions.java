package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.api.ChannelApi;
import com.xuanji.qqbot.model.channel.ChannelModels;
import com.xuanji.qqbot.model.channel.Embed;

/**
 * 频道私信（DM）场景门面。
 */
public final class DmActions {
    private final ChannelApi channelApi;

    /**
     * @param channelApi 频道 API
     */
    public DmActions(ChannelApi channelApi) {
        this.channelApi = channelApi;
    }

    /**
     * 创建私信会话（官方要求 source_guild_id）。
     *
     * @param recipientId   接收者 user_id
     * @param sourceGuildId 源频道 id
     * @return 私信会话
     */
    public ChannelModels.Dms create(String recipientId, String sourceGuildId) {
        return channelApi.createDm(recipientId, sourceGuildId);
    }

    /**
     * @param dmGuildId 私信会话 guild_id
     * @param content   文本
     * @param msgId     被动回复的消息 id，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendText(String dmGuildId, String content, String msgId) {
        return channelApi.sendDmMessage(dmGuildId, content, msgId);
    }

    /**
     * @param dmGuildId 私信会话 guild_id
     * @param content   文本
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendText(String dmGuildId, String content) {
        return channelApi.sendDmMessage(dmGuildId, content, null);
    }

    /**
     * 以事件信封 id 被动回复。
     *
     * @param dmGuildId 私信会话 guild_id
     * @param content   文本
     * @param eventId   事件信封 id
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendTextByEvent(String dmGuildId, String content, String eventId) {
        return channelApi.sendDmTextByEvent(dmGuildId, content, eventId);
    }

    /**
     * @param dmGuildId 私信会话 guild_id
     * @param body      完整请求体
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendMessage(String dmGuildId, java.util.Map<String, Object> body) {
        return channelApi.sendDmMessage(dmGuildId, body);
    }

    /**
     * @param dmGuildId 私信会话 guild_id
     * @param markdown  Markdown
     * @param msgId     被动回复的消息 id，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendMarkdown(String dmGuildId, String markdown, String msgId) {
        return channelApi.sendDmMarkdown(dmGuildId, markdown, msgId);
    }

    /**
     * @param dmGuildId 私信会话 guild_id
     * @param imageUrl  图片 URL
     * @param msgId     被动回复的消息 id，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendImage(String dmGuildId, String imageUrl, String msgId) {
        return channelApi.sendDmImage(dmGuildId, imageUrl, msgId);
    }

    /**
     * @param dmGuildId 私信会话 guild_id
     * @param embed     Embed
     * @param msgId     被动回复的消息 id，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendEmbed(String dmGuildId, Embed embed, String msgId) {
        return channelApi.sendDmEmbed(dmGuildId, embed, msgId);
    }

    /**
     * 撤回私信。
     *
     * @param dmGuildId 私信会话 guild_id
     * @param messageId 消息 id
     * @param hidetip   是否隐藏小灰条
     */
    public void recall(String dmGuildId, String messageId, boolean hidetip) {
        channelApi.recallDm(dmGuildId, messageId, hidetip);
    }

    /**
     * @param dmGuildId 私信会话 guild_id
     * @param messageId 消息 id
     */
    public void recall(String dmGuildId, String messageId) {
        channelApi.recallDm(dmGuildId, messageId);
    }
}
