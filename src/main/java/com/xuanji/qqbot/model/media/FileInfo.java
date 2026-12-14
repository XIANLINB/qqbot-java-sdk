package com.xuanji.qqbot.model.media;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 富媒体上传接口返回。
 * file_info 有时效 ttl，过期需重新上传。
 * <p>
 * 官方响应：file_uuid（文件唯一 ID）、file_info、ttl、id（srv_send_msg=true 时）、
 * raw_url（分片上传合并且 file_type 为图片/视频/语音时返回的 COS 预签名 GET URL）。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FileInfo(
        /** 用于发消息 media.file_info 的透传串 */
        @JsonProperty("file_info") String fileInfo,
        /** 有效期秒；0 表示可长期使用 */
        @JsonProperty("ttl") Long ttl,
        /** srv_send_msg=true 时的消息 id */
        @JsonProperty("id") String id,
        /** 文件唯一 ID */
        @JsonProperty("file_uuid") String fileUuid,
        /** 文件下载链接（COS 预签名 GET URL），有效期与 ttl 一致 */
        @JsonProperty("raw_url") String rawUrl
) {
    /**
     * 兼容旧构造（无 file_uuid / raw_url）。
     *
     * @param fileInfo 透传串
     * @param ttl      有效期秒
     * @param id       消息 id
     */
    public FileInfo(String fileInfo, Long ttl, String id) {
        this(fileInfo, ttl, id, null, null);
    }

    /**
     * @return 是否可长期使用（ttl=0）
     */
    public boolean longLived() {
        return ttl != null && ttl == 0L;
    }
}
