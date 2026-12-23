package com.xuanji.qqbot.spring;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * xuanji.* 配置绑定。全部节点可不配置（使用默认值），配置了以配置为准。
 * <p>
 * 推荐多机器人写法：
 * <pre>
 * xuanji:
 *   media:                          # 富媒体上传（可不配，默认 60s/60s/重试1）
 *     connect-timeout: 60s
 *     request-timeout: 60s
 *     retry: 1
 *   debug:
 *     raw-payload: false            # 原始报文打印（可不配）
 *   webhook:
 *     path: /xuanji/webhook         # 全局兜底路径（可不配）
 *   bots:
 *     - name: ws-bot
 *       mode: websocket
 *       app-id: xxx
 *       app-secret: yyy
 *     - name: hook-bot
 *       mode: webhook
 *       app-id: aaa
 *       app-secret: bbb
 *       path: /xuanji/webhook       # webhook 机器人必配（未配则回退全局，仍无则启动报错）
 * </pre>
 * 旧的单机器人写法（xuanji.websocket / xuanji.webhook）继续兼容：
 * bots 为空时自动从旧节点合成一条记录。
 */
@ConfigurationProperties(prefix = "xuanji")
public class XuanjiProperties {

    /** 多机器人列表 */
    private final List<BotEntry> bots = new ArrayList<>();

    /** 全局 webhook 回调路径（bots[].path 未配置时兜底；旧单机器人写法默认 /xuanji/webhook） */
    private final Webhook webhook = new Webhook();

    /** 调试开关 */
    private final Debug debug = new Debug();

    /** 富媒体上传配置 */
    private final Media media = new Media();

    /** 事件处理线程池配置 */
    private final Event event = new Event();

    /** 日志配置 */
    private final Log log = new Log();

    /** 重试配置 */
    private final Retry retry = new Retry();

    /** 跨实例存储配置 */
    private final Cluster cluster = new Cluster();

    /** @deprecated 旧单机器人 WebSocket 配置，bots 为空时兼容使用 */
    @Deprecated
    private final Websocket websocket = new Websocket();

    public List<BotEntry> getBots() {
        return bots;
    }

    public Webhook getWebhook() {
        return webhook;
    }

    public Websocket getWebsocket() {
        return websocket;
    }

    public Debug getDebug() {
        return debug;
    }

    public Media getMedia() {
        return media;
    }

    public Event getEvent() {
        return event;
    }

    public Log getLog() {
        return log;
    }

    public Retry getRetry() {
        return retry;
    }

    public Cluster getCluster() {
        return cluster;
    }

    /**
     * 跨实例存储配置；默认关闭，使用内存实现。
     */
    public static class Cluster {
        /** 是否启用 Redis 跨实例存储 */
        private boolean enabled = false;
        /** 存储类型，目前支持 redis */
        private String provider = "redis";
        private String host = "localhost";
        private int port = 6379;
        /** key 前缀，便于多环境隔离 */
        private String prefix = "qqbot";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }

        public String getHost() {
            return host;
        }

        public void setHost(String host) {
            this.host = host;
        }

        public int getPort() {
            return port;
        }

        public void setPort(int port) {
            this.port = port;
        }

        public String getPrefix() {
            return prefix;
        }

