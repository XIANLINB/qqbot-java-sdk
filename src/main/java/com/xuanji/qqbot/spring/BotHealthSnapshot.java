package com.xuanji.qqbot.spring;

import com.xuanji.qqbot.ws.ConnectState;
import com.xuanji.qqbot.ws.ConnectionInfo;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 与 Actuator 版本无关的健康快照：只算「状态名 + 明细」，由各版本的适配类翻译成
 * 各自的 {@code Health} 类型。
 * <p>
 * 判定规则：
 * <ul>
 *   <li>任一台 {@code CONNECTED} 或 {@code WEBHOOK} → {@code UP}</li>
 *   <li>全部在 {@code CONNECTING/RECONNECTING} → {@code OUT_OF_SERVICE}（标准状态，HTTP 503）</li>
 *   <li>有 {@code CLOSED}（被封禁/鉴权失效停止重连） → {@code DOWN}</li>
 *   <li>没有配置机器人 → {@code UNKNOWN}</li>
 * </ul>
 */
final class BotHealthSnapshot {
    /** 状态名，与 Actuator 的 Status 名称一致 */
    private final String status;
    /** 明细，键为机器人 tag */
    private final Map<String, Object> details;

    private BotHealthSnapshot(String status, Map<String, Object> details) {
        this.status = status;
        this.details = details;
    }

    /**
     * @param registry 多机器人注册表
     * @return 快照
     */
    static BotHealthSnapshot of(BotRegistry registry) {
        if (registry.all().isEmpty()) {
            Map<String, Object> only = new LinkedHashMap<>();
            only.put("reason", "未配置任何机器人");
            return new BotHealthSnapshot("UNKNOWN", only);
        }
        boolean anyHealthy = false;
        boolean anyClosed = false;
        Map<String, Object> details = new LinkedHashMap<>();
        for (BotRegistry.Entry e : registry.all()) {
            ConnectionInfo info = e.bot().connectionInfo();
            anyHealthy |= info.healthy();
            anyClosed |= info.state() == ConnectState.CLOSED;
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("name", e.displayName());
            one.put("mode", info.mode());
            one.put("state", info.state());
            if (info.lastCloseCode() > 0) {
                one.put("lastCloseCode", info.lastCloseCode());
            }
            if (info.nextRetryInMillis() != null) {
                one.put("nextRetryInMillis", info.nextRetryInMillis());
            }
            if (info.state() == ConnectState.CLOSED) {
                one.put("detail", info.detail());
            }
            details.put(e.tag(), one);
        }
        // 只要有一台进入 CLOSED（封禁/鉴权失效/停止重连），整体就不能报 UP：
        // 否则多机器人场景下，一台正常会掩盖另一台已经永久离线。
        String status = anyClosed ? "DOWN" : anyHealthy ? "UP" : "OUT_OF_SERVICE";
        return new BotHealthSnapshot(status, details);
    }

    /**
     * 就绪状态：只有全部机器人可正常收发事件才是 UP；
     * 建连/重连中返回 OUT_OF_SERVICE（Actuator 默认 HTTP 503），永久 CLOSED 返回 DOWN。
     *
     * @param registry 注册表
     * @return UP / OUT_OF_SERVICE / DOWN / UNKNOWN
     */
    static String readinessStatus(BotRegistry registry) {
        if (registry.all().isEmpty()) {
            return "UNKNOWN";
        }
        boolean outOfService = false;
        for (BotRegistry.Entry e : registry.all()) {
            String one = readinessOf(e.bot().connectionInfo().state());
            if ("DOWN".equals(one)) {
                return "DOWN";
            }
            if (!"UP".equals(one)) {
                outOfService = true;
            }
        }
        return outOfService ? "OUT_OF_SERVICE" : "UP";
    }

    /**
     * 单台机器人状态 → 就绪语义。
     *
     * @param state 连接状态
     * @return UP / OUT_OF_SERVICE / DOWN
     */
    static String readinessOf(ConnectState state) {
        return switch (state) {
            case CONNECTED, WEBHOOK -> "UP";
            case CLOSED -> "DOWN";
            case NOT_STARTED, CONNECTING, RECONNECTING -> "OUT_OF_SERVICE";
        };
    }

    /**
     * @return 状态名：UP / DOWN / OUT_OF_SERVICE / UNKNOWN
     */
    String status() {
        return status;
    }

    /**
     * @return 明细
     */
    Map<String, Object> details() {
        return details;
    }
}
