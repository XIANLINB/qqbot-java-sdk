package com.xuanji.qqbot.facade;

import com.fasterxml.jackson.databind.JsonNode;
import com.xuanji.qqbot.api.MessageApi;
import com.xuanji.qqbot.http.ApiCall;
import com.xuanji.qqbot.http.Transport;
import com.xuanji.qqbot.json.Json;
import com.xuanji.qqbot.model.message.SuggestPrompt;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code streamText} 的分片语义：首片 replace、续片 append、结束片也是 append
 * （input_state=10 与 input_mode 相互独立，replace 只传最后一片会把正文清空）。
 */
class StreamTextTest {
    private static final int CHUNK = 800;

    static final class FakeTransport implements Transport {
        final List<Transport.RawRequest> requests = new ArrayList<>();
        final AtomicInteger n = new AtomicInteger();
        /** true 时模拟首片不返回 id 的异常响应 */
        boolean dropStreamId;

        @Override
        public Transport.RawResponse exchange(Transport.RawRequest request) {
            requests.add(request);
            String path = request.uri().getPath();
            if (!path.endsWith("/stream_messages")) {
                return json("{}");
            }
            int seq = n.incrementAndGet();
            return json(dropStreamId ? "{}" : "{\"id\":\"S-" + seq + "\"}");
        }

        private static Transport.RawResponse json(String body) {
            return new Transport.RawResponse(200, Map.of(), body.getBytes(StandardCharsets.UTF_8));
        }

        List<JsonNode> frames() {
            List<JsonNode> out = new ArrayList<>();
            for (Transport.RawRequest r : requests) {
                try {
                    out.add(Json.mapper().readTree(new String(r.body(), StandardCharsets.UTF_8)));
                } catch (java.io.IOException e) {
                    throw new IllegalStateException(e);
                }
            }
            return out;
        }
    }

