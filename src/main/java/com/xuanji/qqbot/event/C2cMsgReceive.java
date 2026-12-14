package com.xuanji.qqbot.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * C2C_MSG_RECEIVE：用户打开单聊主动消息推送。
 * <p>
 * 官方 d：openid、timestamp（Unix 秒）。老版本兼容 author 形态，仍保留。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record C2cMsgReceive(
        @JsonProperty("id") String id,
        /** 用户 OpenID（官方字段） */
        @JsonProperty("openid") String openid,
        @JsonProperty("author") com.xuanji.qqbot.model.message.User author,
        @JsonProperty("timestamp") String timestamp,
        @JsonIgnore String eventEnvelopeId
) implements Event {
    /**
     * 兼容旧构造（官方 d 无 openid 时由 author 兜底）。
     *
     * @param id              事件体 id
     * @param author          用户
     * @param timestamp       时间戳
     * @param eventEnvelopeId 信封 id
     */
    public C2cMsgReceive(String id, com.xuanji.qqbot.model.message.User author, String timestamp,
                         String eventEnvelopeId) {
        this(id, author == null ? null : author.userOpenid(), author, timestamp, eventEnvelopeId);
    }

    @Override
    public String eventId() {
        return eventEnvelopeId != null ? eventEnvelopeId : id;
    }

    /**
     * @return 事件体 id（官方 d 不下发）
     * @deprecated 官方 C2C_MSG_RECEIVE 的 d 只有 openid / timestamp，被动回复请用 {@link #eventId()}
     */
    @Deprecated
    public String id() {
        return id;
    }

    @Override
    public String type() {
        return EventType.C2C_MSG_RECEIVE;
    }

    @Override
    public String userOpenid() {
        if (openid != null && !openid.isBlank()) {
            return openid;
        }
        return author == null ? null : author.userOpenid();
    }

    /**
     * @return 时间戳字符串（官方数字秒）
     */
    public String timestampAsString() {
        return timestamp;
    }
}
