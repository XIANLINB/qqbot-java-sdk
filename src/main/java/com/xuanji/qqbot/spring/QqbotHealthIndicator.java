package com.xuanji.qqbot.spring;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;

/**
 * Actuator 健康检查（Spring Boot 3 分支）：把每台机器人的接入状态暴露给编排/监控。
 * <p>
 * Boot 4 把健康接口从 {@code org.springframework.boot.actuate.health} 迁到了
 * {@code org.springframework.boot.health.contributor}，对应实现见
 * {@link QqbotHealthContributor}；状态判定规则见 {@link BotHealthSnapshot}。
 * 每台机器人的详情（名称、模式、状态、最后 close code、下次重连倒计时）都在 details 里。
 */
public class QqbotHealthIndicator implements HealthIndicator {
    private final BotRegistry registry;

    /**
     * @param registry 多机器人注册表
     */
    public QqbotHealthIndicator(BotRegistry registry) {
        this.registry = registry;
    }

    @Override
    public Health health() {
        BotHealthSnapshot snapshot = BotHealthSnapshot.of(registry);
        Health.Builder builder = switch (snapshot.status()) {
            case "UP" -> Health.up();
            case "DOWN" -> Health.down();
            case "UNKNOWN" -> Health.unknown();
            default -> Health.status(snapshot.status());
        };
        return builder.withDetails(snapshot.details()).build();
    }
}
