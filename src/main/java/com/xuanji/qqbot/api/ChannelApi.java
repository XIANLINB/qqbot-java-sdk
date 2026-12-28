package com.xuanji.qqbot.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.xuanji.qqbot.http.ApiCall;
import com.xuanji.qqbot.json.Json;
import com.xuanji.qqbot.model.channel.ChannelModels;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 频道域 API（api-v2 channel 体系：频道 / 子频道 / 消息 / 成员 / 身份组 / 权限 / 公告 / 精华 / 日程 / 表态 / 私信 / 论坛 / 音频）。
 * <p>
 * 与群聊/单聊的关键差异：
 * <ul>
 *   <li>频道用 <b>guild_id / channel_id</b>，成员用<b>数字 user_id</b>（不是 openid）</li>
 *   <li>发消息受「主动消息配额」与「子频道限频」约束，不做 openid 隔离</li>
 *   <li>事件走 <code>AT_MESSAGE_CREATE</code> / <code>MESSAGE_CREATE</code> 等频道事件（订阅 PUBLIC_GUILD_MESSAGES）</li>
 * </ul>
 * 请求体复杂的接口（身份组、日程、论坛）接受 {@code Map<String,Object>}，字段名与官方一致，
 * 避免为每个可选字段造一个模型；返回体用 {@link ChannelModels} 里的强类型。
 */
public final class ChannelApi {
    private final ApiCall api;

    /**
     * @param api 鉴权调用器
     */
    public ChannelApi(ApiCall api) {
        this.api = api;
    }

    // ==================== 频道（guild）====================

    /**
     * 获取机器人加入的频道列表。
     *
     * @return 频道列表
     */
    public List<ChannelModels.Guild> myGuilds() {
        return myGuilds(null, null, null);
    }

    /**
     * 分页获取机器人加入的频道列表。
     *
     * @param before 上一页边界，可 null
     * @param after  下一页边界，可 null
     * @param limit  单页数量，官方默认/最大均为 100，可 null
     * @return 频道列表
     */
    public List<ChannelModels.Guild> myGuilds(String before, String after, Integer limit) {
        StringBuilder q = new StringBuilder();
        appendQuery(q, "before", before);
        appendQuery(q, "after", after);
        appendQuery(q, "limit", limit);
        String path = "/users/@me/guilds";
        return list(q.isEmpty() ? path : path + "?" + q, ChannelModels.Guild.class);
    }

    /**
     * 获取频道详情。
     *
     * @param guildId 频道 ID
     * @return 频道
     */
    public ChannelModels.Guild guild(String guildId) {
        return api.get("/guilds/" + enc(guildId), ChannelModels.Guild.class);
    }

    // ==================== 子频道 ====================

    /**
     * 获取子频道列表。
     *
     * @param guildId 频道 ID
     * @return 子频道列表
     */
    public List<ChannelModels.Channel> channels(String guildId) {
        return list("/guilds/" + enc(guildId) + "/channels", ChannelModels.Channel.class);
    }

    /**
     * 获取子频道详情。
     *
     * @param channelId 子频道 ID
     * @return 子频道
     */
    public ChannelModels.Channel channel(String channelId) {
        return api.get("/channels/" + enc(channelId), ChannelModels.Channel.class);
    }

    /**
     * 创建子频道。
     *
     * @param guildId  频道 ID
     * @param name     名称
     * @param type     类型：0 文字 / 2 语音 / 4 分组 / 10005 直播 / 10006 应用 / 10007 论坛
     * @param parentId 父分组 ID，可 null
     * @param position 排序，可 null
     * @return 新建的子频道
     */
    public ChannelModels.Channel createChannel(String guildId, String name, int type,
                                               String parentId, Integer position) {
        Map<String, Object> body = map("name", name, "type", type,
                "parent_id", parentId, "position", position);
        return createChannel(guildId, body);
    }

    /**
     * 创建子频道（完整请求体，支持 sub_type/private_type/private_user_ids 等官方字段）。
     *
     * @param guildId 频道 ID
     * @param body    请求体
     * @return 新建的子频道
     */
    public ChannelModels.Channel createChannel(String guildId, Map<String, Object> body) {
        return api.post("/guilds/" + enc(guildId) + "/channels", body, ChannelModels.Channel.class);
    }

    /**
     * 修改子频道（字段见官方）。
     *
     * @param channelId 子频道 ID
     * @param body      请求体
     * @return 修改后的子频道
     */
    public ChannelModels.Channel updateChannel(String channelId, Map<String, Object> body) {
        return api.patch("/channels/" + enc(channelId), body, ChannelModels.Channel.class);
    }

    /**
     * 删除子频道。
     *
     * @param channelId 子频道 ID
     */
    public void deleteChannel(String channelId) {
        api.delete("/channels/" + enc(channelId), Void.class);
    }

    // ==================== 子频道消息 ====================

