package com.xuanji.qqbot.model.group;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 群公告条目。GET /v2/groups/{group_openid}/announces 响应 announces[] 元素。
 * <p>
 * 官方字段（2026-12-11）：content、publish_time、pinned、publisher_openid、publisher_name、
 * read_count、images、type。
 * 入群须知也走同一结构：type=instruction、pinned 恒为 false、read_count 恒为 0。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GroupAnnouncement(
        /** 内容 */
        @JsonProperty("content") String content,
        /** 发布时间（RFC3339） */
        @JsonProperty("publish_time") String publishTime,
        /** 是否置顶（入群须知恒为 false） */
        @JsonProperty("pinned") Boolean pinned,
        /** 发布人 openid */
        @JsonProperty("publisher_openid") String publisherOpenid,
        /** 发布人昵称 */
        @JsonProperty("publisher_name") String publisherName,
        /** 已读人数（入群须知恒为 0） */
        @JsonProperty("read_count") Integer readCount,
        /** 图片 URL 列表 */
        @JsonProperty("images") List<String> images,
        /** 类型：announcement-公告 / instruction-入群须知 */
        @JsonProperty("type") String type
) {
    /** 群公告 */
    public static final String TYPE_ANNOUNCEMENT = "announcement";
    /** 入群须知 */
    public static final String TYPE_INSTRUCTION = "instruction";

    public GroupAnnouncement {
        images = images == null ? List.of() : List.copyOf(images);
    }

    /**
     * @return 是否置顶
     */
    public boolean isPinned() {
        return Boolean.TRUE.equals(pinned);
    }

    /**
     * @return 是否入群须知
     */
    public boolean isInstruction() {
        return TYPE_INSTRUCTION.equalsIgnoreCase(type);
    }

    /**
     * @return 是否普通群公告
     */
    public boolean isAnnouncement() {
        return TYPE_ANNOUNCEMENT.equalsIgnoreCase(type);
    }
}
