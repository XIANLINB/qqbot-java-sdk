package com.xuanji.qqbot.api;

import com.xuanji.qqbot.http.ApiCall;
import com.xuanji.qqbot.http.Transport;
import com.xuanji.qqbot.model.keyboard.Keyboard;
import com.xuanji.qqbot.model.message.MessageIdResult;
import com.xuanji.qqbot.model.message.PostMessage;
import com.xuanji.qqbot.model.message.Reply;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessageApiTest {

    static final class FakeTransport implements Transport {
        final List<Transport.RawRequest> requests = new ArrayList<>();
        final AtomicInteger n = new AtomicInteger();

        @Override
        public Transport.RawResponse exchange(Transport.RawRequest request) {
            requests.add(request);
            return new Transport.RawResponse(200, Map.of(),
                    ("{\"id\":\"msg-" + n.incrementAndGet() + "\",\"timestamp\":\"2026-01-01T00:00:00+08:00\"}")
                            .getBytes(StandardCharsets.UTF_8));
        }
    }

    @Test
    void postGroupTextWithReply() {
        FakeTransport t = new FakeTransport();
        ApiCall call = new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "TOK");
        MessageApi api = new MessageApi(call);

        MessageIdResult r = api.postGroupText("G123", "你好", Reply.to("M1").seq(2));
        assertEquals("msg-1", r.id());

        Transport.RawRequest last = t.requests.get(0);
        assertEquals("POST", last.method());
        assertTrue(last.uri().getPath().endsWith("/v2/groups/G123/messages"));
        String body = new String(last.body(), StandardCharsets.UTF_8);
        assertTrue(body.contains("\"msg_type\":0"));
        assertTrue(body.contains("\"content\":\"你好\""));
        assertTrue(body.contains("\"msg_id\":\"M1\""));
        assertTrue(body.contains("\"msg_seq\":2"));
    }

    @Test
    void postC2cMarkdownWithKeyboard() {
        FakeTransport t = new FakeTransport();
        ApiCall call = new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "TOK");
        MessageApi api = new MessageApi(call);

        PostMessage msg = PostMessage.markdown("# title")
                .withKeyboard(Keyboard.builder()
                        .row(r -> r.button(b -> b.id("b1").label("点我").command("/hi", true)))
                        .build());
        api.postC2c("U1", msg);

        String body = new String(t.requests.get(0).body(), StandardCharsets.UTF_8);
        assertTrue(body.contains("\"msg_type\":2"));
        assertTrue(body.contains("\"markdown\""));
        assertTrue(body.contains("\"keyboard\""));
        assertTrue(body.contains("点我"));
    }

    @Test
    void forceVerifyImageResourceCanBeSetFromConvenienceApi() {
        FakeTransport t = new FakeTransport();
        MessageApi api = new MessageApi(new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "TOK"));
        api.postGroupMarkdown("G1", "![x](https://e/a.png)", null, true);
        String body = new String(t.requests.get(0).body(), StandardCharsets.UTF_8);
        assertTrue(body.contains("\"force_verify_image_resource\":true"), body);
    }

    /** 续片 + 结束片：input_state=10 也要保持 append，content_raw 只带增量。 */
    @Test
    void streamC2cChunkUsesAppendForContinuationAndFinish() {
        FakeTransport t = new FakeTransport();
        MessageApi api = new MessageApi(new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "TOK"));

        api.streamC2cChunk("U1", "S1", 1, "more", "M1", false);
        api.streamC2cChunk("U1", "S1", 2, "tail", "M1", true);

        String cont = new String(t.requests.get(0).body(), StandardCharsets.UTF_8);
        assertTrue(cont.contains("\"input_mode\":\"append\""), cont);
        assertTrue(cont.contains("\"input_state\":1"), cont);
        assertTrue(cont.contains("\"content_raw\":\"more\""), cont);

        String finish = new String(t.requests.get(1).body(), StandardCharsets.UTF_8);
        assertTrue(finish.contains("\"input_mode\":\"append\""), finish);
        assertTrue(finish.contains("\"input_state\":10"), finish);
        assertTrue(finish.contains("\"index\":2"), finish);
        assertTrue(finish.contains("\"content_raw\":\"tail\""), finish);
    }

    /** 没有 stream_msg_id 的结束片是单帧完成：replace + 全量。 */
    @Test
    void streamC2cChunkWithoutStreamIdFinishesWithReplace() {
        FakeTransport t = new FakeTransport();
        MessageApi api = new MessageApi(new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "TOK"));

        api.streamC2cChunk("U1", null, 0, "完整正文", "M1", true);

        String body = new String(t.requests.get(0).body(), StandardCharsets.UTF_8);
        assertTrue(body.contains("\"input_mode\":\"replace\""), body);
        assertTrue(body.contains("\"input_state\":10"), body);
        assertTrue(body.contains("\"content_raw\":\"完整正文\""), body);
    }
}
