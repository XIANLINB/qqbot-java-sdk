package com.xuanji.qqbot.event;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 尚未建模或解析失败的事件原文。
 * <p>
 * 用于在新事件上线后仍能接收、记录、转发官方原始载荷，避免未知事件被静默丢弃。
 * 业务代码可监听 {@code Events.onUnknown(...)}，待 SDK 建模后再迁移到类型化事件。
 *
 * @param type            官方事件类型 {@code t}
 * @param eventEnvelopeId 事件信封 id（最外层 {@code id}）
 * @param raw             事件体 {@code d} 的原始 JSON
 */
public record UnknownEvent(String type, String eventEnvelopeId, JsonNode raw) implements Event {
    @Override
    public String eventId() {
        return eventEnvelopeId;
    }

    @Override
    public String type() {
        return type;
    }
}
