package com.xuanji.qqbot.spring;

import com.xuanji.qqbot.event.C2cMessageCreate;
import com.xuanji.qqbot.event.C2cMsgReceive;
import com.xuanji.qqbot.event.C2cMsgReject;
import com.xuanji.qqbot.event.Event;
import com.xuanji.qqbot.event.EventType;
import com.xuanji.qqbot.event.FriendAdd;
import com.xuanji.qqbot.event.FriendDel;
import com.xuanji.qqbot.event.GroupAddRobot;
import com.xuanji.qqbot.event.GroupAtMessageCreate;
import com.xuanji.qqbot.event.GroupBotPermissionChange;
import com.xuanji.qqbot.event.GroupBotProactiveMsgChange;
import com.xuanji.qqbot.event.GroupBotRecvScopeChange;
import com.xuanji.qqbot.event.GroupDelRobot;
import com.xuanji.qqbot.event.GroupJoinRequest;
import com.xuanji.qqbot.event.GroupMemberAdd;
import com.xuanji.qqbot.event.GroupMemberRemove;
import com.xuanji.qqbot.event.GroupMemberRoleChange;
import com.xuanji.qqbot.event.GroupMessageCreate;
import com.xuanji.qqbot.event.GroupMsgReceive;
import com.xuanji.qqbot.event.GroupMsgReject;
import com.xuanji.qqbot.event.InteractionCreate;
import com.xuanji.qqbot.event.ChannelMessageDelete;
import com.xuanji.qqbot.event.ChannelMessageEvent;
import com.xuanji.qqbot.event.ChannelRawEvent;
import com.xuanji.qqbot.event.AudioChannelMemberEvent;
import com.xuanji.qqbot.event.ForumEvent;
import com.xuanji.qqbot.event.SubscribeMessageStatus;
import org.springframework.core.annotation.AnnotatedElementUtils;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * 事件方法绑定：注解 → 事件类型 / 事件名。
 */
final class XuanjiEventBindings {
    record Binding(
            Class<? extends Annotation> ann,
            String eventName,
            Class<? extends Event> eventType,
            Function<Event, String> contentExtractor
    ) {
    }

    private static final List<Binding> BINDINGS = List.of(
            // 单聊
            new Binding(C2cMessageCreateEvent.class, EventType.C2C_MESSAGE_CREATE,
                    C2cMessageCreate.class, e -> ((C2cMessageCreate) e).content()),
            new Binding(FriendAddEvent.class, EventType.FRIEND_ADD, FriendAdd.class, e -> null),
            new Binding(FriendDelEvent.class, EventType.FRIEND_DEL, FriendDel.class, e -> null),
            new Binding(C2cMsgRejectEvent.class, EventType.C2C_MSG_REJECT, C2cMsgReject.class, e -> null),
            new Binding(C2cMsgReceiveEvent.class, EventType.C2C_MSG_RECEIVE, C2cMsgReceive.class, e -> null),
            // 群聊：@Command 用去掉 <@id>/表情后的正文匹配
            new Binding(GroupAtMessageCreateEvent.class, EventType.GROUP_AT_MESSAGE_CREATE,
                    GroupAtMessageCreate.class, e -> ((GroupAtMessageCreate) e).contentAsText()),
            new Binding(GroupMessageCreateEvent.class, EventType.GROUP_MESSAGE_CREATE,
                    GroupMessageCreate.class, e -> ((GroupMessageCreate) e).contentWithoutMentions()),
            new Binding(GroupAddRobotEvent.class, EventType.GROUP_ADD_ROBOT, GroupAddRobot.class, e -> null),
            new Binding(GroupDelRobotEvent.class, EventType.GROUP_DEL_ROBOT, GroupDelRobot.class, e -> null),
            new Binding(GroupMemberAddEvent.class, EventType.GROUP_MEMBER_ADD, GroupMemberAdd.class, e -> null),
            new Binding(GroupMemberRemoveEvent.class, EventType.GROUP_MEMBER_REMOVE, GroupMemberRemove.class, e -> null),
            new Binding(GroupMsgReceiveEvent.class, EventType.GROUP_MSG_RECEIVE, GroupMsgReceive.class, e -> null),
            new Binding(GroupMsgRejectEvent.class, EventType.GROUP_MSG_REJECT, GroupMsgReject.class, e -> null),
            new Binding(SubscribeMessageStatusEvent.class, EventType.SUBSCRIBE_MESSAGE_STATUS,
                    SubscribeMessageStatus.class, e -> null),
            new Binding(GroupJoinRequestEvent.class, EventType.GROUP_JOIN_REQUEST,
                    GroupJoinRequest.class, e -> null),
            // 2026-12-11 新增：群机器人状态 / 权限事件
            new Binding(GroupBotProactiveMsgChangeEvent.class, EventType.GROUP_BOT_PROACTIVE_MSG_CHANGE,
                    GroupBotProactiveMsgChange.class, e -> null),
            new Binding(GroupBotRecvScopeChangeEvent.class, EventType.GROUP_BOT_RECV_SCOPE_CHANGE,
                    GroupBotRecvScopeChange.class, e -> null),
            new Binding(GroupMemberRoleChangeEvent.class, EventType.GROUP_MEMBER_ROLE_CHANGE,
                    GroupMemberRoleChange.class, e -> null),
            new Binding(GroupBotPermissionChangeEvent.class, EventType.GROUP_BOT_PERMISSION_CHANGE,
                    GroupBotPermissionChange.class, e -> null),
            // 互动
            new Binding(InteractionCreateEvent.class, EventType.INTERACTION_CREATE,
                    InteractionCreate.class, e -> null),
            // 频道域（三个类型共用 ChannelMessageEvent，注册时按事件名再筛一次）
            new Binding(ChannelAtMessageCreateEvent.class, EventType.AT_MESSAGE_CREATE,
                    ChannelMessageEvent.class, e -> ((ChannelMessageEvent) e).content()),
            new Binding(ChannelMessageCreateEvent.class, EventType.MESSAGE_CREATE,
                    ChannelMessageEvent.class, e -> ((ChannelMessageEvent) e).content()),
            new Binding(ChannelDirectMessageCreateEvent.class, EventType.DIRECT_MESSAGE_CREATE,
                    ChannelMessageEvent.class, e -> ((ChannelMessageEvent) e).content()),
            // 频道消息删除（MESSAGE_DELETE / PUBLIC_MESSAGE_DELETE / DIRECT_MESSAGE_DELETE 共用）
            new Binding(ChannelMessageDeleteEvent.class, null, ChannelMessageDelete.class, e -> null),
            // 音视频/直播成员进出（两种类型共用一个模型）
            new Binding(AudioOrLiveChannelMemberEvent.class, null,
                    AudioChannelMemberEvent.class, e -> null),
            // 论坛：8 种类型共用一个模型，eventName 为 null 表示不按类型过滤
            new Binding(ForumEventReceived.class, null,
                    ForumEvent.class, e -> ((ForumEvent) e).content()),
            // 其余频道事件（生命周期/成员/表态/音频/审核）：同样共用一个通用模型
            new Binding(ChannelEventReceived.class, null,
                    ChannelRawEvent.class, e -> null)
    );

