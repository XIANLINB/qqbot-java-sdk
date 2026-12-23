package com.xuanji.qqbot.http;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.xuanji.qqbot.exception.ApiException;
import com.xuanji.qqbot.exception.AuthException;
import com.xuanji.qqbot.exception.ErrorCodes;
import com.xuanji.qqbot.exception.RateLimitException;
import com.xuanji.qqbot.log.LogDomain;
import com.xuanji.qqbot.log.SdkLog;
import com.xuanji.qqbot.json.Json;
import com.xuanji.qqbot.model.message.ArkMsg;
import com.xuanji.qqbot.model.message.ImageTextCard;
import com.xuanji.qqbot.model.message.PostMessage;
import com.xuanji.qqbot.model.message.StreamMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 带 access_token 鉴权的 OpenAPI 调用器。
 * <p>
 * 统一处理：Header {@code Authorization: QQBot {ACCESS_TOKEN}}、
 * 成功/失败响应解析（err_code / trace_id）、429 映射。
 * <p>
 * 同时是所有动作的统一日志出口（与事件侧 {@code Events.dispatchEnvelope} 的 [IN] 对称）：
 * 发送前打 [OUT] 请求日志（动作中文名/来源/对象/类型/内容预览），
 * 失败打 WARN，响应原始报文受 {@code rawPayloadSupplier} 开关控制。
 */
public final class ApiCall {
    private static final Logger log = LoggerFactory.getLogger(ApiCall.class);
    /**
     * 明确的「token 失效，换票可解」错误码。
     * <p>
     * 官方的鉴权类错误码里，绝大多数是配置问题（100007 AppID 无效、100016 appId/secret 错、
     * 11251/11261 缺 appid）或接口权限问题（交给 PermissionException），换票只会白白打 token 端点。
     */
    private static final java.util.Set<Integer> TOKEN_INVALID_CODES =
            java.util.Set.of(11243, 11244, 40011027);

    private final Transport transport;
    private final URI baseUri;
    private final Supplier<String> tokenSupplier;
    /** 机器人标识（方式/appId/名称），读自 Bot 的 Events */
    private final Supplier<String> botTagSupplier;
    /** 是否打印原始报文 */
    private final Supplier<Boolean> rawPayloadSupplier;
    /** 重试策略（默认不重试 POST） */
    private volatile RetryPolicy retryPolicy = RetryPolicy.defaults();
    /** 鉴权失败回调（用于让 TokenSource 失效缓存，下一次调用重新取票）；可为 null */
    private final Runnable authFailureHook;
    /** Bot 级日志配置；null 使用静态默认 */
    private final com.xuanji.qqbot.log.LogConfig logConfig;

    /**
     * @param transport     HTTP 传输
     * @param baseUri       OpenAPI 基址，默认 https://api.bot.qq.com
     * @param tokenSupplier 返回裸 access_token（不含 QQBot 前缀）
     */
    /**
     * @return 底层 HTTP 传输（预签名直传等非 OpenAPI 请求也走它，便于测试替身统一拦截）
     */
    public Transport transport() {
        return transport;
    }

    public ApiCall(Transport transport, URI baseUri, Supplier<String> tokenSupplier) {
        this(transport, baseUri, tokenSupplier, null, null, null);
    }

    /**
     * @param transport          HTTP 传输
     * @param baseUri            OpenAPI 基址
     * @param tokenSupplier      返回裸 access_token（不含 QQBot 前缀）
     * @param botTagSupplier     机器人标识，如 websocket/1905134745/落落；可 null
     * @param rawPayloadSupplier 是否打印响应原始报文；可 null
     */
    public ApiCall(Transport transport, URI baseUri, Supplier<String> tokenSupplier,
                   Supplier<String> botTagSupplier, Supplier<Boolean> rawPayloadSupplier) {
        this(transport, baseUri, tokenSupplier, botTagSupplier, rawPayloadSupplier, null);
    }

