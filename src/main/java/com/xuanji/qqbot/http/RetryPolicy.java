package com.xuanji.qqbot.http;

import com.xuanji.qqbot.exception.ApiException;
import com.xuanji.qqbot.exception.RateLimitException;
import com.xuanji.qqbot.exception.TransportException;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 接口调用重试策略。
 * <p>
 * <b>默认不重试 POST</b>：发消息类接口不是幂等的，盲目重试可能造成重复消息
 * （真正需要幂等时，被动回复可依赖 {@code msg_id + msg_seq} 的去重语义，主动消息则没有）。
 * GET/DELETE/PATCH 以及富媒体上传可以安全重试。
 * <p>
 * 可重试的判定：网络类异常、429、5xx、以及官方标注 {@code retryable} 的系统错误码。
 *
 * @param maxRetries        额外重试次数（0=不重试）
 * @param baseDelay         首次退避
 * @param maxDelay          退避上限
 * @param jitterRatio       抖动比例（0~1），避免同时重试
 * @param extraRetryable    额外可重试的业务错误码
 * @param retryPost         是否允许对 POST 重试（默认 false）
 */
public record RetryPolicy(
        int maxRetries,
        Duration baseDelay,
        Duration maxDelay,
        double jitterRatio,
        Set<Integer> extraRetryable,
        boolean retryPost,
        boolean officialOnly
) {
    /**
     * 兼容 1.1.x 的 6 参数构造器，使用旧的宽泛重试语义。
     */
    public RetryPolicy(int maxRetries, Duration baseDelay, Duration maxDelay,
                       double jitterRatio, Set<Integer> extraRetryable, boolean retryPost) {
        this(maxRetries, baseDelay, maxDelay, jitterRatio, extraRetryable, retryPost, false);
    }
    /** 关闭重试 */
    public static RetryPolicy disabled() {
        return new RetryPolicy(0, Duration.ofMillis(100), Duration.ofSeconds(1), 0, Set.of(), false);
    }

    /**
     * 默认策略：最多重试 2 次，200ms 起指数退避到 5s，带 20% 抖动，不重试 POST。
     *
     * @return 策略
     */
    public static RetryPolicy defaults() {
        return new RetryPolicy(2, Duration.ofMillis(200), Duration.ofSeconds(5), 0.2, Set.of(), false);
    }

    /**
     * 允许 POST 重试（仅在调用方确认幂等时使用）。
     *
     * @return 策略
     */
    public RetryPolicy allowRetryPost() {
        return new RetryPolicy(maxRetries, baseDelay, maxDelay, jitterRatio, extraRetryable, true, officialOnly);
    }

    /**
     * 官方当前重试规则：仅 {@code 50000000~59999999} 服务端内部错误和
     * {@code 40011027} AccessToken 无效/过期可重试；其余业务错误、限流、HTTP 5xx
     * 和网络异常不自动重试。1.x 默认仍保持旧策略，本模式需显式启用。
     *
     * @return 官方严格重试策略
     */
    public static RetryPolicy official() {
        return new RetryPolicy(2, Duration.ofSeconds(1), Duration.ofSeconds(8), 0.2,
                Set.of(), false, true);
    }

    public RetryPolicy {
        if (maxRetries < 0) {
            throw new IllegalArgumentException("maxRetries 不能为负");
        }
        extraRetryable = extraRetryable == null ? Set.of() : Set.copyOf(extraRetryable);
    }

    /**
     * 第 n 次重试（从 1 开始）前的等待毫秒。
     *
     * @param attempt 第几次重试
     * @return 等待毫秒
     */
    public long delayMs(int attempt) {
        long base = baseDelay.toMillis() << Math.min(Math.max(attempt - 1, 0), 6);
        long capped = Math.min(base, maxDelay.toMillis());
        if (jitterRatio <= 0) {
            return capped;
        }
        long jitter = (long) (capped * jitterRatio * (ThreadLocalRandom.current().nextDouble() * 2 - 1));
        return Math.max(1, capped + jitter);
    }

    /**
     * 该异常是否值得重试。
     *
     * @param method HTTP 方法
     * @param ex     异常
     * @return true 表示可重试
     */
    public boolean retryable(String method, RuntimeException ex) {
        if (maxRetries <= 0) {
            return false;
        }
        if ("POST".equalsIgnoreCase(method) && !retryPost) {
            return false;
        }
        if (officialOnly) {
            if (ex instanceof ApiException api) {
                int code = api.errCode();
                return code == 40011027 || (code >= 50000000 && code <= 59999999);
            }
            return false;
        }
        if (ex instanceof TransportException) {
            return true;
        }
        if (ex instanceof RateLimitException) {
            return true;
        }
        if (ex instanceof ApiException api) {
            int code = api.errCode();
            if (extraRetryable.contains(code) || api.retryable()) {
                return true;
            }
            int http = api.httpStatus();
            // 业务错误（200 带 err_code）不重试；只有 5xx 才重试
            return http >= 500;
        }
        return false;
    }
}
