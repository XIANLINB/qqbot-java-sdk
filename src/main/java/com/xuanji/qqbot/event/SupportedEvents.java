package com.xuanji.qqbot.event;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 旧版事件集合视图，仅保留兼容。
 *
 * @deprecated 用 {@link EventCatalog#subscribable()} 获取完整事件列表；本类的
 * {@link #C2C}/{@link #GROUP}/{@link #INTERACTION} 只是历史分组，不含频道域。
 */
@Deprecated
public final class SupportedEvents {
    /** 单聊事件 */
    public static final Set<String> C2C = Set.of(
            EventType.C2C_MESSAGE_CREATE,
            EventType.FRIEND_ADD,
            EventType.FRIEND_DEL,
            EventType.C2C_MSG_REJECT,
            EventType.C2C_MSG_RECEIVE
    );

    /** 群聊事件 */
    public static final Set<String> GROUP = Set.of(
            EventType.GROUP_AT_MESSAGE_CREATE,
            EventType.GROUP_MESSAGE_CREATE,
            EventType.GROUP_ADD_ROBOT,
            EventType.GROUP_DEL_ROBOT,
            EventType.GROUP_MEMBER_ADD,
            EventType.GROUP_MEMBER_REMOVE,
            EventType.GROUP_MSG_RECEIVE,
            EventType.GROUP_MSG_REJECT,
            EventType.SUBSCRIBE_MESSAGE_STATUS,
            EventType.GROUP_JOIN_REQUEST,
            // 2026-12-11 新增（intent 均为 1<<25，角色变更由群主/管理员操作触发）
            EventType.GROUP_BOT_PROACTIVE_MSG_CHANGE,
            EventType.GROUP_BOT_RECV_SCOPE_CHANGE,
            EventType.GROUP_MEMBER_ROLE_CHANGE,
            EventType.GROUP_BOT_PERMISSION_CHANGE
    );

    /** 互动事件 */
    public static final Set<String> INTERACTION = Set.of(
            EventType.INTERACTION_CREATE
    );

    private SupportedEvents() {
    }

    /**
     * @return 全部可订阅事件名（含频道域，来自 EventCatalog）
     */
    public static Set<String> all() {
        LinkedHashSet<String> s = new LinkedHashSet<>();
        for (EventCatalog.Descriptor d : EventCatalog.subscribable()) {
            s.add(d.type());
        }
        return s;
    }

    /**
     * @return WebSocket 默认 Intent 说明
     */
    public static String defaultIntentHint() {
        return "GROUP_AND_C2C_EVENT(1<<25) | GROUP_MEMBER_EVENT(1<<24) | INTERACTION(1<<26)";
    }
}
