package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.api.GroupAdminApi;
import com.xuanji.qqbot.api.JoinApprovalStrategyApi;
import com.xuanji.qqbot.api.MessageApi;
import com.xuanji.qqbot.event.Event;
import com.xuanji.qqbot.event.GroupMessageCreate;
import com.xuanji.qqbot.model.group.BatchRemoveMembersResult;
import com.xuanji.qqbot.model.group.BlacklistPage;
import com.xuanji.qqbot.model.group.GroupAnnouncement;
import com.xuanji.qqbot.model.group.GroupAnnouncementPage;
import com.xuanji.qqbot.model.group.GroupBotState;
import com.xuanji.qqbot.model.group.GroupInfo;
import com.xuanji.qqbot.model.group.GroupMember;
import com.xuanji.qqbot.model.group.GroupMemberPage;
import com.xuanji.qqbot.model.group.JoinRequestPage;
import com.xuanji.qqbot.model.group.RestrictChatSetting;
import com.xuanji.qqbot.model.group.SetMemberMuteState;
import com.xuanji.qqbot.model.message.MessageIdResult;
import com.xuanji.qqbot.model.message.OutgoingMessage;
import com.xuanji.qqbot.model.message.PostMessage;
import com.xuanji.qqbot.model.message.User;
import com.xuanji.qqbot.reply.ReplyRouter;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 群聊场景门面：发消息、禁言、踢人、群管理 API。
 */
public final class GroupActions {
    private final MessageApi messageApi;
    private final ReplyRouter replyRouter;
    private final GroupAdminApi groupAdminApi;
    private final JoinApprovalStrategyApi approvalStrategyApi;

    /**
     * @param messageApi        消息 API
     * @param replyRouter       被动回复路由器
     * @param groupAdminApi     群管理 API
     * @param approvalStrategyApi 入群自动审批策略 API
     */
    public GroupActions(MessageApi messageApi, ReplyRouter replyRouter, GroupAdminApi groupAdminApi,
                        JoinApprovalStrategyApi approvalStrategyApi) {
        this.messageApi = messageApi;
        this.replyRouter = replyRouter;
        this.groupAdminApi = groupAdminApi;
        this.approvalStrategyApi = approvalStrategyApi;
    }

    // ---- 消息 ----

    /**
     * 被动回复（自动 msg_id + msg_seq）。
     *
     * @param event 群事件
     * @param text  文本
     * @return 发送结果
     */
    public MessageIdResult reply(Event event, String text) {
        return replyRouter.reply(event, OutgoingMessage.text(text));
    }

    /**
     * @param event 群事件
     * @param msg   统一消息体
     * @return 发送结果
     */
    public MessageIdResult reply(Event event, OutgoingMessage msg) {
        return replyRouter.reply(event, msg);
    }

