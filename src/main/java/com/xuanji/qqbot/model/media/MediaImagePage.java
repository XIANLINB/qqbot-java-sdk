package com.xuanji.qqbot.model.media;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 素材图片分页。GET /v2/media-images 返回。
 *
 * @param images     当前页图片
 * @param nextCursor 下一页游标，空表示已到末页
 * @param total      当前有效图片总数（与 100 张上限同一口径）
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MediaImagePage(
        @JsonProperty("images") List<MediaImage> images,
        @JsonProperty("next_cursor") String nextCursor,
        @JsonProperty("total") Long total
) {
    /**
     * @return 是否有下一页
     */
    public boolean hasMore() {
        return nextCursor != null && !nextCursor.isBlank();
    }
}
