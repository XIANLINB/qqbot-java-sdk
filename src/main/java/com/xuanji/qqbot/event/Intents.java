package com.xuanji.qqbot.event;

/**
 * 事件订阅 Intent 位标记。
 * 取值对齐官方「事件订阅 Intents」；WebSocket Identify 时写入 d.intents。
 * <p>
 * 推荐默认使用 {@link #recommended()}，即官方默认开放的频道位 + 群/单聊 + 互动；
 * 显式订阅群成员/入群申请时使用 {@link #groupC2cAndInteraction()}（含 GROUP_MEMBER_EVENT，
 * 1&lt;&lt;24）或通过 {@code events} 单独指定。Webhook 无需 intents，在开放平台勾选事件即可。
 */
public final class Intents {
    /** 频道/子频道变更 */
    public static final long GUILDS = 1L << 0;
    /** 频道成员变更 */
    public static final long GUILD_MEMBERS = 1L << 1;
    /** 群成员事件 GROUP_MEMBER_ADD / GROUP_MEMBER_REMOVE（官方 1&lt;&lt;24） */
    public static final long GROUP_MEMBER_EVENT = 1L << 24;
    /** 频道全量消息 */
    public static final long GUILD_MESSAGES = 1L << 9;
    /** 表情表态 */
    public static final long GUILD_MESSAGE_REACTIONS = 1L << 10;
    /** 频道私信 */
    public static final long DIRECT_MESSAGE = 1L << 12;
    /**
     * 群聊与单聊事件（官方 1&lt;&lt;25）。
     * 含：C2C_MESSAGE_CREATE、FRIEND_*、C2C_MSG_*、GROUP_AT_MESSAGE_CREATE、
     * GROUP_MESSAGE_CREATE（需权限）、GROUP_ADD/DEL_ROBOT、GROUP_MSG_*、
     * SUBSCRIBE_MESSAGE_STATUS，以及 2026-12-11 新增的 4 个群机器人状态/权限事件。
     * <p>
     * GROUP_MEMBER_ADD / GROUP_MEMBER_REMOVE / GROUP_JOIN_REQUEST 属于独立的
     * {@link #GROUP_MEMBER_EVENT}（1&lt;&lt;24），不在本位内。
     */
    public static final long GROUP_AND_C2C_EVENT = 1L << 25;
    /** 互动事件 INTERACTION_CREATE（官方 1&lt;&lt;26） */
    public static final long INTERACTION = 1L << 26;
    /** 消息审核 */
    public static final long MESSAGE_AUDIT = 1L << 27;
    /** 论坛 */
    public static final long FORUMS_EVENT = 1L << 28;
    /** 音频 */
    public static final long AUDIO_ACTION = 1L << 29;
    /** 频道公域消息 */
    public static final long PUBLIC_GUILD_MESSAGES = 1L << 30;

    private Intents() {
    }

    /**
     * 按位或拼接。
     *
     * @param bits 若干 intent
     * @return 组合值
     */
    public static long of(long... bits) {
        long v = 0;
        for (long b : bits) {
            v |= b;
        }
        return v;
    }

    /**
     * 仅 GROUP_AND_C2C_EVENT。
     *
     * @return intent
     */
    public static long groupAndC2c() {
        return GROUP_AND_C2C_EVENT;
    }

    /**
     * 群/单聊 + 群成员 + 互动。实际包含
     * {@code GROUP_AND_C2C_EVENT | GROUP_MEMBER_EVENT | INTERACTION} 三位。
     *
     * @return intents
     */
    public static long groupC2cAndInteraction() {
        return of(GROUP_AND_C2C_EVENT, GROUP_MEMBER_EVENT, INTERACTION);
    }

    /**
     * 全部已知事件位（「订阅全部」的取值），对齐官方 intents 表：
     * GUILDS / GUILD_MEMBERS / GUILD_MESSAGES / GUILD_MESSAGE_REACTIONS / DIRECT_MESSAGE /
     * GROUP_MEMBER_EVENT / GROUP_AND_C2C_EVENT / INTERACTION / MESSAGE_AUDIT / FORUMS_EVENT /
     * AUDIO_ACTION / PUBLIC_GUILD_MESSAGES。
     * <p>
     * <b>注意</b>：官方只对 GUILDS、GUILD_MEMBERS、PUBLIC_GUILD_MESSAGES 默认开放权限，
     * 其余（尤其 GUILD_MESSAGES 私域消息、FORUMS_EVENT 论坛事件）需要先申请；
     * 若在 Identify 里带了无权限的位，网关会直接断开连接。
     * 遇到这种情况请改用显式的 {@code events} / {@code intents} 列表，
     * 或依赖 {@link #needsApplication(long)} 做启动期提示。
     *
     * @return intents
     */
    public static long allSupported() {
        return of(GUILDS, GUILD_MEMBERS, GUILD_MESSAGES, GUILD_MESSAGE_REACTIONS, DIRECT_MESSAGE,
                GROUP_MEMBER_EVENT, GROUP_AND_C2C_EVENT, INTERACTION, MESSAGE_AUDIT,
                FORUMS_EVENT, AUDIO_ACTION, PUBLIC_GUILD_MESSAGES);
    }

