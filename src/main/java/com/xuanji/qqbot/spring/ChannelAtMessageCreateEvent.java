package com.xuanji.qqbot.spring;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 频道里「@机器人」消息事件（AT_MESSAGE_CREATE）。
 * <p>
 * 方法第一参数：{@code ChannelMessageEvent}；可选第二参数 {@code Bot}。
 * 可叠加 {@link Command} 做内容过滤。
 * <p>
 * 前提：该机器人的 intents 里要包含频道消息位（公域 PUBLIC_GUILD_MESSAGES / 私域 GUILD_MESSAGES），
 * 否则网关不会推这类事件。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ChannelAtMessageCreateEvent {
}
