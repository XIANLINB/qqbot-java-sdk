package com.xuanji.qqbot.ws;

/**
 * 连接快照：一次查询拿到「状态 + 原因 + 重连信息」，供控制台/健康检查展示。
 * <p>
 * 相比如 {@link ConnectState} 只给一个枚举值，本快照额外提供：
 * <ul>
 *   <li>{@link #mode()} — WebSocket 还是 Webhook（webhook 模式没有长连接，别当掉线处理）</li>
 *   <li>{@link #detail()} — 人能看懂的中文说明，CLOSED 时说明停止原因</li>
 *   <li>{@link #lastCloseCode()} — 网关 close code（4009 续传 / 4006 重鉴权 / 4914 下架 / 4915 封禁…）</li>
 *   <li>{@link #nextRetryInMillis()} — 距离下次重连还有多久（无待重连时为 null）</li>
 * </ul>
 *
 * @param state             当前状态
 * @param mode              接入方式
 * @param sessionId         当前/最后会话 ID，未就绪时为 null
 * @param lastCloseReason   最后一次断开原因，从未断开为 null
 * @param lastCloseCode     最后一次网关 close code，非关闭帧场景为 -1
 * @param attempt           连续重连尝试次数（成功后归零）
 * @param nextRetryInMillis 距下次重连的毫秒数；无待执行重连时为 null
 * @param detail            中文说明
 */
public record ConnectionInfo(
        ConnectState state,
        AccessMode mode,
        String sessionId,
        WsCloseReason lastCloseReason,
        int lastCloseCode,
        int attempt,
        Long nextRetryInMillis,
        String detail
) {
    /**
     * 是否处于「正常工作」状态（含 webhook）。
     *
     * @return true 表示可以正常收发事件
     */
    public boolean healthy() {
        return state == ConnectState.CONNECTED || state == ConnectState.WEBHOOK;
    }

    /**
     * 是否处于「不可用且仍会自愈」状态。
     *
     * @return true 表示正在建连或重连
     */
    public boolean recovering() {
        return state == ConnectState.CONNECTING || state == ConnectState.RECONNECTING;
    }

    /**
     * 未启动快照（WebSocket 默认）。
     *
     * @param mode 接入方式
     * @return 快照
     */
    public static ConnectionInfo notStarted(AccessMode mode) {
        return new ConnectionInfo(ConnectState.NOT_STARTED, mode, null, null, -1, 0, null, "尚未发起连接");
    }

    /**
     * Webhook 快照。
     *
     * @return 快照
     */
    public static ConnectionInfo webhook() {
        return new ConnectionInfo(ConnectState.WEBHOOK, AccessMode.WEBHOOK, null, null, -1, 0, null,
                "Webhook 接入：由平台回调推送事件，无长连接");
    }
}
