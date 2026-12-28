package com.xuanji.qqbot.model.message;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 戳一戳事件信息（{@code message_type=104}）。
 * <p>
 * 官方在单聊消息、群 @ 消息和群全量消息事件中返回该对象；{@code from}/{@code to}
 * 分别为戳一戳发起者和接收者，{@code action} 为动作文案（当前默认“戳一戳”）。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public record Nudge(
        @JsonProperty("from") NudgeUser from,
        @JsonProperty("to") NudgeUser to,
        @JsonProperty("action") String action
) {
    /** 官方戳一戳消息的 message_type 取值。 */
    public static final int MESSAGE_TYPE = 104;
}