    private static C2cActions c2c(FakeTransport t) {
        MessageApi api = new MessageApi(new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T"));
        return new C2cActions(api, null);
    }

    private static Messaging messaging(FakeTransport t) {
        MessageApi api = new MessageApi(new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T"));
        return new Messaging(null, api, null, null, null);
    }

    @Test
    void shortTextEndsWithAppendFinish() {
        FakeTransport t = new FakeTransport();
        c2c(t).streamText("U1", "M1", "hello world");

        assertEquals(2, t.requests.size());
        List<JsonNode> f = t.frames();
        assertEquals("replace", f.get(0).get("input_mode").asText());
        assertEquals(1, f.get(0).get("input_state").asInt());
        assertEquals(0, f.get(0).get("index").asInt());
        assertEquals("hello world\n", f.get(0).get("content_raw").asText());
        assertEquals("markdown", f.get(0).get("content_type").asText());

        assertEquals("append", f.get(1).get("input_mode").asText(),
                "结束片不能再用 replace 只传增量，否则会清空已下发正文");
        assertEquals(10, f.get(1).get("input_state").asInt());
        assertEquals(1, f.get(1).get("index").asInt());
        assertEquals("", f.get(1).get("content_raw").asText());
        assertEquals("M1", f.get(0).get("msg_id").asText());
        assertTrue(f.get(1).get("stream_msg_id").asText().startsWith("S-"));
    }

    /** 正好一个分片大小：正文已发完，结束片是空 append，不重复正文。 */
    @Test
    void exactlyChunkBoundarySendsEmptyAppendFinish() {
        String text = "a".repeat(CHUNK - 1) + "\n";
        FakeTransport t = new FakeTransport();
        c2c(t).streamText("U1", "M1", text);

        assertEquals(2, t.requests.size());
        List<JsonNode> f = t.frames();
        assertEquals("replace", f.get(0).get("input_mode").asText());
        assertEquals(text, f.get(0).get("content_raw").asText());
        assertEquals("append", f.get(1).get("input_mode").asText());
        assertEquals(10, f.get(1).get("input_state").asInt());
        assertEquals("", f.get(1).get("content_raw").asText());
    }

    /** 多片：首片 replace + 中间片 append + 结束片 append（只带最后一段增量）。 */
    @Test
    void multiChunkSendsIncrementsThenAppendFinish() {
        String text = "a".repeat(CHUNK - 1) + "\n"
                + "b".repeat(CHUNK - 1) + "\n"
                + "c".repeat(400) + "\n";
        FakeTransport t = new FakeTransport();
        c2c(t).streamText("U1", "M1", text);

        List<JsonNode> f = t.frames();
        assertEquals(3, f.size());
        assertEquals("replace", f.get(0).get("input_mode").asText());
        assertEquals(1, f.get(0).get("input_state").asInt());
        assertEquals("a".repeat(CHUNK - 1) + "\n", f.get(0).get("content_raw").asText());

        assertEquals("append", f.get(1).get("input_mode").asText());
        assertEquals(1, f.get(1).get("input_state").asInt());
        assertEquals(1, f.get(1).get("index").asInt());
        assertEquals("b".repeat(CHUNK - 1) + "\n", f.get(1).get("content_raw").asText());

        assertEquals("append", f.get(2).get("input_mode").asText());
        assertEquals(10, f.get(2).get("input_state").asInt());
        assertEquals(2, f.get(2).get("index").asInt());
        assertEquals("c".repeat(400) + "\n", f.get(2).get("content_raw").asText());

        StringBuilder reassembled = new StringBuilder();
        for (JsonNode node : f) {
            reassembled.append(node.get("content_raw").asText());
        }
        assertEquals(text, reassembled.toString(), "replace 首片 + append 增量应拼回原文");
        for (int i = 1; i < f.size(); i++) {
            assertEquals("append", f.get(i).get("input_mode").asText(), "首片之后不能再出现 replace");
        }
    }

    /** 空文本：一帧 replace + state=10 收尾（此前没下发过内容，前缀约束天然满足）。 */
    @Test
    void emptyTextSendsSingleReplaceFinish() {
        FakeTransport t = new FakeTransport();
        c2c(t).streamText("U1", "M1", "");

        assertEquals(1, t.requests.size());
        JsonNode f = t.frames().get(0);
        assertEquals("replace", f.get("input_mode").asText());
        assertEquals(10, f.get("input_state").asInt());
        assertEquals(0, f.get("index").asInt());
        assertEquals("", f.get("content_raw").asText());
    }

    @Test
    void messagingStreamTextMatchesC2c() {
        String text = "x".repeat(CHUNK - 1) + "\n" + "y";
        FakeTransport t = new FakeTransport();
        messaging(t).streamText("U1", "M1", text);

        List<JsonNode> f = t.frames();
        assertEquals(2, f.size());
        assertEquals("replace", f.get(0).get("input_mode").asText());
        assertEquals("append", f.get(1).get("input_mode").asText());
        assertEquals(10, f.get(1).get("input_state").asInt());
        assertEquals("y\n", f.get(1).get("content_raw").asText());

        FakeTransport empty = new FakeTransport();
        messaging(empty).streamText("U1", "M1", null);
        assertEquals(1, empty.requests.size());
        assertEquals("replace", empty.frames().get(0).get("input_mode").asText());
        assertEquals(10, empty.frames().get(0).get("input_state").asInt());
    }

    /** 首片没有 stream_msg_id 时不能继续发（否则每片都会被当成新流）。 */
    @Test
    void missingStreamIdFailsFast() {
        FakeTransport t = new FakeTransport();
        t.dropStreamId = true;
        assertThrows(RuntimeException.class, () -> c2c(t).streamText("U1", "M1", "y".repeat(CHUNK + 10)));
        assertEquals(1, t.requests.size(), "拿到 id 之前不应继续发续片");
    }

    @Test
    void suggestionsEndAtState20InsteadOfState10() {
        FakeTransport t = new FakeTransport();
        c2c(t).streamText("U1", "M1", "hello", SuggestPrompt.list("继续", "总结"));

        List<JsonNode> f = t.frames();
        assertEquals(2, f.size());
        assertEquals(1, f.get(0).get("input_state").asInt());
        assertEquals("append", f.get(1).get("input_mode").asText());
        assertEquals(20, f.get(1).get("input_state").asInt());
        assertEquals("", f.get(1).get("content_raw").asText());
        assertEquals(2, f.get(1).get("suggest_prompt").size());
        assertEquals("继续", f.get(1).get("suggest_prompt").get(0).get("text").asText());
        for (JsonNode node : f) {
            assertTrue(node.get("content_raw").asText().endsWith("\n")
                    || node.get("input_state").asInt() == 20);
        }
    }
}
