package com.xuanji.qqbot.log;

import org.slf4j.Logger;
import org.slf4j.event.Level;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * SDK 统一日志门面。
 * <p>
 * 目标：日志仍由各自类的 slf4j {@link Logger} 输出（用户可按包调级别），
 * 但<b>格式、字段顺序、耗时、脱敏、结果分类</b>统一收口在这里，避免格式漂移。
 * <p>
 * 用法：
 * <pre>{@code
 * SdkLog.of(log, LogDomain.OUT, botTag)
 *         .field("群", groupOpenid)
 *         .field("msg_id", result.id())
 *         .http(200)
 *         .cost(costMs)
 *         .success("发送群消息");
 * }</pre>
 * 输出：{@code [websocket/1905][OUT] 发送群消息 成功 [群=…][msg_id=…][http=200][cost=134ms]}
 * <p>
 * 可在 Bot 构建时通过 {@code logSink(...)} 注册 {@link SdkLogSink}，
 * 让控制台/监控拿到同一次调用的结构化记录。
 */
public final class SdkLog {
    /** 慢处理阈值（毫秒）；&lt;=0 表示不检测 */
    private static volatile long slowThresholdMs = 1000L;
    /** 是否输出成功日志 */
    private static volatile boolean successEnabled = true;
    /** 结构化出口 */
    private static volatile SdkLogSink sink;
    /** 原始报文单条最大字符数；&lt;=0 不截断 */
    private static volatile int rawMaxLength = 4000;

    private SdkLog() {
    }

    /**
     * 设置结构化日志出口；传 null 取消。
     * <p>
     * 实现方必须非阻塞（回调可能发生在 WS 收包线程上）。
     *
     * @param logSink 出口
     */
    public static void setSink(SdkLogSink logSink) {
        sink = logSink;
    }

    /**
     * @return 当前结构化出口，可能为 null
     */
    public static SdkLogSink sink() {
        return sink;
    }

    /**
     * 慢处理阈值：耗时超过该值时额外打一条 SLOW 告警。
     *
     * @param ms 毫秒；&lt;=0 关闭
     */
    public static void setSlowThresholdMs(long ms) {
        slowThresholdMs = ms;
    }

    /**
     * @return 慢处理阈值
     */
    public static long slowThresholdMs() {
        return slowThresholdMs;
    }

    /**
     * 是否输出成功日志（量大时可在配置里关掉，只留失败与异常）。
     *
     * @param enabled true 输出
     */
    public static void setSuccessEnabled(boolean enabled) {
        successEnabled = enabled;
    }

    /**
     * @return 是否输出成功日志
     */
    public static boolean successEnabled() {
        return successEnabled;
    }

    /**
     * 原始报文单条截断长度（避免一条日志几十 KB）。
     *
     * @param maxLength 字符数；&lt;=0 不截断
     */
    public static void setRawMaxLength(int maxLength) {
        rawMaxLength = maxLength;
    }

    /**
     * @return 原始报文截断长度
     */
    public static int rawMaxLength() {
        return rawMaxLength;
    }

    /**
     * 原始报文格式化：压成一行并按长度截断。
     *
     * @param json 原始 JSON
     * @return 可直接打印的字符串
     */
    public static String rawJson(String json) {
        return rawJson(json, rawMaxLength);
    }

    /**
     * 原始报文格式化（指定截断长度）。
     *
     * @param json 原始 JSON
     * @param maxLength 单条最大字符数；&lt;=0 不截断
     * @return 可直接打印的字符串
     */
    public static String rawJson(String json, int maxLength) {
        if (json == null) {
            return "";
        }
        String oneLine = json.replace("\r", "").replace("\n", " ");
        if (maxLength > 0 && oneLine.length() > maxLength) {
            return oneLine.substring(0, maxLength) + "...[已截断 原始长度=" + oneLine.length() + "]";
        }
        return oneLine;
    }

    /**
     * 重置为默认配置（测试用）。
     */
    public static void reset() {
        sink = null;
        slowThresholdMs = 1000L;
        successEnabled = true;
        rawMaxLength = 4000;
    }

    /**
     * 开始构造一条日志。
     *
     * @param log    调用方类的 Logger（保证用户可按包过滤）
     * @param domain 日志域
     * @param botTag 机器人标识，可为 null
     * @return 构造器
     */
    public static Entry of(Logger log, LogDomain domain, String botTag) {
        return new Entry(log, domain, botTag, null);
    }

