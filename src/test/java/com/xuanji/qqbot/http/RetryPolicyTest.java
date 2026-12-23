package com.xuanji.qqbot.http;

import com.xuanji.qqbot.exception.TransportException;
import com.xuanji.qqbot.exception.ApiException;
import com.xuanji.qqbot.exception.AuthException;
import com.xuanji.qqbot.exception.RateLimitException;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetryPolicyTest {

    @Test
    void defaultDoesNotRetryPost() {
        RetryPolicy p = RetryPolicy.defaults();
        assertFalse(p.retryable("POST", new TransportException("boom")));
        assertTrue(p.retryable("GET", new TransportException("boom")));
    }

    @Test
    void allowRetryPostEnablesIt() {
        RetryPolicy p = RetryPolicy.defaults().allowRetryPost();
        assertTrue(p.retryable("POST", new TransportException("boom")));
    }

    @Test
    void backoffGrowsAndCaps() {
        RetryPolicy p = new RetryPolicy(5, Duration.ofMillis(100), Duration.ofMillis(400), 0, java.util.Set.of(), false);
        assertEquals(100, p.delayMs(1));
        assertEquals(200, p.delayMs(2));
        assertEquals(400, p.delayMs(3));
        assertEquals(400, p.delayMs(9));
    }

    @Test
    void disabledNeverRetries() {
        assertFalse(RetryPolicy.disabled().retryable("GET", new TransportException("x")));
    }

    @Test
    void transportFailureIsRetriedThenSucceeds() {
        AtomicInteger calls = new AtomicInteger();
        Transport flaky = request -> {
            if (calls.incrementAndGet() == 1) {
                throw new TransportException("first failed");
            }
            return new Transport.RawResponse(200, Map.of(),
                    "{\"id\":\"M1\"}".getBytes(StandardCharsets.UTF_8));
        };
        ApiCall api = new ApiCall(flaky, URI.create("https://api.bot.qq.com"), () -> "T");
        api.setRetryPolicy(new RetryPolicy(1, Duration.ofMillis(1), Duration.ofMillis(2), 0,
                java.util.Set.of(), false));

        String body = api.get("/v2/groups/G1/info", String.class);

        assertEquals(2, calls.get());
        assertTrue(body.contains("M1"));
    }

    @Test
    void postIsNotRetriedByDefault() {
        AtomicInteger calls = new AtomicInteger();
        List<String> methods = new ArrayList<>();
        Transport flaky = request -> {
            methods.add(request.method());
            calls.incrementAndGet();
            throw new TransportException("down");
        };
        ApiCall api = new ApiCall(flaky, URI.create("https://api.bot.qq.com"), () -> "T");
        api.setRetryPolicy(new RetryPolicy(2, Duration.ofMillis(1), Duration.ofMillis(2), 0,
                java.util.Set.of(), false));

        try {
            api.post("/v2/groups/G1/messages", Map.of("content", "hi"), String.class);
        } catch (RuntimeException expected) {
            // 预期失败
        }
        assertEquals(1, calls.get(), "POST 默认不应重试");
    }

    @Test
    void officialOnlyAllowsDocumentedErrorCodes() {
        RetryPolicy p = RetryPolicy.official();
        assertTrue(p.retryable("GET", new ApiException(50015001, "server busy", "t", 500)));
        assertTrue(p.retryable("GET", new AuthException(40011027, "token expired", "t", 401)));
        assertFalse(p.retryable("GET", new ApiException(40011003, "too fast", "t", 429)));
        assertFalse(p.retryable("GET", new RateLimitException(40023001, "limit", "t", 429)));
        assertFalse(p.retryable("GET", new ApiException(0, "http 500", "t", 500)));
        assertFalse(p.retryable("GET", new TransportException("network")));
    }

    @Test
    void officialOnlyDoesNotRetryPostUnlessExplicitlyAllowed() {
        RetryPolicy p = RetryPolicy.official();
        assertFalse(p.retryable("POST", new ApiException(50015001, "server busy", "t", 500)));
        assertTrue(p.allowRetryPost().retryable("POST",
                new ApiException(50015001, "server busy", "t", 500)));
    }

    @Test
    void officialTokenFailureRefreshesThenRetries() {
        AtomicInteger calls = new AtomicInteger();
        AtomicInteger invalidations = new AtomicInteger();
        java.util.concurrent.atomic.AtomicReference<String> token =
                new java.util.concurrent.atomic.AtomicReference<>("OLD");
        java.util.function.Supplier<String> tokens = token::get;
        Transport transport = request -> {
            int n = calls.incrementAndGet();
            String auth = request.headers().get("Authorization");
            if (n == 1) {
                return new Transport.RawResponse(401, Map.of(),
                        "{\"err_code\":40011027,\"message\":\"token expired\"}"
                                .getBytes(StandardCharsets.UTF_8));
            }
            assertTrue(auth.endsWith("NEW"));
            return new Transport.RawResponse(200, Map.of(),
                    "{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
        };
        ApiCall call = new ApiCall(transport, URI.create("https://api.bot.qq.com"), tokens,
                null, null, () -> {
                    invalidations.incrementAndGet();
                    token.set("NEW");
                });
        call.setRetryPolicy(new RetryPolicy(1, Duration.ofMillis(1), Duration.ofMillis(2),
                0, java.util.Set.of(), false, true));

        String body = call.get("/x", String.class);

        assertTrue(body.contains("ok"));
        assertEquals(2, calls.get());
        assertEquals(1, invalidations.get());
    }
}