    private XuanjiEventBindings() {
    }

    /**
     * 找出方法上的事件绑定（至多一个）。
     */
    static Binding find(Method method) {
        for (Binding b : BINDINGS) {
            if (AnnotatedElementUtils.hasAnnotation(method, b.ann())) {
                return b;
            }
        }
        return null;
    }

    /**
     * 取方法上全部 @Command。
     */
    static List<Command> commands(Method method) {
        List<Command> list = new ArrayList<>();
        Command[] all = method.getAnnotationsByType(Command.class);
        if (all != null) {
            for (Command c : all) {
                list.add(c);
            }
        }
        return list;
    }

    /**
     * 用 @Command 过滤消息内容。多个 Command 为或；无 Command 则始终通过。
     *
     * @return true 表示应触发
     */
    /**
     * 启动期校验 {@code @Command} 正则，避免第一条消息才报错。
     *
     * @param commands 命令注解
     */
    static void validateCommands(List<Command> commands) {
        for (Command c : commands) {
            if (c.type() == CommandMatchType.REGEX) {
                if (c.value() == null || c.value().isEmpty()) {
                    throw new IllegalStateException("@Command REGEX 的 value 不能为空");
                }
                int flags = c.ignoreCase()
                        ? java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE
                        : 0;
                try {
                    java.util.regex.Pattern.compile(c.value(), flags);
                } catch (java.util.regex.PatternSyntaxException e) {
                    throw new IllegalStateException("非法的 @Command 正则: " + c.value(), e);
                }
            }
        }
    }

    static boolean matchesCommands(List<Command> commands, String content) {        if (commands.isEmpty()) {
            return true;
        }
        String raw = content == null ? "" : content;
        String trimmed = raw.trim();
        for (Command c : commands) {
            if (matchesOne(c, raw, trimmed)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesOne(Command c, String raw, String trimmed) {
        String pattern = c.value() == null ? "" : c.value();
        if (pattern.isEmpty()) {
            return false;
        }
        return switch (c.type()) {
            case PREFIX -> startsWith(trimmed, pattern, c.ignoreCase());
            case SUFFIX -> endsWith(trimmed, pattern, c.ignoreCase());
            case EXACT -> eq(trimmed, pattern, c.ignoreCase());
            case REGEX -> {
                int flags = c.ignoreCase()
                        ? java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE
                        : 0;
                yield compiled(pattern, flags).matcher(raw).matches();
            }
        };
    }

    /** 正则缓存：避免每条消息为同一 @Command 重复 compile；上限保护防止动态 pattern 泄漏。 */
    private static final java.util.concurrent.ConcurrentHashMap<String, java.util.regex.Pattern> PATTERNS =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final int MAX_PATTERNS = 1024;

    private static java.util.regex.Pattern compiled(String pattern, int flags) {
        String key = flags + ":" + pattern;
        java.util.regex.Pattern cached = PATTERNS.get(key);
        if (cached != null) {
            return cached;
        }
        if (PATTERNS.size() >= MAX_PATTERNS) {
            PATTERNS.clear();
        }
        return PATTERNS.computeIfAbsent(key,
                k -> java.util.regex.Pattern.compile(pattern, flags));
    }

    private static boolean startsWith(String s, String p, boolean ignoreCase) {
        if (ignoreCase) {
            return s.toLowerCase(java.util.Locale.ROOT).startsWith(p.toLowerCase(java.util.Locale.ROOT));
        }
        return s.startsWith(p);
    }

    private static boolean endsWith(String s, String p, boolean ignoreCase) {
        if (ignoreCase) {
            return s.toLowerCase(java.util.Locale.ROOT).endsWith(p.toLowerCase(java.util.Locale.ROOT));
        }
        return s.endsWith(p);
    }

    private static boolean eq(String s, String p, boolean ignoreCase) {
        if (ignoreCase) {
            return s.equalsIgnoreCase(p);
        }
        return s.equals(p);
    }
}
