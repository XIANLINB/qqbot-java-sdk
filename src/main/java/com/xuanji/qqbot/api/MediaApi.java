package com.xuanji.qqbot.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.xuanji.qqbot.MediaSpec;
import com.xuanji.qqbot.exception.QqBotException;
import com.xuanji.qqbot.exception.TransportException;
import com.xuanji.qqbot.http.ApiCall;
import com.xuanji.qqbot.http.Transport;
import com.xuanji.qqbot.log.LogDomain;
import com.xuanji.qqbot.log.SdkLog;
import com.xuanji.qqbot.model.media.FileInfo;
import com.xuanji.qqbot.model.media.FileType;
import com.xuanji.qqbot.model.media.Scope;
import com.xuanji.qqbot.model.media.UploadPrepare;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * 富媒体上传 OpenAPI。
 * <p>
 * 端点（单聊/群聊隔离）：
 * <ul>
 *   <li>POST /v2/users|groups/{id}/files — URL / base64 / 分片合并</li>
 *   <li>POST .../upload_prepare — 预上传</li>
 *   <li>POST .../upload_part_finish — 分片完成通知</li>
 * </ul>
 * 流程：upload_prepare → PUT 预签名 → part_finish → files(upload_id) 合并得 file_info。
 */
public final class MediaApi {
    private static final Logger log = LoggerFactory.getLogger(MediaApi.class);
    private static final long HARD_LIMIT = 200L * 1024 * 1024;
    private static final int MD5_10M = 10002432;

    private final ApiCall api;
    private final MediaSpec spec;
    /** 机器人标识（日志用），可 null */
    private final Supplier<String> botTagSupplier;
    /** Bot 级日志配置；null 使用静态默认 */
    private final com.xuanji.qqbot.log.LogConfig logConfig;

    /**
     * @param api 已注入 token 的 OpenAPI 调用器
     */
    public MediaApi(ApiCall api) {
        this(api, MediaSpec.defaults());
    }

    /**
     * @param api  已注入 token 的 OpenAPI 调用器（应为富媒体专属超时的调用器）
     * @param spec 富媒体上传配置：超时与重试
     */
    public MediaApi(ApiCall api, MediaSpec spec) {
        this(api, spec, null);
    }

    /**
     * @param api            已注入 token 的 OpenAPI 调用器
     * @param spec           富媒体上传配置：超时与重试
     * @param botTagSupplier 机器人标识（日志用），可为 null
     */
    public MediaApi(ApiCall api, MediaSpec spec, Supplier<String> botTagSupplier) {
        this(api, spec, botTagSupplier, null);
    }

    /**
     * @param api            已注入 token 的 OpenAPI 调用器
     * @param spec           富媒体上传配置
     * @param botTagSupplier 机器人标识（日志用）
     * @param logConfig      Bot 级日志配置；null 使用静态默认
     */
    public MediaApi(ApiCall api, MediaSpec spec, Supplier<String> botTagSupplier,
                    com.xuanji.qqbot.log.LogConfig logConfig) {
        this.api = api;
        this.spec = spec == null ? MediaSpec.defaults() : spec;
        this.botTagSupplier = botTagSupplier;
        this.logConfig = logConfig;
    }

    private String botTag() {
        return botTagSupplier == null ? "" : String.valueOf(botTagSupplier.get());
    }

    /**
     * 网络类失败重试包装：仅 {@link TransportException}（连接失败/请求超时/IO）重试，
     * 业务错误（有明确 err_code 的响应）直接抛出。
     *
     * @param action 动作名（日志用）
     * @param call   实际调用
     * @param <T>    返回类型
     * @return 调用结果
     */
    private <T> T withRetry(String action, Supplier<T> call) {
        int attempts = 1 + Math.max(0, spec.retry());
        TransportException last = null;
        for (int i = 0; i < attempts; i++) {
            try {
                return call.get();
            } catch (TransportException e) {
                last = e;
                if (i < attempts - 1) {
                    SdkLog.of(log, LogDomain.MEDIA, botTag(), logConfig)
                            .field("重试", (i + 1) + "/" + (attempts - 1))
                            .exception(e)
                            .warn(action);
                }
            }
        }
        SdkLog.of(log, LogDomain.MEDIA, botTag(), logConfig)
                .field("尝试次数", attempts)
                .exception(last)
                .error(action);
        throw last;
    }

