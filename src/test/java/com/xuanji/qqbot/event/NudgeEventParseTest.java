package com.xuanji.qqbot.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.xuanji.qqbot.json.Json;
import com.xuanji.qqbot.model.message.Nudge;
import com.xuanji.qqbot.model.message.NudgeUser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 戳一戳事件解析回归：样例来自官方 2026-12-25 更新的三个消息事件页面。
 */
class NudgeEventParseTest {

    private static final String C2C_SAMPLE = """
            {
              "id": "ROBOT1.0_xxxxxxxx",
              "content": "小华戳了戳你",
              "timestamp": "2026-12-24T21:50:16+08:00",
              "author": {
                "id": "USER_OPENID",
                "username": "小华",
                "user_openid": "USER_OPENID",
                "union_openid": "USER_UNION_OPENID"
              },
              "message_type": 104,
              "nudge": {
                "from": {
                  "id": "USER_OPENID",
                  "username": "小华",
                  "user_openid": "USER_OPENID",
                  "union_openid": "USER_UNION_OPENID"
                },
                "to": {
                  "id": "BOT_OPENID",
                  "username": "机器人123",
                  "user_openid": "BOT_OPENID",
                  "union_openid": "BOT_UNION_OPENID"
                },
                "action": "戳一戳"
              }
            }
            """;

    private static final String GROUP_SAMPLE = """
            {
              "id": "ROBOT1.0_xxxxxxxx",
              "content": "小华戳了戳你",
              "timestamp": "2026-12-24T21:53:39+08:00",
              "author": {
                "id": "MEMBER_OPENID",
                "username": "小华",
                "member_openid": "MEMBER_OPENID",
                "member_nickname": "小华",
                "union_openid": "USER_UNION_OPENID"
              },
              "group_openid": "GROUP_OPENID",
              "message_type": 104,
              "nudge": {
                "from": {
                  "id": "MEMBER_OPENID",
                  "username": "小华",
                  "member_openid": "MEMBER_OPENID",
                  "member_nickname": "小华",
                  "union_openid": "USER_UNION_OPENID"
                },
                "to": {
                  "id": "BOT_MEMBER_OPENID",
                  "username": "机器人123",
                  "bot": true,
                  "member_openid": "BOT_MEMBER_OPENID",
                  "is_you": true,
                  "member_nickname": "机器人123",
                  "union_openid": "BOT_UNION_OPENID"
                },
                "action": "戳一戳"
              },
              "union_group_openid": "GROUP_UNION_OPENID"
            }
            """;

    @Test
    void parsesC2cNudge() {
        Event event = Events.parse(EventType.C2C_MESSAGE_CREATE, Json.read(C2C_SAMPLE, JsonNode.class), "env-c2c");
        C2cMessageCreate msg = assertInstanceOf(C2cMessageCreate.class, event);

        assertEquals(104, msg.messageType());
        assertEquals(Nudge.MESSAGE_TYPE, msg.messageType());
        assertTrue(msg.isNudge());
        assertEquals("小华戳了戳你", msg.content());
        assertNotNull(msg.nudge());
        assertEquals("戳一戳", msg.nudgeAction());
        assertEquals("USER_OPENID", msg.nudgeFrom().id());
        assertEquals("USER_OPENID", msg.nudgeFrom().userOpenid());
        assertEquals("USER_UNION_OPENID", msg.nudgeFrom().unionOpenid());
        assertEquals("BOT_OPENID", msg.nudgeTo().userOpenid());
        assertEquals("BOT_UNION_OPENID", msg.nudgeTo().unionOpenid());
        assertEquals("小华", msg.nudgeFrom().displayName());
        assertEquals("USER_OPENID", msg.nudgeFrom().openid());
        assertFalse(msg.nudgeFrom().isBot());
        assertFalse(msg.nudgeFrom().isSelf());
        assertEquals("机器人123", msg.nudgeTo().displayName());
        assertNull(msg.nudgeTo().memberOpenid());
    }

