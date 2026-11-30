package com.xuanji.qqbot.event;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 论坛（帖子广场）事件：FORUM_THREAD_* / FORUM_POST_* / FORUM_REPLY_* / FORUM_PUBLISH_AUDIT_RESULT。
 * <p>
 * 需要 {@code FORUMS_EVENT}（1&lt;&lt;28）intent，且平台只对<b>私域</b>机器人开放。
 * 实测载荷结构（帖子里 @机器人 会收到 FORUM_THREAD_CREATE / FORUM_THREAD_UPDATE）：
 * <pre>
 * {"author_id":"...","channel_id":"...","guild_id":"...",
 *  "thread_info":{"thread_id":"...","title":"{\"paragraphs\":[...]}",
 *                 "content":"{\"paragraphs\":[...]}","date_time":"..."}}
 * </pre>
 * {@code title} / {@code content} 是 QQ 富文本 JSON 字符串，这里已转成纯文本；
 * 需要原始结构时用 {@link #raw()} / {@link #titleRaw()} / {@link #contentRaw()}。
 */
public record ForumEvent(
        String type,
        String eventEnvelopeId,
        String guildId,
        String channelId,
        String authorId,
        String threadId,
        String postId,
        String replyId,
        String title,
        String content,
        String timestamp,
        JsonNode raw,
        String titleRaw,
        String contentRaw
) implements Event {

    @Override
    public String eventId() {
        return eventEnvelopeId;
    }

    @Override
    public String type() {
        return type;
    }

    /**
     * @return 消息 id：回复事件取 reply_id，帖子事件取 post_id，主题事件取 thread_id
     */
    @Override
    public String messageId() {
        if (replyId != null) {
            return replyId;
        }
        if (postId != null) {
            return postId;
        }
        return threadId;
    }

    @Override
    public String channelId() {
        return channelId;
    }

    @Override
    public String guildId() {
        return guildId;
    }

    /**
     * @return 操作者 user_id（频道域数字 id）
     */
    public String userId() {
        return authorId;
    }

    @Override
    public String authorId() {
        return authorId;
    }
}
