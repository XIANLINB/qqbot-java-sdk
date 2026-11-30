package com.xuanji.qqbot.event;

/**
 * 事件负载标记接口。
 */
public interface Event {
    /**
     * 事件信封 id（最外层 id）。用于官方 event_id 被动回复。
     *
     * @return 信封 id
     */
    String eventId();

    /**
     * @return 事件类型名，如 GROUP_AT_MESSAGE_CREATE
     */
    String type();

    /**
     * 用户消息 id（事件体 d.id）。用于官方 msg_id 被动回复。
     * 非消息事件返回 null。
     *
     * @return 消息 id
     */
    default String messageId() {
        return null;
    }

    /**
     * 群场景群 OpenID，无则 null。
     *
     * @return group_openid
     */
    default String groupOpenid() {
        return null;
    }

    /**
     * 单聊场景用户 OpenID，无则 null。
     *
     * @return user_openid
     */
    default String userOpenid() {
        return null;
    }

    /**
     * 触发本事件的群成员 OpenID（如进群操作者、按钮点击者），无则 null。
     *
     * @return member_openid
     */
    default String memberOpenid() {
        return null;
    }

    /**
     * 频道子频道 ID（频道域事件才有；群聊/单聊返回 null）。
     *
     * @return channel_id
     */
    default String channelId() {
        return null;
    }

    /**
     * 频道 ID（频道域事件才有；群聊/单聊返回 null）。
     * <p>
     * 频道私信场景这里是私信会话的 guild_id，回复要走 {@code POST /dms/{guild_id}/messages}。
     *
     * @return guild_id
     */
    default String guildId() {
        return null;
    }

    /**
     * 触发者 id（频道域是数字 user_id；群聊/单聊是 openid）。用来判断事件是否机器人自己触发。
     *
     * @return 触发者 id，取不到为 null
     */
    default String authorId() {
        return null;
    }
}
