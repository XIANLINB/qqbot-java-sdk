package com.xuanji.qqbot.api;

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
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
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
 *   <li>POST /v2/users|groups/{id}/files — 官方三种上传方式：url / file_data（≤5MB 二进制直传）/ upload_id（分片合并）</li>
 *   <li>POST .../upload_prepare — 预上传</li>
 *   <li>POST .../upload_part_finish — 分片完成通知</li>
 * </ul>
 * 流程：upload_prepare → PUT 预签名 → part_finish → files(upload_id) 合并得 file_info。
 * <p>
 * 说明：官方 files 接口<b>没有</b> {@code base64} 字段（传了会报 40093007）；
 * 二进制直传用的是 {@code file_data}，上限 5MB，超过请用分片上传（官方推荐）。
 */
public final class MediaApi {
    private static final Logger log = LoggerFactory.getLogger(MediaApi.class);
    private static final long HARD_LIMIT = 200L * 1024 * 1024;
    private static final int MD5_10M = 10002432;
    /** 官方二进制直传（{@code file_data}）大小上限：5MB，超过必须走分片上传 */
    public static final long DIRECT_UPLOAD_LIMIT = 5L * 1024 * 1024;
    /** 网络类失败重试的首次退避（毫秒），之后按 2 倍递增，最多 800ms */
    private static final long RETRY_BASE_DELAY_MS = 100L;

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
     * <p>
     * 重试必须<b>显式声明幂等性</b>：只有幂等请求（预上传/分片 PUT/分片完成/合并、
     * 以及 {@code srv_send_msg=false} 的上传）才按 {@link MediaSpec#retry()} 重试；
     * 会直接产生消息的请求（{@code srv_send_msg=true}）失败即抛，避免重复发送。
     * <p>
     * 每次重试前有递增的小退避（100ms / 200ms / 400ms，最多 800ms），避免瞬时故障连环重试。
     *
     * @param action     动作名（日志用）
     * @param idempotent 该请求是否可安全重放
     * @param call       实际调用
     * @param <T>        返回类型
     * @return 调用结果
     */
    private <T> T withRetry(String action, boolean idempotent, Supplier<T> call) {
        int attempts = idempotent ? 1 + Math.max(0, spec.retry()) : 1;
        TransportException last = null;
        for (int i = 0; i < attempts; i++) {
            if (i > 0) {
                sleepBackoff(i);
            }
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

    /** 第 attempt 次重试（从 1 开始）前的退避。 */
    private static void sleepBackoff(int attempt) {
        long ms = RETRY_BASE_DELAY_MS << Math.min(Math.max(attempt - 1, 0), 3);
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TransportException("重试等待被中断");
        }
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
        // srv_send_msg=true 会直接发消息，重放等于重复发送，不能自动重试
        return withRetry("URL上传", !srvSendMsg,
                () -> api.post(filesPath(scope, openid), body, FileInfo.class));
    }

    // ---- 二进制直传（file_data）与本地字节上传 ----

    /**
     * 以字节数组上传（官方「直接上传二进制数据」方式）：小文件 1 个请求搞定，无预上传。
     * <p>
     * 官方限制：{@code file_data} 直传不能超过 5MB。超过时自动回退到分片上传
     * （官方推荐路径），因此本方法对任意大小都可用；需要强制分片请直接调用
     * {@link #uploadChunkedBytes(Scope, String, FileType, byte[], String)}。
     *
     * @param scope    场景
     * @param openid   OpenID
     * @param fileType file_type
     * @param data     文件内容
     * @param fileName 文件名（含扩展名；直传时必填）
     * @return 上传结果
     */
    public FileInfo uploadData(Scope scope, String openid, FileType fileType, byte[] data, String fileName) {
        return uploadData(scope, openid, fileType, data, fileName, false);
    }

    /**
     * 以字节数组上传（官方「直接上传二进制数据」方式）。
     * <p>
     * 请求体只带 {@code file_data}（Base64 后的二进制）、{@code file_name}、{@code srv_send_msg}，
     * 不带 {@code url}/{@code upload_id}；官方没有 {@code base64} 字段，传它会被平台拒绝。
     *
     * @param scope      场景
     * @param openid     OpenID
     * @param fileType   file_type
     * @param data       文件内容，不能为空
     * @param fileName   文件名（含扩展名）
     * @param srvSendMsg true=上传后直接发消息（占主动额度，不可重试）
     * @return 上传结果
     */
    public FileInfo uploadData(Scope scope, String openid, FileType fileType, byte[] data,
                               String fileName, boolean srvSendMsg) {
        requireOpenid(openid);
        Objects.requireNonNull(data, "data");
        if (data.length == 0) {
            throw new IllegalArgumentException("data 不能为空");
        }
        if (data.length > HARD_LIMIT) {
            throw new IllegalArgumentException("文件超过 200MB 硬限制");
        }
        String name = fileName == null || fileName.isBlank() ? "file.bin" : fileName;
        if (data.length > DIRECT_UPLOAD_LIMIT) {
            if (srvSendMsg) {
                throw new IllegalArgumentException("二进制直传上限 5MB（当前 " + data.length
                        + " 字节）：更大文件只能走分片上传，无法同时 srv_send_msg");
            }
            return uploadChunkedBytes(scope, openid, fileType, data, name);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("file_type", fileType.code());
        body.put("file_name", name);
        body.put("file_data", Base64.getEncoder().encodeToString(data));
        body.put("srv_send_msg", srvSendMsg);
        return withRetry("二进制直传", !srvSendMsg,
                () -> api.post(filesPath(scope, openid), body, FileInfo.class));
    }

    /**
     * 兼容保留：字节数组上传，等价 {@link #uploadData}。
     * <p>
     * 名字里的 Base64 是历史包袱——平台<b>没有</b> {@code base64} 字段，
     * ≤5MB 走 {@code file_data} 直传，更大走分片上传。
     *
     * @param scope    场景
     * @param openid   OpenID
     * @param fileType file_type
     * @param data     文件内容
     * @param fileName 文件名
     * @return 上传结果
     */
    public FileInfo uploadBase64(Scope scope, String openid, FileType fileType, byte[] data, String fileName) {
        return uploadData(scope, openid, fileType, data, fileName, false);
    }

    /**
     * 以 Base64 字符串上传（可含 data URL 前缀），等价 {@link #uploadData}。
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
        return uploadData(scope, openid, fileType, Base64.getDecoder().decode(cleaned), fileName, false);
    }

    // ---- 本地文件：小文件二进制直传，大文件分片 ----

    /**
     * 上传本地文件：≤5MB 走官方二进制直传（{@code file_data}），更大走分片上传。
     *
     * @param scope    场景
     * @param openid   OpenID
     * @param fileType file_type
     * @param file     本地路径
     * @return 上传结果
     */
    public FileInfo uploadFile(Scope scope, String openid, FileType fileType, Path file) {
        return uploadFile(scope, openid, fileType, file, file.getFileName().toString(), DIRECT_UPLOAD_LIMIT);
    }

    /**
     * 上传本地文件。
     *
     * @param scope              场景
     * @param openid             OpenID
     * @param fileType           file_type
     * @param file               本地路径
     * @param fileName           上报文件名
     * @param directThresholdBytes 小于等于该阈值走二进制直传，否则分片；
     *                            超过官方 5MB 上限的部分会被截到 5MB（再大只能分片）
     * @return 上传结果
     */
    public FileInfo uploadFile(Scope scope, String openid, FileType fileType, Path file,
                               String fileName, long directThresholdBytes) {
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
            if (size <= Math.min(DIRECT_UPLOAD_LIMIT, directThresholdBytes)) {
                return uploadData(scope, openid, fileType, Files.readAllBytes(file), name, false);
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
        if (data.length == 0) {
            throw new IllegalArgumentException("data 不能为空");
        }
        if (data.length > HARD_LIMIT) {
            throw new IllegalArgumentException("文件超过 200MB 硬限制");
        }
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

        UploadPrepare prepare = withRetry("分片准备", true,
                () -> api.post(uploadPreparePath(scope, openid), prepareBody, UploadPrepare.class));
        if (prepare == null || prepare.uploadId() == null || prepare.uploadId().isBlank()) {
            throw new QqBotException("upload_prepare 未返回 upload_id");
        }
        return prepare;
    }

    /**
     * 逐片上传。
     * <p>
     * 偏移必须<b>累加</b>：{@code parts[].block_size} 是「该分片自己的大小」，
     * 顶层 {@code block_size} 才是客户端切片的固定块大小。两者在最后一片必然不同
     * （例如 12MB 文件下发 5MB/5MB/2MB 三片），用 {@code 序号 × 该片大小} 算偏移会把
     * 第 3 片算到 4MB 处，导致切片错位。
     */
    private void uploadParts(Scope scope, String openid, UploadPrepare prepare,
                             long totalSize, PartReader reader) {
        List<UploadPrepare.UploadPart> parts = orderParts(
                prepare.parts() == null ? List.of() : prepare.parts());
        if (parts.isEmpty()) {
            throw new QqBotException("upload_prepare 未返回 parts，无法分片上传");
        }
        long offset = 0;
        List<Slice> slices = new ArrayList<>(parts.size());
        for (int slot = 0; slot < parts.size(); slot++) {
            UploadPrepare.UploadPart part = parts.get(slot);
            long partSize = prepare.partSizeBytes(part);
            if (offset >= totalSize) {
                break;
            }
            int len = (int) Math.min(partSize, totalSize - offset);
            slices.add(new Slice(slot, offset, len, part));
            offset += len;
        }
        if (offset != totalSize) {
            throw new QqBotException("upload_prepare 分片总大小 " + offset
                    + " 与文件大小 " + totalSize + " 不一致，拒绝合并以免文件损坏");
        }
        int concurrency = prepare.uploadConfig() == null ? 1 : prepare.uploadConfig().concurrencyOrDefault();
        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, concurrency));
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (Slice slice : slices) {
                futures.add(pool.submit(() -> {
                    byte[] body;
                    try {
                        body = reader.read(slice.slot(), slice.from(), slice.len());
                    } catch (IOException e) {
                        throw new QqBotException("读取分片失败: slot=" + slice.slot(), e);
                    }
                    if (body.length == 0) {
                        return null;
                    }
                    // 官方 part_index 从 0 开始；响应里带了 index 就原样回传
                    int partIndex = slice.part().index() == null ? slice.slot() : slice.part().index();
                    putPresigned(slice.part().presignedUrl(), body);
                    finishPart(scope, openid, prepare.uploadId(), partIndex, body.length, md5Hex(body));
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

    /** 一片的分片信息：列表位、文件内偏移、长度、平台返回的分片体。 */
    private record Slice(int slot, long from, int len, UploadPrepare.UploadPart part) {
    }

    private FileInfo mergeUpload(Scope scope, String openid, FileType fileType, String name, String uploadId) {
        Map<String, Object> mergeBody = new LinkedHashMap<>();
        mergeBody.put("file_type", fileType.code());
        mergeBody.put("srv_send_msg", false);
        mergeBody.put("file_name", name);
        mergeBody.put("upload_id", uploadId);
        // srv_send_msg 固定 false：合并只换 file_info，重放不会多发消息
        return withRetry("分片合并", true, () -> api.post(filesPath(scope, openid), mergeBody, FileInfo.class));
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
        withRetry("分片完成", true, () -> api.post(uploadPartFinishPath(scope, openid), body, Object.class));
    }

        private void putPresigned(String url, byte[] data) {
        if (url == null || url.isBlank()) {
            throw new QqBotException("分片 presigned_url 为空");
        }
        withRetry("分片直传", true, () -> {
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

    /**
     * 按 {@code index} 升序排列分片，保证「列表第 i 块」与文件偏移的累加顺序一致。
     * <p>
     * 官方文档 index 从 0 开始（实测平台有从 1 开始的响应），且顺序不保证；
     * 偏移只依赖排序后的列表顺序累加，因此这里排序即可，不做 0/1 基换算。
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
