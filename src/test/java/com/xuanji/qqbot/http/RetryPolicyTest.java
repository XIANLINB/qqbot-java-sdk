package com.xuanji.qqbot.http;

import com.xuanji.qqbot.exception.TransportException;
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
}