        public void setPrefix(String prefix) {
            this.prefix = prefix;
        }
    }

    /**
     * 解析全部机器人：bots 列表优先；为空时从旧 websocket/webhook 节点合成。
     *
     * @return 机器人配置列表
     */
    public List<BotEntry> resolveBots() {
        if (!bots.isEmpty()) {
            return bots;
        }
        List<BotEntry> out = new ArrayList<>();
        if (websocket.isEnable() && !resolveAppId(true).isBlank()) {
            BotEntry e = new BotEntry();
            e.setName("websocket");
            e.setMode("websocket");
            e.setAppId(resolveAppId(true));
            e.setAppSecret(resolveAppSecret(true));
            e.setIntents(websocket.getIntents());
            e.setSubscribeAll(websocket.getSubscribeAll());
            e.setEvents(websocket.getEvents());
            out.add(e);
        }
        if (webhook.isEnable() && !resolveAppId(false).isBlank()) {
            BotEntry e = new BotEntry();
            e.setName("webhook");
            e.setMode("webhook");
            e.setAppId(resolveAppId(false));
            e.setAppSecret(resolveAppSecret(false));
            // 旧写法保持历史行为：未显式配置 path 时使用历史默认路径
            e.setPath(webhook.getPath() == null || webhook.getPath().isBlank()
                    ? "/xuanji/webhook" : webhook.getPath().trim());
            out.add(e);
        }
        return out;
    }

    /**
     * 单个机器人条目。
     */
    public static class BotEntry {
        /** 机器人名称（日志与注册表键，默认取 app-id） */
        private String name = "";
        /** 接入方式：websocket | webhook */
        private String mode = "websocket";
        /** AppID；为空时回退环境变量 QQBOT_APP_ID */
        private String appId = "";
        /** AppSecret；为空时回退环境变量 QQBOT_APP_SECRET */
        private String appSecret = "";
        /** WebSocket 事件订阅名列表，默认 SDK 全部支持 */
        private List<String> intents = new ArrayList<>();
        /** 是否订阅全部事件：默认 true；false 时必须配置 events（或旧的 intents） */
        private Boolean subscribeAll;
        /** 指定订阅的事件 intent 名（subscribe-all=false 时生效） */
        private List<String> events = new ArrayList<>();
        /** 该机器人独立的事件线程池大小；null 或 0 表示使用共享池 */
        private Integer eventPoolSize;
        /** Webhook 回调路径；mode=webhook 时必配（或配全局 xuanji.webhook.path），websocket 忽略 */
        private String path = "";

        public boolean isEnable() {
            return true;
        }

        public String getName() {
            return name == null || name.isBlank() ? appId : name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }

        public String getAppId() {
            return appId == null || appId.isBlank()
                    ? System.getenv("QQBOT_APP_ID") == null ? "" : System.getenv("QQBOT_APP_ID").trim()
                    : appId.trim();
        }

        public void setAppId(String appId) {
            this.appId = appId;
        }

        public String getAppSecret() {
            return appSecret == null || appSecret.isBlank()
                    ? System.getenv("QQBOT_APP_SECRET") == null ? "" : System.getenv("QQBOT_APP_SECRET").trim()
                    : appSecret.trim();
        }

        public void setAppSecret(String appSecret) {
            this.appSecret = appSecret;
        }

        public List<String> getIntents() {
            return intents;
        }

        public void setIntents(List<String> intents) {
            this.intents = intents;
        }

        /**
         * 是否订阅全部事件。
         * <p>
         * 未显式配置时：配了 events / intents 视为「不全订阅」，否则订阅全部。
         *
         * @return true 表示订阅全部
         */
        public boolean isSubscribeAll() {
            if (subscribeAll != null) {
                return subscribeAll;
            }
            return resolveEvents().isEmpty();
        }

        public Boolean getSubscribeAll() {
            return subscribeAll;
        }

        public void setSubscribeAll(Boolean subscribeAll) {
            this.subscribeAll = subscribeAll;
        }

        public List<String> getEvents() {
            return events;
        }

        public void setEvents(List<String> events) {
            this.events = events;
        }

        /**
         * 生效的事件名单：events 优先，其次兼容旧的 intents。
         *
         * @return 事件（intent）名列表，可能为空
         */
        public List<String> resolveEvents() {
            if (events != null && !events.isEmpty()) {
                return events;
            }
            if (intents != null && !intents.isEmpty()) {
                return intents;
            }
            return List.of();
        }

        public Integer getEventPoolSize() {
            return eventPoolSize;
        }

        public void setEventPoolSize(Integer eventPoolSize) {
            this.eventPoolSize = eventPoolSize;
        }

        /** @return Webhook 回调路径（trim 后；空表示未配置） */
        public String getPath() {
            return path == null ? "" : path.trim();
        }

        public void setPath(String path) {
            this.path = path;
        }
    }

    /** WebSocket 接入配置（旧单机器人兼容 / intents 默认值参考）。 */
    public static class Websocket {
        /** 是否启用 */
        private boolean enable = false;
        /** AppID */
        private String appId = "";
        /** AppSecret */
        private String appSecret = "";
        /** 事件订阅名列表，默认 SDK 全部支持 */
        private List<String> intents = new ArrayList<>();
        /** 是否订阅全部事件，默认 true；false 时必须配置 events */
        private Boolean subscribeAll;
        /** 指定订阅的事件 intent 名（subscribe-all=false 时生效） */
        private List<String> events = new ArrayList<>();
        /** 首连失败是否让应用启动失败；false 时转后台退避重试（默认 true） */
        private boolean failFast = true;

        /**
         * @return 是否订阅全部事件
         */
        public boolean isSubscribeAll() {
            if (subscribeAll != null) {
                return subscribeAll;
            }
            return resolveEvents().isEmpty();
        }

        public Boolean getSubscribeAll() {
            return subscribeAll;
        }

        public void setSubscribeAll(Boolean subscribeAll) {
            this.subscribeAll = subscribeAll;
        }

        public List<String> getEvents() {
            return events;
        }

        public void setEvents(List<String> events) {
            this.events = events;
        }

        /**
         * @return 生效的事件名单（events 优先，兼容旧 intents）
         */
        public List<String> resolveEvents() {
            if (events != null && !events.isEmpty()) {
                return events;
            }
            if (intents != null && !intents.isEmpty()) {
                return intents;
            }
            return List.of();
        }

        public boolean isEnable() {
            return enable;
        }

        public void setEnable(boolean enable) {
            this.enable = enable;
        }

        public String getAppId() {
            return appId;
        }

        public void setAppId(String appId) {
            this.appId = appId;
        }

        public String getAppSecret() {
            return appSecret;
        }

        public void setAppSecret(String appSecret) {
            this.appSecret = appSecret;
        }

        public List<String> getIntents() {
            return intents;
        }

        public void setIntents(List<String> intents) {
            this.intents = intents;
        }

        public boolean isFailFast() {
            return failFast;
        }

        public void setFailFast(boolean failFast) {
            this.failFast = failFast;
        }
    }

    /** Webhook 接入配置。 */
    public static class Webhook {
        /** 是否启用（旧单机器人兼容） */
        private boolean enable = false;
        private String appId = "";
        private String appSecret = "";
        /** 全局回调路径；bots[].path 未配置时兜底。空表示未配置（旧单机器人写法由 resolveBots 兜底历史默认） */
        private String path = "";
        /**
         * 是否应答 op=13 回调地址验证。默认 true（首次配置回调必须开启）；
         * 回调验证完成后建议置 false，避免公开入口承担不必要的签名能力。
         */
        private boolean allowValidation = true;
        /** 每机器人每分钟回调上限；0=不限流（默认），生产建议 300~1200 */
        private int rateLimitQpm = 0;
        /** 允许的来源 IP；为空表示不限制。生产建议配合网关白名单 */
        private java.util.List<String> allowedIps = new java.util.ArrayList<>();
        /** 是否要求 Content-Type 为 application/json，默认 true */
        private boolean requireJsonContentType = true;
        /** 是否要求 User-Agent 为官方 QQBot-Callback，默认 false（部分代理会改写） */
        private boolean requireCallbackUa = false;

        public boolean isEnable() {
            return enable;
        }

        public void setEnable(boolean enable) {
            this.enable = enable;
        }

        public String getAppId() {
            return appId;
        }

        public void setAppId(String appId) {
            this.appId = appId;
        }

        public String getAppSecret() {
            return appSecret;
        }

        public void setAppSecret(String appSecret) {
            this.appSecret = appSecret;
        }

        public String getPath() {
            return path;
        }

        public void setPath(String path) {
            this.path = path;
        }

        public boolean isAllowValidation() {
            return allowValidation;
        }

        public void setAllowValidation(boolean allowValidation) {
            this.allowValidation = allowValidation;
        }

        public int getRateLimitQpm() {
            return rateLimitQpm;
        }

        public void setRateLimitQpm(int rateLimitQpm) {
            this.rateLimitQpm = rateLimitQpm;
        }

        public java.util.List<String> getAllowedIps() {
            return allowedIps;
        }

        public void setAllowedIps(java.util.List<String> allowedIps) {
            this.allowedIps = allowedIps == null ? new java.util.ArrayList<>() : allowedIps;
        }

        public boolean isRequireJsonContentType() {
            return requireJsonContentType;
        }

        public void setRequireJsonContentType(boolean requireJsonContentType) {
            this.requireJsonContentType = requireJsonContentType;
        }

        public boolean isRequireCallbackUa() {
            return requireCallbackUa;
        }

        public void setRequireCallbackUa(boolean requireCallbackUa) {
            this.requireCallbackUa = requireCallbackUa;
        }
    }

    /** 调试开关。 */
    public static class Debug {
        /** 是否打印原始报文（WS 与 Webhook 统一在 Events 输出），默认 false，生产不建议开启 */
        private boolean rawPayload = false;
        /** 原始报文单条最大长度（字符），默认 4000；<=0 不截断 */
        private int rawMaxLength = 4000;

        public boolean isRawPayload() {
            return rawPayload;
        }

        public void setRawPayload(boolean rawPayload) {
            this.rawPayload = rawPayload;
        }

        public int getRawMaxLength() {
            return rawMaxLength;
        }

        public void setRawMaxLength(int rawMaxLength) {
            this.rawMaxLength = rawMaxLength;
        }
    }

    /** 富媒体上传配置（连接超时/请求超时/重试，独立于普通 API 的超时）。 */
    public static class Media {
        /** 建立 HTTP 连接超时，默认 60 秒 */
        private Duration connectTimeout = Duration.ofSeconds(60);
        /** 单次请求超时，默认 60 秒 */
        private Duration requestTimeout = Duration.ofSeconds(60);
        /** 网络类失败（连接失败/请求超时/IO）后的额外重试次数，默认 1；0=不重试；业务错误不重试 */
        private int retry = 1;

        public Duration getConnectTimeout() {
            return connectTimeout;
        }

        public void setConnectTimeout(Duration connectTimeout) {
            this.connectTimeout = connectTimeout;
        }

        public Duration getRequestTimeout() {
            return requestTimeout;
        }

        public void setRequestTimeout(Duration requestTimeout) {
            this.requestTimeout = requestTimeout;
        }

        public int getRetry() {
            return retry;
        }

        public void setRetry(int retry) {
            this.retry = retry;
        }
    }

    /** 事件回调线程池配置（全部机器人共享）。 */
    public static class Event {
        /** 事件回调线程池大小，默认 8；0=在 WS/Webhook 收线程上同步执行（handler 慢会阻塞收包，不建议） */
        private int poolSize = 8;
        /** 排队上限，默认 2000；队列满时丢弃并打 WARN，避免无界队列把内存吃穿 */
        private int queueCapacity = 2000;

        public int getPoolSize() {
            return poolSize;
        }

        public void setPoolSize(int poolSize) {
            this.poolSize = poolSize;
        }

        public int getQueueCapacity() {
            return queueCapacity;
        }

        public void setQueueCapacity(int queueCapacity) {
            this.queueCapacity = queueCapacity;
        }
    }

    /**
     * 接口调用重试。
     * <p>
     * 默认不重试 POST（发消息非幂等），只在调用方确认幂等时打开 {@code retry-post}。
     */
    public static class Retry {
        /** 重试模式：legacy（1.x 兼容默认）或 official（官方 20261218 严格规则） */
        private String mode = "legacy";
        /** 额外重试次数，默认 2；0=不重试 */
        private int maxRetries = 2;
        /** 首次退避，默认 200ms（指数增长，上限 5s，带 20% 抖动） */
        private Duration baseDelay = Duration.ofMillis(200);
        /** 是否允许对 POST 重试，默认 false */
        private boolean retryPost = false;

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }

        public int getMaxRetries() {
            return maxRetries;
        }

        public void setMaxRetries(int maxRetries) {
            this.maxRetries = maxRetries;
        }

        public Duration getBaseDelay() {
            return baseDelay;
        }

        public void setBaseDelay(Duration baseDelay) {
            this.baseDelay = baseDelay;
        }

        public boolean isRetryPost() {
            return retryPost;
        }

        public void setRetryPost(boolean retryPost) {
            this.retryPost = retryPost;
        }
    }

    /** 日志开关。 */
    public static class Log {        /** 是否输出成功日志，默认 true；量大可关，只留失败与异常 */
        private boolean success = true;
        /** 慢处理阈值（毫秒），默认 1000；带耗时的日志超过该值追加 SLOW 告警；0=关闭 */
        private long slowHandlerMs = 1000;

        public boolean isSuccess() {
            return success;
        }

        public void setSuccess(boolean success) {
            this.success = success;
        }

        public long getSlowHandlerMs() {
            return slowHandlerMs;
        }

        public void setSlowHandlerMs(long slowHandlerMs) {
            this.slowHandlerMs = slowHandlerMs;
        }
    }

    /**
     * 解析实际生效的 AppID。
     *
     * @param fromWs true 取 websocket 节点
     * @return app-id
     */
    public String resolveAppId(boolean fromWs) {
        String v = fromWs ? websocket.getAppId() : webhook.getAppId();
        if (v == null || v.isBlank()) {
            v = System.getenv("QQBOT_APP_ID");
        }
        return v == null ? "" : v.trim();
    }

    /**
     * 解析实际生效的 AppSecret。
     *
     * @param fromWs true 取 websocket 节点
     * @return app-secret
     */
    public String resolveAppSecret(boolean fromWs) {
        String v = fromWs ? websocket.getAppSecret() : webhook.getAppSecret();
        if (v == null || v.isBlank()) {
            v = System.getenv("QQBOT_APP_SECRET");
        }
        return v == null ? "" : v.trim();
    }
}
