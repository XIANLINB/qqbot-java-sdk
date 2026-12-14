package com.xuanji.qqbot.model.group;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 机器人管理员权限项及群主授权状态。
 * <p>
 * 官方 BotPermissionItem：用于「获取机器人群内状态」的 admin_permissions，
 * 以及 GROUP_MEMBER_ROLE_CHANGE 事件的管理员权限快照。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BotPermissionItem(
        /** 权限项：remove_member / recall_others_message / at_all_members */
        @JsonProperty("permission") String permission,
        /** 群主是否授权机器人使用该项 */
        @JsonProperty("group_authorized") Boolean groupAuthorized
) {
    /** 移除群成员 */
    public static final String REMOVE_MEMBER = "remove_member";
    /** 撤回他人消息 */
    public static final String RECALL_OTHERS_MESSAGE = "recall_others_message";
    /** {@code @全体成员} */
    public static final String AT_ALL_MEMBERS = "at_all_members";

    /**
     * @return 群主是否已授权；缺省 false
     */
    public boolean authorized() {
        return Boolean.TRUE.equals(groupAuthorized);
    }
}
