package com.xuanji.qqbot.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.xuanji.qqbot.json.Json;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 2026-12-11 新增的 4 个群机器人状态/权限事件：用官方示例报文校验解析结果。
 */
class GroupBotAndPermissionEventParseTest {

    @Test
    void proactiveMsgChange() {
        Event e = Events.parse(EventType.GROUP_BOT_PROACTIVE_MSG_CHANGE, Json.read("""
                {
                  "timestamp": 1796119332,
                  "group_openid": "C9E1A2F3B4D5E6F7A8B9C0D1E2F3A4B5",
                  "bot_openid": "A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4",
                  "op_member_openid": "E7F8A9B0C1D2E3F4A5B6C7D8E9F0A1B2",
                  "allow_proactive_msg": false,
                  "previous_allow_proactive_msg": true
                }
                """, JsonNode.class), "GROUP_BOT_PROACTIVE_MSG_CHANGE:e1");

        GroupBotProactiveMsgChange ev = assertInstanceOf(GroupBotProactiveMsgChange.class, e);
        assertEquals(EventType.GROUP_BOT_PROACTIVE_MSG_CHANGE, ev.type());
        assertEquals("GROUP_BOT_PROACTIVE_MSG_CHANGE:e1", ev.eventId());
        assertEquals("C9E1A2F3B4D5E6F7A8B9C0D1E2F3A4B5", ev.groupOpenid());
        assertEquals("A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4", ev.botOpenid());
        assertEquals("E7F8A9B0C1D2E3F4A5B6C7D8E9F0A1B2", ev.opMemberOpenid());
        assertEquals("E7F8A9B0C1D2E3F4A5B6C7D8E9F0A1B2", ev.operatorOpenid());
        assertEquals("E7F8A9B0C1D2E3F4A5B6C7D8E9F0A1B2", ev.memberOpenid());
        assertFalse(ev.allowsProactiveMsg());
        assertEquals(Boolean.TRUE, ev.previousAllowProactiveMsg());
        assertFalse(ev.turnedOn());
        assertEquals("1796119332", ev.timestampAsString());
    }

    @Test
    void recvScopeChange() {
        GroupBotRecvScopeChange ev = (GroupBotRecvScopeChange) Events.parse(
                EventType.GROUP_BOT_RECV_SCOPE_CHANGE, Json.read("""
                        {
                          "timestamp": 1796119332,
                          "group_openid": "C9E1A2F3B4D5E6F7A8B9C0D1E2F3A4B5",
                          "bot_openid": "A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4",
                          "op_member_openid": "E7F8A9B0C1D2E3F4A5B6C7D8E9F0A1B2",
                          "recv_msg_setting": "all",
                          "previous_recv_msg_setting": "only_mention"
                        }
                        """, JsonNode.class), "GROUP_BOT_RECV_SCOPE_CHANGE:e2");

        assertEquals(EventType.GROUP_BOT_RECV_SCOPE_CHANGE, ev.type());
        assertEquals("GROUP_BOT_RECV_SCOPE_CHANGE:e2", ev.eventId());
        assertEquals("all", ev.recvMsgSetting());
        assertEquals("only_mention", ev.previousRecvMsgSetting());
        assertTrue(ev.receivesAllMessages());
        assertEquals("C9E1A2F3B4D5E6F7A8B9C0D1E2F3A4B5", ev.groupOpenid());
        assertEquals("A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4", ev.botOpenid());
    }

    @Test
    void memberRoleChange() {
        GroupMemberRoleChange ev = (GroupMemberRoleChange) Events.parse(
                EventType.GROUP_MEMBER_ROLE_CHANGE, Json.read("""
                        {
                          "timestamp": 1796119332,
                          "group_openid": "C9E1A2F3B4D5E6F7A8B9C0D1E2F3A4B5",
                          "member_openid": "A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4",
                          "op_member_openid": "E7F8A9B0C1D2E3F4A5B6C7D8E9F0A1B2",
                          "member_role": "admin",
                          "previous_member_role": "member",
                          "admin_permissions": [
                            {"permission": "remove_member", "group_authorized": true},
                            {"permission": "recall_others_message", "group_authorized": true},
                            {"permission": "at_all_members", "group_authorized": false}
                          ]
                        }
                        """, JsonNode.class), "GROUP_MEMBER_ROLE_CHANGE:e3");

        assertEquals(EventType.GROUP_MEMBER_ROLE_CHANGE, ev.type());
        assertEquals("GROUP_MEMBER_ROLE_CHANGE:e3", ev.eventId());
        assertEquals("A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4", ev.memberOpenid());
        assertEquals("admin", ev.memberRole());
        assertEquals("member", ev.previousMemberRole());
        assertTrue(ev.isAdmin());
        assertFalse(ev.isOwner());
        assertEquals(3, ev.adminPermissions().size());
        assertTrue(ev.authorized("remove_member"));
        assertFalse(ev.authorized("at_all_members"));
        assertFalse(ev.authorized("not_exist"));
    }

