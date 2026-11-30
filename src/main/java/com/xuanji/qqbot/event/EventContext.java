package com.xuanji.qqbot.event;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 单次事件处理上下文，供 {@link EventInterceptor} 链共享状态。
 * <p>
 * 与上层框架的"中间件"用途一致：拦截器可以读事件、放自定义属性、决定不再往下传
 * （{@link #interrupt()}），业务监听是否被执行由框架/拦截器决定。
 */
public final class EventContext {
    private final Event event;
    private final long startNanos = System.nanoTime();
    private final Map<String, Object> attributes = new ConcurrentHashMap<>();
    private volatile boolean interrupted;

    /**
     * @param event 事件
     */
    public EventContext(Event event) {
        this.event = event;
    }

    /**
     * @return 事件
     */
    public Event event() {
        return event;
    }

    /**
     * @return 事件类型 t
     */
    public String type() {
        return event == null ? null : event.type();
    }

    /**
     * 写入自定义属性（拦截器之间共享）。
     *
     * @param key   键
     * @param value 值
     * @return this
     */
    public EventContext put(String key, Object value) {
        if (key != null && value != null) {
            attributes.put(key, value);
        }
        return this;
    }

    /**
     * @param key  键
     * @param type 目标类型
     * @param <T>  类型
     * @return 属性值
     */
    public <T> T attr(String key, Class<T> type) {
        Object v = key == null ? null : attributes.get(key);
        return type.isInstance(v) ? type.cast(v) : null;
    }

    /**
     * @param key 键
     * @return 属性值
     */
    public Optional<Object> attr(String key) {
        return Optional.ofNullable(attributes.get(key));
    }

    /**
     * @return 全部属性（只读视图）
     */
    public Map<String, Object> attributes() {
        return Map.copyOf(attributes);
    }

    /**
     * 中断后续处理（不再调用业务监听）。
     */
    public void interrupt() {
        this.interrupted = true;
    }

    /**
     * @return 是否已中断
     */
    public boolean interrupted() {
        return interrupted;
    }

    /**
     * @return 从创建到现在的毫秒数
     */
    public long elapsedMs() {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }
}
