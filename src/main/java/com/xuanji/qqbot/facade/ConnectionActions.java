package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.event.Subscriptions;
import com.xuanji.qqbot.runtime.BotRuntime;
import com.xuanji.qqbot.ws.ConnectState;
import com.xuanji.qqbot.ws.ConnectionInfo;
import com.xuanji.qqbot.ws.GatewaySupervisor;

import java.util.Objects;

/**
 * 连接生命周期门面：建连、状态快照、关闭。
 */
public final class ConnectionActions {
    private final BotRuntime runtime;
    private final Subscriptions subscriptions;
    private final Runnable closeAction;

    /**
     * @param runtime       连接内核
     * @param subscriptions 运行时订阅（记录协议 intents）
     * @param closeAction   完整机器人关闭动作（由装配层注入）
     */
    public ConnectionActions(BotRuntime runtime, Subscriptions subscriptions, Runnable closeAction) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
        this.closeAction = Objects.requireNonNull(closeAction, "closeAction");
    }

    /**
     * @param intents 事件位
     * @return 网关守护
     */
    public GatewaySupervisor connect(long intents) {
        return connect(intents, true, null);
    }

    /**
     * @param intents  事件位
     * @param failFast 首连失败是否抛出
     * @return 网关守护
     */
    public GatewaySupervisor connect(long intents, boolean failFast) {
        return connect(intents, failFast, null);
    }

    /**
     * @param intents  事件位
     * @param failFast 首连失败是否抛出
     * @param shard    分片 [index, num]
     * @return 网关守护
     */
    public GatewaySupervisor connect(long intents, boolean failFast, int[] shard) {
        subscriptions.setIntents(intents);
        return runtime.connect(intents, failFast, shard);
    }

    /**
     * @return 当前状态
     */
    public ConnectState state() {
        return runtime.state();
    }

    /**
     * @return 状态快照
     */
    public ConnectionInfo info() {
        return runtime.info();
    }

    /**
     * @return 是否 webhook 接入
     */
    public boolean isWebhookMode() {
        return runtime.isWebhookMode();
    }

    /**
     * 关闭机器人（含网关、事件 drain、HTTP 通道）。
     */
    public void close() {
        closeAction.run();
    }
}