    @Test
    void botPermissionChange() {
        GroupBotPermissionChange ev = (GroupBotPermissionChange) Events.parse(
                EventType.GROUP_BOT_PERMISSION_CHANGE, Json.read("""
                        {
                          "timestamp": 1796119332,
                          "group_openid": "C9E1A2F3B4D5E6F7A8B9C0D1E2F3A4B5",
                          "bot_openid": "A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4",
                          "op_member_openid": "E7F8A9B0C1D2E3F4A5B6C7D8E9F0A1B2",
                          "changes": [
                            {"permission": "recall_others_message", "enabled": true}
                          ]
                        }
                        """, JsonNode.class), "GROUP_BOT_PERMISSION_CHANGE:e4");

        assertEquals(EventType.GROUP_BOT_PERMISSION_CHANGE, ev.type());
        assertEquals(1, ev.changes().size());
        assertEquals("recall_others_message", ev.changes().get(0).permission());
        assertTrue(ev.changes().get(0).isEnabled());
        assertEquals(Boolean.TRUE, ev.enabled("recall_others_message"));
        assertTrue(ev.granted("recall_others_message"));
        assertFalse(ev.granted("at_all_members"));
        assertNull(ev.enabled("at_all_members"));
    }

    @Test
    void catalogAndRegistration() {
        // 4 个新事件都属 intent 1<<25，且都可订阅
        for (String type : List.of(EventType.GROUP_BOT_PROACTIVE_MSG_CHANGE,
                EventType.GROUP_BOT_RECV_SCOPE_CHANGE,
                EventType.GROUP_MEMBER_ROLE_CHANGE,
                EventType.GROUP_BOT_PERMISSION_CHANGE)) {
            EventCatalog.Descriptor d = EventCatalog.of(type).orElseThrow();
            assertEquals(Intents.GROUP_AND_C2C_EVENT, d.intent(), type);
            assertTrue(d.subscribable(), type);
            assertNotNull(EventCatalog.nameZh(type), type);
        }
        // 官方向导：GROUP_JOIN_REQUEST 属 GROUP_MEMBER_EVENT (1<<24)
        assertEquals(Intents.GROUP_MEMBER_EVENT,
                EventCatalog.of(EventType.GROUP_JOIN_REQUEST).orElseThrow().intent());

        assertTrue(SupportedEvents.GROUP.contains(EventType.GROUP_BOT_PROACTIVE_MSG_CHANGE));
        assertTrue(SupportedEvents.GROUP.contains(EventType.GROUP_BOT_RECV_SCOPE_CHANGE));
        assertTrue(SupportedEvents.GROUP.contains(EventType.GROUP_MEMBER_ROLE_CHANGE));
        assertTrue(SupportedEvents.GROUP.contains(EventType.GROUP_BOT_PERMISSION_CHANGE));
        assertEquals(14, SupportedEvents.GROUP.size());
    }

    @Test
    void dispatchReachesTypedListener() {
        Events events = new Events(null);
        List<String> seen = new java.util.ArrayList<>();
        events.onGroupMemberRoleChange(e -> seen.add("role:" + e.memberRole()));
        events.onGroupBotPermissionChange(e -> seen.add("perm:" + e.changes().size()));
        events.onGroupBotProactiveMsgChange(e -> seen.add("proactive:" + e.allowsProactiveMsg()));
        events.onGroupBotRecvScopeChange(e -> seen.add("scope:" + e.recvMsgSetting()));

        events.dispatchEnvelope(EventType.GROUP_MEMBER_ROLE_CHANGE, Json.read("""
                {"group_openid":"G1","member_openid":"M1","member_role":"owner",
                 "previous_member_role":"admin","admin_permissions":[],"timestamp":1796119332}
                """, JsonNode.class), "env-role");
        events.dispatchEnvelope(EventType.GROUP_BOT_PERMISSION_CHANGE, Json.read("""
                {"group_openid":"G1","changes":[{"permission":"remove_member","enabled":true}],
                 "timestamp":1796119332}
                """, JsonNode.class), "env-perm");
        events.dispatchEnvelope(EventType.GROUP_BOT_PROACTIVE_MSG_CHANGE, Json.read("""
                {"group_openid":"G1","allow_proactive_msg":true,
                 "previous_allow_proactive_msg":false,"timestamp":1796119332}
                """, JsonNode.class), "env-proactive");
        events.dispatchEnvelope(EventType.GROUP_BOT_RECV_SCOPE_CHANGE, Json.read("""
                {"group_openid":"G1","recv_msg_setting":"mention_and_context",
                 "previous_recv_msg_setting":"all","timestamp":1796119332}
                """, JsonNode.class), "env-scope");

        assertEquals(List.of("role:owner", "perm:1", "proactive:true", "scope:mention_and_context"), seen);
    }
}
