package com.xuanji.qqbot.webhook;

import com.xuanji.qqbot.event.Events;
import com.xuanji.qqbot.event.EventType;
import com.xuanji.qqbot.event.GroupAtMessageCreate;
import com.xuanji.qqbot.event.Subscriptions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Webhook 编解码：地址验证（op=13）、Ed25519 验签、事件分发、ACK。
 * <p>
 * 这是 webhook 多租户接入的命脉——签名过不去事件就进不来，分发错了事件就落不到插件。
 */
class WebhookCodecTest {

    private static final String SECRET = "test-secret-32-bytes-aaaaaaaaaaaaaaa";

    private static byte[] body(String json) {
        return json.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void detectsValidationRequest() {
        WebhookCodec codec = WebhookCodec.of(SECRET);
        assertTrue(codec.isValidation(body("{\"op\":13,\"d\":{\"plain_token\":\"p\",\"event_ts\":\"1\"}}")));
        assertFalse(codec.isValidation(body("{\"op\":0,\"t\":\"READY\",\"d\":{}}")));
        assertFalse(codec.isValidation(body("not-json")));
    }

    /** op=13 验证响应：plain_token 原样回显 + 对 event_ts+plain_token 的签名。 */
    @Test
    void validationResponseIsVerifiable() {
        WebhookCodec codec = WebhookCodec.of(SECRET);
        String plain = "Arq0D5A61EgUu4OxUvOp";
        String ts = String.valueOf(System.currentTimeMillis() / 1000L);
        Map<String, String> resp = codec.validationResponse(
                body("{\"op\":13,\"d\":{\"plain_token\":\"" + plain + "\",\"event_ts\":\"" + ts + "\"}}"));
        assertEquals(plain, resp.get("plain_token"));
        assertNotNull(resp.get("signature"));
        byte[] sig = HexFormat.of().parseHex(resp.get("signature"));
        assertTrue(Ed25519.verifyWithSecret(SECRET,
                (ts + plain).getBytes(StandardCharsets.UTF_8), sig), "验证响应的签名应可被同一 secret 验签");
    }

    /**
     * 安全回归：不能把任意事件 JSON 当作 plain_token 让服务端签名。
     * 否则攻击者可用 op=13 取得「timestamp + 伪造事件体」的合法签名，再伪造 op=0 事件。
     */
    @Test
    void validationRejectsJsonLikePlainToken() {
        WebhookCodec codec = WebhookCodec.of(SECRET);
        String ts = String.valueOf(System.currentTimeMillis() / 1000L);
        String forged = "{\"op\":0,\"t\":\"GROUP_AT_MESSAGE_CREATE\",\"d\":{\"content\":\"pwn\"}}";
        String json = com.xuanji.qqbot.json.Json.write(Map.of("op", 13,
                "d", Map.of("plain_token", forged, "event_ts", ts)));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> codec.validationResponse(body(json)));
    }

