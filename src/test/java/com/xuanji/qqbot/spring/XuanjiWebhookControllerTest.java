package com.xuanji.qqbot.spring;

import com.xuanji.qqbot.Bot;
import com.xuanji.qqbot.webhook.Ed25519;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Webhook 本地限流的顺序：<b>验签通过之后</b>才计数，
 * 未认证流量（扫描器、伪造回调）因此不能挤占真实回调的配额；触发限流要回 429 + Retry-After。
 */
class XuanjiWebhookControllerTest {

    private static final String APP_ID = "100";
    private static final String SECRET = "test-secret";

    @Test
    void unauthenticatedTrafficDoesNotConsumeRateLimitQuota() throws Exception {
        try (Bot bot = Bot.builder().appId(APP_ID).appSecret(SECRET)
                .eventExecutor(Runnable::run).build()) {
            BotRegistry registry = new BotRegistry();
            registry.register(new BotRegistry.Entry(
                    "b1", APP_ID, "webhook", bot, 0L, SECRET, "/hook"));
            // 每机器人每分钟只放 1 条
            XuanjiWebhookController controller = new XuanjiWebhookController(
                    registry, true, false, false, 1, Set.of(), null);

            byte[] forged = eventBody("env-forged").getBytes(StandardCharsets.UTF_8);
            String ts = String.valueOf(System.currentTimeMillis() / 1000L);
            for (int i = 0; i < 5; i++) {
                FakeResponse resp = new FakeResponse();
                controller.service(request(Map.of(
                        "X-Bot-Appid", APP_ID,
                        "X-Signature-Ed25519", "00".repeat(64),
                        "X-Signature-Timestamp", ts), forged), resp.proxy());
                assertEquals(401, resp.status, "伪造签名必须 401，且不能占用限流配额");
            }

            // 配额没被未认证流量吃掉：第一条合法回调照常放行
            FakeResponse first = new FakeResponse();
            controller.service(signedRequest(eventBody("env-1"), ts), first.proxy());
            assertEquals(200, first.status, "未认证流量不该挤掉合法回调用量");

            // 第二条合法回调才触发本地限流，并带 Retry-After
            FakeResponse second = new FakeResponse();
            controller.service(signedRequest(eventBody("env-2"), ts), second.proxy());
            assertEquals(429, second.status);
            String retryAfter = second.headers.get("Retry-After");
            assertNotNull(retryAfter, "429 必须带 Retry-After");
            assertTrue(Long.parseLong(retryAfter) >= 1L);
        }
    }

    private static String eventBody(String envelopeId) {
        return "{\"op\":0,\"t\":\"GROUP_AT_MESSAGE_CREATE\",\"id\":\"" + envelopeId + "\",\"d\":{"
                + "\"id\":\"MSG-" + envelopeId + "\","
                + "\"author\":{\"member_openid\":\"M1\",\"username\":\"u\",\"bot\":false},"
                + "\"content\":\"hello\",\"group_openid\":\"G1\",\"message_type\":0}}";
    }

    private static HttpServletRequest signedRequest(String body, String timestamp) {
        byte[] raw = body.getBytes(StandardCharsets.UTF_8);
        String signature = HexFormat.of().formatHex(Ed25519.sign(
                SECRET, concat(timestamp.getBytes(StandardCharsets.UTF_8), raw)));
        return request(Map.of(
                "X-Bot-Appid", APP_ID,
                "X-Signature-Ed25519", signature,
                "X-Signature-Timestamp", timestamp), raw);
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = new byte[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private static HttpServletRequest request(Map<String, String> headers, byte[] body) {
        return (HttpServletRequest) Proxy.newProxyInstance(
                XuanjiWebhookControllerTest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getMethod" -> "POST";
                    case "getContentType" -> "application/json";
                    case "getHeader" -> headers.get((String) args[0]);
                    case "getRemoteAddr" -> "127.0.0.1";
                    case "getContentLengthLong" -> (long) body.length;
                    case "getRequestURI" -> "/hook";
                    case "getInputStream" -> new ByteArrayServletInputStream(body);
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "FakeHttpServletRequest";
                    default -> null;
                });
    }

    private static final class ByteArrayServletInputStream extends ServletInputStream {
        private final ByteArrayInputStream in;

        ByteArrayServletInputStream(byte[] body) {
            this.in = new ByteArrayInputStream(body);
        }

        @Override
        public int read() {
            return in.read();
        }

        @Override
        public boolean isFinished() {
            return in.available() == 0;
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public void setReadListener(ReadListener listener) {
            // 同步读取，不需要回调
        }
    }

    private static final class FakeResponse {
        private int status = 200;
        private final Map<String, String> headers = new LinkedHashMap<>();
        private final ByteArrayOutputStream body = new ByteArrayOutputStream();

        HttpServletResponse proxy() {
            ServletOutputStream out = new ServletOutputStream() {
                @Override
                public void write(int b) {
                    body.write(b);
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setWriteListener(WriteListener listener) {
                    // 同步写出
                }
            };
            return (HttpServletResponse) Proxy.newProxyInstance(
                    XuanjiWebhookControllerTest.class.getClassLoader(),
                    new Class<?>[]{HttpServletResponse.class},
                    (p, method, args) -> switch (method.getName()) {
                        case "setStatus" -> {
                            status = (Integer) args[0];
                            yield null;
                        }
                        case "setHeader" -> {
                            headers.put((String) args[0], (String) args[1]);
                            yield null;
                        }
                        case "getHeader" -> headers.get((String) args[0]);
                        case "setContentType" -> null;
                        case "getOutputStream" -> out;
                        case "hashCode" -> System.identityHashCode(p);
                        case "equals" -> p == args[0];
                        case "toString" -> "FakeHttpServletResponse";
                        default -> null;
                    });
        }
    }
}
