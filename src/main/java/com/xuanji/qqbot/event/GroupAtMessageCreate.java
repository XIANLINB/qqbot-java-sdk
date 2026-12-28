package com.xuanji.qqbot.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.xuanji.qqbot.model.message.ArkData;
import com.xuanji.qqbot.model.message.MessageAttachment;
import com.xuanji.qqbot.model.message.MessageScene;
import com.xuanji.qqbot.model.message.Nudge;
import com.xuanji.qqbot.model.message.NudgeUser;
import com.xuanji.qqbot.model.message.User;

import java.util.List;

/**
 * GROUP_AT_MESSAGE_CREATE：群内 @ 机器人消息（未开全量时）。
 * <p>
 * 实测：content 已去掉 {@code <@bot>} 前缀，常有前后空格；
 * 通常无 mentions 字段；表情在 content 中为 {@code <faceType=...>}。
 * 若同时 @ 其它用户，其 @ 标记也可能已被剥离，content 仅为剩余正文。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GroupAtMessageCreate(
        @JsonProperty("id") String id,
        @JsonProperty("author") User author,
        @JsonProperty("content") String content,
        @JsonProperty("group_id") String groupId,
        @JsonProperty("group_openid") String groupOpenid,
        /** 跨应用关联群 openid，绑定 3 方应用时才有值（2026-11-16 新增） */
        @JsonProperty("union_group_openid") String unionGroupOpenid,
        @JsonProperty("timestamp") String timestamp,
        @JsonProperty("message_type") Integer messageType,
        @JsonProperty("message_scene") MessageScene messageScene,
        @JsonProperty("attachments") List<MessageAttachment> attachments,
        @JsonProperty("mentions") List<User> mentions,
        @JsonProperty("ark_data") ArkData arkData,
        @JsonProperty("msg_elements") List<MsgElement> msgElements,
        /** 戳一戳信息；仅 message_type=104 时有值 */
        @JsonProperty("nudge") Nudge nudge,
        @JsonIgnore String eventEnvelopeId
) implements Event {
    /**
     * 兼容 1.1.x 的 14 参数构造器（不含 {@code nudge}）。
     */
    public GroupAtMessageCreate(String id, User author, String content, String groupId, String groupOpenid,
                                String unionGroupOpenid, String timestamp, Integer messageType,
                                MessageScene messageScene, List<MessageAttachment> attachments,
                                List<User> mentions, ArkData arkData, List<MsgElement> msgElements,
                                String eventEnvelopeId) {
        this(id, author, content, groupId, groupOpenid, unionGroupOpenid, timestamp, messageType,
                messageScene, attachments, mentions, arkData, msgElements, null, eventEnvelopeId);
    }
    @Override
    public String eventId() {
        return eventEnvelopeId != null ? eventEnvelopeId : id;
    }

    @Override
    public String type() {
        return EventType.GROUP_AT_MESSAGE_CREATE;
    }

    @Override
    public String messageId() {
        return id;
    }

    @Override
    public String groupOpenid() {
        return groupOpenidOrId();
    }

    public String memberOpenid() {
        return author == null ? null : author.memberOpenid();
    }

    public String groupOpenidOrId() {
        if (groupOpenid != null && !groupOpenid.isBlank()) {
            return groupOpenid;
        }
        return groupId;
    }

    /**
     * @return 正文 trim 后文本（不含表情标记）
     */
    public String contentAsText() {
        return com.xuanji.qqbot.model.message.FaceTags.strip(content);
    }

    /**
     * @return 正文中的表情列表
     */
    public List<com.xuanji.qqbot.model.message.FaceTags.Face> faces() {
        return com.xuanji.qqbot.model.message.FaceTags.parseAll(content);
    }

    /**
     * @return 是否戳一戳消息
     */
    public boolean isNudge() {
        return Integer.valueOf(Nudge.MESSAGE_TYPE).equals(messageType) || nudge != null;
    }

    /**
     * @return 戳一戳发起者；非戳一戳返回 null
     */
    public NudgeUser nudgeFrom() {
        return nudge == null ? null : nudge.from();
    }

    /**
     * @return 戳一戳接收者；非戳一戳返回 null
     */
    public NudgeUser nudgeTo() {
        return nudge == null ? null : nudge.to();
    }

    /**
     * @return 戳一戳动作文案；非戳一戳返回 null
     */
    public String nudgeAction() {
        return nudge == null ? null : nudge.action();
    }
}
