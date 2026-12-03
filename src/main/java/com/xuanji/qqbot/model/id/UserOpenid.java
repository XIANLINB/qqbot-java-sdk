package com.xuanji.qqbot.model.id;

/**
 * 单聊用户 OpenID（按 AppID 隔离）。
 *
 * @param value 平台值
 */
public record UserOpenid(String value) {
    public UserOpenid {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("user_openid 不能为空");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
