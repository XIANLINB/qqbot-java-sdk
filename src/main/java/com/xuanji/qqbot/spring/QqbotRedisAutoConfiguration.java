package com.xuanji.qqbot.spring;

import com.xuanji.qqbot.ClusterStores;
import com.xuanji.qqbot.redis.RedisStores;
import com.xuanji.qqbot.webhook.ReplayStore;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Redis 跨实例存储自动配置。
 * <p>
 * 条件：classpath 有 Jedis + {@code xuanji.cluster.enabled=true}（默认 false）。
 * 未启用时 core 使用内存实现，行为不变。
 */
@AutoConfiguration(after = XuanjiAutoConfiguration.class)
@ConditionalOnClass(name = "redis.clients.jedis.JedisPooled")
@ConditionalOnProperty(prefix = "xuanji.cluster", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(XuanjiProperties.class)
public class QqbotRedisAutoConfiguration {

    /**
     * @param props 配置
     * @return Redis 存储工厂
     */
    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean(RedisStores.class)
    public RedisStores qqbotRedisStores(XuanjiProperties props) {
        XuanjiProperties.Cluster c = props.getCluster();
        return RedisStores.create(c.getHost(), c.getPort(), c.getPrefix());
    }

    /**
     * @param stores Redis 存储
     * @return 跨实例存储集合
     */
    @Bean
    @ConditionalOnMissingBean(ClusterStores.class)
    public ClusterStores qqbotClusterStores(RedisStores stores) {
        return new ClusterStores(stores.token(), stores.dedup(), stores.msgSeq(), stores.quota());
    }

    /**
     * @param stores Redis 存储
     * @return Webhook 防重放存储
     */
    @Bean
    @ConditionalOnMissingBean(ReplayStore.class)
    public ReplayStore qqbotReplayStore(RedisStores stores) {
        return stores.replay();
    }
}
