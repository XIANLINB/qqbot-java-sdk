package com.xuanji.qqbot.model.user;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 用户基本信息。GET /v2/users/{user_openid}/info（2026-11-16 新增，10 QPS）。
 * <p>
 * 前提：该用户与机器人是好友关系，否则返回 40184001。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserInfo(
        /** 跨应用关联用户 openid，绑定 3 方应用时才有值 */
        @JsonProperty("union_openid") String unionOpenid,
        /** 用户名 */
        @JsonProperty("username") String username,
        /** 用户头像原图地址 */
        @JsonProperty("avatar") String avatar,
        /** 是否接受主动推送；false 表示用户在客户端关闭了「允许主动发送」 */
        @JsonProperty("allow_proactive_msg") Boolean allowProactiveMsg
) {
    /**
     * @return 用户是否接受主动消息；字段缺省按 true 处理
     */
    public boolean allowProactive() {
        return !Boolean.FALSE.equals(allowProactiveMsg);
    }
}