    /**
     * 发送子频道消息（文本，可携带 msg_id 做被动回复）。
     *
     * @param channelId 子频道 ID
     * @param content   文本
     * @param msgId     被动回复的原消息 ID，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendText(String channelId, String content, String msgId) {
        return sendMessage(channelId, map("content", content, "msg_id", msgId));
    }

    /**
     * 发送子频道文本，以事件信封 id 作为被动回复依据。
     *
     * @param channelId 子频道 ID
     * @param content   文本
     * @param eventId   事件信封 id
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendTextByEvent(String channelId, String content, String eventId) {
        return sendMessage(channelId, map("content", content, "event_id", eventId));
    }

    /**
     * 强类型入口：发送子频道文本。
     *
     * @param channelId 子频道 ID
     * @param content   文本
     * @param msgId     被动消息 ID，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendText(com.xuanji.qqbot.model.id.ChannelId channelId,
                                                  String content, String msgId) {
        return sendText(Objects.requireNonNull(channelId, "channelId").value(), content, msgId);
    }

    /**
     * 发送子频道 Markdown 消息。
     * <p>
     * 频道消息没有 {@code msg_type}，改用 {@code markdown} 字段下发。
     *
     * @param channelId 子频道 ID
     * @param markdown  Markdown 正文
     * @param msgId     被动回复的原消息 ID，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendMarkdown(String channelId, String markdown, String msgId) {
        return sendMessage(channelId, map("markdown", markdownPayload(markdown), "msg_id", msgId));
    }

    /**
     * 发送子频道 Markdown，以事件信封 id 作为被动回复依据。
     *
     * @param channelId 子频道 ID
     * @param markdown  Markdown 正文
     * @param eventId   事件信封 id
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendMarkdownByEvent(String channelId, String markdown, String eventId) {
        return sendMessage(channelId, map("markdown", markdownPayload(markdown), "event_id", eventId));
    }

    /**
     * 发送子频道图片消息（{@code image} 字段传公网图片 URL，平台负责转存）。
     * <p>
     * 频道消息接口<b>没有</b> {@code msg_type} 字段，类型由用了哪个字段决定
     * （{@code content} / {@code markdown} / {@code embed} / {@code ark} / {@code image}）。
     *
     * @param channelId 子频道 ID
     * @param imageUrl  公网可访问的图片地址
     * @param msgId     被动回复的原消息 ID，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendImage(String channelId, String imageUrl, String msgId) {
        return sendMessage(channelId, map("image", imageUrl, "msg_id", msgId));
    }

    /**
     * 发送子频道图片，以事件信封 id 作为被动回复依据。
     *
     * @param channelId 子频道 ID
     * @param imageUrl  公网图片地址
     * @param eventId   事件信封 id
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendImageByEvent(String channelId, String imageUrl, String eventId) {
        return sendMessage(channelId, map("image", imageUrl, "event_id", eventId));
    }

    /**
     * 发送频道 Ark 消息（原始 Ark 对象）。
     *
     * @param channelId 子频道
     * @param ark       Ark
     * @param msgId     被动消息 id，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendArk(String channelId, Object ark, String msgId) {
        return sendMessage(channelId, map("ark", ark, "msg_id", msgId));
    }

    /**
     * 发送频道 Ark，以事件信封 id 作为被动回复依据。
     *
     * @param channelId 子频道
     * @param ark       Ark
     * @param eventId   事件信封 id
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendArkByEvent(String channelId, Object ark, String eventId) {
        return sendMessage(channelId, map("ark", ark, "event_id", eventId));
    }

    /**
     * 发送频道引用消息。
     *
     * @param channelId          子频道
     * @param content            文本
     * @param referenceMessageId 被引用消息 id
     * @param msgId              被动消息 id，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendReference(String channelId, String content,
                                                      String referenceMessageId, String msgId) {
        return sendMessage(channelId, map("content", content,
                "message_reference", Map.of("message_id", referenceMessageId), "msg_id", msgId));
    }

    /**
     * 发送频道引用消息，以事件信封 id 作为被动回复依据。
     *
     * @param channelId          子频道
     * @param content            文本
     * @param referenceMessageId 被引用消息 id
     * @param eventId            事件信封 id
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendReferenceByEvent(String channelId, String content,
                                                             String referenceMessageId, String eventId) {
        return sendMessage(channelId, map("content", content,
                "message_reference", Map.of("message_id", referenceMessageId), "event_id", eventId));
    }

    /**
     * 发送频道私信图片消息。
     *
     * @param dmGuildId 私信会话 guild_id
     * @param imageUrl  公网可访问的图片地址
     * @param msgId     被动回复的原消息 ID，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendDmImage(String dmGuildId, String imageUrl, String msgId) {
        return sendDmMessage(dmGuildId, map("image", imageUrl, "msg_id", msgId));
    }

    /**
     * 发送频道私信图片，以事件信封 id 作为被动回复依据。
     *
     * @param dmGuildId 私信会话 guild_id
     * @param imageUrl  图片 URL
     * @param eventId   事件信封 id
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendDmImageByEvent(String dmGuildId, String imageUrl, String eventId) {
        return sendDmMessage(dmGuildId, map("image", imageUrl, "event_id", eventId));
    }

    /**
     * 发送子频道 Embed 消息（频道与频道私信专有，单聊/群聊不支持）。
     *
     * @param channelId 子频道 ID
     * @param embed     Embed 内容，见 {@link com.xuanji.qqbot.model.channel.Embed}
     * @param msgId     被动回复的原消息 ID，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendEmbed(String channelId,
                                                  com.xuanji.qqbot.model.channel.Embed embed, String msgId) {
        return sendMessage(channelId, map("embed", embed, "msg_id", msgId));
    }

    /**
     * 发送频道 Embed，以事件信封 id 作为被动回复依据。
     *
     * @param channelId 子频道
     * @param embed     Embed
     * @param eventId   事件信封 id
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendEmbedByEvent(String channelId,
                                                         com.xuanji.qqbot.model.channel.Embed embed,
                                                         String eventId) {
        return sendMessage(channelId, map("embed", embed, "event_id", eventId));
    }

    /**
     * 发送频道私信 Embed 消息。
     *
     * @param dmGuildId 私信会话 guild_id
     * @param embed     Embed 内容
     * @param msgId     被动回复的原消息 ID，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendDmEmbed(String dmGuildId,
                                                    com.xuanji.qqbot.model.channel.Embed embed, String msgId) {
        return sendDmMessage(dmGuildId, map("embed", embed, "msg_id", msgId));
    }

    /**
     * 发送频道私信 Embed，以事件信封 id 作为被动回复依据。
     *
     * @param dmGuildId 私信会话 guild_id
     * @param embed     Embed
     * @param eventId   事件信封 id
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendDmEmbedByEvent(String dmGuildId,
                                                           com.xuanji.qqbot.model.channel.Embed embed,
                                                           String eventId) {
        return sendDmMessage(dmGuildId, map("embed", embed, "event_id", eventId));
    }

    /**
     * 发送子频道消息（完整请求体，支持 embed/ark/message_reference/image 等）。
     *
     * @param channelId 子频道 ID
     * @param body      请求体
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendMessage(String channelId, Map<String, Object> body) {
        return api.post("/channels/" + enc(channelId) + "/messages", body, ChannelModels.ChannelMessage.class);
    }

    /**
     * 拉取子频道消息。
     *
     * @param channelId 子频道 ID
     * @param before    起始 msg_id（向前拉），可 null
     * @param after     结束 msg_id（向后拉），可 null
     * @param limit     条数，可 null（默认 20，最大 100）
     * @return 消息列表
     */
    public List<ChannelModels.ChannelMessage> messages(String channelId, String before, String after, Integer limit) {
        StringBuilder p = new StringBuilder("/channels/").append(enc(channelId)).append("/messages");
        StringBuilder q = new StringBuilder();
        appendQuery(q, "before", before);
        appendQuery(q, "after", after);
        appendQuery(q, "limit", limit);
        return list(q.isEmpty() ? p.toString() : p + "?" + q, ChannelModels.ChannelMessage.class);
    }

