package com.xuanji.qqbot.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.xuanji.qqbot.json.Json;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * INTERACTION_CREATE：官方示例报文（按钮/群按钮/授权），含 Resolved 新增的
 * message_scene 与 authorize_data。
 */
class InteractionCreateParseTest {

    @Test
    void c2cButton() {
        InteractionCreate e = (InteractionCreate) Events.parse(EventType.INTERACTION_CREATE, Json.read("""
                {
                  "application_id": "1904842048",
                  "chat_type": 2,
                  "data": {
                    "resolved": {
                      "button_data": "confirm:once",
                      "button_id": "allow-once"
                    },
                    "type": 11
                  },
                  "id": "1b13d569-4610-4ab9-bc51-feecc5def6d4",
                  "scene": "c2c",
                  "timestamp": "2026-07-20T21:53:54+08:00",
                  "type": 11,
                  "user_openid": "A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4",
                  "version": 1
                }
                """, JsonNode.class), "INTERACTION_CREATE:e1");

        assertEquals("INTERACTION_CREATE:e1", e.eventId(), "信封 id 优先作为 event_id");
        assertEquals("1b13d569-4610-4ab9-bc51-feecc5def6d4", e.id());
        assertTrue(e.needRespond());
        assertTrue(e.isC2c());
        assertFalse(e.isGroup());
        assertEquals("confirm:once", e.buttonData());
        assertEquals("allow-once", e.buttonId());
        assertEquals("A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4", e.userOpenid());
        assertNull(e.messageScene());
        assertNull(e.authorizeData());
        assertFalse(e.isAuthorize());
    }

    @Test
    void groupButton() {
        InteractionCreate e = (InteractionCreate) Events.parse(EventType.INTERACTION_CREATE, Json.read("""
                {
                  "application_id": "101984245",
                  "chat_type": 1,
                  "data": {"resolved": {"button_data": "eyJjb21tYW5kIjogInNhbXBsZSJ9"}, "type": 11},
                  "group_member_openid": "A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4",
                  "group_openid": "B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4E5",
                  "id": "06915133-7aef-46ed-94f7-c50939e285ae",
                  "scene": "group",
                  "timestamp": "2026-07-20T21:53:54+08:00",
                  "type": 11,
                  "version": 1
                }
                """, JsonNode.class), "INTERACTION_CREATE:e2");

        assertTrue(e.isGroup());
        assertEquals("B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4E5", e.groupOpenid());
        assertEquals("A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4", e.memberOpenid());
        assertEquals("eyJjb21tYW5kIjogInNhbXBsZSJ9", e.buttonData());
        assertNull(e.buttonId());
    }

    @Test
    void authorizeEvent() {
        InteractionCreate e = (InteractionCreate) Events.parse(EventType.INTERACTION_CREATE, Json.read("""
                {
                  "application_id": "102057050",
                  "data": {
                    "resolved": {
                      "authorize_data": {
                        "opt_scene": "setting",
                        "scope": "c2c_push"
                      }
                    }
                  },
                  "id": "c30c003e-9454-4450-8e5e-665267c088c4",
                  "scene": "c2c",
                  "timestamp": "2026-07-20T21:54:38+08:00",
                  "type": 18,
                  "user_openid": "A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4",
                  "version": 1
                }
                """, JsonNode.class), "INTERACTION_CREATE:e3");

        assertEquals(Integer.valueOf(18), e.interactionType());
        assertTrue(e.isAuthorize());
        assertFalse(e.needRespond(), "type=18 授权事件无需 PUT 回应");
        InteractionCreate.AuthorizeData data = e.authorizeData();
        assertNotNull(data);
        assertEquals("setting", data.optScene());
        assertEquals("c2c_push", data.scope());
        assertEquals(InteractionCreate.AuthorizeData.SCOPE_C2C_PUSH, data.scope());
    }

    @Test
    void messageFeedbackWithMessageScene() {
        InteractionCreate e = (InteractionCreate) Events.parse(EventType.INTERACTION_CREATE, Json.read("""
                {
                  "application_id": "102057050",
                  "chat_type": 2,
                  "data": {
                    "resolved": {
                      "feedback_opt": "LIKE",
                      "checked": 1,
                      "message_id": "MSG1",
                      "message_scene": {"ext": ["disable_net_search=1"]}
                    },
                    "type": 13
                  },
                  "id": "fb-1",
                  "scene": "c2c",
                  "timestamp": "2026-07-20T21:55:00+08:00",
                  "type": 13,
                  "user_openid": "A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4",
                  "version": 1
                }
                """, JsonNode.class), "INTERACTION_CREATE:e4");

        assertEquals(Integer.valueOf(13), e.interactionType());
        assertEquals(Integer.valueOf(13), e.data().type());
        assertEquals("LIKE", e.data().resolved().feedbackOpt());
        assertEquals(Integer.valueOf(1), e.data().resolved().checked());
        assertEquals("MSG1", e.data().resolved().messageId());
        assertNotNull(e.messageScene());
        assertEquals(List.of("disable_net_search=1"), e.messageScene().ext());
        assertFalse(e.needRespond());
    }

    @Test
    void resolvedKeepsLegacyConstructor() {
        InteractionCreate.Resolved r = new InteractionCreate.Resolved(
                "data", "id", "u1", "f1", "m1", "LIKE", 1, "ENTER_STORY");
        assertEquals("data", r.buttonData());
        assertEquals("LIKE", r.feedbackOpt());
        assertNull(r.messageScene());
        assertNull(r.authorizeData());
        assertTrue(new InteractionCreate.InteractionMessageScene(null).ext().isEmpty());
    }
}
