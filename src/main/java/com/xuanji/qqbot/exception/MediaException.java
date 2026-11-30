package com.xuanji.qqbot.exception;

/**
 * 富媒体与素材管理失败：转存失败、格式/大小不合规、数量超上限、引用链接失效等。
 * <p>
 * 对应错误码：40035001~40035010（素材管理）、304010/304017/304020/304021、40034004。
 */
public class MediaException extends ApiException {

    /**
     * @param errCode    官方错误码
     * @param message    官方 message
     * @param traceId    链路追踪 ID
     * @param httpStatus HTTP 状态码
     */
    public MediaException(int errCode, String message, String traceId, int httpStatus) {
        super(errCode, message, traceId, httpStatus);
    }
}
