package com.xuanji.qqbot.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * GROUP_MSG_RECEIVE：群管理员打开机器人推送。
 * <p>
 * 官方 d：timestamp（Unix 秒）、group_openid、op_member_openid。
 * group_id / author 仅老版本载荷才有，保留但不再作为主字段。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@Deprecated
public record GroupMsgReceive(
        @JsonProperty("id") String id,
        /** 旧字段：部分老载荷带 group_id */
        @JsonProperty("group_id") String groupId,
        @JsonProperty("group_openid") String groupOpenid,
        /** 操作群成员 openid（官方字段） */
        @JsonProperty("op_member_openid") String opMemberOpenid,
        @JsonProperty("author") com.xuanji.qqbot.model.message.User author,
        /** 旧字段：官方 d 不再下发 author，保留兼容 */
        @JsonProperty("timestamp") String timestamp,
        @JsonIgnore String eventEnvelopeId
) implements Event {
    /**
     * 兼容旧构造。
     *
     * @param id              事件体 id
     * @param groupId         旧字段 group_id
     * @param groupOpenid     群 OpenID
     * @param author          用户
     * @param timestamp       时间戳
     * @param eventEnvelopeId 信封 id
     */
    public GroupMsgReceive(String id, String groupId, String groupOpenid,
                           com.xuanji.qqbot.model.message.User author, String timestamp,
                           String eventEnvelopeId) {
        this(id, groupId, groupOpenid, null, author, timestamp, eventEnvelopeId);
    }

    @Override
    public String eventId() {
        return eventEnvelopeId != null ? eventEnvelopeId : id;
    }

    @Override
    public String type() {
        return EventType.GROUP_MSG_RECEIVE;
    }

    @Override
    public String groupOpenid() {
        if (groupOpenid != null && !groupOpenid.isBlank()) {
            return groupOpenid;
        }
        return groupId;
    }

    @Override
    public String memberOpenid() {
        return opMemberOpenid;
    }

    /**
     * @return 操作群成员 openid
     */
    public String operatorOpenid() {
        return opMemberOpenid;
    }

    /**
     * @return 旧字段 group_id
     * @deprecated 官方 d 只下发 group_openid，请用 {@link #groupOpenid()}
     */
    @Deprecated
    @JsonProperty("group_id")
    public String groupId() {
        return groupId;
    }

    /**
     * @return 旧字段 author
     * @deprecated 官方 d 不下发 author，请用 {@link #operatorOpenid()}
     */
    @Deprecated
    @JsonProperty("author")
    public com.xuanji.qqbot.model.message.User author() {
        return author;
    }

    /**
     * @return 时间戳字符串（官方数字秒）
     */
    public String timestampAsString() {
        return timestamp;
    }
}
