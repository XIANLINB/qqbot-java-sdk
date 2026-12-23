package com.xuanji.qqbot.model.message;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.ArrayList;
import java.util.List;

/**
 * 单聊消息自动建议项（{@code suggest_prompt[]}）。
 * <p>
 * 官方当前仅支持单聊文本、Markdown 消息和单聊流式消息；一条消息最多 3 个建议，
 * 每项文本最多 20 个汉字且不能为空。
 *
 * @param text 建议文本，用户点击后直接作为消息发送
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public record SuggestPrompt(
        @JsonProperty("text") String text
) {
    /** 单条建议最多字符数（按 Unicode code point 计）。 */
    public static final int MAX_TEXT_CODE_POINTS = 20;
    /** 单条消息最多自动建议数。 */
    public static final int MAX_ITEMS = 3;

    public SuggestPrompt {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("suggest_prompt.text 不能为空");
        }
        if (text.codePointCount(0, text.length()) > MAX_TEXT_CODE_POINTS) {
            throw new IllegalArgumentException("suggest_prompt.text 最多 "
                    + MAX_TEXT_CODE_POINTS + " 个字符: " + text);
        }
    }

    /**
     * @param text 建议文本
     * @return 自动建议项
     */
    public static SuggestPrompt of(String text) {
        return new SuggestPrompt(text);
    }

    /**
     * 复制并校验一组自动建议。
     *
     * @param prompts 建议列表；null 或空列表返回 null
     * @return 不可变列表或 null
     */
    public static List<SuggestPrompt> copyAndValidate(List<SuggestPrompt> prompts) {
        if (prompts == null || prompts.isEmpty()) {
            return null;
        }
        if (prompts.size() > MAX_ITEMS) {
            throw new IllegalArgumentException("suggest_prompt 最多 " + MAX_ITEMS + " 项，实际 " + prompts.size());
        }
        List<SuggestPrompt> copy = new ArrayList<>(prompts.size());
        for (SuggestPrompt prompt : prompts) {
            if (prompt == null) {
                throw new IllegalArgumentException("suggest_prompt 不能包含 null 项");
            }
            copy.add(prompt);
        }
        return List.copyOf(copy);
    }

    /**
     * 从文本构造一组自动建议。
     *
     * @param texts 建议文本
     * @return 自动建议列表
     */
    public static List<SuggestPrompt> list(String... texts) {
        if (texts == null) {
            return List.of();
        }
        List<SuggestPrompt> out = new ArrayList<>(texts.length);
        for (String text : texts) {
            out.add(new SuggestPrompt(text));
        }
        return List.copyOf(out);
    }
}
