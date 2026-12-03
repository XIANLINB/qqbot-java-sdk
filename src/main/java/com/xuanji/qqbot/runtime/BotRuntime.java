package com.xuanji.qqbot.runtime;

import com.xuanji.qqbot.QqBotOptions;
import com.xuanji.qqbot.api.GatewayApi;
import com.xuanji.qqbot.event.Events;
import com.xuanji.qqbot.http.TokenSource;
import com.xuanji.qqbot.ws.ConnectState;
import com.xuanji.qqbot.ws.ConnectionInfo;
import com.xuanji.qqbot.ws.GatewaySupervisor;

import java.util.Objects;

/**
 * Bot 的连接内核：只负责 WebSocket 网关的接入、状态与关闭，不掺业务。
 * <p>
 * 从 {@code Bot} 里拆出来，让「连接生命周期」与「门面/路由/领域 API」解耦：
 * 门面关心的是发消息、查资料，这里关心的是连上、掉线、重连、关闭。
 * 一般通过 {@code Bot.connectGateway(...)} / {@code Bot.connectionInfo()} 使用。
 */
public final class BotRuntime {

    private final QqBotOptions options;
    private final GatewayApi gatewayApi;
    private final TokenSource tokenSource;
    private final Events events;
    private final com.xuanji.qqbot.log.LogConfig logConfig;

    private volatile GatewaySupervisor supervisor;
    /** 是否以 webhook 方式接入（没有长连接） */
    private volatile boolean webhookMode;
    /** 关闭后的最终连接快照，避免 close() 后状态丢成「未启动」 */
    private volatile ConnectionInfo finalInfo;

    /**
     * @param options    配置
     * @param gatewayApi 网关 API
     * @param tokenSource token 来源
     * @param events     事件总线（供网关投递事件）
     */
    public BotRuntime(QqBotOptions options, GatewayApi gatewayApi, TokenSource tokenSource, Events events) {
        this(options, gatewayApi, tokenSource, events, null);
    }

    /**
     * @param options     配置
     * @param gatewayApi  网关 API
     * @param tokenSource token 来源
     * @param events      事件总线
     * @param logConfig   Bot 级日志配置；null 使用静态默认
     */
    public BotRuntime(QqBotOptions options, GatewayApi gatewayApi, TokenSource tokenSource, Events events,
                      com.xuanji.qqbot.log.LogConfig logConfig) {
        this.options = Objects.requireNonNull(options, "options");
        this.gatewayApi = Objects.requireNonNull(gatewayApi, "gatewayApi");
        this.tokenSource = Objects.requireNonNull(tokenSource, "tokenSource");
        this.events = Objects.requireNonNull(events, "events");
        this.logConfig = logConfig;
    }

    /**
     * 连接官方网关（自动重连）。
     *
     * @param intents   事件位，见 {@link com.xuanji.qqbot.event.Intents}
     * @param failFast  true=就绪前阻塞，失败抛异常；false=失败转后台退避重试
     * @param shard     WebSocket 分片 [index, num]，null 视为 [0,1]
     * @return 网关守护
     */
    public synchronized GatewaySupervisor connect(long intents, boolean failFast, int[] shard) {
        if (supervisor != null) {
            throw new IllegalStateException("网关已连接");
        }
        int[] effectiveShard = shard == null || shard.length != 2 ? new int[]{0, 1} : shard;
        GatewaySupervisor sup = new GatewaySupervisor(gatewayApi, tokenSource::accessToken, intents, events,
                effectiveShard, "websocket/" + options.credentials().appId(),
                options.connectListener(), logConfig);
        // 先登记再等待：startAndAwait 失败时会触发 onDead -> 后台重连，
        // 若此时还没登记，Bot.close() 将无法关闭这个孤儿守护，造成重复连接/事件。
        this.supervisor = sup;
        try {
            if (failFast) {
                sup.startAndAwait();
            } else {
                sup.startBackground();
            }
        } catch (RuntimeException e) {
            try {
                sup.close();
            } catch (RuntimeException ignored) {
                // 关闭失败不掩盖原始异常
            }
            this.supervisor = null;
            throw e;
        }
        return sup;
    }

    /**
     * 当前接入状态。
     *
     * @return 接入状态
     */
    public ConnectState state() {
        return info().state();
    }

    /**
     * 接入状态快照：状态 + 接入方式 + 最后断开原因 + 下次重连倒计时。
     *
     * @return 快照（永不返回 null）
     */
    public ConnectionInfo info() {
        GatewaySupervisor sup = supervisor;
        if (sup != null) {
            return sup.info();
        }
        ConnectionInfo last = finalInfo;
        if (last != null) {
            return last;
        }
        return webhookMode
                ? ConnectionInfo.webhook()
                : ConnectionInfo.notStarted(com.xuanji.qqbot.ws.AccessMode.WEBSOCKET);
    }

    /**
     * 标记为 webhook 接入：状态查询返回 WEBHOOK 而不是 NOT_STARTED。
     */
    public void markWebhookMode() {
        this.webhookMode = true;
    }

    /**
     * @return 是否 webhook 接入
     */
    public boolean isWebhookMode() {
        return webhookMode;
    }

    /**
     * 关闭网关连接并保留最终状态快照。
     */
    public void shutdown() {
        GatewaySupervisor sup = supervisor;
        if (sup != null) {
            try {
                sup.close();
            } catch (Exception ignored) {
                // 关闭失败不阻断后续清理
            }
            finalInfo = sup.info();
            supervisor = null;
        }
    }
}
