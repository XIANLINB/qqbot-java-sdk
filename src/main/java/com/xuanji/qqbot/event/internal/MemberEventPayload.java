package com.xuanji.qqbot.event.internal;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.xuanji.qqbot.event.GroupMemberAdd;
import com.xuanji.qqbot.event.GroupMemberRemove;
import com.xuanji.qqbot.json.Json;

/**
 * 群成员事件内部模型（防腐层）：GROUP_MEMBER_ADD / GROUP_MEMBER_REMOVE 共用。
 * <p>
 * GROUP_MEMBER_ADD 无 user_openid；GROUP_MEMBER_REMOVE 才可能带。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MemberEventPayload(
        @JsonProperty("group_openid") String groupOpenid,
        @JsonProperty("union_group_openid") String unionGroupOpenid,
        @JsonProperty("member_openid") String memberOpenid,
        @JsonProperty("user_openid") String userOpenid,
        @JsonProperty("timestamp") Object timestamp
) {
    /**
     * @param d 事件体
     * @return 内部模型
     * @throws com.fasterxml.jackson.core.JsonProcessingException 解析失败
     */
    public static MemberEventPayload from(JsonNode d)
            throws com.fasterxml.jackson.core.JsonProcessingException {
        return Json.mapper().treeToValue(d, MemberEventPayload.class);
    }

    /**
     * @param envelopeId 信封 id
     * @return 加入事件
     */
    public GroupMemberAdd toAdd(String envelopeId) {
        return new GroupMemberAdd(groupOpenid, unionGroupOpenid, memberOpenid, timestamp, envelopeId);
    }

    /**
     * @param envelopeId 信封 id
     * @return 移除事件
     */
    public GroupMemberRemove toRemove(String envelopeId) {
        return new GroupMemberRemove(groupOpenid, unionGroupOpenid, memberOpenid, userOpenid,
                timestamp, envelopeId);
    }
}
