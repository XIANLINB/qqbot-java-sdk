package com.xuanji.qqbot.spring;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 通用频道事件：频道生命周期（{@code GUILD_*} / {@code CHANNEL_*}）、频道成员（{@code GUILD_MEMBER_*}）、
 * 表情表态（{@code MESSAGE_REACTION_*}）、音频（{@code AUDIO_*}）、消息审核（{@code MESSAGE_AUDIT_*}）。
 * <p>
 * 方法第一参数：{@code com.xuanji.qqbot.event.ChannelRawEvent}；可选第二参数 {@code Bot}。
 * 只抽了 {@code guildId / channelId / userId / targetId}，其余字段从 {@code raw()} 取。
 * <p>
 * 频道消息类事件（@机器人、全量消息、私信）用 {@link ChannelAtMessageCreateEvent} 等注解。
 * 所需 intents：生命周期与成员默认有权限；表态、音频、审核需要申请。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ChannelEventReceived {
}