    /**
     * 主动发送文本。
     *
     * @param groupOpenid 群 OpenID
     * @param text        文本
     * @return 发送结果
     */
    public MessageIdResult send(String groupOpenid, String text) {
        return send(groupOpenid, OutgoingMessage.text(text));
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param msg         统一消息体
     * @return 发送结果
     */
    public MessageIdResult send(String groupOpenid, OutgoingMessage msg) {
        return messageApi.postGroup(groupOpenid, msg.post());
    }

    /**
     * @param groupOpenid 群
     * @param markdown    Markdown
     * @return 发送结果
     */
    public MessageIdResult sendMarkdown(String groupOpenid, String markdown) {
        return messageApi.postGroup(groupOpenid, PostMessage.markdown(markdown));
    }

    /**
     * @param groupOpenid 群
     * @param fileInfo    富媒体 file_info
     * @return 发送结果
     */
    public MessageIdResult sendMedia(String groupOpenid, String fileInfo) {
        return messageApi.postGroup(groupOpenid, PostMessage.media(fileInfo));
    }

    /**
     * @param event 事件
     * @param markdown Markdown
     * @return 发送结果
     */
    public MessageIdResult replyMarkdown(Event event, String markdown) {
        return replyRouter.reply(event, OutgoingMessage.markdown(markdown));
    }

    /**
     * @param event 事件
     * @param fileInfo 富媒体 file_info
     * @return 发送结果
     */
    public MessageIdResult replyMedia(Event event, String fileInfo) {
        return replyRouter.reply(event, OutgoingMessage.media(fileInfo));
    }

    /**
     * 主动发送别名，便于旧代码迁移。
     *
     * @param groupOpenid 群 OpenID
     * @param text        文本
     * @return 发送结果
     */
    public MessageIdResult sendMsg(String groupOpenid, String text) {
        return send(groupOpenid, text);
    }

    /**
     * 被动回复别名。
     *
     * @param event 群事件
     * @param text  文本
     * @return 发送结果
     */
    public MessageIdResult sendMsg(Event event, String text) {
        return reply(event, text);
    }

    // ---- 禁言 / 踢人 ----

    /**
     * 批量禁言（从当前时刻起算，最长 30 天）。
     *
     * @param groupOpenid   群 OpenID
     * @param memberOpenids 成员 OpenID 列表
     * @param duration      时长
     * @return 提交人数
     */
    public int muteMembers(String groupOpenid, List<String> memberOpenids, Duration duration) {
        Objects.requireNonNull(memberOpenids, "memberOpenids");
        List<SetMemberMuteState> states = new ArrayList<>(memberOpenids.size());
        for (String openid : memberOpenids) {
            if (openid != null && !openid.isBlank()) {
                states.add(SetMemberMuteState.add(openid, duration));
            }
        }
        if (states.isEmpty()) {
            throw new IllegalArgumentException("memberOpenids 不能为空");
        }
        groupAdminApi.setMemberMute(groupOpenid, states);
        return states.size();
    }

    /**
     * 禁言单个成员。
     *
     * @param groupOpenid  群
     * @param memberOpenid 成员
     * @param duration     时长
     */
    public void muteMember(String groupOpenid, String memberOpenid, Duration duration) {
        groupAdminApi.muteMember(groupOpenid, memberOpenid, duration);
    }

    /**
     * 解除单个成员禁言。
     *
     * @param groupOpenid  群
     * @param memberOpenid 成员
     */
    public void unmuteMember(String groupOpenid, String memberOpenid) {
        groupAdminApi.unmuteMember(groupOpenid, memberOpenid);
    }

    /**
     * 禁言消息中所有被 @ 的普通用户（不含机器人）。
     *
     * @param msg      群全量消息事件
     * @param duration 时长
     * @return 提交人数
     */
    public int muteMentioned(GroupMessageCreate msg, Duration duration) {
        Objects.requireNonNull(msg, "msg");
        List<String> openids = new ArrayList<>();
        for (User user : msg.mentionedUsers()) {
            if (user == null) {
                continue;
            }
            String openid = user.memberOpenid() != null ? user.memberOpenid() : user.id();
            if (openid != null && !openid.isBlank()) {
                openids.add(openid);
            }
        }
        if (openids.isEmpty()) {
            throw new IllegalArgumentException("消息没有 @ 任何普通用户");
        }
        return muteMembers(msg.groupOpenid(), openids, duration);
    }

    /**
     * 批量解除禁言。
     *
     * @param groupOpenid   群 OpenID
     * @param memberOpenids 成员 OpenID 列表
     * @return 提交人数
     */
    public int unmuteMembers(String groupOpenid, List<String> memberOpenids) {
        Objects.requireNonNull(memberOpenids, "memberOpenids");
        List<SetMemberMuteState> states = new ArrayList<>(memberOpenids.size());
        for (String openid : memberOpenids) {
            if (openid != null && !openid.isBlank()) {
                states.add(SetMemberMuteState.unmute(openid));
            }
        }
        if (states.isEmpty()) {
            throw new IllegalArgumentException("memberOpenids 不能为空");
        }
        groupAdminApi.setMemberMute(groupOpenid, states);
        return states.size();
    }

    /**
     * 批量移除成员（1~20 个）。
     *
     * @param groupOpenid   群 OpenID
     * @param memberOpenids 成员 OpenID 列表
     * @return 移除结果
     */
    public BatchRemoveMembersResult kickMembers(String groupOpenid, List<String> memberOpenids) {
        return groupAdminApi.batchRemoveMembers(groupOpenid, memberOpenids);
    }

    /**
     * 移除消息中所有被 @ 的普通用户。
     *
     * @param msg 群全量消息事件
     * @return 移除结果；没有目标时返回 null
     */
    public BatchRemoveMembersResult kickMentioned(GroupMessageCreate msg) {
        Objects.requireNonNull(msg, "msg");
        List<String> openids = new ArrayList<>();
        for (User user : msg.mentionedUsers()) {
            if (user == null) {
                continue;
            }
            String openid = user.memberOpenid() != null ? user.memberOpenid() : user.id();
            if (openid != null && !openid.isBlank()) {
                openids.add(openid);
            }
        }
        if (openids.isEmpty()) {
            return null;
        }
        return kickMembers(msg.groupOpenid(), openids);
    }

    // ---- 群信息 / 成员 / 黑名单 / 审批 ----

    /** @param groupOpenid 群 @return 群信息 */
    public GroupInfo info(String groupOpenid) {
        return groupAdminApi.getGroupInfo(groupOpenid);
    }

    /** @param groupOpenid 群 @return 机器人群内状态 */
    public GroupBotState botState(String groupOpenid) {
        return groupAdminApi.getBotState(groupOpenid);
    }

    /** @param groupOpenid 群 @return 群公告迭代器（单页 10 条） */
    public Iterable<GroupAnnouncement> announcements(String groupOpenid) {
        return groupAdminApi.announcementPages(groupOpenid);
    }

    /** @param groupOpenid 群 @param limit 每页条数（默认 10，最大 50） @return 群公告迭代器 */
    public Iterable<GroupAnnouncement> announcements(String groupOpenid, Integer limit) {
        return groupAdminApi.announcementPages(groupOpenid, limit);
    }

    /** @param groupOpenid 群 @param cursor 游标 @param limit 条数 @return 群公告页 */
    public GroupAnnouncementPage announcePage(String groupOpenid, String cursor, Integer limit) {
        return groupAdminApi.listAnnounces(groupOpenid, cursor, limit);
    }

    /** @param groupOpenid 群 @param cursor 游标 @return 成员页 */
    public GroupMemberPage members(String groupOpenid, String cursor) {
        return groupAdminApi.listMembers(groupOpenid, cursor);
    }

    /** @param groupOpenid 群 @return 成员迭代器 */
    public Iterable<GroupMember> memberPages(String groupOpenid) {
        return groupAdminApi.memberPages(groupOpenid);
    }

    /** @param groupOpenid 群 @param memberOpenid 成员 @return 成员 */
    public GroupMember member(String groupOpenid, String memberOpenid) {
        return groupAdminApi.getMember(groupOpenid, memberOpenid);
    }

    /** @param groupOpenid 群 @param cursor 游标 @param limit 条数 @return 黑名单页 */
    public BlacklistPage blacklist(String groupOpenid, String cursor, Integer limit) {
        return groupAdminApi.listBlacklist(groupOpenid, cursor, limit);
    }

    /** @param groupOpenid 群 @return 黑名单迭代器 */
    public Iterable<BlacklistPage.BlacklistUser> blacklistPages(String groupOpenid) {
        return groupAdminApi.blacklistPages(groupOpenid, 100);
    }

    /** @param groupOpenid 群 @param memberOpenids 成员 @return 结果 */
    public com.xuanji.qqbot.model.group.BlacklistOpResult blacklistAdd(String groupOpenid, List<String> memberOpenids) {
        return groupAdminApi.blacklistAdd(groupOpenid, memberOpenids);
    }

    /** @param groupOpenid 群 @param memberOpenids 成员 @return 结果 */
    public com.xuanji.qqbot.model.group.BlacklistOpResult blacklistDel(String groupOpenid, List<String> memberOpenids) {
        return groupAdminApi.blacklistDel(groupOpenid, memberOpenids);
    }

    /** @param groupOpenid 群 @return 禁言设置 */
    public RestrictChatSetting restrictSetting(String groupOpenid) {
        return groupAdminApi.getRestrictChatSetting(groupOpenid);
    }

    /** @param groupOpenid 群 @param cursor 游标 @param limit 条数 @return 申请页 */
    public JoinRequestPage joinRequests(String groupOpenid, String cursor, Integer limit) {
        return groupAdminApi.listJoinRequests(groupOpenid, cursor, limit);
    }

    /** @param groupOpenid 群 @return 申请迭代器 */
    public Iterable<JoinRequestPage.JoinRequest> joinRequestPages(String groupOpenid) {
        return joinRequestPages(groupOpenid, 50);
    }

    /** @param groupOpenid 群 @param limit 每页条数，官方最大 50 @return 申请迭代器 */
    public Iterable<JoinRequestPage.JoinRequest> joinRequestPages(String groupOpenid, Integer limit) {
        return groupAdminApi.joinRequestPages(groupOpenid, limit);
    }

    /** @param groupOpenid 群 @param memberOpenid 成员 @param joinRequestId 申请 id */
    public void approveJoinRequest(String groupOpenid, String memberOpenid, String joinRequestId) {
        groupAdminApi.approveJoinRequest(groupOpenid, memberOpenid, joinRequestId);
    }

    /** @param groupOpenid 群 @param memberOpenid 成员 @param joinRequestId 申请 id @param reason 拒绝原因 @param blacklist 是否拉黑 */
    public void declineJoinRequest(String groupOpenid, String memberOpenid, String joinRequestId,
                                   String reason, boolean blacklist) {
        groupAdminApi.declineJoinRequest(groupOpenid, memberOpenid, joinRequestId, reason, blacklist);
    }

    /** @return 入群自动审批策略 API */
    public JoinApprovalStrategyApi joinApproval() {
        return approvalStrategyApi;
    }

    /** @param groupOpenid 群 @param messageId 消息 */
    public void recall(String groupOpenid, String messageId) {
        messageApi.recallGroup(groupOpenid, messageId);
    }

    /** @return 群管理 API */
    public GroupAdminApi api() {
        return groupAdminApi;
    }
}
