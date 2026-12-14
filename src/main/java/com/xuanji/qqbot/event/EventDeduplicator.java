package com.xuanji.qqbot.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 事件去重。
 * <p>
 * 官方说明：为确保消息可达，同一消息可能被重复推送。
 * 去重键优先用 {@code messageId}（d.id），其次用信封 {@code eventId}；
 * 表态事件额外带上触发者、论坛帖子更新改按 {@code eventId}，避免把「同一目标的两次不同操作」误判成重复。
 * 采用带过期时间的内存缓存，避免长跑内存无限增长。
 * <p>
 * <b>语义是「至多一次」（at-most-once），不是「至少一次」（at-least-once）</b>：
 * 命中重复就静默丢弃，不做「等处理完再确认 / 失败重投」的状态机。因此
 * handler 抛异常时事件不会被重放，需要重试的业务请自己在 handler 里做幂等与重试。
 * 平台的重推只用来兜网络丢包，不承担业务重试语义。
 * <p>
 * 需要跨实例去重时，实现 {@link DedupStore}（Redis/JDBC）并通过
 * {@code new EventDeduplicator(store)} 注入。外部存储故障时降级到本地内存表并打 WARN，
 * <b>不会因此丢事件</b>（此时去重只在单实例内有效）。
 */
public final class EventDeduplicator implements DedupStore {
    private static final Logger log = LoggerFactory.getLogger(EventDeduplicator.class);

    private final ConcurrentHashMap<String, Long> seen = new ConcurrentHashMap<>();
    private final long ttlMillis;
    private final int maxEntries;
    /** 外部去重存储；null 表示使用内置内存表 */
    private final DedupStore external;
    /** 外部存储失败次数（日志节流用） */
    private final AtomicInteger externalFailures = new AtomicInteger();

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
            try {
                return !external.markIfNew(key, now, ttlMillis);
            } catch (RuntimeException e) {
                // Redis/JDBC 故障：降级到本地内存表，宁可单实例去重也不能把事件丢掉
                logExternalFailure(e);
                return !markIfNewLocal(key, now, ttlMillis);
            }
        }
        return !markIfNew(key, now, ttlMillis);
    }

    /** 首次失败与每 100 次失败各打一条，避免外部存储长时间故障时刷屏。 */
    private void logExternalFailure(RuntimeException e) {
        int c = externalFailures.incrementAndGet();
        if (c == 1 || c % 100 == 0) {
            log.warn("[dedup] 外部去重存储不可用（第 {} 次），已降级为本地内存去重: {}",
                    c, e.toString());
        }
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
        return markIfNewLocal(key, now, ttlMillis);
    }

    private boolean markIfNewLocal(String key, long now, long ttlMillis) {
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
        String eventId = event.eventId();
        // 论坛帖子更新只有 thread_id 一个主体 id，而「同一帖子被多次修改」是不同事件，
        // 必须按信封 event_id 去重，否则第二次修改会被当成重复丢掉。
        boolean preferEventId = EventType.FORUM_THREAD_UPDATE.equals(type);
        if (!preferEventId && msgId != null && !msgId.isBlank()) {
            // 表态：同一个目标消息上「不同用户 / 同一用户的不同表情」是独立事件
            if (isReaction(type)) {
                String author = event.authorId();
                String emoji = reactionEmojiId(event);
                if (author != null && !author.isBlank()) {
                    return "m:" + prefix + msgId + ":" + author
                            + (emoji == null || emoji.isBlank() ? "" : ":" + emoji);
                }
            }
            return "m:" + prefix + msgId;
        }
        if (eventId != null && !eventId.isBlank()) {
            return "e:" + prefix + eventId;
        }
        if (msgId != null && !msgId.isBlank()) {
            // 没有信封 id 时退回 messageId：单实例内仍能拦住重复推送
            return "m:" + prefix + msgId;
        }
        return null;
    }

    private static boolean isReaction(String type) {
        return EventType.MESSAGE_REACTION_ADD.equals(type)
                || EventType.MESSAGE_REACTION_REMOVE.equals(type);
    }

    /** 表态事件的表情 id：d.emoji.id；没有原始报文时返回 null。 */
    private static String reactionEmojiId(Event event) {
        if (!(event instanceof ChannelRawEvent raw) || raw.raw() == null) {
            return null;
        }
        return raw.raw().path("emoji").path("id").asText(null);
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
                    .limit(Math.max(maxEntries / 4, 1))
                    .map(Map.Entry::getKey)
                    .toList()
                    .forEach(seen::remove);
        }
    }
}
