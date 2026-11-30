package com.xuanji.qqbot.spring;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 论坛（帖子广场）事件：FORUM_THREAD_* / FORUM_POST_* / FORUM_REPLY_* / FORUM_PUBLISH_AUDIT_RESULT
 * 共 8 类，统一用 {@code com.xuanji.qqbot.event.ForumEvent} 承载，具体类型看 {@code event.type()}。
 * <p>
 * 方法第一参数：{@code ForumEvent}；可选第二参数 {@code Bot}。
 * <p>
 * 前提：intents 里包含 {@code FORUMS_EVENT}（1&lt;&lt;28），且仅私域机器人可用。
 * 该事件无法「回复」（官方只提供发表帖子接口），需要发新帖时用
 * {@code bot.channel().createForumThread(...)}。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ForumEventReceived {
}
