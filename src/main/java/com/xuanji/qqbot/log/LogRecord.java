package com.xuanji.qqbot.log;

import org.slf4j.event.Level;

import java.util.Map;

/**
 * 一条结构化日志记录，供 {@link SdkLogSink} 消费（控制台日志中心 / 监控 / SSE 推送）。
 * <p>
 * 文本日志与结构体是同一次调用的两个出口：前者给人看，后者给 UI 展示与统计。
 *
 * @param timeMillis 发生时间（毫秒）
 * @param bot        机器人标识（模式/appId），可能为空串
 * @param domain     日志域
 * @param level      slf4j 级别
 * @param outcome    结果分类：成功/失败/异常/未知/告警/信息/明细
 * @param action     动作中文名，如「发送群消息」
 * @param fields     结构化字段（群/用户/msg_id/耗时等）
 * @param costMs     耗时毫秒；-1 表示未计量
 * @param httpStatus HTTP 状态码；-1 表示无
 * @param errCode    官方 err_code；可能为 null
 * @param message    官方 message 或本地说明；可能为 null
 * @param hint       中文排查建议；可能为 null
 * @param error      异常对象；可能为 null
 */
public record LogRecord(
        long timeMillis,
        String bot,
        LogDomain domain,
        Level level,
        Outcome outcome,
        String action,
        Map<String, String> fields,
        long costMs,
        int httpStatus,
        String errCode,
        String message,
        String hint,
        Throwable error
) {
    /** 结果分类。 */
    public enum Outcome {
        /** 成功 */
        SUCCESS("成功"),
        /** 失败（业务返回错误码） */
        FAILED("失败"),
        /** 异常（网络/解析/未预期） */
        ERROR("异常"),
        /** 未知（响应不符合预期，无法判定） */
        UNKNOWN("未知"),
        /** 告警（重连、重试、配置问题） */
        WARN("告警"),
        /** 普通信息 */
        INFO("信息"),
        /** 明细（仅 debug） */
        DEBUG("明细"),
        /** 慢处理 */
        SLOW("慢");

        private final String zh;

        Outcome(String zh) {
            this.zh = zh;
        }

        /**
         * @return 中文名
         */
        public String zh() {
            return zh;
        }
    }

    /**
     * @return 是否为需要人工关注的记录
     */
    public boolean needsAttention() {
        return level == Level.WARN || level == Level.ERROR;
    }
}
