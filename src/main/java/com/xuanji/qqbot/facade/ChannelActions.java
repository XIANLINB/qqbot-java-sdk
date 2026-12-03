package com.xuanji.qqbot.facade;

import com.fasterxml.jackson.databind.JsonNode;
import com.xuanji.qqbot.api.ChannelApi;
import com.xuanji.qqbot.event.Event;
import com.xuanji.qqbot.model.channel.ChannelModels;
import com.xuanji.qqbot.model.channel.Embed;
import com.xuanji.qqbot.model.message.MessageIdResult;
import com.xuanji.qqbot.model.message.OutgoingMessage;
import com.xuanji.qqbot.reply.ReplyRouter;

import java.util.List;
import java.util.Map;

/**
 * 频道场景门面：消息、成员、身份组、权限、公告、精华、日程、论坛、音频、私信。
 */
public final class ChannelActions {
    private final ChannelApi channelApi;
    private final ReplyRouter replyRouter;
    private final DmActions dmActions;

    /**
     * @param channelApi  频道 API
     * @param replyRouter 被动回复路由器
     */
    public ChannelActions(ChannelApi channelApi, ReplyRouter replyRouter) {
        this.channelApi = channelApi;
        this.replyRouter = replyRouter;
        this.dmActions = new DmActions(channelApi);
    }

    // ---- 频道 / 子频道 ----

    /** @return 机器人加入的频道 */
    public List<ChannelModels.Guild> myGuilds() {
        return channelApi.myGuilds();
    }

    /** @param guildId 频道 id @return 频道 */
    public ChannelModels.Guild guild(String guildId) {
        return channelApi.guild(guildId);
    }

    /** @param guildId 频道 id @return 子频道 */
    public List<ChannelModels.Channel> channels(String guildId) {
        return channelApi.channels(guildId);
    }

    /** @param channelId 子频道 id @return 子频道 */
    public ChannelModels.Channel channel(String channelId) {
        return channelApi.channel(channelId);
    }

    /** @param guildId 频道 @param name 名称 @param type 类型 @param parentId 父频道 @param position 位置 @return 子频道 */
    public ChannelModels.Channel createChannel(String guildId, String name, int type,
                                               String parentId, Integer position) {
        return channelApi.createChannel(guildId, name, type, parentId, position);
    }

    /** @param channelId 子频道 @param body 请求体 @return 子频道 */
    public ChannelModels.Channel updateChannel(String channelId, Map<String, Object> body) {
        return channelApi.updateChannel(channelId, body);
    }

    /** @param channelId 子频道 */
    public void deleteChannel(String channelId) {
        channelApi.deleteChannel(channelId);
    }

    // ---- 消息 ----

    /** @param event 频道事件 @param msg 消息体 @return 发送结果 */
    public MessageIdResult reply(Event event, OutgoingMessage msg) {
        return replyRouter.reply(event, msg);
    }

    /** @param event 频道事件 @param text 文本 @return 发送结果 */
    public MessageIdResult reply(Event event, String text) {
        return replyRouter.reply(event, OutgoingMessage.text(text));
    }

    /** @param channelId 子频道 @param content 文本 @return 发送结果 */
    public MessageIdResult sendText(String channelId, String content) {
        return sendText(channelId, content, null);
    }

    /** @param channelId 子频道 @param content 文本 @param msgId 被动消息 id @return 发送结果 */
    public MessageIdResult sendText(String channelId, String content, String msgId) {
        var sent = channelApi.sendText(channelId, content, msgId);
        return new MessageIdResult(sent == null ? null : sent.id(),
                sent == null ? null : sent.timestamp(), null);
    }

    /** @param channelId 子频道 @param markdown Markdown @return 发送结果 */
    public MessageIdResult sendMarkdown(String channelId, String markdown) {
        return sendMarkdown(channelId, markdown, null);
    }

    /** @param channelId 子频道 @param markdown Markdown @param msgId 被动消息 id @return 发送结果 */
    public MessageIdResult sendMarkdown(String channelId, String markdown, String msgId) {
        var sent = channelApi.sendMarkdown(channelId, markdown, msgId);
        return new MessageIdResult(sent == null ? null : sent.id(),
                sent == null ? null : sent.timestamp(), null);
    }

