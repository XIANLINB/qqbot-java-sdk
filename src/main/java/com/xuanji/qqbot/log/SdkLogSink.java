package com.xuanji.qqbot.log;

/**
 * 结构化日志出口（可选）。
 * <p>
 * 注册后每条日志会额外回调一次；文本日志照常输出到 slf4j，两者互不影响。
 * <b>实现方必须自行保证非阻塞</b>：回调可能发生在 WS 收包线程或事件线程上，
 * 慢实现（如同步写 SSE、同步落库）会拖慢整条链路，建议入队后异步消费。
 * <p>
 * 回调抛出的异常会被 SDK 吞掉并降级为 debug，不影响业务。
 */
@FunctionalInterface
public interface SdkLogSink {

    /**
     * @param record 结构化日志记录
     */
    void onLog(LogRecord record);
}