    /**
     * 获取单条消息。
     *
     * @param channelId 子频道 ID
     * @param messageId 消息 ID
     * @return 消息
     */
    public ChannelModels.ChannelMessage message(String channelId, String messageId) {
        return api.get("/channels/" + enc(channelId) + "/messages/" + enc(messageId),
                ChannelModels.ChannelMessage.class);
    }

    /**
     * 撤回子频道消息。
     *
     * @param channelId 子频道 ID
     * @param messageId 消息 ID
     */
    public void recallMessage(String channelId, String messageId) {
        recallMessage(channelId, messageId, false);
    }

    /**
     * 撤回子频道消息，可选择隐藏撤回提示。
     *
     * @param channelId 子频道 ID
     * @param messageId 消息 ID
     * @param hidetip   是否隐藏小灰条
     */
    public void recallMessage(String channelId, String messageId, boolean hidetip) {
        api.delete("/channels/" + enc(channelId) + "/messages/" + enc(messageId)
                + "?hidetip=" + hidetip, Void.class);
    }

    // ==================== 成员 ====================

    /**
     * 获取频道成员列表。
     *
     * @param guildId 频道 ID
     * @param after   上一页最后一个 user_id，可 null
     * @param limit   条数，可 null
     * @return 成员列表
     */
    public List<ChannelModels.Member> members(String guildId, String after, Integer limit) {
        StringBuilder q = new StringBuilder();
        appendQuery(q, "after", after);
        appendQuery(q, "limit", limit);
        String path = "/guilds/" + enc(guildId) + "/members";
        return list(q.isEmpty() ? path : path + "?" + q, ChannelModels.Member.class);
    }

    /**
     * 获取音视频/直播子频道在线成员数。
     *
     * @param channelId 子频道 ID
     * @return 在线人数
     */
    public int onlineNums(String channelId) {
        ChannelModels.OnlineNums nums = api.get(
                "/channels/" + enc(channelId) + "/online_nums", ChannelModels.OnlineNums.class);
        return nums == null || nums.onlineNums() == null ? 0 : nums.onlineNums();
    }

    /**
     * 获取单个成员。
     *
     * @param guildId 频道 ID
     * @param userId  user_id
     * @return 成员
     */
    public ChannelModels.Member member(String guildId, String userId) {
        return api.get("/guilds/" + enc(guildId) + "/members/" + enc(userId), ChannelModels.Member.class);
    }

    /**
     * 移除成员。
     *
     * @param guildId      频道 ID
     * @param userId       user_id
     * @param addBlacklist 是否同时加入黑名单，可 null
     */
    public void removeMember(String guildId, String userId, Boolean addBlacklist) {
        removeMember(guildId, userId, addBlacklist, null);
    }

    /**
     * 删除频道成员。
     *
     * @param guildId              频道 ID
     * @param userId               用户 ID
     * @param addBlacklist         是否同时加入频道黑名单
     * @param deleteHistoryMsgDays 撤回该成员消息的时间范围，仅支持 3/7/15/30；-1 全部；0/null 不撤回
     */
    public void removeMember(String guildId, String userId, Boolean addBlacklist,
                             Integer deleteHistoryMsgDays) {
        String path = "/guilds/" + enc(guildId) + "/members/" + enc(userId);
        Object body = null;
        if (addBlacklist != null || deleteHistoryMsgDays != null) {
            Map<String, Object> m = new LinkedHashMap<>();
            if (addBlacklist != null) {
                m.put("add_blacklist", addBlacklist);
            }
            if (deleteHistoryMsgDays != null) {
                m.put("delete_history_msg_days", deleteHistoryMsgDays);
            }
            body = m;
        }
        api.exchange("DELETE", path, body, Void.class);
    }

    /**
     * 修改成员昵称。
     *
     * @param guildId 频道 ID
     * @param userId  user_id
     * @param nick    新昵称
     */
    public void updateMemberNick(String guildId, String userId, String nick) {
        api.patch("/guilds/" + enc(guildId) + "/members/" + enc(userId), map("nick", nick), Void.class);
    }

    // ==================== 身份组 ====================

    /**
     * 获取身份组列表。
     * <p>
     * 平台返回 {@code {"guild_id":..,"roles":[...],"role_num_limit":"100"}}，需要剥一层。
     *
     * @param guildId 频道 ID
     * @return 身份组列表
     */
    public List<ChannelModels.Role> roles(String guildId) {
        return list("/guilds/" + enc(guildId) + "/roles", ChannelModels.Role.class);
    }

    /**
     * 创建身份组。
     *
     * @param guildId 频道 ID
     * @param body    请求体（name/color/hoist/permissions…）
     * @return 新建身份组
     */
    public ChannelModels.Role createRole(String guildId, Map<String, Object> body) {
        JsonNode node = api.post("/guilds/" + enc(guildId) + "/roles", body, JsonNode.class);
        return parseRole(node, null);
    }

    /**
     * 修改身份组。
     *
     * @param guildId 频道 ID
     * @param roleId  身份组 ID
     * @param body    请求体
     * @return 修改后的身份组
     */
    public ChannelModels.Role updateRole(String guildId, String roleId, Map<String, Object> body) {
        JsonNode node = api.patch("/guilds/" + enc(guildId) + "/roles/" + enc(roleId), body, JsonNode.class);
        return parseRole(node, roleId);
    }

    /**
     * 删除身份组。
     *
     * @param guildId 频道 ID
     * @param roleId  身份组 ID
     */
    public void deleteRole(String guildId, String roleId) {
        api.delete("/guilds/" + enc(guildId) + "/roles/" + enc(roleId), Void.class);
    }

    /**
     * 给成员添加身份组。
     *
     * @param guildId 频道 ID
     * @param userId  user_id
     * @param roleId  身份组 ID
     */
    public void addMemberRole(String guildId, String userId, String roleId) {
        api.put("/guilds/" + enc(guildId) + "/members/" + enc(userId) + "/roles/" + enc(roleId),
                null, Void.class);
    }

