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

    private final Object lock = new Object();
    private volatile AccessToken cached;

    /**
     * @param transport HTTP 传输
     * @param options   客户端配置（含 credentials、baseUri、tokenRefreshMargin）
     */
    public TokenSource(Transport transport, QqBotOptions options) {
        this.transport = Objects.requireNonNull(transport, "transport");
        this.baseUri = options.baseUri();
        this.appId = options.credentials().appId();
        this.appSecret = options.credentials().appSecret();
        this.margin = options.tokenRefreshMargin();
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
            try {
                cached = fetch();
                return cached.token();
            } catch (RuntimeException e) {
                // 刷新失败：旧 token 还在真实有效期内则兜底续用
                if (current != null && current.isUsable(now, 0)) {
                    long left = current.remainingSeconds(now);
                    SdkLog.of(log, LogDomain.AUTH, appId)
                            .field("剩余", left + "s")
                            .errCode(e instanceof ApiException ae && ae.errCode() != 0 ? ae.errCode() : null,
                                    e.getMessage(), e instanceof ApiException ae2 ? ae2.hint() : null)
                            .warn("刷新 access_token 失败", "继续复用旧 token，到期后请求将失败");
                    return current.token();
                }
                throw e;
            }
        }
    }

    private AccessToken fetch() {
        byte[] body = Json.writeBytes(Map.of("appId", appId, "clientSecret", appSecret));
        SdkLog.Entry entry = SdkLog.of(log, LogDomain.AUTH, appId);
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