    /** @param channelId 子频道 @param imageUrl 图片 URL @return 发送结果 */
    public MessageIdResult sendImage(String channelId, String imageUrl) {
        return sendImage(channelId, imageUrl, null);
    }

    /** @param channelId 子频道 @param imageUrl 图片 URL @param msgId 被动消息 id @return 发送结果 */
    public MessageIdResult sendImage(String channelId, String imageUrl, String msgId) {
        var sent = channelApi.sendImage(channelId, imageUrl, msgId);
        return new MessageIdResult(sent == null ? null : sent.id(),
                sent == null ? null : sent.timestamp(), null);
    }

    /** @param channelId 子频道 @param ark Ark @param msgId 被动消息 id @return 消息 */
    public ChannelModels.ChannelMessage sendArk(String channelId, Object ark, String msgId) {
        return channelApi.sendArk(channelId, ark, msgId);
    }

    /** @param channelId 子频道 @param content 文本 @param referenceMessageId 被引用消息 @param msgId 被动消息 id @return 消息 */
    public ChannelModels.ChannelMessage sendReference(String channelId, String content,
                                                      String referenceMessageId, String msgId) {
        return channelApi.sendReference(channelId, content, referenceMessageId, msgId);
    }

    /** @param channelId 子频道 @param embed Embed @return 发送结果 */
    public MessageIdResult sendEmbed(String channelId, Embed embed) {
        return sendEmbed(channelId, embed, null);
    }

    /** @param channelId 子频道 @param embed Embed @param msgId 被动消息 id @return 发送结果 */
    public MessageIdResult sendEmbed(String channelId, Embed embed, String msgId) {
        var sent = channelApi.sendEmbed(channelId, embed, msgId);
        return new MessageIdResult(sent == null ? null : sent.id(),
                sent == null ? null : sent.timestamp(), null);
    }

    /** @param channelId 子频道 @param body 原始请求体 @return 消息 */
    public ChannelModels.ChannelMessage sendMessage(String channelId, Map<String, Object> body) {
        return channelApi.sendMessage(channelId, body);
    }

    /** @param channelId 子频道 @param before before @param after after @param limit limit @return 消息列表 */
    public List<ChannelModels.ChannelMessage> messages(String channelId, String before, String after, Integer limit) {
        return channelApi.messages(channelId, before, after, limit);
    }

    /** @param channelId 子频道 @param messageId 消息 id @return 消息 */
    public ChannelModels.ChannelMessage message(String channelId, String messageId) {
        return channelApi.message(channelId, messageId);
    }

    /** @param channelId 子频道 @param messageId 消息 id @param hidetip 隐藏小灰条 */
    public void recall(String channelId, String messageId, boolean hidetip) {
        channelApi.recallMessage(channelId, messageId, hidetip);
    }

    /** @param channelId 子频道 @param messageId 消息 id */
    public void recall(String channelId, String messageId) {
        channelApi.recallMessage(channelId, messageId);
    }

    // ---- 成员 / 在线人数 ----

    /** @param guildId 频道 @param after 游标 @param limit 条数 @return 成员 */
    public List<ChannelModels.Member> members(String guildId, String after, Integer limit) {
        return channelApi.members(guildId, after, limit);
    }

    /** @param guildId 频道 @param userId 用户 @return 成员 */
    public ChannelModels.Member member(String guildId, String userId) {
        return channelApi.member(guildId, userId);
    }

    /** @param guildId 频道 @param userId 用户 @param addBlacklist 是否拉黑 */
    public void removeMember(String guildId, String userId, Boolean addBlacklist) {
        channelApi.removeMember(guildId, userId, addBlacklist);
    }

    /** @param guildId 频道 @param userId 用户 @param nick 昵称 */
    public void updateMemberNick(String guildId, String userId, String nick) {
        channelApi.updateMemberNick(guildId, userId, nick);
    }

    /** @param channelId 子频道 @return 在线人数 */
    public int onlineNums(String channelId) {
        return channelApi.onlineNums(channelId);
    }

