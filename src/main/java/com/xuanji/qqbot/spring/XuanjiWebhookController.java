package com.xuanji.qqbot.spring;

import com.xuanji.qqbot.json.Json;
import com.xuanji.qqbot.log.LogDomain;
import com.xuanji.qqbot.log.SdkLog;
import com.xuanji.qqbot.webhook.WebhookCodec;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * QQ 机器人 Webhook 入口处理器（多机器人）。
 * <p>
 * HTTP 挂载由 {@code XuanjiWebhookAutoConfiguration} 按每台 webhook 机器人的回调路径注册；
 * 处理时按 {@code X-Bot-Appid} 请求头定位机器人（验签用其 secret、事件投递到其总线）；
 * 头缺失且仅配置一个 webhook 机器人时自动使用它。
 */
public class XuanjiWebhookController {
    private static final Logger log = LoggerFactory.getLogger(XuanjiWebhookController.class);
    /** 回调请求体上限：平台事件报文远小于该值，超过即拒绝，避免未认证请求打满堆。 */
    private static final int MAX_BODY_BYTES = 1024 * 1024;

    private final BotRegistry registry;
    private final boolean allowValidation;
    private final boolean requireJsonContentType;
    private final boolean requireCallbackUa;
    private final int rateLimitQpm;
    private final java.util.Set<String> allowedIps;
    private final com.xuanji.qqbot.webhook.ReplayStore replayStore;
    private final Map<String, WebhookCodec> codecs = new ConcurrentHashMap<>();
    private final Map<String, java.util.Deque<Long>> rateBuckets = new ConcurrentHashMap<>();

    /**
     * @param registry        多机器人注册表
     * @param allowValidation 是否允许应答 op=13 回调地址验证；初始化完成后可关闭
     */
    public XuanjiWebhookController(BotRegistry registry, boolean allowValidation) {
        this(registry, allowValidation, true, false, 0, java.util.Set.of(), null);
    }

    /**
     * @param registry            多机器人注册表
     * @param allowValidation     是否允许 op=13
     * @param requireJsonContentType 是否要求 application/json
     * @param requireCallbackUa   是否要求 QQBot-Callback UA
     * @param rateLimitQpm        每机器人每分钟回调上限；0=不限
     * @param allowedIps          允许的来源 IP；空=不限
     * @param replayStore         跨实例防重放存储；null 使用内存
     */
    public XuanjiWebhookController(BotRegistry registry, boolean allowValidation,
                                   boolean requireJsonContentType, boolean requireCallbackUa,
                                   int rateLimitQpm, java.util.Set<String> allowedIps,
                                   com.xuanji.qqbot.webhook.ReplayStore replayStore) {
        this.registry = registry;
        this.allowValidation = allowValidation;
        this.requireJsonContentType = requireJsonContentType;
        this.requireCallbackUa = requireCallbackUa;
        this.rateLimitQpm = Math.max(0, rateLimitQpm);
        this.allowedIps = allowedIps == null ? java.util.Set.of() : java.util.Set.copyOf(allowedIps);
        this.replayStore = replayStore;
    }

    /**
     * Webhook 统一处理（仅接受 POST）。
     *
     * @param request  HTTP 请求（含验签头）
     * @param response 响应
     */
    public void service(HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            response.setStatus(405);
            return;
        }
        if (requireJsonContentType) {
            String contentType = request.getContentType();
            if (contentType == null
                    || !contentType.toLowerCase(java.util.Locale.ROOT).startsWith("application/json")) {
                response.setStatus(415);
                return;
            }
        }
        if (requireCallbackUa) {
            String ua = request.getHeader("User-Agent");
            if (ua == null || !ua.contains("QQBot-Callback")) {
                response.setStatus(403);
                return;
            }
        }
        if (!allowedIps.isEmpty() && !allowedIps.contains(request.getRemoteAddr())) {
            log.warn("[xuanji] webhook 来源 IP 不在白名单: {}", request.getRemoteAddr());
            response.setStatus(403);
            return;
        }
        if (request.getContentLengthLong() > MAX_BODY_BYTES) {
            response.setStatus(413);
            return;
        }
        String signature = request.getHeader("X-Signature-Ed25519");
        String timestamp = request.getHeader("X-Signature-Timestamp");
        String botAppid = request.getHeader("X-Bot-Appid");
        byte[] rawBody = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
        if (rawBody.length > MAX_BODY_BYTES) {
            response.setStatus(413);
            return;
        }

