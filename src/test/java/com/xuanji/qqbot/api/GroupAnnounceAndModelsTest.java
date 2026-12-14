package com.xuanji.qqbot.api;

import com.xuanji.qqbot.http.ApiCall;
import com.xuanji.qqbot.json.Json;
import com.xuanji.qqbot.model.group.BotPermissionItem;
import com.xuanji.qqbot.model.group.GroupAnnouncement;
import com.xuanji.qqbot.model.group.GroupAnnouncementPage;
import com.xuanji.qqbot.model.group.GroupBotState;
import com.xuanji.qqbot.model.group.GroupInfo;
import com.xuanji.qqbot.model.media.FileInfo;
import com.xuanji.qqbot.test.FakeTransport;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 2026-12-11 新增接口与字段：群公告列表、群主 openid、admin_permissions、
 * 富媒体 file_uuid/raw_url、机器人详情新字段。
 */
class GroupAnnounceAndModelsTest {

    private static final String ANNOUNCE_JSON = """
            {
              "announces": [
                {
                  "content": "入群须知测试",
                  "publish_time": "2026-12-03T16:20:34+08:00",
                  "pinned": false,
                  "publisher_openid": "B5D2C8A1E4F6A2C8D0E2F4A6B8C0D2E4",
                  "publisher_name": "abcdef",
                  "read_count": 0,
                  "images": [],
                  "type": "instruction"
                },
                {
                  "content": "公告测试",
                  "publish_time": "2026-12-03T16:31:08+08:00",
                  "pinned": true,
                  "publisher_openid": "B5D2C8A1E4F6A2C8D0E2F4A6B8C0D2E4",
                  "publisher_name": "xxx",
                  "read_count": 2,
                  "images": [
                    "https://gdynamic.qpic.cn/gdynamic/fPbP01GTfeHw2iaJTNckH61SxZ3wMHCSKERzS5LjGRGw/628"
                  ],
                  "type": "announcement"
                }
              ],
              "next_cursor": ""
            }
            """;

    private static GroupAdminApi api(FakeTransport transport) {
        return new GroupAdminApi(new ApiCall(transport, URI.create("https://api.bot.qq.com"), () -> "T"));
    }

    @Test
    void announcementPageParsesOfficialExample() {
        GroupAnnouncementPage page = Json.read(ANNOUNCE_JSON, GroupAnnouncementPage.class);
        assertEquals(2, page.announces().size());
        assertFalse(page.hasMore());
        assertEquals("", page.nextCursor());

        GroupAnnouncement instruction = page.announces().get(0);
        assertEquals("入群须知测试", instruction.content());
        assertEquals("2026-12-03T16:20:34+08:00", instruction.publishTime());
        assertFalse(instruction.isPinned());
        assertEquals("B5D2C8A1E4F6A2C8D0E2F4A6B8C0D2E4", instruction.publisherOpenid());
        assertEquals("abcdef", instruction.publisherName());
        assertEquals(Integer.valueOf(0), instruction.readCount());
        assertTrue(instruction.images().isEmpty());
        assertTrue(instruction.isInstruction());
        assertFalse(instruction.isAnnouncement());

        GroupAnnouncement announcement = page.announces().get(1);
        assertTrue(announcement.isPinned());
        assertEquals(Integer.valueOf(2), announcement.readCount());
        assertEquals(1, announcement.images().size());
        assertTrue(announcement.images().get(0).startsWith("https://gdynamic.qpic.cn/"));
        assertTrue(announcement.isAnnouncement());
        assertEquals("announcement", announcement.type());
    }

    @Test
    void listAnnouncesBuildsOfficialQuery() {
        FakeTransport transport = new FakeTransport().respond("/v2/groups/G1/announces", ANNOUNCE_JSON);
        GroupAnnouncementPage page = api(transport).listAnnounces("G1", "", null);

        assertEquals(2, page.announces().size());
        assertEquals("/v2/groups/G1/announces", transport.last().uri().getPath());
        assertEquals("cursor=&limit=10", transport.last().uri().getQuery());
    }

    @Test
    void listAnnouncesRejectsOutOfRangeLimit() {
        FakeTransport transport = new FakeTransport().respond("/v2/groups/G1/announces", ANNOUNCE_JSON);
        GroupAdminApi api = api(transport);
        assertThrows(IllegalArgumentException.class, () -> api.listAnnounces("G1", null, 51));
        assertThrows(IllegalArgumentException.class, () -> api.listAnnounces("G1", null, 0));
        api.listAnnounces("G1", "CUR1", 50);
        assertEquals("cursor=CUR1&limit=50", transport.last().uri().getQuery());
    }

    @Test
    void announcementPagesWalksCursor() {
        FakeTransport transport = new FakeTransport().respond("/v2/groups/G1/announces", r -> {
            String query = r.uri().getQuery() == null ? "" : r.uri().getQuery();
            if (query.contains("cursor=NEXT")) {
                return """
                        {"announces": [
                           {"content": "公告测试", "publish_time": "2026-12-03T16:31:08+08:00",
                            "pinned": true, "publisher_openid": "P1", "publisher_name": "xxx",
                            "read_count": 2, "images": [], "type": "announcement"}
                         ], "next_cursor": ""}
                        """;
            }
            return """
                    {"announces": [
                       {"content": "入群须知测试", "publish_time": "2026-12-03T16:20:34+08:00",
                        "pinned": false, "publisher_openid": "P1", "publisher_name": "abcdef",
                        "read_count": 0, "images": [], "type": "instruction"}
                     ], "next_cursor": "NEXT"}
                    """;
        });

        List<String> contents = new ArrayList<>();
        for (GroupAnnouncement a : api(transport).announcementPages("G1")) {
            contents.add(a.content());
        }
        assertEquals(List.of("入群须知测试", "公告测试"), contents);
        assertEquals(2, transport.apiRequests().size());
    }

