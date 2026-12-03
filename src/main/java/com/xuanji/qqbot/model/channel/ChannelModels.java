package com.xuanji.qqbot.model.channel;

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
            @JsonProperty("joined_at") String joinedAt
    ) {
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
            @JsonProperty("owner_id") String ownerId
    ) {
    }

    /**
     * 频道成员（纯数字 user_id，与群聊 openid 不同）。
     *
     * @param userId   用户 ID
     * @param username 用户名
     * @param nick     频道内昵称
     * @param avatar   头像
     * @param joinedAt 加入时间
     * @param roles    身份组 ID 列表
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Member(
            @JsonProperty("user") User user,
            @JsonProperty("nick") String nick,
            @JsonProperty("joined_at") String joinedAt,
            @JsonProperty("roles") List<String> roles,
            /** 部分接口返回 MemberWithGuildID 时带 guild_id */
            @JsonProperty("guild_id") String guildId
    ) {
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
            @JsonProperty("bot") Boolean bot
    ) {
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
     *
     * @param id        消息 ID
     * @param channelId 子频道 ID
     * @param guildId   频道 ID
     * @param content   文本内容
     * @param timestamp 时间
     * @param author    作者
     * @param member    成员信息（带 nick）
     * @param seq       消息序号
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
            @JsonProperty("member") Member member
    ) {
    }

    /**
     * 子频道权限覆盖。
     *
     * @param id       user_id 或 role_id
     * @param channelId 子频道
     * @param type     0=成员 1=身份组
     * @param allow    允许的权限位
     * @param deny     拒绝的权限位
     */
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
     * 日程对象。
     *
     * @param id         日程 ID
     * @param name       名称
     * @param description 描述
     * @param startTime  开始时间（RFC3339）
     * @param endTime    结束时间
     * @param jumpChannelId 跳转子频道
     * @param creator    创建者
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Schedule(
            @JsonProperty("id") String id,
            @JsonProperty("name") String name,
            @JsonProperty("description") String description,
            @JsonProperty("start_time") String startTime,
            @JsonProperty("end_time") String endTime,
            @JsonProperty("jump_channel_id") String jumpChannelId,
            @JsonProperty("creator") Member creator
    ) {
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
