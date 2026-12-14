package com.xuanji.qqbot.ws;

import com.xuanji.qqbot.api.GatewayApi;
import com.xuanji.qqbot.event.Events;
import com.xuanji.qqbot.log.LogDomain;
import com.xuanji.qqbot.log.SdkLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * 网关连接守护。
 * <p>
 * 断线/心跳超时/错误后指数退避重连；有 session_id+seq 时 Resume，否则 Identify。
 * 重连会重新取 access_token，避免长期运行后凭证过期。
 * <p>
 * 按官方 WebSocket 错误码表决策（见 decide）：
 * 4009/4008 可 Resume；op=9（无效会话）/4006/4007/4900~4913 丢弃会话改 Identify；
 * 4914/4915（下架/封禁）及 4001/4002/4010~4014 停止重连。
 */
public final class GatewaySupervisor implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(GatewaySupervisor.class);
    /** READY 等待超时 */
    private static final long READY_TIMEOUT_SECONDS = 30;

    private final GatewayApi gatewayApi;
    private final Supplier<String> tokenSupplier;
    private volatile long intents;
    private final Events events;
    private final int[] shard;
    /** 日志标识基底：websocket/appId */
    private final String botTagBase;
    /** 连接生命周期监听；null 表示不监听 */
    private final ConnectListener connectListener;
    /** Bot 级日志配置；null 使用静态默认 */
    private final com.xuanji.qqbot.log.LogConfig logConfig;

    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final AtomicBoolean stopped = new AtomicBoolean(false);
    private final AtomicInteger attempt = new AtomicInteger(0);
    /** 4014 自动降级过一次，避免反复降级/重连 */
    private final java.util.concurrent.atomic.AtomicBoolean degraded =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    /** 是否已发起过建连（区分 NOT_STARTED 与 CONNECTING） */
    private volatile boolean started;
    /** 是否成功连上过（区分「首连重试」CONNECTING 与「断线重连」RECONNECTING） */
    private volatile boolean everConnected;
    /** 最后一次断开原因与 close code（供 ConnectionInfo 展示） */
    private volatile WsCloseReason lastCloseReason;
    private volatile int lastCloseCode = -1;
    /** 是否由本地 close() 主动关闭 */
    private volatile boolean closedLocally;
    private final AtomicReference<GatewayConnection.SessionState> session =
            new AtomicReference<>(new GatewayConnection.SessionState(null, -1));
    private final AtomicReference<GatewayConnection> current = new AtomicReference<>();
    private final ScheduledExecutorService reconnectScheduler;
    private final ExecutorService reconnectWorker;
    /** 网关 HttpClient：跨重连复用，避免每次 open 新建 selector 线程/连接池 */
    private final java.net.http.HttpClient wsClient = java.net.http.HttpClient.newBuilder()
            .version(java.net.http.HttpClient.Version.HTTP_1_1)
            .build();
    private volatile ScheduledFuture<?> pendingReconnect;

    /**
     * @param gatewayApi 网关 API
     * @param accessToken 固定 token（不推荐长期用）
     * @param intents 事件位
     * @param events 事件总线
     */
    public GatewaySupervisor(GatewayApi gatewayApi, String accessToken, long intents, Events events) {
        this(gatewayApi, () -> accessToken, intents, events, new int[]{0, 1}, "websocket", null);
    }

    /**
     * @param gatewayApi 网关 API
     * @param tokenSupplier 每次连接获取 token
     * @param intents 事件位
     * @param events 事件总线
     */
    public GatewaySupervisor(GatewayApi gatewayApi, Supplier<String> tokenSupplier,
                             long intents, Events events) {
        this(gatewayApi, tokenSupplier, intents, events, new int[]{0, 1}, "websocket", null);
    }

    /**
     * @param gatewayApi 网关 API
     * @param tokenSupplier token 供应
     * @param intents 事件位
     * @param events 事件总线
     * @param shard 分片 [index, num]，通常 [0,1]
     * @param botTagBase 日志标识基底（websocket/appId）
     */
    public GatewaySupervisor(GatewayApi gatewayApi, Supplier<String> tokenSupplier,
                             long intents, Events events, int[] shard, String botTagBase,
                             ConnectListener connectListener) {
        this(gatewayApi, tokenSupplier, intents, events, shard, botTagBase, connectListener, null);
    }

    /**
     * @param gatewayApi 网关 API
     * @param tokenSupplier token 供应
     * @param intents 事件位
     * @param events 事件总线
     * @param shard 分片 [index, num]，通常 [0,1]
     * @param botTagBase 日志标识基底（websocket/appId）
     * @param connectListener 连接生命周期监听
     * @param logConfig Bot 级日志配置；null 使用静态默认
     */
    public GatewaySupervisor(GatewayApi gatewayApi, Supplier<String> tokenSupplier,
                             long intents, Events events, int[] shard, String botTagBase,
                             ConnectListener connectListener,
                             com.xuanji.qqbot.log.LogConfig logConfig) {
        this.gatewayApi = gatewayApi;
        this.tokenSupplier = tokenSupplier;
        this.intents = intents;
        this.events = events;
        this.shard = shard;
        this.botTagBase = botTagBase;
        this.connectListener = connectListener;
        this.logConfig = logConfig;
        this.reconnectScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Bot-ws-reconnect-timer");
            t.setDaemon(true);
            return t;
        });
        this.reconnectWorker = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Bot-ws-reconnect");
            t.setDaemon(true);
            return t;
        });
    }

    /** 官方 close code → 重连策略。 */
    enum Action {
        /** 保持会话，Resume 续传 */
        RESUME,
        /** 丢弃会话，重新 Identify */
        IDENTIFY,
        /** 停止重连（配置/权限/封禁类错误，重试无意义） */
        STOP
    }

    /**
     * 按断开原因 + 官方关闭码决策。
     *
     * @param reason    本地判定的断开原因
     * @param closeCode 服务端关闭码，-1 表示无（op7/op9/心跳超时/网络错误）
     * @return RESUME / IDENTIFY / STOP
     */
    static Action decide(WsCloseReason reason, int closeCode) {
        // op=9 是服务端明确通知「这个 session 作废」，此时没有关闭帧（closeCode=-1），
        // 若按 -1 → RESUME 就会把同一个 session_id 原样带去 Resume，形成永久 Resume 循环。
        if (reason == WsCloseReason.INVALID_SESSION) {
            return Action.IDENTIFY;
        }
        return decide(closeCode);
    }

    /**
     * 按官方 WebSocket 错误码表决策。
     *
     * @param closeCode 服务端关闭码，-1 表示无（op7/op9/心跳超时/网络错误）
     * @return RESUME / IDENTIFY / STOP
     */
    static Action decide(int closeCode) {
        if (closeCode < 0) {
            return Action.RESUME;
        }
        return switch (closeCode) {
            case 4009, 4008 -> Action.RESUME;
            case 4006, 4007 -> Action.IDENTIFY;
            case 4914, 4915, 4001, 4002, 4010, 4011, 4012, 4013, 4014 -> Action.STOP;
            default -> closeCode >= 4900 && closeCode <= 4913 ? Action.IDENTIFY : Action.RESUME;
        };
    }

    private static String describe(int closeCode) {
        return switch (closeCode) {
            case 4001 -> "无效的 opcode";
            case 4002 -> "无效的 payload";
            case 4006 -> "无效的 session id";
            case 4007 -> "seq 错误";
            case 4008 -> "发送过快";
            case 4009 -> "连接过期";
            case 4010 -> "无效的 shard";
            case 4011 -> "guild 过多需分片";
            case 4012 -> "无效的 version";
            case 4013 -> "无效的 intent";
            case 4014 -> "intent 无权限（官方默认只开放 GUILDS / GUILD_MEMBERS / PUBLIC_GUILD_MESSAGES；"
                    + "其余如 GUILD_MESSAGES、FORUMS_EVENT 需先在开放平台申请。"
                    + "请把 xuanji.bots[].subscribe-all 改成 false，用 intents 只列出已获授权的位）";
            case 4914 -> "机器人已下架（仅沙箱可用）";
            case 4915 -> "机器人已封禁";
            default -> "";
        };
    }

    /** 建立首连并阻塞至 READY/RESUMED（30s 超时）；失败抛异常（fail-fast）。 */
    public GatewayConnection startAndAwait() {
        GatewayConnection conn = connectOnce();
        if (!awaitReady(conn)) {
            throw new com.xuanji.qqbot.exception.QqBotException("网关就绪失败（30s 超时）");
        }
        return conn;
    }

    /**
     * 建立首连但不阻塞：连接放到重连 worker 后台执行，失败/超时进入退避重试，
     * 应用启动不会被网络状况拖住。
     *
     * @return 总是 null（连接由后台 worker 建立，用 {@link #state()} / {@link #info()} 查进度）
     */
    public GatewayConnection startBackground() {
        started = true;
        reconnectWorker.submit(() -> {
            try {
                GatewayConnection conn = connectOnce();
                awaitReady(conn);
            } catch (Exception e) {
                log.warn("[{}] 首连失败，转入后台重试: {}", botTagBase, e.getMessage());
                if (!closed.get() && !stopped.get()) {
                    scheduleReconnect();
                }
            }
        });
        return null;
    }

    /** 等待就绪（30s 超时）；成功刷新 session，失败标记连接死亡并触发重连调度。 */
    private boolean awaitReady(GatewayConnection conn) {
        try {
            GatewayConnection.Ready r = conn.awaitReady()
                    .orTimeout(READY_TIMEOUT_SECONDS, TimeUnit.SECONDS).join();
            session.set(new GatewayConnection.SessionState(r.sessionId(), r.seq()));
            int retried = attempt.get();
            attempt.set(0);
            everConnected = true;
            SdkLog.of(log, LogDomain.WS, botTagBase, logConfig)
                    .field("会话", r.sessionId())
                    .field("seq", r.seq())
                    .field("会话类型", r.fresh() ? "新建" : "续传")
                    .field("重连次数", retried == 0 ? null : retried)
                    .success(retried == 0 ? "网关就绪" : "网关恢复");
            if (connectListener != null) {
                connectListener.onConnected(r.sessionId());
            }
            return true;
        } catch (Exception e) {
            log.warn("[{}] 网关就绪失败: {}", botTagBase, e.getMessage());
            try {
                conn.markDead(WsCloseReason.READY_TIMEOUT);
            } catch (Exception ignored) {
                // 忽略
            }
            return false;
        }
    }

    private GatewayConnection connectOnce() {
        if (closed.get() || stopped.get()) {
            throw new com.xuanji.qqbot.exception.QqBotException("网关已关闭，取消建连");
        }
        started = true;
        String url = GatewayConnection.resolveUrl(gatewayApi);
        GatewayConnection.SessionState restore = session.get();
        boolean canResume = restore != null && restore.sessionId() != null;
        log.info("[{}] 连接网关 url={} resume={}", botTagBase, url, canResume);
        GatewayConnection conn = GatewayConnection.open(
                url, tokenSupplier.get(), intents, events, shard, canResume ? restore : null,
                botTagBase, wsClient, this::onDead
        );
        if (closed.get() || stopped.get()) {
            // close() 在握手期间发生：不要把这个已建立的连接登记成孤儿。
            conn.close();
            throw new com.xuanji.qqbot.exception.QqBotException("网关已关闭，放弃握手完成的连接");
        }
        current.set(conn);
        return conn;
    }

    private void onDead(GatewayConnection.Disconnect d) {
        if (closed.get()) {
            return;
        }
        lastCloseReason = d.reason();
        lastCloseCode = d.closeCode();
        if (connectListener != null) {
            try {
                connectListener.onDisconnected(d.reason(), d.closeCode());
            } catch (RuntimeException e) {
                log.warn("[{}] ConnectListener.onDisconnected 异常，已忽略: {}",
                        botTagBase, e.toString());
            }
        }
        if (d.closeCode() == 4014 && !degraded.get()) {
            long sanitized = com.xuanji.qqbot.event.Intents.maskDefaultOpen(intents);
            if (sanitized != 0 && sanitized != intents) {
                degraded.set(true);
                intents = sanitized;
                SdkLog.of(log, LogDomain.WS, botTagBase, logConfig)
                        .field("close", 4014)
                        .field("降级为", com.xuanji.qqbot.event.Intents.names(sanitized).toString())
                        .errCode(4014, null, "Identify 被拒：带了无权限的 intents。"
                                + "已自动降级为官方默认开放的位（"
                                + com.xuanji.qqbot.event.Intents.names(sanitized)
                                + "）重新连接；要恢复完整事件请先在开放平台申请对应权限")
                        .warn("网关连接");
                session.set(new GatewayConnection.SessionState(null, -1));
                scheduleReconnect();
                return;
            }
        }
        Action action = decide(d.reason(), d.closeCode());
        if (action == Action.STOP) {
            stopped.set(true);
            SdkLog.of(log, LogDomain.WS, botTagBase, logConfig)
                    .field("close", d.closeCode())
                    .field("原因", describe(d.closeCode()))
                    .errCode(null, null, "机器人可能已被下架/封禁或鉴权失效，已停止重连，请检查机器人状态与配置")
                    .error("网关连接");
            return;
        }
        if (action == Action.IDENTIFY) {
            if (d.reason() == WsCloseReason.INVALID_SESSION) {
                log.warn("[{}] op=9 会话无效，丢弃 session_id，重连后重新 Identify", botTagBase);
            } else {
                log.warn("[{}] close={} {}，丢弃会话，重连后重新 Identify",
                        botTagBase, d.closeCode(), describe(d.closeCode()));
            }
        }
        session.set(sessionAfterClose(action, session.get(), current.get()));
        scheduleReconnect();
    }

    /**
     * 关闭后应保留的会话快照。
     * <p>
     * IDENTIFY 必须返回空会话；RESUME 只在死亡连接确实拿到过 session_id 时刷新，
     * 否则保留上一轮的可用会话（握手期断开不能清空 session）。
     */
    static GatewayConnection.SessionState sessionAfterClose(Action action,
                                                            GatewayConnection.SessionState previous,
                                                            GatewayConnection conn) {
        if (action == Action.IDENTIFY) {
            // 关键：不能被 conn.snapshot() 覆盖回旧 session，否则会无限 Resume。
            return new GatewayConnection.SessionState(null, -1);
        }
        if (action == Action.RESUME && conn != null) {
            GatewayConnection.SessionState snap = conn.snapshot();
            if (snap != null && snap.sessionId() != null) {
                return snap;
            }
        }
        return previous;
    }

    private void scheduleReconnect() {
        if (closed.get() || stopped.get()) {
            return;
        }
        if (pendingReconnect != null && !pendingReconnect.isDone()) {
            return;
        }
        int n = attempt.incrementAndGet();
        if (connectListener != null) {
            try {
                connectListener.onReconnecting(n);
            } catch (RuntimeException e) {
                log.warn("[{}] ConnectListener.onReconnecting 异常，已忽略: {}",
                        botTagBase, e.toString());
            }
        }
        long delayMs = backoffMs(n);
        SdkLog.of(log, LogDomain.WS, botTagBase, logConfig)
                .field("第几次", n)
                .field("等待", delayMs + "ms")
                .warn("安排重连");
        pendingReconnect = reconnectScheduler.schedule(
                () -> reconnectWorker.submit(this::reconnectNow),
                delayMs, TimeUnit.MILLISECONDS);
    }

    private void reconnectNow() {
        if (closed.get() || stopped.get()) {
            return;
        }
        GatewayConnection old = current.getAndSet(null);
        if (old != null) {
            try {
                old.close();
            } catch (Exception ignored) {
                // 忽略
            }
        }
        try {
            GatewayConnection conn = connectOnce();
            awaitReady(conn);
        } catch (Exception e) {
            log.warn("[{}] 网关重连失败: {}", botTagBase, e.getMessage());
            if (!closed.get() && !stopped.get()) {
                scheduleReconnect();
            }
        }
    }

    static long backoffMs(int attempt) {
        int exp = Math.min(Math.max(attempt - 1, 0), 6);
        long base = 1000L << exp;
        long delay = Math.min(base, 60_000L);
        return delay + (long) (Math.random() * 300);
    }

    /**
     * @return 当前连接，可能为 null
     */
    public GatewayConnection current() {
        return current.get();
    }

    /**
     * @return 用于 Resume 的 session_id + seq 快照
     */
    public GatewayConnection.SessionState session() {
        return session.get();
    }

    /**
     * @return 当前状态（CLOSED 的具体原因见 {@link #info()}）
     */
    public ConnectState state() {
        if (closed.get() || stopped.get()) {
            return ConnectState.CLOSED;
        }
        if (!started) {
            return ConnectState.NOT_STARTED;
        }
        GatewayConnection c = current.get();
        boolean alive = c != null && !c.isClosed();
        if (alive) {
            CompletableFuture<GatewayConnection.Ready> r = c.awaitReady();
            if (r.isDone() && !r.isCompletedExceptionally()) {
                return ConnectState.CONNECTED;
            }
            return ConnectState.CONNECTING;
        }
        // 没连上：首连失败叫 CONNECTING，连过之后再断叫 RECONNECTING
        return everConnected ? ConnectState.RECONNECTING : ConnectState.CONNECTING;
    }

    /**
     * 连接快照：状态 + 原因 + 重连信息。
     *
     * @return 快照
     */
    public ConnectionInfo info() {
        ConnectState st = state();
        GatewayConnection.SessionState ss = session.get();
        String sessionId = ss == null ? null : ss.sessionId();
        Long retryIn = null;
        ScheduledFuture<?> pending = pendingReconnect;
        if (pending != null && !pending.isDone() && !pending.isCancelled()) {
            try {
                retryIn = Math.max(pending.getDelay(TimeUnit.MILLISECONDS), 0L);
            } catch (RuntimeException ignored) {
                // 取不到就算了
            }
        }
        return new ConnectionInfo(st, AccessMode.WEBSOCKET, sessionId, lastCloseReason, lastCloseCode,
                attempt.get(), retryIn, describeState(st));
    }

    private String describeState(ConnectState st) {
        String close = lastCloseCode > 0 ? "（close=" + lastCloseCode + " " + describe(lastCloseCode) + "）" : "";
        return switch (st) {
            case NOT_STARTED -> "尚未发起连接";
            case CONNECTING -> everConnected ? "正在重新建连" : "正在建立连接" + close;
            case CONNECTED -> "已连接，事件正常接收";
            case RECONNECTING -> "连接已断开，正在退避重连" + close;
            case WEBHOOK -> "Webhook 接入：由平台回调推送事件，无长连接";
            case CLOSED -> closedLocally
                    ? "已由本地主动关闭，不再重连"
                    : "已停止且不会重连：被网关拒绝" + close + "，请检查机器人状态（下架/封禁/鉴权）";
        };
    }

    @Override
    public void close() {
        closedLocally = true;
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        if (pendingReconnect != null) {
            pendingReconnect.cancel(false);
        }
        GatewayConnection c = current.getAndSet(null);
        if (c != null) {
            try {
                c.close();
            } catch (Exception ignored) {
                // 忽略
            }
        }
        reconnectScheduler.shutdownNow();
        reconnectWorker.shutdownNow();
        if (wsClient instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception ignored) {
                // JDK 17 上 HttpClient 不可关闭；21+ 尽力释放 selector
            }
        }
    }
}
