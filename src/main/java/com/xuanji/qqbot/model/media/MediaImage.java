package com.xuanji.qqbot.model.media;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 平台托管的素材图片。GET /v2/media-images 列表项。
 *
 * @param imageId    图片 ID
 * @param url        Markdown 引用链接
 * @param fileName   上传时的文件名
 * @param previewUrl 临时预览链接（短时效，勿持久化）
 * @param createdAt  上传时间（Unix 秒）
 * @param expiresAt  过期时间（Unix 秒），每次被消息引用后自动顺延
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MediaImage(
        @JsonProperty("image_id") String imageId,
        @JsonProperty("url") String url,
        @JsonProperty("file_name") String fileName,
        @JsonProperty("preview_url") String previewUrl,
        @JsonProperty("created_at") Long createdAt,
        @JsonProperty("expires_at") Long expiresAt
) {
}
