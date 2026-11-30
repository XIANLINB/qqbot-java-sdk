package com.xuanji.qqbot.api;

import com.sun.net.httpserver.HttpServer;
import com.xuanji.qqbot.http.ApiCall;
import com.xuanji.qqbot.http.Transport;
import com.xuanji.qqbot.model.media.FileType;
import com.xuanji.qqbot.model.media.Scope;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MediaApiTest {

    /** 记录 OpenAPI 请求；分片预签名地址指向本测试起的假对象存储。 */
    static final class FakeTransport implements Transport {
        final List<Transport.RawRequest> requests = new ArrayList<>();
        private String putBase = "http://127.0.0.1:1/put";

        void putBase(String putBase) {
            this.putBase = putBase;
        }

        @Override
        public Transport.RawResponse exchange(Transport.RawRequest request) {
            requests.add(request);
            String path = request.uri().getPath();
            if (path.endsWith("/upload_prepare")) {
                String body = """
                        {"upload_id":"up1","block_size":"5","parts":[
                          {"index":1,"presigned_url":"%s?part=1","block_size":"5"},
                          {"index":2,"presigned_url":"%s?part=2","block_size":"5"}
                        ],"upload_config":{"concurrency":1}}
                        """.formatted(putBase, putBase);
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

        List<String> paths() {
            return requests.stream().map(r -> r.uri().getPath()).toList();
        }
    }

    /** 假对象存储：任何 PUT 都回 200，并记录收到的内容。 */
    static final class LocalPut implements AutoCloseable {
        private final HttpServer server;
        private final java.util.Map<String, byte[]> parts = new java.util.concurrent.ConcurrentHashMap<>();

        private LocalPut(HttpServer server) {
            this.server = server;
        }

        static LocalPut start() throws IOException {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            LocalPut holder = new LocalPut(server);
            server.createContext("/put", exchange -> {
                holder.parts.put(exchange.getRequestURI().getQuery(),
                        exchange.getRequestBody().readAllBytes());
                exchange.sendResponseHeaders(200, -1);
                exchange.close();
            });
            server.start();
            return holder;
        }

        String base() {
            return "http://127.0.0.1:" + server.getAddress().getPort() + "/put";
        }

        /**
         * @param query 形如 {@code part=1}
         * @return 该分片收到的字节
         */
        byte[] part(String query) {
            return parts.get(query);
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }

    /**
     * 平台不接受 files 接口的 base64 字段（实测 40093007），因此 uploadBase64 走官方分片链路，
     * 且请求体里不应再出现 base64。
     */
    @Test
    void uploadBase64GoesThroughChunkedFlow() throws Exception {
        try (LocalPut put = LocalPut.start()) {
            FakeTransport t = new FakeTransport();
            t.putBase(put.base());
            MediaApi api = new MediaApi(new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T"));

            api.uploadBase64(Scope.GROUP, "G1", FileType.IMAGE, "hello".getBytes(StandardCharsets.UTF_8), "a.txt");

            assertEquals(List.of(
                    "/v2/groups/G1/upload_prepare",
                    "/v2/groups/G1/upload_part_finish",
                    "/v2/groups/G1/files"), t.paths());
            String prepareBody = new String(t.requests.get(0).body(), StandardCharsets.UTF_8);
            assertFalse(prepareBody.contains("base64"), "请求体不应再带 base64 字段: " + prepareBody);
            // 5 字节 = 1 块：平台 index 从 1 起，唯一一块必须落在偏移 0，不能被判越界跳过
            assertEquals("hello", new String(put.part("part=1"), StandardCharsets.UTF_8));
            assertEquals("FI", api.uploadBase64(Scope.GROUP, "G1", FileType.IMAGE,
                    "hello".getBytes(StandardCharsets.UTF_8), "a.txt").fileInfo());
        }
    }

    /** 多分片：平台 index 从 1 起时，切片偏移仍按列表顺序，两片内容不能错位。 */
    @Test
    void multiPartSlicesAreAligned() throws Exception {
        try (LocalPut put = LocalPut.start()) {
            FakeTransport t = new FakeTransport();
            t.putBase(put.base());
            MediaApi api = new MediaApi(new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T"));

            api.uploadChunkedBytes(Scope.GROUP, "G1", FileType.FILE,
                    "1234567".getBytes(StandardCharsets.UTF_8), "a.bin");

            assertEquals("12345", new String(put.part("part=1"), StandardCharsets.UTF_8));
            assertEquals("67", new String(put.part("part=2"), StandardCharsets.UTF_8));
        }
    }

    /** 阈值以内的本地文件同样走分片（不再有 base64 分支）。 */
    @Test
    void smallFileGoesChunked() throws Exception {
        try (LocalPut put = LocalPut.start()) {
            FakeTransport t = new FakeTransport();
            t.putBase(put.base());
            MediaApi api = new MediaApi(new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T"));

            java.nio.file.Path tmp = java.nio.file.Files.createTempFile("Bot", ".bin");
            java.nio.file.Files.write(tmp, new byte[]{1, 2, 3});
            try {
                api.uploadFile(Scope.C2C, "U1", FileType.FILE, tmp);
            } finally {
                java.nio.file.Files.deleteIfExists(tmp);
            }

            assertEquals(List.of(
                    "/v2/users/U1/upload_prepare",
                    "/v2/users/U1/upload_part_finish",
                    "/v2/users/U1/files"), t.paths());
        }
    }

    @Test
    void md5Helpers() {
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", MediaApi.md5Hex(new byte[0]));
        assertEquals("da39a3ee5e6b4b0d3255bfef95601890afd80709", MediaApi.sha1Hex(new byte[0]));
    }
}
