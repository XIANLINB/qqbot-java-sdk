package com.xuanji.qqbot.http;

import com.xuanji.qqbot.QqBotOptions;
import com.xuanji.qqbot.auth.Credentials;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TokenSourceTest {

    static final class FakeTransport implements Transport {
        final AtomicInteger calls = new AtomicInteger();
        final String token1;
        final String token2;

        FakeTransport(String token1, String token2) {
            this.token1 = token1;
            this.token2 = token2;
        }

        @Override
        public Transport.RawResponse exchange(Transport.RawRequest request) {
            int n = calls.incrementAndGet();
            String token = n == 1 ? token1 : token2;
            String body = "{\"access_token\":\"" + token + "\",\"expires_in\":\"7200\"}";
            return new Transport.RawResponse(200, Map.of(), body.getBytes(StandardCharsets.UTF_8));
        }
    }

    @Test
    void usesSharedTokenStoreBeforeFetching() {
        FakeTransport t = new FakeTransport("aaa", "bbb");
        TokenStore store = new TokenStore() {
            private StoredToken value = new StoredToken("shared",
                    java.time.Instant.now().plusSeconds(3600));

            @Override
            public StoredToken get(String appId) {
                return value;
            }

            @Override
            public void put(String appId, StoredToken stored) {
                value = stored;
            }

            @Override
            public void remove(String appId) {
                value = null;
            }
        };
        TokenSource src = new TokenSource(t,
                QqBotOptions.defaults(new Credentials("id", "secret")), null, store);
        assertEquals("shared", src.accessToken());
        assertEquals(0, t.calls.get());
    }

    @Test
    void cachesTokenWithinLifetime() {
        FakeTransport t = new FakeTransport("aaa", "bbb");
        QqBotOptions opts = QqBotOptions.defaults(new Credentials("id", "secret"));
        TokenSource src = new TokenSource(t, opts);
        assertEquals("aaa", src.accessToken());
        assertEquals("aaa", src.accessToken());
        assertEquals(1, t.calls.get());
    }

    @Test
    void refreshesWhenExpired() {
        FakeTransport t = new FakeTransport("aaa", "bbb");
        QqBotOptions opts = new QqBotOptions(
                new Credentials("id", "secret"),
                URI.create("https://api.bot.qq.com"),
                java.time.Duration.ofSeconds(5),
                java.time.Duration.ofSeconds(5),
                java.time.Duration.ofSeconds(10000),
                null,
                new int[]{0, 1},
                null,
                null
        );
        TokenSource src = new TokenSource(t, opts);
        assertEquals("aaa", src.accessToken());
        assertNotEquals("aaa", src.accessToken());
        assertEquals("bbb", src.accessToken());
        assertTrue(t.calls.get() >= 2);
    }

    @Test
    void invalidateForcesRefresh() {
        FakeTransport t = new FakeTransport("aaa", "bbb");
        TokenSource src = new TokenSource(t, QqBotOptions.defaults(new Credentials("id", "secret")));
        assertEquals("aaa", src.accessToken());
        src.invalidate();
        assertEquals("bbb", src.accessToken());
        assertEquals(2, t.calls.get());
    }

    /**
     * 普通请求的 401 触发的失效<b>不能</b>清掉刷新失败的退避窗口：
     * 否则并发的一批 401 会各自去打一次 token 端点，把「token 端点故障」放大成雪崩。
     */
    @Test
    void invalidateKeepsRefreshFailureBackoff() {
        AtomicInteger calls = new AtomicInteger();
        AtomicBoolean fail = new AtomicBoolean(false);
        Transport transport = request -> {
            int n = calls.incrementAndGet();
            if (fail.get()) {
                throw new com.xuanji.qqbot.exception.TransportException("token endpoint down");
            }
            return new Transport.RawResponse(200, Map.of(),
                    "{\"access_token\":\"tk\",\"expires_in\":\"7200\"}".getBytes(StandardCharsets.UTF_8));
        };
        TokenSource src = new TokenSource(transport, QqBotOptions.defaults(new Credentials("id", "secret")));
        assertEquals("tk", src.accessToken());
        assertEquals(1, calls.get());

        fail.set(true);
        src.invalidate();
        RuntimeException first = org.junit.jupiter.api.Assertions.assertThrows(
                com.xuanji.qqbot.exception.TransportException.class, src::accessToken);
        assertEquals(2, calls.get());

        // 又一次「401 → 失效」：退避窗口仍在，不该重新打 token 端点
        src.invalidate();
        RuntimeException second = org.junit.jupiter.api.Assertions.assertThrows(
                com.xuanji.qqbot.exception.TransportException.class, src::accessToken);
        assertEquals(2, calls.get(), "失效缓存不应重置刷新失败退避（否则并发 401 会各打一次 token 端点）");
        org.junit.jupiter.api.Assertions.assertSame(first, second, "退避期内应直接抛出上次的失败");
    }

    @Test
    void failedRefreshIsSingleFlightForWaiters() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        AtomicBoolean fail = new AtomicBoolean(false);
        Transport transport = request -> {
            int n = calls.incrementAndGet();
            if (fail.get()) {
                throw new com.xuanji.qqbot.exception.TransportException("token endpoint down");
            }
            String body = "{\"access_token\":\"old-token\",\"expires_in\":\"7200\"}";
            return new Transport.RawResponse(n <= 1 ? 200 : 500, Map.of(),
                    body.getBytes(StandardCharsets.UTF_8));
        };
        QqBotOptions opts = new QqBotOptions(
                new Credentials("id", "secret"), URI.create("https://api.bot.qq.com"),
                java.time.Duration.ofSeconds(5), java.time.Duration.ofSeconds(5),
                java.time.Duration.ofSeconds(10000), null, new int[]{0, 1}, null, null);
        TokenSource src = new TokenSource(transport, opts);
        assertEquals("old-token", src.accessToken());
        fail.set(true);

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return src.accessToken();
            }));
        }
        start.countDown();
        for (Future<String> f : futures) {
            assertEquals("old-token", f.get(5, TimeUnit.SECONDS), "旧 token 仍有效时应兜底复用");
        }
        pool.shutdownNow();
        assertEquals(2, calls.get(), "刷新失败后等待线程不应各自重试 token 端点");
    }
}
