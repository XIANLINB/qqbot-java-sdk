package com.xuanji.qqbot.model.message;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 戳一戳事件中的用户信息。
 * <p>
 * 单聊（官方 C2CNudgeUser）使用 {@code id}/{@code username}/{@code user_openid}/{@code union_openid}；
 * 群聊（官方 GroupNudgeUser）使用 {@code id}/{@code username}/{@code member_openid}/
 * {@code member_nickname}/{@code union_openid}，并额外提供 {@code bot}/{@code is_you}。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public record NudgeUser(
        @JsonProperty("id") String id,
        @JsonProperty("username") String username,
        @JsonProperty("user_openid") String userOpenid,
        @JsonProperty("union_openid") String unionOpenid,
        @JsonProperty("member_openid") String memberOpenid,
        @JsonProperty("member_nickname") String memberNickname,
        @JsonProperty("bot") Boolean bot,
        @JsonProperty("is_you") Boolean isYou
) {
    /**
     * @return 是否机器人账号；单聊 NudgeUser 不含该字段时返回 false
     */
    public boolean isBot() {
        return Boolean.TRUE.equals(bot);
    }

    /**
     * @return 是否当前机器人自己（官方 is_you，仅群聊字段）；缺失时返回 false
     */
    public boolean isSelf() {
        return Boolean.TRUE.equals(isYou);
    }

    /**
     * @return 群昵称优先，其次用户昵称
     */
    public String displayName() {
        return memberNickname != null && !memberNickname.isBlank() ? memberNickname : username;
    }

    /**
     * @return 当前场景可用的用户 OpenID：群聊 member_openid 优先，单聊 user_openid
     */
    public String openid() {
        return memberOpenid != null && !memberOpenid.isBlank() ? memberOpenid : userOpenid;
    }
}
