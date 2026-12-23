package com.xuanji.qqbot.event;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 事件目录：事件名 → 中文名 / 所属 intent / 是否可订阅。
 * <p>
 * 供「查看全部事件、单选/批量订阅」这类控制台页面使用：
 * {@code bot.subscriptions().list()} 返回的就是基于本目录的状态快照。
 * <p>
 * {@code intent = -1} 表示系统级事件（READY / RESUMED），由连接生命周期产生，不参与订阅。
 */
public final class EventCatalog {

    /**
     * 单个事件描述。
     *
     * @param type  官方事件名 t
     * @param nameZh 中文名（日志与界面展示）
     * @param intent 所属 intent 位；-1 表示系统事件，不可订阅
     */
    public record Descriptor(String type, String nameZh, long intent) {
        /**
         * @return 是否可被订阅（非系统事件）
         */
        public boolean subscribable() {
            return intent >= 0;
        }
    }

    private static final List<Descriptor> ALL = List.of(
            // ---- 系统事件 ----
            new Descriptor(EventType.READY, "会话就绪", -1),
            new Descriptor(EventType.RESUMED, "会话恢复", -1),
            // ---- 单聊 ----
            new Descriptor(EventType.C2C_MESSAGE_CREATE, "单聊消息", Intents.GROUP_AND_C2C_EVENT),
            new Descriptor(EventType.FRIEND_ADD, "添加好友", Intents.GROUP_AND_C2C_EVENT),
            new Descriptor(EventType.FRIEND_DEL, "删除好友", Intents.GROUP_AND_C2C_EVENT),
            new Descriptor(EventType.C2C_MSG_RECEIVE, "单聊推送开启", Intents.GROUP_AND_C2C_EVENT),
            new Descriptor(EventType.C2C_MSG_REJECT, "单聊推送关闭", Intents.GROUP_AND_C2C_EVENT),
            // ---- 群聊 ----
            new Descriptor(EventType.GROUP_AT_MESSAGE_CREATE, "群聊艾特消息", Intents.GROUP_AND_C2C_EVENT),
            new Descriptor(EventType.GROUP_MESSAGE_CREATE, "群聊全量消息", Intents.GROUP_AND_C2C_EVENT),
            new Descriptor(EventType.GROUP_ADD_ROBOT, "机器人进群", Intents.GROUP_AND_C2C_EVENT),
            new Descriptor(EventType.GROUP_DEL_ROBOT, "机器人退群", Intents.GROUP_AND_C2C_EVENT),
            new Descriptor(EventType.GROUP_MSG_RECEIVE, "群推送开启（已下线，兼容保留）", Intents.GROUP_AND_C2C_EVENT),
            new Descriptor(EventType.GROUP_MSG_REJECT, "群推送关闭（已下线，兼容保留）", Intents.GROUP_AND_C2C_EVENT),
            // 官方向导：用户申请加群属 GROUP_MEMBER_EVENT (1<<24)，机器人须为群管理员才收得到
            new Descriptor(EventType.GROUP_JOIN_REQUEST, "入群申请", Intents.GROUP_MEMBER_EVENT),
            new Descriptor(EventType.SUBSCRIBE_MESSAGE_STATUS, "订阅授权变更", Intents.GROUP_AND_C2C_EVENT),
            // ---- 群机器人状态 / 权限（2026-12-11 新增，均属 1<<25）----
            new Descriptor(EventType.GROUP_BOT_PROACTIVE_MSG_CHANGE, "机器人主动消息开关变更",
                    Intents.GROUP_AND_C2C_EVENT),
            new Descriptor(EventType.GROUP_BOT_RECV_SCOPE_CHANGE, "机器人接收范围变更",
                    Intents.GROUP_AND_C2C_EVENT),
            new Descriptor(EventType.GROUP_MEMBER_ROLE_CHANGE, "群成员角色变更",
                    Intents.GROUP_AND_C2C_EVENT),
            new Descriptor(EventType.GROUP_BOT_PERMISSION_CHANGE, "机器人权限变更",
                    Intents.GROUP_AND_C2C_EVENT),
            // ---- 群成员（独立 intent）----
            new Descriptor(EventType.GROUP_MEMBER_ADD, "群成员加入", Intents.GROUP_MEMBER_EVENT),
            new Descriptor(EventType.GROUP_MEMBER_REMOVE, "群成员移除", Intents.GROUP_MEMBER_EVENT),
            // ---- 互动 ----
            new Descriptor(EventType.INTERACTION_CREATE, "互动事件", Intents.INTERACTION),
            // ---- 频道消息（官方 intents：AT/PUBLIC_MESSAGE_DELETE 属公域 1<<30；MESSAGE_* 属私域 1<<9）----
            new Descriptor(EventType.AT_MESSAGE_CREATE, "频道艾特消息", Intents.PUBLIC_GUILD_MESSAGES),
            new Descriptor(EventType.PUBLIC_MESSAGE_DELETE, "频道消息删除(公域)", Intents.PUBLIC_GUILD_MESSAGES),
            new Descriptor(EventType.MESSAGE_CREATE, "频道全量消息(私域)", Intents.GUILD_MESSAGES),
            new Descriptor(EventType.MESSAGE_DELETE, "频道消息删除(私域)", Intents.GUILD_MESSAGES),
            new Descriptor(EventType.DIRECT_MESSAGE_CREATE, "频道私信消息", Intents.DIRECT_MESSAGE),
            new Descriptor(EventType.DIRECT_MESSAGE_DELETE, "频道私信删除", Intents.DIRECT_MESSAGE),
            // ---- 频道生命周期 ----
            new Descriptor(EventType.GUILD_CREATE, "加入频道", Intents.GUILDS),
            new Descriptor(EventType.GUILD_UPDATE, "频道资料变更", Intents.GUILDS),
            new Descriptor(EventType.GUILD_DELETE, "退出频道", Intents.GUILDS),
            new Descriptor(EventType.CHANNEL_CREATE, "子频道创建", Intents.GUILDS),
            new Descriptor(EventType.CHANNEL_UPDATE, "子频道更新", Intents.GUILDS),
            new Descriptor(EventType.CHANNEL_DELETE, "子频道删除", Intents.GUILDS),
            new Descriptor(EventType.GUILD_MEMBER_ADD, "频道成员加入", Intents.GUILD_MEMBERS),
            new Descriptor(EventType.GUILD_MEMBER_UPDATE, "频道成员变更", Intents.GUILD_MEMBERS),
            new Descriptor(EventType.GUILD_MEMBER_REMOVE, "频道成员移除", Intents.GUILD_MEMBERS),
            // ---- 表情表态 ----
            new Descriptor(EventType.MESSAGE_REACTION_ADD, "表态添加", Intents.GUILD_MESSAGE_REACTIONS),
            new Descriptor(EventType.MESSAGE_REACTION_REMOVE, "表态移除", Intents.GUILD_MESSAGE_REACTIONS),
            // ---- 论坛 / 帖子（私域，1<<28；帖子里 @机器人 走 FORUM_REPLY_CREATE）----
            new Descriptor(EventType.FORUM_THREAD_CREATE, "创建主题", Intents.FORUMS_EVENT),
            new Descriptor(EventType.FORUM_THREAD_UPDATE, "更新主题", Intents.FORUMS_EVENT),
            new Descriptor(EventType.FORUM_THREAD_DELETE, "删除主题", Intents.FORUMS_EVENT),
            new Descriptor(EventType.FORUM_POST_CREATE, "创建帖子", Intents.FORUMS_EVENT),
            new Descriptor(EventType.FORUM_POST_DELETE, "删除帖子", Intents.FORUMS_EVENT),
            new Descriptor(EventType.FORUM_REPLY_CREATE, "帖子回复", Intents.FORUMS_EVENT),
            new Descriptor(EventType.FORUM_REPLY_DELETE, "删除回复", Intents.FORUMS_EVENT),
            new Descriptor(EventType.FORUM_PUBLISH_AUDIT_RESULT, "发帖审核结果", Intents.FORUMS_EVENT),
            // ---- 音频 ----
            new Descriptor(EventType.AUDIO_START, "音频开始", Intents.AUDIO_ACTION),
            new Descriptor(EventType.AUDIO_FINISH, "音频结束", Intents.AUDIO_ACTION),
            new Descriptor(EventType.AUDIO_ON_MIC, "上麦", Intents.AUDIO_ACTION),
            new Descriptor(EventType.AUDIO_OFF_MIC, "下麦", Intents.AUDIO_ACTION),
            new Descriptor(EventType.AUDIO_OR_LIVE_CHANNEL_MEMBER_ENTER, "音视频成员进入", Intents.AUDIO_ACTION),
            new Descriptor(EventType.AUDIO_OR_LIVE_CHANNEL_MEMBER_EXIT, "音视频成员离开", Intents.AUDIO_ACTION),
            // ---- 消息审核 ----
            new Descriptor(EventType.MESSAGE_AUDIT_PASS, "审核通过", Intents.MESSAGE_AUDIT),
            new Descriptor(EventType.MESSAGE_AUDIT_REJECT, "审核不通过", Intents.MESSAGE_AUDIT)
    );

