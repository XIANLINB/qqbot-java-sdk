package com.xuanji.qqbot.spring;

import com.xuanji.qqbot.Bot;
import com.xuanji.qqbot.log.LogDomain;
import com.xuanji.qqbot.log.SdkLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.lang.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * xuanji QQ 机器人自动配置入口（多机器人）。
 * <p>
 * 业务工程引入 com.xuanji:qqbot-sdk 后，配置 xuanji.bots[] 或旧的单机器人节点即可。
 */
@AutoConfiguration
@ConditionalOnClass(Bot.class)
@EnableConfigurationProperties(XuanjiProperties.class)
@Import({
        XuanjiWebsocketAutoConfiguration.class,
        XuanjiWebhookAutoConfiguration.class,
        XuanjiListenerRegistrar.class
})
public class XuanjiAutoConfiguration {
    private static final Logger log = LoggerFactory.getLogger(XuanjiAutoConfiguration.class);

    /**
     * 多机器人注册表：按配置创建全部 Bot 实例。
     *
     * @param props                 配置
     * @param eventExecutorProvider 事件回调线程池 Provider（xuanji.event.pool-size=0 时为空，回退同步执行）
     * @param clusterStoresProvider 跨实例存储 Provider
     * @return 注册表
     */
    @Bean(name = "xuanjiBotRegistry", destroyMethod = "close")
    @ConditionalOnMissingBean(BotRegistry.class)
    public BotRegistry xuanjiBotRegistry(XuanjiProperties props,
                                         @Qualifier("xuanjiEventExecutor")
                                         ObjectProvider<ExecutorService> eventExecutorProvider,
                                         ObjectProvider<com.xuanji.qqbot.ClusterStores> clusterStoresProvider) {
        ExecutorService eventExecutor = eventExecutorProvider.getIfAvailable();
        SdkLog.setSuccessEnabled(props.getLog().isSuccess());
        SdkLog.setSlowThresholdMs(props.getLog().getSlowHandlerMs());
        SdkLog.setRawMaxLength(props.getDebug().getRawMaxLength());
        validateBotEntries(props.resolveBots(), props.getWebhook().getPath());
        BotRegistry registry = new BotRegistry();
        for (XuanjiProperties.BotEntry e : props.resolveBots()) {
            String appId = e.getAppId();
            String secret = e.getAppSecret();
            if (appId.isBlank() || secret.isBlank()) {
                log.warn("[xuanji] 机器人 {} ({}) 缺少 app-id/app-secret，已跳过", e.getName(), e.getMode());
                continue;
            }
            boolean webhook = "webhook".equalsIgnoreCase(e.getMode());
            String path = e.getPath();
            if (webhook && (path == null || path.isBlank())) {
                path = props.getWebhook().getPath();
            }
            if (webhook && (path == null || path.isBlank())) {
                throw new IllegalStateException(
                        "[xuanji] 机器人 " + e.getName() + " 使用 webhook 方式必须配置回调路径："
                                + "xuanji.bots[].path（推荐）或 xuanji.webhook.path");
            }
            // 事件订阅：websocket 且 subscribe-all=false 时必须显式列出 events
            java.util.List<String> events = e.resolveEvents();
            if (!webhook && !e.isSubscribeAll() && events.isEmpty()) {
                throw new IllegalStateException("[xuanji] 机器人 " + e.getName()
                        + " 配置了 subscribe-all: false，但没有填写 events（可选项："
                        + String.join(", ", com.xuanji.qqbot.event.Intents.names(
                        com.xuanji.qqbot.event.Intents.allSupported())) + "）");
            }
            long intents = webhook ? 0L : e.isSubscribeAll()
                    ? com.xuanji.qqbot.event.Intents.recommended()
                    : XuanjiWebsocketAutoConfiguration.resolveIntents(events);

            // 启动期权限提示：官方只对 GUILDS / GUILD_MEMBERS / PUBLIC_GUILD_MESSAGES 默认开放，
            // 其余事件位需要申请；带了无权限的位，网关会在鉴权阶段拒绝（close 4014）
            java.util.List<String> needApply =
                    com.xuanji.qqbot.event.Intents.needsApplication(intents);
            if (!needApply.isEmpty()) {
                log.warn("[xuanji] 机器人 {} 订阅了需申请权限的事件位 {}；"
                                + "未获授权时网关会拒绝（close 4014）。"
                                + "请在开放平台申请，或把 subscribe-all 改成 false、只列已授权的位",
                        e.getName(), needApply);
            }

            XuanjiProperties.Media m = props.getMedia();
            Bot.Builder builder = Bot.builder().appId(appId).appSecret(secret)
                    .clusterStores(clusterStoresProvider.getIfAvailable())
                    .logConfig(new com.xuanji.qqbot.log.LogConfig(
                            props.getLog().isSuccess(),
                            props.getLog().getSlowHandlerMs(),
                            props.getDebug().getRawMaxLength(),
                            null))
                    .media(new com.xuanji.qqbot.MediaSpec(
                            m.getConnectTimeout(), m.getRequestTimeout(), m.getRetry()));
            // 线程池：默认共享；配了 event-pool-size 的机器人用独立池（避免互相拖累）
            Integer ownPoolSize = e.getEventPoolSize();
            if (ownPoolSize != null && ownPoolSize > 0) {
                ExecutorService own = newEventPool(ownPoolSize, e.getName(),
                        props.getEvent().getQueueCapacity());
                registry.registerPool(own);
                builder.eventExecutor(own);
            } else if (eventExecutor != null) {
                builder.eventExecutor(eventExecutor);
            }
            Bot bot = builder.build();
            if (webhook) {
                bot.markWebhookMode();
            }
            bot.events().setBotTag(e.getMode() + "/" + appId);
            bot.events().setLogRawPayload(props.getDebug().isRawPayload());
            bot.subscriptions().setIntents(intents);
            XuanjiProperties.Retry retry = props.getRetry();
            bot.apiCall().setRetryPolicy(new com.xuanji.qqbot.http.RetryPolicy(
                    retry.getMaxRetries(), retry.getBaseDelay(),
                    "official".equalsIgnoreCase(retry.getMode())
                            ? java.time.Duration.ofSeconds(8) : java.time.Duration.ofSeconds(5),
                    0.2, java.util.Set.of(), retry.isRetryPost(),
                    "official".equalsIgnoreCase(retry.getMode())));
            // 机器人昵称只有连通平台后才拿得到（GET /users/@me），失败不影响启动
            String platformName = bot.refreshBotName();
            registry.register(new BotRegistry.Entry(
                    e.getName(), appId, e.getMode(), bot, intents, secret, path, platformName));
            log.info("[xuanji] 创建机器人 {} ({}) appId={} 名称={} 订阅全部={}{}",
                    e.getName(), e.getMode(), XuanjiWebsocketAutoConfiguration.mask(appId),
                    platformName == null ? "未获取" : platformName, e.isSubscribeAll(),
                    webhook ? " path=" + path : "");
        }
        if (registry.all().isEmpty()) {
            log.warn("[xuanji] 未配置任何机器人（xuanji.bots 或 xuanji.websocket/webhook）");
        }
        logBootSummary(props, registry);
        return registry;
    }