    // ---- 身份组 / 权限 ----

    /** @param guildId 频道 @return 身份组 */
    public List<ChannelModels.Role> roles(String guildId) {
        return channelApi.roles(guildId);
    }

    /** @param guildId 频道 @param body 请求体 @return 身份组 */
    public ChannelModels.Role createRole(String guildId, Map<String, Object> body) {
        return channelApi.createRole(guildId, body);
    }

    /** @param guildId 频道 @param roleId 身份组 @param body 请求体 @return 身份组 */
    public ChannelModels.Role updateRole(String guildId, String roleId, Map<String, Object> body) {
        return channelApi.updateRole(guildId, roleId, body);
    }

    /** @param guildId 频道 @param roleId 身份组 */
    public void deleteRole(String guildId, String roleId) {
        channelApi.deleteRole(guildId, roleId);
    }

    /** @param guildId 频道 @param userId 用户 @param roleId 身份组 */
    public void addMemberRole(String guildId, String userId, String roleId) {
        channelApi.addMemberRole(guildId, userId, roleId);
    }

    /** @param guildId 频道 @param userId 用户 @param roleId 身份组 */
    public void removeMemberRole(String guildId, String userId, String roleId) {
        channelApi.removeMemberRole(guildId, userId, roleId);
    }

    /** @param guildId 频道 @param userId 用户 @return 身份组 */
    public List<ChannelModels.Role> memberRoles(String guildId, String userId) {
        return channelApi.memberRoles(guildId, userId);
    }

    /** @param guildId 频道 @param roleId 身份组 @param startIndex 游标 @param limit 条数 @return 成员分页 */
    public ChannelModels.RoleMemberPage roleMembers(String guildId, String roleId, String startIndex, Integer limit) {
        return channelApi.roleMembers(guildId, roleId, startIndex, limit);
    }

    /** @param channelId 子频道 @param id 用户/身份组 @return 权限 */
    public ChannelModels.PermissionOverwrite channelPermission(String channelId, String id) {
        return channelApi.channelPermission(channelId, id);
    }

    /** @param channelId 子频道 @param id 用户/身份组 @param allow allow @param deny deny @param type 类型 */
    public void putChannelPermission(String channelId, String id, String allow, String deny, Integer type) {
        channelApi.putChannelPermission(channelId, id, allow, deny, type);
    }

    /** @param channelId 子频道 @param id 用户/身份组 */
    public void deleteChannelPermission(String channelId, String id) {
        channelApi.deleteChannelPermission(channelId, id);
    }

    // ---- 禁言 / 公告 / 精华 / 表态 / 日程 ----

    /** @param guildId 频道 @param seconds 秒 @param op 操作 */
    public void muteGuild(String guildId, long seconds, String op) {
        channelApi.muteGuild(guildId, seconds, op);
    }

    /** @param guildId 频道 @param userId 用户 @param seconds 秒 */
    public void muteMember(String guildId, String userId, long seconds) {
        channelApi.muteMember(guildId, userId, seconds);
    }

    /** @param guildId 频道 @param channelId 子频道 @param messageId 消息 */
    public void createGuildAnnounce(String guildId, String channelId, String messageId) {
        channelApi.createGuildAnnounce(guildId, channelId, messageId);
    }

    /** @param guildId 频道 @param messageId 消息 */
    public void deleteGuildAnnounce(String guildId, String messageId) {
        channelApi.deleteGuildAnnounce(guildId, messageId);
    }

    /** @param channelId 子频道 @param messageId 消息 */
    public void createChannelAnnounce(String channelId, String messageId) {
        channelApi.createChannelAnnounce(channelId, messageId);
    }

    /** @param channelId 子频道 @param messageId 消息 */
    public void deleteChannelAnnounce(String channelId, String messageId) {
        channelApi.deleteChannelAnnounce(channelId, messageId);
    }

    /** @param channelId 子频道 @param messageId 消息 */
    public void addPin(String channelId, String messageId) {
        channelApi.addPin(channelId, messageId);
    }

    /** @param channelId 子频道 @param messageId 消息 */
    public void deletePin(String channelId, String messageId) {
        channelApi.deletePin(channelId, messageId);
    }

