package com.xuanji.qqbot.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 音视频/直播子频道成员进出事件（AUDIO_OR_LIVE_CHANNEL_MEMBER_ENTER / EXIT）。
 *
 * @param type       事件名
 * @param eventEnvelopeId 信封 id
 * @param guildId    频道 id
 * @param channelId  子频道 id
 * @param channelType 2=音视频，5=直播
 * @param userId     用户 id
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AudioChannelMemberEvent(
        String type,
        String eventEnvelopeId,
        @JsonProperty("guild_id") String guildId,
        @JsonProperty("channel_id") String channelId,
        @JsonProperty("channel_type") Integer channelType,
        @JsonProperty("user_id") String userId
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
    public String guildId() {
        return guildId;
    }

    @Override
    public String channelId() {
        return channelId;
    }

    @Override
    public String authorId() {
        return userId;
    }
}
