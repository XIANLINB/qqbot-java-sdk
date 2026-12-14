package com.xuanji.qqbot.log;

/**
 * 单个 Bot 的日志配置。
 * <p>
 * {@link SdkLog} 的静态配置仍作为进程级默认值；Bot 可通过
 * {@code Bot.builder().logConfig(...)} 覆盖成功日志、慢阈值、原始报文截断与结构化 sink，
 * 避免多机器人场景只能全局二选一。
 *
 * @param successEnabled  是否输出成功日志
 * @param slowThresholdMs 慢处理阈值（毫秒，&lt;=0 关闭）
 * @param rawMaxLength    原始报文单条最大字符数（&lt;=0 不截断）
 * @param sink            结构化日志出口，可为 null
 */
public record LogConfig(
        boolean successEnabled,
        long slowThresholdMs,
        int rawMaxLength,
        SdkLogSink sink
) {
    /**
     * 默认值：成功日志开、慢阈值 1000ms、原始报文 4000 字符、无 sink。
     *
     * @return 默认配置
     */
    public static LogConfig defaults() {
        return new LogConfig(true, 1000L, 4000, null);
    }

    /**
     * @param enabled 是否输出成功日志
     * @return 新配置
     */
    public LogConfig withSuccessEnabled(boolean enabled) {
        return new LogConfig(enabled, slowThresholdMs, rawMaxLength, sink);
    }

    /**
     * @param ms 慢阈值
     * @return 新配置
     */
    public LogConfig withSlowThresholdMs(long ms) {
        return new LogConfig(successEnabled, ms, rawMaxLength, sink);
    }

    /**
     * @param max 原始报文截断长度
     * @return 新配置
     */
    public LogConfig withRawMaxLength(int max) {
        return new LogConfig(successEnabled, slowThresholdMs, max, sink);
    }

    /**
     * @param logSink 结构化出口
     * @return 新配置
     */
    public LogConfig withSink(SdkLogSink logSink) {
        return new LogConfig(successEnabled, slowThresholdMs, rawMaxLength, logSink);
    }
}
