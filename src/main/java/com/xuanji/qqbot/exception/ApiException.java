package com.xuanji.qqbot.exception;

/**
 * OpenAPI 业务失败异常。
 * <p>
 * 官方要求以 Body 中的 {@code err_code} 判断成败，不要依赖 {@code message} 文案。
 * 对应失败响应示例：{@code { "err_code": ..., "message": ..., "trace_id": ... }}。
 * <p>
 * 子类按「可采取的动作」区分，便于调用方只处理关心的类别：
 * <ul>
 *   <li>{@link RateLimitException} — 频控，可退避重试</li>
 *   <li>{@link AuthException} — 凭据/鉴权配置问题</li>
 *   <li>{@link PermissionException} — 权限、白名单、群内身份、开关未开</li>
 *   <li>{@link MessageStateException} — 消息状态不满足（过期/超次/重复/已撤回/内容不合规）</li>
 *   <li>{@link MediaException} — 富媒体与素材管理</li>
 * </ul>
 * 所有子类都继承本类，{@code catch (ApiException e)} 可统一兜底。
 */
public class ApiException extends QqBotException {
    private final int errCode;
    private final String traceId;
    private final int httpStatus;
    /** 官方原始 message（未拼接上下文），供日志使用 */
    private final String detail;

    /**
     * @param errCode   业务错误码（官方 err_code）；HTTP 层失败时可能为 0
     * @param message   官方 message 或本地拼接说明
     * @param traceId   全链路追踪 ID（trace_id 或响应头 X-Tps-trace-ID），可为空
     * @param httpStatus HTTP 状态码
     */
    public ApiException(int errCode, String message, String traceId, int httpStatus) {
        super(format(errCode, message, traceId, httpStatus));
        this.errCode = errCode;
        this.traceId = traceId;
        this.httpStatus = httpStatus;
        this.detail = message;
    }

    /**
     * 本地错误（没有官方错误码），message 原样透出。
     *
     * @param rawMessage 说明
     */
    protected ApiException(String rawMessage) {
        super(rawMessage);
        this.errCode = 0;
        this.traceId = null;
        this.httpStatus = 0;
        this.detail = rawMessage;
    }

    /**
     * 本地错误（带原因）。
     *
     * @param rawMessage 说明
     * @param cause      原因
     */
    protected ApiException(String rawMessage, Throwable cause) {
        super(rawMessage, cause);
        this.errCode = 0;
        this.traceId = null;
        this.httpStatus = 0;
        this.detail = rawMessage;
    }

    private static String format(int errCode, String message, String traceId, int httpStatus) {
        return "Bot API error: err_code=" + errCode
                + ", http=" + httpStatus
                + ", message=" + message
                + ", trace_id=" + traceId;
    }

    /** @return 官方 err_code */
    public int errCode() {
        return errCode;
    }

    /**
     * @return 官方原始 message（未拼接上下文），供日志展示
     */
    public String detail() {
        return detail;
    }

    /** @return 链路追踪 ID，可能为 null */
    public String traceId() {
        return traceId;
    }

    /** @return HTTP 状态码 */
    public int httpStatus() {
        return httpStatus;
    }

    /**
     * @return 错误码分类（未收录时按号段推断）
     */
    public ErrorCodes.Category category() {
        return ErrorCodes.categoryOf(errCode);
    }

    /**
     * @return 中文排查建议；官方未给出或未收录时为 null
     */
    public String hint() {
        return ErrorCodes.hint(errCode);
    }

    /**
     * @return 是否属于官方标注的「系统错误、可重试一次」类
     */
    public boolean retryable() {
        return ErrorCodes.isRetryable(errCode);
    }

    /**
     * 把排查建议拼到异常消息后面，便于日志直接看出怎么修。
     *
     * @return 带建议的完整描述
     */
    public String describe() {
        String h = hint();
        return h == null ? getMessage() : getMessage() + "；排查建议：" + h;
    }
}
