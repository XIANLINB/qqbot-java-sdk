package com.xuanji.qqbot.spring;

import com.xuanji.qqbot.ws.ConnectState;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 可观测性装配（全部可选，缺依赖时自动不生效）：
 * <ul>
 *   <li>有 Actuator → 注册健康检查，{@code /actuator/health} 可看每台机器人状态</li>
 *   <li>有 Micrometer → 注册连接状态 gauge + 事件指标拦截器</li>
 * </ul>
 * 关闭：{@code xuanji.observability.enable=false}。
 * <p>
 * 健康检查分两个分支：Boot 3 用 {@code org.springframework.boot.actuate.health}，
 * Boot 4 用 {@code org.springframework.boot.health.contributor}（Boot 4 改了包）。
 * 每个分支都用<b>字符串</b>形式的 {@code @ConditionalOnClass} 守卫——字符串条件按类名判断、
 * 不加载类，所以不匹配的那一支整类不会被加载，不会抛 NoClassDefFoundError。
 */
@AutoConfiguration(after = XuanjiAutoConfiguration.class)
@ConditionalOnBean(BotRegistry.class)
@ConditionalOnProperty(prefix = "xuanji", name = "observability.enable", havingValue = "true", matchIfMissing = true)
public class QqbotObservabilityAutoConfiguration {

    /**
     * Spring Boot 3 健康检查 Bean。
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.boot.actuate.health.HealthIndicator")
    static class Boot3HealthConfiguration {

        /**
         * @param registry 多机器人注册表
         * @return 健康检查
         */
        @Bean
        @ConditionalOnMissingBean(QqbotHealthIndicator.class)
        public QqbotHealthIndicator qqbotHealthIndicator(BotRegistry registry) {
            return new QqbotHealthIndicator(registry);
        }

        /**
         * @param registry 多机器人注册表
         * @return 就绪检查（Bean 名 qqbotReadiness）
         */
        @Bean(name = "qqbotReadinessHealthIndicator")
        @ConditionalOnMissingBean(QqbotReadinessHealthIndicator.class)
        public QqbotReadinessHealthIndicator qqbotReadinessHealthIndicator(BotRegistry registry) {
            return new QqbotReadinessHealthIndicator(registry);
        }
    }

    /**
     * Spring Boot 4 健康检查 Bean：接口迁到 {@code org.springframework.boot.health.contributor} 后需要单独实现。
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.boot.health.contributor.HealthIndicator")
    static class Boot4HealthConfiguration {

        /**
         * @param registry 多机器人注册表
         * @return 健康检查
         */
        @Bean
        @ConditionalOnMissingBean(QqbotHealthContributor.class)
        public QqbotHealthContributor qqbotHealthContributor(BotRegistry registry) {
            return new QqbotHealthContributor(registry);
        }

        /**
         * @param registry 多机器人注册表
         * @return 就绪检查（Bean 名 qqbotReadiness）
         */
        @Bean(name = "qqbotReadinessHealthContributor")
        @ConditionalOnMissingBean(QqbotReadinessHealthContributor.class)
        public QqbotReadinessHealthContributor qqbotReadinessHealthContributor(BotRegistry registry) {
            return new QqbotReadinessHealthContributor(registry);
        }
    }

    /**
     * 注册连接状态 gauge 与事件指标拦截器。
     *
     * @param registry   多机器人注册表
     * @param meterRegistry Micrometer 注册表（缺失时为 null，直接跳过）
     * @return 装配标记
     */
    @Bean
    @ConditionalOnClass(MeterRegistry.class)
    @ConditionalOnMissingBean(name = "qqbotMetricsBinding")
    public Object qqbotMetricsBinding(BotRegistry registry, ObjectProvider<MeterRegistry> meterRegistry) {
        MeterRegistry mr = meterRegistry.getIfUnique();
        if (mr == null) {
            return new Object();
        }
        for (BotRegistry.Entry e : registry.all()) {
            String bot = e.tag();
            Gauge.builder("qqbot.connection.state", e.bot(), b -> stateCode(b.connectState()))
                    .tag("bot", bot)
                    .description("0=NOT_STARTED 1=CONNECTING 2=CONNECTED 3=RECONNECTING 4=WEBHOOK 5=CLOSED")
                    .register(mr);
            e.bot().events().addInterceptor(new QqbotMetricsInterceptor(mr, bot));
        }
        return new Object();
    }

    private static int stateCode(ConnectState s) {
        return switch (s) {
            case NOT_STARTED -> 0;
            case CONNECTING -> 1;
            case CONNECTED -> 2;
            case RECONNECTING -> 3;
            case WEBHOOK -> 4;
            case CLOSED -> 5;
        };
    }
}