    /**
     * 使用 Bot 级日志配置构造一条日志。
     *
     * @param log    调用方 Logger
     * @param domain 日志域
     * @param botTag 机器人标识
     * @param config Bot 级配置；null 表示使用静态默认
     * @return 构造器
     */
    public static Entry of(Logger log, LogDomain domain, String botTag, LogConfig config) {
        return new Entry(log, domain, botTag, config);
    }

    /**
     * 脱敏：只保留首尾少量字符。
     *
     * @param secret 敏感值
     * @return 形如 {@code abcd****yz}；短值全掩
     */
    public static String mask(String secret) {
        if (secret == null || secret.isBlank()) {
            return "";
        }
        if (secret.length() <= 8) {
            return "****";
        }
        return secret.substring(0, 4) + "****" + secret.substring(secret.length() - 2);
    }

    private static String truncate(String v) {
        if (v == null) {
            return "";
        }
        String s = v.replace("\r", "").replace("\n", "\\n");
        return s.length() > 48 ? s.substring(0, 48) + "..." : s;
    }

    /**
     * 单条日志的构造器；终结方法决定级别与结果分类。
     */
    public static final class Entry {
        private final Logger log;
        private final LogDomain domain;
        private final String botTag;
        private final LogConfig config;
        private Map<String, String> fields;
        private long costMs = -1;
        private int httpStatus = -1;
        private String errCode;
        private String message;
        private String hint;
        private Throwable error;

        Entry(Logger log, LogDomain domain, String botTag, LogConfig config) {
            this.log = log;
            this.domain = domain;
            this.botTag = botTag;
            this.config = config;
        }

        /**
         * @param key   字段名
         * @param value 字段值；null 或空白会被忽略
         * @return this
         */
        public Entry field(String key, Object value) {
            if (value == null) {
                return this;
            }
            String v = truncate(String.valueOf(value));
            if (v.isBlank()) {
                return this;
            }
            if (fields == null) {
                fields = new LinkedHashMap<>();
            }
            fields.put(key, v);
            return this;
        }

        /**
         * @param ms 耗时毫秒
         * @return this
         */
        public Entry cost(long ms) {
            this.costMs = ms;
            return this;
        }

        /**
         * @param status HTTP 状态码
         * @return this
         */
        public Entry http(int status) {
            this.httpStatus = status;
            return this;
        }

        /**
         * 记录官方错误码与建议。
         *
         * @param code    官方 err_code；null/0 表示无
         * @param msg     官方 message
         * @param hintZh  中文排查建议
         * @return this
         */
        public Entry errCode(Object code, String msg, String hintZh) {
            if (code != null) {
                this.errCode = String.valueOf(code);
            }
            this.message = msg;
            this.hint = hintZh;
            return this;
        }

        /**
         * @param t 异常
         * @return this
         */
        public Entry exception(Throwable t) {
            this.error = t;
            return this;
        }

        /**
         * 成功（INFO）。
         *
         * @param action 动作中文名
         */
        public void success(String action) {
            boolean enabled = config != null ? config.successEnabled() : successEnabled;
            emit(enabled ? Level.INFO : Level.DEBUG, LogRecord.Outcome.SUCCESS, action);
        }

        /**
         * 失败（WARN）：业务返回了错误码。
         *
         * @param action 动作中文名
         */
        public void failed(String action) {
            emit(Level.WARN, LogRecord.Outcome.FAILED, action);
        }

        /**
         * 异常（ERROR）：网络/解析/未预期错误。
         *
         * @param action 动作中文名
         */
        public void error(String action) {
            emit(Level.ERROR, LogRecord.Outcome.ERROR, action);
        }

        /**
         * 未知（WARN）：响应不符合预期，无法判定成功或失败。
         *
         * @param action 动作中文名
         * @param reason 具体原因
         */
        public void unknown(String action, String reason) {
            field("原因", reason);
            emit(Level.WARN, LogRecord.Outcome.UNKNOWN, action);
        }

        /**
         * 告警（WARN）：可自愈或配置问题。
         *
         * @param action 动作中文名
         */
        public void warn(String action) {
            emit(Level.WARN, LogRecord.Outcome.WARN, action);
        }