        BotRegistry.Entry entry = resolveBot(botAppid);
        if (entry == null) {
            log.warn("[xuanji] webhook 无匹配机器人 appid={}", botAppid);
            response.setStatus(404);
            return;
        }
        WebhookCodec codec = codecs.computeIfAbsent(entry.appId(),
                k -> WebhookCodec.of(entry.appSecret(), replayStore));
        if (!rateAllowed(entry.appId())) {
            log.warn("[{}][webhook] 回调超过本地限流 {} qpm", entry.tag(), rateLimitQpm);
            response.setStatus(429);
            return;
        }

        // op=13 回调地址验证：
        //   1. 必须显式带 X-Bot-Appid（官方请求一定带），不能靠"仅一台 webhook"兜底；
        //   2. 必须显式开启 allow-validation（初始化完成后可关闭）；
        //   3. plain_token/event_ts 由 WebhookCodec 做格式与新鲜度校验，避免签名预言机。
        if (codec.isValidation(rawBody)) {
            if (botAppid == null || botAppid.isBlank()) {
                log.warn("[{}][webhook] op=13 缺少 X-Bot-Appid，已拒绝", entry.tag());
                response.setStatus(400);
                return;
            }
            if (!allowValidation) {
                log.warn("[{}][webhook] op=13 已关闭（xuanji.webhook.allow-validation=false）", entry.tag());
                response.setStatus(403);
                return;
            }
            Map<String, String> resp;
            try {
                resp = codec.validationResponse(rawBody);
            } catch (IllegalArgumentException e) {
                log.warn("[{}][webhook] op=13 参数非法: {}", entry.tag(), e.getMessage());
                response.setStatus(400);
                return;
            }
            log.info("[{}][webhook] 回调地址验证通过", entry.tag());
            writeJson(response, 200, resp);
            return;
        }
        // Ed25519 验签：普通事件必须先验签，再解析/分发；verifyOnce 额外拒绝窗口内重放
        if (!codec.verifyOnce(signature, timestamp, rawBody)) {
            log.warn("[{}][webhook] 验签失败或重放 path={}", entry.tag(), request.getRequestURI());
            response.setStatus(401);
            return;
        }
        // 分发到该机器人自己的事件总线（原始报文统一在 Events 打印，受 logRawPayload 控制）
        try {
            codec.dispatch(rawBody, entry.bot().events());
        } catch (RuntimeException e) {
            // 兜底：分发异常不能让平台收到 5xx（否则会重推并可能重复处理），照常回 ACK
            SdkLog.of(log, LogDomain.HOOK, entry.tag())
                    .exception(e)
                    .error("webhook 事件分发");
        }
        writeJson(response, 200, WebhookCodec.callbackAck());
    }

    private boolean rateAllowed(String appId) {
        if (rateLimitQpm <= 0) {
            return true;
        }
        long now = System.currentTimeMillis();
        long cutoff = now - 60_000L;
        java.util.Deque<Long> window = rateBuckets.computeIfAbsent(appId,
                k -> new java.util.concurrent.ConcurrentLinkedDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && window.peekFirst() <= cutoff) {
                window.pollFirst();
            }
            if (window.size() >= rateLimitQpm) {
                return false;
            }
            window.addLast(now);
            return true;
        }
    }

    private static void writeJson(HttpServletResponse response, int status, Object body) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getOutputStream().write(Json.writeBytes(body));
        response.getOutputStream().flush();
    }

    private BotRegistry.Entry resolveBot(String headerAppid) {
        BotRegistry.Entry e = registry.byAppId(headerAppid);
        if (e != null && e.isWebhook()) {
            return e;
        }
        List<BotRegistry.Entry> hooks = registry.byMode("webhook");
        return hooks.size() == 1 ? hooks.get(0) : null;
    }
}
