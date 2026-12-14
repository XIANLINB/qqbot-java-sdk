package com.xuanji.qqbot.model.message;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 被动回复 msg_seq 分配：官方要求「同 msg_id + msg_seq 重复发送会失败」，
 * 所以每个 msg_id 必须从 1 起严格自增，且并发下不能漏号、不能重复。
 */
class MsgSeqAllocatorTest {

    @Test
    void incrementsPerMessageId() {
        MsgSeqAllocator alloc = new MsgSeqAllocator();
        assertEquals(1, alloc.next("A"));
        assertEquals(2, alloc.next("A"));
        assertEquals(3, alloc.next("A"));
        // 不同 msg_id 互不影响
        assertEquals(1, alloc.next("B"));
        assertEquals(4, alloc.next("A"));
    }

    @Test
    void blankMsgIdAlwaysReturnsOne() {
        MsgSeqAllocator alloc = new MsgSeqAllocator();
        assertEquals(1, alloc.next(null));
        assertEquals(1, alloc.next(""));
        assertEquals(1, alloc.next("   "));
    }

    @Test
    void resetStartsOver() {
        MsgSeqAllocator alloc = new MsgSeqAllocator();
        alloc.next("A");
        alloc.next("A");
        alloc.reset("A");
        assertEquals(1, alloc.next("A"));
        alloc.reset(null);
        assertEquals(2, alloc.next("A"));
    }

    /** 并发下同一 msg_id 的序号必须 1..N 连续且无重复（漏号会被平台判重复/越界）。 */
    @Test
    void concurrentSequenceIsDenseAndUnique() throws Exception {
        MsgSeqAllocator alloc = new MsgSeqAllocator();
        int threads = 8;
        int perThread = 50;
        int total = threads * perThread;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Integer> results = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        try {
            for (int t = 0; t < threads; t++) {
                pool.submit(() -> {
                    try {
                        start.await();
                        for (int i = 0; i < perThread; i++) {
                            results.add(alloc.next("MSG"));
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }
            start.countDown();
            assertTrue(done.await(10, TimeUnit.SECONDS), "并发任务未在 10s 内完成");
        } finally {
            pool.shutdownNow();
        }
        Set<Integer> distinct = new HashSet<>(results);
        assertEquals(total, results.size(), "分配次数不对");
        assertEquals(total, distinct.size(), "并发分配出现重复序号");
        assertEquals(total, Collections.max(distinct), "序号不连续（漏号）");
        // 下一个应为 total+1
        assertEquals(total + 1, alloc.next("MSG"));
    }

    @Test
    void entriesAreBounded() {
        MsgSeqAllocator allocator = new MsgSeqAllocator(60_000L, 64);
        for (int i = 0; i < 2000; i++) {
            allocator.next("msg-" + i);
        }
        org.junit.jupiter.api.Assertions.assertTrue(allocator.size() <= 64,
                "msg_seq 分配器必须有界，实际=" + allocator.size());
    }

    @Test
    void supportsExternalStore() {
        java.util.concurrent.atomic.AtomicInteger counter = new java.util.concurrent.atomic.AtomicInteger();
        MsgSeqAllocator allocator = new MsgSeqAllocator(id -> counter.incrementAndGet());
        assertEquals(1, allocator.next("M1"));
        assertEquals(2, allocator.next("M1"));
        assertEquals(2, counter.get());
    }

    /** Redis 故障时被动回复不能直接抛异常：降级本地自增，序号照样从 1 递增。 */
    @Test
    void externalStoreFailureFallsBackToLocalCounter() {
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        MsgSeqAllocator allocator = new MsgSeqAllocator(id -> {
            calls.incrementAndGet();
            throw new IllegalStateException("redis down");
        });
        assertEquals(1, allocator.next("M1"), "外部存储故障时应降级本地自增而不是抛异常");
        assertEquals(2, allocator.next("M1"));
        assertEquals(1, allocator.next("M2"), "不同 msg_id 互不影响");
        assertEquals(3, calls.get(), "每次都应先尝试外部存储");
    }
}