    /** @param channelId 子频道 @return 精华消息 id */
    public List<String> pins(String channelId) {
        return channelApi.pins(channelId);
    }

    /** @param channelId 子频道 @param messageId 消息 @param type 类型 @param id id */
    public void addReaction(String channelId, String messageId, int type, String id) {
        channelApi.addReaction(channelId, messageId, type, id);
    }

    /** @param channelId 子频道 @param messageId 消息 @param type 类型 @param id id */
    public void deleteReaction(String channelId, String messageId, int type, String id) {
        channelApi.deleteReaction(channelId, messageId, type, id);
    }

    /** @param channelId 子频道 @param messageId 消息 @param type 类型 @param id id @param limit limit @return 用户 */
    public List<ChannelModels.User> reactionUsers(String channelId, String messageId, int type, String id,
                                                  Integer limit) {
        return channelApi.reactionUsers(channelId, messageId, type, id, limit);
    }

    /** @param guildId 频道 @param since 起始 @return 日程 */
    public List<ChannelModels.Schedule> schedules(String guildId, Long since) {
        return channelApi.schedules(guildId, since);
    }

    /** @param guildId 频道 @param scheduleId 日程 @return 日程 */
    public ChannelModels.Schedule schedule(String guildId, String scheduleId) {
        return channelApi.schedule(guildId, scheduleId);
    }

    /** @param guildId 频道 @param body 请求体 @return 日程 */
    public ChannelModels.Schedule createSchedule(String guildId, Map<String, Object> body) {
        return channelApi.createSchedule(guildId, body);
    }

    /** @param guildId 频道 @param scheduleId 日程 @param body 请求体 @return 日程 */
    public ChannelModels.Schedule updateSchedule(String guildId, String scheduleId, Map<String, Object> body) {
        return channelApi.updateSchedule(guildId, scheduleId, body);
    }

    /** @param guildId 频道 @param scheduleId 日程 */
    public void deleteSchedule(String guildId, String scheduleId) {
        channelApi.deleteSchedule(guildId, scheduleId);
    }

    // ---- 论坛 / 音频 / API 权限 ----

    /** @param channelId 子频道 @return 帖子列表 */
    public JsonNode threads(String channelId) {
        return channelApi.threads(channelId);
    }

    /** @param channelId 子频道 @param threadId 帖子 @return 帖子 */
    public JsonNode thread(String channelId, String threadId) {
        return channelApi.thread(channelId, threadId);
    }

    /** @param channelId 子频道 @param body 请求体 @return 帖子 */
    public JsonNode createThread(String channelId, Map<String, Object> body) {
        return channelApi.createThread(channelId, body);
    }

    /** @param channelId 子频道 @param title 标题 @param content 正文 @return 任务 */
    public ChannelApi.ForumTask createForumThread(String channelId, String title, String content) {
        return channelApi.createForumThread(channelId, title, content);
    }

    /** @param channelId 子频道 @param threadId 帖子 @param body 请求体 @return 帖子 */
    public JsonNode updateThread(String channelId, String threadId, Map<String, Object> body) {
        return channelApi.updateThread(channelId, threadId, body);
    }

    /** @param channelId 子频道 @param threadId 帖子 */
    public void deleteThread(String channelId, String threadId) {
        channelApi.deleteThread(channelId, threadId);
    }

    /** @param channelId 子频道 */
    public void joinAudio(String channelId) {
        channelApi.joinAudio(channelId);
    }

    /** @param channelId 子频道 */
    public void leaveAudio(String channelId) {
        channelApi.leaveAudio(channelId);
    }

    /** @param guildId 频道 @return 权限 */
    public JsonNode apiPermissions(String guildId) {
        return channelApi.apiPermissions(guildId);
    }

    /** @param guildId 频道 @param body 请求体 @return 结果 */
    public JsonNode demandApiPermission(String guildId, Map<String, Object> body) {
        return channelApi.demandApiPermission(guildId, body);
    }

    /** @return 私信门面 */
    public DmActions dm() {
        return dmActions;
    }

    /** @return 频道 API */
    public ChannelApi api() {
        return channelApi;
    }
}