    /**
     * 推荐默认值：官方默认开放的频道位 + 群/单聊 + 互动。
     * <p>
     * 刻意不包含 GUILD_MESSAGES / FORUMS_EVENT / AUDIO_ACTION / MESSAGE_AUDIT 等私域位，
     * 因为这些位需要先在开放平台申请；默认带上会导致 Identify 被拒（close 4014），
     * 自动降级后又可能把群/单聊位一起裁掉，让机器人"连上但收不到消息"。
     * 需要更多事件时用 {@code events} 显式列出，或使用 {@link #allSupported()}。
     *
     * @return intents
     */
    public static long recommended() {
        return of(GUILDS, GUILD_MEMBERS, PUBLIC_GUILD_MESSAGES,
                GROUP_AND_C2C_EVENT, INTERACTION);
    }

    /**
     * 官方默认开放权限的事件位（无需申请即可订阅）。
     *
     * @return GUILDS | GUILD_MEMBERS | PUBLIC_GUILD_MESSAGES
     */
    public static long defaultOpen() {
        return of(GUILDS, GUILD_MEMBERS, PUBLIC_GUILD_MESSAGES);
    }

    /**
     * 找出需要额外申请权限的事件位（官方默认不开放的那些）。
     *
     * @param bits 事件位
     * @return 需申请的位名称列表；空表示全部默认可用
     */
    public static java.util.List<String> needsApplication(long bits) {
        long extra = bits & ~defaultOpen();
        return extra == 0 ? java.util.List.of() : names(extra);
    }

    /**
     * 把事件位裁剪成官方默认开放的子集（4014 降级用）。
     *
     * @param bits 原事件位
     * @return 只保留无需申请的位
     */
    public static long maskDefaultOpen(long bits) {
        return bits & defaultOpen();
    }

    /**
     * intent 名称 → 位（大小写不敏感，容忍下划线/连字符/空格差异）。
     *
     * @param name 名称，如 GROUP_AND_C2C_EVENT、group-and-c2c-event
     * @return 位；未知返回 0
     */
    public static long byName(String name) {
        if (name == null || name.isBlank()) {
            return 0;
        }
        String key = name.trim().toUpperCase(java.util.Locale.ROOT).replace('-', '_').replace(' ', '_');
        return switch (key) {
            case "GUILDS" -> GUILDS;
            case "GUILD_MEMBERS" -> GUILD_MEMBERS;
            case "GUILD_MESSAGES" -> GUILD_MESSAGES;
            case "GUILD_MESSAGE_REACTIONS" -> GUILD_MESSAGE_REACTIONS;
            case "DIRECT_MESSAGE" -> DIRECT_MESSAGE;
            case "GROUP_AND_C2C_EVENT", "GROUP_AND_C2C" -> GROUP_AND_C2C_EVENT;
            case "GROUP_MEMBER_EVENT", "GROUP_MEMBER" -> GROUP_MEMBER_EVENT;
            case "INTERACTION" -> INTERACTION;
            case "MESSAGE_AUDIT" -> MESSAGE_AUDIT;
            case "FORUMS_EVENT" -> FORUMS_EVENT;
            case "AUDIO_ACTION" -> AUDIO_ACTION;
            case "PUBLIC_GUILD_MESSAGES" -> PUBLIC_GUILD_MESSAGES;
            default -> 0;
        };
    }

    /**
     * 位 → 名称列表（便于控制台展示）。
     *
     * @param bits intent 位
     * @return 名称列表
     */
    public static java.util.List<String> names(long bits) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if ((bits & GUILDS) != 0) {
            out.add("GUILDS");
        }
        if ((bits & GUILD_MEMBERS) != 0) {
            out.add("GUILD_MEMBERS");
        }
        if ((bits & GUILD_MESSAGES) != 0) {
            out.add("GUILD_MESSAGES");
        }
        if ((bits & GUILD_MESSAGE_REACTIONS) != 0) {
            out.add("GUILD_MESSAGE_REACTIONS");
        }
        if ((bits & DIRECT_MESSAGE) != 0) {
            out.add("DIRECT_MESSAGE");
        }
        if ((bits & GROUP_AND_C2C_EVENT) != 0) {
            out.add("GROUP_AND_C2C_EVENT");
        }
        if ((bits & GROUP_MEMBER_EVENT) != 0) {
            out.add("GROUP_MEMBER_EVENT");
        }
        if ((bits & INTERACTION) != 0) {
            out.add("INTERACTION");
        }
        if ((bits & MESSAGE_AUDIT) != 0) {
            out.add("MESSAGE_AUDIT");
        }
        if ((bits & FORUMS_EVENT) != 0) {
            out.add("FORUMS_EVENT");
        }
        if ((bits & AUDIO_ACTION) != 0) {
            out.add("AUDIO_ACTION");
        }
        if ((bits & PUBLIC_GUILD_MESSAGES) != 0) {
            out.add("PUBLIC_GUILD_MESSAGES");
        }
        return out;
    }
}
