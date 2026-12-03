package com.xuanji.qqbot.log;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SdkLogTest {
    private final org.slf4j.Logger log = LoggerFactory.getLogger(SdkLogTest.class);
    private final List<LogRecord> records = new ArrayList<>();

    @BeforeEach
    void setUp() {
        SdkLog.reset();
        SdkLog.setSink(records::add);
    }

    @AfterEach
    void tearDown() {
        SdkLog.reset();
    }

    @Test
    void successCarriesFieldsAndCost() {
        SdkLog.of(log, LogDomain.OUT, "ws/appid")
                .field("群", "G1")
                .field("msg_id", "M1")
                .http(200)
                .cost(134)
                .success("发送群消息");
        assertEquals(1, records.size());
        LogRecord r = records.get(0);
        assertEquals(LogRecord.Outcome.SUCCESS, r.outcome());
        assertEquals(Level.INFO, r.level());
        assertEquals(LogDomain.OUT, r.domain());
        assertEquals("发送群消息", r.action());
        assertEquals("G1", r.fields().get("群"));
        assertEquals(134, r.costMs());
        assertEquals(200, r.httpStatus());
    }

    @Test
    void failureCarriesErrorCodeAndHint() {
        SdkLog.of(log, LogDomain.OUT, "ws/appid")
                .errCode(40054003, "机器人不是群成员", "请先将机器人加入群聊")
                .failed("发送群消息");
        LogRecord r = records.get(0);
        assertEquals(LogRecord.Outcome.FAILED, r.outcome());
        assertEquals(Level.WARN, r.level());
        assertEquals("40054003", r.errCode());
        assertEquals("机器人不是群成员", r.message());
        assertNotNull(r.hint());
    }

    @Test
    void errorCarriesThrowable() {
        IllegalStateException boom = new IllegalStateException("boom");
        SdkLog.of(log, LogDomain.MEDIA, "ws/appid").exception(boom).error("上传富媒体");
        LogRecord r = records.get(0);
        assertEquals(LogRecord.Outcome.ERROR, r.outcome());
        assertEquals(Level.ERROR, r.level());
        assertEquals(boom, r.error());
    }

    @Test
    void unknownHasReason() {
        SdkLog.of(log, LogDomain.OUT, "ws/appid").unknown("接口响应", "响应体为空");
        LogRecord r = records.get(0);
        assertEquals(LogRecord.Outcome.UNKNOWN, r.outcome());
        assertEquals("响应体为空", r.fields().get("原因"));
    }

    @Test
    void slowThresholdEmitsExtraRecord() {
        SdkLog.setSlowThresholdMs(10);
        SdkLog.of(log, LogDomain.IN, "ws/appid")
                .field("事件", "群聊艾特消息")
                .cost(50)
                .debug("事件处理");
        assertEquals(2, records.size());
        assertEquals(LogRecord.Outcome.DEBUG, records.get(0).outcome());
        assertEquals(LogRecord.Outcome.SLOW, records.get(1).outcome());
        assertEquals(LogDomain.SLOW, records.get(1).domain());
        assertEquals(Level.WARN, records.get(1).level());
    }

    @Test
    void slowThresholdDisabled() {
        SdkLog.setSlowThresholdMs(0);
        SdkLog.of(log, LogDomain.IN, "ws/appid").cost(9999).success("事件处理");
        assertEquals(1, records.size());
    }

    @Test
    void sinkFailureDoesNotBreakBusiness() {
        SdkLog.setSink(r -> {
            throw new IllegalStateException("sink boom");
        });
        SdkLog.of(log, LogDomain.BOOT, "ws/appid").success("测试");
        // 未抛异常即通过
    }

    @Test
    void successCanBeDowngraded() {
        SdkLog.setSuccessEnabled(false);
        SdkLog.of(log, LogDomain.OUT, "ws/appid").success("发送群消息");
        assertEquals(Level.DEBUG, records.get(0).level());
        SdkLog.setSuccessEnabled(true);
    }

    @Test
    void maskHidesSecret() {
        assertEquals("", SdkLog.mask(null));
        assertEquals("****", SdkLog.mask("short"));
        String masked = SdkLog.mask("abcdef1234567890");
        assertTrue(masked.startsWith("abcd"));
        assertFalse(masked.contains("567890"));
    }

    @Test
    void nullAndBlankFieldsIgnored() {
        SdkLog.of(log, LogDomain.OUT, "ws/appid")
                .field("空", null)
                .field("空白", "  ")
                .success("测试");
        assertTrue(records.get(0).fields().isEmpty());
        assertNull(records.get(0).errCode());
    }

    @Test
    void perBotConfigOverridesGlobalDefaults() {
        List<LogRecord> own = new ArrayList<>();
        LogConfig config = new LogConfig(true, 0, 5, own::add);
        SdkLog.setSuccessEnabled(false);
        SdkLog.of(log, LogDomain.OUT, "ws/appid", config).success("发送");
        assertEquals(1, own.size(), "Bot 级 sink 应收到日志");
        assertEquals(Level.INFO, own.get(0).level(), "Bot 级成功开关应覆盖全局");
        assertTrue(SdkLog.rawJson("1234567890", 5).startsWith("12345"));
        assertTrue(SdkLog.rawJson("1234567890", 5).contains("已截断"));
    }
}