    @Test
    void groupInfoOwnerFields() {
        GroupInfo info = Json.read("""
                {
                  "group_openid": "3E5D8A1F7B2C9E4D6A0F1B3C5D7E9F2A",
                  "group_name": "读书分享会",
                  "group_finger_memo": "每周共读一本好书",
                  "group_class_text": "文化",
                  "group_tags": ["阅读", "文学", "成长"],
                  "group_member_num": 256,
                  "owner_openid": "B5D2C8A1E4F6A2C8D0E2F4A6B8C0D2E4",
                  "owner_union_openid": "U_9F3A7C21B4D5E6F7A8B9C0D1E2F3A4B5"
                }
                """, GroupInfo.class);
        assertEquals("B5D2C8A1E4F6A2C8D0E2F4A6B8C0D2E4", info.ownerOpenid());
        assertEquals("U_9F3A7C21B4D5E6F7A8B9C0D1E2F3A4B5", info.ownerUnionOpenid());
        assertEquals(3, info.tags().size());
        // 旧构造仍可用
        GroupInfo legacy = new GroupInfo("G1", "name", "memo", "cls", List.of("t"), 5, null);
        assertNull(legacy.ownerOpenid());
        assertNull(legacy.ownerUnionOpenid());
    }

    @Test
    void groupBotStateAdminPermissions() {
        GroupBotState state = Json.read("""
                {
                  "member_openid": "7A3B9C1D5E2F4A6B8C0D1E3F5A7B9C2D",
                  "joined_at": "2025-06-15T14:30:00+08:00",
                  "allow_proactive_msg": false,
                  "recv_msg_setting": "only_mention",
                  "member_role": "admin",
                  "admin_permissions": [
                    {"permission": "remove_member", "group_authorized": true},
                    {"permission": "recall_others_message", "group_authorized": true},
                    {"permission": "at_all_members", "group_authorized": false}
                  ]
                }
                """, GroupBotState.class);
        assertEquals(3, state.adminPermissions().size());
        assertEquals(BotPermissionItem.REMOVE_MEMBER, state.adminPermissions().get(0).permission());
        assertTrue(state.authorized(BotPermissionItem.REMOVE_MEMBER));
        assertFalse(state.authorized(BotPermissionItem.AT_ALL_MEMBERS));
        assertTrue(state.isAdmin());
        assertFalse(state.receivesAllMessages());
        // 旧构造仍可用
        GroupBotState legacy = new GroupBotState("M1", "2025-06-15T14:30:00+08:00", true, "all", "member");
        assertTrue(legacy.adminPermissions().isEmpty());
        assertFalse(legacy.authorized(null));
    }

    @Test
    void fileInfoNewFields() {
        FileInfo info = Json.read("""
                {
                  "file_uuid": "uuid_a1b2c3d4e5f6",
                  "file_info": "AE86C5D3F0E14B238C656C0F6DD1D0479C",
                  "ttl": 300,
                  "raw_url": "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=xyz"
                }
                """, FileInfo.class);
        assertEquals("uuid_a1b2c3d4e5f6", info.fileUuid());
        assertEquals("AE86C5D3F0E14B238C656C0F6DD1D0479C", info.fileInfo());
        assertEquals(Long.valueOf(300L), info.ttl());
        assertNotNull(info.rawUrl());
        assertFalse(info.longLived());
        // 旧构造仍可用
        FileInfo legacy = new FileInfo("FI", 0L, "MID");
        assertNull(legacy.fileUuid());
        assertNull(legacy.rawUrl());
        assertTrue(legacy.longLived());
    }

    @Test
    void botProfileNewFields() {
        GatewayApi.BotProfile profile = Json.read("""
                {
                  "id": "5777414462219517083",
                  "username": "阳光小助手",
                  "avatar": "https://thirdqq.qlogo.cn/g?b=oidb&k=AbCdEfGhIjKlMnOpQrStUv&kti=xyzABC&s=0&t=1781676795",
                  "bot": true,
                  "union_openid": "9F2E872045CCCC5948BEAF5B5FCCDF22",
                  "union_user_account": "",
                  "share_url": "https://qun.qq.com/qunpro/robot/qunshare?robot_uin=3889007780&robot_appid=102083127&biz_type=0",
                  "welcome_msg": "欢迎加入我们的群聊"
                }
                """, GatewayApi.BotProfile.class);
        assertEquals(Boolean.TRUE, profile.bot());
        assertTrue(profile.isBot());
        assertEquals("9F2E872045CCCC5948BEAF5B5FCCDF22", profile.unionOpenid());
        assertEquals("", profile.unionUserAccount());
        assertEquals("阳光小助手", profile.username());
        // 旧构造仍可用
        GatewayApi.BotProfile legacy = new GatewayApi.BotProfile("1", "name", "avatar", "share", "");
        assertNull(legacy.bot());
        assertTrue(legacy.isBot(), "字段缺省时 /users/@me 仍视为机器人");
        assertNull(legacy.unionOpenid());
    }
}
