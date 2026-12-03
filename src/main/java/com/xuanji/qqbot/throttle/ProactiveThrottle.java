package com.xuanji.qqbot.throttle;

import com.xuanji.qqbot.exception.RateLimitException;
import com.xuanji.qqbot.model.media.Scope;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * 主动消息本地限速器（滑动窗口 + 自然日计数）。
 * <p>
 * <b>默认不参与发送流程</b>：SDK 的主动发送不会自动调用本类。是否启用、何时调用由调用方决定，
 * 以保持「以接口返回为准、本地只做观测/削峰」的定位——真正不可绕过的闸门仍是平台返回的
 * {@code 40034100}（主动消息发送超过频控限制），本类只是把请求摊平避免撞墙。
 * <p>
 * 典型用法：
 * <pre>{@code
 * ProactiveThrottle t = bot.proactiveThrottle();
 * t.acquire(Scope.GROUP, groupOpenid);   // 超出配额时最多等待 maxWait，仍不可发则抛 RateLimitException
 * bot.proactiveMsgGroup(groupOpenid, "hello");
 * }</pre>
 * 线程安全：所有方法在实例上同步，主动发送吞吐远低于该锁的开销。
 */
public final class ProactiveThrottle {
    /** 滑动窗口长度 */
    private static final long WINDOW_MS = 60_000L;
    /** 默认最长等待 */
    private static final Duration DEFAULT_MAX_WAIT = Duration.ofSeconds(30);
    /** 内存上限：每个（关系/ bot 维度）一个 bucket，长跑不能无限增长 */
    private static final int MAX_BUCKETS = 4096;

    private final ProactiveLimits limits;
    private final Clock clock;
    private final ProactiveQuotaStore store;
    private final Map<String, Bucket> buckets = new HashMap<>();

    /**
     * 默认按官方单关系配额（20/分钟、1000/天）限速。
     */
    public ProactiveThrottle() {
        this(ProactiveLimits.relationOnly());
    }

    /**
     * @param limits 配额
     */
    public ProactiveThrottle(ProactiveLimits limits) {
        this(limits, Clock.systemDefaultZone());
    }

    /**
     * @param limits 配额
     * @param clock  时钟（测试用）
     */
    public ProactiveThrottle(ProactiveLimits limits, Clock clock) {
        this(limits, clock, null);
    }

    /**
     * @param limits 配额
     * @param clock  时钟
     * @param store  外部配额存储（Redis/DB）；null 使用内存表
     */
    public ProactiveThrottle(ProactiveLimits limits, Clock clock, ProactiveQuotaStore store) {
        this.limits = limits;
        this.clock = clock;
        this.store = store;
    }

    /**
     * 若现在允许发送则计数并返回 true，否则不计数返回 false。
     *
     * @param scope  群聊 / 单聊
     * @param openid 群或用户 OpenID
     * @return 是否放行
     */
    public synchronized boolean tryAcquire(Scope scope, String openid) {
        if (store != null) {
            return store.tryAcquire(scope, openid, clock.millis(), limits);
        }
        String key = key(scope, openid);
        Bucket bucket = bucket(key);
        if (bucket.window.size() >= limits.relationQpm()) {
            return false;
        }
        int botQpm = scope == Scope.GROUP ? limits.botGroupQpm() : limits.botC2cQpm();
        Bucket botBucket = botQpm > 0 ? bucket("bot|" + scope) : null;
        if (botBucket != null && botBucket.window.size() >= botQpm) {
            return false;
        }
        if (bucket.dayCount >= limits.relationDailyLimit()) {
            return false;
        }
        long now = clock.millis();
        bucket.window.addLast(now);
        bucket.dayCount++;
        if (botBucket != null) {
            botBucket.window.addLast(now);
        }
        return true;
    }

    /**
     * 距离下次可发送还要等多久。
     *
     * @param scope  群聊 / 单聊
     * @param openid 群或用户 OpenID
     * @return 毫秒；0 表示现在可发
     */
    public synchronized long retryAfterMillis(Scope scope, String openid) {
        if (store != null) {
            return store.retryAfterMillis(scope, openid, clock.millis(), limits);
        }
        Bucket bucket = bucket(key(scope, openid));
        if (bucket.dayCount >= limits.relationDailyLimit()) {
            return -1L;
        }
        long now = clock.millis();
        long wait = 0;
        if (bucket.window.size() >= limits.relationQpm()) {
            wait = Math.max(wait, bucket.window.peekFirst() + WINDOW_MS - now);
        }
        int botQpm = scope == Scope.GROUP ? limits.botGroupQpm() : limits.botC2cQpm();
        if (botQpm > 0) {
            Bucket botBucket = bucket("bot|" + scope);
            if (botBucket.window.size() >= botQpm) {
                wait = Math.max(wait, botBucket.window.peekFirst() + WINDOW_MS - now);
            }
        }
        return Math.max(wait, 0);
    }

