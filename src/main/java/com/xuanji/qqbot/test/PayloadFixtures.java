package com.xuanji.qqbot.test;

import com.xuanji.qqbot.json.Json;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 真实报文加载器：把平台原始响应当测试数据用。
 * <p>
 * SDK 仓库 {@code src/test/resources/fixtures/} 存放着联调抓到的真实报文
 * （分享链接两层结构、身份组包装、论坛富文本、分片 1 起始序号…），可直接拷进自己工程。
 * 用法：
 * <pre>{@code
 * String raw = PayloadFixtures.read("/fixtures/guild-roles-wrapped.json");
 * JsonNode node = PayloadFixtures.json("/fixtures/forum-thread-paragraphs.json");
 * }</pre>
 * 查找顺序：先按 classpath 资源找，找不到再按文件系统路径找。
 */
public final class PayloadFixtures {

    private PayloadFixtures() {
    }

    /**
     * 读取报文原文。
     *
     * @param location classpath 资源（如 {@code /fixtures/x.json}）或文件系统路径
     * @return 原文（UTF-8）
     */
    public static String read(String location) {
        if (location == null || location.isBlank()) {
            throw new IllegalArgumentException("location 不能为空");
        }
        try (InputStream in = PayloadFixtures.class.getResourceAsStream(location)) {
            if (in != null) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            throw new IllegalStateException("读取 fixture 失败: " + location, e);
        }
        Path file = Path.of(location);
        if (Files.isRegularFile(file)) {
            try {
                return Files.readString(file, StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new IllegalStateException("读取 fixture 失败: " + location, e);
            }
        }
        throw new IllegalStateException("fixture 不存在（classpath 或文件系统都找不到）: " + location);
    }

    /**
     * 读取并解析为 JSON 树。
     *
     * @param location classpath 资源或文件系统路径
     * @return JSON 树
     */
    public static JsonNode json(String location) {
        try {
            return Json.mapper().readTree(read(location));
        } catch (IOException e) {
            throw new IllegalStateException("fixture 不是合法 JSON: " + location, e);
        }
    }
}
