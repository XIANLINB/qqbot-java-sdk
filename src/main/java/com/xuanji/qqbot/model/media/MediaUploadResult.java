package com.xuanji.qqbot.model.media;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 素材上传结果。POST /v2/media-images/complete 返回。
 *
 * @param imageId    图片 ID，用于查询与删除
 * @param url        Markdown 引用链接 {@code qqbot-media://image/v1/<token>}
 * @param ttl        滑动有效期窗口（秒），默认 90 天
 * @param previewUrl 临时预览链接（短时效，勿持久化）
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MediaUploadResult(
        @JsonProperty("image_id") String imageId,
        @JsonProperty("url") String url,
        @JsonProperty("ttl") Long ttl,
        @JsonProperty("preview_url") String previewUrl
) {
}
