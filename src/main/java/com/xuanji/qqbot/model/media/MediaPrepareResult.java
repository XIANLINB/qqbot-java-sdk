package com.xuanji.qqbot.model.media;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 素材上传凭据。POST /v2/media-images/prepare 返回。
 *
 * @param uploadId     上传任务 ID，4 小时内有效
 * @param presignedUrl 预签名上传地址，用 HTTP PUT 直传二进制
 * @param expiresIn    预签名地址有效期（秒）
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MediaPrepareResult(
        @JsonProperty("upload_id") String uploadId,
        @JsonProperty("presigned_url") String presignedUrl,
        @JsonProperty("expires_in") Long expiresIn
) {
}
