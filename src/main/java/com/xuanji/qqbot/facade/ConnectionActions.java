package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.Bot;
import com.xuanji.qqbot.ws.ConnectState;
import com.xuanji.qqbot.ws.ConnectionInfo;
import com.xuanji.qqbot.ws.GatewaySupervisor;

/**
 * 连接生命周期门面：建连、状态快照、关闭。
 */
public final class ConnectionActions {
    private final Bot bot;

    /**
     * @param bot 所属机器人
     */
    public ConnectionActions(Bot bot) {
        this.bot = bot;
    }

    /**
     * @param intents 事件位
     * @return 网关守护
     */
    public GatewaySupervisor connect(long intents) {
        return bot.connectGateway(intents);
    }

    /**
     * @param intents  事件位
     * @param failFast 首连失败是否抛出
     * @return 网关守护
     */
    public GatewaySupervisor connect(long intents, boolean failFast) {
        return bot.connectGateway(intents, failFast);
    }

    /**
     * @return 当前状态
     */
    public ConnectState state() {
        return bot.connectState();
    }

    /**
     * @return 状态快照
     */
    public ConnectionInfo info() {
        return bot.connectionInfo();
    }

    /**
     * 关闭机器人（含网关、事件 drain、HTTP 通道）。
     */
    public void close() {
        bot.close();
    }
}
