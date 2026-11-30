package com.xuanji.qqbot.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * GROUP_MEMBER_REMOVE：群成员移除/退出。
 * 实测 d：group_openid、member_openid、timestamp（数字）。
 * Intent：GROUP_MEMBER_EVENT (1&lt;&lt;24)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GroupMemberRemove(
        @JsonProperty("group_openid") String groupOpenid,
        /** 跨应用关联群 openid，绑定 3 方应用时才有值（2026-11-16 新增） */
        @JsonProperty("union_group_openid") String unionGroupOpenid,
        @JsonProperty("member_openid") String memberOpenid,
        @JsonProperty("timestamp") Object timestamp,
        @JsonIgnore String eventEnvelopeId
) implements Event {
    @Override
    public String eventId() {
        return eventEnvelopeId;
    }

    @Override
    public String type() {
        return EventType.GROUP_MEMBER_REMOVE;
    }

    @Override
    public String groupOpenid() {
        return groupOpenid;
    }

    /**
     * @return 离开的成员 OpenID
     */
    public String openid() {
        return memberOpenid;
    }

    /**
     * @return 时间戳字符串
     */
    public String timestampAsString() {
        return timestamp == null ? null : String.valueOf(timestamp);
    }
}
