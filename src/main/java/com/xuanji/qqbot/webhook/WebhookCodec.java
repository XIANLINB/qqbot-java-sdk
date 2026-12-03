package com.xuanji.qqbot.webhook;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.xuanji.qqbot.event.Events;
import com.xuanji.qqbot.json.Json;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Webhook 编解码。
 * <p>
 * 官方「Webhook 方式」：管理端配置回调地址（80/443/8080/8443）。
 * 验签：X-Signature-Ed25519 + X-Signature-Timestamp，内容为 timestamp+body。
 * 收事件后回 {"op":12}；地址验证为 op=13。
 */
public final class WebhookCodec {
    private final String appSecret;
    /** 跨实例重放存储；null 使用内置内存表 */
    private final ReplayStore replayStore;
    /** 已用过的签名（timestamp+signature），用于窗口内防重放 */
    private final Map<String, Long> usedSignatures = new ConcurrentHashMap<>();
    private static final int MAX_USED_SIGNATURES = 20_000;

    /**
     * 回调时间戳容差：请求时间与当前时间相差超过 ±10 分钟即视为过期/重放，直接拒绝。
     */
    private static final long TIMESTAMP_TOLERANCE_SECONDS = 600;

    /**
     * op=13 允许的 plain_token 字符集。
     * <p>
     * 官方示例为 20 位字母数字。这里刻意拒绝花括号、引号、冒号、逗号等 JSON 结构字符，
     * 因为平台对 op=13 不做签名，而签名内容正是 {@code event_ts + plain_token}；
     * 若不限制，任何能访问回调地址的人都能让服务端为「一段任意事件 JSON」签名，
     * 再用同一签名伪造 op=0 事件。限制字符集后，plain_token 不可能是一段合法事件 JSON，
     * 从而阻断签名预言机。
     */
    private static final Pattern PLAIN_TOKEN_PATTERN =
            Pattern.compile("[A-Za-z0-9._~+/=-]{8,128}");

    /** event_ts 允许的位数（秒级 10 位 / 毫秒级 13 位）。 */
    private static final int EVENT_TS_MIN_LENGTH = 10;
    private static final int EVENT_TS_MAX_LENGTH = 13;

    private WebhookCodec(String appSecret) {
        this(appSecret, null);
    }

    private WebhookCodec(String appSecret, ReplayStore replayStore) {
        this.appSecret = appSecret;
        this.replayStore = replayStore;
    }

    /**
     * @param appSecret AppSecret
     * @return 编解码器
     */
    public static WebhookCodec of(String appSecret) {
        return new WebhookCodec(appSecret);
    }

    /**
     * @param appSecret   AppSecret
     * @param replayStore 跨实例防重放存储；null 使用内存表
     * @return 编解码器
     */
    public static WebhookCodec of(String appSecret, ReplayStore replayStore) {
        return new WebhookCodec(appSecret, replayStore);
    }

    /**
     * @param rawBody 原始 Body
     * @return 是否 op=13 回调验证
     */
    public boolean isValidation(byte[] rawBody) {
        JsonNode node = parse(rawBody);
        return node != null && node.path("op").asInt(-1) == 13;
    }

    /**
     * 构造 op=13 验证响应（plain_token + hex signature）。
     * <p>
     * <b>安全约束</b>：平台对 op=13 请求本身不签名，而服务端会用 AppSecret 对其
     * {@code event_ts + plain_token} 签名。若不校验输入，就变成公开的 Ed25519 签名预言机，
     * 攻击者可拿到「任意事件 JSON」的合法签名，再伪造 op=0 事件。因此这里强制：
     * <ul>
     *   <li>{@code plain_token} 只能是 8~128 位安全字符（不能是 JSON）；</li>
     *   <li>{@code event_ts} 必须是 10~13 位数字，且在 ±10 分钟窗口内；</li>
     *   <li>字段缺失、格式不符、时间过期一律抛 {@link IllegalArgumentException}。</li>
     * </ul>
     *
     * @param rawBody 原始 Body
     * @return 响应字段
     */
    public Map<String, String> validationResponse(byte[] rawBody) {
        JsonNode root = parse(rawBody);
        if (root == null) {
            throw new IllegalArgumentException("validation payload is not valid json");
        }
        JsonNode d = root.path("d");
        String plainToken = d.path("plain_token").asText(null);
        String eventTs = d.path("event_ts").asText(null);
        if (plainToken == null || eventTs == null) {
            throw new IllegalArgumentException("validation payload missing plain_token/event_ts");
        }
        if (!PLAIN_TOKEN_PATTERN.matcher(plainToken).matches()) {
            throw new IllegalArgumentException("validation plain_token has illegal format");
        }
        long ts = parseEventTs(eventTs);
        long now = System.currentTimeMillis() / 1000L;
        if (!isFresh(ts, now)) {
            throw new IllegalArgumentException("validation event_ts is stale");
        }
        byte[] msg = (eventTs + plainToken).getBytes(StandardCharsets.UTF_8);
        byte[] sig = Ed25519.sign(appSecret, msg);
        Map<String, String> resp = new LinkedHashMap<>();
        resp.put("plain_token", plainToken);
        resp.put("signature", HexFormat.of().formatHex(sig));
        return resp;
    }

