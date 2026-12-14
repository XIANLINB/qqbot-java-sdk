package com.xuanji.qqbot.throttle;

import com.xuanji.qqbot.exception.RateLimitException;
import com.xuanji.qqbot.model.media.Scope;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProactiveThrottleTest {

    /** 可推进的测试时钟。 */
    static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-11-30T00:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void allowsTwentyPerMinuteThenBlocks() {
        MutableClock clock = new MutableClock();
        ProactiveThrottle t = new ProactiveThrottle(ProactiveLimits.relationOnly(), clock);
        for (int i = 0; i < 20; i++) {
            assertTrue(t.tryAcquire(Scope.GROUP, "G1"), "第 " + (i + 1) + " 条应放行");
        }
        assertFalse(t.tryAcquire(Scope.GROUP, "G1"));
        assertEquals(20, t.sentToday(Scope.GROUP, "G1"));
        assertEquals(60_000L, t.retryAfterMillis(Scope.GROUP, "G1"));

        clock.advance(Duration.ofSeconds(61));
        assertTrue(t.tryAcquire(Scope.GROUP, "G1"));
    }

    @Test
    void relationsAreIndependent() {
        MutableClock clock = new MutableClock();
        ProactiveThrottle t = new ProactiveThrottle(ProactiveLimits.relationOnly(), clock);
        for (int i = 0; i < 20; i++) {
            assertTrue(t.tryAcquire(Scope.GROUP, "G1"));
        }
        assertFalse(t.tryAcquire(Scope.GROUP, "G1"));
        assertTrue(t.tryAcquire(Scope.GROUP, "G2"));
        assertTrue(t.tryAcquire(Scope.C2C, "G1"));
    }

    @Test
    void dailyLimitDenies() {
        MutableClock clock = new MutableClock();
        ProactiveThrottle t = new ProactiveThrottle(new ProactiveLimits(20, 2, 0, 0), clock);
        assertTrue(t.tryAcquire(Scope.C2C, "U1"));
        assertTrue(t.tryAcquire(Scope.C2C, "U1"));
        assertFalse(t.tryAcquire(Scope.C2C, "U1"));
        assertEquals(-1L, t.retryAfterMillis(Scope.C2C, "U1"));
        assertThrows(RateLimitException.class, () -> t.acquire(Scope.C2C, "U1", Duration.ofMillis(1)));
    }

    @Test
    void dailyCounterResetsNextDay() {
        MutableClock clock = new MutableClock();
        ProactiveThrottle t = new ProactiveThrottle(new ProactiveLimits(20, 1, 0, 0), clock);
        assertTrue(t.tryAcquire(Scope.C2C, "U1"));
        assertFalse(t.tryAcquire(Scope.C2C, "U1"));
        clock.advance(Duration.ofDays(1));
        assertTrue(t.tryAcquire(Scope.C2C, "U1"));
    }

    @Test
    void botLevelLimitApplies() {
        MutableClock clock = new MutableClock();
        ProactiveThrottle t = new ProactiveThrottle(new ProactiveLimits(20, 1000, 2, 0), clock);
        assertTrue(t.tryAcquire(Scope.GROUP, "G1"));
        assertTrue(t.tryAcquire(Scope.GROUP, "G2"));
        // Bot 维度 2 条/分钟已用满，换群也不放行
        assertFalse(t.tryAcquire(Scope.GROUP, "G3"));
        // 单聊维度独立
        assertTrue(t.tryAcquire(Scope.C2C, "U9"));
    }

    @Test
    void acquireWaitsThenSucceeds() {
        MutableClock clock = new MutableClock();
        ProactiveThrottle t = new ProactiveThrottle(new ProactiveLimits(1, 100, 0, 0), clock);
        assertTrue(t.tryAcquire(Scope.GROUP, "G1"));
        assertThrows(RateLimitException.class,
                () -> t.acquire(Scope.GROUP, "G1", Duration.ofMillis(50)));
    }

    @Test
    void supportsExternalQuotaStore() {
        int[] calls = {0};
        ProactiveQuotaStore store = new ProactiveQuotaStore() {
            @Override
            public boolean tryAcquire(Scope scope, String openid, long nowMillis, ProactiveLimits limits) {
                calls[0]++;
                return true;
            }

            @Override
            public long retryAfterMillis(Scope scope, String openid, long nowMillis, ProactiveLimits limits) {
                return 0;
            }

            @Override
            public int sentToday(Scope scope, String openid) {
                return 0;
            }

            @Override
            public void reset() {
                calls[0] = 0;
            }
        };
        ProactiveThrottle throttle = new ProactiveThrottle(
                ProactiveLimits.relationOnly(), new MutableClock(), store);
        assertTrue(throttle.tryAcquire(Scope.GROUP, "G1"));
        assertEquals(1, calls[0]);
        throttle.reset();
        assertEquals(0, calls[0]);
    }

    /** Redis 故障时主动发送路径不能抛异常：降级到本地计数，配额仍能挡住超额发送。 */
    @Test
    void externalStoreFailureFallsBackToLocalCounting() {
        ProactiveQuotaStore broken = new ProactiveQuotaStore() {
            @Override
            public boolean tryAcquire(Scope scope, String openid, long nowMillis, ProactiveLimits limits) {
                throw new IllegalStateException("redis down");
            }

            @Override
            public long retryAfterMillis(Scope scope, String openid, long nowMillis, ProactiveLimits limits) {
                throw new IllegalStateException("redis down");
            }

            @Override
            public int sentToday(Scope scope, String openid) {
                throw new IllegalStateException("redis down");
            }

            @Override
            public void reset() {
                throw new IllegalStateException("redis down");
            }
        };
        MutableClock clock = new MutableClock();
        ProactiveThrottle t = new ProactiveThrottle(
                new ProactiveLimits(2, 100, 0, 0), clock, broken);

        assertTrue(t.tryAcquire(Scope.GROUP, "G1"), "外部存储故障时应降级本地计数");
        assertTrue(t.tryAcquire(Scope.GROUP, "G1"));
        assertEquals(2, t.sentToday(Scope.GROUP, "G1"));
        assertFalse(t.tryAcquire(Scope.GROUP, "G1"), "本地窗口用满后仍要挡住超额发送");
        assertEquals(60_000L, t.retryAfterMillis(Scope.GROUP, "G1"));

        t.reset(); // 外部存储 reset 失败也不能抛
        assertEquals(0, t.sentToday(Scope.GROUP, "G1"));
    }
}
