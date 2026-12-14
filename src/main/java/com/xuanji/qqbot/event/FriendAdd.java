package com.xuanji.qqbot.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * FRIEND_ADD：用户添加机器人。
 * <p>
 * 官方 d：timestamp（Unix 秒）、openid、scene、scene_param、short_code、author.union_openid。
 * <ul>
 *   <li>scene：1000 缺省默认 / 1001 网络搜索(全部) / 1002 网络搜索(机器人) / 1003 群场景 /
 *       1004 空间场景 / 2001 站内分享资料页 / 2002 站外分享资料页 /
 *       2003 开发者分享链接(站内) / 2004 开发者分享链接(站外)</li>
 *   <li>scene_param：开发者自定义回调数据（callback_data），用于区分来源</li>
 *   <li>short_code：机器人分享链接短链 code</li>
 * </ul>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FriendAdd(
        @JsonProperty("openid") String openid,
        /** 加好友场景值 */
        @JsonProperty("scene") Integer scene,
        /** 开发者自定义回调数据（callback_data） */
        @JsonProperty("scene_param") String sceneParam,
        /** 机器人分享链接短链 code */
        @JsonProperty("short_code") String shortCode,
        @JsonProperty("timestamp") Object timestamp,
        @JsonProperty("author") com.xuanji.qqbot.model.message.User author,
        @JsonIgnore String eventEnvelopeId
) implements Event {
    /** 缺省默认 */
    public static final int SCENE_DEFAULT = 1000;
    /** 网络搜索（全部 tab） */
    public static final int SCENE_SEARCH_ALL = 1001;
    /** 网络搜索（机器人 tab） */
    public static final int SCENE_SEARCH_BOT = 1002;
    /** 群场景 */
    public static final int SCENE_GROUP = 1003;
    /** 空间场景 */
    public static final int SCENE_ZONE = 1004;
    /** 站内分享资料页 */
    public static final int SCENE_SHARE_INNER_PROFILE = 2001;
    /** 站外分享资料页 */
    public static final int SCENE_SHARE_OUTER_PROFILE = 2002;
    /** 开发者分享链接（站内） */
    public static final int SCENE_SHARE_LINK_INNER = 2003;
    /** 开发者分享链接（站外） */
    public static final int SCENE_SHARE_LINK_OUTER = 2004;

    /**
     * 兼容旧构造（scene/scene_param/short_code 缺省）。
     *
     * @param openid          用户 OpenID
     * @param timestamp       时间戳
     * @param author          用户信息
     * @param eventEnvelopeId 信封 id
     */
    public FriendAdd(String openid, Object timestamp, com.xuanji.qqbot.model.message.User author,
                     String eventEnvelopeId) {
        this(openid, null, null, null, timestamp, author, eventEnvelopeId);
    }

    @Override
    public String eventId() {
        return eventEnvelopeId;
    }

    @Override
    public String type() {
        return EventType.FRIEND_ADD;
    }

    @Override
    public String userOpenid() {
        return openid;
    }

    /**
     * @return 时间戳字符串（官方数字秒）
     */
    public String timestampAsString() {
        return timestamp == null ? null : String.valueOf(timestamp);
    }

    /**
     * @return 是否群场景添加（scene=1003）
     */
    public boolean isFromGroupScene() {
        return Integer.valueOf(SCENE_GROUP).equals(scene);
    }

    /**
     * @return 是否来自开发者分享链接（scene=2003/2004）
     */
    public boolean isFromShareLink() {
        return Integer.valueOf(SCENE_SHARE_LINK_INNER).equals(scene)
                || Integer.valueOf(SCENE_SHARE_LINK_OUTER).equals(scene);
    }

    /**
     * @return 开发者自定义回调数据（scene_param 的别名）
     */
    public String callbackData() {
        return sceneParam;
    }

    /**
     * @return 用户统一 OpenID（author.union_openid），可能为空
     */
    public String unionOpenid() {
        return author == null ? null : author.unionOpenid();
    }
}
