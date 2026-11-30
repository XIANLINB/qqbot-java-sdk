package com.xuanji.qqbot.model.message;

/**
 * Markdown 图片语法构建：{@code ![说明 #宽px #高px](url)}。
 * <p>
 * url 支持三类：
 * <ul>
 *   <li>公网图片地址（发送时由平台下载转存）</li>
 *   <li>素材管理引用 {@code qqbot-media://image/v1/<token>}（见 {@code MediaLibraryApi}）</li>
 *   <li>富媒体上传得到的公网地址</li>
 * </ul>
 * 宽高可选，不传则由客户端按比例展示。
 */
public final class MarkdownImages {
    /** 素材管理引用前缀 */
    public static final String MEDIA_SCHEME = "qqbot-media://";

    private MarkdownImages() {
    }

    /**
     * 图片（不指定尺寸）。
     *
     * @param url 图片地址，可为 {@code qqbot-media://} 引用
     * @param alt 图片说明（客户端展示的替代文本）
     * @return Markdown 片段
     */
    public static String image(String url, String alt) {
        return image(url, alt, 0, 0);
    }

    /**
     * 图片（指定尺寸）。
     *
     * @param url      图片地址，可为 {@code qqbot-media://} 引用
     * @param alt      图片说明
     * @param widthPx  宽度（像素），&lt;=0 表示不指定
     * @param heightPx 高度（像素），&lt;=0 表示不指定
     * @return Markdown 片段
     */
    public static String image(String url, String alt, int widthPx, int heightPx) {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("图片地址不能为空");
        }
        StringBuilder sb = new StringBuilder("![");
        sb.append(alt == null ? "" : alt);
        if (widthPx > 0) {
            sb.append(" #").append(widthPx).append("px");
        }
        if (heightPx > 0) {
            sb.append(" #").append(heightPx).append("px");
        }
        return sb.append("](").append(url.trim()).append(')').toString();
    }

    /**
     * 素材管理引用是否为平台托管链接。
     *
     * @param url 图片地址
     * @return true 表示 {@code qqbot-media://} 引用
     */
    public static boolean isMediaRef(String url) {
        return url != null && url.startsWith(MEDIA_SCHEME);
    }
}