    private static boolean isFresh(long ts, long now) {
        // 不用 Math.abs(now - ts)：极端 long 会溢出，导致窗口判断被绕过。
        return ts >= now - TIMESTAMP_TOLERANCE_SECONDS
                && ts <= now + TIMESTAMP_TOLERANCE_SECONDS;
    }

    private static long parseEventTs(String eventTs) {
        String s = eventTs.trim();
        if (s.length() < EVENT_TS_MIN_LENGTH || s.length() > EVENT_TS_MAX_LENGTH) {
            throw new IllegalArgumentException("validation event_ts has illegal length");
        }
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) {
                throw new IllegalArgumentException("validation event_ts is not numeric");
            }
        }
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("validation event_ts is out of range", e);
        }
    }

    /**
     * Ed25519 验签。
     *
     * @param signatureHex X-Signature-Ed25519
     * @param timestamp    X-Signature-Timestamp
     * @param rawBody      原始 Body
     * @return 是否通过
     */
    public boolean verify(String signatureHex, String timestamp, byte[] rawBody) {
        if (signatureHex == null || signatureHex.isBlank() || timestamp == null || rawBody == null) {
            return false;
        }
        long ts;
        try {
            ts = Long.parseLong(timestamp.trim());
        } catch (NumberFormatException e) {
            return false;
        }
        long now = System.currentTimeMillis() / 1000L;
        if (!isFresh(ts, now)) {
            return false;
        }
        byte[] sig;
        try {
            sig = HexFormat.of().parseHex(signatureHex.trim());
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (sig.length != 64) {
            return false;
        }
        byte[] msg = concat(timestamp.getBytes(StandardCharsets.UTF_8), rawBody);
        return Ed25519.verifyWithSecret(appSecret, msg, sig);
    }

    /**
     * 验签 + 窗口内防重放：同一 timestamp + signature 只接受一次。
     * <p>
     * 平台在 10 分钟窗口内重放同一请求时，签名本身仍然合法；HTTP 层配合此方法拒绝。
     *
     * @param signatureHex 签名
     * @param timestamp    时间戳
     * @param rawBody      原始 Body
     * @return 是否首次且验签通过
     */
    public boolean verifyOnce(String signatureHex, String timestamp, byte[] rawBody) {
        if (!verify(signatureHex, timestamp, rawBody)) {
            return false;
        }
        String key = timestamp.trim() + ":" + signatureHex.trim();
        if (replayStore != null) {
            return replayStore.markIfNew(key, TIMESTAMP_TOLERANCE_SECONDS * 1000L);
        }
        long now = System.currentTimeMillis();
        if (usedSignatures.size() > MAX_USED_SIGNATURES) {
            long cutoff = now - TIMESTAMP_TOLERANCE_SECONDS * 1000L;
            usedSignatures.entrySet().removeIf(e -> e.getValue() < cutoff);
        }
        Long previous = usedSignatures.putIfAbsent(key, now);
        return previous == null;
    }

    /**
     * 解析并分发事件。原始完整信封随事件转交，由 Events 统一打印（受 logRawPayload 控制）。
     *
     * @param rawBody 原始 Body（须已验签）
     * @param events  事件总线
     * @return 事件类型名或 OPxx
     */
    public String dispatch(byte[] rawBody, Events events) {
        JsonNode root = parse(rawBody);
        if (root == null) {
            return null;
        }
        int op = root.path("op").asInt(-1);
        if (op == 12 || op == 13) {
            return "OP" + op;
        }
        if (op != 0) {
            return "OP" + op;
        }
        String t = root.path("t").asText(null);
        String id = root.path("id").asText(null);
        JsonNode d = root.path("d");
        if (t != null) {
            events.dispatchEnvelope(t, d, id, root);
        }
        return t;
    }

    /**
     * @return {"op":12} HTTP Callback ACK
     */
    public static Map<String, Object> callbackAck() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("op", 12);
        return m;
    }

    private static JsonNode parse(byte[] rawBody) {
        if (rawBody == null || rawBody.length == 0) {
            return null;
        }
        try {
            return Json.mapper().readTree(rawBody);
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] r = new byte[a.length + b.length];
        System.arraycopy(a, 0, r, 0, a.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static final class Envelope {
        @JsonProperty("id")
        public String id;
        @JsonProperty("op")
        public int op;
        @JsonProperty("s")
        public Long s;
        @JsonProperty("t")
        public String t;
        @JsonProperty("d")
        public JsonNode d;
    }
}