    /**
     * @param transport          HTTP 传输
     * @param baseUri            OpenAPI 基址
     * @param tokenSupplier      返回裸 access_token
     * @param botTagSupplier     机器人标识；可 null
     * @param rawPayloadSupplier 是否打印响应原始报文；可 null
     * @param authFailureHook    鉴权失败时回调（通常为 {@code tokenSource::invalidate}）；可 null
     */
    public ApiCall(Transport transport, URI baseUri, Supplier<String> tokenSupplier,
                   Supplier<String> botTagSupplier, Supplier<Boolean> rawPayloadSupplier,
                   Runnable authFailureHook) {
        this(transport, baseUri, tokenSupplier, botTagSupplier, rawPayloadSupplier,
                authFailureHook, null);
    }

    /**
     * @param transport          HTTP 传输
     * @param baseUri            OpenAPI 基址
     * @param tokenSupplier      返回裸 access_token
     * @param botTagSupplier     机器人标识；可 null
     * @param rawPayloadSupplier 是否打印响应原始报文；可 null
     * @param authFailureHook    鉴权失败回调；可 null
     * @param logConfig          Bot 级日志配置；null 使用静态默认
     */
    public ApiCall(Transport transport, URI baseUri, Supplier<String> tokenSupplier,
                   Supplier<String> botTagSupplier, Supplier<Boolean> rawPayloadSupplier,
                   Runnable authFailureHook, com.xuanji.qqbot.log.LogConfig logConfig) {
        this.transport = transport;
        this.baseUri = baseUri;
        this.tokenSupplier = tokenSupplier;
        this.botTagSupplier = botTagSupplier;
        this.rawPayloadSupplier = rawPayloadSupplier;
        this.authFailureHook = authFailureHook;
        this.logConfig = logConfig;
    }

    /**
     * GET 请求并反序列化。
     *
     * @param path 相对路径，如 /gateway
     * @param type 响应类型
     * @return 业务数据
     */
    public <T> T get(String path, Class<T> type) {
        return exchange("GET", path, null, type);
    }

    /**
     * POST JSON 请求并反序列化。
     *
     * @param path 相对路径
     * @param body 请求体对象（Jackson 序列化）
     * @param type 响应类型
     * @return 业务数据
     */
    public <T> T post(String path, Object body, Class<T> type) {
        return exchange("POST", path, body, type);
    }

    /**
     * DELETE 请求并反序列化。
     *
     * @param path 相对路径
     * @param type 响应类型
     * @return 业务数据
     */
    public <T> T delete(String path, Class<T> type) {
        return exchange("DELETE", path, null, type);
    }

    /**
     * PUT JSON 请求并反序列化。
     *
     * @param path 相对路径
     * @param body 请求体
     * @param type 响应类型
     * @return 业务数据
     */
    public <T> T put(String path, Object body, Class<T> type) {
        return exchange("PUT", path, body, type);
    }

    /**
     * PATCH JSON 请求并反序列化。
     *
     * @param path 相对路径
     * @param body 请求体
     * @param type 响应类型
     * @return 业务数据
     */
    public <T> T patch(String path, Object body, Class<T> type) {
        return exchange("PATCH", path, body, type);
    }

