package com.xuanji.qqbot.api;

import com.xuanji.qqbot.http.ApiCall;
import com.xuanji.qqbot.http.Transport;
import com.xuanji.qqbot.model.channel.ChannelModels;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelApiTest {

    static final class FakeTransport implements Transport {
        final List<Transport.RawRequest> requests = new ArrayList<>();

        @Override
        public Transport.RawResponse exchange(Transport.RawRequest request) {
            requests.add(request);
            String path = request.uri().getPath();
            String body;
            if (path.endsWith("/channels") || path.matches(".*/guilds/[^/]+/roles$")) {
                body = "[{\"id\":\"C1\",\"guild_id\":\"G1\",\"name\":\"综合\",\"type\":0}]";
            } else if (path.endsWith("/messages") && "POST".equals(request.method())) {
                body = "{\"id\":\"M1\",\"channel_id\":\"C1\",\"guild_id\":\"G1\",\"content\":\"hi\"}";
            } else if (path.endsWith("/members")) {
                body = "[{\"user\":{\"id\":\"10001\",\"username\":\"小明\"},\"nick\":\"明\"}]";
            } else if (path.endsWith("/guilds")) {
                body = "[{\"id\":\"G1\",\"name\":\"测试频道\"}]";
            } else {
                body = "{}";
            }
            return new Transport.RawResponse(200, Map.of(), body.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static ChannelApi api(FakeTransport t) {
        return new ChannelApi(new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T"));
    }

    @Test
    void listsMyGuilds() {
        FakeTransport t = new FakeTransport();
        List<ChannelModels.Guild> guilds = api(t).myGuilds();
        assertEquals("/users/@me/guilds", t.requests.get(0).uri().getPath());
        assertEquals(1, guilds.size());
        assertEquals("测试频道", guilds.get(0).name());
    }

    @Test
    void listsChannelsOfGuild() {
        FakeTransport t = new FakeTransport();
        List<ChannelModels.Channel> channels = api(t).channels("G1");
        assertEquals("/guilds/G1/channels", t.requests.get(0).uri().getPath());
        assertEquals(0, channels.get(0).type());
    }

    @Test
    void sendsChannelText() {
        FakeTransport t = new FakeTransport();
        ChannelModels.ChannelMessage msg = api(t).sendText("C1", "hi", null);
        Transport.RawRequest req = t.requests.get(0);
        assertEquals("/channels/C1/messages", req.uri().getPath());
        String body = new String(req.body(), StandardCharsets.UTF_8);
        assertTrue(body.contains("\"content\":\"hi\""));
        assertEquals("M1", msg.id());
    }

    @Test
    void membersQueryCarriesPaging() {
        FakeTransport t = new FakeTransport();
        api(t).members("G1", "100", 50);
        String query = t.requests.get(0).uri().getQuery();
        assertTrue(query.contains("after=100"));
        assertTrue(query.contains("limit=50"));
    }

    @Test
    void roleAndPermissionPaths() {
        FakeTransport t = new FakeTransport();
        ChannelApi api = api(t);
        api.addMemberRole("G1", "10001", "R1");
        api.addMemberRole("G1", "10001", "5", "C1");
        api.putUserPermission("C1", "10001", "1", "2");
        api.putRolePermission("C1", "R1", "1", "2");
        api.muteMember("G1", "10001", 600);

        assertEquals("/guilds/G1/members/10001/roles/R1", t.requests.get(0).uri().getPath());
        assertEquals("PUT", t.requests.get(0).method());
        assertEquals("/guilds/G1/members/10001/roles/5", t.requests.get(1).uri().getPath());
        assertTrue(new String(t.requests.get(1).body(), StandardCharsets.UTF_8)
                .contains("\"channel\":{\"id\":\"C1\"}"));
        assertEquals("/channels/C1/members/10001/permissions", t.requests.get(2).uri().getPath());
        assertEquals("PUT", t.requests.get(2).method());
        assertEquals("/channels/C1/roles/R1/permissions", t.requests.get(3).uri().getPath());
        assertEquals("PATCH", t.requests.get(4).method());
        assertTrue(new String(t.requests.get(4).body(), StandardCharsets.UTF_8).contains("mute_seconds"));
    }

    @Test
    void channelMarkdownUsesObjectPayload() {
        FakeTransport t = new FakeTransport();
        api(t).sendMarkdown("C1", "# 标题", "M1");
        String body = new String(t.requests.get(0).body(), StandardCharsets.UTF_8);
        assertTrue(body.contains("\"markdown\":{\"content\":\"# 标题\"}"));
        assertTrue(body.contains("\"msg_id\":\"M1\""));
    }

    @Test
    void scheduleUsesChannelPathAndWrapsBody() {
        FakeTransport t = new FakeTransport();
        ChannelApi api = api(t);
        api.schedules("C1", 1000L);
        api.createSchedule("C1", Map.of("name", "会议", "start_timestamp", "1000"));
        api.updateSchedule("C1", "S1", Map.of("name", "新会议"));
        api.deleteSchedule("C1", "S1");

        assertEquals("/channels/C1/schedules", t.requests.get(0).uri().getPath());
        assertTrue(t.requests.get(0).uri().getQuery().contains("since=1000"));
        assertEquals("/channels/C1/schedules", t.requests.get(1).uri().getPath());
        String createBody = new String(t.requests.get(1).body(), StandardCharsets.UTF_8);
        assertTrue(createBody.contains("\"schedule\":{"));
        assertEquals("/channels/C1/schedules/S1", t.requests.get(2).uri().getPath());
        assertEquals("DELETE", t.requests.get(3).method());
    }

    @Test
    void audioUsesMicAndControlUsesAudio() {
        FakeTransport t = new FakeTransport();
        ChannelApi api = api(t);
        api.joinAudio("C1");
        api.leaveAudio("C1");
        api.controlAudio("C1", "https://e.com/a.mp3", "hi", 0);

        assertEquals("/channels/C1/mic", t.requests.get(0).uri().getPath());
        assertEquals("PUT", t.requests.get(0).method());
        assertEquals("/channels/C1/mic", t.requests.get(1).uri().getPath());
        assertEquals("DELETE", t.requests.get(1).method());
        assertEquals("/channels/C1/audio", t.requests.get(2).uri().getPath());
        assertEquals("POST", t.requests.get(2).method());
    }


}
