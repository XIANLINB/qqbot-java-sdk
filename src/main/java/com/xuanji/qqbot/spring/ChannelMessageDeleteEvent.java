package com.xuanji.qqbot.spring;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 频道消息删除事件：{@code MESSAGE_DELETE} / {@code PUBLIC_MESSAGE_DELETE} /
 * {@code DIRECT_MESSAGE_DELETE} 共用。
 * <p>
 * 方法第一参数为 {@code com.xuanji.qqbot.event.ChannelMessageDelete}。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ChannelMessageDeleteEvent {
}