    /**
     * 通用 HTTP 调用。
     *
     * @param method HTTP 方法
     * @param path   相对路径
     * @param body   请求体；null 表示无 JSON body
     * @param type   响应类型
     * @return 业务数据
     */
    public <T> T exchange(String method, String path, Object body, Class<T> type) {
        String action = actionZh(method, path);
        int attempts = 1 + Math.max(0, retryPolicy.maxRetries());
        RuntimeException last = null;
        for (int i = 1; i <= attempts; i++) {
            SdkLog.Entry entry = SdkLog.of(log, LogDomain.OUT, botTag(), logConfig)
                    .field("目标", targetOf(path))
                    .field("内容", bodyDesc(body))
                    .field("尝试", i > 1 ? i + "/" + attempts : null);
            logRequest(method, path, action, body);
            long start = System.nanoTime();
            String tokenUsed = null;
            try {
                tokenUsed = tokenSupplier.get();
                Transport.RawResponse raw = exchangeRaw(method, path, body, tokenUsed);
                T result = decode(raw, type, method + " " + path);
                entry.http(raw.status()).cost(elapsedMs(start));
                appendResult(entry, result);
                entry.success(action);
                return result;
            } catch (ApiException e) {
                if (e instanceof AuthException) {
                    onAuthFailure(tokenUsed, e);
                }
                entry.http(e.httpStatus()).cost(elapsedMs(start))
                        .field("trace_id", e.traceId())
                        .errCode(e.errCode() == 0 ? null : e.errCode(), e.detail(), e.hint());
                if (i < attempts && retryPolicy.retryable(method, e)) {
                    last = e;
                    entry.warn(action + " 准备重试", "第 " + i + " 次失败，将退避后重试");
                    sleepBackoff(i, e);
                    continue;
                }
                if (e instanceof AuthException) {
                    entry.exception(e).error(action);
                } else {
                    entry.failed(action);
                }
                throw e;
            } catch (RuntimeException e) {
                entry.cost(elapsedMs(start)).exception(e);
                if (i < attempts && retryPolicy.retryable(method, e)) {
                    last = e;
                    entry.warn(action + " 准备重试", "第 " + i + " 次失败，将退避后重试");
                    sleepBackoff(i, e);
                    continue;
                }
                entry.error(action);
                throw e;
            }
        }
        throw last == null ? new IllegalStateException("重试循环异常结束") : last;
    }

    /**
     * @return 当前重试策略
     */
    public RetryPolicy retryPolicy() {
        return retryPolicy;
    }

    /**
     * 设置重试策略（null 表示沿用默认）。
     *
     * @param policy 策略
     */
    public void setRetryPolicy(RetryPolicy policy) {
        if (policy != null) {
            this.retryPolicy = policy;
        }
    }

