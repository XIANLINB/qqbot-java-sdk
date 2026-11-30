package com.xuanji.qqbot.log;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 缺字段/缺机器人标识的场景不能抛任何异常——日志是旁路，不能反过来影响业务。
 */
class SdkNullSafetyTest {
    private final org.slf4j.Logger log = LoggerFactory.getLogger(SdkNullSafetyTest.class);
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
    void nullBotTagIsFine() {
        assertDoesNotThrow(() -> {
            SdkLog.of(log, LogDomain.OUT, null).success("发送群消息");
            SdkLog.of(log, LogDomain.IN, "").success("事件处理");
        });
        assertEquals(2, records.size());
        assertEquals("", records.get(0).bot());
    }

    @Test
    void noFieldsNoCostIsFine() {
        assertDoesNotThrow(() -> {
            SdkLog.of(log, LogDomain.ACT, null).success("撤回群消息");
            SdkLog.of(log, LogDomain.ACT, null).failed("撤回群消息");
            SdkLog.of(log, LogDomain.ACT, null).error("撤回群消息");
            SdkLog.of(log, LogDomain.ACT, null).unknown("撤回群消息", null);
            SdkLog.of(log, LogDomain.ACT, null).warn("撤回群消息");
            SdkLog.of(log, LogDomain.ACT, null).info("撤回群消息");
            SdkLog.of(log, LogDomain.ACT, null).debug("撤回群消息");
        });
        assertEquals(7, records.size());
        assertTrue(records.get(0).fields().isEmpty());
        assertEquals(-1, records.get(0).costMs());
        assertEquals(-1, records.get(0).httpStatus());
    }

    @Test
    void missingGroupOrMessageIdIsFine() {
        // 模拟非消息事件：没有群信息、没有 msg_id、没有事件 ID
        assertDoesNotThrow(() -> SdkLog.of(log, LogDomain.IN, "ws/appid")
                .field("群", null)
                .field("msg_id", (String) null)
                .field("事件", "群成员加入")
                .success("事件处理"));
        assertEquals(1, records.get(0).fields().size());
        assertEquals("群成员加入", records.get(0).fields().get("事件"));
    }

    @Test
    void nullErrorMessageIsFine() {
        assertDoesNotThrow(() -> SdkLog.of(log, LogDomain.OUT, "ws/appid")
                .errCode(null, null, null)
                .failed("发送群消息"));
        assertEquals(1, records.size());
    }
}