    /**
     * URL 上传（仅返回 file_info）。
     *
     * @param scope    C2C 或 GROUP
     * @param openid   user_openid 或 group_openid
     * @param fileType file_type
     * @param url      公网 http(s) URL
     * @return 上传结果
     */
    public FileInfo uploadUrl(Scope scope, String openid, FileType fileType, String url) {
        return uploadUrl(scope, openid, fileType, url, false, null);
    }

    /**
     * URL 上传。
     *
     * @param scope       场景
     * @param openid      对应 OpenID
     * @param fileType    file_type
     * @param url         资源 URL
     * @param srvSendMsg  true=上传后直接发消息（占主动额度）
     * @param fileName    文件名，可 null
     * @return 上传结果
     */
    public FileInfo uploadUrl(Scope scope, String openid, FileType fileType, String url,
                              boolean srvSendMsg, String fileName) {
        requireOpenid(openid);
        Objects.requireNonNull(url, "url");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("file_type", fileType.code());
        body.put("url", url);
        body.put("srv_send_msg", srvSendMsg);
        if (fileName != null) {
            body.put("file_name", fileName);
        }
        return withRetry("URL上传", () -> api.post(filesPath(scope, openid), body, FileInfo.class));
    }

    // ---- Base64 本地上传 ----

    /**
     * 以本地字节上传（内部走官方分片上传）。
     * <p>
     * <b>注意</b>：早期版本这里直接给 files 接口传 {@code base64} 字段，实测平台<b>不接受</b>
     * （返回 {@code 40093007 富媒体文件下载失败}），官方也只支持 {@code url} 与分片上传。
     * 因此本方法保留签名、内部改为 {@link #uploadChunkedBytes(Scope, String, FileType, byte[], String)}：
     * {@code upload_prepare → 分片 PUT → upload_part_finish → files 合并}。
     *
     * @param scope    场景
     * @param openid   OpenID
     * @param fileType file_type
     * @param data     文件内容
     * @param fileName 文件名
     * @return 上传结果
     */
    public FileInfo uploadBase64(Scope scope, String openid, FileType fileType, byte[] data, String fileName) {
        Objects.requireNonNull(data, "data");
        if (data.length == 0) {
            throw new IllegalArgumentException("data 不能为空");
        }
        if (data.length > HARD_LIMIT) {
            throw new IllegalArgumentException("文件超过 200MB 硬限制");
        }
        return uploadChunkedBytes(scope, openid, fileType, data, fileName);
    }

    /**
     * 以 Base64 字符串上传（可含 data URL 前缀）。
     *
     * @param scope    场景
     * @param openid   OpenID
     * @param fileType file_type
     * @param base64   Base64 或 data:image/...;base64,xxx
     * @param fileName 文件名
     * @return 上传结果
     */
    public FileInfo uploadBase64(Scope scope, String openid, FileType fileType, String base64, String fileName) {
        Objects.requireNonNull(base64, "base64");
        String cleaned = stripDataUrl(base64);
        return uploadBase64(scope, openid, fileType, Base64.getDecoder().decode(cleaned), fileName);
    }

    // ---- 本地文件：自动选择 base64 或分片 ----

    /**
     * 上传本地文件。
     * 小文件（默认 &lt;= 4MB）走 Base64；更大走分片上传。
     */
    public FileInfo uploadFile(Scope scope, String openid, FileType fileType, Path file) {
        return uploadFile(scope, openid, fileType, file, file.getFileName().toString(), 4L * 1024 * 1024);
    }

