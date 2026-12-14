package com.xuanji.qqbot.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * GROUP_MEMBER_REMOVE：群成员移除/退出。
 * <p>
 * 官方 d：timestamp、group_openid、member_openid、user_openid（退出成员的用户 OpenID，可能为空）、
 * union_group_openid（绑定 3 方应用时有效）。
 * Intent：GROUP_MEMBER_EVENT (1&lt;&lt;24)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GroupMemberRemove(
        @JsonProperty("group_openid") String groupOpenid,
        /** 跨应用关联群 openid，绑定 3 方应用时才有值（2026-11-16 新增） */
        @JsonProperty("union_group_openid") String unionGroupOpenid,
        @JsonProperty("member_openid") String memberOpenid,
        /** 退出成员的用户 OpenID，可能为空（官方字段） */
        @JsonProperty("user_openid") String userOpenid,
        @JsonProperty("timestamp") Object timestamp,
        @JsonIgnore String eventEnvelopeId
) implements Event {
    /**
     * 兼容旧构造（无 user_openid）。
     *
     * @param groupOpenid      群 OpenID
     * @param unionGroupOpenid 跨应用关联群 openid
     * @param memberOpenid     成员 OpenID
     * @param timestamp        时间戳
     * @param eventEnvelopeId  信封 id
     */
    public GroupMemberRemove(String groupOpenid, String unionGroupOpenid, String memberOpenid,
                             Object timestamp, String eventEnvelopeId) {
        this(groupOpenid, unionGroupOpenid, memberOpenid, null, timestamp, eventEnvelopeId);
    }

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

    @Override
    public String memberOpenid() {
        return memberOpenid;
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
