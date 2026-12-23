package com.xuanji.qqbot.facade;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StreamTextChunkerTest {

    @Test
    void splitsAtNaturalNewlinesAndKeepsEveryChunkNewlineTerminated() {
        String markdown = "第一段\n第二段内容\n第三段\n第四段";
        List<String> chunks = StreamTextChunker.splitMarkdown(markdown, 12);

        assertTrue(chunks.size() > 1);
        for (String chunk : chunks) {
            assertTrue(chunk.endsWith("\n"), chunk);
            assertTrue(chunk.length() <= 12, chunk);
        }
        // 原文已有的换行会被保留；没有换行的最后一片再补一个协议换行。
        assertEquals(markdown + "\n", String.join("", chunks));
    }

    @Test
    void hardSplitsLongMarkdownLineWithNewline() {
        String markdown = "a".repeat(25);
        List<String> chunks = StreamTextChunker.splitMarkdown(markdown, 10);

        assertEquals(3, chunks.size());
        for (String chunk : chunks) {
            assertTrue(chunk.endsWith("\n"));
            assertTrue(chunk.length() <= 10);
        }
        // 无自然换行的长行按最大长度硬切，每一片都补协议换行。
        assertEquals("aaaaaaaaa\naaaaaaaaa\naaaaaaa\n", String.join("", chunks));
    }
}
