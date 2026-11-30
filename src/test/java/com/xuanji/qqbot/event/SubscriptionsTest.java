package com.xuanji.qqbot.event;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SubscriptionsTest {

    @Test
    void catalogCoversSupportedEvents() {
        assertFalse(EventCatalog.all().isEmpty());
        // 系统事件不可订阅
        EventCatalog.Descriptor ready = EventCatalog.of(EventType.READY).orElseThrow();
        assertFalse(ready.subscribable());
        assertEquals(-1, ready.intent());
        // 群成员事件属于独立 intent
        assertEquals(Intents.GROUP_MEMBER_EVENT,
                EventCatalog.of(EventType.GROUP_MEMBER_ADD).orElseThrow().intent());
        assertEquals("群聊艾特消息", EventCatalog.nameZh(EventType.GROUP_AT_MESSAGE_CREATE));
        assertFalse(EventCatalog.subscribable().stream().anyMatch(d -> d.type().equals(EventType.READY)));
    }

    @Test
    void listReturnsSnapshotWithNames() {
        Subscriptions s = new Subscriptions();
        List<Subscriptions.State> all = s.list();
        assertFalse(all.isEmpty());
        Subscriptions.State at = s.get(EventType.GROUP_AT_MESSAGE_CREATE).orElseThrow();
        assertEquals("群聊艾特消息", at.nameZh());
        assertTrue(at.enabled());
        assertTrue(at.subscribable());
    }

    @Test
    void enableDisableIsIdempotent() {
        Subscriptions s = new Subscriptions();
        assertEquals(1, s.disableAll(List.of(EventType.GROUP_AT_MESSAGE_CREATE)));
        assertEquals(0, s.disableAll(List.of(EventType.GROUP_AT_MESSAGE_CREATE)));
        assertFalse(s.shouldProcess(EventType.GROUP_AT_MESSAGE_CREATE));
        assertEquals(1, s.enableAll(List.of(EventType.GROUP_AT_MESSAGE_CREATE)));
        assertTrue(s.shouldProcess(EventType.GROUP_AT_MESSAGE_CREATE));
    }

    @Test
    void systemAndUnknownEventsAlwaysProcessed() {
        Subscriptions s = new Subscriptions();
        assertFalse(s.disable(EventType.READY));
        assertFalse(s.disable("SOMETHING_NEW"));
        assertTrue(s.shouldProcess(EventType.READY));
        assertTrue(s.shouldProcess("SOMETHING_NEW"));
        assertTrue(s.shouldProcess(null));
    }

    @Test
    void batchToggleAll() {
        Subscriptions s = new Subscriptions();
        int disabled = s.disableAll();
        assertTrue(disabled > 0);
        assertTrue(s.list().stream().filter(Subscriptions.State::subscribable).noneMatch(Subscriptions.State::enabled));
        assertEquals(disabled, s.enableAll());
        assertTrue(s.list().stream().filter(Subscriptions.State::subscribable).allMatch(Subscriptions.State::enabled));
    }

    @Test
    void lowercaseNamesAreNormalized() {
        Subscriptions s = new Subscriptions();
        assertTrue(s.disable("group_at_message_create"));
        assertFalse(s.shouldProcess(EventType.GROUP_AT_MESSAGE_CREATE));
    }

    @Test
    void intentsAreRecordedAndQueryable() {
        Subscriptions s = new Subscriptions();
        s.setIntents(Intents.allSupported());
        assertTrue(s.hasIntent(Intents.GROUP_AND_C2C_EVENT));
        assertTrue(s.hasIntent(Intents.INTERACTION));
        assertTrue(s.hasIntent("GROUP_MEMBER_EVENT"));
        // 「订阅全部」现在覆盖频道/论坛/音频/审核等全部已知位
        assertTrue(s.hasIntent("PUBLIC_GUILD_MESSAGES"));
        assertTrue(s.hasIntent("GUILD_MESSAGES"));
        assertTrue(s.hasIntent("FORUMS_EVENT"));
        assertTrue(s.hasIntent("DIRECT_MESSAGE"));
        assertEquals(Intents.of(Intents.GUILDS, Intents.GUILD_MEMBERS, Intents.GUILD_MESSAGES,
                        Intents.GUILD_MESSAGE_REACTIONS, Intents.DIRECT_MESSAGE,
                        Intents.GROUP_MEMBER_EVENT, Intents.GROUP_AND_C2C_EVENT, Intents.INTERACTION,
                        Intents.MESSAGE_AUDIT, Intents.FORUMS_EVENT, Intents.AUDIO_ACTION,
                        Intents.PUBLIC_GUILD_MESSAGES),
                Intents.allSupported());
    }

    @Test
    void disabledEventIsNotDispatchedToListeners() {
        Subscriptions s = new Subscriptions();
        Events events = new Events(Runnable::run, s);
        List<String> seen = new java.util.ArrayList<>();
        events.on(GroupMemberAdd.class, e -> seen.add("handled"));
        s.disable(EventType.GROUP_MEMBER_ADD);

        events.dispatchEnvelope(EventType.GROUP_MEMBER_ADD,
                com.xuanji.qqbot.json.Json.mapper().createObjectNode()
                        .put("group_openid", "G1").put("member_openid", "M1"),
                "ENV1", null);
        assertEquals(0, seen.size());

        s.enable(EventType.GROUP_MEMBER_ADD);
        events.dispatchEnvelope(EventType.GROUP_MEMBER_ADD,
                com.xuanji.qqbot.json.Json.mapper().createObjectNode()
                        .put("group_openid", "G1").put("member_openid", "M1"),
                "ENV2", null);
        assertEquals(1, seen.size());
    }

    @Test
    void intentsByNameToleratesFormatting() {
        assertEquals(Intents.GROUP_AND_C2C_EVENT, Intents.byName("group-and-c2c-event"));
        assertEquals(Intents.GROUP_AND_C2C_EVENT, Intents.byName(" GROUP_AND_C2C "));
        assertEquals(0, Intents.byName("NOPE"));
        assertEquals(0, Intents.byName(null));
        assertTrue(Intents.names(Intents.allSupported()).contains("INTERACTION"));
        assertTrue(EventCatalog.of("NOPE").isEmpty());
    }
}