    /**
     * 启动期配置校验：模式、名称/AppID 唯一、webhook 路径。
     * <p>
     * 这些错误以前会在注册表里静默覆盖（同名机器人丢一台、连接泄漏），
     * 或在运行期表现为"机器人连不上/收不到事件"，因此改为启动即失败。
     *
     * @param entries    机器人配置
     * @param globalPath 全局 webhook 兜底路径
     */
    static void validateBotEntries(List<XuanjiProperties.BotEntry> entries, String globalPath) {
        Map<String, String> names = new HashMap<>();
        Map<String, String> appIds = new HashMap<>();
        for (XuanjiProperties.BotEntry e : entries) {
            String mode = e.getMode() == null ? "" : e.getMode().trim().toLowerCase(Locale.ROOT);
            if (!mode.equals("websocket") && !mode.equals("webhook")) {
                throw new IllegalStateException("[xuanji] 机器人 " + e.getName()
                        + " 的 mode 非法：'" + e.getMode() + "'，只能是 websocket 或 webhook");
            }
            String appId = e.getAppId();
            String secret = e.getAppSecret();
            if (appId.isBlank() || secret.isBlank()) {
                // 缺凭据的条目会被跳过，不参与唯一性校验
                continue;
            }
            String name = e.getName();
            String prev = names.putIfAbsent(name, appId);
            if (prev != null) {
                throw new IllegalStateException("[xuanji] 机器人 name 重复：'" + name
                        + "'（appId=" + prev + " 与 " + appId + "），请为每台机器人配置唯一 name");
            }
            prev = appIds.putIfAbsent(appId, name);
            if (prev != null) {
                throw new IllegalStateException("[xuanji] 机器人 app-id 重复：" + appId
                        + "（name=" + prev + " 与 " + name + "），同一 AppID 不能创建两台机器人");
            }
            if (mode.equals("webhook")) {
                String path = e.getPath();
                if (path == null || path.isBlank()) {
                    path = globalPath;
                }
                if (path == null || path.isBlank()) {
                    throw new IllegalStateException("[xuanji] 机器人 " + name
                            + " 使用 webhook 方式必须配置回调路径：xuanji.bots[].path 或 xuanji.webhook.path");
                }
                if (!path.startsWith("/")) {
                    throw new IllegalStateException("[xuanji] 机器人 " + name
                            + " 的 webhook path 必须以 / 开头：" + path);
                }
            }
        }
    }