    /**
     * 添加身份组成员；身份组 5（子频道管理员）需要指定 channelId。
     *
     * @param guildId   频道 ID
     * @param userId    用户 ID
     * @param roleId    身份组 ID
     * @param channelId 子频道 ID；可为 null
     */
    public void addMemberRole(String guildId, String userId, String roleId, String channelId) {
        Object body = channelId == null || channelId.isBlank()
                ? null : Map.of("channel", Map.of("id", channelId));
        api.put("/guilds/" + enc(guildId) + "/members/" + enc(userId) + "/roles/" + enc(roleId),
                body, Void.class);
    }

    /**
     * 移除成员身份组。
     *
     * @param guildId 频道 ID
     * @param userId  user_id
     * @param roleId  身份组 ID
     */
    public void removeMemberRole(String guildId, String userId, String roleId) {
        api.delete("/guilds/" + enc(guildId) + "/members/" + enc(userId) + "/roles/" + enc(roleId), Void.class);
    }

    /**
     * 移除身份组成员；身份组 5（子频道管理员）需要指定 channelId。
     *
     * @param guildId   频道 ID
     * @param userId    用户 ID
     * @param roleId    身份组 ID
     * @param channelId 子频道 ID；可为 null
     */
    public void removeMemberRole(String guildId, String userId, String roleId, String channelId) {
        String path = "/guilds/" + enc(guildId) + "/members/" + enc(userId) + "/roles/" + enc(roleId);
        Object body = channelId == null || channelId.isBlank()
                ? null : Map.of("channel", Map.of("id", channelId));
        api.exchange("DELETE", path, body, Void.class);
    }

    /**
     * 获取成员身上的身份组。
     *
     * @param guildId 频道 ID
     * @param userId  user_id
     * @return 身份组列表
     */
    @Deprecated
    public List<ChannelModels.Role> memberRoles(String guildId, String userId) {
        return list("/guilds/" + enc(guildId) + "/members/" + enc(userId) + "/roles",
                ChannelModels.Role.class);
    }

    /**
     * 获取身份组下成员（官方仅私域机器人可用）。
     *
     * @param guildId    频道 ID
     * @param roleId     身份组 ID
     * @param startIndex 游标，首次 null/0
     * @param limit      1~400，可 null
     * @return 成员分页
     */
    public ChannelModels.RoleMemberPage roleMembers(String guildId, String roleId,
                                                    String startIndex, Integer limit) {
        StringBuilder q = new StringBuilder();
        appendQuery(q, "start_index", startIndex);
        appendQuery(q, "limit", limit);
        String path = "/guilds/" + enc(guildId) + "/roles/" + enc(roleId) + "/members";
        return api.get(q.isEmpty() ? path : path + "?" + q, ChannelModels.RoleMemberPage.class);
    }

    // ==================== 子频道权限 ====================

    /**
     * 获取指定成员/身份组在子频道上的权限。
     *
     * @param channelId 子频道 ID
     * @param id        user_id 或 role_id
     * @return 权限覆盖
     */
    /**
     * @deprecated 语义有歧义；成员用 {@link #userPermission(String, String)}，身份组用
     * {@link #rolePermission(String, String)}。
     */
    @Deprecated
    public ChannelModels.PermissionOverwrite channelPermission(String channelId, String id) {
        ChannelModels.ChannelPermissions p = userPermission(channelId, id);
        return new ChannelModels.PermissionOverwrite(id, channelId, 0,
                p == null ? null : p.permissions(), null);
    }

    /**
     * 获取子频道用户权限。
     *
     * @param channelId 子频道 ID
     * @param userId    用户 ID
     * @return 权限
     */
    public ChannelModels.ChannelPermissions userPermission(String channelId, String userId) {
        return api.get("/channels/" + enc(channelId) + "/members/" + enc(userId) + "/permissions",
                ChannelModels.ChannelPermissions.class);
    }

    /**
     * 获取子频道身份组权限。
     *
     * @param channelId 子频道 ID
     * @param roleId    身份组 ID
     * @return 权限
     */
    public ChannelModels.ChannelPermissions rolePermission(String channelId, String roleId) {
        return api.get("/channels/" + enc(channelId) + "/roles/" + enc(roleId) + "/permissions",
                ChannelModels.ChannelPermissions.class);
    }

    /**
     * 修改指定成员/身份组的子频道权限。
     *
     * @param channelId 子频道 ID
     * @param id        user_id 或 role_id
     * @param allow     允许的权限位（字符串），可 null
     * @param deny      拒绝的权限位（字符串），可 null
     * @param type      0=成员 1=身份组，可 null
     */
    /**
     * @deprecated 用 {@link #putUserPermission} 或 {@link #putRolePermission}。
     */
    @Deprecated
    public void putChannelPermission(String channelId, String id, String allow, String deny, Integer type) {
        if (Integer.valueOf(1).equals(type)) {
            putRolePermission(channelId, id, allow, deny);
        } else {
            putUserPermission(channelId, id, allow, deny);
        }
    }

    /**
     * 修改子频道用户权限。
     *
     * @param channelId 子频道 ID
     * @param userId    用户 ID
     * @param add       增加的权限位
     * @param remove    删除的权限位
     */
    public void putUserPermission(String channelId, String userId, String add, String remove) {
        api.put("/channels/" + enc(channelId) + "/members/" + enc(userId) + "/permissions",
                map("add", add, "remove", remove), Void.class);
    }

    /**
     * 修改子频道身份组权限。
     *
     * @param channelId 子频道 ID
     * @param roleId    身份组 ID
     * @param add       增加的权限位
     * @param remove    删除的权限位
     */
    public void putRolePermission(String channelId, String roleId, String add, String remove) {
        api.put("/channels/" + enc(channelId) + "/roles/" + enc(roleId) + "/permissions",
                map("add", add, "remove", remove), Void.class);
    }

    /**
     * 删除子频道权限覆盖。
     *
     * @param channelId 子频道 ID
     * @param id        user_id 或 role_id
     */
    /**
     * @deprecated 官方现行频道文档不提供删除子频道权限接口；请用
     * {@link #putUserPermission} / {@link #putRolePermission} 显式调整权限位。
     */
    @Deprecated
    public void deleteChannelPermission(String channelId, String id) {
        throw new UnsupportedOperationException(
                "官方现行频道文档不提供删除子频道权限接口；请用 putUserPermission/putRolePermission 显式调整权限位");
    }



