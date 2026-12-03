package com.xuanji.qqbot.model.id;

/**
 * 群 OpenID（按 AppID 隔离）。
 *
 * @param value 平台值
 */
public record GroupOpenid(String value) {
    public GroupOpenid {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("group_openid 不能为空");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
