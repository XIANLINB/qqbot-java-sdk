package com.xuanji.qqbot.event;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 事件去重。
 * <p>
 * 官方说明：为确保消息可达，同一消息可能被重复推送。
 * 去重键优先用 {@code messageId}（d.id），其次用信封 {@code eventId}。
 * 采用带过期时间的内存缓存，避免长跑内存无限增长。
 * <p>
 * 需要跨实例去重时，实现 {@link DedupStore}（Redis/JDBC）并通过
 * {@code new EventDeduplicator(store)} 注入。
 */
public final class EventDeduplicator implements DedupStore {
    private final ConcurrentHashMap<String, Long> seen = new ConcurrentHashMap<>();
    private final long ttlMillis;
    private final int maxEntries;
    /** 外部去重存储；null 表示使用内置内存表 */
    private final DedupStore external;

    /**
     * @param ttlMillis  记录保留时长（毫秒），默认 10 分钟
     * @param maxEntries 最大缓存条数，超出按插入序淘汰约 1/4
     */
    public EventDeduplicator(long ttlMillis, int maxEntries) {
        this(ttlMillis, maxEntries, null);
    }

    /**
     * @param ttlMillis  记录保留时长（毫秒）
     * @param maxEntries 最大缓存条数
     * @param external   外部去重存储；null 使用内置内存表
     */
    public EventDeduplicator(long ttlMillis, int maxEntries, DedupStore external) {
        this.ttlMillis = Math.max(ttlMillis, 1000L);
        this.maxEntries = Math.max(maxEntries, 64);
        this.external = external;
    }

    /**
     * @param external 外部去重存储
     */
    public EventDeduplicator(DedupStore external) {
        this(10 * 60 * 1000L, 4096, external);
    }

    public EventDeduplicator() {
        this(10 * 60 * 1000L, 4096, null);
    }

    /**
     * 若已处理过则返回 true（应丢弃）；否则记录并返回 false。
     *
     * @param event 事件
     * @return true=重复
     */
    public boolean isDuplicate(Event event) {
        if (event == null) {
            return false;
        }
        String key = keyOf(event);
        if (key == null || key.isBlank()) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (external != null) {
            return !external.markIfNew(key, now, ttlMillis);
        }
        return !markIfNew(key, now, ttlMillis);
    }

    /**
     * 标记一个新 key；已存在且未过期返回 false。
     *
     * @param key       去重键
     * @param now       当前毫秒
     * @param ttlMillis 过期时长
     * @return true 表示首次出现
     */
    @Override
    public boolean markIfNew(String key, long now, long ttlMillis) {
        if (key == null || key.isBlank()) {
            return true;
        }
        purgeIfFull();
        Long prev = seen.putIfAbsent(key, now);
        if (prev == null) {
            return true;
        }
        if (now - prev > ttlMillis) {
            seen.put(key, now);
            return true;
        }
        return false;
    }

    private String keyOf(Event event) {
        // 去重键必须包含事件类型：频道域的删除/表态/审核事件会复用同一个消息 id
        // （MESSAGE_CREATE 的 d.id、REACTION 的 target_id、DELETE 的 id 可能相同），
        // 只用 messageId 会把后到的事件误判成重复而静默丢弃。
        String type = event.type();
        String prefix = type == null || type.isBlank() ? "" : type + ":";
        String msgId = event.messageId();
        if (msgId != null && !msgId.isBlank()) {
            return "m:" + prefix + msgId;
        }
        String eventId = event.eventId();
        if (eventId != null && !eventId.isBlank()) {
            return "e:" + prefix + eventId;
        }
        return null;
    }

    private void purgeIfFull() {
        if (seen.size() < maxEntries) {
            return;
        }
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<String, Long>> it = seen.entrySet().iterator();
        while (it.hasNext() && seen.size() > maxEntries * 3 / 4) {
            Map.Entry<String, Long> e = it.next();
            if (now - e.getValue() > ttlMillis) {
                it.remove();
            }
        }
        // 仍满则再删最旧一批
        if (seen.size() >= maxEntries) {
            seen.entrySet().stream()
                    .sorted(Map.Entry.comparingByValue())
                    .limit(maxEntries / 4)
                    .map(Map.Entry::getKey)
                    .toList()
                    .forEach(seen::remove);
        }
    }
}
