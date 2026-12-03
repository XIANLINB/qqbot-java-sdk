package com.xuanji.qqbot.event;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 单类事件解码器。
 * <p>
 * 注册表按 {@code t}（事件名）分发；新增事件类型只需注册一个 decoder，
 * 不再修改 {@code Events} 的 switch。
 */
@FunctionalInterface
public interface EventDecoder {

    /**
     * @param type       事件名
     * @param d          事件体
     * @param envelopeId 信封 id
     * @return 事件对象
     * @throws Exception 解析失败
     */
    Event decode(String type, JsonNode d, String envelopeId) throws Exception;
}
