package com.xuanji.qqbot.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.xuanji.qqbot.model.channel.ChannelModels;
import com.xuanji.qqbot.model.message.User;

import java.util.List;

/**
 * 频道消息事件：{@code AT_MESSAGE_CREATE}（频道里 @机器人）、{@code MESSAGE_CREATE}（频道内消息）、
 * {@code DIRECT_MESSAGE_CREATE}（频道私信）三者载荷结构一致，所以共用一个模型，
 * 用 {@link #type()} 区分。
 * <p>
 * 与群聊的区别：频道域用数字 {@code guild_id / channel_id / user_id}（不是 openid），
 * 回复走 {@code POST /channels/{channel_id}/messages}；私信走 {@code POST /dms/{guild_id}/messages}。
 */
public record ChannelMessageEvent(
        String type,
        String eventEnvelopeId,
        String id,
        String channelId,
        String guildId,
        String content,
        User author,
        String timestamp,
        Boolean directMessage,
        List<User> mentions,
        Integer seq,
        ChannelModels.Member member,
        JsonNode raw
) implements Event {

    /**
     * 兼容 1.1.x 的 10 参数构造。
     */
    public ChannelMessageEvent(String type, String eventEnvelopeId, String id, String channelId,
                               String guildId, String content, User author, String timestamp,
                               Boolean directMessage, List<User> mentions) {
        this(type, eventEnvelopeId, id, channelId, guildId, content, author, timestamp,
                directMessage, mentions, null, null, null);
    }

    @Override
    public String eventId() {
        return eventEnvelopeId;
    }

    @Override
    public String type() {
        return type;
    }

    @Override
    public String messageId() {
        return id;
    }

    @Override
    public String channelId() {
        return channelId;
    }

    @Override
    public String guildId() {
        return guildId;
    }

    /**
     * @return 发送者 user_id（频道域是数字 id，不是 openid）
     */
    public String userId() {
        return author == null ? null : author.id();
    }

    @Override
    public String authorId() {
        return userId();
    }

    /**
     * @return 是否频道私信
     */
    public boolean isDirectMessage() {
        return (directMessage != null && directMessage)
                || (type != null && type.startsWith("DIRECT_MESSAGE"));
    }
}
