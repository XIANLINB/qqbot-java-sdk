package com.xuanji.qqbot.spring;

import com.xuanji.qqbot.log.LogDomain;
import com.xuanji.qqbot.log.SdkLog;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Webhook 模式：按每台 webhook 机器人的回调路径挂载入口 Servlet，
 * 处理逻辑统一交给 {@link XuanjiWebhookController}（按 X-Bot-Appid 头路由到具体机器人）。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(name = "jakarta.servlet.http.HttpServlet")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "xuanji", name = "webhook.enable", havingValue = "true", matchIfMissing = true)
public class XuanjiWebhookAutoConfiguration {
    private static final Logger log = LoggerFactory.getLogger(XuanjiWebhookAutoConfiguration.class);

    /**
     * @param registry 多机器人注册表
     * @param props    配置（allow-validation）
     * @return 处理器
     */
    @Bean
    @ConditionalOnMissingBean
    public XuanjiWebhookController xuanjiWebhookController(BotRegistry registry,
                                                           XuanjiProperties props,
                                                           org.springframework.beans.factory.ObjectProvider<com.xuanji.qqbot.webhook.ReplayStore> replayStore) {
        XuanjiProperties.Webhook webhook = props.getWebhook();
        return new XuanjiWebhookController(registry, webhook.isAllowValidation(),
                webhook.isRequireJsonContentType(), webhook.isRequireCallbackUa(),
                webhook.getRateLimitQpm(),
                webhook.getAllowedIps() == null ? java.util.Set.of()
                        : new java.util.LinkedHashSet<>(webhook.getAllowedIps()),
                replayStore.getIfAvailable());
    }

    /**
     * 将 webhook 处理器挂载到每台 webhook 机器人的回调路径（多台同路径自动去重）。
     *
     * @param controller 处理器
     * @param registry   多机器人注册表
     * @return Servlet 注册
     */
    @Bean
    @ConditionalOnMissingBean(name = "xuanjiWebhookServlet")
    public ServletRegistrationBean<HttpServlet> xuanjiWebhookServlet(XuanjiWebhookController controller,
                                                                     BotRegistry registry) {
        Set<String> paths = new LinkedHashSet<>();
        for (BotRegistry.Entry e : registry.byMode("webhook")) {
            if (e.path() != null && !e.path().isBlank()) {
                paths.add(e.path());
            }
        }
        HttpServlet servlet = new HttpServlet() {
            @Override
            protected void service(HttpServletRequest req, HttpServletResponse resp) throws IOException {
                controller.service(req, resp);
            }
        };
        ServletRegistrationBean<HttpServlet> reg = new ServletRegistrationBean<>(servlet);
        reg.setName("xuanjiWebhookServlet");
        reg.setUrlMappings(new ArrayList<>(paths));
        if (paths.isEmpty()) {
            log.warn("[xuanji][HOOK] 没有 webhook 机器人需要挂载回调路径");
        } else {
            SdkLog.of(log, LogDomain.HOOK, "xuanji")
                    .field("回调路径", String.join(",", paths))
                    .field("机器人数", registry.byMode("webhook").size())
                    .info("挂载 webhook 回调");
        }
        return reg;
    }
}
