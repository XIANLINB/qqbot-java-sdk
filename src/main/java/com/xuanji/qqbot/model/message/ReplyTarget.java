package com.xuanji.qqbot.model.message;

/**
 * 被动回复目标：msgId（回复消息）或 eventId（回复事件）二选一。
 * <p>
 * 与 {@link Reply} 完全等价，内部统一委托给 {@link Reply} 计算，不再各写一套逻辑。
 * 两个类同时保留只是为避免破坏既有方法签名（{@code Bot.send / sendMedia} 用的是本类），
 * 新代码建议直接用 {@link Reply}；计划在 2.0 合并为一个。
 */
public final class ReplyTarget {
    private final Reply delegate;

    private ReplyTarget(Reply delegate) {
        this.delegate = delegate;
    }

    /**
     * 按原消息 id 被动回复。
     *
     * @param msgId 事件中的消息 id
     * @return 回复目标
     */
    public static ReplyTarget to(String msgId) {
        return new ReplyTarget(Reply.to(msgId));
    }

    /**
     * 按事件 id 被动回复。
     *
     * @param eventId 事件 id
     * @return 回复目标
     */
    public static ReplyTarget event(String eventId) {
        return new ReplyTarget(Reply.toEvent(eventId));
    }

    /**
     * 从 {@link Reply} 转换。
     *
     * @param reply 回复目标
     * @return 本类实例
     */
    public static ReplyTarget of(Reply reply) {
        if (reply == null) {
            throw new IllegalArgumentException("reply 不能为空");
        }
        return new ReplyTarget(reply);
    }

    /**
     * @param seq 序号，默认 1
     * @return 新目标
     */
    public ReplyTarget seq(int seq) {
        return new ReplyTarget(delegate.seq(seq));
    }

    /**
     * @return 被回复的消息 id，可能为 null
     */
    public String msgId() {
        return delegate.msgId();
    }

    /**
     * @return 被回复的事件 id，可能为 null
     */
    public String eventId() {
        return delegate.eventId();
    }

    /**
     * @return msg_seq
     */
    public int seq() {
        return delegate.seq();
    }

    /**
     * @return 等价的 {@link Reply}
     */
    public Reply toReply() {
        return delegate;
    }

    /**
     * 应用到消息体。
     *
     * @param base 基础消息
     * @return 带被动字段的消息
     */
    public PostMessage apply(PostMessage base) {
        return delegate.apply(base);
    }
}