    /**
     * 事件线程池的拒绝策略：记录后抛 {@link java.util.concurrent.RejectedExecutionException}。
     * <p>
     * <b>不能在这里吞掉拒绝</b>：{@code Events.dispatch} 正是靠捕获这个异常改在收包线程同步执行，
     * 保证事件不丢、{@code pendingEvents} 不泄漏；吞掉会让事件静默消失。
     * 也不能用 CallerRunsPolicy：它会在池内线程里再跑一个任务，与 Events 的同步兜底叠加。
     *
     * @param name     机器人名称（日志用；null 表示共享池）
     * @param poolSize 线程数
     * @param capacity 队列容量
     * @return 拒绝策略
     */
    static java.util.concurrent.RejectedExecutionHandler rejectionHandler(String name,
                                                                         int poolSize, int capacity) {
        AtomicInteger rejected = new AtomicInteger();
        return (r, executor) -> {
            int c = rejected.incrementAndGet();
            // 只在首次与每 100 次打一条，避免把磁盘刷爆
            if (c == 1 || c % 100 == 0) {
                SdkLog.of(log, LogDomain.BOOT, name)
                        .field("累计拒绝", c)
                        .field("池大小", poolSize)
                        .field("队列容量", capacity)
                        .warn("事件队列已满", "改在收包线程同步执行（会变慢但事件不丢）；"
                                + "可加大 event-pool-size / queue-capacity");
            }
            throw new java.util.concurrent.RejectedExecutionException(
                    "xuanji 事件队列已满（pool=" + poolSize + ", queue=" + capacity
                            + ", 累计拒绝 " + c + " 次）");
        };
    }

    /**
     * 新建事件线程池（有界队列 + 拒绝转同步 + 命名线程）。
     *
     * @param poolSize 线程数
     * @param name     机器人名称（线程名用）
     * @param queueCapacity 队列容量
     * @return 线程池
     */
    private static ExecutorService newEventPool(int poolSize, String name, int queueCapacity) {
        AtomicInteger idx = new AtomicInteger();
        int capacity = Math.max(1, queueCapacity);
        String prefix = "xuanji-event-" + (name == null || name.isBlank() ? "" : name + "-");
        return new ThreadPoolExecutor(poolSize, poolSize, 60, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(capacity), r -> {
            Thread t = new Thread(r, prefix + idx.incrementAndGet());
            t.setDaemon(true);
            return t;
        }, rejectionHandler(name, poolSize, capacity));
    }

    /**
     * 启动摘要：一眼看清「跑了几台、什么模式、订阅了什么、超时多少」。
     */
    private void logBootSummary(XuanjiProperties props, BotRegistry registry) {
        try {
            int ws = registry.byMode("websocket").size();
            int hook = registry.byMode("webhook").size();
            String version = com.xuanji.qqbot.Bot.class.getPackage().getImplementationVersion();
            SdkLog.of(log, LogDomain.BOOT, "xuanji")
                    .field("版本", version == null ? "dev" : version)
                    .field("机器人", "共 " + registry.all().size() + " 台（websocket=" + ws + "，webhook=" + hook + "）")
                    .field("事件线程池", props.getEvent().getPoolSize()
                            + "（队列 " + props.getEvent().getQueueCapacity() + "）")
                    .field("媒体超时", props.getMedia().getConnectTimeout() + "/" + props.getMedia().getRequestTimeout())
                    .field("慢处理阈值", SdkLog.slowThresholdMs() + "ms")
                    .field("控制台编码", consoleEncodingHint())
                    .info("SDK 启动完成");
        } catch (RuntimeException e) {
            log.debug("[xuanji] 启动摘要构造失败", e);
        }
    }

    /**
     * 控制台编码提示：Windows 下 JVM 用 UTF-8 而控制台是 GBK 时，中文会变乱码。
     *
     * @return 编码说明（可能附带修复建议）
     */
    static String consoleEncodingHint() {
        String enc = System.getProperty("file.encoding", "UTF-8");
        boolean win = System.getProperty("os.name", "").toLowerCase().contains("win");
        String upper = enc.toUpperCase();
        boolean gbkFamily = upper.contains("GBK") || upper.contains("GB2312") || upper.contains("GB18030")
                || upper.contains("936");
        if (win && !gbkFamily) {
            return enc + "（Windows 控制台若是 GBK，中文可能乱码：chcp 65001，或 -Dfile.encoding=GBK）";
        }
        return enc;
    }

    /**
     * 事件回调线程池：全部机器人共享，保护 WS 收包线程与 Webhook HTTP 线程不被慢 handler 拖垮。
     * pool-size=0 时不创建（返回 null，事件在收线程同步执行）。
     *
     * @param props 配置
     * @return 线程池或 null
     */
    @Bean(name = "xuanjiEventExecutor", destroyMethod = "shutdown")
    @ConditionalOnMissingBean(name = "xuanjiEventExecutor")
    @Nullable
    public ExecutorService xuanjiEventExecutor(XuanjiProperties props) {
        int n = Math.max(0, props.getEvent().getPoolSize());
        if (n == 0) {
            log.warn("[xuanji] 事件线程池大小为 0，事件将在收包线程同步执行（慢 handler 会阻塞收包）");
            return null;
        }
        int capacity = Math.max(1, props.getEvent().getQueueCapacity());
        AtomicInteger idx = new AtomicInteger();
        return new ThreadPoolExecutor(n, n, 60, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(capacity), r -> {
            Thread t = new Thread(r, "xuanji-event-" + idx.incrementAndGet());
            t.setDaemon(true);
            return t;
        }, rejectionHandler("xuanji", n, capacity));
    }
}
