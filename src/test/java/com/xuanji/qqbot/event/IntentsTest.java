package com.xuanji.qqbot.event;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IntentsTest {
    @Test
    void orBits() {
        long v = Intents.of(Intents.GROUP_AND_C2C_EVENT, Intents.INTERACTION);
        assertEquals((1L << 25) | (1L << 26), v);
    }

    /** 官方默认开放位：GUILDS / GUILD_MEMBERS / PUBLIC_GUILD_MESSAGES，其余需申请。 */
    @Test
    void defaultOpenAndNeedsApplication() {
        long open = Intents.defaultOpen();
        assertEquals(0L, open & Intents.FORUMS_EVENT);
        assertEquals(0L, open & Intents.GUILD_MESSAGES);
        assertTrue((open & Intents.GUILDS) != 0);
        assertTrue((open & Intents.PUBLIC_GUILD_MESSAGES) != 0);

        // 只订默认开放位 → 不需要申请
        assertTrue(Intents.needsApplication(open).isEmpty());
        // 订阅全部 → 至少这些位需要申请
        var need = Intents.needsApplication(Intents.allSupported());
        assertTrue(need.contains("FORUMS_EVENT"), String.valueOf(need));
        assertTrue(need.contains("GUILD_MESSAGES"), String.valueOf(need));
        // 降级裁剪后只剩下默认开放位
        assertEquals(open, Intents.maskDefaultOpen(Intents.allSupported()));
        assertEquals(open, Intents.maskDefaultOpen(open));
    }
}