    /**
     * 阻塞至可发送（默认最多等 30 秒）。
     *
     * @param scope  群聊 / 单聊
     * @param openid 群或用户 OpenID
     * @throws RateLimitException 日配额用尽，或等待超过上限
     */
    public void acquire(Scope scope, String openid) {
        acquire(scope, openid, DEFAULT_MAX_WAIT);
    }

    /**
     * 阻塞至可发送。
     *
     * @param scope   群聊 / 单聊
     * @param openid  群或用户 OpenID
     * @param maxWait 最长等待时间；等待超时抛 {@link RateLimitException}
     * @throws RateLimitException 日配额用尽，或等待超过 maxWait
     */
    public void acquire(Scope scope, String openid, Duration maxWait) {
        long deadline = System.nanoTime() + Math.max(maxWait.toMillis(), 0) * 1_000_000L;
        while (true) {
            long waitMs = retryAfterMillis(scope, openid);
            if (waitMs < 0) {
                throw new RateLimitException(40034100,
                        "主动消息日配额已用尽（每关系每天 " + limits.relationDailyLimit() + " 条）", null, 0);
            }
            if (waitMs == 0 && tryAcquire(scope, openid)) {
                return;
            }
            long remainingMs = (deadline - System.nanoTime()) / 1_000_000L;
            if (remainingMs <= 0) {
                throw new RateLimitException(40034100,
                        "主动消息等待超过上限（单关系 " + limits.relationQpm() + " 条/分钟）", null, 0);
            }
            try {
                Thread.sleep(Math.max(1L, Math.min(waitMs == 0 ? 50L : waitMs, remainingMs)));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RateLimitException(40034100, "等待主动消息配额时被中断", null, 0);
            }
        }
    }

    /**
     * @param scope  群聊 / 单聊
     * @param openid 群或用户 OpenID
     * @return 该关系今日已发送条数
     */
    public synchronized int sentToday(Scope scope, String openid) {
        if (store != null) {
            return store.sentToday(scope, openid);
        }
        return bucket(key(scope, openid)).dayCount;
    }

    /**
     * 清空全部计数（多实例共享配额、或重启后需要重置时手动调用）。
     */
    public synchronized void reset() {
        if (store != null) {
            store.reset();
            return;
        }
        buckets.clear();
    }

    private static String key(Scope scope, String openid) {
        if (openid == null || openid.isBlank()) {
            throw new IllegalArgumentException("openid 不能为空");
        }
        return (scope == Scope.GROUP ? "group" : "c2c") + "|" + openid;
    }

    private Bucket bucket(String key) {
        Bucket b = buckets.computeIfAbsent(key, k -> new Bucket());
        b.lastTouched = clock.millis();
        prune(b);
        if (buckets.size() > MAX_BUCKETS) {
            purgeBuckets();
        }
        return b;
    }

    private void purgeBuckets() {
        int target = Math.max(buckets.size() - MAX_BUCKETS, MAX_BUCKETS / 4);
        buckets.entrySet().stream()
                .sorted(java.util.Comparator.comparingLong(e -> e.getValue().lastTouched))
                .limit(target)
                .map(java.util.Map.Entry::getKey)
                .toList()
                .forEach(buckets::remove);
    }

    private void prune(Bucket b) {
        long cutoff = clock.millis() - WINDOW_MS;
        while (!b.window.isEmpty() && b.window.peekFirst() <= cutoff) {
            b.window.pollFirst();
        }
        LocalDate today = LocalDate.now(clock);
        if (!today.equals(b.day)) {
            b.day = today;
            b.dayCount = 0;
        }
    }

    /** 单关系计数：60 秒滑动窗口 + 自然日累计。 */
    private static final class Bucket {
        private final Deque<Long> window = new ArrayDeque<>();
        private LocalDate day = LocalDate.MIN;
        private int dayCount;
        private long lastTouched;
    }
}
