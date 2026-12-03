package com.xuanji.qqbot;

import com.xuanji.qqbot.auth.Credentials;
import org.junit.jupiter.api.Test;

import java.util.concurrent.Executor;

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
}
