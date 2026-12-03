package com.xuanji.qqbot.webhook;

/**
 * Webhook 防重放存储 SPI。
 * <p>
 * 默认是 {@link WebhookCodec} 的单 JVM 内存表；多副本部署时可提供 Redis 实现，
 * 让同一签名在所有实例上只能被接受一次。
 */
public interface ReplayStore {

    /**
     * @param key       去重键（timestamp:signature）
     * @param ttlMillis 保留时长
     * @return true 表示首次出现
     */
    boolean markIfNew(String key, long ttlMillis);
}