    // ==================== 禁言 ====================

    /**
     * 频道全员禁言。
     *
     * @param guildId 频道 ID
     * @param seconds 持续秒数（0 表示解除）
     */
    public void muteGuild(String guildId, long seconds) {
        api.patch("/guilds/" + enc(guildId) + "/mute",
                map("mute_seconds", String.valueOf(seconds)), Void.class);
    }

    /**
     * 兼容旧签名。官方现行请求体没有 {@code op} 字段，参数不再发送。
     *
     * @param guildId 频道 ID
     * @param seconds 持续秒数（0 表示解除）
     * @param op      仅兼容保留
     * @deprecated 用 {@link #muteGuild(String, long)}
     */
    @Deprecated
    public void muteGuild(String guildId, long seconds, String op) {
        muteGuild(guildId, seconds);
    }

    /**
     * 按绝对到期时间禁言全员。
     *
     * @param guildId          频道 ID
     * @param muteEndTimestamp 到期 Unix 秒
     */
    public void muteGuildUntil(String guildId, long muteEndTimestamp) {
        api.patch("/guilds/" + enc(guildId) + "/mute",
                map("mute_end_timestamp", String.valueOf(muteEndTimestamp)), Void.class);
    }

    /**
     * 成员禁言。
     *
     * @param guildId 频道 ID
     * @param userId  user_id
     * @param seconds 持续秒数（0 表示解除）
     */
    public void muteMember(String guildId, String userId, long seconds) {
        api.patch("/guilds/" + enc(guildId) + "/members/" + enc(userId) + "/mute",
                map("mute_seconds", String.valueOf(seconds)), Void.class);
    }

    /**
     * 按绝对到期时间禁言成员。
     *
     * @param guildId          频道 ID
     * @param userId           用户 ID
     * @param muteEndTimestamp 到期 Unix 秒
     */
    public void muteMemberUntil(String guildId, String userId, long muteEndTimestamp) {
        api.patch("/guilds/" + enc(guildId) + "/members/" + enc(userId) + "/mute",
                map("mute_end_timestamp", String.valueOf(muteEndTimestamp)), Void.class);
    }

    /**
     * 批量禁言成员；传 0 秒表示批量解除。
     *
     * @param guildId 频道 ID
     * @param userIds 用户 ID 列表
     * @param seconds 禁言秒数；0=解除
     * @return 官方返回的成功成员 user_id 列表
     */
    public List<String> batchMuteMembers(String guildId, List<String> userIds, long seconds) {
        Objects.requireNonNull(userIds, "userIds");
        if (userIds.isEmpty()) {
            throw new IllegalArgumentException("userIds 不能为空");
        }
        JsonNode node = api.patch("/guilds/" + enc(guildId) + "/mute",
                map("mute_seconds", String.valueOf(seconds), "user_ids", userIds), JsonNode.class);
        return com.xuanji.qqbot.json.Jsons.listOf(node, String.class, "user_ids");
    }

    /**
     * 获取机器人当前频道的消息频率设置。
     *
     * @param guildId 频道 ID
     * @return 设置
     */
    public ChannelModels.MessageSetting messageSetting(String guildId) {
        return api.get("/guilds/" + enc(guildId) + "/message/setting",
                ChannelModels.MessageSetting.class);
    }

    // ==================== 公告与精华 ====================

    /**
     * 创建频道全局公告（在指定子频道置顶一条消息）。
     *
     * @param guildId   频道 ID
     * @param channelId 子频道 ID
     * @param messageId 消息 ID
     * @deprecated 官方当前标注频道公告创建接口已下线；保留兼容，仅到 2.0.0 再移除。
     */
    @Deprecated
    public void createGuildAnnounce(String guildId, String channelId, String messageId) {
        api.post("/guilds/" + enc(guildId) + "/announces",
                map("channel_id", channelId, "message_id", messageId), Void.class);
    }

    /**
     * 删除频道全局公告。
     *
     * @param guildId   频道 ID
     * @param messageId 消息 ID
     * @deprecated 官方当前标注频道公告删除接口已下线；保留兼容，仅到 2.0.0 再移除。
     */
    @Deprecated
    public void deleteGuildAnnounce(String guildId, String messageId) {
        api.delete("/guilds/" + enc(guildId) + "/announces/" + enc(messageId), Void.class);
    }

    /**
     * 创建子频道公告。
     *
     * @param channelId 子频道 ID
     * @param messageId 消息 ID
     */
    /**
     * @deprecated 官方标注子频道公告接口自 2022-03-15 起废弃，建议改用精华消息。
     */
    @Deprecated
    public void createChannelAnnounce(String channelId, String messageId) {
        api.post("/channels/" + enc(channelId) + "/announces",
                map("message_id", messageId), Void.class);
    }

    /**
     * 删除子频道公告。
     *
     * @param channelId 子频道 ID
     * @param messageId 消息 ID
     */
    /**
     * @deprecated 官方标注子频道公告接口自 2022-03-15 起废弃，建议改用精华消息。
     */
    @Deprecated
    public void deleteChannelAnnounce(String channelId, String messageId) {
        api.delete("/channels/" + enc(channelId) + "/announces/" + enc(messageId), Void.class);
    }

    /**
     * 添加精华消息。
     *
     * @param channelId 子频道 ID
     * @param messageId 消息 ID
     */
    public void addPin(String channelId, String messageId) {
        api.put("/channels/" + enc(channelId) + "/pins/" + enc(messageId), null, Void.class);
    }

    /**
     * 移除精华消息。
     *
     * @param channelId 子频道 ID
     * @param messageId 消息 ID
     */
    public void deletePin(String channelId, String messageId) {
        api.delete("/channels/" + enc(channelId) + "/pins/" + enc(messageId), Void.class);
    }

