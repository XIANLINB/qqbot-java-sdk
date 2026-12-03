package com.xuanji.qqbot.util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PageIteratorTest {

    @Test
    void iteratesAllPages() {
        List<String> seen = new ArrayList<>();
        PageIterator<String> pages = new PageIterator<>(cursor -> switch (cursor == null ? "" : cursor) {
            case "" -> new Page<>(List.of("a", "b"), "2", true);
            case "2" -> new Page<>(List.of("c"), null, false);
            default -> Page.empty();
        });
        for (String s : pages) {
            seen.add(s);
        }
        assertEquals(List.of("a", "b", "c"), seen);
    }

    @Test
    void stopsWhenCursorDoesNotAdvance() {
        PageIterator<String> pages = new PageIterator<>(cursor ->
                new Page<>(List.of("x"), cursor, true));
        List<String> seen = new ArrayList<>();
        for (String s : pages) {
            seen.add(s);
        }
        assertEquals(List.of("x"), seen);
    }

    @Test
    void maxPagesGuardsInfiniteLoop() {
        PageIterator<String> pages = new PageIterator<>(cursor -> {
            String next = cursor == null ? "1" : String.valueOf(Integer.parseInt(cursor) + 1);
            return new Page<>(List.of(next), next, true);
        }, 3);
        assertThrows(IllegalStateException.class, () -> {
            for (String ignored : pages) {
                // consume
            }
        });
    }
}
