package com.xuanji.qqbot.model.message;

import com.xuanji.qqbot.model.channel.Embed;

import java.util.List;
import java.util.Objects;

/**
 * 统一发消息模型：一套字段覆盖群聊 / 单聊 / 频道 / 频道私信四种场景。
 * <p>
 * 为什么不直接用 {@link PostMessage}：PostMessage 是群聊/单聊的请求体
 * （{@code msg_type} + content/markdown/media/ark/card…），而频道域没有 msg_type，
 * 类型由「用了哪个字段」决定（{@code content} / {@code markdown} / {@code image} / {@code embed}）。
 * 两套模型在这里收敛，路由差异由 {@code com.xuanji.qqbot.reply.ReplyRouter} 处理。
 * <p>
 * 用法：
 * <pre>{@code
 * bot.reply(event, OutgoingMessage.text("收到"));            // 四个场景都能用
 * bot.reply(event, OutgoingMessage.image("https://…/a.png")); // 频道图片
 * bot.reply(event, OutgoingMessage.embed(Embed.of("标题", List.of("第一行")))); // 频道 Embed
 * }</pre>
 *
 * @param post     群聊/单聊消息体（image / embed 场景下为 null）
 * @param text     文本
 * @param markdown Markdown 全文
 * @param imageUrl 频道图片公网地址
 * @param embed    频道 / 频道私信 Embed
 */
public record OutgoingMessage(
        PostMessage post,
        String text,
        String markdown,
        String imageUrl,
        Embed embed
) {

    /**
     * 文本消息（四个场景通用）。
     *
     * @param text 文本
     * @return 消息
     */
    public static OutgoingMessage text(String text) {
        return of(PostMessage.text(text));
    }

    /**
     * 文本消息并携带自动建议（官方仅支持单聊）。
     *
     * @param text          文本
     * @param suggestPrompt 自动建议，最多 3 项
     * @return 消息
     */
    public static OutgoingMessage text(String text, List<SuggestPrompt> suggestPrompt) {
        return of(PostMessage.text(text).withSuggestPrompt(suggestPrompt));
    }

    /**
     * Markdown 消息（四个场景通用；频道域按 Markdown 文本下发）。
     *
     * @param markdown Markdown 全文
     * @return 消息
     */
    public static OutgoingMessage markdown(String markdown) {
        return of(PostMessage.markdown(markdown));
    }

    /**
     * Markdown 消息并携带自动建议（官方仅支持单聊）。
     *
     * @param markdown      Markdown 全文
     * @param suggestPrompt 自动建议，最多 3 项
     * @return 消息
     */
    public static OutgoingMessage markdown(String markdown, List<SuggestPrompt> suggestPrompt) {
        return of(PostMessage.markdown(markdown).withSuggestPrompt(suggestPrompt));
    }

    /**
     * Markdown 消息，可选择图片转存失败时中断发送。
     *
     * @param markdown                 Markdown 全文
     * @param forceVerifyImageResource true=图片转存失败时返回错误且不发送
     * @return 消息
     */
    public static OutgoingMessage markdown(String markdown, boolean forceVerifyImageResource) {
        return of(PostMessage.markdown(markdown, forceVerifyImageResource));
    }

    /**
     * 带键盘的 Markdown（群聊/单聊）。
     *
     * @param markdown Markdown 全文
     * @param keyboard 键盘
     * @return 消息
     */
    public static OutgoingMessage markdown(String markdown,
                                           com.xuanji.qqbot.model.keyboard.Keyboard keyboard) {
        return of(PostMessage.markdownWithKeyboard(markdown, keyboard));
    }

    /**
     * 富媒体消息（群聊/单聊，{@code file_info} 来自上传接口；频道域不支持，会抛异常）。
     *
     * @param fileInfo 上传返回的 file_info
     * @return 消息
     */
    public static OutgoingMessage media(String fileInfo) {
        return of(PostMessage.media(fileInfo));
    }

    /**
     * Ark 结构化卡片（群聊、单聊、频道均可发；频道按 {@code ark} 字段下发）。
     *
     * @param ark Ark
     * @return 消息
     */
    public static OutgoingMessage ark(ArkMsg ark) {
        return of(PostMessage.ark(ark));
    }

    /**
     * 图文卡片（群聊/单聊）。
     *
     * @param card 图文卡片
     * @return 消息
     */
    public static OutgoingMessage card(ImageTextCard card) {
        return of(PostMessage.card(card));
    }

    /**
     * 频道图片消息（{@code image} 字段传公网 URL，平台转存；单聊/群聊用 {@link #media}）。
     *
     * @param imageUrl 公网图片地址
     * @return 消息
     */
    public static OutgoingMessage image(String imageUrl) {
        Objects.requireNonNull(imageUrl, "imageUrl");
        return new OutgoingMessage(null, null, null, imageUrl, null);
    }

    /**
     * 频道 / 频道私信 Embed 消息（单聊/群聊不支持 Embed）。
     *
     * @param embed Embed 内容
     * @return 消息
     */
    public static OutgoingMessage embed(Embed embed) {
        Objects.requireNonNull(embed, "embed");
        return new OutgoingMessage(null, null, null, null, embed);
    }

    /**
     * 包装既有 {@link PostMessage}（保留其全部字段，如 msg_type / message_reference / input_notify）。
     *
     * @param body 消息体
     * @return 消息
     */
    public static OutgoingMessage of(PostMessage body) {
        Objects.requireNonNull(body, "body");
        return new OutgoingMessage(body, body.content(),
                body.markdown() == null ? null : body.markdown().content(), null, null);
    }

    /**
     * @return 群聊/单聊消息体；频道专有消息（image / embed）为 null
     */
    public PostMessage post() {
        return post;
    }

    /**
     * 为群聊/单聊消息设置自动建议；频道消息没有该字段。
     *
     * @param suggestPrompt 自动建议
     * @return 新消息
     */
    public OutgoingMessage withSuggestPrompt(List<SuggestPrompt> suggestPrompt) {
        if (post == null) {
            throw new IllegalArgumentException("当前消息不是群聊/单聊消息，不能设置 suggest_prompt");
        }
        return of(post.withSuggestPrompt(suggestPrompt));
    }

    /**
     * @return 文本；无文本为 null
     */
    public String text() {
        return text;
    }

    /**
     * @return Markdown 全文；无 Markdown 为 null
     */
    public String markdown() {
        return markdown;
    }

    /**
     * @return 频道图片地址；无为 null
     */
    public String imageUrl() {
        return imageUrl;
    }

    /**
     * @return 频道 Embed；无为 null
     */
    public Embed embed() {
        return embed;
    }
}
