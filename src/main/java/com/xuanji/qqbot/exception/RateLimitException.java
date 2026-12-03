package com.xuanji.qqbot.exception;

/**
 * 限频异常。
 * <p>
 * 触发条件：HTTP 429，或业务码如 20028、40034100（主动消息超频控）等。
 */
public class RateLimitException extends ApiException {
    private final long retryAfterMillis;

    /**
     * @param errCode    官方 err_code
     * @param message    错误说明
     * @param traceId    链路追踪 ID
     * @param httpStatus HTTP 状态码
     */
    public RateLimitException(int errCode, String message, String traceId, int httpStatus) {
        this(errCode, message, traceId, httpStatus, 0L);
    }

    /**
     * @param errCode          官方 err_code
     * @param message          错误说明
     * @param traceId          链路追踪 ID
     * @param httpStatus       HTTP 状态码
     * @param retryAfterMillis 服务端建议等待毫秒（Retry-After / retry_after）；0 表示未提供
     */
    public RateLimitException(int errCode, String message, String traceId, int httpStatus,
                              long retryAfterMillis) {
        super(errCode, message, traceId, httpStatus);
        this.retryAfterMillis = Math.max(0L, retryAfterMillis);
    }

    /**
     * @return 服务端建议等待毫秒；0 表示未提供
     */
    public long retryAfterMillis() {
        return retryAfterMillis;
    }
}
