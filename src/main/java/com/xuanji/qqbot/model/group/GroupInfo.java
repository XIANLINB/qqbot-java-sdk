package com.xuanji.qqbot.model.group;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 群基本信息。GET /v2/groups/{group_openid}/info
 * <p>
 * 2026-12-11 起响应新增 owner_openid / owner_union_openid。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GroupInfo(
        @JsonProperty("group_openid") String groupOpenid,
        @JsonProperty("group_name") String groupName,
        @JsonProperty("group_finger_memo") String groupFingerMemo,
        @JsonProperty("group_class_text") String groupClassText,
        @JsonProperty("group_tags") List<String> groupTags,
        @JsonProperty("group_member_num") Integer groupMemberNum,
        /** 跨应用关联群 openid，绑定 3 方应用时才有值（2026-11-16 新增） */
        @JsonProperty("union_group_openid") String unionGroupOpenid,
        /** 群主 openid（2026-12-11 新增） */
        @JsonProperty("owner_openid") String ownerOpenid,
        /** 群主在应用/开放平台下的统一标识（如有，2026-12-11 新增） */
        @JsonProperty("owner_union_openid") String ownerUnionOpenid
) {
    /**
     * 兼容旧构造（无群主字段）。
     *
     * @param groupOpenid      群 OpenID
     * @param groupName        群名称
     * @param groupFingerMemo  群简介
     * @param groupClassText   群分类
     * @param groupTags        群标签
     * @param groupMemberNum   群成员数
     * @param unionGroupOpenid 跨应用关联群 openid
     */
    public GroupInfo(String groupOpenid, String groupName, String groupFingerMemo, String groupClassText,
                     List<String> groupTags, Integer groupMemberNum, String unionGroupOpenid) {
        this(groupOpenid, groupName, groupFingerMemo, groupClassText, groupTags, groupMemberNum,
                unionGroupOpenid, null, null);
    }

    /**
     * @return 群标签列表；缺省为空列表
     */
    public List<String> tags() {
        return groupTags == null ? List.of() : groupTags;
    }
}
