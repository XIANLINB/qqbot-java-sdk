package com.xuanji.qqbot.event;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventInterceptorTest {

    private static GroupMemberAdd event() {
        return new GroupMemberAdd("G1", null, "M1", 0L, "ENV1");
    }

    @Test
    void chainRunsInOrderAndAfterIsReversed() {
        Events events = new Events(Runnable::run);
        List<String> trace = new ArrayList<>();
        events.addInterceptor(new EventInterceptor() {
            @Override
            public int order() {
                return 2;
            }

            @Override
            public void before(EventContext ctx) {
                trace.add("before2");
            }

            @Override
            public void after(EventContext ctx) {
                trace.add("after2");
            }
        });
        events.addInterceptor(new EventInterceptor() {
            @Override
            public int order() {
                return 1;
            }

            @Override
            public void before(EventContext ctx) {
                trace.add("before1");
            }

            @Override
            public void after(EventContext ctx) {
                trace.add("after1");
            }
        });
        events.on(GroupMemberAdd.class, e -> trace.add("listener"));

        events.dispatch(event());

        assertEquals(List.of("before1", "before2", "listener", "after2", "after1"), trace);
    }

    @Test
    void interruptSkipsListeners() {
        Events events = new Events(Runnable::run);
        List<String> seen = new ArrayList<>();
        events.addInterceptor(new EventInterceptor() {
            @Override
            public void before(EventContext ctx) {
                ctx.put("handled", Boolean.TRUE);
                ctx.interrupt();
            }
        });
        events.on(GroupMemberAdd.class, e -> seen.add("listener"));

        events.dispatch(event());

        assertTrue(seen.isEmpty());
    }

    @Test
    void sharedAttributesVisibleToNextInterceptor() {
        Events events = new Events(Runnable::run);
        List<String> seen = new ArrayList<>();
        events.addInterceptor(new EventInterceptor() {
            @Override
            public int order() {
                return 1;
            }

            @Override
            public void before(EventContext ctx) {
                ctx.put("perm", "ok");
            }
        });
        events.addInterceptor(new EventInterceptor() {
            @Override
            public int order() {
                return 2;
            }

            @Override
            public void before(EventContext ctx) {
                seen.add(ctx.attr("perm", String.class));
            }
        });

        events.dispatch(event());

        assertEquals(List.of("ok"), seen);
    }

    @Test
    void throwingInterceptorDoesNotBreakChain() {
        Events events = new Events(Runnable::run);
        List<String> seen = new ArrayList<>();
        events.addInterceptor(new EventInterceptor() {
            @Override
            public void before(EventContext ctx) {
                throw new IllegalStateException("boom");
            }
        });
        events.on(GroupMemberAdd.class, e -> seen.add("listener"));

        events.dispatch(event());

        assertEquals(1, seen.size());
        assertFalse(events.interceptors().isEmpty());
    }

    @Test
    void businessExceptionReachesOnError() {
        Events events = new Events(Runnable::run);
        List<Throwable> errors = new ArrayList<>();
        events.addInterceptor(new EventInterceptor() {
            @Override
            public void onError(EventContext ctx, Throwable ex) {
                errors.add(ex);
            }
        });
        events.on(GroupMemberAdd.class, e -> {
            throw new IllegalArgumentException("handler boom");
        });

        events.dispatch(event());

        // 业务异常仍被隔离（不影响其他监听器），但必须通知拦截器，供指标/告警使用
        assertEquals(1, errors.size());
        assertTrue(errors.get(0) instanceof IllegalArgumentException);
    }
}
