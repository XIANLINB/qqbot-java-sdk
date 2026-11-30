package com.xuanji.qqbot.spring;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

/**
 * Actuator 健康检查（Spring Boot 4 分支）：Boot 4 把健康接口迁到了
 * {@code org.springframework.boot.health.contributor} 包，所以这里用新类型重新实现一遍，
 * 状态判定仍复用 {@link BotHealthSnapshot}，与 Boot 3 分支完全一致。
 * <p>
 * 两个分支由 {@link QqbotObservabilityAutoConfiguration} 里字符串形式的
 * {@code @ConditionalOnClass} 各自守卫，运行期只有匹配的那个类会被加载。
 */
public class QqbotHealthContributor implements HealthIndicator {
    private final BotRegistry registry;

    /**
     * @param registry 多机器人注册表
     */
    public QqbotHealthContributor(BotRegistry registry) {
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
