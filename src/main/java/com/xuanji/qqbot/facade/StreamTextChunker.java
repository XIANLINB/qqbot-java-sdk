package com.xuanji.qqbot.facade;

import java.util.ArrayList;
import java.util.List;

/**
 * 流式 Markdown 分片器。
 * <p>
 * 官方错误码 {@code 40034017} 要求流式 Markdown 分片以换行结尾。这里的实现优先在
 * 已有换行处切分；没有可用换行时为该分片补一个换行，保证每个分片都以 {@code \n} 结束。
 * 新增的换行是协议分隔符，可能改变原 Markdown 的换行数量。
 */
final class StreamTextChunker {
    private StreamTextChunker() {
    }

    /**
     * @param markdown 完整 Markdown
     * @param maxChars 单帧最大字符数
     * @return 以换行结尾的分片；空文本返回一个空串
     */
    static List<String> splitMarkdown(String markdown, int maxChars) {
        if (markdown == null || markdown.isEmpty()) {
            return List.of("");
        }
        int limit = Math.max(2, maxChars);
        List<String> chunks = new ArrayList<>();
        int pos = 0;
        while (pos < markdown.length()) {
            int maxEnd = Math.min(markdown.length(), pos + limit);
            int newline = markdown.lastIndexOf('\n', Math.max(pos, maxEnd - 1));
            int end;
            if (newline >= pos && newline < markdown.length()) {
                end = newline + 1;
            } else {
                end = Math.min(markdown.length(), pos + limit - 1);
                if (end > pos && end < markdown.length()
                        && Character.isHighSurrogate(markdown.charAt(end - 1))) {
                    end--;
                }
                if (end <= pos) {
                    end = Math.min(markdown.length(), pos + 1);
                }
            }
            String chunk = markdown.substring(pos, end);
            if (!chunk.endsWith("\n")) {
                chunk = chunk + "\n";
            }
            chunks.add(chunk);
            pos = end;
        }
        return chunks;
    }
}
