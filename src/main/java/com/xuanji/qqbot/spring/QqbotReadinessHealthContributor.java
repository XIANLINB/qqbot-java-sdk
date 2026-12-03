package com.xuanji.qqbot.spring;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

/**
 * 就绪检查（Spring Boot 4）：语义与 Boot 3 分支一致。
 */
public class QqbotReadinessHealthContributor implements HealthIndicator {
    private final BotRegistry registry;

    /**
     * @param registry 多机器人注册表
     */
    public QqbotReadinessHealthContributor(BotRegistry registry) {
        this.registry = registry;
    }

    @Override
    public Health health() {
        String status = BotHealthSnapshot.readinessStatus(registry);
        Health.Builder builder = switch (status) {
            case "UP" -> Health.up();
            case "DOWN" -> Health.down();
            case "UNKNOWN" -> Health.unknown();
            default -> Health.outOfService();
        };
        return builder.withDetail("bots", BotHealthSnapshot.of(registry).details()).build();
    }
}
