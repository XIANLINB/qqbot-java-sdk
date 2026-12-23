package com.xuanji.qqbot.model.message;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.xuanji.qqbot.model.keyboard.Keyboard;

import java.util.List;

/**
 * 发消息请求体（单聊/群聊共用）。
 * <p>
 * 官方发送类型：
 * 0=文本 content · 2=Markdown markdown · 3=Ark 卡片 ark ·
 * 6=输入中 input_notify · 7=富媒体 media · 8=图文卡片 card
 * <p>
 * 被动：msg_id 与 event_id 二选一；msg_seq 与 msg_id 联用。
 * markdown 与 content 互斥；markdown 模板 ID 已废弃，请用 content 原生语法。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public record PostMessage(
        /** 0/2/3/6/7/8 */
        @JsonProperty("msg_type") Integer msgType,
        /** 文本；msg_type=0 */
        @JsonProperty("content") String content,
        /** Markdown；msg_type=2 */
        @JsonProperty("markdown") Markdown markdown,
        /** 内嵌键盘；与 markdown 搭配，≤5 行×5 列 */
        @JsonProperty("keyboard") Keyboard keyboard,
        /** 被动回复原消息 id */
        @JsonProperty("msg_id") String msgId,
        /** 被动回复事件信封 id */
        @JsonProperty("event_id") String eventId,
        /** 与 msg_id 联用的序号 */
        @JsonProperty("msg_seq") Integer msgSeq,
        /** 富媒体；msg_type=7 */
        @JsonProperty("media") MediaInfo media,
        /** 引用展示 */
        @JsonProperty("message_reference") MessageReference messageReference,
        /** 互动召回 */
        @JsonProperty("is_wakeup") Boolean isWakeup,
        /** 输入中；msg_type=6 */
        @JsonProperty("input_notify") InputNotify inputNotify,
        /** Ark 卡片；msg_type=3 */
        @JsonProperty("ark") ArkMsg ark,
        /** 图文卡片；msg_type=8 */
        @JsonProperty("card") ImageTextCard card,
        /** 自动建议；仅单聊文本/Markdown，最多 3 项 */
        @JsonProperty("suggest_prompt") List<SuggestPrompt> suggestPrompt
) {
    /**
     * 兼容 1.1.x 的 13 参数构造器（不含 {@code suggest_prompt}）。
     */
    public PostMessage(Integer msgType, String content, Markdown markdown, Keyboard keyboard,
                       String msgId, String eventId, Integer msgSeq, MediaInfo media,
                       MessageReference messageReference, Boolean isWakeup, InputNotify inputNotify,
                       ArkMsg ark, ImageTextCard card) {
        this(msgType, content, markdown, keyboard, msgId, eventId, msgSeq, media,
                messageReference, isWakeup, inputNotify, ark, card, null);
    }

    /**
     * 文本消息。
     *
     * @param content 文本
     * @return 消息体
     */
    public static PostMessage text(String content) {
        return new PostMessage(MsgType.TEXT.code(), content, null, null,
                null, null, null, null, null, null, null, null, null);
    }

    /**
     * Markdown 消息（原生语法）。
     *
     * @param content Markdown
     * @return 消息体
     */
    public static PostMessage markdown(String content) {
        return markdown(content, null);
    }

    /**
     * Markdown 消息，可选择图片转存失败时中断发送。
     *
     * @param content                  Markdown
     * @param forceVerifyImageResource true=图片转存失败时返回错误且不发送，null=默认 false
     * @return 消息体
     */
    public static PostMessage markdown(String content, Boolean forceVerifyImageResource) {
        return new PostMessage(MsgType.MARKDOWN.code(), null,
                Markdown.of(content, forceVerifyImageResource), null,
                null, null, null, null, null, null, null, null, null);
    }

    /**
     * Markdown + 内嵌键盘。
     *
     * @param content Markdown
     * @param keyboard 键盘
     * @return 消息体
     */
    public static PostMessage markdownWithKeyboard(String content, Keyboard keyboard) {
        return markdownWithKeyboard(content, keyboard, null);
    }

    /**
     * Markdown + 键盘，可选择图片转存失败时中断发送。
     *
     * @param content                  Markdown
     * @param keyboard                 键盘
     * @param forceVerifyImageResource true=图片转存失败时返回错误且不发送
     * @return 消息体
     */
    public static PostMessage markdownWithKeyboard(String content, Keyboard keyboard,
                                                   Boolean forceVerifyImageResource) {
        return new PostMessage(MsgType.MARKDOWN.code(), null,
                Markdown.of(content, forceVerifyImageResource), keyboard,
                null, null, null, null, null, null, null, null, null);
    }

    /**
     * Ark 卡片消息（msg_type=3）。
     *
     * @param ark ArkMsg
     * @return 消息体
     */
    public static PostMessage ark(ArkMsg ark) {
        return new PostMessage(MsgType.ARK.code(), null, null, null,
                null, null, null, null, null, null, null, ark, null);
    }

    /**
     * 图文卡片消息（msg_type=8）。
     *
     * @param card ImageTextCard
     * @return 消息体
     */
    public static PostMessage card(ImageTextCard card) {
        return new PostMessage(MsgType.CARD.code(), null, null, null,
                null, null, null, null, null, null, null, null, card);
    }

    /**
     * 富媒体（msg_type=7）。
     *
     * @param fileInfo file_info
     * @return 消息体
     */
    public static PostMessage media(String fileInfo) {
        return new PostMessage(MsgType.MEDIA.code(), null, null, null,
                null, null, null, MediaInfo.of(fileInfo), null, null, null, null, null);
    }

    /**
     * @param msgId 被回复消息 id
     * @param msgSeq 序号
     * @return 新消息体
     */
    public PostMessage reply(String msgId, Integer msgSeq) {
        return new PostMessage(msgType, content, markdown, keyboard,
                msgId, null, msgSeq == null ? 1 : msgSeq, media, messageReference,
                isWakeup, inputNotify, ark, card, suggestPrompt);
    }

    /**
     * @param eventId 事件信封 id
     * @return 新消息体
     */
    public PostMessage replyByEvent(String eventId) {
        return new PostMessage(msgType, content, markdown, keyboard,
                null, eventId, null, media, messageReference,
                isWakeup, inputNotify, ark, card, suggestPrompt);
    }

    /**
     * @param keyboard 键盘
     * @return 新消息体
     */
    public PostMessage withKeyboard(Keyboard keyboard) {
        return new PostMessage(msgType, content, markdown, keyboard,
                msgId, eventId, msgSeq, media, messageReference,
                isWakeup, inputNotify, ark, card, suggestPrompt);
    }

    /**
     * @param messageId 引用索引
     * @return 新消息体
     */
    public PostMessage withReference(String messageId) {
        return new PostMessage(msgType, content, markdown, keyboard,
                msgId, eventId, msgSeq, media, MessageReference.of(messageId),
                isWakeup, inputNotify, ark, card, suggestPrompt);
    }

    /**
     * 设置互动召回标记（is_wakeup）。
     *
     * @param wakeup true 表示主动发送时召回用户（拉起会话）
     * @return 新消息体
     */
    public PostMessage withWakeup(boolean wakeup) {
        return new PostMessage(msgType, content, markdown, keyboard,
                msgId, eventId, msgSeq, media, messageReference,
                wakeup, inputNotify, ark, card, suggestPrompt);
    }

    /**
     * 设置自动建议。官方当前只支持单聊文本/Markdown 消息，最多 3 项，
     * 每项最多 20 个字符。
     *
     * @param prompts 自动建议；null 或空列表表示不设置
     * @return 新消息体
     */
    public PostMessage withSuggestPrompt(List<SuggestPrompt> prompts) {
        if (prompts != null && !prompts.isEmpty()
                && !Integer.valueOf(0).equals(msgType)
                && !Integer.valueOf(2).equals(msgType)) {
            throw new IllegalArgumentException("suggest_prompt 仅支持单聊文本(msg_type=0)和 Markdown(msg_type=2)");
        }
        return new PostMessage(msgType, content, markdown, keyboard,
                msgId, eventId, msgSeq, media, messageReference,
                isWakeup, inputNotify, ark, card, SuggestPrompt.copyAndValidate(prompts));
    }

    /**
     * 设置自动建议。
     *
     * @param texts 建议文本
     * @return 新消息体
     */
    public PostMessage withSuggestions(String... texts) {
        return withSuggestPrompt(SuggestPrompt.list(texts));
    }

    /**
     * 主动发送单聊互动召回文本（is_wakeup=true）。
     * <p>
     * 字段→槽位的映射收口在此工厂一处，调用方无需关心 {@code PostMessage} 的字段顺序。
     *
     * @param content 文本
     * @return 消息体
     */
    public static PostMessage wakeupText(String content) {
        return text(content).withWakeup(true);
    }
}
