package com.xuanji.qqbot.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * GROUP_BOT_PROACTIVE_MSG_CHANGE：群主/管理员开启或关闭机器人主动消息能力。
 * <p>
 * 官方 d（2026-12-11）：timestamp、group_openid、bot_openid、op_member_openid、
 * allow_proactive_msg、previous_allow_proactive_msg。
 * Intent：GROUP_AND_C2C_EVENT (1&lt;&lt;25)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GroupBotProactiveMsgChange(
        @JsonProperty("group_openid") String groupOpenid,
        /** 机器人 openid */
        @JsonProperty("bot_openid") String botOpenid,
        /** 操作者（群主/管理员）openid */
        @JsonProperty("op_member_openid") String opMemberOpenid,
        /** 变更后是否允许主动消息 */
        @JsonProperty("allow_proactive_msg") Boolean allowProactiveMsg,
        /** 变更前是否允许主动消息 */
        @JsonProperty("previous_allow_proactive_msg") Boolean previousAllowProactiveMsg,
        @JsonProperty("timestamp") Object timestamp,
        @JsonIgnore String eventEnvelopeId
) implements Event {
    @Override
    public String eventId() {
        return eventEnvelopeId;
    }

    @Override
    public String type() {
        return EventType.GROUP_BOT_PROACTIVE_MSG_CHANGE;
    }

    @Override
    public String groupOpenid() {
        return groupOpenid;
    }

    @Override
    public String memberOpenid() {
        return opMemberOpenid;
    }

    /**
     * @return 操作者 openid
     */
    public String operatorOpenid() {
        return opMemberOpenid;
    }

    /**
     * @return 变更后是否允许主动消息；字段缺省为 false
     */
    public boolean allowsProactiveMsg() {
        return Boolean.TRUE.equals(allowProactiveMsg);
    }

    /**
     * @return 是否由「不允许」变为「允许」
     */
    public boolean turnedOn() {
        return allowsProactiveMsg() && !Boolean.TRUE.equals(previousAllowProactiveMsg);
    }

    /**
     * @return 时间戳字符串
     */
    public String timestampAsString() {
        return timestamp == null ? null : String.valueOf(timestamp);
    }
}
