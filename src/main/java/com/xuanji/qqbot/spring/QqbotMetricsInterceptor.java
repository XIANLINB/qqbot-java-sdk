package com.xuanji.qqbot.spring;

import com.xuanji.qqbot.event.EventContext;
import com.xuanji.qqbot.event.EventInterceptor;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

import java.util.concurrent.TimeUnit;

/**
 * 把事件流量接进 Micrometer（Prometheus / OTLP 等）。
 * <p>
 * 产出指标：
 * <ul>
 *   <li>{@code qqbot.events.received}（counter，tags: bot, type）</li>
 *   <li>{@code qqbot.events.duration}（timer，tags: bot, type）</li>
 *   <li>{@code qqbot.events.interrupted}（counter，被拦截器中断）</li>
 *   <li>{@code qqbot.events.errors}（counter，处理异常）</li>
 * </ul>
 */
public class QqbotMetricsInterceptor implements EventInterceptor {
    private final MeterRegistry registry;
    private final String bot;

    /**
     * @param registry Micrometer 注册表
     * @param bot      机器人标识
     */
    public QqbotMetricsInterceptor(MeterRegistry registry, String bot) {
        this.registry = registry;
        this.bot = bot == null ? "" : bot;
    }

    @Override
    public int order() {
        return Integer.MIN_VALUE + 100;
    }

    @Override
    public void before(EventContext ctx) {
        String type = String.valueOf(ctx.type());
        registry.counter("qqbot.events.received", "bot", bot, "type", type).increment();
    }

    @Override
    public void after(EventContext ctx) {
        String type = String.valueOf(ctx.type());
        Timer.builder("qqbot.events.duration")
                .tags("bot", bot, "type", type)
                .register(registry)
                .record(ctx.elapsedMs(), TimeUnit.MILLISECONDS);
        if (ctx.interrupted()) {
            registry.counter("qqbot.events.interrupted", "bot", bot, "type", type).increment();
        }
    }

    @Override
    public void onError(EventContext ctx, Throwable ex) {
        registry.counter("qqbot.events.errors", "bot", bot, "type", String.valueOf(ctx.type())).increment();
    }
}
