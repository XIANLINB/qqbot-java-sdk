package com.xuanji.qqbot.redis;

import com.xuanji.qqbot.http.TokenStore;
import redis.clients.jedis.JedisPooled;

import java.time.Instant;

/**
 * Redis access_token 共享：value = {@code token|expiresAtEpochMillis}。
 */
public final class RedisTokenStore implements TokenStore {
    private final JedisPooled jedis;
    private final String prefix;

    public RedisTokenStore(JedisPooled jedis, String prefix) {
        this.jedis = jedis;
        this.prefix = prefix;
    }

    @Override
    public StoredToken get(String appId) {
        String raw = jedis.get(prefix + ":token:" + appId);
        if (raw == null) {
            return null;
        }
        int split = raw.lastIndexOf('|');
        if (split <= 0) {
            return null;
        }
        try {
            String token = raw.substring(0, split);
            Instant expiresAt = Instant.ofEpochMilli(Long.parseLong(raw.substring(split + 1)));
            if (expiresAt.isBefore(Instant.now())) {
                return null;
            }
            return new StoredToken(token, expiresAt);
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Override
    public void put(String appId, StoredToken value) {
        if (value == null || value.token() == null || value.expiresAt() == null) {
            return;
        }
        long ttl = Math.max(1000L, value.expiresAt().toEpochMilli() - System.currentTimeMillis());
        jedis.set(prefix + ":token:" + appId,
                value.token() + "|" + value.expiresAt().toEpochMilli(),
                redis.clients.jedis.params.SetParams.setParams().px(ttl));
    }

    @Override
    public void remove(String appId) {
        jedis.del(prefix + ":token:" + appId);
    }
}
