package com.xuanji.qqbot;

import com.xuanji.qqbot.event.C2cMessageCreate;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QuickStartTest {

    @Test
    void registersTypedC2cCommand() {
        java.util.concurrent.atomic.AtomicReference<String> seen =
                new java.util.concurrent.atomic.AtomicReference<>();
        QuickStart quick = QuickStart.start("1", "s");
        try {
            quick.onC2c("你好", (msg, bot) -> {
                seen.set(msg.content());
                return null;
            });
            C2cMessageCreate msg = new C2cMessageCreate(
                    "M1", null, "你好", "0", 0, null, null, null, null, "E1");
            quick.bot().events().dispatch(msg);
            quick.bot().events().awaitIdle(Duration.ofSeconds(2));
            assertEquals("你好", seen.get());
        } finally {
            quick.close();
        }
    }
}
