package com.xuanji.qqbot.spring;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;

/**
 * 就绪检查（Spring Boot 3）：供 Kubernetes readiness 使用。
 * <p>
 * 与 {@link QqbotHealthIndicator} 的区别：主健康检查关注"进程是否活着"，
 * 这里关注"现在能不能收事件"——建连/重连中返回 {@code OUT_OF_SERVICE}（HTTP 503），
 * 永久 CLOSED（封禁/鉴权失败）返回 {@code DOWN}。
 * <p>
 * 建议配置：
 * <pre>
 * management.endpoint.health.group.readiness.include=qqbotReadiness
 * </pre>
 */
public class QqbotReadinessHealthIndicator implements HealthIndicator {
    private final BotRegistry registry;

    /**
     * @param registry 多机器人注册表
     */
    public QqbotReadinessHealthIndicator(BotRegistry registry) {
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
