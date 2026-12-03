package com.xuanji.qqbot.redis;

import com.xuanji.qqbot.model.message.MsgSeqStore;
import redis.clients.jedis.JedisPooled;

/**
 * Redis 被动 msg_seq：{@code INCR + EXPIRE}。
 */
public final class RedisMsgSeqStore implements MsgSeqStore {
    private final JedisPooled jedis;
    private final String prefix;

    public RedisMsgSeqStore(JedisPooled jedis, String prefix) {
        this.jedis = jedis;
        this.prefix = prefix;
    }

    @Override
    public int next(String msgId) {
        String key = prefix + ":seq:" + msgId;
        long n = jedis.incr(key);
        if (n == 1L) {
            jedis.pexpire(key, 60 * 60 * 1000L);
        }
        return (int) Math.min(n, Integer.MAX_VALUE);
    }
}
