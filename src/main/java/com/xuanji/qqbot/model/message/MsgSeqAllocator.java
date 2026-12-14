package com.xuanji.qqbot.model.message;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 被动回复 msg_seq 自动分配。
 * <p>
 * 同一 msg_id 每次 +1，避免官方「同 msg_id+msg_seq 重复发送失败」。
 * 被动回复窗口最长 60 分钟，因此这里按 TTL + 容量上限回收：
 * 过期的 msg_id 不会再被回复，持续保留只会让长跑实例内存单调增长。
 * <p>
 * 注入外部存储（Redis）时优先用它做跨实例自增；外部存储故障时降级到本地内存表并打 WARN，
 * 保证回复路径不会因为 Redis 抖动直接抛异常（此时序号只在单实例内唯一）。
 */
public final class MsgSeqAllocator implements MsgSeqStore {
    private static final Logger log = LoggerFactory.getLogger(MsgSeqAllocator.class);
    /** 被动回复窗口：60 分钟；超过该时间未再使用的 msg_id 可以安全淘汰。 */
    private static final long TTL_MILLIS = 60 * 60 * 1000L;
    /** 最多保留的 msg_id 数；超过后先清过期，再按最久未使用淘汰 1/4。 */
    private static final int MAX_ENTRIES = 8192;

    private final ConcurrentHashMap<String, Entry> map = new ConcurrentHashMap<>();
    private final long ttlMillis;
    private final int maxEntries;
    /** 外部存储；null 使用内存表 */
    private final MsgSeqStore external;
    /** 外部存储失败次数（日志节流用） */
    private final AtomicInteger externalFailures = new AtomicInteger();

    /**
     * 默认 TTL 60 分钟、最多 8192 个 msg_id。
     */
    public MsgSeqAllocator() {
        this(TTL_MILLIS, MAX_ENTRIES, null);
    }

    /**
     * @param external 外部存储（Redis/JDBC）
     */
    public MsgSeqAllocator(MsgSeqStore external) {
        this(TTL_MILLIS, MAX_ENTRIES, external);
    }

    /**
     * @param ttlMillis  记录保留时长（毫秒）
     * @param maxEntries 最大条目数
     */
    public MsgSeqAllocator(long ttlMillis, int maxEntries) {
        this(ttlMillis, maxEntries, null);
    }

    /**
     * @param ttlMillis  记录保留时长（毫秒）
     * @param maxEntries 最大条目数
     * @param external   外部存储；null 使用内存表
     */
    public MsgSeqAllocator(long ttlMillis, int maxEntries, MsgSeqStore external) {
        this.ttlMillis = Math.max(ttlMillis, 1000L);
        this.maxEntries = Math.max(maxEntries, 64);
        this.external = external;
    }

    /**
     * 取该 msg_id 的下一个序号（首次为 1）。
     *
     * @param msgId 原消息 id
     * @return 下一 seq
     */
    public int next(String msgId) {
        if (msgId == null || msgId.isBlank()) {
            return 1;
        }
        if (external != null) {
            try {
                return external.next(msgId);
            } catch (RuntimeException e) {
                // Redis/JDBC 故障：降级本地自增，别让被动回复整个抛异常
                logExternalFailure(e);
            }
        }
        return nextLocal(msgId);
    }

    /** 首次失败与每 100 次失败各打一条，避免外部存储长时间故障时刷屏。 */
    private void logExternalFailure(RuntimeException e) {
        int c = externalFailures.incrementAndGet();
        if (c == 1 || c % 100 == 0) {
            log.warn("[msg_seq] 外部存储不可用（第 {} 次），已降级为本地自增: {}", c, e.toString());
        }
    }

    private int nextLocal(String msgId) {
        long now = System.currentTimeMillis();
        Entry entry = map.compute(msgId, (k, old) -> old == null
                ? new Entry(1, now)
                : new Entry(old.seq() + 1, now));
        if (map.size() > maxEntries) {
            purge(now);
        }
        return entry.seq();
    }

    /**
     * 重置某 msg_id 的序号（可选，一般不用）。
     *
     * @param msgId 原消息 id
     */
    public void reset(String msgId) {
        if (msgId != null) {
            map.remove(msgId);
        }
    }

    /**
     * @return 当前保留的 msg_id 数（测试/诊断用）
     */
    public int size() {
        return map.size();
    }

    private void purge(long now) {
        map.entrySet().removeIf(e -> now - e.getValue().lastUsed() > ttlMillis);
        int overflow = map.size() - maxEntries;
        if (overflow <= 0) {
            return;
        }
        int target = Math.max(overflow, maxEntries / 4);
        map.entrySet().stream()
                .sorted(java.util.Comparator.comparingLong(e -> e.getValue().lastUsed()))
                .limit(target)
                .map(java.util.Map.Entry::getKey)
                .toList()
                .forEach(map::remove);
    }

    private record Entry(int seq, long lastUsed) {
    }
}
