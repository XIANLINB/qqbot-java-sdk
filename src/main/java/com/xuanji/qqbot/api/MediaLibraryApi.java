package com.xuanji.qqbot.api;

import com.xuanji.qqbot.exception.QqBotException;
import com.xuanji.qqbot.exception.TransportException;
import com.xuanji.qqbot.http.ApiCall;
import com.xuanji.qqbot.http.Transport;
import com.xuanji.qqbot.log.LogDomain;
import com.xuanji.qqbot.log.SdkLog;
import com.xuanji.qqbot.model.media.MediaImagePage;
import com.xuanji.qqbot.model.media.MediaPrepareResult;
import com.xuanji.qqbot.model.media.MediaUploadResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * 素材管理（QQ 官方 2026-10-21 新增能力）。
 * <p>
 * 把 Markdown 需要用到的图片预先上传到平台，换取 {@code qqbot-media://} 引用，
 * 发送时由平台自动转存，不依赖公网可访问性。三步流程：
 * <ol>
 *   <li>{@code POST /v2/media-images/prepare} — 申请上传，拿预签名 URL</li>
 *   <li>{@code PUT <presigned_url>} — 直传图片二进制（Content-Type 必须与申请时一致）</li>
 *   <li>{@code POST /v2/media-images/complete} — 完成上传，拿 {@code qqbot-media://} 引用</li>
 * </ol>
 * 一步到位用 {@link #upload(byte[], String)} 或 {@link #upload(Path)}。
 * <p>
 * 限制：单张 ≤10MB；仅 png/jpeg/gif/webp；单机器人 100 张；
 * 引用链接自最后一次被消息引用起 90 天未使用则失效（滑动过期）。
 */
public final class MediaLibraryApi implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(MediaLibraryApi.class);

    /** 单张图片大小上限：10MB */
    public static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024;
    /** 单机器人图片数量上限 */
    public static final int MAX_IMAGES = 100;
    /** 滑动有效期：90 天（秒） */
    public static final long TTL_SECONDS = 7_776_000L;
    /** upload_id 有效期：4 小时 */
    public static final Duration UPLOAD_TICKET_TTL = Duration.ofHours(4);

    /** 官方支持的图片 MIME */
    public static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/png", "image/jpeg", "image/gif", "image/webp");

    private final ApiCall api;
    private final Duration connectTimeout;
    private final Duration requestTimeout;
    /** 直传专用通道：真实 JdkTransport 时首次使用按素材超时创建；测试替身时复用 */
    private volatile Transport uploadTransport;
    private volatile boolean ownsUploadTransport;
    /** 机器人标识（日志用），可 null */
    private final Supplier<String> botTagSupplier;
    /** Bot 级日志配置；null 使用静态默认 */
    private final com.xuanji.qqbot.log.LogConfig logConfig;

    /**
     * @param api 鉴权调用器（OpenAPI 侧）
     */
    public MediaLibraryApi(ApiCall api) {
        this(api, Duration.ofSeconds(30), Duration.ofSeconds(60), null);
    }

    /**
     * @param api            鉴权调用器
     * @param connectTimeout 直传连接超时
     * @param requestTimeout 直传单次超时
     */
    public MediaLibraryApi(ApiCall api, Duration connectTimeout, Duration requestTimeout) {
        this(api, connectTimeout, requestTimeout, null);
    }

    /**
     * @param api            鉴权调用器
     * @param connectTimeout 直传连接超时
     * @param requestTimeout 直传单次超时
     * @param botTagSupplier 机器人标识（日志用），可为 null
     */
    public MediaLibraryApi(ApiCall api, Duration connectTimeout, Duration requestTimeout,
                           Supplier<String> botTagSupplier) {
        this(api, connectTimeout, requestTimeout, botTagSupplier, null);
    }

    /**
     * @param api            鉴权调用器
     * @param connectTimeout 直传连接超时
     * @param requestTimeout 直传单次超时
     * @param botTagSupplier 机器人标识（日志用）
     * @param logConfig      Bot 级日志配置；null 使用静态默认
     */
    public MediaLibraryApi(ApiCall api, Duration connectTimeout, Duration requestTimeout,
                           Supplier<String> botTagSupplier,
                           com.xuanji.qqbot.log.LogConfig logConfig) {
        this.api = api;
        this.connectTimeout = connectTimeout == null ? Duration.ofSeconds(60) : connectTimeout;
        this.requestTimeout = requestTimeout == null ? Duration.ofSeconds(60) : requestTimeout;
        Transport base = api.transport();
        if (!(base instanceof Transport.JdkTransport)) {
            this.uploadTransport = base;
        }
        this.botTagSupplier = botTagSupplier;
        this.logConfig = logConfig;
    }

    /** 首次直传才创建独立 client，避免只用 OpenAPI 的 Bot 多一个 HttpClient。 */
    private Transport uploadTransport() {
        Transport current = uploadTransport;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (uploadTransport == null) {
                uploadTransport = new Transport.JdkTransport(connectTimeout, requestTimeout);
                ownsUploadTransport = true;
            }
            return uploadTransport;
        }
    }

    @Override
    public void close() {
        Transport current = uploadTransport;
        if (ownsUploadTransport && current != null) {
            try {
                current.close();
            } catch (RuntimeException ignored) {
                // 关闭失败不影响进程退出
            }
        }
    }

    private String botTag() {
        return botTagSupplier == null ? "" : String.valueOf(botTagSupplier.get());
    }

    /**
     * 上传图片一步到位：prepare → PUT → complete。
     *
     * @param data     图片二进制
     * @param fileName 文件名（含扩展名，如 kline.png）
     * @return 上传结果，{@link MediaUploadResult#url()} 即 Markdown 可用的引用
     */
    public MediaUploadResult upload(byte[] data, String fileName) {
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("图片数据为空");
        }
        MediaPrepareResult ticket = prepare(data, fileName);
        String etag = putBinary(ticket.presignedUrl(), contentTypeOf(fileName), data);
        return complete(ticket.uploadId(), etag);
    }

    /**
     * 上传本地文件一步到位。
     *
     * @param file 图片文件
     * @return 上传结果
     */
    public MediaUploadResult upload(Path file) {
        if (file == null) {
            throw new IllegalArgumentException("file 不能为空");
        }
        try {
            return upload(Files.readAllBytes(file), file.getFileName().toString());
        } catch (IOException e) {
            throw new QqBotException("读取素材文件失败: " + file, e);
        }
    }

    /**
     * 申请上传：按文件内容自动算 md5/sha1。
     *
     * @param data     图片二进制
     * @param fileName 文件名（含扩展名）
     * @return 预签名上传凭据
     */
    public MediaPrepareResult prepare(byte[] data, String fileName) {
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("图片数据为空");
        }
        String contentType = contentTypeOf(fileName);
        return prepare(fileName, data.length, contentType, MediaApi.md5Hex(data), MediaApi.sha1Hex(data));
    }

    /**
     * 申请上传。
     *
     * @param fileName    文件名（含扩展名，扩展名需与 contentType 一致）
     * @param fileSize    文件字节数
     * @param contentType 图片 MIME：image/png / image/jpeg / image/gif / image/webp
     * @param md5Hex      文件 MD5（32 位小写十六进制）
     * @param sha1Hex     文件 SHA1（40 位小写十六进制）
     * @return 预签名上传凭据
     */
    public MediaPrepareResult prepare(String fileName, long fileSize, String contentType,
                                      String md5Hex, String sha1Hex) {
        if (fileName == null || fileName.isBlank()) {
            throw new IllegalArgumentException("fileName 不能为空");
        }
        if (fileSize <= 0) {
            throw new IllegalArgumentException("fileSize 必须大于 0");
        }
        if (fileSize > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("图片超过 10MB 上限: " + fileSize + " 字节");
        }
        String ct = contentType == null ? "" : contentType.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_CONTENT_TYPES.contains(ct)) {
            throw new IllegalArgumentException("不支持的图片类型: " + contentType
                    + "（仅支持 " + String.join(" / ", new LinkedHashSet<>(ALLOWED_CONTENT_TYPES)) + "）");
        }
        String expect = contentTypeOf(fileName);
        if (!expect.equals(ct)) {
            throw new IllegalArgumentException("扩展名与 Content-Type 不一致: " + fileName + " vs " + ct);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("file_name", fileName);
        body.put("file_size", fileSize);
        body.put("content_type", ct);
        body.put("md5", md5Hex);
        body.put("sha1", sha1Hex);
        return api.post("/v2/media-images/prepare", body, MediaPrepareResult.class);
    }

    /**
     * 完成上传。
     *
     * @param uploadId prepare 返回的上传任务 ID
     * @param md5Hex   上传返回的 ETag（即文件 MD5，32 位十六进制）
     * @return 上传结果
     */
    public MediaUploadResult complete(String uploadId, String md5Hex) {
        if (uploadId == null || uploadId.isBlank()) {
            throw new IllegalArgumentException("uploadId 不能为空");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("upload_id", uploadId);
        body.put("md5", normalizeEtag(md5Hex));
        return api.post("/v2/media-images/complete", body, MediaUploadResult.class);
    }

    /**
     * 查询有效图片列表（按上传时间倒序）。
     *
     * @param cursor 翻页游标，首页传 null
     * @return 分页结果
     */
    public MediaImagePage list(String cursor) {
        String path = "/v2/media-images";
        if (cursor != null && !cursor.isBlank()) {
            path += "?cursor=" + URLEncoder.encode(cursor, StandardCharsets.UTF_8);
        }
        return api.get(path, MediaImagePage.class);
    }

    /**
     * 删除图片并释放数量配额。图片不存在抛 errCode=40035008。
     *
     * @param imageId 图片 ID
     */
    public void delete(String imageId) {
        if (imageId == null || imageId.isBlank()) {
            throw new IllegalArgumentException("imageId 不能为空");
        }
        api.delete("/v2/media-images/" + ApiCall.pathEncode(imageId) + "/delete", Void.class);
    }

    /**
     * 按扩展名推断官方允许的 Content-Type。
     *
     * @param fileName 文件名
     * @return MIME，扩展名不受支持时抛 IllegalArgumentException
     */
    public static String contentTypeOf(String fileName) {
        String n = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        if (n.endsWith(".png")) {
            return "image/png";
        }
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (n.endsWith(".gif")) {
            return "image/gif";
        }
        if (n.endsWith(".webp")) {
            return "image/webp";
        }
        throw new IllegalArgumentException("素材管理仅支持 png/jpeg/gif/webp: " + fileName);
    }

    /**
     * 预签名直传；返回 COS 的 ETag（去引号）作为 complete 的 md5。
     */
        private String putBinary(String presignedUrl, String contentType, byte[] data) {
        if (presignedUrl == null || presignedUrl.isBlank()) {
            throw new QqBotException("presigned_url 为空，无法直传");
        }
        SdkLog.Entry entry = SdkLog.of(log, LogDomain.MEDIA, botTag(), logConfig)
                .field("类型", contentType)
                .field("大小", data.length + "B");
        long start = System.nanoTime();
        // 直传走 Transport（与 OpenAPI 同一条通道），但使用素材上传自己的请求超时；
        // 共享同一个 HttpClient，只替换 per-request timeout 视图。
        Transport upload = uploadTransport();
        if (upload instanceof Transport.JdkTransport jdk) {
            upload = jdk.withRequestTimeout(requestTimeout);
        }
        Transport.RawResponse resp = upload.exchange(new Transport.RawRequest(
                "PUT", URI.create(presignedUrl), java.util.Map.of("Content-Type", contentType), data));
        if (resp == null) {
            TransportException ex = new TransportException("素材直传无响应");
            entry.cost(elapsedMs(start)).exception(ex).error("素材直传");
            throw ex;
        }
        if (resp.status() >= 400) {
            QqBotException ex = new QqBotException("素材直传失败 HTTP " + resp.status()
                    + "（Content-Type 需与 prepare 声明完全一致）");
            entry.http(resp.status()).cost(elapsedMs(start)).exception(ex).error("素材直传");
            throw ex;
        }
        String etag = normalizeEtag(resp.header("ETag"));
        entry.http(resp.status()).cost(elapsedMs(start));
        if (etag == null || etag.isBlank()) {
            // COS 未回 ETag 时用本地计算结果兜底（单段上传时两者等价）
            entry.unknown("素材直传", "未返回 ETag，改用本地 MD5");
            return MediaApi.md5Hex(data);
        }
        entry.field("etag", etag).success("素材直传");
        return etag;
    }

    /**
     * COS 的 ETag 带双引号，某些代理还会返回 W/ 弱校验前缀；
     * complete 接口要求的是 32 位 MD5 裸值，这里统一去掉引号并转小写。
     *
     * @param raw 原始 ETag，例如 {@code "574a841e...d2"} / {@code W/"..."}
     * @return 裸 MD5；无法解析时返回 null
     */
    static String normalizeEtag(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.regionMatches(true, 0, "W/", 0, 2)) {
            value = value.substring(2).trim();
        }
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            value = value.substring(1, value.length() - 1);
        }
        value = value.trim();
        if (value.isEmpty()) {
            return null;
        }
        // COS 单段上传 ETag 就是 MD5；兼容极少数多段 ETag（带 -N）时保留原值由服务端判定。
        return value.toLowerCase(Locale.ROOT);
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }
}
