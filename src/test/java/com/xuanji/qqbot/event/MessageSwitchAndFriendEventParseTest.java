package com.xuanji.qqbot.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.xuanji.qqbot.json.Json;
import com.xuanji.qqbot.model.message.User;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 单聊/群聊推送开关、好友、成员退出、订阅授权、入群申请：按官方示例报文校验字段漂移修复。
 */
class MessageSwitchAndFriendEventParseTest {

    @Test
    void c2cMsgReceive() {
        C2cMsgReceive e = (C2cMsgReceive) Events.parse(EventType.C2C_MSG_RECEIVE, Json.read("""
                {
                  "openid": "A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4",
                  "timestamp": 1784570617
                }
                """, JsonNode.class), "C2C_MSG_RECEIVE:e1");
        assertEquals("A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4", e.userOpenid());
        assertEquals("A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4", e.openid());
        assertEquals("1784570617", e.timestampAsString());
        assertEquals("C2C_MSG_RECEIVE:e1", e.eventId());
        assertEquals(EventType.C2C_MSG_RECEIVE, e.type());
        assertNull(e.author());
    }

    @Test
    void c2cMsgReject() {
        C2cMsgReject e = (C2cMsgReject) Events.parse(EventType.C2C_MSG_REJECT, Json.read("""
                {
                  "openid": "A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4",
                  "timestamp": 1784570599
                }
                """, JsonNode.class), "C2C_MSG_REJECT:e2");
        assertEquals("A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4", e.userOpenid());
        assertEquals("1784570599", e.timestampAsString());
        assertEquals("C2C_MSG_REJECT:e2", e.eventId());
    }

    @Test
    void c2cSwitchKeepsLegacyAuthorConstructor() {
        User author = Json.read("{\"user_openid\":\"LEGACY-USER\"}", User.class);
        C2cMsgReceive e = new C2cMsgReceive("id1", author, "1784570617", null);
        assertEquals("LEGACY-USER", e.userOpenid());
        assertEquals("id1", e.eventId(), "无信封 id 时回退到事件体 id");
        assertEquals("env1", new C2cMsgReceive("id1", author, "1784570617", "env1").eventId());
    }

    @Test
    void groupMsgReceive() {
        GroupMsgReceive e = (GroupMsgReceive) Events.parse(EventType.GROUP_MSG_RECEIVE, Json.read("""
                {
                  "timestamp": 1784276800,
                  "group_openid": "A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4",
                  "op_member_openid": "B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4E5"
                }
                """, JsonNode.class), "GROUP_MSG_RECEIVE:e3");
        assertEquals("A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4", e.groupOpenid());
        assertEquals("B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4E5", e.opMemberOpenid());
        assertEquals("B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4E5", e.operatorOpenid());
        assertEquals("B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4E5", e.memberOpenid());
        assertEquals("1784276800", e.timestampAsString());
    }

    @Test
    void groupMsgReject() {
        GroupMsgReject e = (GroupMsgReject) Events.parse(EventType.GROUP_MSG_REJECT, Json.read("""
                {
                  "timestamp": 1784276810,
                  "group_openid": "A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4",
                  "op_member_openid": "A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4"
                }
                """, JsonNode.class), "GROUP_MSG_REJECT:e4");
        assertEquals("A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4", e.groupOpenid());
        assertEquals("A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4", e.operatorOpenid());
        assertEquals("1784276810", e.timestampAsString());
    }

    @Test
    void groupSwitchKeepsLegacyAuthorConstructor() {
        User author = Json.read("{\"member_openid\":\"OP-LEGACY\"}", User.class);
        GroupMsgReject e = new GroupMsgReject("id9", null, "G1", author, "1784276810", "env9");
        assertEquals("G1", e.groupOpenid());
        assertNull(e.opMemberOpenid());
        assertEquals("1784276810", e.timestampAsString());
    }

