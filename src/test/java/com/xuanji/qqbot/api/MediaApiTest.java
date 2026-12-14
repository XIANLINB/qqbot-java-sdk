package com.xuanji.qqbot.api;

import com.xuanji.qqbot.MediaSpec;
import com.xuanji.qqbot.exception.TransportException;
import com.xuanji.qqbot.http.ApiCall;
import com.xuanji.qqbot.http.Transport;
import com.xuanji.qqbot.model.media.FileType;
import com.xuanji.qqbot.model.media.Scope;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MediaApiTest {

    /**
     * 假传输：记录所有请求（含预签名直传的 PUT）。
     * <p>
     * 分片上传的直传也走 {@code Transport}，所以这里不需要本地 HTTP 服务器就能断言
     * 「哪一片、什么内容、传给了谁」。
     */
    static final class FakeTransport implements Transport {
        final List<Transport.RawRequest> requests = new ArrayList<>();
        /** upload_prepare 返回的顶层 block_size（客户端切片用） */
        String topBlockSize = "5";
        /** upload_prepare 返回的 parts JSON */
        String partsJson = "[{\"index\":0,\"presigned_url\":\"http://cdn.test/p0\",\"block_size\":\"5\"},"
                + "{\"index\":1,\"presigned_url\":\"http://cdn.test/p1\",\"block_size\":\"5\"}]";
        /** 前 N 个 /files 请求直接抛网络异常（模拟瞬时失败） */
        int failFilesTimes;

        @Override
        public Transport.RawResponse exchange(Transport.RawRequest request) {
            requests.add(request);
            String path = request.uri().getPath();
            if (path.endsWith("/upload_prepare")) {
                return json("{\"upload_id\":\"up1\",\"block_size\":\"" + topBlockSize
                        + "\",\"parts\":" + partsJson + ",\"upload_config\":{\"concurrency\":1}}");
            }
            if (path.endsWith("/upload_part_finish")) {
                return json("{}");
            }
            if (path.endsWith("/files")) {
                if (failFilesTimes > 0) {
                    failFilesTimes--;
                    throw new TransportException("模拟网络中断");
                }
                return json("{\"file_info\":\"FI\",\"ttl\":300}");
            }
            return json("{}");
        }

        private static Transport.RawResponse json(String body) {
            return new Transport.RawResponse(200, Map.of(), body.getBytes(StandardCharsets.UTF_8));
        }

        /** OpenAPI 请求路径（不含预签名直传的 PUT）。 */
        List<String> paths() {
            return requests.stream()
                    .filter(r -> !"PUT".equalsIgnoreCase(r.method()))
                    .map(r -> r.uri().getPath()).toList();
        }

        /** 预签名直传请求（PUT），按发出顺序。 */
        List<Transport.RawRequest> puts() {
            return requests.stream().filter(r -> "PUT".equalsIgnoreCase(r.method())).toList();
        }

        List<String> putBodies() {
            return puts().stream().map(r -> new String(r.body(), StandardCharsets.UTF_8)).toList();
        }

        String bodyOf(String pathSuffix) {
            return requests.stream()
                    .filter(r -> r.uri().getPath().endsWith(pathSuffix))
                    .map(r -> new String(r.body(), StandardCharsets.UTF_8))
                    .findFirst().orElseThrow();
        }

        List<String> bodiesOf(String pathSuffix) {
            return requests.stream()
                    .filter(r -> r.uri().getPath().endsWith(pathSuffix))
                    .map(r -> new String(r.body(), StandardCharsets.UTF_8)).toList();
        }
    }

    private static MediaApi api(FakeTransport t) {
        return new MediaApi(new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T"));
    }

    private static MediaApi api(FakeTransport t, int retry) {
        return new MediaApi(new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T"),
                new MediaSpec(Duration.ofSeconds(5), Duration.ofSeconds(5), retry));
    }

    // ---- 二进制直传（file_data）----

    /** ≤5MB 走官方「直接上传二进制数据」：单请求 files + file_data，不再有 base64 字段。 */
    @Test
    void binaryDirectUploadUsesFileDataField() {
        FakeTransport t = new FakeTransport();
        byte[] data = "hello".getBytes(StandardCharsets.UTF_8);
        api(t).uploadData(Scope.GROUP, "G1", FileType.IMAGE, data, "a.txt");

        assertEquals(List.of("/v2/groups/G1/files"), t.paths());
        String body = t.bodyOf("/files");
        assertTrue(body.contains("\"file_data\":\"" + Base64.getEncoder().encodeToString(data) + "\""), body);
        assertTrue(body.contains("\"file_name\":\"a.txt\""), body);
        assertTrue(body.contains("\"srv_send_msg\":false"), body);
        assertFalse(body.contains("\"base64\""), "平台没有 base64 字段: " + body);
        assertFalse(body.contains("\"upload_id\""), body);
        assertTrue(t.puts().isEmpty());
    }

    @Test
    void binaryDirectUploadRejectsEmptyData() {
        assertThrows(IllegalArgumentException.class,
                () -> api(new FakeTransport()).uploadData(Scope.GROUP, "G1", FileType.IMAGE, new byte[0], "a.bin"));
    }

    /** 超过 5MB 直传上限：自动回退分片（官方推荐），请求体里不再出现 file_data。 */
    @Test
    void binaryDirectUploadOverLimitFallsBackToChunked() {
        FakeTransport t = new FakeTransport();
        long size = MediaApi.DIRECT_UPLOAD_LIMIT + 1;
        t.topBlockSize = String.valueOf(size);
        t.partsJson = "[{\"index\":0,\"presigned_url\":\"http://cdn.test/p0\",\"block_size\":\""
                + size + "\"}]";
        byte[] data = new byte[(int) size];
        api(t).uploadData(Scope.GROUP, "G1", FileType.FILE, data, "big.bin");

        assertTrue(t.paths().contains("/v2/groups/G1/upload_prepare"), t.paths().toString());
        assertTrue(t.paths().contains("/v2/groups/G1/files"), t.paths().toString());
        assertTrue(t.bodiesOf("/files").stream().noneMatch(b -> b.contains("file_data")));
        assertTrue(t.bodyOf("/upload_prepare").contains("\"file_size\":\"5242881\""));
    }

    @Test
    void binaryDirectUploadOverLimitCannotSendAndUploadAtOnce() {
        FakeTransport t = new FakeTransport();
        byte[] data = new byte[(int) MediaApi.DIRECT_UPLOAD_LIMIT + 1];
        assertThrows(IllegalArgumentException.class,
                () -> api(t).uploadData(Scope.GROUP, "G1", FileType.FILE, data, "big.bin", true));
        assertTrue(t.requests.isEmpty());
    }

    /** ≤5MB 的本地文件也走直传（官方：本地小文件优先二进制直传，避免服务端下载失败）。 */
    @Test
    void smallFileUsesBinaryDirectUpload() throws Exception {
        FakeTransport t = new FakeTransport();
        java.nio.file.Path tmp = java.nio.file.Files.createTempFile("Bot", ".bin");
        java.nio.file.Files.write(tmp, new byte[]{1, 2, 3});
        try {
            api(t).uploadFile(Scope.C2C, "U1", FileType.FILE, tmp);
        } finally {
            java.nio.file.Files.deleteIfExists(tmp);
        }

        assertEquals(List.of("/v2/users/U1/files"), t.paths());
        assertTrue(t.bodyOf("/files").contains("\"file_data\""));
    }

    /** 阈值调小后走分片。 */
    @Test
    void fileAboveDirectThresholdGoesChunked() throws Exception {
        FakeTransport t = new FakeTransport();
        java.nio.file.Path tmp = java.nio.file.Files.createTempFile("Bot", ".bin");
        java.nio.file.Files.write(tmp, "hello".getBytes(StandardCharsets.UTF_8));
        try {
            api(t).uploadFile(Scope.C2C, "U1", FileType.FILE, tmp, "a.bin", 1L);
        } finally {
            java.nio.file.Files.deleteIfExists(tmp);
        }

        assertEquals(List.of(
                "/v2/users/U1/upload_prepare",
                "/v2/users/U1/upload_part_finish",
                "/v2/users/U1/files"), t.paths());
    }

    // ---- 分片偏移 ----

    /**
     * 分片偏移必须按「前缀累加」算：parts[].block_size 是该片自身大小，不是固定块大小。
     * 12 字节 / 块 5 的 5+5+2 三片，偏移应为 0 / 5 / 10。
     */
    @Test
    void multiPartSlicesUseCumulativeOffsets() {
        FakeTransport t = new FakeTransport();
        t.partsJson = "[{\"index\":0,\"presigned_url\":\"http://cdn.test/p0\",\"block_size\":\"5\"},"
                + "{\"index\":1,\"presigned_url\":\"http://cdn.test/p1\",\"block_size\":\"5\"},"
                + "{\"index\":2,\"presigned_url\":\"http://cdn.test/p2\",\"block_size\":\"2\"}]";
        api(t).uploadChunkedBytes(Scope.GROUP, "G1", FileType.FILE,
                "0123456789ab".getBytes(StandardCharsets.UTF_8), "a.bin");

        assertEquals(List.of("01234", "56789", "ab"), t.putBodies(),
                "切片必须来自偏移 0/5/10，用「序号×该片大小」会算成 0/5/4");
        List<String> finishes = t.bodiesOf("/upload_part_finish");
        assertEquals(3, finishes.size());
        assertTrue(finishes.get(0).contains("\"part_index\":0"), finishes.get(0));
        assertTrue(finishes.get(0).contains("\"block_size\":\"5\""), finishes.get(0));
        assertTrue(finishes.get(1).contains("\"part_index\":1"), finishes.get(1));
        assertTrue(finishes.get(2).contains("\"part_index\":2"), finishes.get(2));
        assertTrue(finishes.get(2).contains("\"block_size\":\"2\""), finishes.get(2));
    }

    /**
     * 官方真实规模：12MB 文件下发 5MB/5MB/2MB 三片，偏移必须分别是 0 / 5MB / 10MB。
     * <p>
     * 用「每 MB 填不同字节值」的方式标记区间，切片错位会立刻反映在首字节上。
     */
    @Test
    void twelveMegabyteFileSlicesAtFiveMegabyteBoundaries() {
        final int mb = 1024 * 1024;
        final int total = 12 * mb;
        byte[] data = new byte[total];
        for (int i = 0; i < total; i++) {
            data[i] = (byte) (i / mb);
        }
        FakeTransport t = new FakeTransport();
        t.topBlockSize = String.valueOf(5 * mb);
        t.partsJson = "[{\"index\":0,\"presigned_url\":\"http://cdn.test/p0\",\"block_size\":\"" + 5 * mb + "\"},"
                + "{\"index\":1,\"presigned_url\":\"http://cdn.test/p1\",\"block_size\":\"" + 5 * mb + "\"},"
                + "{\"index\":2,\"presigned_url\":\"http://cdn.test/p2\",\"block_size\":\"" + 2 * mb + "\"}]";

        api(t).uploadChunkedBytes(Scope.GROUP, "G1", FileType.FILE, data, "big.bin");

        List<byte[]> puts = t.puts().stream().map(Transport.RawRequest::body).toList();
        assertEquals(3, puts.size());
        assertEquals(5 * mb, puts.get(0).length);
        assertEquals(5 * mb, puts.get(1).length);
        assertEquals(2 * mb, puts.get(2).length);
        assertEquals(0, puts.get(0)[0], "第 1 片来自偏移 0MB");
        assertEquals(5, puts.get(1)[0], "第 2 片来自偏移 5MB");
        assertEquals(10, puts.get(2)[0], "第 3 片来自偏移 10MB（用「序号×该片大小」会算成 4MB）");
    }

    /** 平台没回 index 时，part_index 按官方 0 起始补。 */
    @Test
    void partIndexFallbackIsZeroBased() {        FakeTransport t = new FakeTransport();
        t.partsJson = "[{\"presigned_url\":\"http://cdn.test/p0\"},"
                + "{\"presigned_url\":\"http://cdn.test/p1\"}]";
        api(t).uploadChunkedBytes(Scope.GROUP, "G1", FileType.FILE,
                "1234567".getBytes(StandardCharsets.UTF_8), "a.bin");

        List<String> finishes = t.bodiesOf("/upload_part_finish");
        assertEquals(2, finishes.size());
        assertTrue(finishes.get(0).contains("\"part_index\":0"), finishes.get(0));
        assertTrue(finishes.get(1).contains("\"part_index\":1"), finishes.get(1));
    }

    /** 多分片：切片偏移按累加顺序，两片内容不能错位。 */
    @Test
    void multiPartSlicesAreAligned() {
        FakeTransport t = new FakeTransport();
        api(t).uploadChunkedBytes(Scope.GROUP, "G1", FileType.FILE,
                "1234567".getBytes(StandardCharsets.UTF_8), "a.bin");

        assertEquals(2, t.puts().size());
        assertEquals("12345", t.putBodies().get(0));
        assertEquals("67", t.putBodies().get(1));
    }

    /** 5 字节 = 1 块，平台 index 从 1 起：唯一一块仍必须落在偏移 0（按 index 算会整块跳过）。 */
    @Test
    void singlePartStartsAtOffsetZero() {
        FakeTransport t = new FakeTransport();
        t.partsJson = "[{\"index\":1,\"presigned_url\":\"http://cdn.test/p1\",\"block_size\":\"5\"}]";
        api(t).uploadChunkedBytes(Scope.GROUP, "G1", FileType.IMAGE,
                "hello".getBytes(StandardCharsets.UTF_8), "a.txt");

        assertFalse(t.bodyOf("/upload_prepare").contains("file_data"));
        assertEquals(1, t.puts().size());
        assertEquals("hello", t.putBodies().get(0));
        assertTrue(t.bodyOf("/upload_part_finish").contains("\"part_index\":1"),
                "响应里带了 index 就原样回传");
    }

    @Test
    void chunkedPathStreamsFileWithoutWholeFileRead() throws Exception {
        FakeTransport t = new FakeTransport();
        java.nio.file.Path tmp = java.nio.file.Files.createTempFile("Bot", ".bin");
        java.nio.file.Files.write(tmp, "1234567".getBytes(StandardCharsets.UTF_8));
        try {
            api(t).uploadChunked(Scope.GROUP, "G1", FileType.FILE, tmp, "a.bin");
        } finally {
            java.nio.file.Files.deleteIfExists(tmp);
        }
        assertEquals(2, t.puts().size());
        assertEquals("12345", t.putBodies().get(0));
        assertEquals("67", t.putBodies().get(1));
    }

    // ---- 重试语义 ----

    /** srv_send_msg=false 的上传是幂等的：网络抖动可以重试。 */
    @Test
    void idempotentUploadIsRetried() {
        FakeTransport t = new FakeTransport();
        t.failFilesTimes = 1;
        api(t, 1).uploadUrl(Scope.GROUP, "G1", FileType.IMAGE, "https://example.com/a.png");

        assertEquals(2, t.paths().stream().filter(p -> p.endsWith("/files")).count(),
                "一次失败后应重试一次");
    }

    /** srv_send_msg=true 会直接发消息，重放等于重复发送：不能自动重试。 */
    @Test
    void srvSendMsgUploadIsNotRetried() {
        FakeTransport t = new FakeTransport();
        t.failFilesTimes = 1;
        assertThrows(TransportException.class, () -> api(t, 2).uploadUrl(
                Scope.GROUP, "G1", FileType.IMAGE, "https://example.com/a.png", true, null));

        assertEquals(1, t.paths().stream().filter(p -> p.endsWith("/files")).count(),
                "srv_send_msg=true 失败必须直接抛出，不能重放");
    }

    @Test
    void md5Helpers() {
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", MediaApi.md5Hex(new byte[0]));
        assertEquals("da39a3ee5e6b4b0d3255bfef95601890afd80709", MediaApi.sha1Hex(new byte[0]));
    }
}
