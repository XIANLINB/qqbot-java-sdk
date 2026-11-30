package com.xuanji.qqbot.event;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 事件分发不能因为线程池拒绝或 handler 抛异常而中断（更不能把异常抛回收包线程）。
 */
class EventsFallbackTest {

    private static GroupMemberAdd event() {
        return new GroupMemberAdd("G1", null, "M1", 0L, "ENV1");
    }

    @Test
    void rejectedExecutorFallsBackToInlineExecution() {
        Executor boom = task -> {
            throw new RejectedExecutionException("queue full");
        };
        Events events = new Events(boom);
        List<String> seen = new ArrayList<>();
        events.on(GroupMemberAdd.class, e -> seen.add("handled"));

        events.dispatch(event());

        // 线程池拒绝后改在调用线程执行，事件不会丢
        assertEquals(1, seen.size());
    }

    @Test
    void throwingListenerDoesNotStopOthers() {
        Events events = new Events(Runnable::run);
        List<String> seen = new ArrayList<>();
        events.on(GroupMemberAdd.class, e -> {
            throw new IllegalStateException("handler boom");
        });
        events.on(GroupMemberAdd.class, e -> seen.add("second"));

        events.dispatch(event());

        assertEquals(1, seen.size());
    }

    @Test
    void nullEventIgnored() {
        Events events = new Events(Runnable::run);
        events.dispatch(null);
    }
}