    @Test
    void validationRejectsStaleTimestamp() {
        WebhookCodec codec = WebhookCodec.of(SECRET);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> codec.validationResponse(
                        body("{\"op\":13,\"d\":{\"plain_token\":\"Arq0D5A61EgUu4OxUvOp\",\"event_ts\":\"1725442341\"}}")));
    }

    @Test
    void missingValidationFieldsThrow() {
        WebhookCodec codec = WebhookCodec.of(SECRET);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> codec.validationResponse(body("{\"op\":13,\"d\":{}}")));
    }

    @Test
    void verifyAcceptsValidSignatureAndRejectsTamper() {
        WebhookCodec codec = WebhookCodec.of(SECRET);
        String ts = String.valueOf(System.currentTimeMillis() / 1000L);
        byte[] raw = body("{\"op\":0,\"t\":\"READY\",\"d\":{}}");
        byte[] sig = Ed25519.sign(SECRET, concat(ts.getBytes(StandardCharsets.UTF_8), raw));
        String hex = HexFormat.of().formatHex(sig);

        assertTrue(codec.verify(hex, ts, raw), "合法签名应通过");
        assertFalse(codec.verify(hex, ts, body("{\"op\":0,\"t\":\"READY\",\"d\":{\"x\":1}}")), "篡改内容应拒绝");
        assertFalse(codec.verify(hex, "1", raw), "过期时间戳应拒绝");
        assertFalse(codec.verify("zz", ts, raw), "非法 hex 应拒绝");
        assertFalse(codec.verify(null, ts, raw), "缺签名应拒绝");
    }

    @Test
    void verifyOnceRejectsReplayWithinWindow() {
        WebhookCodec codec = WebhookCodec.of(SECRET);
        String ts = String.valueOf(System.currentTimeMillis() / 1000L);
        byte[] raw = body("{\"op\":0,\"t\":\"READY\",\"d\":{}}");
        String hex = HexFormat.of().formatHex(
                Ed25519.sign(SECRET, concat(ts.getBytes(StandardCharsets.UTF_8), raw)));
        assertTrue(codec.verifyOnce(hex, ts, raw));
        assertFalse(codec.verifyOnce(hex, ts, raw), "同一签名重放应被拒绝");
        assertTrue(codec.verify(hex, ts, raw), "纯验签仍保持无状态");
    }

    @Test
    void verifyOnceUsesExternalReplayStore() {
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        ReplayStore store = (key, ttl) -> calls.getAndIncrement() == 0;
        WebhookCodec codec = WebhookCodec.of(SECRET, store);
        String ts = String.valueOf(System.currentTimeMillis() / 1000L);
        byte[] raw = body("{\"op\":0,\"t\":\"READY\",\"d\":{}}");
        String hex = HexFormat.of().formatHex(
                Ed25519.sign(SECRET, concat(ts.getBytes(StandardCharsets.UTF_8), raw)));
        assertTrue(codec.verifyOnce(hex, ts, raw));
        assertFalse(codec.verifyOnce(hex, ts, raw));
        assertEquals(2, calls.get());
    }

    /** 分发链路：op=0 的真实事件要落到事件总线。 */
    @Test
    void dispatchDeliversToEventBus() {
        WebhookCodec codec = WebhookCodec.of(SECRET);
        Events events = new Events(Runnable::run, new Subscriptions());
        List<String> seen = new ArrayList<>();
        events.on(GroupAtMessageCreate.class, e -> seen.add(e.content()));

        String type = codec.dispatch(
                body("{\"op\":0,\"id\":\"E1\",\"t\":\"GROUP_AT_MESSAGE_CREATE\","
                        + "\"d\":{\"id\":\"M1\",\"group_openid\":\"G1\",\"content\":\"签到\"}}"), events);
        assertEquals(EventType.GROUP_AT_MESSAGE_CREATE, type);
        assertEquals(List.of("签到"), seen, "事件应送达监听器");
    }

    @Test
    void dispatchReturnsOpForNonDispatchFrames() {
        WebhookCodec codec = WebhookCodec.of(SECRET);
        Events events = new Events(Runnable::run, new Subscriptions());
        assertEquals("OP12", codec.dispatch(body("{\"op\":12}"), events));
        assertEquals("OP13", codec.dispatch(body("{\"op\":13}"), events));
        assertEquals(null, codec.dispatch(body("garbage"), events));
        // 非 0/12/13 的 op 直接返回，不进入事件总线
        assertEquals("OP7", codec.dispatch(body("{\"op\":7}"), events));
    }

    @Test
    void callbackAckShape() {
        Map<String, Object> ack = WebhookCodec.callbackAck();
        assertEquals(12, ack.get("op"));
    }

    @Test
    void dispatchPassesEnvelopeIdAndRawPayload() {
        WebhookCodec codec = WebhookCodec.of(SECRET);
        Events events = new Events(Runnable::run, new Subscriptions());
        AtomicReference<String> gotId = new AtomicReference<>();
        events.on(GroupAtMessageCreate.class, e -> gotId.set(e.eventId()));
        codec.dispatch(body("{\"op\":0,\"id\":\"ENVELOPE-9\",\"t\":\"GROUP_AT_MESSAGE_CREATE\","
                + "\"d\":{\"id\":\"M1\",\"group_openid\":\"G1\",\"content\":\"hi\"}}"), events);
        assertEquals("ENVELOPE-9", gotId.get(), "信封 id 应传给事件（被动回复 event_id 依赖它）");
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] r = new byte[a.length + b.length];
        System.arraycopy(a, 0, r, 0, a.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }
}