    @Test
    void friendAddBySearch() {
        FriendAdd e = (FriendAdd) Events.parse(EventType.FRIEND_ADD, Json.read("""
                {
                  "openid": "A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4",
                  "timestamp": 1784570523,
                  "scene": 1001,
                  "scene_param": "",
                  "author": {"union_openid": "DB85A74E07BA08B5B44CD9ED332FCBD2"}
                }
                """, JsonNode.class), "FRIEND_ADD:e5");
        assertEquals("A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4", e.userOpenid());
        assertEquals(Integer.valueOf(1001), e.scene());
        assertEquals("", e.sceneParam());
        assertEquals("DB85A74E07BA08B5B44CD9ED332FCBD2", e.unionOpenid());
        assertEquals("1784570523", e.timestampAsString());
        assertFalse(e.isFromGroupScene());
        assertFalse(e.isFromShareLink());
    }

    @Test
    void friendAddByShareLink() {
        FriendAdd e = (FriendAdd) Events.parse(EventType.FRIEND_ADD, Json.read("""
                {
                  "openid": "A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4",
                  "timestamp": 1784570600,
                  "scene": 2003,
                  "scene_param": "callback_abc123",
                  "short_code": "eQ2mX9",
                  "author": {"union_openid": "DB85A74E07BA08B5B44CD9ED332FCBD2"}
                }
                """, JsonNode.class), "FRIEND_ADD:e6");
        assertEquals(Integer.valueOf(2003), e.scene());
        assertEquals("callback_abc123", e.callbackData());
        assertEquals("eQ2mX9", e.shortCode());
        assertTrue(e.isFromShareLink());
    }

    @Test
    void groupMemberRemoveIncludesUserOpenid() {
        GroupMemberRemove e = (GroupMemberRemove) Events.parse(EventType.GROUP_MEMBER_REMOVE, Json.read("""
                {
                  "timestamp": 1784276759,
                  "group_openid": "B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4E5",
                  "member_openid": "C3D4E5F6A1B2C3D4E5F6A1B2C3D4E5F6",
                  "user_openid": "C3D4E5F6A1B2C3D4E5F6A1B2C3D4E5F6"
                }
                """, JsonNode.class), "GROUP_MEMBER_REMOVE:e7");
        assertEquals("B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4E5", e.groupOpenid());
        assertEquals("C3D4E5F6A1B2C3D4E5F6A1B2C3D4E5F6", e.memberOpenid());
        assertEquals("C3D4E5F6A1B2C3D4E5F6A1B2C3D4E5F6", e.userOpenid());
        assertEquals("C3D4E5F6A1B2C3D4E5F6A1B2C3D4E5F6", e.openid());
        assertEquals("1784276759", e.timestampAsString());
    }

    @Test
    void groupMemberRemoveKeepsLegacyConstructor() {
        GroupMemberRemove e = new GroupMemberRemove("G1", null, "M1", 1784276759, "env");
        assertEquals("G1", e.groupOpenid());
        assertEquals("M1", e.memberOpenid());
        assertNull(e.userOpenid());
    }

    @Test
    void subscribeMessageStatusPersonal() {
        SubscribeMessageStatus e = (SubscribeMessageStatus) Events.parse(
                EventType.SUBSCRIBE_MESSAGE_STATUS, Json.read("""
                        {
                          "openid": "A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4",
                          "result": [
                            {
                              "template_id": 10001,
                              "custom_template_id": "tpl_abc123",
                              "op": 1,
                              "subscribe_id": "sub_def456",
                              "subscribe_ts": 1784276820,
                              "update_ts": 1784276820
                            },
                            {
                              "template_id": 10002,
                              "custom_template_id": "tpl_xyz789",
                              "op": 2,
                              "subscribe_id": "sub_ghi012",
                              "subscribe_ts": 1784276815,
                              "update_ts": 1784276820
                            }
                          ]
                        }
                        """, JsonNode.class), "SUBSCRIBE_MESSAGE_STATUS:e8");

        assertEquals("A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4", e.userOpenid());
        assertEquals(2, e.result().size());
        SubscribeMessageStatus.SubscribeMsgTemplateResult first = e.results().get(0);
        assertEquals(Integer.valueOf(10001), first.templateId());
        assertEquals("tpl_abc123", first.customTemplateId());
        assertEquals(Integer.valueOf(1), first.op());
        assertEquals("sub_def456", first.subscribeId());
        assertEquals(Long.valueOf(1784276820L), first.subscribeTs());
        assertEquals(Long.valueOf(1784276820L), first.updateTs());
        assertTrue(first.isAllowed());
        assertFalse(first.isRejected());
        assertTrue(e.hasAllowed());
        assertEquals("tpl_xyz789", e.ofTemplate("tpl_xyz789").customTemplateId());
        assertNull(e.ofTemplate("nope"));
    }

