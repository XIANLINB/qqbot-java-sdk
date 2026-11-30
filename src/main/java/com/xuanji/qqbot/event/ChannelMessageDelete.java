package com.xuanji.qqbot.event;

import com.xuanji.qqbot.model.message.User;

/**
 * 频道消息删除事件：{@code MESSAGE_DELETE} / {@code DIRECT_MESSAGE_DELETE}。
 */
public record ChannelMessageDelete(
        String type,
        String eventEnvelopeId,
        String id,
        String channelId,
        String guildId,
        User opUser
) implements Event {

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
}
