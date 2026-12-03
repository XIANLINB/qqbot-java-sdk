package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.Bot;
import com.xuanji.qqbot.api.GroupAdminApi;

/**
 * 群管理能力门面。方法较多时通过 {@link #api()} 取底层 API。
 */
public final class GroupActions {
    private final Bot bot;

    /**
     * @param bot 所属机器人
     */
    public GroupActions(Bot bot) {
        this.bot = bot;
    }

    /**
     * @return 群管理 API（成员/禁言/黑名单/入群审批等）
     */
    public GroupAdminApi api() {
        return bot.group();
    }
}