    @Test
    void subscribeMessageStatusGroup() {
        SubscribeMessageStatus e = (SubscribeMessageStatus) Events.parse(
                EventType.SUBSCRIBE_MESSAGE_STATUS, Json.read("""
                        {
                          "group_openid": "B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4E5",
                          "result": [
                            {"template_id": 10001, "custom_template_id": "tpl_abc123", "op": 2,
                             "subscribe_id": "sub_1", "subscribe_ts": 1784276820, "update_ts": 1784276821}
                          ]
                        }
                        """, JsonNode.class), "SUBSCRIBE_MESSAGE_STATUS:e9");
        assertEquals("B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4E5", e.groupOpenid());
        assertTrue(e.results().get(0).isRejected());
        assertFalse(e.hasAllowed());
        assertNull(e.userOpenid());
    }

    @Test
    void joinRequestRiskTipsAndUnionOpenid() {
        GroupJoinRequest e = (GroupJoinRequest) Events.parse(EventType.GROUP_JOIN_REQUEST, Json.read("""
                {
                  "group_openid": "30584554AA2BF4E72BD3B8F27A70339D",
                  "join_request_id": "AVKiFWpdy0-q0rfCkpQFbWB9GvX7QPIe",
                  "risk_tips": "warning_tips",
                  "union_openid": "9F2E872045CCCC5948BEAF5B5FCCDF22",
                  "member_openid": "FE003FAF76C4817251FDC128A16753BB",
                  "username": "NightOwl",
                  "apply_at": "2026-08-05T16:21:40+08:00",
                  "apply_source": "self_apply",
                  "verify_info": {"method": "verify_message", "verify_message": "hello"}
                }
                """, JsonNode.class), "GROUP_JOIN_REQUEST:e10");

        assertEquals("warning_tips", e.riskTips());
        assertTrue(e.hasRiskTips());
        assertEquals("9F2E872045CCCC5948BEAF5B5FCCDF22", e.unionOpenid());
        assertEquals("FE003FAF76C4817251FDC128A16753BB", e.applicantOpenid());
        assertEquals("hello", e.verifyMessage());
        assertEquals(Intents.GROUP_MEMBER_EVENT,
                EventCatalog.of(EventType.GROUP_JOIN_REQUEST).orElseThrow().intent());
    }

    @Test
    void joinRequestKeepsLegacyConstructor() {
        GroupJoinRequest e = new GroupJoinRequest("2026-08-05T16:21:40+08:00", "self_apply", "G1",
                "REQ1", "M1", "nick", null, null, null, Boolean.FALSE, "env");
        assertEquals("REQ1", e.requestId());
        assertEquals("M1", e.applicantOpenid());
        assertNull(e.riskTips());
        assertFalse(e.hasRiskTips());
        assertNull(e.unionOpenid());
    }

    @Test
    void catalogCounts() {
        // 51 个原有描述 + 4 个 2026-12-11 新事件 = 55；系统事件 2 个不可订阅
        assertEquals(55, EventCatalog.all().size());
        assertEquals(53, EventCatalog.subscribable().size());
        assertFalse(EventCatalog.subscribable().stream()
                .anyMatch(d -> EventType.READY.equals(d.type())));
        assertFalse(EventCatalog.subscribable().stream()
                .anyMatch(d -> EventType.RESUMED.equals(d.type())));
    }
}
