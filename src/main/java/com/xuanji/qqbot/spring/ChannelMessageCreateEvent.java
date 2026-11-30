package com.xuanji.qqbot.spring;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 频道内全量消息事件（MESSAGE_CREATE）。
 * <p>
 * 方法第一参数：{@code ChannelMessageEvent}；可选第二参数 {@code Bot}。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ChannelMessageCreateEvent {
}
