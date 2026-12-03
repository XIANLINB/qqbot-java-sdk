package com.xuanji.qqbot.spring;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 自动配置的启动边界：非 Servlet 应用不能因为 webhook 自动配置而崩溃；
 * 业务存在多个 ExecutorService Bean 时不能因 getIfAvailable 抛 NoUniqueBeanDefinitionException。
 */
class XuanjiContextTest {

    /** 模拟 WebFlux / 非 Web 应用：类路径上没有 jakarta.servlet。 */
    @Test
    void startsWithoutServletApi() {
        ClassLoader original = Thread.currentThread().getContextClassLoader();
        ClassLoader hiding = new ClassLoader(original) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.startsWith("jakarta.servlet")) {
                    throw new ClassNotFoundException(name);
                }
                return super.loadClass(name, resolve);
            }
        };
        Thread.currentThread().setContextClassLoader(hiding);
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(XuanjiAutoConfiguration.class);
            ctx.refresh();
            assertEquals(1, ctx.getBeansOfType(BotRegistry.class).size());
            assertFalse(ctx.containsBean("xuanjiWebhookController"),
                    "没有 Servlet API 时 webhook 自动配置必须整体退让");
        } finally {
            Thread.currentThread().setContextClassLoader(original);
        }
    }

    /** 业务自定义多个 ExecutorService 时，SDK 只应使用自己限定的线程池。 */
    @Test
    void multipleExecutorBeansDoNotBreakStartup() {
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
            ctx.getEnvironment().getPropertySources().addFirst(
                    new MapPropertySource("test", Map.of("xuanji.webhook.enable", "false")));
            ctx.register(TwoPools.class, XuanjiAutoConfiguration.class);
            ctx.refresh();
            assertNotNull(ctx.getBean(BotRegistry.class));
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class TwoPools {
        @Bean
        ExecutorService businessPoolA() {
            return Executors.newFixedThreadPool(1);
        }

        @Bean
        ExecutorService businessPoolB() {
            return Executors.newFixedThreadPool(1);
        }
    }

    @Test
    void readinessIndicatorIsRegisteredWithActuator() {
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
            ctx.getEnvironment().getPropertySources().addFirst(
                    new MapPropertySource("test", Map.of("xuanji.webhook.enable", "false")));
            ctx.register(XuanjiAutoConfiguration.class, QqbotObservabilityAutoConfiguration.class);
            ctx.refresh();
            assertTrue(ctx.containsBean("qqbotReadinessHealthIndicator")
                            || ctx.containsBean("qqbotReadinessHealthContributor"),
                    "有 Actuator 时应注册 qqbotReadiness");
        }
    }
}
