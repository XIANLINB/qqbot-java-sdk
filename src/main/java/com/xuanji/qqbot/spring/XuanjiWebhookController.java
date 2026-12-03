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
    private final Map<String, WebhookCodec> codecs = new ConcurrentHashMap<>();

    /**
     * @param registry        多机器人注册表
     * @param allowValidation 是否允许应答 op=13 回调地址验证；初始化完成后可关闭
     */
    public XuanjiWebhookController(BotRegistry registry, boolean allowValidation) {
        this.registry = registry;
        this.allowValidation = allowValidation;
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
                k -> WebhookCodec.of(entry.appSecret()));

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
        // Ed25519 验签：普通事件必须先验签，再解析/分发
        if (!codec.verify(signature, timestamp, rawBody)) {
            log.warn("[{}][webhook] 验签失败 path={}", entry.tag(), request.getRequestURI());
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
