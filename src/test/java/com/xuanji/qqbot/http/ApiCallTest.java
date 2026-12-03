package com.xuanji.qqbot.http;

import com.xuanji.qqbot.exception.ApiException;
import com.xuanji.qqbot.exception.RateLimitException;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiCallTest {

    static final class FakeTransport implements Transport {
        final List<Transport.RawRequest> requests = new ArrayList<>();
        final List<Transport.RawResponse> responses = new ArrayList<>();
        final AtomicInteger cursor = new AtomicInteger();

        @Override
        public Transport.RawResponse exchange(Transport.RawRequest request) {
            requests.add(request);
            // 重试时复用最后一个响应，避免测试假实现越界
            int idx = Math.min(cursor.getAndIncrement(), responses.size() - 1);
            return responses.get(Math.max(idx, 0));
        }
    }

    @Test
    void injectsAuthorizationHeader() {
        FakeTransport t = new FakeTransport();
        t.responses.add(new Transport.RawResponse(200, Map.of(),
                "{\"id\":\"m1\",\"timestamp\":\"t\"}".getBytes(StandardCharsets.UTF_8)));
        ApiCall call = new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "TOKEN123");
        call.get("/users/@me", String.class);
        assertEquals("QQBot TOKEN123", t.requests.get(0).headers().get("Authorization"));
        assertTrue(t.requests.get(0).uri().getPath().endsWith("/users/@me"));
    }

    @Test
    void mapsErrCodeToApiException() {
        FakeTransport t = new FakeTransport();
        t.responses.add(new Transport.RawResponse(200, Map.of(),
                "{\"err_code\":40034005,\"message\":\"expired\",\"trace_id\":\"abc\"}"
                        .getBytes(StandardCharsets.UTF_8)));
        ApiCall call = new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T");
        ApiException ex = assertThrows(ApiException.class, () -> call.get("/x", String.class));
        assertEquals(40034005, ex.errCode());
        assertEquals("abc", ex.traceId());
    }

    @Test
    void mapsRateLimit() {
        FakeTransport t = new FakeTransport();
        t.responses.add(new Transport.RawResponse(429, Map.of(),
                "{\"err_code\":40034100,\"message\":\"rate\",\"trace_id\":null}"
                        .getBytes(StandardCharsets.UTF_8)));
        ApiCall call = new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T");
        assertThrows(RateLimitException.class, () -> call.get("/x", String.class));
    }

    @Test
    void honorsRetryAfterHeader() {
        FakeTransport t = new FakeTransport();
        t.responses.add(new Transport.RawResponse(429, Map.of("Retry-After", "2"),
                "{}".getBytes(StandardCharsets.UTF_8)));
        ApiCall call = new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T");
        RateLimitException ex = assertThrows(RateLimitException.class,
                () -> call.get("/x", String.class));
        assertEquals(2000L, ex.retryAfterMillis());
    }

    @Test
    void noContentReturnsNullForBusinessType() {
        FakeTransport t = new FakeTransport();
        t.responses.add(new Transport.RawResponse(204, Map.of(), new byte[0]));
        ApiCall call = new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T");
        assertNull(call.get("/x", String.class));
    }

    @Test
    void pathEncodingUsesRfc3986AndRejectsTraversal() {
        assertEquals("a%20b", ApiCall.pathEncode("a b"));
        assertThrows(IllegalArgumentException.class, () -> ApiCall.pathEncode(".."));
    }
}
