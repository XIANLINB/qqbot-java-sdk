package com.xuanji.qqbot.model.message;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkdownTagsTest {

    @Test
    void atLegacyForm() {
        assertEquals("<@MEM1>", MarkdownTags.at("MEM1"));
    }

    @Test
    void atUserNewForm() {
        assertEquals("<qqbot-at-user id=\"MEM1\" />", MarkdownTags.atUser("MEM1"));
    }

    @Test
    void atEveryone() {
        assertEquals("<qqbot-at-everyone />", MarkdownTags.atEveryone());
    }

    @Test
    void emptyOpenidRejected() {
        assertThrows(IllegalArgumentException.class, () -> MarkdownTags.at(" "));
        assertThrows(IllegalArgumentException.class, () -> MarkdownTags.atUser(null));
    }

    @Test
    void cmdEnterUrlEncoded() {
        assertEquals("<qqbot-cmd-enter text=\"%E7%AD%BE%E5%88%B0\" />", MarkdownTags.cmdEnter("签到"));
    }

    @Test
    void imageWithoutSize() {
        assertEquals("![图](https://a/b.png)", MarkdownImages.image("https://a/b.png", "图"));
    }

    @Test
    void imageWithSize() {
        assertEquals("![K线 #800px #400px](qqbot-media://image/v1/TOK)",
                MarkdownImages.image("qqbot-media://image/v1/TOK", "K线", 800, 400));
    }

    @Test
    void mediaRefDetected() {
        assertTrue(MarkdownImages.isMediaRef("qqbot-media://image/v1/TOK"));
        assertTrue(!MarkdownImages.isMediaRef("https://a/b.png"));
    }
}
