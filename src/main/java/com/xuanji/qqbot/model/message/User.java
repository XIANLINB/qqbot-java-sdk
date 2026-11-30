package com.xuanji.qqbot.model.message;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 消息事件中的用户（含 mentions 项）。字段对齐官方 GroupUser / C2CUser。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record User(
        @JsonProperty("id") String id,
        @JsonProperty("username") String username,
        /** 用户头像 URL（2026-11-16 起下发，可能缺省） */
        @JsonProperty("avatar") String avatar,
        @JsonProperty("bot") Boolean bot,
        @JsonProperty("is_you") Boolean isYou,
        @JsonProperty("scope") String scope,
        @JsonProperty("union_openid") String unionOpenid,
        @JsonProperty("union_user_account") String unionUserAccount,
        @JsonProperty("user_openid") String userOpenid,
        @JsonProperty("member_openid") String memberOpenid,
        @JsonProperty("member_role") String memberRole,
        /** 群内昵称（2026-11-16 起下发，群场景专用，可能缺省） */
        @JsonProperty("member_nickname") String memberNickname
) {
    public boolean isBot() {
        return Boolean.TRUE.equals(bot);
    }

    /** mentions 中是否标记为 @ 到本机器人 */
    public boolean isMentionedYou() {
        return Boolean.TRUE.equals(isYou);
    }

    /**
     * 优先取群内昵称，其次取用户名。
     *
     * @return 展示用昵称，可能为 null
     */
    public String displayName() {
        if (memberNickname != null && !memberNickname.isBlank()) {
            return memberNickname;
        }
        return username;
    }
}
