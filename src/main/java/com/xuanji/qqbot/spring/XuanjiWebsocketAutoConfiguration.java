package com.xuanji.qqbot.spring;

import com.xuanji.qqbot.event.Intents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * WebSocket 模式：为注册表中全部 websocket 机器人建立网关连接。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "xuanji", name = "websocket.enable", havingValue = "true", matchIfMissing = true)
public class XuanjiWebsocketAutoConfiguration {
    private static final Logger log = LoggerFactory.getLogger(XuanjiWebsocketAutoConfiguration.class);

    /**
     * 启动时连接全部 websocket 机器人。
     *
     * @param registry 注册表
     * @param props    配置
     * @return 生命周期
     */
    @Bean
    public XuanjiWsLifecycle xuanjiWsLifecycle(BotRegistry registry, XuanjiProperties props) {
        return new XuanjiWsLifecycle(registry, props);
    }

    /**
     * yml intents 名 → 官方位。
     *
     * @param names 订阅名列表，空则默认 SDK 全部支持事件
     * @return intents 位掩码
     */
    public static long resolveIntents(java.util.List<String> names) {
        if (names == null || names.isEmpty()) {
            return Intents.allSupported();
        }
        long bits = 0;
        java.util.List<String> unknown = new java.util.ArrayList<>();
        for (String name : names) {
            if (name == null || name.isBlank()) {
                continue;
            }
            long bit = Intents.byName(name);
            if (bit == 0) {
                // 也接受事件名（如 AT_MESSAGE_CREATE），按事件目录换算成所属 intent 位
                bit = com.xuanji.qqbot.event.EventCatalog.intentOf(name.trim());
            }
            if (bit > 0) {
                bits |= bit;
            } else {
                unknown.add(name.trim());
            }
        }
        if (!unknown.isEmpty() && log.isWarnEnabled()) {
            log.warn("[xuanji] 未知事件订阅名已忽略: {}（可选：{}）", unknown,
                    String.join(", ", Intents.names(Intents.allSupported())));
        }
        return bits == 0 ? Intents.allSupported() : bits;
    }

    static String mask(String s) {
        if (s == null || s.length() < 4) {
            return "***";
        }
        return s.substring(0, 2) + "***" + s.substring(s.length() - 2);
    }
}
