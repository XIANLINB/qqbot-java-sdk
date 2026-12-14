package com.xuanji.qqbot.http;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.xuanji.qqbot.QqBotOptions;
import com.xuanji.qqbot.auth.AccessToken;
import com.xuanji.qqbot.exception.ApiException;
import com.xuanji.qqbot.exception.AuthException;
import com.xuanji.qqbot.exception.ErrorCodes;
import com.xuanji.qqbot.json.Json;
import com.xuanji.qqbot.log.LogDomain;
import com.xuanji.qqbot.log.SdkLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/**
 * access_token 获取与缓存。
 * <p>
 * 对应官方接口：
 * {@code POST https://api.bot.qq.com/app/getAppAccessToken}
 * 请求体 {@code { appId, clientSecret }}，响应 {@code { access_token, expires_in }}。
 * <p>
 * 行为：懒加载；过期前 margin 秒强制刷新；同一时刻仅一个线程真正请求（单飞）。
 */
public final class TokenSource {
    private static final Logger log = LoggerFactory.getLogger(TokenSource.class);

    private final Transport transport;
    private final URI baseUri;
    private final String appId;
    private final String appSecret;
    private final Duration margin;
    /** Bot 级日志配置；null 使用静态默认 */
    private final com.xuanji.qqbot.log.LogConfig logConfig;
    /** 跨实例 token 存储；null 表示单实例内存 */
    private final TokenStore tokenStore;

    private final Object lock = new Object();
    private volatile AccessToken cached;
    /** 连续刷新失败次数与快速失败截止时间（避免 N 个等待线程各自重试） */
    private int failureCount;
    private long retryAfterEpochMs;
    private RuntimeException lastFailure;

    /**
     * @param transport HTTP 传输
     * @param options   客户端配置（含 credentials、baseUri、tokenRefreshMargin）
     */
    public TokenSource(Transport transport, QqBotOptions options) {
        this(transport, options, null);
    }

    /**
     * @param transport HTTP 传输
     * @param options   客户端配置
     * @param logConfig Bot 级日志配置；null 使用静态默认
     */
    public TokenSource(Transport transport, QqBotOptions options,
                       com.xuanji.qqbot.log.LogConfig logConfig) {
        this(transport, options, logConfig, null);
    }

    /**
     * @param transport  HTTP 传输
     * @param options    客户端配置
     * @param logConfig  Bot 级日志配置
     * @param tokenStore 跨实例 token 存储；null 表示单实例
     */
    public TokenSource(Transport transport, QqBotOptions options,
                       com.xuanji.qqbot.log.LogConfig logConfig, TokenStore tokenStore) {
        this.transport = Objects.requireNonNull(transport, "transport");
        this.baseUri = options.baseUri();
        this.appId = options.credentials().appId();
        this.appSecret = options.credentials().appSecret();
        this.margin = options.tokenRefreshMargin();
        this.logConfig = logConfig;
        this.tokenStore = tokenStore;
    }

    /**
     * 获取当前可用 access_token（必要时自动刷新）。
     * <p>
     * 刷新失败且旧 token 尚未真正过期时继续使用旧 token（margin 只影响提前刷新窗口），
     * 下次调用再尝试刷新，避免平台瞬时抖动导致请求全挂。
     *
     * @return 裸 token 字符串
     */
    public String accessToken() {
        Instant now = Instant.now();
        AccessToken current = cached;
        if (current != null && current.isUsable(now, margin.toSeconds())) {
            return current.token();
        }
        synchronized (lock) {
            now = Instant.now();
            current = cached;
            if (current != null && current.isUsable(now, margin.toSeconds())) {
                return current.token();
            }
            // 先看跨实例共享 token，避免每个副本同时刷新
            if (tokenStore != null) {
                try {
                    TokenStore.StoredToken stored = tokenStore.get(appId);
                    if (stored != null && stored.token() != null && stored.expiresAt() != null) {
                        AccessToken shared = new AccessToken(stored.token(), stored.expiresAt());
                        if (shared.isUsable(now, margin.toSeconds())) {
                            cached = shared;
                            return shared.token();
                        }
                    }
                } catch (RuntimeException e) {
                    log.debug("[AUTH] 读取共享 token 失败，回退本地: {}", e.toString());
                }
            }
            // 刷新失败后的快速失败窗口：等待线程不再各自 fetch，最多等到 retryAfter。
            // 旧 token 若还在真实有效期内则继续复用；否则直接抛出上一次失败。
            if (lastFailure != null && System.currentTimeMillis() < retryAfterEpochMs) {
                if (current != null && current.isUsable(now, 0)) {
                    return current.token();
                }
                throw lastFailure;
            }
            try {
                cached = fetch();
                failureCount = 0;
                lastFailure = null;
                retryAfterEpochMs = 0L;
                if (tokenStore != null) {
                    try {
                        tokenStore.put(appId, new TokenStore.StoredToken(
                                cached.token(), cached.expiresAt()));
                    } catch (RuntimeException e) {
                        log.debug("[AUTH] 写入共享 token 失败: {}", e.toString());
                    }
                }
                return cached.token();
            } catch (RuntimeException e) {
                // 刷新失败：旧 token 还在真实有效期内则兜底续用
                failureCount++;
                lastFailure = e;
                retryAfterEpochMs = System.currentTimeMillis() + failureBackoffMs(failureCount);
                if (current != null && current.isUsable(now, 0)) {
                    long left = current.remainingSeconds(now);
                    SdkLog.of(log, LogDomain.AUTH, appId, logConfig)
                            .field("剩余", left + "s")
                            .field("退避", failureBackoffMs(failureCount) + "ms")
                            .errCode(e instanceof ApiException ae && ae.errCode() != 0 ? ae.errCode() : null,
                                    e.getMessage(), e instanceof ApiException ae2 ? ae2.hint() : null)
                            .warn("刷新 access_token 失败", "继续复用旧 token，到期后请求将失败");
                    return current.token();
                }
                throw e;
            }
        }
    }

