package com.xuanji.qqbot.ws;

/**
 * 机器人接入状态（WebSocket / Webhook 两种接入方式共用）。
 * <p>
 * 状态迁移（WebSocket）：
 * <pre>
 * NOT_STARTED ──connect──▶ CONNECTING ──READY/RESUMED──▶ CONNECTED
 *                              │                          │
 *                              │（首连失败，退避重试）      │（断开）
 *                              └──────────◀───────────────┘
 *                                         RECONNECTING ──▶ CONNECTED
 * 任意态 ──close()/被网关拒绝(4914/4915)──▶ CLOSED
 * </pre>
 * Webhook 接入恒为 {@link #WEBHOOK}；CLOSED 的<b>原因</b>不在枚举里，
 * 用 {@link ConnectionInfo#detail()} 与 {@link ConnectionInfo#lastCloseCode()} 查看。
 */
public enum ConnectState {
    /** 尚未发起连接（从未调用 connectGateway，也未标记 webhook） */
    NOT_STARTED,
    /** 建立连接中（握手/鉴权/等待 READY），含首连失败后的退避重试 */
    CONNECTING,
    /** 已连接且 READY 或 RESUMED 完成 */
    CONNECTED,
    /** 曾经连接成功过，当前断开并正在退避重连 */
    RECONNECTING,
    /** Webhook 接入：没有长连接，正常状态即此值（不是掉线） */
    WEBHOOK,
    /** 已停止且不会再重连：主动 close，或被网关拒绝（下架/封禁/无效鉴权） */
    CLOSED
}
