package com.xuanji.qqbot.redis;

import com.xuanji.qqbot.event.DedupStore;
import com.xuanji.qqbot.http.TokenStore;
import com.xuanji.qqbot.model.message.MsgSeqStore;
import com.xuanji.qqbot.throttle.ProactiveQuotaStore;
import com.xuanji.qqbot.webhook.ReplayStore;
import redis.clients.jedis.JedisPooled;

import java.util.Objects;

/**
 * Redis 跨实例存储工厂。
 * <p>
 * 可选依赖：使用前需引入 {@code redis.clients:jedis}。典型用法：
 * <pre>{@code
 * RedisStores stores = RedisStores.create("redis.internal", 6379, "qqbot");
 * Bot bot = Bot.builder()
 *     .appId(...).appSecret(...)
 *     .clusterStores(new ClusterStores(stores.token(), stores.dedup(),
 *             stores.msgSeq(), stores.quota()))
 *     .build();
 * // Webhook 场景另外把 stores.replay() 注册为 ReplayStore Bean
 * }</pre>
 * 所有 key 都以 {@code prefix} 开头，便于多环境隔离与清理。
 */
public final class RedisStores implements AutoCloseable {
    private final JedisPooled jedis;
    private final String prefix;

    /**
     * @param jedis  Jedis 连接池
     * @param prefix key 前缀，如 {@code qqbot:prod}
     */
    public RedisStores(JedisPooled jedis, String prefix) {
        this.jedis = Objects.requireNonNull(jedis, "jedis");
        this.prefix = prefix == null || prefix.isBlank() ? "qqbot" : prefix;
    }

    /**
     * @param host   Redis 主机
     * @param port   Redis 端口
     * @param prefix key 前缀
     * @return 存储工厂
     */
    public static RedisStores create(String host, int port, String prefix) {
        return new RedisStores(new JedisPooled(host, port), prefix);
    }

    /**
     * @return access_token 共享存储
     */
    public TokenStore token() {
        return new RedisTokenStore(jedis, prefix);
    }

    /**
     * @return 事件去重存储
     */
    public DedupStore dedup() {
        return new RedisDedupStore(jedis, prefix);
    }

    /**
     * @return 被动 msg_seq 存储
     */
    public MsgSeqStore msgSeq() {
        return new RedisMsgSeqStore(jedis, prefix);
    }

    /**
     * @return 主动消息配额存储
     */
    public ProactiveQuotaStore quota() {
        return new RedisQuotaStore(jedis, prefix);
    }

    /**
     * @return Webhook 防重放存储
     */
    public ReplayStore replay() {
        return new RedisReplayStore(jedis, prefix);
    }

    @Override
    public void close() {
        jedis.close();
    }
}
