package com.xuanji.qqbot.event;

/**
 * 事件拦截器：在业务监听前后插入通用逻辑（日志、指标、鉴权、权限、会话、审计…）。
 * <p>
 * 设计目的：让上层框架**不必再替换 {@code Events} 本身**（那是靠
 * {@code @ConditionalOnMissingBean} 抢注册器的做法，容易和 SDK 默认实现打架），
 * 而是注册一个或多个拦截器，SDK 保证顺序执行。
 * <p>
 * 执行顺序：{@link #before} 按注册顺序，{@link #after} 按注册逆序（与常见中间件语义一致）。
 * 拦截器内抛异常不会影响其他拦截器与业务监听，只记 ERROR 日志。
 */
public interface EventInterceptor {

    /**
     * @return 名称（日志与排序用），默认类名
     */
    default String name() {
        return getClass().getSimpleName();
    }

    /**
     * @return 顺序，值小的先执行；默认 0
     */
    default int order() {
        return 0;
    }

    /**
     * 事件处理前调用。
     *
     * @param ctx 上下文
     */
    default void before(EventContext ctx) {
    }

    /**
     * 事件处理后调用（业务监听执行完或中断后）。
     *
     * @param ctx 上下文
     */
    default void after(EventContext ctx) {
    }

    /**
     * 上下文生命周期内的异常回调（业务监听异常也会走到这里）。
     *
     * @param ctx 上下文
     * @param ex  异常
     */
    default void onError(EventContext ctx, Throwable ex) {
    }
}