    /**
     * 获取精华消息的 message_id 列表。
     * <p>
     * 平台返回的是 {@code {"guild_id":..,"channel_id":..,"message_ids":["..."]}}，
     * 只有 id 没有消息体；要内容再逐条 {@link #message(String, String)}。
     *
     * @param channelId 子频道 ID
     * @return message_id 列表
     */
    public List<String> pins(String channelId) {
        JsonNode node = api.get("/channels/" + enc(channelId) + "/pins", JsonNode.class);
        return com.xuanji.qqbot.json.Jsons.listOf(node, String.class, "message_ids");
    }

    // ==================== 表情表态 ====================

    /**
     * 添加表态。
     *
     * @param channelId 子频道 ID
     * @param messageId 消息 ID
     * @param type      1=系统表情（id 为 emoji id），2=emoji 表情
     * @param id        表情 ID
     */
    public void addReaction(String channelId, String messageId, int type, String id) {
        api.put("/channels/" + enc(channelId) + "/messages/" + enc(messageId)
                + "/reactions/" + type + "/" + enc(id), null, Void.class);
    }

    /**
     * 删除表态。
     *
     * @param channelId 子频道 ID
     * @param messageId 消息 ID
     * @param type      表情类型
     * @param id        表情 ID
     */
    public void deleteReaction(String channelId, String messageId, int type, String id) {
        api.delete("/channels/" + enc(channelId) + "/messages/" + enc(messageId)
                + "/reactions/" + type + "/" + enc(id), Void.class);
    }

    /**
     * 拉取表态用户列表。
     *
     * @param channelId 子频道 ID
     * @param messageId 消息 ID
     * @param type      表情类型
     * @param id        表情 ID
     * @param limit     条数，可 null
     * @return 用户列表
     */
    public List<ChannelModels.User> reactionUsers(String channelId, String messageId, int type, String id,
                                                   Integer limit) {
        ChannelModels.ReactionUsersPage page = reactionUsersPage(
                channelId, messageId, type, id, null, limit);
        return page == null || page.users() == null ? List.of() : page.users();
    }

    /**
     * 拉取表态用户分页（含 cookie/is_end）。
     *
     * @param channelId 子频道 ID
     * @param messageId 消息 ID
     * @param type      表情类型
     * @param id        表情 ID
     * @param cookie    分页游标，首页为 null
     * @param limit     条数，可 null
     * @return 分页结果
     */
    public ChannelModels.ReactionUsersPage reactionUsersPage(String channelId, String messageId,
                                                             int type, String id,
                                                             String cookie, Integer limit) {
        StringBuilder q = new StringBuilder();
        appendQuery(q, "cookie", cookie);
        appendQuery(q, "limit", limit);
        String path = "/channels/" + enc(channelId) + "/messages/" + enc(messageId)
                + "/reactions/" + type + "/" + enc(id);
        JsonNode node = api.get(q.isEmpty() ? path : path + "?" + q, JsonNode.class);
        if (node != null && node.isArray()) {
            List<ChannelModels.User> users = com.xuanji.qqbot.json.Jsons.listOf(
                    node, ChannelModels.User.class);
            return new ChannelModels.ReactionUsersPage(users, null, true);
        }
        return node == null ? null
                : Json.mapper().convertValue(node, ChannelModels.ReactionUsersPage.class);
    }

    // ==================== 日程 ====================

    /**
     * 获取日程子频道当天的日程列表。
     *
     * @param channelId 日程子频道 ID（官方路径参数是 channel_id，不是 guild_id）
     * @param since     起始时间戳（毫秒），可 null
     * @return 日程列表
     */
    @Deprecated
    public List<ChannelModels.Schedule> schedules(String channelId, Long since) {
        StringBuilder q = new StringBuilder();
        appendQuery(q, "since", since);
        String path = "/channels/" + enc(channelId) + "/schedules";
        return list(q.isEmpty() ? path : path + "?" + q, ChannelModels.Schedule.class);
    }

    /**
     * 获取日程详情。
     *
     * @param channelId  日程子频道 ID
     * @param scheduleId 日程 ID
     * @return 日程
     */
    @Deprecated
    public ChannelModels.Schedule schedule(String channelId, String scheduleId) {
        return api.get("/channels/" + enc(channelId) + "/schedules/" + enc(scheduleId),
                ChannelModels.Schedule.class);
    }

    /**
     * 创建日程。
     *
     * @param channelId 日程子频道 ID
     * @param body      日程字段（name/start_timestamp/end_timestamp/jump_channel_id/remind_type…）
     * @return 日程
     */
    @Deprecated
    public ChannelModels.Schedule createSchedule(String channelId, Map<String, Object> body) {
        Objects.requireNonNull(body, "body");
        return api.post("/channels/" + enc(channelId) + "/schedules",
                Map.of("schedule", body), ChannelModels.Schedule.class);
    }

    /**
     * 修改日程。
     *
     * @param channelId  日程子频道 ID
     * @param scheduleId 日程 ID
     * @param body       日程字段
     * @return 日程
     */
    @Deprecated
    public ChannelModels.Schedule updateSchedule(String channelId, String scheduleId, Map<String, Object> body) {
        Objects.requireNonNull(body, "body");
        return api.patch("/channels/" + enc(channelId) + "/schedules/" + enc(scheduleId),
                Map.of("schedule", body), ChannelModels.Schedule.class);
    }

    /**
     * 删除日程。
     *
     * @param channelId  日程子频道 ID
     * @param scheduleId 日程 ID
     */
    @Deprecated
    public void deleteSchedule(String channelId, String scheduleId) {
        api.delete("/channels/" + enc(channelId) + "/schedules/" + enc(scheduleId), Void.class);
    }

    // ==================== 私信（频道体系）====================

    /**
     * 创建私信会话（官方要求 recipient_id + source_guild_id）。
     *
     * @param recipientId   接收者 user_id
     * @param sourceGuildId 源频道 ID
     * @return 私信会话
     */
    public ChannelModels.Dms createDm(String recipientId, String sourceGuildId) {
        Objects.requireNonNull(recipientId, "recipientId");
        Objects.requireNonNull(sourceGuildId, "sourceGuildId");
        return api.post("/users/@me/dms",
                map("recipient_id", recipientId, "source_guild_id", sourceGuildId),
                ChannelModels.Dms.class);
    }

    /**
     * @param recipientId 接收者 user_id
     * @return 私信会话
     * @deprecated 官方要求 source_guild_id，请用 {@link #createDm(String, String)}
     */
    @Deprecated
    public ChannelModels.Dms createDm(String recipientId) {
        throw new IllegalArgumentException("缺少 source_guild_id，请用 createDm(recipientId, sourceGuildId)");
    }

