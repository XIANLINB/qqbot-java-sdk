package com.xuanji.qqbot.model.id;

/**
 * 子频道 ID。
 *
 * @param value 平台值
 */
public record ChannelId(String value) {
    public ChannelId {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("channel_id 不能为空");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
