package com.xuanji.qqbot.api;

import com.xuanji.qqbot.http.ApiCall;
import com.xuanji.qqbot.http.Transport;
import com.xuanji.qqbot.model.media.FileType;
import com.xuanji.qqbot.model.media.Scope;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MediaApiTest {

    /**
     * 假传输：记录所有请求（含预签名直传的 PUT）。
     * <p>
     * 分片上传的直传也走 {@code Transport}，所以这里不需要本地 HTTP 服务器就能断言
     * 「哪一片、什么内容、传给了谁」。
     */
    static final class FakeTransport implements Transport {
        final List<Transport.RawRequest> requests = new ArrayList<>();

        @Override
        public Transport.RawResponse exchange(Transport.RawRequest request) {
            requests.add(request);
            String path = request.uri().getPath();
            if (path.endsWith("/upload_prepare")) {
                // 平台实测：parts[].index 从 1 开始（见 fixtures/chunked-prepare-1based.json）
                String body = """
                        {"upload_id":"up1","block_size":"5","parts":[
                          {"index":1,"presigned_url":"http://cdn.test/p1","block_size":"5"},
                          {"index":2,"presigned_url":"http://cdn.test/p2","block_size":"5"}
                        ],"upload_config":{"concurrency":1}}
                        """;
                return json(body);
            }
            if (path.endsWith("/upload_part_finish")) {
                return json("{}");
            }
            if (path.endsWith("/files")) {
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

        /** 预签名直传请求（PUT）。 */
        List<Transport.RawRequest> puts() {
            return requests.stream().filter(r -> "PUT".equalsIgnoreCase(r.method())).toList();
        }
    }

    private static MediaApi api(FakeTransport t) {
        return new MediaApi(new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T"));
    }

    /**
     * 平台不接受 files 接口的 base64 字段（实测 40093007），因此 uploadBase64 走官方分片链路，
     * 且请求体里不应再出现 base64。
     */
    @Test
    void uploadBase64GoesThroughChunkedFlow() {
        FakeTransport t = new FakeTransport();
        api(t).uploadBase64(Scope.GROUP, "G1", FileType.IMAGE, "hello".getBytes(StandardCharsets.UTF_8), "a.txt");

        assertEquals(List.of(
                "/v2/groups/G1/upload_prepare",
                "/v2/groups/G1/upload_part_finish",
                "/v2/groups/G1/files"), t.paths());
        String prepareBody = new String(t.requests.get(0).body(), StandardCharsets.UTF_8);
        assertFalse(prepareBody.contains("base64"), "请求体不应再带 base64 字段: " + prepareBody);

        // 5 字节 = 1 块：平台 index 从 1 起，唯一一块必须落在偏移 0（按 index 算会整块跳过）
        assertEquals(1, t.puts().size());
        assertEquals("hello", new String(t.puts().get(0).body(), StandardCharsets.UTF_8));
    }

    /** 多分片：切片偏移按列表顺序，两片内容不能错位。 */
    @Test
    void multiPartSlicesAreAligned() {
        FakeTransport t = new FakeTransport();
        api(t).uploadChunkedBytes(Scope.GROUP, "G1", FileType.FILE,
                "1234567".getBytes(StandardCharsets.UTF_8), "a.bin");

        assertEquals(2, t.puts().size());
        assertEquals("12345", new String(t.puts().get(0).body(), StandardCharsets.UTF_8));
        assertEquals("67", new String(t.puts().get(1).body(), StandardCharsets.UTF_8));
    }

    /** 阈值以内的本地文件同样走分片（不再有 base64 分支）。 */
    @Test
    void smallFileGoesChunked() throws Exception {
        FakeTransport t = new FakeTransport();
        java.nio.file.Path tmp = java.nio.file.Files.createTempFile("Bot", ".bin");
        java.nio.file.Files.write(tmp, new byte[]{1, 2, 3});
        try {
            api(t).uploadFile(Scope.C2C, "U1", FileType.FILE, tmp);
        } finally {
            java.nio.file.Files.deleteIfExists(tmp);
        }

        assertEquals(List.of(
                "/v2/users/U1/upload_prepare",
                "/v2/users/U1/upload_part_finish",
                "/v2/users/U1/files"), t.paths());
        assertEquals(1, t.puts().size());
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
        assertEquals("12345", new String(t.puts().get(0).body(), StandardCharsets.UTF_8));
        assertEquals("67", new String(t.puts().get(1).body(), StandardCharsets.UTF_8));
    }

    @Test
    void md5Helpers() {
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", MediaApi.md5Hex(new byte[0]));
        assertEquals("da39a3ee5e6b4b0d3255bfef95601890afd80709", MediaApi.sha1Hex(new byte[0]));
    }
}
