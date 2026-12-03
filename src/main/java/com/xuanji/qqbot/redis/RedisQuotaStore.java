package com.xuanji.qqbot.redis;

import com.xuanji.qqbot.model.media.Scope;
import com.xuanji.qqbot.throttle.ProactiveLimits;
import com.xuanji.qqbot.throttle.ProactiveQuotaStore;
import redis.clients.jedis.JedisPooled;
import redis.clients.jedis.resps.Tuple;

import java.time.LocalDate;
import java.util.List;

/**
 * Redis 主动消息配额：滑动窗口（ZSET）+ 自然日计数（INCR）。
 * <p>
 * 通过 Lua 保证「关系窗口 / Bot 窗口 / 日上限」的检查与计数原子执行。
 */
public final class RedisQuotaStore implements ProactiveQuotaStore {
    private static final String SCRIPT = """
            local now = tonumber(ARGV[1])
            local qpm = tonumber(ARGV[2])
            local daily = tonumber(ARGV[3])
            local botQpm = tonumber(ARGV[4])
            local member = ARGV[5]
            local function count(zkey)
              redis.call('ZREMRANGEBYSCORE', zkey, 0, now - 60000)
              return redis.call('ZCARD', zkey)
            end
            if daily > 0 and tonumber(redis.call('GET', KEYS[3]) or '0') >= daily then
              return -1
            end
            if count(KEYS[1]) >= qpm then
              return 0
            end
            if botQpm > 0 and count(KEYS[2]) >= botQpm then
              return 0
            end
            redis.call('ZADD', KEYS[1], now, member)
            redis.call('PEXPIRE', KEYS[1], 120000)
            if botQpm > 0 then
              redis.call('ZADD', KEYS[2], now, member)
              redis.call('PEXPIRE', KEYS[2], 120000)
            end
            redis.call('INCR', KEYS[3])
            redis.call('EXPIRE', KEYS[3], 90000)
            return 1
            """;

    private final JedisPooled jedis;
    private final String prefix;

    public RedisQuotaStore(JedisPooled jedis, String prefix) {
        this.jedis = jedis;
        this.prefix = prefix;
    }

    @Override
    public boolean tryAcquire(Scope scope, String openid, long nowMillis, ProactiveLimits limits) {
        Object result = jedis.eval(SCRIPT,
                List.of(relationKey(scope, openid), botKey(scope), dayKey(scope, openid)),
                List.of(String.valueOf(nowMillis),
                        String.valueOf(limits.relationQpm()),
                        String.valueOf(limits.relationDailyLimit()),
                        String.valueOf(scope == Scope.GROUP ? limits.botGroupQpm() : limits.botC2cQpm()),
                        nowMillis + ":" + Math.random()));
        return result instanceof Long l && l == 1L;
    }

    @Override
    public long retryAfterMillis(Scope scope, String openid, long nowMillis, ProactiveLimits limits) {
        String used = jedis.get(dayKey(scope, openid));
        if (used != null && Long.parseLong(used) >= limits.relationDailyLimit()) {
            return -1L;
        }
        long wait = oldestWait(relationKey(scope, openid), nowMillis, limits.relationQpm());
        int botQpm = scope == Scope.GROUP ? limits.botGroupQpm() : limits.botC2cQpm();
        if (botQpm > 0) {
            wait = Math.max(wait, oldestWait(botKey(scope), nowMillis, botQpm));
        }
        return Math.max(0L, wait);
    }

    @Override
    public int sentToday(Scope scope, String openid) {
        String used = jedis.get(dayKey(scope, openid));
        return used == null ? 0 : Integer.parseInt(used);
    }

    @Override
    public void reset() {
        var keys = jedis.keys(prefix + ":quota:*");
        if (!keys.isEmpty()) {
            jedis.del(keys.toArray(String[]::new));
        }
    }

    private long oldestWait(String key, long nowMillis, int limit) {
        if (limit <= 0) {
            return 0L;
        }
        List<Tuple> first = jedis.zrangeWithScores(key, 0, 0);
        if (first.isEmpty() || jedis.zcard(key) < limit) {
            return 0L;
        }
        return (long) first.get(0).getScore() + 60_000L - nowMillis;
    }

    private String relationKey(Scope scope, String openid) {
        return prefix + ":quota:rel:" + scope.name() + ":" + openid;
    }

    private String botKey(Scope scope) {
        return prefix + ":quota:bot:" + scope.name();
    }

    private String dayKey(Scope scope, String openid) {
        return prefix + ":quota:day:" + scope.name() + ":" + openid + ":" + LocalDate.now();
    }
}