    /**
     * 主动让缓存 token 失效（例如接口返回 401）。下一次 {@link #accessToken()} 会重新获取。
     * <p>
     * 只清 token，<b>不动刷新失败的退避窗口</b>：普通请求的鉴权失败绝大多数只是 token 过期，
     * 此时清掉退避会让并发的一批 401 各自去打一次 token 端点（100001 频控），
     * 反而把「token 端点正在故障」放大成雪崩。
     */
    public void invalidate() {
        synchronized (lock) {
            cached = null;
            if (tokenStore != null) {
                try {
                    tokenStore.remove(appId);
                } catch (RuntimeException e) {
                    log.debug("[AUTH] 删除共享 token 失败: {}", e.toString());
                }
            }
        }
    }

    private static long failureBackoffMs(int failures) {
        int exp = Math.min(Math.max(failures - 1, 0), 5);
        return Math.min(1000L << exp, 30_000L);
    }

    private AccessToken fetch() {
        byte[] body = Json.writeBytes(Map.of("appId", appId, "clientSecret", appSecret));
        SdkLog.Entry entry = SdkLog.of(log, LogDomain.AUTH, appId, logConfig);
        long start = System.nanoTime();
        Transport.RawResponse resp;
        try {
            resp = transport.exchange(new Transport.RawRequest(
                    "POST",
                    baseUri.resolve("/app/getAppAccessToken"),
                    Map.of("Content-Type", "application/json; charset=utf-8"),
                    body
            ));
        } catch (RuntimeException e) {
            entry.cost(elapsedMs(start)).exception(e).error("获取 access_token");
            throw e;
        }
        if (resp.status() >= 400) {
            AuthException ex = new AuthException(
                    "getAppAccessToken HTTP " + resp.status() + ": " + resp.bodyAsString());
            entry.http(resp.status()).cost(elapsedMs(start)).exception(ex).error("获取 access_token");
            throw ex;
        }
        TokenResponse tr;
        try {
            tr = Json.read(resp.body(), TokenResponse.class);
        } catch (RuntimeException e) {
            AuthException ex = new AuthException(
                    "getAppAccessToken 响应解析失败: " + resp.bodyAsString(), e);
            entry.http(resp.status()).cost(elapsedMs(start)).exception(ex).error("获取 access_token");
            throw ex;
        }
        // 官方：业务错误走响应体 code，HTTP 仍可能是 200（100001 频控 / 100007 appid 无效 /
        // 100016 appid 或 secret 错误 / 10004 机器人不存在），优先按 code 判定
        if (tr.code != null && tr.code != 0) {
            AuthException ex = new AuthException("getAppAccessToken 失败: code=" + tr.code
                    + ", message=" + tr.message);
            entry.http(resp.status()).cost(elapsedMs(start))
                    .errCode(tr.code, tr.message, ErrorCodes.hint(tr.code))
                    .failed("获取 access_token");
            throw ex;
        }
        if (tr.access_token == null || tr.access_token.isBlank()) {
            AuthException ex = new AuthException("getAppAccessToken 返回空 token: " + resp.bodyAsString());
            entry.http(resp.status()).cost(elapsedMs(start))
                    .unknown("获取 access_token", "响应缺少 access_token 字段");
            throw ex;
        }
        long seconds = 7200;
        if (tr.expires_in != null) {
            try {
                seconds = Long.parseLong(String.valueOf(tr.expires_in).trim());
            } catch (NumberFormatException ignored) {
                entry.http(resp.status()).cost(elapsedMs(start))
                        .unknown("获取 access_token", "expires_in 非数字，按 7200s 处理");
            }
        }
        // 防止平台返回 0/负数/超大值导致每次都刷新或 Instant 溢出；合法范围 60s ~ 7 天。
        if (seconds < 60L) {
            seconds = 60L;
        } else if (seconds > 7L * 24 * 3600) {
            seconds = 7L * 24 * 3600;
        }
        entry.http(resp.status()).cost(elapsedMs(start))
                .field("有效期", Math.max(seconds, 60) + "s")
                .success("获取 access_token");
        return new AccessToken(tr.access_token, Instant.now().plusSeconds(Math.max(seconds, 60)));
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    /** 官方 token 响应体。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    private static final class TokenResponse {
        /** access_token 字符串 */
        @JsonProperty("access_token")
        public String access_token;
        /** 有效期（秒），官方当前约 7200 */
        @JsonProperty("expires_in")
        public Object expires_in;
        /** 失败业务码（HTTP 200 时也以该字段判定） */
        @JsonProperty("code")
        public Integer code;
        /** 失败说明，仅用于排查 */
        @JsonProperty("message")
        public String message;
    }
}
