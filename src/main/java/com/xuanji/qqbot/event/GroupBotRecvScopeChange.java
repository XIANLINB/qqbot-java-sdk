package com.xuanji.qqbot.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * GROUP_BOT_RECV_SCOPE_CHANGE：机器人的群消息接收范围发生变化。
 * <p>
 * 官方 d（2026-12-11）：timestamp、group_openid、bot_openid、op_member_openid、
 * recv_msg_setting、previous_recv_msg_setting。
 * Intent：GROUP_AND_C2C_EVENT (1&lt;&lt;25)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GroupBotRecvScopeChange(
        @JsonProperty("group_openid") String groupOpenid,
        /** 机器人 openid */
        @JsonProperty("bot_openid") String botOpenid,
        /** 操作者 openid */
        @JsonProperty("op_member_openid") String opMemberOpenid,
        /** 变更后：all / only_mention / mention_and_context */
        @JsonProperty("recv_msg_setting") String recvMsgSetting,
        /** 变更前：all / only_mention / mention_and_context */
        @JsonProperty("previous_recv_msg_setting") String previousRecvMsgSetting,
        @JsonProperty("timestamp") Object timestamp,
        @JsonIgnore String eventEnvelopeId
) implements Event {
    /** 接收全部群消息 */
    public static final String SCOPE_ALL = "all";
    /** 仅接收 @机器人 消息 */
    public static final String SCOPE_ONLY_MENTION = "only_mention";
    /** 接收 @机器人 及其上下文消息 */
    public static final String SCOPE_MENTION_AND_CONTEXT = "mention_and_context";

    @Override
    public String eventId() {
        return eventEnvelopeId;
    }

    @Override
    public String type() {
        return EventType.GROUP_BOT_RECV_SCOPE_CHANGE;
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
     * @return 变更后是否接收全部群消息
     */
    public boolean receivesAllMessages() {
        return SCOPE_ALL.equalsIgnoreCase(recvMsgSetting);
    }

    /**
     * @return 时间戳字符串
     */
    public String timestampAsString() {
        return timestamp == null ? null : String.valueOf(timestamp);
    }
}
