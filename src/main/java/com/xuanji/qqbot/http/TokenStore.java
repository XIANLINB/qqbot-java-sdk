package com.xuanji.qqbot.http;

import java.time.Instant;

/**
 * access_token 跨实例存储 SPI。
 * <p>
 * 默认只有单实例内存缓存；多副本部署时可提供 Redis 实现，让所有实例共享同一个 token，
 * 避免每个副本各自请求 token 端点触发频控。
 */
public interface TokenStore {

    /**
     * 存储的 token。
     *
     * @param token     裸 access_token
     * @param expiresAt 绝对过期时刻
     */
    record StoredToken(String token, Instant expiresAt) {
    }

    /**
     * @param appId 机器人 AppID
     * @return 已存 token；不存在/损坏返回 null
     */
    StoredToken get(String appId);

    /**
     * @param appId 机器人 AppID
     * @param value token 与过期时刻
     */
    void put(String appId, StoredToken value);

    /**
     * @param appId 机器人 AppID
     */
    void remove(String appId);
}
