package com.xuanji.qqbot.spring;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XuanjiAutoConfigurationTest {

    @Test
    void consoleEncodingHintAlwaysHasContent() {
        String hint = XuanjiAutoConfiguration.consoleEncodingHint();
        assertNotNull(hint);
        assertFalse(hint.isBlank());
        // 至少能看出当前编码，Windows 且非 GBK 时附带修复建议
        assertFalse(hint.length() < 3);
    }

    @Test
    void propertiesExposeLogAndQueueConfig() {
        XuanjiProperties props = new XuanjiProperties();
        assertTrue(props.getLog().isSuccess());
        assertTrue(props.getLog().getSlowHandlerMs() > 0);
        assertTrue(props.getEvent().getQueueCapacity() > 0);
        // 原始报文默认关闭（避免消息正文/openid 落盘）
        assertFalse(props.getDebug().isRawPayload());
        assertTrue(props.getDebug().getRawMaxLength() > 0);

        props.getLog().setSuccess(false);
        props.getLog().setSlowHandlerMs(0);
        props.getEvent().setQueueCapacity(10);
        assertFalse(props.getLog().isSuccess());
        assertFalse(props.getLog().getSlowHandlerMs() > 0);
        assertTrue(props.getEvent().getQueueCapacity() == 10);
    }

    @Test
    void subscribeAllDefaultsToTrueWhenNothingConfigured() {
        XuanjiProperties.BotEntry e = new XuanjiProperties.BotEntry();
        assertTrue(e.isSubscribeAll());
        assertTrue(e.resolveEvents().isEmpty());
    }

    @Test
    void eventsListImpliesNotSubscribeAll() {
        XuanjiProperties.BotEntry e = new XuanjiProperties.BotEntry();
        e.setEvents(java.util.List.of("GROUP_AND_C2C_EVENT"));
        assertFalse(e.isSubscribeAll());
        assertEquals(1, e.resolveEvents().size());

        // 显式 subscribe-all=true 时忽略 events 语义（仍以全部为准）
        e.setSubscribeAll(true);
        assertTrue(e.isSubscribeAll());
    }

    @Test
    void legacyIntentsFieldStillWorks() {
        XuanjiProperties.BotEntry e = new XuanjiProperties.BotEntry();
        e.setIntents(java.util.List.of("INTERACTION"));
        assertFalse(e.isSubscribeAll());
        assertEquals(java.util.List.of("INTERACTION"), e.resolveEvents());
    }

    @Test
    void unknownIntentNameFailsFast() {
        assertThrows(IllegalArgumentException.class,
                () -> XuanjiWebsocketAutoConfiguration.resolveIntents(java.util.List.of("NOT_AN_INTENT")));
        assertEquals(com.xuanji.qqbot.event.Intents.INTERACTION,
                XuanjiWebsocketAutoConfiguration.resolveIntents(java.util.List.of("interaction")));
    }

    @Test
    void duplicateBotNamesAreRejected() {
        XuanjiProperties.BotEntry a = new XuanjiProperties.BotEntry();
        a.setName("same");
        a.setAppId("100");
        a.setAppSecret("s1");
        XuanjiProperties.BotEntry b = new XuanjiProperties.BotEntry();
        b.setName("same");
        b.setAppId("200");
        b.setAppSecret("s2");
        assertThrows(IllegalStateException.class,
                () -> XuanjiAutoConfiguration.validateBotEntries(java.util.List.of(a, b), "/hook"));
    }

    @Test
    void illegalModeIsRejected() {
        XuanjiProperties.BotEntry e = new XuanjiProperties.BotEntry();
        e.setName("bot");
        e.setAppId("100");
        e.setAppSecret("s");
        e.setMode("ws");
        assertThrows(IllegalStateException.class,
                () -> XuanjiAutoConfiguration.validateBotEntries(java.util.List.of(e), "/hook"));
    }
}
