package com.xuanji.qqbot.redis;

import com.xuanji.qqbot.event.DedupStore;
import redis.clients.jedis.JedisPooled;
import redis.clients.jedis.params.SetParams;

/**
 * Redis 事件去重：{@code SET NX PX}。
 */
public final class RedisDedupStore implements DedupStore {
    private final JedisPooled jedis;
    private final String prefix;

    public RedisDedupStore(JedisPooled jedis, String prefix) {
        this.jedis = jedis;
        this.prefix = prefix;
    }

    @Override
    public boolean markIfNew(String key, long nowMillis, long ttlMillis) {
        String result = jedis.set(prefix + ":dedup:" + key, "1",
                SetParams.setParams().nx().px(Math.max(1000L, ttlMillis)));
        return "OK".equals(result);
    }
}
