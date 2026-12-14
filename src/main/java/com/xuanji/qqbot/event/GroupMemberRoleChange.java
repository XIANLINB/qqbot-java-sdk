package com.xuanji.qqbot.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.xuanji.qqbot.model.group.BotPermissionItem;

import java.util.List;

/**
 * GROUP_MEMBER_ROLE_CHANGE：机器人在群内的角色发生变化（被设为/取消管理员）。
 * 被设为管理员时携带当前管理员权限快照（查询失败时为空数组）。
 * <p>
 * 官方 d（2026-12-11）：timestamp、group_openid、member_openid、op_member_openid、
 * member_role、previous_member_role、admin_permissions[]（permission、group_authorized）。
 * Intent：GROUP_AND_C2C_EVENT (1&lt;&lt;25)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GroupMemberRoleChange(
        @JsonProperty("group_openid") String groupOpenid,
        /** 被变更成员的 openid */
        @JsonProperty("member_openid") String memberOpenid,
        /** 操作者 openid */
        @JsonProperty("op_member_openid") String opMemberOpenid,
        /** 变更后角色：member / admin / owner */
        @JsonProperty("member_role") String memberRole,
        /** 变更前角色：member / admin / owner */
        @JsonProperty("previous_member_role") String previousMemberRole,
        /** 当前管理员权限快照；查询失败时为空 */
        @JsonProperty("admin_permissions") List<BotPermissionItem> adminPermissions,
        @JsonProperty("timestamp") Object timestamp,
        @JsonIgnore String eventEnvelopeId
) implements Event {
    /** 普通成员 */
    public static final String ROLE_MEMBER = "member";
    /** 管理员 */
    public static final String ROLE_ADMIN = "admin";
    /** 群主 */
    public static final String ROLE_OWNER = "owner";

    public GroupMemberRoleChange {
        adminPermissions = adminPermissions == null ? List.of() : List.copyOf(adminPermissions);
    }

    @Override
    public String eventId() {
        return eventEnvelopeId;
    }

    @Override
    public String type() {
        return EventType.GROUP_MEMBER_ROLE_CHANGE;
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
     * @return 操作者 openid
     */
    public String operatorOpenid() {
        return opMemberOpenid;
    }

    /**
     * @return 变更后是否管理员
     */
    public boolean isAdmin() {
        return ROLE_ADMIN.equalsIgnoreCase(memberRole);
    }

    /**
     * @return 变更后是否群主
     */
    public boolean isOwner() {
        return ROLE_OWNER.equalsIgnoreCase(memberRole);
    }

    /**
     * @param permission 权限项名，如 remove_member
     * @return 是否有该项且群主已授权；无此项返回 false
     */
    public boolean authorized(String permission) {
        if (permission == null) {
            return false;
        }
        for (BotPermissionItem item : adminPermissions) {
            if (item != null && permission.equalsIgnoreCase(item.permission())) {
                return item.authorized();
            }
        }
        return false;
    }

    /**
     * @return 时间戳字符串
     */
    public String timestampAsString() {
        return timestamp == null ? null : String.valueOf(timestamp);
    }
}
