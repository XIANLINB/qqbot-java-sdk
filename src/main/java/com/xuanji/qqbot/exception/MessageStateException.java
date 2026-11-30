package com.xuanji.qqbot.exception;

/**
 * 消息状态不满足：被动回复过期/超次、msg_id 越权、重复去重、内容不合规、已撤回等。
 * <p>
 * 这类错误通常<b>重试无用</b>，需要换参数或换时机：
 * <ul>
 *   <li>{@link ErrorCodes#MSG_ID_EXPIRED} / {@link ErrorCodes#PASSIVE_LIMIT_EXCEEDED} — 被动回复窗口已过或次数用尽</li>
 *   <li>{@link ErrorCodes#MESSAGE_DEDUP} — 同 msg_id+msg_seq 重发，需要递增 msg_seq</li>
 *   <li>{@link ErrorCodes#RECALLED_BY_OTHER} / {@link ErrorCodes#RECALLED_BY_SELF} — 已撤回（幂等处理）</li>
 * </ul>
 */
public class MessageStateException extends ApiException {

    /**
     * @param errCode    官方错误码
     * @param message    官方 message
     * @param traceId    链路追踪 ID
     * @param httpStatus HTTP 状态码
     */
    public MessageStateException(int errCode, String message, String traceId, int httpStatus) {
        super(errCode, message, traceId, httpStatus);
    }
}
