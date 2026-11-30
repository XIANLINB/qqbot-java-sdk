package com.xuanji.qqbot.spring;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 频道私信消息事件（DIRECT_MESSAGE_CREATE）。
 * <p>
 * 方法第一参数：{@code ChannelMessageEvent}（{@code isDirectMessage()} 为 true）；
 * 可选第二参数 {@code Bot}。回复走 {@code POST /dms/{guild_id}/messages}。
 * <p>
 * 前提：intents 里包含 {@code DIRECT_MESSAGE}（1&lt;&lt;12）。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ChannelDirectMessageCreateEvent {
}
