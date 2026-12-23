package com.xuanji.qqbot.event;

/**
 * 已知事件类型名（payload 字段 t）。
 * 覆盖单聊、群聊、互动、频道、论坛、音频与审核。
 */
public final class EventType {
    /** 网关就绪 */
    public static final String READY = "READY";
    /** 会话恢复完成 */
    public static final String RESUMED = "RESUMED";

    // ---- 单聊 C2C ----
    /** 单聊消息 */
    public static final String C2C_MESSAGE_CREATE = "C2C_MESSAGE_CREATE";
    /** 用户添加机器人 */
    public static final String FRIEND_ADD = "FRIEND_ADD";
    /** 用户删除机器人 */
    public static final String FRIEND_DEL = "FRIEND_DEL";
    /** 用户关闭单聊主动消息推送 */
    public static final String C2C_MSG_REJECT = "C2C_MSG_REJECT";
    /** 用户打开单聊主动消息推送 */
    public static final String C2C_MSG_RECEIVE = "C2C_MSG_RECEIVE";

    // ---- 群聊 ----
    /** 群内 @ 机器人消息 */
    public static final String GROUP_AT_MESSAGE_CREATE = "GROUP_AT_MESSAGE_CREATE";
    /** 群全量消息（需权限） */
    public static final String GROUP_MESSAGE_CREATE = "GROUP_MESSAGE_CREATE";
    /** 机器人被添加到群 */
    public static final String GROUP_ADD_ROBOT = "GROUP_ADD_ROBOT";
    /** 机器人被移出群 */
    public static final String GROUP_DEL_ROBOT = "GROUP_DEL_ROBOT";
    /** 群成员加入 */
    public static final String GROUP_MEMBER_ADD = "GROUP_MEMBER_ADD";
    /** 群成员移除 */
    public static final String GROUP_MEMBER_REMOVE = "GROUP_MEMBER_REMOVE";
    /**
     * 群管理员打开推送。
     *
     * @deprecated 官方 2026-12-18 已下线，合并到 {@link #GROUP_BOT_RECV_SCOPE_CHANGE}；仅保留解码兼容。
     */
    @Deprecated
    public static final String GROUP_MSG_RECEIVE = "GROUP_MSG_RECEIVE";
    /**
     * 群管理员关闭推送。
     *
     * @deprecated 官方 2026-12-18 已下线，合并到 {@link #GROUP_BOT_RECV_SCOPE_CHANGE}；仅保留解码兼容。
     */
    @Deprecated
    public static final String GROUP_MSG_REJECT = "GROUP_MSG_REJECT";
    /** 订阅消息授权状态变更 */
    public static final String SUBSCRIBE_MESSAGE_STATUS = "SUBSCRIBE_MESSAGE_STATUS";
    /** 用户申请加群 */
    public static final String GROUP_JOIN_REQUEST = "GROUP_JOIN_REQUEST";
    /** 按钮等互动 */
    public static final String INTERACTION_CREATE = "INTERACTION_CREATE";

    // ---- 群机器人状态 / 权限事件（2026-12-11 新增，intent 1<<25）----
    /** 机器人主动消息开关变更 */
    public static final String GROUP_BOT_PROACTIVE_MSG_CHANGE = "GROUP_BOT_PROACTIVE_MSG_CHANGE";
    /** 机器人接收消息范围变更 */
    public static final String GROUP_BOT_RECV_SCOPE_CHANGE = "GROUP_BOT_RECV_SCOPE_CHANGE";
    /** 群成员角色变更（机器人被设为/取消管理员） */
    public static final String GROUP_MEMBER_ROLE_CHANGE = "GROUP_MEMBER_ROLE_CHANGE";
    /** 机器人管理员权限变更 */
    public static final String GROUP_BOT_PERMISSION_CHANGE = "GROUP_BOT_PERMISSION_CHANGE";

    // ---- 频道（频道域，API 走 /guilds、/channels；事件需要频道 intents）----
    /** 频道里 @机器人 消息（PUBLIC_GUILD_MESSAGES 1&lt;&lt;30） */
    public static final String AT_MESSAGE_CREATE = "AT_MESSAGE_CREATE";
    /** 频道全量消息（GUILD_MESSAGES 1&lt;&lt;9，仅私域） */
    public static final String MESSAGE_CREATE = "MESSAGE_CREATE";
    /** 频道消息删除（GUILD_MESSAGES 1&lt;&lt;9，仅私域） */
    public static final String MESSAGE_DELETE = "MESSAGE_DELETE";
    /** 频道消息删除（PUBLIC_GUILD_MESSAGES 1&lt;&lt;30，公域） */
    public static final String PUBLIC_MESSAGE_DELETE = "PUBLIC_MESSAGE_DELETE";
    /** 频道私信消息（DIRECT_MESSAGE 1&lt;&lt;12） */
    public static final String DIRECT_MESSAGE_CREATE = "DIRECT_MESSAGE_CREATE";
    /** 频道私信消息删除（DIRECT_MESSAGE 1&lt;&lt;12） */
    public static final String DIRECT_MESSAGE_DELETE = "DIRECT_MESSAGE_DELETE";

