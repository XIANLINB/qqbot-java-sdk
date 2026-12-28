package com.xuanji.qqbot.model.channel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 频道域模型（api-v2 channel 体系）。字段按官方文档，未知字段忽略。
 * <p>
 * 频道与群/单聊是两套体系：频道用 {@code guild_id} / {@code channel_id} 与字符串 user_id，
 * 消息用 {@code msg_id}，主动/被动规则与群聊不同（见官方「频道消息」）。
 */
public final class ChannelModels {
    private ChannelModels() {
    }

    /**
     * 频道（guild）。
     *
     * @param id       频道 ID
     * @param name     名称
     * @param icon     图标
     * @param ownerId  频道主 user_id
     * @param joinedAt 加入时间
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Guild(
            @JsonProperty("id") String id,
            @JsonProperty("name") String name,
            @JsonProperty("icon") String icon,
            @JsonProperty("owner_id") String ownerId,
            @JsonProperty("joined_at") String joinedAt,
            @JsonProperty("owner") Boolean owner,
            @JsonProperty("member_count") Integer memberCount,
            @JsonProperty("max_members") Integer maxMembers,
            @JsonProperty("description") String description
    ) {
        /**
         * 兼容 1.1.x 的 5 参数构造。
         */
        public Guild(String id, String name, String icon, String ownerId, String joinedAt) {
            this(id, name, icon, ownerId, joinedAt, null, null, null, null);
        }
    }

    /**
     * 子频道。
     *
     * @param id       子频道 ID
     * @param guildId  所属频道
     * @param name     名称
     * @param type     0 文字 / 2 语音 / 4 分组 / 10005 直播 / 10006 应用 / 10007 论坛
     * @param position 排序
     * @param parentId 父分组 ID
     * @param ownerId  创建者
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Channel(
            @JsonProperty("id") String id,
            @JsonProperty("guild_id") String guildId,
            @JsonProperty("name") String name,
            @JsonProperty("type") Integer type,
            @JsonProperty("position") Integer position,
            @JsonProperty("parent_id") String parentId,
            @JsonProperty("owner_id") String ownerId,
            @JsonProperty("sub_type") Integer subType,
            @JsonProperty("private_type") Integer privateType,
            @JsonProperty("speak_permission") Integer speakPermission,
            @JsonProperty("application_id") String applicationId,
            @JsonProperty("permissions") String permissions
    ) {
        /**
         * 兼容 1.1.x 的 7 参数构造。
         */
        public Channel(String id, String guildId, String name, Integer type, Integer position,
                       String parentId, String ownerId) {
            this(id, guildId, name, type, position, parentId, ownerId,
                    null, null, null, null, null);
        }
    }

    /**
     * 频道成员（纯数字 user_id，与群聊 openid 不同）。
     *
     * @param user     内嵌用户对象
     * @param nick     频道内昵称
     * @param joinedAt 加入时间
     * @param roles    身份组 ID 列表
     * @param guildId  部分接口返回的频道 ID
     * @param deaf     是否听不见
     * @param mute     是否被禁言
     * @param pending  是否待审核
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Member(
            @JsonProperty("user") User user,
            @JsonProperty("nick") String nick,
            @JsonProperty("joined_at") String joinedAt,
            @JsonProperty("roles") List<String> roles,
            /** 部分接口返回 MemberWithGuildID 时带 guild_id */
            @JsonProperty("guild_id") String guildId,
            @JsonProperty("deaf") Boolean deaf,
            @JsonProperty("mute") Boolean mute,
            @JsonProperty("pending") Boolean pending
    ) {
        /**
         * 兼容 1.1.x 的 5 参数构造。
         */
        public Member(User user, String nick, String joinedAt, List<String> roles, String guildId) {
            this(user, nick, joinedAt, roles, guildId, null, null, null);
        }

        /**
         * @return 用户 ID
         */
        public String userId() {
            return user == null ? null : user.id();
        }
    }

    /**
     * 成员内嵌用户。
     *
     * @param id       user_id
     * @param username 用户名
     * @param avatar   头像
     * @param bot      是否机器人
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record User(
            @JsonProperty("id") String id,
            @JsonProperty("username") String username,
            @JsonProperty("avatar") String avatar,
            @JsonProperty("bot") Boolean bot,
            @JsonProperty("union_openid") String unionOpenid,
            @JsonProperty("union_user_account") String unionUserAccount
    ) {
        /**
         * 兼容 1.1.x 的 4 参数构造。
         */
        public User(String id, String username, String avatar, Boolean bot) {
            this(id, username, avatar, bot, null, null);
        }
    }

    /**
     * 身份组。
     *
     * @param id      角色 ID
     * @param name    名称
     * @param color   颜色（ARGB）
     * @param hoist   是否在成员列表单独展示
     * @param number  排序值
     * @param memberLimit 成员上限
     * @param permissions 权限位（字符串）
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Role(
            @JsonProperty("id") String id,
            @JsonProperty("name") String name,
            @JsonProperty("color") Long color,
            @JsonProperty("hoist") Integer hoist,
            @JsonProperty("number") Integer number,
            @JsonProperty("member_limit") Integer memberLimit,
            @JsonProperty("permissions") String permissions
    ) {
    }

    /**
     * 频道消息。
     * <p>
     * 官方建议需要严格顺序时按 {@code seq} 缓冲排序；{@code embeds}、{@code attachments}
     * 保留原始结构，避免为平台常变字段反复改模型。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChannelMessage(
            @JsonProperty("id") String id,
            @JsonProperty("channel_id") String channelId,
            @JsonProperty("guild_id") String guildId,
            @JsonProperty("content") String content,
            @JsonProperty("timestamp") String timestamp,
            @JsonProperty("author") User author,
            @JsonProperty("member") Member member,
            @JsonProperty("seq") Integer seq,
            @JsonProperty("tts") Boolean tts,
            @JsonProperty("mention_everyone") Boolean mentionEveryone,
            @JsonProperty("edited_timestamp") String editedTimestamp,
            @JsonProperty("embeds") JsonNode embeds,
            @JsonProperty("attachments") JsonNode attachments,
            @JsonProperty("pinned") Boolean pinned,
            @JsonProperty("type") Integer type,
            @JsonProperty("flags") Integer flags,
            /** 304023/304024 等异步审核响应码；普通成功响应为 null */
            @JsonProperty("code") Integer code,
            /** 审核响应说明 */
            @JsonProperty("message") String message,
            /** 审核响应扩展数据，当前为 {"message_audit":{"audit_id":...}} */
            @JsonProperty("data") JsonNode data
    ) {
        /**
         * 兼容 1.1.x 的 7 参数构造。
         */
        public ChannelMessage(String id, String channelId, String guildId, String content,
                              String timestamp, User author, Member member) {
            this(id, channelId, guildId, content, timestamp, author, member,
                    null, null, null, null, null, null, null, null, null, null, null, null);
        }

        /**
         * @return 是否进入异步人工审核（304023 推送审核 / 304024 回复审核）
         */
        public boolean pendingAudit() {
            return Integer.valueOf(304023).equals(code) || Integer.valueOf(304024).equals(code);
        }

        /**
         * @return 审核 ID；非审核响应或缺少数据时为 null
         */
        public String auditId() {
            if (data == null) {
                return null;
            }
            JsonNode audit = data.path("message_audit").path("audit_id");
            return audit.isMissingNode() || audit.isNull() ? null : audit.asText();
        }
    }

    /**
     * 子频道权限。
     * <p>
     * 官方响应只有权限位图 {@code permissions}；成员接口带 {@code user_id}，
     * 身份组接口带 {@code role_id}。
     *
     * @param channelId   子频道 ID
     * @param userId      成员 user_id，身份组权限时为 null
     * @param roleId      身份组 ID，成员权限时为 null
     * @param permissions 权限位图（字符串）
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChannelPermissions(
            @JsonProperty("channel_id") String channelId,
            @JsonProperty("user_id") String userId,
            @JsonProperty("role_id") String roleId,
            @JsonProperty("permissions") String permissions
    ) {
    }

    /**
     * 旧的权限覆盖模型，仅保留兼容。官方现行接口返回 {@link ChannelPermissions}。
     *
     * @deprecated 使用 {@link ChannelPermissions}
     */
    @Deprecated
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PermissionOverwrite(
            @JsonProperty("id") String id,
            @JsonProperty("channel_id") String channelId,
            @JsonProperty("type") Integer type,
            @JsonProperty("allow") String allow,
            @JsonProperty("deny") String deny
    ) {
    }

    /**
     * 日程对象。时间戳字段为毫秒字符串。
     *
     * @param id             日程 ID
     * @param name           名称
     * @param description    描述
     * @param startTimestamp 开始时间（Unix 毫秒字符串）
     * @param endTimestamp   结束时间（Unix 毫秒字符串）
     * @param jumpChannelId  跳转子频道
     * @param remindType     提醒类型
     * @param creator        创建者
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    @Deprecated
    public record Schedule(
            @JsonProperty("id") String id,
            @JsonProperty("name") String name,
            @JsonProperty("description") String description,
            @JsonProperty("start_timestamp") String startTimestamp,
            @JsonProperty("end_timestamp") String endTimestamp,
            @JsonProperty("jump_channel_id") String jumpChannelId,
            @JsonProperty("remind_type") String remindType,
            @JsonProperty("creator") Member creator
    ) {
        /**
         * 兼容 1.1.x 的 7 参数构造。
         */
        public Schedule(String id, String name, String description, String startTime,
                        String endTime, String jumpChannelId, Member creator) {
            this(id, name, description, startTime, endTime, jumpChannelId, null, creator);
        }

        /**
         * @deprecated 官方字段是 {@link #startTimestamp()}（毫秒字符串）
         */
        @Deprecated
        public String startTime() {
            return startTimestamp;
        }

        /**
         * @deprecated 官方字段是 {@link #endTimestamp()}（毫秒字符串）
         */
        @Deprecated
        public String endTime() {
            return endTimestamp;
        }
    }

    /**
     * 频道私信会话对象（官方 DMS）。
     *
     * @param guildId    私信会话 guild_id
     * @param channelId  私信会话 channel_id
     * @param createTime 创建时间
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Dms(
            @JsonProperty("guild_id") String guildId,
            @JsonProperty("channel_id") String channelId,
            @JsonProperty("create_time") String createTime
    ) {
    }

    /**
     * 子频道在线成员数。
     *
     * @param onlineNums 在线人数
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record OnlineNums(
            @JsonProperty("online_nums") Integer onlineNums
    ) {
    }

    /**
     * 音频控制请求。
     *
     * @param audioUrl 音频 URL
     * @param text     伴随文本
     * @param status   0=开始 1=暂停 2=继续 3=停止
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AudioControl(
            @JsonProperty("audio_url") String audioUrl,
            @JsonProperty("text") String text,
            @JsonProperty("status") Integer status
    ) {
        /** 开始播放 */
        public static final int STATUS_START = 0;
        /** 暂停 */
        public static final int STATUS_PAUSE = 1;
        /** 继续 */
        public static final int STATUS_RESUME = 2;
        /** 停止 */
        public static final int STATUS_STOP = 3;
    }

    /**
     * 频道消息频率设置。
     *
     * @param disableCreateDm     是否禁止创建私信
     * @param disablePushMsg      是否禁止主动推送
     * @param channelIds          可推送子频道
     * @param channelPushMaxNum   每个子频道每天最多主动推送数
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MessageSetting(
            @JsonProperty("disable_create_dm") Boolean disableCreateDm,
            @JsonProperty("disable_push_msg") Boolean disablePushMsg,
            @JsonProperty("channel_ids") List<String> channelIds,
            @JsonProperty("channel_push_max_num") Integer channelPushMaxNum
    ) {
    }

    /**
     * 表情表态用户分页。
     *
     * @param users  用户列表
     * @param cookie 下一页游标
     * @param isEnd  是否末页
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ReactionUsersPage(
            @JsonProperty("users") List<User> users,
            @JsonProperty("cookie") String cookie,
            @JsonProperty("is_end") Boolean isEnd
    ) {
        /**
         * @return 是否还有下一页
         */
        public boolean hasMore() {
            return Boolean.FALSE.equals(isEnd) && cookie != null && !cookie.isBlank();
        }
    }

    /**
     * 身份组成员分页。
     *
     * @param data 成员
     * @param next 下一页游标
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RoleMemberPage(
            @JsonProperty("data") List<Member> data,
            @JsonProperty("next") String next
    ) {
    }

    /**
     * 分页场景下频道成员/消息的通用游标响应。
     *
     * @param items 数据
     * @param next  下一个游标
     */
    public record Cursor<T>(List<T> items, String next) {
    }
}