    private static final Map<String, Descriptor> BY_TYPE = index();

    /** 官方已下线、SDK 仅保留解码兼容的事件。 */
    private static final Set<String> OFFLINE = Set.of(
            EventType.GROUP_MSG_RECEIVE, EventType.GROUP_MSG_REJECT);

    private EventCatalog() {
    }

    private static Map<String, Descriptor> index() {
        Map<String, Descriptor> map = new LinkedHashMap<>();
        for (Descriptor d : ALL) {
            map.put(d.type(), d);
        }
        return Map.copyOf(map);
    }

    /**
     * @return 全部事件描述（含系统事件）
     */
    public static List<Descriptor> all() {
        return ALL;
    }

    /**
     * @return 可订阅的事件描述（排除系统事件）
     */
    public static List<Descriptor> subscribable() {
        List<Descriptor> out = new ArrayList<>();
        for (Descriptor d : ALL) {
            if (d.subscribable()) {
                out.add(d);
            }
        }
        return out;
    }

    /**
     * @param type 事件名
     * @return 描述；未知事件返回空
     */
    public static Optional<Descriptor> of(String type) {
        return Optional.ofNullable(type == null ? null : BY_TYPE.get(type));
    }

    /**
     * @param type 事件名
     * @return 中文名；未知返回 null
     */
    public static String nameZh(String type) {
        Descriptor d = type == null ? null : BY_TYPE.get(type);
        return d == null ? null : d.nameZh();
    }

    /**
     * @param type 事件名
     * @return 所属 intent 位；系统事件或未知返回 -1
     */
    public static long intentOf(String type) {
        Descriptor d = type == null ? null : BY_TYPE.get(type);
        return d == null ? -1 : d.intent();
    }

    /**
     * @param type 事件名
     * @return 是否已被官方下线（SDK 可能仍保留解码兼容）
     */
    public static boolean isOffline(String type) {
        return type != null && OFFLINE.contains(type);
    }
}
