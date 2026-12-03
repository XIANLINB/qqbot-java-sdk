package com.xuanji.qqbot;

import com.xuanji.qqbot.auth.Credentials;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class QqBotOptionsTest {

    @Test
    void rejectsPlainHttp() {
        assertThrows(IllegalArgumentException.class, () -> new QqBotOptions(
                new Credentials("id", "secret"), URI.create("http://api.bot.qq.com"),
                Duration.ofSeconds(5), Duration.ofSeconds(5), Duration.ofSeconds(90),
                null, new int[]{0, 1}, null, null));
    }

    @Test
    void shardIsDefensivelyCopiedAndValidated() {
        int[] shard = {0, 1};
        QqBotOptions options = new QqBotOptions(
                new Credentials("id", "secret"), QqBotOptions.DEFAULT_BASE_URI,
                Duration.ofSeconds(5), Duration.ofSeconds(5), Duration.ofSeconds(90),
                null, shard, null, null);
        assertNotSame(shard, options.shard());
        shard[0] = 1;
        assertEquals(0, options.shard()[0]);
        assertThrows(IllegalArgumentException.class, () -> new QqBotOptions(
                new Credentials("id", "secret"), QqBotOptions.DEFAULT_BASE_URI,
                Duration.ofSeconds(5), Duration.ofSeconds(5), Duration.ofSeconds(90),
                null, new int[]{2, 2}, null, null));
    }
}
