package com.xuanji.qqbot.http;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.TreeMap;

/**
 * 底层 HTTP 传输抽象。
 * <p>
 * 测试可注入假实现；默认实现为 {@link JdkTransport}（JDK HttpClient，零三方 HTTP 库）。
 */
public interface Transport extends AutoCloseable {
    /**
     * 执行一次 HTTP 请求。
     *
     * @param request 方法、URI、请求头、请求体
     * @return 状态码、响应头、响应体
     */
    RawResponse exchange(RawRequest request);

    @Override
    default void close() {
    }

    /**
     * 原始 HTTP 请求。
     *
     * @param method  HTTP 方法，如 GET/POST/DELETE/PUT
     * @param uri     完整 URI
     * @param headers 请求头（如 Authorization）
     * @param body    请求体字节，可为 null/空
     */
    record RawRequest(
            String method,
            URI uri,
            Map<String, String> headers,
            byte[] body
    ) {
        public RawRequest {
            headers = headers == null ? Map.of() : Map.copyOf(headers);
            body = body == null ? new byte[0] : body;
        }

        /**
         * 脱敏 toString：Authorization 等请求头与请求体不能原样进日志/诊断。
         *
         * @return 安全描述
         */
        @Override
        public String toString() {
            Map<String, String> safe = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            headers.forEach((k, v) -> safe.put(k,
                    k != null && k.equalsIgnoreCase("Authorization") ? "****" : v));
            return "RawRequest[method=" + method + ", uri=" + uri
                    + ", headers=" + safe + ", bodyBytes=" + body.length + "]";
        }
    }

    /**
     * 原始 HTTP 响应。
     *
     * @param status  HTTP 状态码（200/204/201 等见官方 API 调用指南）
     * @param headers 响应头
     * @param body    响应体
     */
    record RawResponse(int status, Map<String, String> headers, byte[] body) {
        /**
         * @return 响应体 UTF-8 字符串
         */
        public String bodyAsString() {
            return body == null ? "" : new String(body, java.nio.charset.StandardCharsets.UTF_8);
        }

        /**
         * 按忽略大小写取响应头。
         *
         * @param name 头名称，如 X-Tps-trace-ID
         * @return 头值，不存在时为 null
         */
        public String header(String name) {
            if (headers == null || name == null) {
                return null;
            }
            for (Map.Entry<String, String> e : headers.entrySet()) {
                if (e.getKey().equalsIgnoreCase(name)) {
                    return e.getValue();
                }
            }
            return null;
        }
    }

    /**
     * 基于 JDK {@link HttpClient} 的默认传输实现。
     */
    final class JdkTransport implements Transport {
        /** 单次响应体上限：平台正常报文远小于该值，防止异常/恶意响应把堆打满。 */
        private static final int MAX_RESPONSE_BYTES = 2 * 1024 * 1024;
        private final HttpClient client;
        private final Duration requestTimeout;
        private final boolean ownsClient;

        /**
         * @param connectTimeout 连接超时
         * @param requestTimeout 单次请求超时
         */
        public JdkTransport(Duration connectTimeout, Duration requestTimeout) {
            this(HttpClient.newBuilder()
                    .connectTimeout(connectTimeout)
                    .version(HttpClient.Version.HTTP_1_1)
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build(), requestTimeout, true);
        }

        /**
         * 复用外部 HttpClient（多通道共享连接池/selector 线程）。
         *
         * @param client         共享 client
         * @param requestTimeout 单次请求超时
         * @param ownsClient     是否由本实例负责关闭 client
         */
        public JdkTransport(HttpClient client, Duration requestTimeout, boolean ownsClient) {
            this.client = client;
            this.requestTimeout = requestTimeout;
            this.ownsClient = ownsClient;
        }

        /**
         * 共享同一个 HttpClient、只替换单次请求超时的视图。
         * 用于素材直传等需要独立超时、但不希望新建连接池的场景。
         *
         * @param timeout 单次请求超时；null 表示沿用当前值
         * @return 新的 Transport 视图（不拥有 client）
         */
        public JdkTransport withRequestTimeout(Duration timeout) {
            return new JdkTransport(client, timeout == null ? requestTimeout : timeout, false);
        }

        private static byte[] readLimited(java.io.InputStream in, int max) throws java.io.IOException {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > max) {
                    throw new com.xuanji.qqbot.exception.TransportException(
                            "HTTP 响应体超过上限 " + max + "B");
                }
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }

        @Override
        public void close() {
            if (!ownsClient) {
                return;
            }
            // JDK 21+ HttpClient 实现 AutoCloseable；JDK 17 上不会命中，属于尽力而为。
            if (client instanceof AutoCloseable closeable) {
                try {
                    closeable.close();
                } catch (Exception ignored) {
                    // 关闭失败不影响进程退出
                }
            }
        }

        @Override
        public RawResponse exchange(RawRequest request) {
            try {
                HttpRequest.Builder builder = HttpRequest.newBuilder(request.uri())
                        .timeout(requestTimeout)
                        .method(request.method(), request.body().length == 0
                                ? HttpRequest.BodyPublishers.noBody()
                                : HttpRequest.BodyPublishers.ofByteArray(request.body()));
                request.headers().forEach(builder::header);
                HttpResponse<java.io.InputStream> resp = client.send(builder.build(),
                        HttpResponse.BodyHandlers.ofInputStream());
                var headerMap = new TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER);
                resp.headers().map().forEach((k, v) -> {
                    if (v != null && !v.isEmpty()) {
                        headerMap.put(k, v.get(0));
                    }
                });
                long contentLength = resp.headers().firstValueAsLong("Content-Length").orElse(-1);
                if (contentLength > MAX_RESPONSE_BYTES) {
                    resp.body().close();
                    throw new com.xuanji.qqbot.exception.TransportException(
                            "HTTP 响应体过大: " + contentLength + "B（上限 " + MAX_RESPONSE_BYTES + "B）");
                }
                byte[] body;
                try (java.io.InputStream in = resp.body()) {
                    body = readLimited(in, MAX_RESPONSE_BYTES);
                }
                return new RawResponse(resp.statusCode(), headerMap, body);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new com.xuanji.qqbot.exception.TransportException("HTTP 请求被中断");
            } catch (java.io.IOException e) {
                throw new com.xuanji.qqbot.exception.TransportException(
                        "HTTP " + request.method() + " " + request.uri() + " 失败: " + e.getMessage(), e);
            }
        }
    }
}
