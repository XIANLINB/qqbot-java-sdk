package com.xuanji.qqbot.test;

import com.xuanji.qqbot.http.Transport;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * 记录型假传输：拦截全部 HTTP（含预签名直传的 PUT），按路径返回预设响应。
 * <p>
 * 用它给机器人注入替身，就能离线写契约测试——不需要真实机器人、不联网、毫秒级：
 * <pre>{@code
 * FakeTransport fake = new FakeTransport()
 *         .withAccessToken()
 *         .respond("/v2/groups/G1/messages", "{\"id\":\"M1\"}");
 * Bot bot = Bot.builder().appId("1").appSecret("s").transport(fake).build();
 *
 * bot.proactiveMsgGroup("G1", "hi");
 * assertEquals("/v2/groups/G1/messages", fake.last().uri().getPath());
 * }</pre>
 * 未预设的路径默认回 {@code {}}；需要数组返回的列表接口用 {@link #respond(String, String)} 预设 {@code "[]"}。
 *
 * @see PayloadFixtures 配套的真实报文加载器（fixtures 见 SDK 仓库 src/test/resources/fixtures/）
 */
public class FakeTransport implements Transport {

    private final List<RawRequest> requests = new ArrayList<>();
    private final Map<String, Function<RawRequest, String>> responses = new LinkedHashMap<>();

    /**
     * 预设某路径的响应体（精确匹配 {@code request.uri().getPath()}）。
     *
     * @param path 路径，如 {@code /v2/groups/G1/messages}
     * @param body 响应体 JSON
     * @return 自身（链式）
     */
    public FakeTransport respond(String path, String body) {
        responses.put(Objects.requireNonNull(path, "path"), r -> body);
        return this;
    }

    /**
     * 预设某路径的动态响应体（可按请求内容生成）。
     *
     * @param path   路径
     * @param bodyFactory 响应体生成器
     * @return 自身（链式）
     */
    public FakeTransport respond(String path, Function<RawRequest, String> bodyFactory) {
        responses.put(Objects.requireNonNull(path, "path"), Objects.requireNonNull(bodyFactory, "bodyFactory"));
        return this;
    }

    /**
     * 预设 {@code /app/getAppAccessToken} 的标准响应（{@code {"access_token":"T","expires_in":7200}}）。
     *
     * @return 自身（链式）
     */
    public FakeTransport withAccessToken() {
        return respond("/app/getAppAccessToken", "{\"access_token\":\"T\",\"expires_in\":7200}");
    }

    @Override
    public RawResponse exchange(RawRequest request) {
        requests.add(request);
        Function<RawRequest, String> factory = responses.get(request.uri().getPath());
        String body = factory == null ? "{}" : factory.apply(request);
        return new RawResponse(200, Map.of("x-tps-trace-id", "FAKE-TRACE"),
                body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * @return 全部已记录请求（含 token 获取与预签名直传）
     */
    public List<RawRequest> requests() {
        return List.copyOf(requests);
    }

    /**
     * @return 只含 OpenAPI 请求（剔除 token 获取与预签名直传 PUT）
     */
    public List<RawRequest> apiRequests() {
        return requests.stream()
                .filter(r -> !r.uri().getPath().equals("/app/getAppAccessToken"))
                .filter(r -> !"PUT".equalsIgnoreCase(r.method()))
                .toList();
    }

    /**
     * @return 预签名直传请求（PUT）
     */
    public List<RawRequest> putRequests() {
        return requests.stream()
                .filter(r -> "PUT".equalsIgnoreCase(r.method()))
                .toList();
    }

    /**
     * @return 最后一个请求
     */
    public RawRequest last() {
        if (requests.isEmpty()) {
            throw new IllegalStateException("没有发出任何请求");
        }
        return requests.get(requests.size() - 1);
    }

    /**
     * 清空记录（每个断言前调用，避免串味）。
     */
    public void clear() {
        requests.clear();
    }
}
