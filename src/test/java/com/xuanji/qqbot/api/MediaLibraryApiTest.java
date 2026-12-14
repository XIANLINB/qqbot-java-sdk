package com.xuanji.qqbot.api;

import com.xuanji.qqbot.http.ApiCall;
import com.xuanji.qqbot.http.Transport;
import com.xuanji.qqbot.model.media.MediaImagePage;
import com.xuanji.qqbot.model.media.MediaPrepareResult;
import com.xuanji.qqbot.model.media.MediaUploadResult;
import org.junit.jupiter.api.Test;

import java.io.RandomAccessFile;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MediaLibraryApiTest {

    static final class FakeTransport implements Transport {
        final List<Transport.RawRequest> requests = new ArrayList<>();

        @Override
        public Transport.RawResponse exchange(Transport.RawRequest request) {
            requests.add(request);
            String path = request.uri().getPath();
            String body;
            if ("PUT".equalsIgnoreCase(request.method())) {
                return new Transport.RawResponse(200,
                        Map.of("ETag", "\"574a841e3d2e8065\""),
                        new byte[0]);
            } else if (path.endsWith("/prepare")) {
                body = """
                        {"upload_id":"up1","presigned_url":"https://cos.example/p","expires_in":3600}
                        """;
            } else if (path.endsWith("/complete")) {
                body = """
                        {"image_id":"img1","url":"qqbot-media://image/v1/TOK","ttl":7776000,
                         "preview_url":"https://cos.example/preview"}
                        """;
            } else if (path.endsWith("/delete")) {
                body = "{}";
            } else {
                body = """
                        {"images":[{"image_id":"img1","url":"qqbot-media://image/v1/TOK",
                          "file_name":"kline.png","preview_url":"https://cos.example/p",
                          "created_at":1792051409,"expires_at":1792656210}],
                         "next_cursor":"N2","total":1}
                        """;
            }
            return new Transport.RawResponse(200, Map.of(), body.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static MediaLibraryApi api(FakeTransport t) {
        return new MediaLibraryApi(new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T"));
    }

    @Test
    void prepareSendsHashesAndType() {
        FakeTransport t = new FakeTransport();
        MediaPrepareResult r = api(t).prepare("kline.png", 40156, "image/png",
                "e10adc3949ba59abbe56e057f20f883e", "d5c5d9b5b3d5d9e0a1b2c3d4e5f60718293a4b5c");
        String body = new String(t.requests.get(0).body(), StandardCharsets.UTF_8);
        assertTrue(t.requests.get(0).uri().getPath().endsWith("/v2/media-images/prepare"));
        assertTrue(body.contains("\"file_name\":\"kline.png\""));
        assertTrue(body.contains("\"file_size\":40156"));
        assertTrue(body.contains("\"content_type\":\"image/png\""));
        assertTrue(body.contains("\"sha1\":"));
        assertEquals("up1", r.uploadId());
        assertEquals(3600L, r.expiresIn());
    }

    @Test
    void prepareAutoHashesFromBytes() {
        FakeTransport t = new FakeTransport();
        api(t).prepare("a.png".getBytes(StandardCharsets.UTF_8), "a.png");
        String body = new String(t.requests.get(0).body(), StandardCharsets.UTF_8);
        // "a.png" 的 MD5 = 49e2b7b7fba9e1b1b3ab7cf20c0d03a1 之类，只校验字段存在且为 32 位小写
        assertTrue(body.matches("(?s).*\"md5\":\"[0-9a-f]{32}\".*"));
        assertTrue(body.matches("(?s).*\"sha1\":\"[0-9a-f]{40}\".*"));
    }

    @Test
    void rejectsUnsupportedFormat() {
        assertThrows(IllegalArgumentException.class,
                () -> api(new FakeTransport()).prepare("a.bmp".getBytes(StandardCharsets.UTF_8), "a.bmp"));
    }

    @Test
    void rejectsOversizedImage() {
        assertThrows(IllegalArgumentException.class, () -> api(new FakeTransport()).prepare(
                "a.png", MediaLibraryApi.MAX_IMAGE_BYTES + 1, "image/png", "m", "s"));
    }

    @Test
    void rejectsExtensionTypeMismatch() {
        assertThrows(IllegalArgumentException.class, () -> api(new FakeTransport())
                .prepare("a.jpg", 100, "image/png", "m", "s"));
    }

    @Test
    void completeSendsUploadIdAndEtag() {
        FakeTransport t = new FakeTransport();
        MediaUploadResult r = api(t).complete("up1", "\"abcdef\"");
        String body = new String(t.requests.get(0).body(), StandardCharsets.UTF_8);
        assertTrue(t.requests.get(0).uri().getPath().endsWith("/v2/media-images/complete"));
        assertTrue(body.contains("\"upload_id\":\"up1\""));
        assertTrue(body.contains("\"md5\":\"abcdef\""));
        assertEquals("qqbot-media://image/v1/TOK", r.url());
        assertEquals(7_776_000L, r.ttl());
    }

    @Test
    void uploadStripsQuotesFromCosEtag() {
        FakeTransport t = new FakeTransport();
        api(t).upload("a.png".getBytes(StandardCharsets.UTF_8), "a.png");

        Transport.RawRequest complete = t.requests.stream()
                .filter(r -> r.uri().getPath().endsWith("/complete"))
                .findFirst().orElseThrow();
        String body = new String(complete.body(), StandardCharsets.UTF_8);
        assertTrue(body.contains("\"md5\":\"574a841e3d2e8065\""));
        assertFalse(body.contains("\\\"574a"));
    }

    @Test
    void normalizeWeakEtag() {
        assertEquals("574a841e", MediaLibraryApi.normalizeEtag("W/\"574A841E\""));
        assertEquals("574a841e", MediaLibraryApi.normalizeEtag("\"574a841e\""));
        assertEquals("574a841e", MediaLibraryApi.normalizeEtag("574a841e"));
        assertEquals(null, MediaLibraryApi.normalizeEtag("\"\""));
    }

    @Test
    void listWithAndWithoutCursor() {
        FakeTransport t = new FakeTransport();
        MediaImagePage page = api(t).list(null);
        assertEquals("/v2/media-images", t.requests.get(0).uri().getPath());
        assertTrue(page.hasMore());
        assertEquals(1L, page.total());
        assertEquals("img1", page.images().get(0).imageId());

        api(t).list("N2");
        assertTrue(t.requests.get(1).uri().getQuery().contains("cursor=N2"));
    }

    @Test
    void deleteHitsDeleteEndpoint() {
        FakeTransport t = new FakeTransport();
        api(t).delete("img1");
        assertTrue(t.requests.get(0).uri().getPath().endsWith("/v2/media-images/img1/delete"));
    }

    @Test
    void contentTypeMapping() {
        assertEquals("image/png", MediaLibraryApi.contentTypeOf("A.PNG"));
        assertEquals("image/jpeg", MediaLibraryApi.contentTypeOf("a.jpeg"));
        assertEquals("image/webp", MediaLibraryApi.contentTypeOf("a.webp"));
        assertFalse(MediaLibraryApi.ALLOWED_CONTENT_TYPES.contains("image/bmp"));
    }

    /** 空文件在读取前就拒绝，不浪费一次 prepare。 */
    @Test
    void rejectsEmptyFileBeforeReading() throws Exception {
        FakeTransport t = new FakeTransport();
        Path tmp = Files.createTempFile("media", ".png");
        try {
            assertThrows(IllegalArgumentException.class, () -> api(t).upload(tmp));
            assertTrue(t.requests.isEmpty(), "校验失败不应产生任何请求");
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** 超过 10MB 上限时先看 size 直接拒绝，不把文件整个读进内存。 */
    @Test
    void rejectsOversizedFileBeforeReading() throws Exception {
        FakeTransport t = new FakeTransport();
        Path tmp = Files.createTempFile("media", ".png");
        try (RandomAccessFile raf = new RandomAccessFile(tmp.toFile(), "rw")) {
            raf.setLength(MediaLibraryApi.MAX_IMAGE_BYTES + 1);
        }
        try {
            assertThrows(IllegalArgumentException.class, () -> api(t).upload(tmp));
            assertTrue(t.requests.isEmpty(), "校验失败不应产生任何请求");
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** close() 不拥有共享 Transport：关闭后同一个实例仍可继续上传。 */
    @Test
    void closeDoesNotBreakSharedTransport() {
        FakeTransport t = new FakeTransport();
        MediaLibraryApi api = api(t);
        api.upload("a.png".getBytes(StandardCharsets.UTF_8), "a.png");
        api.close();
        api.upload("b.png".getBytes(StandardCharsets.UTF_8), "b.png");

        assertEquals(2, t.requests.stream().filter(r -> r.uri().getPath().endsWith("/complete")).count());
    }
}
