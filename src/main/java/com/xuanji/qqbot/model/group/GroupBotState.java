package com.xuanji.qqbot.model.group;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 机器人群内状态。GET /v2/groups/{group_openid}/bot_state
 * <p>
 * 2026-12-11 起响应新增 admin_permissions：机器人管理员权限项及群主授权状态，
 * 固定 3 项（remove_member / recall_others_message / at_all_members）。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GroupBotState(
        @JsonProperty("member_openid") String memberOpenid,
        @JsonProperty("joined_at") String joinedAt,
        @JsonProperty("allow_proactive_msg") Boolean allowProactiveMsg,
        /** all / only_mention / mention_and_context */
        @JsonProperty("recv_msg_setting") String recvMsgSetting,
        /** member-普通成员 / owner-群主 / admin-管理员 */
        @JsonProperty("member_role") String memberRole,
        /** 机器人管理员权限项及群主授权状态（2026-12-11 新增） */
        @JsonProperty("admin_permissions") List<BotPermissionItem> adminPermissions
) {
    public GroupBotState {
        adminPermissions = adminPermissions == null ? List.of() : List.copyOf(adminPermissions);
    }

    /**
     * 兼容旧构造（无 admin_permissions）。
     *
     * @param memberOpenid       机器人的 openid
     * @param joinedAt           入群时间
     * @param allowProactiveMsg  是否接收主动推送
     * @param recvMsgSetting     接收消息设置
     * @param memberRole         群成员角色
     */
    public GroupBotState(String memberOpenid, String joinedAt, Boolean allowProactiveMsg,
                         String recvMsgSetting, String memberRole) {
        this(memberOpenid, joinedAt, allowProactiveMsg, recvMsgSetting, memberRole, null);
    }

    /**
     * @param permission 权限项名，如 remove_member
     * @return 是否具备该项且群主已授权；无此项返回 false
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
     * @return 是否群管理员
     */
    public boolean isAdmin() {
        return "admin".equalsIgnoreCase(memberRole);
    }

    /**
     * @return 是否接收全部群消息
     */
    public boolean receivesAllMessages() {
        return "all".equalsIgnoreCase(recvMsgSetting);
    }
}