    @Test
    void parsesGroupNudge() {
        Event event = Events.parse(EventType.GROUP_MESSAGE_CREATE, Json.read(GROUP_SAMPLE, JsonNode.class), "env-group");
        GroupMessageCreate msg = assertInstanceOf(GroupMessageCreate.class, event);

        assertEquals(104, msg.messageType());
        assertTrue(msg.isNudge());
        assertEquals("小华戳了戳你", msg.content());
        assertEquals("GROUP_OPENID", msg.groupOpenid());
        assertEquals("GROUP_UNION_OPENID", msg.unionGroupOpenid());
        assertEquals("戳一戳", msg.nudgeAction());

        NudgeUser from = msg.nudgeFrom();
        assertEquals("MEMBER_OPENID", from.memberOpenid());
        assertEquals("MEMBER_OPENID", from.openid());
        assertEquals("小华", from.memberNickname());
        assertEquals("小华", from.displayName());
        assertEquals("USER_UNION_OPENID", from.unionOpenid());
        assertFalse(from.isBot());
        assertFalse(from.isSelf());

        NudgeUser to = msg.nudgeTo();
        assertEquals("BOT_MEMBER_OPENID", to.memberOpenid());
        assertEquals("BOT_MEMBER_OPENID", to.openid());
        assertEquals("机器人123", to.memberNickname());
        assertEquals("机器人123", to.username());
        assertEquals("BOT_UNION_OPENID", to.unionOpenid());
        assertTrue(to.isBot());
        assertTrue(Boolean.TRUE.equals(to.isYou()));
        assertTrue(to.isSelf());
    }

    @Test
    void parsesGroupAtNudge() {
        Event event = Events.parse(EventType.GROUP_AT_MESSAGE_CREATE, Json.read(GROUP_SAMPLE, JsonNode.class), "env-at");
        GroupAtMessageCreate msg = assertInstanceOf(GroupAtMessageCreate.class, event);

        assertEquals(104, msg.messageType());
        assertTrue(msg.isNudge());
        assertEquals("小华戳了戳你", msg.content());
        assertEquals("GROUP_OPENID", msg.groupOpenid());
        assertEquals("GROUP_UNION_OPENID", msg.unionGroupOpenid());
        assertEquals("戳一戳", msg.nudgeAction());
        assertEquals("MEMBER_OPENID", msg.nudgeFrom().memberOpenid());
        assertEquals("小华", msg.nudgeFrom().displayName());
        assertTrue(msg.nudgeTo().isSelf());
        assertEquals("BOT_MEMBER_OPENID", msg.nudgeTo().openid());
    }

    @Test
    void normalMessageHasNoNudge() {
        String json = """
                {"id":"1","content":"你好","message_type":0,
                 "author":{"member_openid":"M1","username":"u","bot":false}}
                """;
        GroupMessageCreate msg = assertInstanceOf(GroupMessageCreate.class,
                Events.parse(EventType.GROUP_MESSAGE_CREATE, Json.read(json, JsonNode.class), "e1"));
        assertFalse(msg.isNudge());
        assertNull(msg.nudge());
        assertNull(msg.nudgeFrom());
        assertNull(msg.nudgeTo());
        assertNull(msg.nudgeAction());
        assertEquals(0, msg.messageType());
    }

    @Test
    void legacyConstructorsStillCompileAndDefaultNudgeToNull() {
        C2cMessageCreate c2c = new C2cMessageCreate("id", null, "hi", null, 0, null, null, null, null, "env");
        GroupMessageCreate group = new GroupMessageCreate("id", null, "hi", null, null, null, null, 0,
                null, null, null, null, null, "env");
        GroupAtMessageCreate at = new GroupAtMessageCreate("id", null, "hi", null, null, null, null, 0,
                null, null, null, null, null, "env");

        assertFalse(c2c.isNudge());
        assertNull(c2c.nudge());
        assertEquals("env", c2c.eventId());
        assertFalse(group.isNudge());
        assertNull(group.nudge());
        assertEquals("env", group.eventId());
        assertFalse(at.isNudge());
        assertNull(at.nudge());
        assertEquals("env", at.eventId());
    }

    @Test
    void nudgeUserHelpersHandleMissingFields() {
        NudgeUser empty = new NudgeUser(null, null, null, null, null, null, null, null);
        assertFalse(empty.isBot());
        assertFalse(empty.isSelf());
        assertNull(empty.displayName());
        assertNull(empty.openid());

        // 群昵称缺省时回退到 username；openid 群聊优先 member_openid。
        NudgeUser user = new NudgeUser("ID", "nick", "USER_ID", "UNION_ID", "MEMBER_ID", " ", false, false);
        assertEquals("nick", user.displayName());
        assertEquals("MEMBER_ID", user.openid());
        assertFalse(user.isSelf());
    }
}
