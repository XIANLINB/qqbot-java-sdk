package com.xuanji.qqbot.event;

import com.xuanji.qqbot.json.Json;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UnknownEventTest {

    @Test
    void unknownEventIsDeliveredWithRawPayload() throws Exception {
        Events events = new Events(null);
        AtomicReference<UnknownEvent> seen = new AtomicReference<>();
        events.onUnknown(seen::set);

        events.dispatchEnvelope("FUTURE_EVENT", Json.mapper().readTree("{\"foo\":\"bar\",\"n\":1}"), "ENV-1");

        assertNotNull(seen.get());
        assertEquals("FUTURE_EVENT", seen.get().type());
        assertEquals("ENV-1", seen.get().eventId());
        assertEquals("bar", seen.get().raw().path("foo").asText());
        assertEquals(1, seen.get().raw().path("n").asInt());
    }

    @Test
    void unknownEventDoesNotInterceptKnownOrSessionEvents() throws Exception {
        Events events = new Events(null);
        AtomicReference<UnknownEvent> seen = new AtomicReference<>();
        events.onUnknown(seen::set);

        events.dispatchEnvelope(EventType.READY, Json.mapper().readTree("{}"), null);
        events.dispatchEnvelope(EventType.GROUP_AT_MESSAGE_CREATE,
                Json.mapper().readTree("{\"id\":\"M1\",\"group_openid\":\"G1\",\"content\":\"hi\"}"), "ENV-2");

        assertNull(seen.get());
    }

    @Test
    void offlineGroupMessageSwitchEventsRemainDecodableButMarkedOffline() throws Exception {
        Event old = Events.parse(EventType.GROUP_MSG_RECEIVE,
                Json.mapper().readTree("{\"group_openid\":\"G1\",\"op_member_openid\":\"U1\",\"timestamp\":1}"), "ENV");
        assertNotNull(old);
        assertTrue(old instanceof GroupMsgReceive);
        assertTrue(EventCatalog.isOffline(EventType.GROUP_MSG_RECEIVE));
        assertFalse(EventCatalog.isOffline(EventType.GROUP_BOT_RECV_SCOPE_CHANGE));
    }
}
