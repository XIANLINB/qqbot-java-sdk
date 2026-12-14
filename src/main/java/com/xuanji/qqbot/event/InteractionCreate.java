package com.xuanji.qqbot.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * INTERACTION_CREATE：按钮/快捷菜单/反馈/授权等互动。
 * 对齐官方字段；仅 type=11/12 需调用 PUT /interactions/{id} 回应。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record InteractionCreate(
        /** 互动 id，用于互动响应与被动回复 event_id */
        @JsonProperty("id") String id,
        /** 11=按钮 12=快捷菜单 13=反馈 14=清空会话 15=故事集 16=切模型 18=用户授权 19=群授权 20=群授权状态 */
        @JsonProperty("type") Integer interactionType,
        /** c2c / group / guild */
        @JsonProperty("scene") String scene,
        /** 0=频道 1=群聊 2=单聊 */
        @JsonProperty("chat_type") Integer chatType,
        @JsonProperty("timestamp") String timestamp,
        /** 仅频道 */
        @JsonProperty("guild_id") String guildId,
        @JsonProperty("channel_id") String channelId,
        /** 仅单聊 */
        @JsonProperty("user_openid") String userOpenid,
        /** 仅群聊 */
        @JsonProperty("group_openid") String groupOpenid,
        /** 仅群聊 */
        @JsonProperty("group_member_openid") String groupMemberOpenid,
        @JsonProperty("data") InteractionData data,
        @JsonProperty("version") Integer version,
        @JsonProperty("application_id") String applicationId,
        @JsonIgnore String eventEnvelopeId
) implements Event {
    /** 消息按钮回调 */
    public static final int TYPE_INLINE_KEYBOARD = 11;
    /** 单聊快捷菜单 */
    public static final int TYPE_CALLBACK_COMMAND = 12;
    /** 消息反馈（点赞/点踩） */
    public static final int TYPE_MESSAGE_FEEDBACK = 13;
    /** 清空会话 */
    public static final int TYPE_CLEAR_SESSION = 14;
    /** 故事集 */
    public static final int TYPE_STORY = 15;
    /** 切换模型 */
    public static final int TYPE_SWITCH_MODEL = 16;
    /** 用户授权 */
    public static final int TYPE_USER_AUTHORIZE = 18;
    /** 群授权 */
    public static final int TYPE_GROUP_AUTHORIZE = 19;
    /** 群授权状态 */
    public static final int TYPE_GROUP_AUTHORIZE_STATUS = 20;

    @Override
    public String eventId() {
        return eventEnvelopeId != null ? eventEnvelopeId : id;
    }

    @Override
    public String type() {
        return EventType.INTERACTION_CREATE;
    }

    @Override
    public String userOpenid() {
        return userOpenid;
    }

    @Override
    public String groupOpenid() {
        return groupOpenid;
    }

    @Override
    public String memberOpenid() {
        return groupMemberOpenid;
    }

    /**
     * @return 是否需要响应（type=11/12）
     */
    public boolean needRespond() {
        return interactionType != null
                && (interactionType == TYPE_INLINE_KEYBOARD || interactionType == TYPE_CALLBACK_COMMAND);
    }

    /**
     * @return 是否群聊场景
     */
    public boolean isGroup() {
        return "group".equalsIgnoreCase(scene) || Integer.valueOf(1).equals(chatType);
    }

    /**
     * @return 是否单聊场景
     */
    public boolean isC2c() {
        return "c2c".equalsIgnoreCase(scene) || Integer.valueOf(2).equals(chatType);
    }

    /**
     * @return 按钮 data（type=11）
     */
    public String buttonData() {
        return data == null || data.resolved() == null ? null : data.resolved().buttonData();
    }

    /**
     * @return 按钮 id（type=11）
     */
    public String buttonId() {
        return data == null || data.resolved() == null ? null : data.resolved().buttonId();
    }

    /**
     * @return 消息场景信息（type=13 消息反馈），可能为 null
     */
    public InteractionMessageScene messageScene() {
        return data == null || data.resolved() == null ? null : data.resolved().messageScene();
    }

    /**
     * @return 授权数据（type=18/19 用户/群授权），可能为 null
     */
    public AuthorizeData authorizeData() {
        return data == null || data.resolved() == null ? null : data.resolved().authorizeData();
    }

    /**
     * @return 是否授权类互动（type=18/19）
     */
    public boolean isAuthorize() {
        return interactionType != null
                && (interactionType == TYPE_USER_AUTHORIZE || interactionType == TYPE_GROUP_AUTHORIZE);
    }

    /**
     * 互动数据。
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record InteractionData(
            @JsonProperty("type") Integer type,
            @JsonProperty("resolved") Resolved resolved
    ) {
    }

    /**
     * 解析后数据。
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Resolved(
            @JsonProperty("button_data") String buttonData,
            @JsonProperty("button_id") String buttonId,
            @JsonProperty("user_id") String userId,
            @JsonProperty("feature_id") String featureId,
            @JsonProperty("message_id") String messageId,
            @JsonProperty("feedback_opt") String feedbackOpt,
            @JsonProperty("checked") Integer checked,
            @JsonProperty("action") String action,
            /** 消息场景信息（仅 type=13 消息反馈） */
            @JsonProperty("message_scene") InteractionMessageScene messageScene,
            /** 授权数据（仅 type=18/19 用户/群授权） */
            @JsonProperty("authorize_data") AuthorizeData authorizeData
    ) {
        /**
         * 兼容旧构造（message_scene / authorize_data 缺省）。
         *
         * @param buttonData  按钮 data
         * @param buttonId    按钮 id
         * @param userId      操作用户 ID
         * @param featureId   功能 ID
         * @param messageId   操作的消息 ID
         * @param feedbackOpt 反馈选项
         * @param checked     反馈是否选中
         * @param action      操作类型
         */
        public Resolved(String buttonData, String buttonId, String userId, String featureId,
                        String messageId, String feedbackOpt, Integer checked, String action) {
            this(buttonData, buttonId, userId, featureId, messageId, feedbackOpt, checked, action,
                    null, null);
        }
    }

    /**
     * 消息场景信息（官方 InteractionMessageScene）。
     *
     * @param ext 扩展信息键值对列表，如 disable_net_search=1
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record InteractionMessageScene(
            @JsonProperty("ext") java.util.List<String> ext
    ) {
        public InteractionMessageScene {
            ext = ext == null ? java.util.List.of() : java.util.List.copyOf(ext);
        }
    }

    /**
     * 授权数据（官方 AuthorizeData，仅 type=18/19）。
     *
     * @param optScene 授权操作场景：setting=资料页设置，dialog=弹窗授权
     * @param scope    授权范围：c2c_push=C2C 主动消息推送，group_push=群主动消息推送
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AuthorizeData(
            @JsonProperty("opt_scene") String optScene,
            @JsonProperty("scope") String scope
    ) {
        /** 资料页设置 */
        public static final String SCENE_SETTING = "setting";
        /** 弹窗授权 */
        public static final String SCENE_DIALOG = "dialog";
        /** C2C 主动消息推送 */
        public static final String SCOPE_C2C_PUSH = "c2c_push";
        /** 群主动消息推送 */
        public static final String SCOPE_GROUP_PUSH = "group_push";
    }
}
