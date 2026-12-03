package com.xuanji.qqbot.reply;

import com.xuanji.qqbot.Bot;
import com.xuanji.qqbot.event.ChannelMessageEvent;
import com.xuanji.qqbot.event.Events;
import com.xuanji.qqbot.event.EventType;
import com.xuanji.qqbot.event.ForumEvent;
import com.xuanji.qqbot.http.Transport;
import com.xuanji.qqbot.json.Json;
import com.xuanji.qqbot.model.channel.Embed;
import com.xuanji.qqbot.model.message.OutgoingMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 回复路由：同一入口 {@code bot.reply(event, ...)} 在四个域打到不同接口，
 * 并自动补齐被动回复字段（群/单聊 msg_seq，频道只带 msg_id）。
 */
class ReplyRouterTest {

    /** 假传输：记录请求，回空对象。 */
    static final class Fake implements Transport {
        final List<RawRequest> requests = new ArrayList<>();

        @Override
        public RawResponse exchange(RawRequest request) {
            requests.add(request);
            if (request.uri().getPath().equals("/app/getAppAccessToken")) {
                return new RawResponse(200, Map.of(),
                        "{\"access_token\":\"T\",\"expires_in\":7200}".getBytes(StandardCharsets.UTF_8));
            }
            return new RawResponse(200, Map.of(), "{}".getBytes(StandardCharsets.UTF_8));
        }

        String lastPath() {
            return requests.get(requests.size() - 1).uri().getPath();
        }

        String lastBody() {
            return new String(requests.get(requests.size() - 1).body(), StandardCharsets.UTF_8);
        }
    }

    private Fake t;
    private Bot bot;

    @BeforeEach
    void setUp() {
        t = new Fake();
        bot = Bot.builder().appId("1").appSecret("s").transport(t).build();
    }

    private static Object event(String type, String json) throws Exception {
        return Events.parse(type, Json.mapper().readTree(json), "ENV");
    }

    @Test
    void groupReplyGoesToGroupMessages() throws Exception {
        var e = event(EventType.GROUP_AT_MESSAGE_CREATE, """
                {"id":"M1","content":"hi","group_openid":"G1","member_openid":"U1","author":{"id":"U1"}}
                """);
        bot.reply((com.xuanji.qqbot.event.Event) e, OutgoingMessage.text("收到"));
        assertEquals("/v2/groups/G1/messages", t.lastPath());
        org.junit.jupiter.api.Assertions.assertTrue(t.lastBody().contains("\"msg_id\":\"M1\""));
    }

    @Test
    void c2cReplyGoesToUserMessages() throws Exception {
        var e = event(EventType.C2C_MESSAGE_CREATE, """
                {"id":"M2","content":"hi","author":{"id":"U2","user_openid":"U2"}}
                """);
        bot.reply((com.xuanji.qqbot.event.Event) e, OutgoingMessage.text("收到"));
        assertEquals("/v2/users/U2/messages", t.lastPath());
    }

    @Test
    void channelReplyGoesToChannelMessages() throws Exception {
        var e = event(EventType.AT_MESSAGE_CREATE, """
                {"id":"M3","channel_id":"C3","guild_id":"G3","content":"hi","author":{"id":"U3"}}
                """);
        bot.reply((com.xuanji.qqbot.event.Event) e, OutgoingMessage.text("收到"));
        assertEquals("/channels/C3/messages", t.lastPath());
    }

    @Test
    void directMessageGoesToDms() throws Exception {
        var e = event(EventType.DIRECT_MESSAGE_CREATE, """
                {"id":"M4","channel_id":"C4","guild_id":"DG4","content":"hi",
                 "direct_message":true,"author":{"id":"U4"}}
                """);
        bot.reply((com.xuanji.qqbot.event.Event) e, OutgoingMessage.text("收到"));
        assertEquals("/dms/DG4/messages", t.lastPath());
    }

    @Test
    void channelImageAndEmbedUseChannelEndpoint() throws Exception {
        var e = (ChannelMessageEvent) event(EventType.AT_MESSAGE_CREATE, """
                {"id":"M5","channel_id":"C5","guild_id":"G5","content":"","author":{"id":"U5"}}
                """);
        bot.reply(e, OutgoingMessage.image("https://e.com/a.png"));
        assertEquals("/channels/C5/messages", t.lastPath());
        org.junit.jupiter.api.Assertions.assertTrue(t.lastBody().contains("\"image\""));

        bot.reply(e, OutgoingMessage.embed(Embed.of("标题", List.of("第一行"))));
        assertEquals("/channels/C5/messages", t.lastPath());
        org.junit.jupiter.api.Assertions.assertTrue(t.lastBody().contains("\"embed\""));
    }

    @Test
    void channelRejectsFileInfoMedia() throws Exception {
        var e = event(EventType.AT_MESSAGE_CREATE, """
                {"id":"M6","channel_id":"C6","guild_id":"G6","content":"","author":{"id":"U6"}}
                """);
        assertThrows(UnsupportedOperationException.class,
                () -> bot.reply((com.xuanji.qqbot.event.Event) e, OutgoingMessage.media("FILE_INFO")));
    }

    @Test
    void channelMarkdownUsesMarkdownField() throws Exception {
        var e = event(EventType.AT_MESSAGE_CREATE, """
                {"id":"M8","channel_id":"C8","guild_id":"G8","content":"","author":{"id":"U8"}}
                """);
        bot.reply((com.xuanji.qqbot.event.Event) e, OutgoingMessage.markdown("# 标题"));
        assertEquals("/channels/C8/messages", t.lastPath());
        org.junit.jupiter.api.Assertions.assertTrue(t.lastBody().contains("\"markdown\":\"# 标题\""),
                "频道 Markdown 不能降级成 content");
        org.junit.jupiter.api.Assertions.assertTrue(t.lastBody().contains("\"msg_id\":\"M8\""));
    }

    @Test
    void forumEventsCannotReply() throws Exception {
        var e = (ForumEvent) event(EventType.FORUM_THREAD_CREATE, """
                {"guild_id":"G7","channel_id":"C7","author_id":"U7","thread_info":{"thread_id":"T7"}}
                """);
        assertThrows(UnsupportedOperationException.class,
                () -> bot.reply(e, OutgoingMessage.text("收到")));
    }
}