    /**
     * 发送私信消息。
     *
     * @param dmGuildId 私信会话 ID（createDm 返回的 id）
     * @param content   文本
     * @param msgId     被动回复的原消息 ID，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendDmMessage(String dmGuildId, String content, String msgId) {
        return sendDmMessage(dmGuildId, map("content", content, "msg_id", msgId));
    }

    /**
     * 发送频道私信原始请求体（支持 content/markdown/image/embed/ark/event_id 等）。
     *
     * @param dmGuildId 私信会话 guild_id
     * @param body      请求体
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendDmMessage(String dmGuildId, Map<String, Object> body) {
        return api.post("/dms/" + enc(dmGuildId) + "/messages", body, ChannelModels.ChannelMessage.class);
    }

    /**
     * 发送频道私信文本，以事件信封 id 作为被动回复依据。
     *
     * @param dmGuildId 私信会话 guild_id
     * @param content   文本
     * @param eventId   事件信封 id
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendDmTextByEvent(String dmGuildId, String content, String eventId) {
        return sendDmMessage(dmGuildId, map("content", content, "event_id", eventId));
    }

    /**
     * 发送频道私信 Markdown 消息。
     *
     * @param dmGuildId 私信会话 guild_id
     * @param markdown  Markdown 正文
     * @param msgId     被动回复的原消息 ID，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendDmMarkdown(String dmGuildId, String markdown, String msgId) {
        return sendDmMessage(dmGuildId, map("markdown", markdownPayload(markdown), "msg_id", msgId));
    }

    /**
     * 发送频道私信 Markdown，以事件信封 id 作为被动回复依据。
     *
     * @param dmGuildId 私信会话 guild_id
     * @param markdown  Markdown 正文
     * @param eventId   事件信封 id
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendDmMarkdownByEvent(String dmGuildId, String markdown, String eventId) {
        return sendDmMessage(dmGuildId, map("markdown", markdownPayload(markdown), "event_id", eventId));
    }

    /**
     * 发送频道私信 Ark。
     *
     * @param dmGuildId 私信会话 guild_id
     * @param ark       Ark
     * @param msgId     被动回复消息 id，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendDmArk(String dmGuildId, Object ark, String msgId) {
        return sendDmMessage(dmGuildId, map("ark", ark, "msg_id", msgId));
    }

    /**
     * 发送频道私信 Ark，以事件信封 id 作为被动回复依据。
     *
     * @param dmGuildId 私信会话 guild_id
     * @param ark       Ark
     * @param eventId   事件信封 id
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendDmArkByEvent(String dmGuildId, Object ark, String eventId) {
        return sendDmMessage(dmGuildId, map("ark", ark, "event_id", eventId));
    }

    /**
     * 发送频道私信引用消息。
     *
     * @param dmGuildId          私信会话 guild_id
     * @param content            文本
     * @param referenceMessageId 被引用消息 id
     * @param msgId              被动回复消息 id，可 null
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendDmReference(String dmGuildId, String content,
                                                        String referenceMessageId, String msgId) {
        return sendDmMessage(dmGuildId, map("content", content,
                "message_reference", Map.of("message_id", referenceMessageId), "msg_id", msgId));
    }

    /**
     * 发送频道私信引用消息，以事件信封 id 作为被动回复依据。
     *
     * @param dmGuildId          私信会话 guild_id
     * @param content            文本
     * @param referenceMessageId 被引用消息 id
     * @param eventId            事件信封 id
     * @return 消息
     */
    public ChannelModels.ChannelMessage sendDmReferenceByEvent(String dmGuildId, String content,
                                                               String referenceMessageId, String eventId) {
        return sendDmMessage(dmGuildId, map("content", content,
                "message_reference", Map.of("message_id", referenceMessageId), "event_id", eventId));
    }

    /**
     * 撤回频道私信。
     *
     * @param dmGuildId 私信会话 guild_id
     * @param messageId 消息 ID
     * @param hidetip   是否隐藏撤回提示
     */
    public void recallDm(String dmGuildId, String messageId, boolean hidetip) {
        api.delete("/dms/" + enc(dmGuildId) + "/messages/" + enc(messageId)
                + "?hidetip=" + hidetip, Void.class);
    }

    /**
     * @param dmGuildId 私信会话 guild_id
     * @param messageId 消息 ID
     */
    public void recallDm(String dmGuildId, String messageId) {
        recallDm(dmGuildId, messageId, false);
    }

    // ==================== 论坛 ====================

    /**
     * 获取论坛帖子列表。
     *
     * @param channelId 论坛子频道 ID
     * @return 原始 JSON（帖子结构随官方变动，交给调用方按需解析）
     */
    public JsonNode threads(String channelId) {
        return api.get("/channels/" + enc(channelId) + "/threads", JsonNode.class);
    }

    /**
     * 获取单个帖子。
     *
     * @param channelId 论坛子频道 ID
     * @param threadId  帖子 ID
     * @return 原始 JSON
     */
    public JsonNode thread(String channelId, String threadId) {
        return api.get("/channels/" + enc(channelId) + "/threads/" + enc(threadId), JsonNode.class);
    }

    /**
     * 创建帖子。
     *
     * @param channelId 论坛子频道 ID
     * @param body      请求体（title/content/format…）
     * @return 原始 JSON
     */
    public JsonNode createThread(String channelId, Map<String, Object> body) {
        return api.put("/channels/" + enc(channelId) + "/threads", body, JsonNode.class);
    }

    /** 帖子文本格式：普通文本 */
    public static final int FORMAT_TEXT = 1;
    /** 帖子文本格式：HTML */
    public static final int FORMAT_HTML = 2;
    /** 帖子文本格式：Markdown */
    public static final int FORMAT_MARKDOWN = 3;
    /** 帖子文本格式：JSON（RichText 结构） */
    public static final int FORMAT_JSON = 4;

    /**
     * 发帖结果。
     *
     * @param taskId     发帖任务 ID
     * @param createTime 发帖时间戳（秒，字符串）
     */
    public record ForumTask(String taskId, String createTime) {
    }