    /**
     * 上传本地文件。
     *
     * @param scope     场景
     * @param openid    OpenID
     * @param fileType  file_type
     * @param file      本地路径
     * @param fileName  上报文件名
     * @param base64ThresholdBytes 小于等于该阈值走 base64，否则分片
     * @return 上传结果
     */
    public FileInfo uploadFile(Scope scope, String openid, FileType fileType, Path file,
                               String fileName, long base64ThresholdBytes) {
        Objects.requireNonNull(file, "file");
        if (!Files.isRegularFile(file)) {
            throw new IllegalArgumentException("不是普通文件: " + file);
        }
        try {
            long size = Files.size(file);
            if (size > HARD_LIMIT) {
                throw new IllegalArgumentException("文件超过 200MB 硬限制: " + file);
            }
            String name = fileName != null ? fileName : file.getFileName().toString();
            if (size <= base64ThresholdBytes) {
                return uploadBase64(scope, openid, fileType, Files.readAllBytes(file), name);
            }
            return uploadChunked(scope, openid, fileType, file, name);
        } catch (IOException e) {
            throw new TransportException("读取本地文件失败: " + file, e);
        }
    }

    // ---- 分片上传 ----

    /**
     * 强制分片上传本地文件。
     *
     * @param scope    场景
     * @param openid   OpenID
     * @param fileType file_type
     * @param file     本地路径
     * @param fileName 文件名
     * @return 合并后的 file_info
     */
    public FileInfo uploadChunked(Scope scope, String openid, FileType fileType, Path file, String fileName) {
        requireOpenid(openid);
        Objects.requireNonNull(file, "file");
        try {
            long size = Files.size(file);
            if (size > HARD_LIMIT) {
                throw new IllegalArgumentException("文件超过 200MB 硬限制: " + file);
            }
            String name = fileName != null && !fileName.isBlank()
                    ? fileName
                    : (file.getFileName() == null ? "file.bin" : file.getFileName().toString());
            Digests digests = digestFile(file);
            UploadPrepare prepare = prepareUpload(scope, openid, fileType, size, name, digests);
            try (java.nio.channels.FileChannel channel = java.nio.channels.FileChannel.open(
                    file, java.nio.file.StandardOpenOption.READ)) {
                uploadParts(scope, openid, prepare, size,
                        (slot, from, len) -> readFully(channel, from, len));
            }
            return mergeUpload(scope, openid, fileType, name, prepare.uploadId());
        } catch (IOException e) {
            throw new TransportException("读取本地文件失败: " + file, e);
        }
    }

    /**
     * 分片上传字节数组。
     *
     * @param scope    场景
     * @param openid   OpenID
     * @param fileType file_type
     * @param data     文件内容
     * @param fileName 文件名
     * @return 合并后的 file_info
     */
    public FileInfo uploadChunkedBytes(Scope scope, String openid, FileType fileType, byte[] data, String fileName) {
        requireOpenid(openid);
        Objects.requireNonNull(data, "data");
        String name = fileName == null || fileName.isBlank() ? "file.bin" : fileName;
        Digests digests = new Digests(md5Hex(data), sha1Hex(data),
                md5HexPrefix(data, MD5_10M), data.length);
        UploadPrepare prepare = prepareUpload(scope, openid, fileType, data.length, name, digests);
        uploadParts(scope, openid, prepare, data.length, (slot, from, len) ->
                java.util.Arrays.copyOfRange(data, (int) from, (int) Math.min(data.length, from + len)));
        return mergeUpload(scope, openid, fileType, name, prepare.uploadId());
    }

    private UploadPrepare prepareUpload(Scope scope, String openid, FileType fileType,
                                        long size, String name, Digests digests) {
        Map<String, Object> prepareBody = new LinkedHashMap<>();
        prepareBody.put("file_type", fileType.code());
        prepareBody.put("file_size", String.valueOf(size));
        prepareBody.put("file_name", name);
        prepareBody.put("md5", digests.md5());
        prepareBody.put("sha1", digests.sha1());
        prepareBody.put("md5_10m", digests.md5_10m());

        UploadPrepare prepare = withRetry("分片准备",
                () -> api.post(uploadPreparePath(scope, openid), prepareBody, UploadPrepare.class));
        if (prepare == null || prepare.uploadId() == null || prepare.uploadId().isBlank()) {
            throw new QqBotException("upload_prepare 未返回 upload_id");
        }
        return prepare;
    }