        /**
         * 告警（WARN）：可自愈或配置问题。
         *
         * @param action 动作中文名
         * @param reason 具体原因
         */
        public void warn(String action, String reason) {
            field("说明", reason);
            emit(Level.WARN, LogRecord.Outcome.WARN, action);
        }

        /**
         * 普通信息（INFO）。
         *
         * @param action 动作中文名
         */
        public void info(String action) {
            emit(Level.INFO, LogRecord.Outcome.INFO, action);
        }

        /**
         * 明细（DEBUG）。
         *
         * @param action 动作中文名
         */
        public void debug(String action) {
            emit(Level.DEBUG, LogRecord.Outcome.DEBUG, action);
        }

        private void emit(Level level, LogRecord.Outcome outcome, String action) {
            boolean textEnabled = switch (level) {
                case ERROR -> log.isErrorEnabled();
                case WARN -> log.isWarnEnabled();
                case INFO -> log.isInfoEnabled();
                case DEBUG -> log.isDebugEnabled();
                default -> log.isTraceEnabled();
            };
            SdkLogSink s = config != null && config.sink() != null ? config.sink() : sink;
            if (!textEnabled && s == null) {
                return;
            }
            String line = format(action, outcome);
            if (textEnabled) {
                if (error != null && level == Level.ERROR) {
                    log.error(line, error);
                } else if (error != null) {
                    log.warn(line, error);
                } else {
                    switch (level) {
                        case ERROR -> log.error(line);
                        case WARN -> log.warn(line);
                        case DEBUG -> log.debug(line);
                        case TRACE -> log.trace(line);
                        default -> log.info(line);
                    }
                }
            }
            if (s != null) {
                try {
                    s.onLog(new LogRecord(System.currentTimeMillis(),
                            botTag == null ? "" : botTag, domain, level, outcome, action,
                            fields == null ? Map.of() : Collections.unmodifiableMap(fields),
                            costMs, httpStatus, errCode, message, hint, error));
                } catch (RuntimeException e) {
                    log.debug("[SdkLog] 日志出口异常，已忽略: {}", e.toString());
                }
            }
            // 慢处理：额外一条 SLOW（不再重复走 sink 的慢逻辑）
            long threshold = config != null ? config.slowThresholdMs() : slowThresholdMs;
            if (threshold > 0 && costMs >= threshold && outcome != LogRecord.Outcome.SLOW) {
                String slowLine = format(action, LogRecord.Outcome.SLOW) + " 超过阈值 " + threshold + "ms";
                if (log.isWarnEnabled()) {
                    log.warn(slowLine);
                }
                if (s != null) {
                    try {
                        s.onLog(new LogRecord(System.currentTimeMillis(),
                                botTag == null ? "" : botTag, LogDomain.SLOW, Level.WARN,
                                LogRecord.Outcome.SLOW, action,
                                fields == null ? Map.of() : Collections.unmodifiableMap(fields),
                                costMs, httpStatus, null, null,
                                "耗时超过阈值 " + threshold + "ms", null));
                    } catch (RuntimeException ignored) {
                        // 已降级，忽略
                    }
                }
            }
        }

        private String format(String action, LogRecord.Outcome outcome) {
            StringBuilder sb = new StringBuilder();
            if (botTag != null && !botTag.isBlank()) {
                sb.append('[').append(botTag).append(']');
            }
            sb.append('[').append(domain.name()).append("] ");
            sb.append(action == null ? "-" : action).append(' ').append(outcome.zh());
            if (fields != null) {
                fields.forEach((k, v) -> sb.append('[').append(k).append('=').append(v).append(']'));
            }
            if (errCode != null) {
                sb.append("[err_code=").append(errCode).append(']');
            }
            if (message != null && !message.isBlank()) {
                sb.append("[message=").append(truncate(message)).append(']');
            }
            if (hint != null && !hint.isBlank()) {
                sb.append("[hint=").append(truncate(hint)).append(']');
            }
            if (httpStatus > 0) {
                sb.append("[http=").append(httpStatus).append(']');
            }
            if (costMs >= 0) {
                sb.append("[cost=").append(costMs).append("ms]");
            }
            return sb.toString();
        }
    }
}
