package com.xuanji.qqbot.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * GROUP_BOT_PERMISSION_CHANGE：群管理修改机器人的管理员权限项时触发。
 * 一次操作修改的多项权限在同一事件内下发。
 * <p>
 * 官方 d（2026-12-11）：timestamp、group_openid、bot_openid、op_member_openid、
 * changes[]（permission、enabled）。
 * Intent：GROUP_AND_C2C_EVENT (1&lt;&lt;25)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GroupBotPermissionChange(
        @JsonProperty("group_openid") String groupOpenid,
        /** 机器人 openid */
        @JsonProperty("bot_openid") String botOpenid,
        /** 操作者 openid */
        @JsonProperty("op_member_openid") String opMemberOpenid,
        /** 本次变更的权限项 */
        @JsonProperty("changes") List<BotPermissionChangeItem> changes,
        @JsonProperty("timestamp") Object timestamp,
        @JsonIgnore String eventEnvelopeId
) implements Event {
    public GroupBotPermissionChange {
        changes = changes == null ? List.of() : List.copyOf(changes);
    }

    @Override
    public String eventId() {
        return eventEnvelopeId;
    }

    @Override
    public String type() {
        return EventType.GROUP_BOT_PERMISSION_CHANGE;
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
     * @param permission 权限项名，如 remove_member
     * @return 本次变更后该项是否开启；未在变更列表中时返回 null
     */
    public Boolean enabled(String permission) {
        if (permission == null) {
            return null;
        }
        for (BotPermissionChangeItem c : changes) {
            if (c != null && permission.equalsIgnoreCase(c.permission())) {
                return c.enabled();
            }
        }
        return null;
    }

    /**
     * @param permission 权限项名
     * @return 该项是否在本次变更中被开启
     */
    public boolean granted(String permission) {
        return Boolean.TRUE.equals(enabled(permission));
    }

    /**
     * @return 时间戳字符串
     */
    public String timestampAsString() {
        return timestamp == null ? null : String.valueOf(timestamp);
    }

    /**
     * 单个权限项的变更。
     *
     * @param permission remove_member / recall_others_message / at_all_members
     * @param enabled    变更后是否开启
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BotPermissionChangeItem(
            @JsonProperty("permission") String permission,
            @JsonProperty("enabled") Boolean enabled
    ) {
        /**
         * @return 变更后是否开启；缺省 false
         */
        public boolean isEnabled() {
            return Boolean.TRUE.equals(enabled);
        }
    }
}