    // ---- 频道生命周期（GUILDS 1<<0 / GUILD_MEMBERS 1<<1）----
    /** 机器人加入频道 */
    public static final String GUILD_CREATE = "GUILD_CREATE";
    /** 频道资料变更 */
    public static final String GUILD_UPDATE = "GUILD_UPDATE";
    /** 机器人退出频道 */
    public static final String GUILD_DELETE = "GUILD_DELETE";
    /** 子频道创建 */
    public static final String CHANNEL_CREATE = "CHANNEL_CREATE";
    /** 子频道更新 */
    public static final String CHANNEL_UPDATE = "CHANNEL_UPDATE";
    /** 子频道删除 */
    public static final String CHANNEL_DELETE = "CHANNEL_DELETE";
    /** 频道成员加入 */
    public static final String GUILD_MEMBER_ADD = "GUILD_MEMBER_ADD";
    /** 频道成员资料变更 */
    public static final String GUILD_MEMBER_UPDATE = "GUILD_MEMBER_UPDATE";
    /** 频道成员移除 */
    public static final String GUILD_MEMBER_REMOVE = "GUILD_MEMBER_REMOVE";

    // ---- 表情表态（GUILD_MESSAGE_REACTIONS 1<<10）----
    /** 添加表态 */
    public static final String MESSAGE_REACTION_ADD = "MESSAGE_REACTION_ADD";
    /** 删除表态 */
    public static final String MESSAGE_REACTION_REMOVE = "MESSAGE_REACTION_REMOVE";

    // ---- 论坛 / 帖子（FORUMS_EVENT 1<<28，仅私域）----
    /** 创建主题（帖子） */
    public static final String FORUM_THREAD_CREATE = "FORUM_THREAD_CREATE";
    /** 更新主题 */
    public static final String FORUM_THREAD_UPDATE = "FORUM_THREAD_UPDATE";
    /** 删除主题 */
    public static final String FORUM_THREAD_DELETE = "FORUM_THREAD_DELETE";
    /** 创建帖子 */
    public static final String FORUM_POST_CREATE = "FORUM_POST_CREATE";
    /** 删除帖子 */
    public static final String FORUM_POST_DELETE = "FORUM_POST_DELETE";
    /** 回复评论（帖子里 @机器人 走这个） */
    public static final String FORUM_REPLY_CREATE = "FORUM_REPLY_CREATE";
    /** 删除评论 */
    public static final String FORUM_REPLY_DELETE = "FORUM_REPLY_DELETE";
    /** 发帖审核结果 */
    public static final String FORUM_PUBLISH_AUDIT_RESULT = "FORUM_PUBLISH_AUDIT_RESULT";

    // ---- 音频（AUDIO_ACTION 1<<29）----
    /** 音频开始播放 */
    public static final String AUDIO_START = "AUDIO_START";
    /** 音频播放结束 */
    public static final String AUDIO_FINISH = "AUDIO_FINISH";
    /** 上麦 */
    public static final String AUDIO_ON_MIC = "AUDIO_ON_MIC";
    /** 下麦 */
    public static final String AUDIO_OFF_MIC = "AUDIO_OFF_MIC";
    /** 进入音视频/直播子频道 */
    public static final String AUDIO_OR_LIVE_CHANNEL_MEMBER_ENTER = "AUDIO_OR_LIVE_CHANNEL_MEMBER_ENTER";
    /** 离开音视频/直播子频道 */
    public static final String AUDIO_OR_LIVE_CHANNEL_MEMBER_EXIT = "AUDIO_OR_LIVE_CHANNEL_MEMBER_EXIT";

    // ---- 消息审核（MESSAGE_AUDIT 1<<27）----
    /** 审核通过 */
    public static final String MESSAGE_AUDIT_PASS = "MESSAGE_AUDIT_PASS";
    /** 审核不通过 */
    public static final String MESSAGE_AUDIT_REJECT = "MESSAGE_AUDIT_REJECT";

    private EventType() {
    }
}
