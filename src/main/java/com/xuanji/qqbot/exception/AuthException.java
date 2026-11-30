package com.xuanji.qqbot.exception;

/**
 * 鉴权失败：凭据错误、token 获取失败、appid 不匹配等。
 * <p>
 * 对应错误码：100001 / 100007 / 100016 / 11241~11243 / 11251 / 11261 / 11262 / 11275 / 113xx 等。
 * 继承 {@link ApiException}，因此 {@code catch (ApiException e)} 也能兜住 token 获取失败。
 */
public class AuthException extends ApiException {

    /**
     * 本地鉴权错误（如 token 接口返回空）。
     *
     * @param message 说明
     */
    public AuthException(String message) {
        super(message);
    }

    /**
     * 本地鉴权错误（带原因）。
     *
     * @param message 说明
     * @param cause   原因
     */
    public AuthException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * @param errCode    官方错误码
     * @param message    官方 message
     * @param traceId    链路追踪 ID
     * @param httpStatus HTTP 状态码
     */
    public AuthException(int errCode, String message, String traceId, int httpStatus) {
        super(errCode, message, traceId, httpStatus);
    }
}
