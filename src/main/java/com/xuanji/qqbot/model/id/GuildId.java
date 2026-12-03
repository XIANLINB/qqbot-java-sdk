package com.xuanji.qqbot.model.id;

/**
 * 频道 / 频道私信会话 ID。
 *
 * @param value 平台值
 */
public record GuildId(String value) {
    public GuildId {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("guild_id 不能为空");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