    private void sleepBackoff(int attempt, RuntimeException failure) {
        long ms = retryPolicy.delayMs(attempt);
        if (failure instanceof RateLimitException rate && rate.retryAfterMillis() > 0) {
            // 优先遵守服务端建议，最多等 60s，避免恶意/异常响应把线程挂死
            ms = Math.min(rate.retryAfterMillis(), 60_000L);
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new com.xuanji.qqbot.exception.TransportException("重试等待被中断");
        }
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    /**
     * 把响应里的关键标识补进日志（msg_id / file_info / image_id 等）。
     */
    private static void appendResult(SdkLog.Entry entry, Object result) {
        if (result instanceof com.xuanji.qqbot.model.message.MessageIdResult r) {
            entry.field("msg_id", r.id()).field("ref_idx", r.refIdx());
        } else if (result instanceof com.xuanji.qqbot.model.message.StreamMessageResult r) {
            entry.field("stream_id", r.id());
        } else if (result instanceof com.xuanji.qqbot.model.media.FileInfo f) {
            entry.field("file_info", f.fileInfo()).field("ttl", f.ttl());
        } else if (result instanceof com.xuanji.qqbot.model.media.MediaUploadResult m) {
            entry.field("image_id", m.imageId()).field("media", m.url());
        } else if (result instanceof com.xuanji.qqbot.model.media.MediaPrepareResult p) {
            entry.field("upload_id", p.uploadId()).field("expires_in", p.expiresIn());
        } else if (result instanceof com.xuanji.qqbot.model.media.MediaImagePage page) {
            entry.field("total", page.total())
                    .field("本页", page.images() == null ? 0 : page.images().size());
        }
    }

    /**
     * 只发请求并返回原始响应（不解析业务体）。
     *
     * @param method HTTP 方法
     * @param path   相对路径
     * @param body   请求体或 null
     * @return 原始响应
     */
    public Transport.RawResponse exchangeRaw(String method, String path, Object body) {
        return exchangeRaw(method, path, body, tokenSupplier.get());
    }

    private Transport.RawResponse exchangeRaw(String method, String path, Object body, String accessToken) {
        URI uri = baseUri.resolve(path.startsWith("/") ? path : "/" + path);
        Map<String, String> headers = new LinkedHashMap<>();
        // 官方：Authorization: QQBot {ACCESS_TOKEN}
        headers.put("Authorization", "QQBot " + accessToken);
        byte[] payload = null;
        if (body != null) {
            payload = Json.writeBytes(body);
            headers.put("Content-Type", "application/json; charset=utf-8");
        } else if ("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method)) {
            headers.put("Content-Type", "application/json; charset=utf-8");
            payload = new byte[0];
        }
        if (rawPayload() && payload != null && payload.length > 0) {
            log.info("[RAW][OUT][{}][{}][请求] {}", botTag(), actionZh(method, path),
                    SdkLog.rawJson(new String(payload, java.nio.charset.StandardCharsets.UTF_8),
                            rawMaxLength()));
        }
        return transport.exchange(new Transport.RawRequest(method, uri, headers, payload));
    }

    /**
     * 打印 [OUT] 请求日志（统一出口，发送前输出，网络错误也有记录）。
     * <p>
     * 格式：[标识][OUT][动作中文名][来源=..][群ID/用户ID=..][类型][内容=..]
     */
    private void logRequest(String method, String path, String action, Object body) {
        if (!log.isDebugEnabled()) {
            return;
        }
        try {
            String desc = bodyDesc(body);
            String target = targetOf(path);
            log.debug("[{}][OUT] {} 请求{}{}", botTag(), action,
                    target.isEmpty() ? "" : "[" + target + "]",
                    desc.isEmpty() ? "" : " " + desc);
        } catch (RuntimeException e) {
            log.debug("[OUT] 日志构造失败", e);
        }
    }

    private String botTag() {
        return botTagSupplier == null ? "" : String.valueOf(botTagSupplier.get());
    }

    /**
     * 鉴权失败处理：只在「确实是当前 token 失效」时让缓存失效。
     * <p>
     * 三个收敛点：
     * <ol>
     *   <li>这些错误换票也没用（AppID/AppSecret 配错、接口权限、系统错误），不失效缓存；</li>
     *   <li>请求发出用的 token 已经和缓存的不是同一个（别的线程刚换过票），不失效缓存；</li>
     *   <li>连 token 都没取到（token 端点失败），没有可失效的对象。</li>
     * </ol>
     *
     * @param failedToken 本次请求实际使用的 token；取 token 就失败时为 null
     * @param failure     鉴权异常
     */
    private void onAuthFailure(String failedToken, ApiException failure) {
        if (authFailureHook == null || failedToken == null) {
            return;
        }
        if (!isTokenInvalid(failure)) {
            log.debug("[{}][OUT] 鉴权失败但不是 token 失效（err_code={}），保留 token 缓存",
                    botTag(), failure.errCode());
            return;
        }
        String current = currentTokenOrNull();
        if (current != null && !current.equals(failedToken)) {
            log.debug("[{}][OUT] 鉴权失败针对的是旧 token（缓存已刷新），不再失效",
                    botTag());
            return;
        }
        try {
            authFailureHook.run();
        } catch (RuntimeException e) {
            log.debug("[OUT] 鉴权失败回调异常，已忽略: {}", e.toString());
        }
    }

    /**
     * @param failure 鉴权异常
     * @return true 表示「换一张票就能解决」的 token 失效
     */
    static boolean isTokenInvalid(ApiException failure) {
        if (failure == null) {
            return false;
        }
        if (TOKEN_INVALID_CODES.contains(failure.errCode())) {
            return true;
        }
        // 没有 err_code 的纯 HTTP 401（decode 的兜底分支）：只可能是 token 本身失效
        return failure.errCode() == 0 && failure.httpStatus() == 401;
    }

    /** @return 当前缓存 token；取不到（token 端点故障/退避中）返回 null */
    private String currentTokenOrNull() {
        try {
            return tokenSupplier.get();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private boolean rawPayload() {
        return rawPayloadSupplier != null && Boolean.TRUE.equals(rawPayloadSupplier.get());
    }

    private int rawMaxLength() {
        return logConfig == null ? SdkLog.rawMaxLength() : logConfig.rawMaxLength();
    }

    /**
     * 请求体 → [来源][类型][内容=..] 描述；仅消息发送/流式/富媒体上传类有内容。
     */
    private static String bodyDesc(Object body) {
        if (body instanceof PostMessage p) {
            StringBuilder sb = new StringBuilder();
            sb.append(p.msgId() != null || p.eventId() != null ? "[来源=被动回复]" : "[来源=主动发送]");
            int code = p.msgType() == null ? -1 : p.msgType();
            sb.append('[').append(switch (code) {
                case 0 -> "文本";
                case 2 -> "Markdown";
                case 3 -> "Ark";
                case 6 -> "输入中";
                case 7 -> "富媒体";
                case 8 -> "图文卡片";
                default -> "消息";
            }).append(']');
            sb.append(preview(switch (code) {
                case 0 -> p.content();
                case 2 -> p.markdown() == null ? null : p.markdown().content();
                case 3 -> arkPreview(p.ark());
                case 7 -> p.media() == null ? null : p.media().fileInfo();
                case 8 -> cardPreview(p.card());
                default -> null;
            }));
            return sb.toString();
        }
        if (body instanceof StreamMessage s) {
            StringBuilder sb = new StringBuilder();
            sb.append(s.msgId() != null || s.eventId() != null ? "[来源=被动回复]" : "[来源=主动发送]");
            sb.append("[流式").append(StreamMessage.CONTENT_MARKDOWN.equals(s.contentType()) ? "Markdown" : "文本").append(']');
            sb.append(preview(s.contentRaw()));
            return sb.toString();
        }
        if (body instanceof Map<?, ?> map) {
            Object ft = map.get("file_type");
            if (!(ft instanceof Number n)) {
                // 非富媒体请求体（禁言/权限/日程等都走 Map），不打内容段，避免误标成「富媒体」
                return "";
            }
            int code = n.intValue();
            StringBuilder sb = new StringBuilder('[' + switch (code) {
                case 1 -> "图片";
                case 2 -> "视频";
                case 3 -> "语音";
                case 4 -> "文件";
                default -> "富媒体";
            } + ']');
            Object url = map.get("url");
            if (url != null) {
                sb.append("[内容=").append(truncate(String.valueOf(url))).append(']');
            } else if (map.get("file_data") != null) {
                sb.append("[二进制数据]");
            }
            return sb.toString();
        }
        return "";
    }

    private static String arkPreview(ArkMsg ark) {
        if (ark == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder("模板").append(ark.templateId());
        if (ark.kv() != null) {
            ark.kv().stream()
                    .filter(kv -> kv.value() != null && !kv.value().isBlank())
                    .findFirst()
                    .ifPresent(kv -> sb.append(' ').append(kv.value()));
        }
        return sb.toString();
    }

    private static String cardPreview(ImageTextCard card) {
        return card == null || card.content() == null ? null : card.content().title();
    }

    /** 内容预览段：[内容=xxx]，截断 50 字符，换行转 \n。 */
    private static String preview(String content) {
        if (content == null || content.isBlank()) {
            return "";
        }
        String prev = content.length() > 50 ? content.substring(0, 50) + "..." : content;
        return "[内容=" + prev.replace("\n", "\\n").replace("\r", "") + "]";
    }

    /**
     * 从路径提取群/用户 openid，返回如 {@code 群=xxx}；无则空串。
     */
    private static String targetOf(String path) {
        String[] seg = path.split("/");
        if (seg.length >= 4 && (seg[2].equals("groups") || seg[2].equals("users"))) {
            String t = seg[3];
            if (!t.equals("join_approval_strategy") && !t.equals("@me")) {
                return (seg[2].equals("groups") ? "群=" : "用户=") + t;
            }
        }
        return "";
    }

    /**
     * 请求路径 → 动作中文名；未知路径兜底显示 method + path。
     */
    static String actionZh(String method, String path) {
        String m = method == null ? "" : method.toUpperCase();
        String p = path == null ? "" : path.split("\\?")[0];
        String[] seg = p.split("/");
        // /v2/groups|users/{openid}/xxx 或 /v2/groups/join_approval_strategy/...
        if (seg.length >= 4 && seg[1].equals("v2") && (seg[2].equals("groups") || seg[2].equals("users"))) {
            boolean group = seg[2].equals("groups");
            String scope = group ? "群聊" : "单聊";
            String third = seg[3];
            if (third.equals("join_approval_strategy")) {
                return "GET".equals(m) ? "查询入群审批策略" : "设置入群审批策略";
            }
            if (third.equals("@me")) {
                return "获取机器人信息";
            }
            String resource = seg.length >= 5 ? seg[4] : "";
            return switch (resource) {
                case "messages" -> switch (m) {
                    case "POST" -> scope + "消息";
                    case "DELETE" -> "撤回" + scope + "消息";
                    default -> scope + "消息接口";
                };
                case "files" -> "上传" + scope + "富媒体";
                case "stream_messages" -> "单聊流式消息";
                case "upload_prepare" -> "分片上传准备";
                case "upload_part_finish" -> "分片上传完成";
                case "members" -> "GET".equals(m) ? "查询" + scope + "成员" : scope + "成员接口";
                case "member_blacklist" -> switch (m) {
                    case "GET" -> "查询群黑名单";
                    case "DELETE" -> "移出群黑名单";
                    default -> "群黑名单操作";
                };
                case "batch_remove_members" -> "批量移出群成员";
                case "info" -> "查询" + (group ? "群" : "用户") + "信息";
                case "bot_state" -> "查询机器人群状态";
                case "restrict_chat_setting" -> "GET".equals(m) ? "查询禁言设置" : scope + "禁言";
                case "join_request_list" -> "查询入群申请";
                case "approval_join_request" -> "入群审批";
                case "announces" -> "查询群公告";
                default -> scope + "接口 " + m + " " + resource;
            };
        }
        if (p.startsWith("/v2/media-images")) {
            if (p.endsWith("/prepare")) {
                return "申请素材上传";
            }
            if (p.endsWith("/complete")) {
                return "完成素材上传";
            }
            return "DELETE".equals(m) ? "删除素材图片" : "查询素材图片";
        }
        if (p.startsWith("/guilds/") || p.startsWith("/channels/") || p.startsWith("/dms/")
                || p.startsWith("/users/@me/dms") || p.startsWith("/users/@me/guilds")) {
            return channelAction(m, p);
        }
        if (p.startsWith("/interactions/")) {
            return "互动回应";
        }
        if (p.equals("/users/@me")) {
            return "获取机器人信息";
        }
        if (p.equals("/gateway")) {
            return "获取网关地址";
        }
        if (p.equals("/gateway/bot")) {
            return "获取网关地址(含鉴权)";
        }
        if (p.equals("/v2/generate_url_link")) {
            return "生成分享链接";
        }
        if (p.equals("/v2/menu")) {
            return "GET".equals(m) ? "查询菜单" : "更新菜单";
        }
        if (p.startsWith("/v2/panels")) {
            return switch (m) {
                case "POST" -> "创建面板";
                case "PUT" -> p.endsWith("/target") ? "更新面板投放" : "更新面板";
                case "DELETE" -> "删除面板";
                default -> "查询面板";
            };
        }
        return m + " " + p;
    }

    /**
     * 频道域路径 → 动作中文名（日志用）。
     */
    private static String channelAction(String method, String path) {
        String[] seg = path.split("/");
        String last = seg[seg.length - 1];
        if (p_has(path, "/threads")) {
            return switch (method) {
                case "PUT" -> last.equals("threads") ? "发布论坛帖子" : "修改论坛帖子";
                case "DELETE" -> "删除论坛帖子";
                default -> "查询论坛帖子";
            };
        }
        if (p_has(path, "/pins")) {
            return switch (method) {
                case "PUT" -> "添加精华消息";
                case "DELETE" -> "移除精华消息";
                default -> "查询精华消息";
            };
        }
        if (p_has(path, "/reactions")) {
            return "PUT".equals(method) ? "添加表态" : "DELETE".equals(method) ? "删除表态" : "查询表态用户";
        }
        if (p_has(path, "/announces")) {
            return "POST".equals(method) ? "创建公告" : "DELETE".equals(method) ? "删除公告" : "公告";
        }
        if (p_has(path, "/schedules")) {
            return switch (method) {
                case "POST" -> "创建日程";
                case "PATCH" -> "修改日程";
                case "DELETE" -> "删除日程";
                default -> "查询日程";
            };
        }
        if (p_has(path, "/mic")) {
            return "PUT".equals(method) ? "机器人上麦" : "机器人下麦";
        }
        if (p_has(path, "/audio")) {
            return "POST".equals(method) ? "音频控制" : "音频接口";
        }
        if (p_has(path, "/message/setting")) {
            return "查询频道消息频率设置";
        }
        if (p_has(path, "/mute")) {
            return "PATCH".equals(method) ? "频道禁言" : "禁言";
        }
        if (p_has(path, "/api_permission")) {
            return "POST".equals(method) ? "申请接口权限" : "查询接口权限";
        }
        if (p_has(path, "/permissions")) {
            return switch (method) {
                case "PUT" -> "修改子频道权限";
                case "DELETE" -> "删除子频道权限";
                default -> "查询子频道权限";
            };
        }
        if (p_has(path, "/roles")) {
            return switch (method) {
                case "POST" -> "创建身份组";
                case "PATCH" -> "修改身份组";
                case "DELETE" -> "删除身份组";
                case "PUT" -> "添加成员身份组";
                default -> "查询身份组";
            };
        }
        if (p_has(path, "/members")) {
            return switch (method) {
                case "PATCH" -> "修改成员昵称";
                case "DELETE" -> "移除频道成员";
                default -> "查询频道成员";
            };
        }
        // /dms 要在 /messages 之前判断：/dms/{id}/messages 也含 /messages，否则私信会被标成「子频道消息」
        if (p_has(path, "/dms")) {
            return "DELETE".equals(method) ? "删除私信" : "POST".equals(method) ? "发送私信消息" : "查询私信";
        }
        if (p_has(path, "/messages")) {
            return switch (method) {
                case "POST" -> "发送子频道消息";
                case "DELETE" -> "撤回子频道消息";
                default -> "查询子频道消息";
            };
        }
        if (p_has(path, "/channels")) {
            return switch (method) {
                case "POST" -> "创建子频道";
                case "PATCH" -> "修改子频道";
                case "DELETE" -> "删除子频道";
                default -> "查询子频道";
            };
        }
        return method + " " + path;
    }

    private static boolean p_has(String path, String part) {
        return path.contains(part);
    }

    /**
     * 解析响应：成功返回业务对象，失败抛 {@link ApiException}。
     *
     * @param raw  原始响应
     * @param type 目标类型；Void 表示忽略 body
     * @return 业务数据
     */
    @SuppressWarnings("unchecked")
    public <T> T decode(Transport.RawResponse raw, Class<T> type) {
        return decode(raw, type, "?");
    }

    /**
     * 解析响应并打印原始 JSON。
     *
     * @param raw  原始响应
     * @param type 目标类型
     * @param path 请求描述（用于日志）
     * @return 业务数据
     */
    @SuppressWarnings("unchecked")
    public <T> T decode(Transport.RawResponse raw, Class<T> type, String path) {
        int status = raw.status();
        String body = raw.bodyAsString();
        String traceId = raw.header("X-Tps-trace-ID");

        if (status == 204) {
            if (type == Transport.RawResponse.class) {
                return (T) raw;
            }
            // 204 对所有业务类型都表示"成功且无响应体"，不应再走空 body 的 UNKNOWN 分支。
            return null;
        }

        ErrorBody err = null;
        if (!body.isBlank()) {
            try {
                err = Json.read(body, ErrorBody.class);
            } catch (RuntimeException ignored) {
                // 不是错误响应体
            }
        }

        boolean hasErr = err != null && err.errCode != null && err.errCode != 0;
        long retryAfterMs = retryAfterMillis(raw, err);
        if (hasErr) {
            // 官方：201/202 表示「异步成功但可能带 error body」，同样按 err_code 判定
            ApiException ex = ErrorCodes.toException(err.errCode, err.message != null ? err.message : "",
                    err.traceId != null ? err.traceId : traceId, status);
            if (ex instanceof RateLimitException rl) {
                ex = new RateLimitException(rl.errCode(), rl.detail(), rl.traceId(), rl.httpStatus(),
                        retryAfterMs > 0 ? retryAfterMs : rl.retryAfterMillis());
            }
            throw ex;
        }

        if (status >= 400) {
            // 无 err_code 的纯 HTTP 失败：401 归鉴权、429 归频控，其余按 HTTP 层失败
            if (status == 401) {
                throw new AuthException(0, "HTTP 401 认证失败: " + truncate(body), traceId, status);
            }
            if (status == 429) {
                throw new RateLimitException(0, "HTTP 429 频率限制: " + truncate(body), traceId, status,
                        retryAfterMs);
            }
            throw new ApiException(0, "HTTP " + status + ": " + truncate(body), traceId, status);
        }

        if (type == Void.class || body.isBlank()) {
            if (type != Void.class && type != Transport.RawResponse.class && body.isBlank()) {
                SdkLog.of(log, LogDomain.OUT, botTag(), logConfig).http(status)
                        .unknown("接口响应", "响应体为空，期望 " + type.getSimpleName());
            }
            return null;
        }
        if (type == Transport.RawResponse.class) {
            return (T) raw;
        }
        if (type == String.class) {
            return (T) body;
        }
        // 成功响应原始报文（与 IN 侧同一开关）
        if (rawPayload() && !body.isBlank()) {
            log.info("[RAW][OUT][{}][{}][响应] {}", botTag(), actionZhOfDesc(path),
                    SdkLog.rawJson(body, rawMaxLength()));
        }
        return Json.read(body, type);
    }

    /** decode 的 path 描述（"POST /v2/xxx"）→ 动作中文名。 */
    private static String actionZhOfDesc(String desc) {
        int i = desc == null ? -1 : desc.indexOf(' ');
        return i > 0 ? actionZh(desc.substring(0, i), desc.substring(i + 1)) : String.valueOf(desc);
    }

    /** Retry-After（秒）或响应体 retry_after（秒/毫秒）→ 毫秒；取不到返回 0。 */
    private static long retryAfterMillis(Transport.RawResponse raw, ErrorBody err) {
        Long seconds = parseSeconds(raw.header("Retry-After"));
        if (seconds == null && err != null) {
            seconds = parseSeconds(err.retryAfter == null ? null : String.valueOf(err.retryAfter));
        }
        return seconds == null ? 0L : Math.max(0L, seconds * 1000L);
    }

    private static Long parseSeconds(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String truncate(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > 500 ? s.substring(0, 500) + "..." : s;
    }

    /**
     * 路径段 URL 编码（openid 等）。
     *
     * @param segment 原始路径段
     * @return 编码结果
     */
    public static String pathEncode(String segment) {
        if (segment == null) {
            throw new IllegalArgumentException("路径段不能为空");
        }
        if (segment.equals(".") || segment.equals("..")) {
            throw new IllegalArgumentException("路径段不能是 . 或 ..");
        }
        // URLEncoder 是表单编码，空格会变成 '+'；在 path segment 里 '+' 是字面量，必须还原为 %20。
        return URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /**
     * 失败响应通用结构。
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static final class ErrorBody {
        /** 官方业务错误码 */
        @JsonProperty("err_code")
        public Integer errCode;
        /** 错误文案（可能变更，勿用于判断） */
        @JsonProperty("message")
        public String message;
        /** 链路追踪 ID */
        @JsonProperty("trace_id")
        public String traceId;
        /** 服务端建议等待（秒），部分网关/错误体会返回 */
        @JsonProperty("retry_after")
        public Object retryAfter;
    }
}
