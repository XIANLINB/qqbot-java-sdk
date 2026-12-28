package com.xuanji.qqbot.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.xuanji.qqbot.json.Json;
import com.xuanji.qqbot.log.LogDomain;
import com.xuanji.qqbot.log.SdkLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Constructor;
import java.lang.reflect.RecordComponent;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * 轻量事件总线：不扫描注解，只显式注册。
 * 支持按事件类型字符串或具体 Class 订阅；Webhook/WS 均通过 {@link #dispatchEnvelope} 注入。
 */
public final class Events {
    private static final Logger log = LoggerFactory.getLogger(Events.class);
    /** 事件名 -> 解码器；新增事件只注册，不改 switch */
    private static final Map<String, EventDecoder> DECODERS = new ConcurrentHashMap<>();

    static {
        registerDefaults();
    }

    private final Executor executor;
    private final Subscriptions subscriptions;
    private final List<Consumer<? super Event>> anyListeners = new CopyOnWriteArrayList<>();
    private final Map<String, List<Consumer<? super Event>>> byType = new ConcurrentHashMap<>();
    private final Map<Class<?>, List<Consumer<? super Event>>> byClass = new ConcurrentHashMap<>();
    private volatile EventDeduplicator deduplicator = new EventDeduplicator();
    /** 事件拦截器链（按 order 升序） */
    private final List<EventInterceptor> interceptors = new CopyOnWriteArrayList<>();
    /** 已提交但尚未执行完的事件数（含排队）；用于优雅停机 drain */
    private final java.util.concurrent.atomic.AtomicInteger pending = new java.util.concurrent.atomic.AtomicInteger();
    private final Object idleLock = new Object();
    /** 当前线程是否正在执行事件回调（避免 handler 内 close 时等待自己） */
    private final ThreadLocal<Boolean> inEventThread = new ThreadLocal<>();
    /** 日志与事件来源标识，如 websocket/1905134745/落落 */
    private volatile String botTag = "";
    /** 是否打印原始报文（yml: xuanji.debug.raw-payload），默认关闭，避免消息正文/openid 落盘 */
    private volatile boolean logRawPayload = false;
    /** Bot 级日志配置；null 表示使用 SdkLog 静态默认 */
    private volatile com.xuanji.qqbot.log.LogConfig logConfig;

    /**
     * @param executor 事件回调线程池；null 表示调用线程同步执行
     */
    public Events(Executor executor) {
        this(executor, new Subscriptions());
    }

    /**
     * @param executor      事件回调线程池；null 表示调用线程同步执行
     * @param subscriptions 运行时订阅开关
     */
    public Events(Executor executor, Subscriptions subscriptions) {
        this(executor, subscriptions, null);
    }

    /**
     * @param executor      事件回调线程池；null 表示调用线程同步执行
     * @param subscriptions 运行时订阅开关
     * @param logConfig     Bot 级日志配置；null 使用静态默认
     */
    public Events(Executor executor, Subscriptions subscriptions,
                  com.xuanji.qqbot.log.LogConfig logConfig) {
        this.executor = executor;
        this.subscriptions = subscriptions == null ? new Subscriptions() : subscriptions;
        this.logConfig = logConfig;
    }

    /**
     * @return 运行时订阅开关
     */
    public Subscriptions subscriptions() {
        return subscriptions;
    }

    /**
     * 替换去重实现（如跨实例 Redis/JDBC）。
     *
     * @param deduplicator 去重器；null 恢复默认内存实现
     */
    public void setDeduplicator(EventDeduplicator deduplicator) {
        this.deduplicator = deduplicator == null ? new EventDeduplicator() : deduplicator;
    }

    /**
     * 设置机器人标识（方式/appId/名称），用于事件日志前缀。
     *
     * @param tag 如 websocket/1905134745/落落
     */
    public void setBotTag(String tag) {
        this.botTag = tag == null ? "" : tag;
    }

    /**
     * @return 当前机器人标识
     */
    public String botTag() {
        return botTag;
    }

    /**
     * 是否打印原始报文（WS 与 Webhook 统一在此输出）。
     *
     * @param enabled true 打印
     */
    public void setLogRawPayload(boolean enabled) {
        this.logRawPayload = enabled;
    }

    /**
     * 设置 Bot 级日志配置。
     *
     * @param config 配置；null 表示回退静态默认
     */
    public void setLogConfig(com.xuanji.qqbot.log.LogConfig config) {
        this.logConfig = config;
    }

    /**
     * @return Bot 级日志配置，可能为 null
     */
    public com.xuanji.qqbot.log.LogConfig logConfig() {
        return logConfig;
    }

    /**
     * @return 当前是否打印原始报文（OUT 侧 ApiCall 同步读取此开关）
     */
    public boolean logRawPayload() {
        return logRawPayload;
    }

    /**
     * 按官方事件名订阅。
     *
     * @param eventType 如 EventType.GROUP_AT_MESSAGE_CREATE
     * @param handler   回调
     * @return this
     */
    public Events on(String eventType, Consumer<? super Event> handler) {
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(handler, "handler");
        byType.computeIfAbsent(eventType, k -> new CopyOnWriteArrayList<>()).add(handler);
        return this;
    }

    /**
     * 按具体事件 Class 订阅（类型安全）。
     *
     * @param type    事件类，如 GroupAtMessageCreate.class
     * @param handler 回调
     * @param <T>     事件类型
     * @return this
     */
    public <T extends Event> Events on(Class<T> type, Consumer<? super T> handler) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(handler, "handler");
        @SuppressWarnings("unchecked")
        Consumer<? super Event> erased = (Consumer<? super Event>) handler;
        byClass.computeIfAbsent(type, k -> new CopyOnWriteArrayList<>()).add(erased);
        return this;
    }

    /**
     * 类型安全快捷订阅：单聊消息。
     *
     * @param handler 回调
     * @return this
     */
    public Events onC2cMessageCreate(Consumer<C2cMessageCreate> handler) {
        return on(C2cMessageCreate.class, handler);
    }

    /**
     * 类型安全快捷订阅：群 @ 消息。
     *
     * @param handler 回调
     * @return this
     */
    public Events onGroupAtMessageCreate(Consumer<GroupAtMessageCreate> handler) {
        return on(GroupAtMessageCreate.class, handler);
    }

    /**
     * 类型安全快捷订阅：群全量消息。
     *
     * @param handler 回调
     * @return this
     */
    public Events onGroupMessageCreate(Consumer<GroupMessageCreate> handler) {
        return on(GroupMessageCreate.class, handler);
    }

    /**
     * 类型安全快捷订阅：频道消息。
     *
     * @param handler 回调
     * @return this
     */
    public Events onChannelMessageCreate(Consumer<ChannelMessageEvent> handler) {
        return on(ChannelMessageEvent.class, handler);
    }

    /**
     * 类型安全快捷订阅：频道消息删除。
     *
     * @param handler 回调
     * @return this
     */
    public Events onChannelMessageDelete(Consumer<ChannelMessageDelete> handler) {
        return on(ChannelMessageDelete.class, handler);
    }

    /**
     * 类型安全快捷订阅：论坛事件（8 类共用 ForumEvent）。
     *
     * @param handler 回调
     * @return this
     */
    public Events onForumEvent(Consumer<ForumEvent> handler) {
        return on(ForumEvent.class, handler);
    }

    /**
     * 类型安全快捷订阅：通用频道事件（生命周期/成员/表态/音频/审核）。
     *
     * @param handler 回调
     * @return this
     */
    public Events onChannelRawEvent(Consumer<ChannelRawEvent> handler) {
        return on(ChannelRawEvent.class, handler);
    }

    /**
     * 类型安全快捷订阅：音视频/直播成员进出。
     *
     * @param handler 回调
     * @return this
     */
    public Events onAudioChannelMember(Consumer<AudioChannelMemberEvent> handler) {
        return on(AudioChannelMemberEvent.class, handler);
    }

    /**
     * 类型安全快捷订阅：机器人主动消息开关变更。
     *
     * @param handler 回调
     * @return this
     */
    public Events onGroupBotProactiveMsgChange(Consumer<GroupBotProactiveMsgChange> handler) {
        return on(GroupBotProactiveMsgChange.class, handler);
    }

    /**
     * 类型安全快捷订阅：机器人接收消息范围变更。
     *
     * @param handler 回调
     * @return this
     */
    public Events onGroupBotRecvScopeChange(Consumer<GroupBotRecvScopeChange> handler) {
        return on(GroupBotRecvScopeChange.class, handler);
    }

    /**
     * 类型安全快捷订阅：群成员角色变更。
     *
     * @param handler 回调
     * @return this
     */
    public Events onGroupMemberRoleChange(Consumer<GroupMemberRoleChange> handler) {
        return on(GroupMemberRoleChange.class, handler);
    }

    /**
     * 类型安全快捷订阅：机器人管理员权限变更。
     *
     * @param handler 回调
     * @return this
     */
    public Events onGroupBotPermissionChange(Consumer<GroupBotPermissionChange> handler) {
        return on(GroupBotPermissionChange.class, handler);
    }

    /**
     * 订阅所有已解析事件。
     *
     * @param handler 回调
     * @return this
     */
    public Events onAny(Consumer<? super Event> handler) {
        anyListeners.add(Objects.requireNonNull(handler));
        return this;
    }

    /**
     * 订阅未知或暂未建模的事件；事件以 {@link UnknownEvent} 提供原始 JSON。
     *
     * @param handler 回调
     * @return this
     */
    public Events onUnknown(Consumer<UnknownEvent> handler) {
        return on(UnknownEvent.class, handler);
    }

    /**
     * 分发已解析事件。
     *
     * @param event 事件对象
     */
    public void dispatch(Event event) {
        if (event == null) {
            return;
        }
        pending.incrementAndGet();
        Runnable task = () -> {
            inEventThread.set(Boolean.TRUE);
            try {
                runChain(event);
            } finally {
                inEventThread.remove();
                if (pending.decrementAndGet() == 0) {
                    synchronized (idleLock) {
                        idleLock.notifyAll();
                    }
                }
            }
        };
        if (executor == null) {
            task.run();
            return;
        }
        try {
            executor.execute(task);
        } catch (RuntimeException e) {
            // 线程池已满或已关闭：改在当前线程同步执行，保证事件不丢（代价是收包变慢）
            SdkLog.of(log, LogDomain.IN, botTag, logConfig)
                    .field("事件", event.type())
                    .field("异常", e.getClass().getSimpleName())
                    .warn("事件排队失败", "改在当前线程执行，会造成收包变慢");
            task.run();
        }
    }

    /**
     * 等待已提交事件执行完（优雅停机用）。
     *
     * @param timeout 最长等待
     * @return true 表示已清空；false 表示超时仍有事件在跑/排队
     */
    public boolean awaitIdle(java.time.Duration timeout) {
        long deadline = System.nanoTime() + Math.max(0, timeout.toNanos());
        synchronized (idleLock) {
            while (pending.get() > 0) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) {
                    return false;
                }
                try {
                    idleLock.wait(remaining / 1_000_000L, (int) (remaining % 1_000_000L));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
            return true;
        }
    }

    /**
     * @return 当前线程是否正在执行事件回调
     */
    public boolean isInEventThread() {
        return Boolean.TRUE.equals(inEventThread.get());
    }

    /**
     * @return 已提交未完成的事件数（监控/诊断用）
     */
    public int pendingEvents() {
        return pending.get();
    }

    /**
     * 注册拦截器（按 {@link EventInterceptor#order()} 升序执行 before，逆序执行 after）。
     *
     * @param interceptor 拦截器
     * @return this
     */
    public Events addInterceptor(EventInterceptor interceptor) {
        if (interceptor != null) {
            interceptors.add(interceptor);
            interceptors.sort(java.util.Comparator.comparingInt(EventInterceptor::order));
        }
        return this;
    }

    /**
     * @return 已注册拦截器（按 order 升序）
     */
    public List<EventInterceptor> interceptors() {
        return List.copyOf(interceptors);
    }

    /** 执行「拦截器 before → 业务监听 → 拦截器 after」，全程带 MDC。 */
    private void runChain(Event event) {
        EventContext ctx = new EventContext(event);
        putMdc(event);
        boolean failed = true;
        try {
            for (EventInterceptor i : interceptors) {
                try {
                    i.before(ctx);
                } catch (RuntimeException e) {
                    log.error("[{}][IN] 拦截器 {} before 异常: {}", botTag, i.name(), e.toString());
                }
            }
            if (ctx.interrupted()) {
                if (log.isDebugEnabled()) {
                    log.debug("[IN][{}][{}][被拦截器中断]", botTag, event.type());
                }
                failed = false;
                return;
            }
            failed = false;
            dispatchToListeners(event, ctx);
        } catch (RuntimeException e) {
            log.error("[{}][IN] 事件处理链异常 {}: {}", botTag, event.type(), e.toString(), e);
            for (EventInterceptor i : reversed()) {
                try {
                    i.onError(ctx, e);
                } catch (RuntimeException ignored) {
                    // 拦截器自身的异常忽略
                }
            }
        } finally {
            for (EventInterceptor i : reversed()) {
                try {
                    i.after(ctx);
                } catch (RuntimeException e) {
                    log.error("[{}][IN] 拦截器 {} after 异常: {}", botTag, i.name(), e.toString());
                }
            }
            clearMdc();
            if (!failed && log.isDebugEnabled()) {
                log.debug("[IN][{}][{}][链路耗时={}ms]", botTag, event.type(), ctx.elapsedMs());
            }
        }
    }

    private List<EventInterceptor> reversed() {
        List<EventInterceptor> copy = new java.util.ArrayList<>(interceptors);
        java.util.Collections.reverse(copy);
        return copy;
    }

    private void putMdc(Event event) {
        try {
            org.slf4j.MDC.put("bot", botTag);
            org.slf4j.MDC.put("event_type", String.valueOf(event.type()));
            if (event.messageId() != null) {
                org.slf4j.MDC.put("msg_id", event.messageId());
            }
            if (event.eventId() != null) {
                org.slf4j.MDC.put("event_id", event.eventId());
            }
            if (event.groupOpenid() != null) {
                org.slf4j.MDC.put("group_openid", event.groupOpenid());
            }
        } catch (RuntimeException ignored) {
            // 没有 MDC 实现时忽略
        }
    }

    private void clearMdc() {
        try {
            org.slf4j.MDC.remove("bot");
            org.slf4j.MDC.remove("event_type");
            org.slf4j.MDC.remove("msg_id");
            org.slf4j.MDC.remove("event_id");
            org.slf4j.MDC.remove("group_openid");
        } catch (RuntimeException ignored) {
            // 忽略
        }
    }

    /** 依次执行 any / byType / byClass 监听，单个异常不影响其他。 */
    private void dispatchToListeners(Event event, EventContext ctx) {
        for (Consumer<? super Event> c : anyListeners) {
            runSafely(c, event, ctx);
        }
        for (Consumer<? super Event> c : byType.getOrDefault(event.type(), List.of())) {
            runSafely(c, event, ctx);
        }
        for (Map.Entry<Class<?>, List<Consumer<? super Event>>> e : byClass.entrySet()) {
            if (e.getKey().isInstance(event)) {
                for (Consumer<? super Event> c : e.getValue()) {
                    runSafely(c, event, ctx);
                }
            }
        }
    }

    /**
     * 执行单个监听器；异常隔离后仍要通知拦截器 onError，否则业务失败对监控完全不可见。
     */
    private void runSafely(Consumer<? super Event> c, Event event, EventContext ctx) {
        try {
            c.accept(event);
        } catch (Exception ex) {
            SdkLog.of(log, LogDomain.IN, botTag, logConfig)
                    .field("事件", event.type())
                    .field("异常", ex.getClass().getSimpleName())
                    .exception(ex)
                    .error("事件处理");
            notifyOnError(ctx, ex);
        }
    }

    private void notifyOnError(EventContext ctx, Throwable ex) {
        for (EventInterceptor i : reversed()) {
            try {
                i.onError(ctx, ex);
            } catch (RuntimeException ignored) {
                // 监控/补偿拦截器自身异常不能影响其他监听器
            }
        }
    }

    /**
     * 解析网关/Webhook 信封并分发。
     *
     * @param type       事件名 t
     * @param d          事件体 d
     * @param envelopeId 信封 id（作为 event_id 被动回复）
     */
    public void dispatchEnvelope(String type, JsonNode d, String envelopeId) {
        dispatchEnvelope(type, d, envelopeId, null);
    }

    /**
     * 解析网关/Webhook 信封并分发（统一入口，WS 与 Webhook 都走这里）。
     * <p>
     * 日志格式：[IN][方式/appId/名称][事件中文名][群ID=..][成员ID=..][用户ID=..][消息ID=..][事件ID=..][类型=..][内容=..][原始报文=..]
     * 原始报文受 {@code logRawPayload} 开关控制；READY/RESUMED 不附原始报文。
     *
     * @param type        事件名 t
     * @param d           事件体 d
     * @param envelopeId  信封 id（作为 event_id 被动回复）
     * @param rawEnvelope 完整信封 JSON（可为 null）
     */
    public void dispatchEnvelope(String type, JsonNode d, String envelopeId, JsonNode rawEnvelope) {
        try {
            dispatchEnvelope0(type, d, envelopeId, rawEnvelope);
        } catch (RuntimeException e) {
            // 兜底：任何解析/分发异常都不能抛回收包线程，否则会断连或让 webhook 回 5xx
            SdkLog.of(log, LogDomain.IN, botTag, logConfig)
                    .field("事件", type)
                    .exception(e)
                    .error("事件分发");
        }
    }

    private void dispatchEnvelope0(String type, JsonNode d, String envelopeId, JsonNode rawEnvelope) {
        boolean isSession = EventType.READY.equals(type) || EventType.RESUMED.equals(type);
        String name = nameZh(type);
        // 原始报文单独一行（不拼进业务行，避免超长）；受 xuanji.debug.raw-payload 控制
        if (logRawPayload && rawEnvelope != null && !isSession) {
            log.info("[RAW][IN][{}][{}] {}", botTag, name == null ? type : name,
                    SdkLog.rawJson(compact(rawEnvelope), rawMaxLength()));
        }
        // 本地订阅：已取消订阅的事件不再分发给业务（协议层是否推送由 intents 决定）
        if (!subscriptions.shouldProcess(type)) {
            if (log.isDebugEnabled()) {
                log.debug("[IN][{}][{}][已取消订阅，跳过]", botTag, name == null ? type : name);
            }
            return;
        }
        Event event = parse(type, d, envelopeId);
        if (event == null && name == null && !isSession && type != null && d != null && !d.isNull()) {
            // 官方新增事件尚未来得及建模时，不能静默丢弃；保留原始载荷交给 onUnknown。
            event = new UnknownEvent(type, envelopeId, d);
            name = "未知事件";
        }

        StringBuilder kv = new StringBuilder();
        if (event != null) {
            appendKv(kv, "群ID", event.groupOpenid());
            appendKv(kv, "成员ID", event.memberOpenid());
            appendKv(kv, "用户ID", event.userOpenid());
            appendKv(kv, "消息ID", event.messageId());
            if (envelopeId != null) {
                appendKv(kv, "事件ID", envelopeId);
            }
        }

        if (event == null) {
            if (name != null) {
                // READY / RESUMED 等会话级
                log.info("[IN][{}][{}]", botTag, name);
            } else if (isChannelEventType(type)) {
                log.info("[IN][{}][频道事件-未实现:{}]", botTag, type);
            } else if (type != null) {
                log.info("[IN][{}][未知事件:{}]", botTag, type);
            }
            return;
        }
        if (deduplicator.isDuplicate(event)) {
            log.info("[IN][{}][{}][重复丢弃]{}", botTag, name, kv);
            return;
        }
        log.info("[IN][{}][{}]{}{}", botTag, name, kv, typePreview(event));
        long start = System.nanoTime();
        dispatch(event);
        SdkLog.of(log, LogDomain.IN, botTag, logConfig)
                .field("事件", name)
                .field("消息ID", event.messageId())
                .cost((System.nanoTime() - start) / 1_000_000L)
                .debug("事件处理");
    }

    /** 事件名 → 中文名（统一由 {@link EventCatalog} 提供，避免两处名称漂移）。 */
    private static String nameZh(String type) {
        return EventCatalog.nameZh(type);
    }

    /** 消息内容类型与预览，如 [文本][内容=你好]。 */
    private static String typePreview(Event e) {
        if (e instanceof C2cMessageCreate c) {
            return messagePreview(c.messageType(), c.attachments(), c.content());
        }
        if (e instanceof GroupMessageCreate g) {
            return messagePreview(g.messageType(), g.attachments(), g.content());
        }
        if (e instanceof GroupAtMessageCreate g) {
            return messagePreview(g.messageType(), g.attachments(), g.content());
        }
        if (e instanceof InteractionCreate) {
            return "[按钮/菜单]";
        }
        return "";
    }

    private static String messagePreview(Integer messageType,
                                          java.util.List<com.xuanji.qqbot.model.message.MessageAttachment> attachments,
                                          String content) {
        String type = "文本";
        if (attachments != null && !attachments.isEmpty()) {
            var a = attachments.get(0);
            type = a.isImage() ? "图片" : a.isVoice() ? "语音" : a.isVideo() ? "视频" : "文件";
        } else if (messageType != null && messageType == 3) {
            type = "卡片";
        } else if (messageType != null && messageType == com.xuanji.qqbot.model.message.Nudge.MESSAGE_TYPE) {
            type = "戳一戳";
        }
        if (content == null || content.isBlank()) {
            return "[" + type + "]";
        }
        String prev = content.length() > 50 ? content.substring(0, 50) + "..." : content;
        return "[" + type + "][内容=" + prev.replace("\n", "\\n") + "]";
    }

    private static void appendKv(StringBuilder sb, String key, String value) {
        if (value != null && !value.isBlank()) {
            sb.append('[').append(key).append('=').append(value).append(']');
        }
    }

    private static String compact(JsonNode node) {
        try {
            return Json.mapper().writeValueAsString(node);
        } catch (Exception e) {
            return String.valueOf(node);
        }
    }

    /** @return 当前生效的原始报文截断长度 */
    private int rawMaxLength() {
        com.xuanji.qqbot.log.LogConfig c = logConfig;
        return c == null ? SdkLog.rawMaxLength() : c.rawMaxLength();
    }

    private static boolean isChannelEventType(String type) {
        if (type == null) {
            return false;
        }
        return type.startsWith("GUILD")
                || type.startsWith("CHANNEL")
                || type.startsWith("AT_MESSAGE")
                || type.startsWith("DIRECT_MESSAGE")
                || type.startsWith("PUBLIC_MESSAGE")
                || type.startsWith("FORUM")
                || type.contains("FORUM")
                || type.contains("REACTION");
    }

    /**
     * 注册/覆盖一个事件解码器（插件可扩展自定义事件）。
     *
     * @param type    事件名
     * @param decoder 解码器
     */
    public static void register(String type, EventDecoder decoder) {
        if (type != null && decoder != null) {
            DECODERS.put(type, decoder);
        }
    }

    private static void registerDefaults() {
        register(EventType.C2C_MESSAGE_CREATE,
                (t, d, id) -> com.xuanji.qqbot.event.internal.MessagePayload.from(d).toC2c(id));
        register(EventType.GROUP_AT_MESSAGE_CREATE,
                (t, d, id) -> com.xuanji.qqbot.event.internal.MessagePayload.from(d).toGroupAt(id));
        register(EventType.GROUP_MESSAGE_CREATE,
                (t, d, id) -> com.xuanji.qqbot.event.internal.MessagePayload.from(d).toGroup(id));

        register(EventType.GROUP_ADD_ROBOT, recordDecoder(GroupAddRobot.class));
        register(EventType.GROUP_DEL_ROBOT, recordDecoder(GroupDelRobot.class));
        register(EventType.FRIEND_ADD, recordDecoder(FriendAdd.class));
        register(EventType.FRIEND_DEL, recordDecoder(FriendDel.class));
        register(EventType.C2C_MSG_REJECT, recordDecoder(C2cMsgReject.class));
        register(EventType.C2C_MSG_RECEIVE, recordDecoder(C2cMsgReceive.class));
        register(EventType.GROUP_MSG_REJECT, recordDecoder(GroupMsgReject.class));
        register(EventType.GROUP_MSG_RECEIVE, recordDecoder(GroupMsgReceive.class));
        register(EventType.GROUP_JOIN_REQUEST, recordDecoder(GroupJoinRequest.class));
        register(EventType.SUBSCRIBE_MESSAGE_STATUS, recordDecoder(SubscribeMessageStatus.class));
        register(EventType.INTERACTION_CREATE, recordDecoder(InteractionCreate.class));

        // 2026-12-11 新增：群机器人状态 / 权限事件（intent 1<<25）
        register(EventType.GROUP_BOT_PROACTIVE_MSG_CHANGE,
                recordDecoder(GroupBotProactiveMsgChange.class));
        register(EventType.GROUP_BOT_RECV_SCOPE_CHANGE,
                recordDecoder(GroupBotRecvScopeChange.class));
        register(EventType.GROUP_MEMBER_ROLE_CHANGE,
                recordDecoder(GroupMemberRoleChange.class));
        register(EventType.GROUP_BOT_PERMISSION_CHANGE,
                recordDecoder(GroupBotPermissionChange.class));

        register(EventType.GROUP_MEMBER_ADD,
                (t, d, id) -> com.xuanji.qqbot.event.internal.MemberEventPayload.from(d).toAdd(id));
        register(EventType.GROUP_MEMBER_REMOVE,
                (t, d, id) -> com.xuanji.qqbot.event.internal.MemberEventPayload.from(d).toRemove(id));

        registerAll((t, d, id) -> channelMessage(d, id, t),
                EventType.AT_MESSAGE_CREATE, EventType.MESSAGE_CREATE, EventType.DIRECT_MESSAGE_CREATE);
        registerAll((t, d, id) -> channelMessageDelete(d, id, t),
                EventType.MESSAGE_DELETE, EventType.DIRECT_MESSAGE_DELETE, EventType.PUBLIC_MESSAGE_DELETE);
        registerAll((t, d, id) -> forumEvent(d, id, t),
                EventType.FORUM_THREAD_CREATE, EventType.FORUM_THREAD_UPDATE,
                EventType.FORUM_THREAD_DELETE, EventType.FORUM_POST_CREATE,
                EventType.FORUM_POST_DELETE, EventType.FORUM_REPLY_CREATE,
                EventType.FORUM_REPLY_DELETE, EventType.FORUM_PUBLISH_AUDIT_RESULT);
        registerAll((t, d, id) -> audioChannelMember(d, id, t),
                EventType.AUDIO_OR_LIVE_CHANNEL_MEMBER_ENTER,
                EventType.AUDIO_OR_LIVE_CHANNEL_MEMBER_EXIT);
        registerAll((t, d, id) -> channelRawEvent(d, id, t),
                EventType.GUILD_CREATE, EventType.GUILD_UPDATE, EventType.GUILD_DELETE,
                EventType.CHANNEL_CREATE, EventType.CHANNEL_UPDATE, EventType.CHANNEL_DELETE,
                EventType.GUILD_MEMBER_ADD, EventType.GUILD_MEMBER_UPDATE, EventType.GUILD_MEMBER_REMOVE,
                EventType.MESSAGE_REACTION_ADD, EventType.MESSAGE_REACTION_REMOVE,
                EventType.AUDIO_START, EventType.AUDIO_FINISH, EventType.AUDIO_ON_MIC, EventType.AUDIO_OFF_MIC,
                EventType.MESSAGE_AUDIT_PASS, EventType.MESSAGE_AUDIT_REJECT);
    }

    private static <T extends Event> EventDecoder recordDecoder(Class<T> clazz) {
        return (type, d, id) -> withEnvelope(Json.mapper().treeToValue(d, clazz), id, type);
    }

    private static void registerAll(EventDecoder decoder, String... types) {
        for (String type : types) {
            register(type, decoder);
        }
    }

    /**
     * 将官方事件体反序列化为 SDK 事件对象。
     *
     * @param type       事件名
     * @param d          事件 JSON
     * @param envelopeId 信封 id
     * @return 事件或 null（未支持类型）
     */
    public static Event parse(String type, JsonNode d, String envelopeId) {
        if (type == null || d == null || d.isNull()) {
            return null;
        }
        try {
            EventDecoder decoder = DECODERS.get(type);
            return decoder == null ? null : decoder.decode(type, d, envelopeId);
        } catch (Exception e) {
            log.warn("解析事件 {} 失败: {}", type, e.getMessage());
            return null;
        }
    }

    /**
     * 将「为每种事件注入信封 id」的重复 copy 构造收敛到一处。
     * <p>
     * 每个事件 record 都以 {@code @JsonIgnore String eventEnvelopeId} 作为信封字段，
     * 这里用 record 反射复制出一份、仅替换该字段，新增事件类型时无需再补 copy 分支；
     * 传入 null 信封、或非 record、或不带信封字段的事件，均原样返回。
     * 返回对象仍是原具体类型，订阅侧 {@code on(Class<T>)} 的公开 API 不受影响。
     *
     * @param e          已反序列化的事件
     * @param envelopeId 信封 id（作为 event_id 被动回复）
     * @param type       事件名（仅用于日志）
     * @return 注入信封后的事件
     */
    /**
     * 频道消息事件（AT / MESSAGE / DIRECT_MESSAGE _CREATE 共用结构）手动组装：
     * 事件类型来自信封 {@code t}，载荷 {@code d} 里没有，所以不能整棵反序列化。
     *
     * @param d          载荷
     * @param envelopeId 信封 id
     * @param type       事件类型
     * @return 事件
     */
    private static Event audioChannelMember(JsonNode d, String envelopeId, String type) {
        Integer channelType = d.hasNonNull("channel_type") ? d.get("channel_type").asInt() : null;
        return new AudioChannelMemberEvent(type, envelopeId, text(d, "guild_id"),
                text(d, "channel_id"), channelType, text(d, "user_id"));
    }

    private static Event channelMessage(JsonNode d, String envelopeId, String type) {
        return new ChannelMessageEvent(type, envelopeId,
                text(d, "id"), text(d, "channel_id"), text(d, "guild_id"), text(d, "content"),
                Json.mapper().convertValue(d.get("author"), com.xuanji.qqbot.model.message.User.class),
                text(d, "timestamp"),
                d.hasNonNull("direct_message") ? d.get("direct_message").asBoolean() : null,
                d.hasNonNull("mentions")
                        ? Json.mapper().convertValue(d.get("mentions"),
                        Json.mapper().getTypeFactory().constructCollectionType(
                                java.util.List.class, com.xuanji.qqbot.model.message.User.class))
                        : null,
                d.hasNonNull("seq") ? d.get("seq").asInt() : null,
                d.hasNonNull("member")
                        ? Json.mapper().convertValue(d.get("member"),
                        com.xuanji.qqbot.model.channel.ChannelModels.Member.class)
                        : null,
                d);
    }

    private static Event channelMessageDelete(JsonNode d, String envelopeId, String type) {
        return new ChannelMessageDelete(type, envelopeId,
                text(d, "id"), text(d, "channel_id"), text(d, "guild_id"),
                Json.mapper().convertValue(d.get("op_user"), com.xuanji.qqbot.model.message.User.class));
    }

    private static String text(JsonNode d, String field) {
        JsonNode v = d == null ? null : d.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }

    /**
     * 论坛事件：实测载荷把主题/帖子/回复分别放在 {@code thread_info / post_info / reply_info} 里，
     * 作者在顶层 {@code author_id}，标题与正文是 QQ 富文本 JSON 字符串（{@code {"paragraphs":[...]}}）。
     * 这里按「哪里取得到就取哪里」宽松解析，并保留原始报文。
     *
     * @param d          载荷
     * @param envelopeId 信封 id
     * @param type       事件类型
     * @return 事件
     */
    private static Event forumEvent(JsonNode d, String envelopeId, String type) {
        JsonNode thread = firstNode(d, "thread_info", "thread");
        JsonNode post = firstNode(d, "post_info", "post");
        JsonNode reply = firstNode(d, "reply_info", "reply");

        String authorId = text(d, "author_id");
        if (authorId == null) {
            authorId = firstText(firstNode(d, "author"), "id");
        }

        String threadId = firstText(d, "thread_id");
        if (threadId == null) {
            threadId = firstText(thread, "thread_id", "id");
        }
        if (threadId == null) {
            threadId = firstText(post, "thread_id");
        }
        String postId = firstText(d, "post_id");
        if (postId == null) {
            postId = firstText(post, "post_id", "id");
        }
        String replyId = firstText(d, "reply_id");
        if (replyId == null) {
            replyId = firstText(reply, "reply_id", "id");
        }

        String titleRaw = firstText(thread, "title");
        if (titleRaw == null) {
            titleRaw = firstText(post, "title");
        }
        JsonNode titleNode = thread != null && thread.has("title") ? thread.get("title")
                : post != null ? post.get("title") : null;
        JsonNode contentNode = reply != null && reply.has("content") ? reply.get("content")
                : post != null && post.has("content") ? post.get("content")
                : thread != null && thread.has("content") ? thread.get("content")
                : d.get("content");
        String contentRaw = firstText(reply, "content");
        if (contentRaw == null) {
            contentRaw = firstText(post, "content");
        }
        if (contentRaw == null) {
            contentRaw = firstText(thread, "content");
        }
        if (contentRaw == null) {
            contentRaw = firstText(d, "content");
        }

        String timestamp = firstText(d, "timestamp");
        if (timestamp == null) {
            timestamp = firstText(thread, "date_time");
        }
        if (timestamp == null) {
            timestamp = firstText(post, "date_time");
        }
        if (timestamp == null) {
            timestamp = firstText(reply, "date_time");
        }

        return new ForumEvent(type, envelopeId,
                text(d, "guild_id"), text(d, "channel_id"), authorId,
                threadId, postId, replyId,
                richText(titleNode), richText(contentNode), timestamp, d, titleRaw, contentRaw);
    }

    /**
     * 通用频道事件：只抽公共 id，其余交给 {@link ChannelRawEvent#raw()}。
     *
     * @param d          载荷
     * @param envelopeId 信封 id
     * @param type       事件类型
     * @return 事件
     */
    private static Event channelRawEvent(JsonNode d, String envelopeId, String type) {
        String operatorId = text(d, "op_user_id");
        String userId = text(d, "user_id");
        if (userId == null) {
            // 频道成员事件里 user.id 是被加入/更新/移除的成员，op_user_id 才是操作者；
            // 以前优先取 op_user_id 会把两者混为一谈。
            if (type != null && type.startsWith("GUILD_MEMBER_")) {
                userId = firstText(firstNode(d, "user"), "id");
                if (userId == null) {
                    userId = operatorId;
                }
            } else {
                userId = operatorId;
            }
        }
        if (userId == null) {
            userId = firstText(firstNode(d, "author"), "id");
        }
        if (userId == null) {
            userId = firstText(firstNode(d, "user"), "id");
        }
        // GUILD_* 的 guild_id 在顶层 id 里；CHANNEL_* 的 channel_id 同理
        String guildId = text(d, "guild_id");
        if (guildId == null && type != null && type.startsWith("GUILD_")) {
            guildId = text(d, "id");
        }
        String channelId = text(d, "channel_id");
        if (channelId == null && type != null && type.startsWith("CHANNEL_")) {
            channelId = text(d, "id");
        }
        String targetId = firstText(firstNode(d, "target"), "id");
        if (targetId == null) {
            // 消息审核事件没有 target 节点，主体是顶层 message_id
            targetId = text(d, "message_id");
        }
        return new ChannelRawEvent(type, envelopeId, guildId, channelId, userId, targetId, d, operatorId);
    }

    private static JsonNode firstNode(JsonNode node, String... fields) {
        return com.xuanji.qqbot.json.Jsons.obj(node, fields);
    }

    /**
     * 把论坛事件里的富文本内容转成纯文本，兼容两种形态：
     * <ul>
     *   <li>官方文档形态：数组 {@code [{"type":1,"text_info":{"text":"..."}},{"type":4,"emoji_info":{"id":109}}]}</li>
     *   <li>实测形态：字符串化的 {@code {"paragraphs":[{"elems":[{"text":{"text":"..."}}]}]}}</li>
     * </ul>
     * 都不是时原样返回。
     *
     * @param node 内容节点
     * @return 纯文本
     */
    static String richText(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        if (node.isArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonNode e : node) {
                sb.append(richElem(e));
            }
            return sb.toString();
        }
        String raw = node.asText();
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) {
            return raw;
        }
        try {
            JsonNode parsed = Json.mapper().readTree(trimmed);
            JsonNode paragraphs = parsed.get("paragraphs");
            if (paragraphs != null && paragraphs.isArray()) {
                StringBuilder sb = new StringBuilder();
                for (JsonNode p : paragraphs) {
                    StringBuilder line = new StringBuilder();
                    JsonNode elems = p.get("elems");
                    if (elems != null) {
                        for (JsonNode e : elems) {
                            JsonNode t = e.path("text").path("text");
                            if (!t.isMissingNode() && !t.isNull()) {
                                line.append(t.asText());
                            }
                        }
                    }
                    if (line.length() > 0) {
                        if (sb.length() > 0) {
                            sb.append('\n');
                        }
                        sb.append(line);
                    }
                }
                return sb.toString();
            }
            return richText(parsed);
        } catch (Exception e) {
            return raw;
        }
    }

    /**
     * 单个富文本元素转文本：type 1 文本 / 3 链接 / 4 表情 / 5 子频道提及。
     *
     * @param e 元素
     * @return 文本片段
     */
    private static String richElem(JsonNode e) {
        if (e == null || !e.isObject()) {
            return e == null || e.isNull() ? "" : e.asText("");
        }
        JsonNode text = e.path("text_info").path("text");
        if (!text.isMissingNode() && !text.isNull()) {
            return text.asText();
        }
        JsonNode url = e.path("url_info").path("display_text");
        if (!url.isMissingNode() && !url.isNull()) {
            return url.asText();
        }
        JsonNode emoji = e.path("emoji_info").path("id");
        if (!emoji.isMissingNode() && !emoji.isNull()) {
            return emoji.asText();
        }
        JsonNode channel = e.path("channel_info").path("channel_name");
        if (!channel.isMissingNode() && !channel.isNull()) {
            return channel.asText();
        }
        return "";
    }

    private static String firstText(JsonNode node, String... fields) {
        return com.xuanji.qqbot.json.Jsons.text(node, fields);
    }

    private static Event withEnvelope(Event e, String envelopeId, String type) {
        if (e == null || envelopeId == null) {
            return e;
        }
        Class<?> clazz = e.getClass();
        if (!clazz.isRecord()) {
            return e;
        }
        RecordComponent[] comps = clazz.getRecordComponents();
        int idx = -1;
        for (int i = 0; i < comps.length; i++) {
            if ("eventEnvelopeId".equals(comps[i].getName())) {
                idx = i;
                break;
            }
        }
        if (idx < 0) {
            return e;
        }
        Object[] args = new Object[comps.length];
        try {
            for (int i = 0; i < comps.length; i++) {
                args[i] = comps[i].getAccessor().invoke(e);
            }
            args[idx] = envelopeId;
            Class<?>[] types = new Class[comps.length];
            for (int i = 0; i < comps.length; i++) {
                types[i] = comps[i].getType();
            }
            Constructor<?> ctor = clazz.getDeclaredConstructor(types);
            ctor.setAccessible(true);
            return (Event) ctor.newInstance(args);
        } catch (ReflectiveOperationException ex) {
            log.warn("事件 {} 注入信封失败，按原样分发: {}", type, ex.getMessage());
            return e;
        }
    }


}
