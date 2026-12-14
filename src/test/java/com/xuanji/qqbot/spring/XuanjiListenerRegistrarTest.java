package com.xuanji.qqbot.spring;

import com.xuanji.qqbot.Bot;
import com.xuanji.qqbot.event.Event;
import com.xuanji.qqbot.event.EventType;
import com.xuanji.qqbot.json.Json;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.ContextRefreshedEvent;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Spring AOP/CGLIB 代理下的插件注册。
 * <p>
 * 被 {@code @Transactional}/{@code @Async} 等切面代理的插件，bean 的 Class 是 CGLIB 子类：
 * 它只覆写被拦截的方法、不带原方法上的注解。若直接拿 {@code bean.getClass()} 找注解，
 * 一个监听都注册不上（而且不会报错，只是永远不触发）。
 */
class XuanjiListenerRegistrarTest {

    /** 插件实现（注解都在这一层）。 */
    static class BasePlugin {
        final AtomicInteger hits = new AtomicInteger();

        @XuanjiListener(EventType.GROUP_AT_MESSAGE_CREATE)
        public void onMessage(Event event) {
            hits.incrementAndGet();
        }
    }

    @Xuanji
    static class ProxiedPlugin extends BasePlugin {
    }

    /** 类名带 $$ 即被 Spring 的 ClassUtils 识别为 CGLIB 代理类；CGLIB 会覆写被拦截的方法。 */
    static class ProxiedPlugin$$EnhancerBySpringCGLIB extends ProxiedPlugin {
        @Override
        public void onMessage(Event event) {
            super.onMessage(event);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class PluginConfig {
        final BotRegistry registry = new BotRegistry();
        final ProxiedPlugin$$EnhancerBySpringCGLIB plugin = new ProxiedPlugin$$EnhancerBySpringCGLIB();

        @Bean
        BotRegistry testBotRegistry() {
            return registry;
        }

        @Bean
        ProxiedPlugin$$EnhancerBySpringCGLIB proxiedPlugin() {
            return plugin;
        }
    }

    @Test
    void registersListenersOnProxiedPluginBean() throws Exception {
        try (Bot bot = Bot.builder().appId("100").appSecret("secret")
                .eventExecutor(Runnable::run).build()) {
            try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
                ctx.register(PluginConfig.class);
                ctx.refresh();
                PluginConfig config = ctx.getBean(PluginConfig.class);
                config.registry.register(new BotRegistry.Entry(
                        "b1", "100", "websocket", bot, 0L, "secret", null));

                // 交给真实入口：容器刷新事件驱动注册
                new XuanjiListenerRegistrar().onApplicationEvent(new ContextRefreshedEvent(ctx));

                String json = """
                        {
                          "id": "ROBOT1.0_abc",
                          "author": {"member_openid":"M1","username":"u","bot":false},
                          "content": "hello",
                          "group_openid": "G1",
                          "message_type": 0
                        }
                        """;
                bot.events().dispatchEnvelope(EventType.GROUP_AT_MESSAGE_CREATE,
                        Json.read(json, com.fasterxml.jackson.databind.JsonNode.class), "evt-1");

                assertEquals(1, config.plugin.hits.get(),
                        "CGLIB 代理的插件必须按用户类找到注解方法并成功回调");
            }
        }
    }

    /**
     * 反证：直接扫代理类（旧行为）一个监听都找不到——这就是修复前的表现。
     */
    @Test
    void scanningProxyClassItselfFindsNoAnnotatedMethods() {
        ProxiedPlugin$$EnhancerBySpringCGLIB bean = new ProxiedPlugin$$EnhancerBySpringCGLIB();
        long found = java.util.Arrays.stream(
                        org.springframework.util.ReflectionUtils.getUniqueDeclaredMethods(bean.getClass()))
                .filter(m -> m.isAnnotationPresent(XuanjiListener.class))
                .count();
        assertEquals(0L, found, "代理类上不该有原方法注解（正因如此才需要 getUserClass）");

        long viaUserClass = java.util.Arrays.stream(
                        org.springframework.util.ReflectionUtils.getUniqueDeclaredMethods(
                                org.springframework.util.ClassUtils.getUserClass(bean)))
                .filter(m -> m.isAnnotationPresent(XuanjiListener.class))
                .count();
        assertTrue(viaUserClass >= 1, "按用户类扫描应能找到注解方法");
    }
}
