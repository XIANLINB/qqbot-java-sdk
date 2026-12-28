package com.xuanji.qqbot.event.internal;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.xuanji.qqbot.event.C2cMessageCreate;
import com.xuanji.qqbot.event.GroupAtMessageCreate;
import com.xuanji.qqbot.event.GroupMessageCreate;
import com.xuanji.qqbot.event.MsgElement;
import com.xuanji.qqbot.json.Json;
import com.xuanji.qqbot.model.message.ArkData;
import com.xuanji.qqbot.model.message.MessageAttachment;
import com.xuanji.qqbot.model.message.MessageScene;
import com.xuanji.qqbot.model.message.Nudge;
import com.xuanji.qqbot.model.message.User;

import java.util.List;

/**
 * 群/单聊消息事件的内部传输模型（防腐层试点）。
 * <p>
 * 平台字段先落到这里，再由 {@link #toGroup(String)} / {@link #toGroupAt(String)} /
 * {@link #toC2c(String)} 映射成稳定的公共事件 record。
 * 平台新增/改名字段时只改本类与映射，不直接冲击公共 API。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MessagePayload(
        @JsonProperty("id") String id,
        @JsonProperty("author") User author,
        @JsonProperty("content") String content,
        @JsonProperty("group_id") String groupId,
        @JsonProperty("group_openid") String groupOpenid,
        @JsonProperty("union_group_openid") String unionGroupOpenid,
        @JsonProperty("timestamp") String timestamp,
        @JsonProperty("message_type") Integer messageType,
        @JsonProperty("message_scene") MessageScene messageScene,
        @JsonProperty("attachments") List<MessageAttachment> attachments,
        @JsonProperty("mentions") List<User> mentions,
        @JsonProperty("ark_data") ArkData arkData,
        @JsonProperty("msg_elements") List<MsgElement> msgElements,
        @JsonProperty("nudge") Nudge nudge
) {
    /**
     * 从原始事件体解析内部模型。
     *
     * @param d 事件体
     * @return 内部模型
     */
    public static MessagePayload from(JsonNode d) throws com.fasterxml.jackson.core.JsonProcessingException {
        return Json.mapper().treeToValue(d, MessagePayload.class);
    }

    /**
     * @param envelopeId 信封 id
     * @return 全量群消息事件
     */
    public GroupMessageCreate toGroup(String envelopeId) {
        return new GroupMessageCreate(id, author, content, groupId, groupOpenid, unionGroupOpenid,
                timestamp, messageType, messageScene, attachments, mentions, arkData, msgElements,
                nudge, envelopeId);
    }

    /**
     * @param envelopeId 信封 id
     * @return 群 @ 机器人事件
     */
    public GroupAtMessageCreate toGroupAt(String envelopeId) {
        return new GroupAtMessageCreate(id, author, content, groupId, groupOpenid, unionGroupOpenid,
                timestamp, messageType, messageScene, attachments, mentions, arkData, msgElements,
                nudge, envelopeId);
    }

    /**
     * @param envelopeId 信封 id
     * @return 单聊消息事件
     */
    public C2cMessageCreate toC2c(String envelopeId) {
        return new C2cMessageCreate(id, author, content, timestamp, messageType, messageScene,
                attachments, arkData, msgElements, nudge, envelopeId);
    }
}
