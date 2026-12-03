package com.xuanji.qqbot.event;

/**
 * 事件去重存储 SPI。
 * <p>
 * 默认实现是 {@link EventDeduplicator} 的内存表；跨实例部署时可实现 Redis/JDBC 版本，
 * 通过 {@code new EventDeduplicator(store)} 注入。
 */
public interface DedupStore {

    /**
     * 标记 key；已存在且未过期返回 false。
     *
     * @param key       去重键
     * @param nowMillis 当前毫秒
     * @param ttlMillis 过期时长
     * @return true 表示首次出现
     */
    boolean markIfNew(String key, long nowMillis, long ttlMillis);
}
