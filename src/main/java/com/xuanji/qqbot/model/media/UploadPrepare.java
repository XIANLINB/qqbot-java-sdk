package com.xuanji.qqbot.model.media;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 富媒体预上传响应（upload_prepare）。
 * <p>
 * 两个 {@code block_size} 语义不同，不能混用：
 * <ul>
 *   <li>顶层 {@link #blockSize()} —— 客户端切片用的<b>固定</b>块大小（默认 5MB）；</li>
 *   <li>{@link UploadPart#blockSize()} —— <b>该分片自己的大小</b>，最后一片通常小于固定块大小
 *       （12MB 文件下发 5MB/5MB/2MB 三片）。</li>
 * </ul>
 * 因此分片在文件内的偏移只能用前缀累加得到，不能用「序号 × 该片大小」。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UploadPrepare(
        /** 上传任务 ID，合并与 part_finish 时回传 */
        @JsonProperty("upload_id") String uploadId,
        /** 固定分块大小（字节字符串，默认约 5MB），客户端按它切文件 */
        @JsonProperty("block_size") String blockSize,
        /** 分片列表（含预签名 URL） */
        @JsonProperty("parts") List<UploadPart> parts,
        /** 上传行为配置 */
        @JsonProperty("upload_config") UploadConfig uploadConfig
) {
    /**
     * @return block_size 解析为 long，失败用 5MB 默认
     */
    public long blockSizeBytes() {
        return parseLong(blockSize, 5L * 1024 * 1024);
    }

    /**
     * 某一分片自身的字节数。
     *
     * @param part 分片；null 时退回固定块大小
     * @return 该片大小；分片未带（或带了非法）block_size 时退回 {@link #blockSizeBytes()}
     */
    public long partSizeBytes(UploadPart part) {
        if (part == null) {
            return blockSizeBytes();
        }
        long size = parseLong(part.blockSize(), 0L);
        return size > 0 ? size : blockSizeBytes();
    }

    private static long parseLong(String v, long def) {
        if (v == null || v.isBlank()) {
            return def;
        }
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /**
     * 单个分片。
     *
     * @param index 分片序号，官方从 0 开始（实测响应可能从 1 开始）
     * @param presignedUrl PUT 目标
     * @param blockSize 本片大小（不是固定块大小）
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UploadPart(
            @JsonProperty("index") Integer index,
            @JsonProperty("presigned_url") String presignedUrl,
            @JsonProperty("block_size") String blockSize
    ) {
    }

    /**
     * 上传配置。
     *
     * @param concurrency 并发数
     * @param retryTimeout 重试超时秒
     * @param retryDelay 重试延迟秒
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UploadConfig(
            @JsonProperty("concurrency") Integer concurrency,
            @JsonProperty("retry_timeout") Integer retryTimeout,
            @JsonProperty("retry_delay") Integer retryDelay
    ) {
        /**
         * @return 并发数，默认 1，上限 8
         */
        public int concurrencyOrDefault() {
            return concurrency == null || concurrency < 1 ? 1 : Math.min(concurrency, 8);
        }
    }
}
