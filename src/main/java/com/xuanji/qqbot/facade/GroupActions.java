package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.api.GroupAdminApi;

/**
 * 群管理能力门面。方法较多时通过 {@link #api()} 取底层 API。
 */
public final class GroupActions {
    private final GroupAdminApi groupAdminApi;

    /**
     * @param groupAdminApi 群管理 API
     */
    public GroupActions(GroupAdminApi groupAdminApi) {
        this.groupAdminApi = groupAdminApi;
    }

    /**
     * @return 群管理 API（成员/禁言/黑名单/入群审批等）
     */
    public GroupAdminApi api() {
        return groupAdminApi;
    }
}
