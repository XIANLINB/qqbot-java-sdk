package com.xuanji.qqbot.redis;

import com.xuanji.qqbot.webhook.ReplayStore;
import redis.clients.jedis.JedisPooled;
import redis.clients.jedis.params.SetParams;

/**
 * Redis Webhook 防重放：{@code SET NX PX}。
 */
public final class RedisReplayStore implements ReplayStore {
    private final JedisPooled jedis;
    private final String prefix;

    public RedisReplayStore(JedisPooled jedis, String prefix) {
        this.jedis = jedis;
        this.prefix = prefix;
    }

    @Override
    public boolean markIfNew(String key, long ttlMillis) {
        String result = jedis.set(prefix + ":replay:" + key, "1",
                SetParams.setParams().nx().px(Math.max(1000L, ttlMillis)));
        return "OK".equals(result);
    }
}
