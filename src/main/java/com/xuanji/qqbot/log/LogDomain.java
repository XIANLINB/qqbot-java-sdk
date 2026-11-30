package com.xuanji.qqbot.log;

/**
 * 日志域：稳定、有限、可按域过滤或开关。
 * <p>
 * 输出形如 {@code [websocket/1905134745][OUT] 发送群消息 成功 [群=…][msg_id=…][cost=134ms]}。
 */
public enum LogDomain {
    /** 启动与装配 */
    BOOT("启动"),
    /** access_token 生命周期 */
    AUTH("鉴权"),
    /** WebSocket 网关 */
    WS("网关"),
    /** Webhook 回调 */
    HOOK("回调"),
    /** 事件接收与处理 */
    IN("接收"),
    /** 接口调用（发消息、群管理、菜单…） */
    OUT("调用"),
    /** 富媒体与素材 */
    MEDIA("媒体"),
    /** 主动动作（撤回、互动响应） */
    ACT("动作"),
    /** 慢处理告警 */
    SLOW("慢处理");

    private final String zh;

    LogDomain(String zh) {
        this.zh = zh;
    }

    /**
     * @return 中文名（给控制台展示用）
     */
    public String zh() {
        return zh;
    }
}
