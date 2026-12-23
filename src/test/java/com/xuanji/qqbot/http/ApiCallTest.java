package com.xuanji.qqbot.http;

import com.xuanji.qqbot.exception.ApiException;
import com.xuanji.qqbot.exception.AuthException;
import com.xuanji.qqbot.exception.RateLimitException;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

    @Test
    void bareHttp401InvalidatesCachedToken() {
        FakeTransport t = new FakeTransport();
        t.responses.add(new Transport.RawResponse(401, Map.of(), new byte[0]));
        java.util.concurrent.atomic.AtomicInteger invalidations = new java.util.concurrent.atomic.AtomicInteger();
        ApiCall call = new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T1",
                null, null, invalidations::incrementAndGet);
        assertThrows(AuthException.class, () -> call.get("/x", String.class));
        assertEquals(1, invalidations.get(), "纯 HTTP 401 只可能是 token 失效，应让缓存失效");
    }

    /** AppID/AppSecret 配错这类配置问题，换票也没用，不该把 token 缓存清掉。 */
    @Test
    void configAuthErrorDoesNotInvalidateToken() {
        FakeTransport t = new FakeTransport();
        t.responses.add(new Transport.RawResponse(200, Map.of(),
                "{\"err_code\":100016,\"message\":\"invalid appid or secret\"}"
                        .getBytes(StandardCharsets.UTF_8)));
        java.util.concurrent.atomic.AtomicInteger invalidations = new java.util.concurrent.atomic.AtomicInteger();
        ApiCall call = new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T1",
                null, null, invalidations::incrementAndGet);
        assertThrows(AuthException.class, () -> call.get("/x", String.class));
        assertEquals(0, invalidations.get(), "配置类鉴权错误不应失效 token 缓存");
    }

    /**
     * 并发场景：请求 A 用旧 token 发出，返回 401 时别的线程已经换过票。
     * 若此时仍失效缓存，就会把刚拿到的新 token 抹掉（下一次请求又要换票）。
     */
    @Test
    void staleToken401DoesNotEraseRefreshedToken() {
        FakeTransport t = new FakeTransport();
        t.responses.add(new Transport.RawResponse(401, Map.of(), new byte[0]));
        java.util.concurrent.atomic.AtomicInteger tokenCalls = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger invalidations = new java.util.concurrent.atomic.AtomicInteger();
        // 第 1 次取 token 得到旧票（请求用它），之后缓存里已经是新票
        java.util.function.Supplier<String> tokens =
                () -> tokenCalls.incrementAndGet() == 1 ? "OLD" : "NEW";
        ApiCall call = new ApiCall(t, URI.create("https://api.bot.qq.com"), tokens,
                null, null, invalidations::incrementAndGet);

        assertThrows(AuthException.class, () -> call.get("/x", String.class));

        assertEquals("QQBot OLD", t.requests.get(0).headers().get("Authorization"));
        assertEquals(0, invalidations.get(), "旧 token 的 401 不能抹掉已刷新的新 token");
        assertEquals(2, tokenCalls.get(), "只应多一次「看看现在缓存是哪张票」的读取");
    }

    @Test
    void tokenInvalidClassifier() {
        assertTrue(ApiCall.isTokenInvalid(new AuthException(0, "HTTP 401", null, 401)));
        assertTrue(ApiCall.isTokenInvalid(new AuthException(11243, "token 校验未通过", null, 400)));
        assertTrue(ApiCall.isTokenInvalid(new AuthException(40011027, "AccessToken 无效或过期", null, 401)));
        assertFalse(ApiCall.isTokenInvalid(new AuthException(100016, "invalid appid or secret", null, 200)));
        assertFalse(ApiCall.isTokenInvalid(new AuthException(100007, "appid invalid", null, 200)));
        assertFalse(ApiCall.isTokenInvalid(new AuthException("getAppAccessToken HTTP 401: {}", null)));
        assertFalse(ApiCall.isTokenInvalid(new ApiException(40034005, "expired", null, 200)));
        assertFalse(ApiCall.isTokenInvalid(null));
    }
}
