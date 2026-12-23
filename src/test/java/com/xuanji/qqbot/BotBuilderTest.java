package com.xuanji.qqbot;

import com.xuanji.qqbot.auth.Credentials;
import org.junit.jupiter.api.Test;

import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class BotBuilderTest {

    @Test
    void optionsExecutorSurvivesMediaAndConnectListenerOverrides() {
        Executor executor = Runnable::run;
        QqBotOptions base = new QqBotOptions(
                new Credentials("id", "secret"),
                QqBotOptions.DEFAULT_BASE_URI,
                java.time.Duration.ofSeconds(5),
                java.time.Duration.ofSeconds(5),
                java.time.Duration.ofSeconds(90),
                executor,
                new int[]{0, 1},
                MediaSpec.defaults(),
                null);
        try (Bot bot = Bot.builder()
                .options(base)
                .media(MediaSpec.defaults())
                .connectListener(new com.xuanji.qqbot.ws.ConnectListener() {
                })
                .build()) {
            assertSame(executor, bot.options().eventExecutor(),
                    "options 里的 eventExecutor 不能被 media/connectListener 组合重置为 null");
        }
    }

    @Test
    void exposesCapabilityFacadesAndLogConfig() {
        com.xuanji.qqbot.log.LogConfig config =
                new com.xuanji.qqbot.log.LogConfig(false, 50, 1000, null);
        try (Bot bot = Bot.builder().appId("1").appSecret("s").logConfig(config).build()) {
            assertSame(config, bot.logConfig());
            assertNotNull(bot.messaging());
            assertNotNull(bot.mediaActions());
            assertNotNull(bot.groups());
            assertNotNull(bot.channels());
            assertNotNull(bot.menus());
            assertNotNull(bot.connection());
        }
    }

    @Test
    void exposesClusterStores() {
        ClusterStores stores = ClusterStores.none();
        try (Bot bot = Bot.builder().appId("1").appSecret("s").clusterStores(stores).build()) {
            assertSame(stores, bot.clusterStores());
        }
    }

    @Test
    void builderRetryPolicyIsAppliedToApiCall() {
        com.xuanji.qqbot.http.RetryPolicy policy = com.xuanji.qqbot.http.RetryPolicy.official();
        try (Bot bot = Bot.builder().appId("1").appSecret("s").retryPolicy(policy).build()) {
            assertSame(policy, bot.apiCall().retryPolicy());
        }
    }
}