    /**
     * 发表帖子（官方 {@code PUT /channels/{channel_id}/threads}）。
     * <p>
     * 注意：这是论坛<b>唯一</b>的写接口——官方没有「在主题下发表评论/回复」的接口，
     * 所以机器人无法回复帖子里的评论，只能发新帖。仅私域机器人可用（默认开通，
     * 但开通后需要把机器人移出频道再重新添加才生效）。
     *
     * @param channelId 论坛子频道 ID（帖子广场）
     * @param title     帖子标题
     * @param content   帖子内容，格式由 {@code format} 决定
     * @param format    {@link #FORMAT_TEXT} / {@link #FORMAT_HTML} / {@link #FORMAT_MARKDOWN} / {@link #FORMAT_JSON}
     * @return 发帖结果
     */
    public ForumTask createForumThread(String channelId, String title, String content, int format) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title == null ? "" : title);
        body.put("content", content == null ? "" : content);
        body.put("format", format);
        JsonNode node = api.put("/channels/" + enc(channelId) + "/threads", body, JsonNode.class);
        if (node == null) {
            return new ForumTask(null, null);
        }
        return new ForumTask(node.path("task_id").asText(null), node.path("create_time").asText(null));
    }

    /**
     * 发表纯文本帖子。
     *
     * @param channelId 论坛子频道 ID
     * @param title     标题
     * @param content   正文
     * @return 发帖结果
     */
    public ForumTask createForumThread(String channelId, String title, String content) {
        return createForumThread(channelId, title, content, FORMAT_TEXT);
    }

    /**
     * 修改帖子。
     *
     * @param channelId 论坛子频道 ID
     * @param threadId  帖子 ID
     * @param body      请求体
     * @return 原始 JSON
     */
    /**
     * 修改帖子。
     *
     * @deprecated 当前官方论坛接口索引未列出修改帖子接口，保留仅作兼容，建议真机确认后再使用。
     */
    @Deprecated
    public JsonNode updateThread(String channelId, String threadId, Map<String, Object> body) {
        return api.put("/channels/" + enc(channelId) + "/threads/" + enc(threadId), body, JsonNode.class);
    }

    /**
     * 删除帖子。
     *
     * @param channelId 论坛子频道 ID
     * @param threadId  帖子 ID
     */
    public void deleteThread(String channelId, String threadId) {
        api.delete("/channels/" + enc(channelId) + "/threads/" + enc(threadId), Void.class);
    }

    // ==================== 音频 ====================

    /**
     * 机器人上麦。
     *
     * @param channelId 语音子频道 ID
     */
    public void joinAudio(String channelId) {
        api.put("/channels/" + enc(channelId) + "/mic", null, Void.class);
    }

    /**
     * 机器人下麦。
     *
     * @param channelId 语音子频道 ID
     */
    public void leaveAudio(String channelId) {
        api.delete("/channels/" + enc(channelId) + "/mic", Void.class);
    }

    /**
     * 音频控制。
     *
     * @param channelId 语音子频道 ID
     * @param control   控制参数
     */
    public void controlAudio(String channelId, ChannelModels.AudioControl control) {
        Objects.requireNonNull(control, "control");
        api.post("/channels/" + enc(channelId) + "/audio", control, Void.class);
    }

    /**
     * 音频控制快捷方法。
     *
     * @param channelId 语音子频道 ID
     * @param audioUrl  音频 URL
     * @param text      伴随文本，可 null
     * @param status    0=开始 1=暂停 2=继续 3=停止
     */
    public void controlAudio(String channelId, String audioUrl, String text, int status) {
        controlAudio(channelId, new ChannelModels.AudioControl(audioUrl, text, status));
    }

    // ==================== 接口权限 ====================

    /**
     * 获取频道可用接口权限。
     *
     * @param guildId 频道 ID
     * @return 原始 JSON
     */
    public JsonNode apiPermissions(String guildId) {
        return api.get("/guilds/" + enc(guildId) + "/api_permission", JsonNode.class);
    }

    /**
     * 申请接口权限。
     *
     * @param guildId 频道 ID
     * @param body    请求体（channel_id / api_identify / desc…）
     * @return 原始 JSON
     */
    public JsonNode demandApiPermission(String guildId, Map<String, Object> body) {
        return api.post("/guilds/" + enc(guildId) + "/api_permission/demand", body, JsonNode.class);
    }

    // ==================== 内部工具 ====================

    private static String enc(String segment) {
        return ApiCall.pathEncode(segment);
    }

    private <T> List<T> list(String path, Class<T> type) {
        JsonNode node = api.get(path, JsonNode.class);
        return com.xuanji.qqbot.json.Jsons.listOf(node, type,
                "data", "list", "items", "records", "roles", "members", "channels",
                "guilds", "users", "message_ids");
    }

    /** 频道 MessageMarkdown 是对象，不是裸字符串。 */
    private static Map<String, Object> markdownPayload(String markdown) {
        if (markdown == null) {
            throw new IllegalArgumentException("markdown 不能为空");
        }
        return Map.of("content", markdown);
    }

    /** 创建/修改身份组响应会被平台包成 {"role": {...}}；统一剥离并补 id。 */
    private static ChannelModels.Role parseRole(JsonNode node, String fallbackId) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        JsonNode roleNode = node.has("role") ? node.get("role") : node;
        ChannelModels.Role role = roleNode == null || roleNode.isNull()
                ? null : Json.mapper().convertValue(roleNode, ChannelModels.Role.class);
        String id = fallbackId;
        if (id == null || id.isBlank()) {
            id = node.path("role_id").asText(null);
        }
        if (role == null) {
            return new ChannelModels.Role(id, null, null, null, null, null, null);
        }
        if (role.id() == null && id != null) {
            return new ChannelModels.Role(id, role.name(), role.color(), role.hoist(),
                    role.number(), role.memberLimit(), role.permissions());
        }
        return role;
    }

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (kv[i + 1] != null) {
                m.put(String.valueOf(kv[i]), kv[i + 1]);
            }
        }
        return m;
    }

    private static void appendQuery(StringBuilder sb, String key, Object value) {
        if (value == null || String.valueOf(value).isBlank()) {
            return;
        }
        if (sb.length() > 0) {
            sb.append('&');
        }
        sb.append(key).append('=').append(ApiCall.pathEncode(String.valueOf(value)));
    }
}