    /** 平台分片只要求“第几块”与文件偏移一致；这里统一按列表位置算偏移。 */
    private void uploadParts(Scope scope, String openid, UploadPrepare prepare,
                             long totalSize, PartReader reader) {
        List<UploadPrepare.UploadPart> parts = orderParts(
                prepare.parts() == null ? List.of() : prepare.parts());
        int concurrency = prepare.uploadConfig() == null ? 1 : prepare.uploadConfig().concurrencyOrDefault();
        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, concurrency));
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int slot = 0; slot < parts.size(); slot++) {
                final UploadPrepare.UploadPart part = parts.get(slot);
                final int slotIndex = slot;
                futures.add(pool.submit(() -> {
                    long block = parseLongSafe(part.blockSize(), prepare.blockSizeBytes());
                    long from = (long) slotIndex * block;
                    if (from >= totalSize) {
                        return null;
                    }
                    int len = (int) Math.min(block, totalSize - from);
                    byte[] slice;
                    try {
                        slice = reader.read(slotIndex, from, len);
                    } catch (IOException e) {
                        throw new QqBotException("读取分片失败: slot=" + slotIndex, e);
                    }
                    if (slice.length == 0) {
                        return null;
                    }
                    int partIndex = part.index() == null ? slotIndex + 1 : part.index();
                    putPresigned(part.presignedUrl(), slice);
                    finishPart(scope, openid, prepare.uploadId(), partIndex, slice.length, md5Hex(slice));
                    return null;
                }));
            }
            for (Future<?> f : futures) {
                try {
                    f.get(10, TimeUnit.MINUTES);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new QqBotException("分片上传被中断", e);
                } catch (Exception e) {
                    throw new QqBotException("分片上传失败: " + e.getMessage(), e);
                }
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private FileInfo mergeUpload(Scope scope, String openid, FileType fileType, String name, String uploadId) {
        Map<String, Object> mergeBody = new LinkedHashMap<>();
        mergeBody.put("file_type", fileType.code());
        mergeBody.put("srv_send_msg", false);
        mergeBody.put("file_name", name);
        mergeBody.put("upload_id", uploadId);
        return withRetry("分片合并", () -> api.post(filesPath(scope, openid), mergeBody, FileInfo.class));
    }

    private static byte[] readFully(java.nio.channels.FileChannel channel, long from, int len)
            throws IOException {
        java.nio.ByteBuffer buf = java.nio.ByteBuffer.allocate(len);
        long pos = from;
        while (buf.hasRemaining()) {
            int n = channel.read(buf, pos);
            if (n < 0) {
                break;
            }
            if (n == 0) {
                continue;
            }
            pos += n;
        }
        byte[] out = new byte[buf.position()];
        buf.flip();
        buf.get(out);
        return out;
    }

    private static Digests digestFile(Path file) throws IOException {
        MessageDigest md5 = digest("MD5");
        MessageDigest sha1 = digest("SHA-1");
        MessageDigest md5_10m = digest("MD5");
        long total = 0;
        long first = 0;
        byte[] buf = new byte[8192];
        try (InputStream in = Files.newInputStream(file)) {
            int n;
            while ((n = in.read(buf)) > 0) {
                md5.update(buf, 0, n);
                sha1.update(buf, 0, n);
                if (first < MD5_10M) {
                    int take = (int) Math.min(n, MD5_10M - first);
                    md5_10m.update(buf, 0, take);
                    first += take;
                }
                total += n;
            }
        }
        return new Digests(HexFormat.of().formatHex(md5.digest()),
                HexFormat.of().formatHex(sha1.digest()),
                HexFormat.of().formatHex(md5_10m.digest()), total);
    }

    private static MessageDigest digest(String algorithm) {
        try {
            return MessageDigest.getInstance(algorithm);
        } catch (NoSuchAlgorithmException e) {
            throw new QqBotException(algorithm + " 不可用", e);
        }
    }

    @FunctionalInterface
    private interface PartReader {
        byte[] read(int slot, long from, int len) throws IOException;
    }

    private record Digests(String md5, String sha1, String md5_10m, long size) {
    }

    private void finishPart(Scope scope, String openid, String uploadId, int index, long blockSize, String md5) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("upload_id", uploadId);
        body.put("part_index", index);
        body.put("block_size", String.valueOf(blockSize));
        body.put("md5", md5);
        withRetry("分片完成", () -> api.post(uploadPartFinishPath(scope, openid), body, Object.class));
    }

        private void putPresigned(String url, byte[] data) {
        if (url == null || url.isBlank()) {
            throw new QqBotException("分片 presigned_url 为空");
        }
        withRetry("分片直传", () -> {
            // 直传也走 Transport：假传输就能离线拦截 PUT，不必起本地 HTTP 服务器
            Transport.RawResponse resp = api.transport().exchange(new Transport.RawRequest(
                    "PUT", URI.create(url),
                    java.util.Map.of("Content-Type", "application/octet-stream"), data));
            if (resp == null) {
                throw new TransportException("分片 PUT 无响应");
            }
            if (resp.status() >= 400) {
                throw new QqBotException("分片 PUT 失败 HTTP " + resp.status());
            }
            return Boolean.TRUE;
        });
    }

    // ---- 路径 ----

    private static String filesPath(Scope scope, String openid) {
        return scopePrefix(scope) + "/" + ApiCall.pathEncode(openid) + "/files";
    }

    private static String uploadPreparePath(Scope scope, String openid) {
        return scopePrefix(scope) + "/" + ApiCall.pathEncode(openid) + "/upload_prepare";
    }

    private static String uploadPartFinishPath(Scope scope, String openid) {
        return scopePrefix(scope) + "/" + ApiCall.pathEncode(openid) + "/upload_part_finish";
    }

    private static String scopePrefix(Scope scope) {
        return scope == Scope.GROUP ? "/v2/groups" : "/v2/users";
    }

    private static void requireOpenid(String openid) {
        if (openid == null || openid.isBlank()) {
            throw new IllegalArgumentException("openid 不能为空");
        }
    }

    private static String stripDataUrl(String s) {
        int comma = s.indexOf(',');
        if (s.startsWith("data:") && comma > 0) {
            return s.substring(comma + 1);
        }
        return s;
    }

    private static long parseLongSafe(String v, long def) {
        if (v == null || v.isBlank()) {
            return def;
        }
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /**
     * 按 {@code index} 升序排列分片，保证「列表第 i 块」与文件偏移一致。
     * <p>
     * 平台返回的 {@code index} 从 1 开始，且顺序不保证；偏移计算只依赖列表位置，
     * 所以这里排序即可，不需要做 0/1 基换算。
     *
     * @param parts 平台返回的分片
     * @return 排序后的分片
     */
    private static List<UploadPrepare.UploadPart> orderParts(List<UploadPrepare.UploadPart> parts) {
        if (parts.size() <= 1) {
            return parts;
        }
        List<UploadPrepare.UploadPart> sorted = new ArrayList<>(parts);
        sorted.sort(java.util.Comparator.comparingInt(
                p -> p.index() == null ? Integer.MAX_VALUE : p.index()));
        return sorted;
    }

    static String md5Hex(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new QqBotException("MD5 不可用", e);
        }
    }

    static String sha1Hex(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new QqBotException("SHA-1 不可用", e);
        }
    }

    static String md5HexPrefix(byte[] data, int max) {
        int n = Math.min(data.length, max);
        return md5Hex(java.util.Arrays.copyOf(data, n));
    }

    /**
     * 按扩展名推断官方 file_type。
     *
     * @param fileName 文件名
     * @return 推断的 FileType
     */
    public static FileType guessType(String fileName) {
        String n = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        if (n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".gif")
                || n.endsWith(".webp") || n.endsWith(".bmp")) {
            return FileType.IMAGE;
        }
        if (n.endsWith(".mp4")) {
            return FileType.VIDEO;
        }
        if (n.endsWith(".silk") || n.endsWith(".mp3") || n.endsWith(".wav") || n.endsWith(".ogg")) {
            return FileType.AUDIO;
        }
        return FileType.FILE;
    }
}
