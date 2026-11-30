package com.xuanji.qqbot.model.channel;

import java.util.List;

/**
 * 频道 Embed 消息体（官方 {@code MessageEmbed}）。
 * <p>
 * <b>仅频道域可用</b>：文字子频道与频道私信支持发送，单聊/群聊不支持，机器人也收不到 Embed。
 * 平台在文档里称其为「一种特殊的 ark」，但用的是独立的 {@code embed} 字段。
 * <p>
 * 请求体形如 {@code {"embed":{"title":"标题","prompt":"消息通知","thumbnail":{"url":"..."},
 * "fields":[{"name":"当前等级：黄金"}]}}}。
 *
 * @param title     标题
 * @param prompt    提示语（客户端展示在标题上方）
 * @param thumbnail 缩略图（选填）
 * @param fields    字段列表，每项只有 {@code name}
 */
public record Embed(String title, String prompt, Thumbnail thumbnail, List<Field> fields) {

    /**
     * 缩略图。
     *
     * @param url 公网图片地址
     */
    public record Thumbnail(String url) {
    }

    /**
     * 字段项。
     *
     * @param name 文本内容
     */
    public record Field(String name) {
    }

    /**
     * 便捷构造：只要标题 + 若干行文本。
     *
     * @param title  标题
     * @param fields 字段文本列表
     * @return Embed
     */
    public static Embed of(String title, List<String> fields) {
        return new Embed(title, null, null,
                fields == null ? List.of() : fields.stream().map(Field::new).toList());
    }

    /**
     * 便捷构造：标题 + 提示语 + 缩略图 + 若干行文本。
     *
     * @param title       标题
     * @param prompt      提示语，可 null
     * @param thumbnailUrl 缩略图地址，可 null
     * @param fields      字段文本列表
     * @return Embed
     */
    public static Embed of(String title, String prompt, String thumbnailUrl, List<String> fields) {
        return new Embed(title, prompt,
                thumbnailUrl == null || thumbnailUrl.isBlank() ? null : new Thumbnail(thumbnailUrl),
                fields == null ? List.of() : fields.stream().map(Field::new).toList());
    }
}
