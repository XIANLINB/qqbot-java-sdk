package com.xuanji.qqbot.throttle;

import com.xuanji.qqbot.model.media.Scope;

/**
 * 主动消息配额存储 SPI。
 * <p>
 * 默认实现是 {@link ProactiveThrottle} 的单 JVM 内存表；多副本部署时可提供
 * Redis/DB 实现，通过
 * {@code new ProactiveThrottle(limits, clock, store)} 注入，实现跨实例共享配额。
 */
public interface ProactiveQuotaStore {

    /**
     * 尝试占用一条配额。
     *
     * @param scope     群聊/单聊
     * @param openid    群/用户 OpenID
     * @param nowMillis 当前毫秒
     * @param limits    配额
     * @return true 表示放行
     */
    boolean tryAcquire(Scope scope, String openid, long nowMillis, ProactiveLimits limits);

    /**
     * 距离下次可发送的毫秒数；-1 表示日配额用尽。
     *
     * @param scope     场景
     * @param openid    OpenID
     * @param nowMillis 当前毫秒
     * @param limits    配额
     * @return 等待毫秒；0 表示现在可发
     */
    long retryAfterMillis(Scope scope, String openid, long nowMillis, ProactiveLimits limits);

    /**
     * @param scope  场景
     * @param openid OpenID
     * @return 今日已发条数
     */
    int sentToday(Scope scope, String openid);

    /**
     * 清空全部计数。
     */
    void reset();
}
