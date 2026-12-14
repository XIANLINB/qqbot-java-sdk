package com.xuanji.qqbot.event;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 通用频道事件：频道生命周期（{@code GUILD_*} / {@code CHANNEL_*}）、频道成员（{@code GUILD_MEMBER_*}）、
 * 表情表态（{@code MESSAGE_REACTION_*}）、音频（{@code AUDIO_*}）、消息审核（{@code MESSAGE_AUDIT_*}）。
 * <p>
 * 这些事件的结构差异大且字段常变，SDK 不做逐字段建模，只抽公共 id 并保留原始报文：
 * 需要什么字段直接从 {@link #raw()} 取，比追着平台改模型更稳。
 * <p>
 * 频道消息类事件（{@code AT_MESSAGE_CREATE} 等）另有 {@link ChannelMessageEvent}。
 */
public record ChannelRawEvent(
        String type,
        String eventEnvelopeId,
        String guildId,
        String channelId,
        String userId,
        String targetId,
        JsonNode raw,
        String operatorId
) implements Event {

    /**
     * 兼容 1.1.x 的 7 参数构造。
     */
    public ChannelRawEvent(String type, String eventEnvelopeId, String guildId, String channelId,
                           String userId, String targetId, JsonNode raw) {
        this(type, eventEnvelopeId, guildId, channelId, userId, targetId, raw, null);
    }

    @Override
    public String eventId() {
        return eventEnvelopeId;
    }

    @Override
    public String type() {
        return type;
    }

    /**
     * @return 目标 id（如表情表态的目标消息 id），没有则 null
     */
    @Override
    public String messageId() {
        return targetId;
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
     * @return 触发该事件的用户 id（频道域是数字 id）
     */
    @Override
    public String authorId() {
        return userId;
    }
}
