package com.xuanji.qqbot.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

/**
 * SUBSCRIBE_MESSAGE_STATUS：订阅消息授权状态变更。
 * <p>
 * 官方 d：group_openid（群订阅场景）、openid（个人订阅场景）、
 * result[]（template_id、custom_template_id、op、subscribe_id、subscribe_ts、update_ts）。
 * id / status / author / data 仅老版本兼容字段。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SubscribeMessageStatus(
        @JsonProperty("id") String id,
        @JsonProperty("status") String status,
        @JsonProperty("group_id") String groupId,
        @JsonProperty("group_openid") String groupOpenid,
        /** 用户 OpenID（个人订阅场景时有值） */
        @JsonProperty("openid") String openid,
        /** 各模板的授权结果列表 */
        @JsonProperty("result") List<SubscribeMsgTemplateResult> result,
        @JsonProperty("author") com.xuanji.qqbot.model.message.User author,
        @JsonProperty("timestamp") String timestamp,
        @JsonProperty("data") Map<String, Object> data,
        @JsonIgnore String eventEnvelopeId
) implements Event {
    public SubscribeMessageStatus {
        result = result == null ? List.of() : List.copyOf(result);
    }

    /**
     * 兼容旧构造（openid / result 缺省）。
     *
     * @param id              事件体 id
     * @param status          旧字段 status
     * @param groupId         旧字段 group_id
     * @param groupOpenid     群 OpenID
     * @param author          用户
     * @param timestamp       时间戳
     * @param data            旧字段 data
     * @param eventEnvelopeId 信封 id
     */
    public SubscribeMessageStatus(String id, String status, String groupId, String groupOpenid,
                                  com.xuanji.qqbot.model.message.User author, String timestamp,
                                  Map<String, Object> data, String eventEnvelopeId) {
        this(id, status, groupId, groupOpenid, null, null, author, timestamp, data, eventEnvelopeId);
    }

    @Override
    public String eventId() {
        return eventEnvelopeId != null ? eventEnvelopeId : id;
    }

    @Override
    public String type() {
        return EventType.SUBSCRIBE_MESSAGE_STATUS;
    }

    @Override
    public String groupOpenid() {
        if (groupOpenid != null && !groupOpenid.isBlank()) {
            return groupOpenid;
        }
        return groupId;
    }

    @Override
    public String userOpenid() {
        return openid;
    }

    /**
     * @return 各模板授权结果（非 null）
     */
    public List<SubscribeMsgTemplateResult> results() {
        return result;
    }

    /**
     * @param customTemplateId 自定义模板 ID
     * @return 对应模板的授权结果；无则 null
     */
    public SubscribeMsgTemplateResult ofTemplate(String customTemplateId) {
        if (customTemplateId == null) {
            return null;
        }
        for (SubscribeMsgTemplateResult r : result) {
            if (r != null && customTemplateId.equals(r.customTemplateId())) {
                return r;
            }
        }
        return null;
    }

    /**
     * @return 是否至少有一条「允许订阅」的结果
     */
    public boolean hasAllowed() {
        for (SubscribeMsgTemplateResult r : result) {
            if (r != null && r.isAllowed()) {
                return true;
            }
        }
        return false;
    }

    /**
     * @return 旧字段 status
     * @deprecated 官方 d 无 status，授权结果请用 {@link #results()} 的 op 判断
     */
    @Deprecated
    @JsonProperty("status")
    public String status() {
        return status;
    }

    /**
     * @return 旧字段 data
     * @deprecated 官方 d 无 data，授权结果请用 {@link #results()}
     */
    @Deprecated
    @JsonProperty("data")
    public Map<String, Object> data() {
        return data;
    }

    /**
     * 单个订阅模板的授权结果。
     *
     * @param templateId       平台提供的订阅模板 ID
     * @param customTemplateId 自定义订阅模板 ID
     * @param op               用户操作：1 允许订阅，2 拒绝订阅
     * @param subscribeId      订阅 ID，发送订阅消息时使用
     * @param subscribeTs      订阅操作时间戳
     * @param updateTs         订阅状态最后更新时间戳
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SubscribeMsgTemplateResult(
            @JsonProperty("template_id") Integer templateId,
            @JsonProperty("custom_template_id") String customTemplateId,
            @JsonProperty("op") Integer op,
            @JsonProperty("subscribe_id") String subscribeId,
            @JsonProperty("subscribe_ts") Long subscribeTs,
            @JsonProperty("update_ts") Long updateTs
    ) {
        /** 允许订阅 */
        public static final int OP_ALLOW = 1;
        /** 拒绝订阅 */
        public static final int OP_REJECT = 2;

        /**
         * @return 用户是否允许该模板订阅
         */
        public boolean isAllowed() {
            return Integer.valueOf(OP_ALLOW).equals(op);
        }

        /**
         * @return 用户是否拒绝该模板订阅
         */
        public boolean isRejected() {
            return Integer.valueOf(OP_REJECT).equals(op);
        }
    }
}
