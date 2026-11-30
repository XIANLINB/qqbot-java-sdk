package com.xuanji.qqbot.ws;

/**
 * 机器人的事件接入方式。
 */
public enum AccessMode {
    /** WebSocket 长连接（SDK 主动连接网关） */
    WEBSOCKET,
    /** Webhook 回调（平台主动推送到你的 HTTPS 地址） */
    WEBHOOK
}
