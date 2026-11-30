package com.xuanji.qqbot.http;

import com.xuanji.qqbot.log.LogRecord;
import com.xuanji.qqbot.log.SdkLog;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证接口调用在成功/失败/异常三种结局都产出带 code、message、耗时的日志。
 */
class ApiCallLoggingTest {
    private final List<LogRecord> records = new ArrayList<>();

    static final class FakeTransport implements Transport {
        final Transport.RawResponse response;

        FakeTransport(Transport.RawResponse response) {
            this.response = response;
        }

        @Override
        public Transport.RawResponse exchange(Transport.RawRequest request) {
            return response;
        }
    }

    @BeforeEach
    void setUp() {
        SdkLog.reset();
        SdkLog.setSink(records::add);
    }

    @AfterEach
    void tearDown() {
        SdkLog.reset();
    }

    private static ApiCall call(Transport t) {
        ApiCall api = new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T");
        // 本测试验证日志结局，关闭重试避免多轮日志干扰断言
        api.setRetryPolicy(RetryPolicy.disabled());
        return api;
    }

    @Test
    void successLogsMessageIdAndCost() {
        FakeTransport t = new FakeTransport(new Transport.RawResponse(200, Map.of(),
                "{\"id\":\"M1\",\"timestamp\":\"t\"}".getBytes(StandardCharsets.UTF_8)));
        call(t).get("/v2/groups/G1/messages", com.xuanji.qqbot.model.message.MessageIdResult.class);
        assertEquals(1, records.size());
        LogRecord r = records.get(0);
        assertEquals(LogRecord.Outcome.SUCCESS, r.outcome());
        assertEquals("M1", r.fields().get("msg_id"));
        assertEquals("群=G1", r.fields().get("目标"));
        assertEquals(200, r.httpStatus());
        assertTrue(r.costMs() >= 0);
    }

    @Test
    void failureLogsCodeMessageHint() {
        FakeTransport t = new FakeTransport(new Transport.RawResponse(200, Map.of(),
                "{\"err_code\":40054003,\"message\":\"机器人不是群成员\",\"trace_id\":\"tid\"}"
                        .getBytes(StandardCharsets.UTF_8)));
        assertThrows(RuntimeException.class,
                () -> call(t).get("/v2/groups/G1/messages", com.xuanji.qqbot.model.message.MessageIdResult.class));
        LogRecord r = records.get(0);
        assertEquals(LogRecord.Outcome.FAILED, r.outcome());
        assertEquals("40054003", r.errCode());
        assertEquals("机器人不是群成员", r.message());
        assertTrue(r.hint().contains("加入群聊"));
        assertEquals("tid", r.fields().get("trace_id"));
    }

    @Test
    void emptyBodyIsUnknown() {
        FakeTransport t = new FakeTransport(new Transport.RawResponse(200, Map.of(), new byte[0]));
        call(t).get("/v2/groups/G1/info", com.xuanji.qqbot.model.group.GroupInfo.class);
        assertEquals(LogRecord.Outcome.UNKNOWN, records.get(0).outcome());
    }

    @Test
    void networkErrorIsError() {
        Transport boom = request -> {
            throw new com.xuanji.qqbot.exception.TransportException("connect timeout");
        };
        assertThrows(RuntimeException.class,
                () -> call(boom).get("/v2/groups/G1/info", com.xuanji.qqbot.model.group.GroupInfo.class));
        LogRecord r = records.get(0);
        assertEquals(LogRecord.Outcome.ERROR, r.outcome());
        assertEquals(org.slf4j.event.Level.ERROR, r.level());
        assertTrue(r.error() != null);
    }
}
