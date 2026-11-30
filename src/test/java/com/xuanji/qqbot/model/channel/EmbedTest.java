package com.xuanji.qqbot.model.channel;

import com.xuanji.qqbot.json.Json;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Embed 消息体序列化：字段名必须与官方 {@code MessageEmbed} 一致
 * （{@code title} / {@code prompt} / {@code thumbnail.url} / {@code fields[].name}）。
 */
class EmbedTest {

    @Test
    void serializesToOfficialStructure() throws Exception {
        Embed embed = Embed.of("标题", "消息通知", "https://e.com/t.png",
                List.of("当前等级：黄金", "之前等级：白银"));
        String json = Json.mapper().writeValueAsString(embed);

        assertTrue(json.contains("\"title\":\"标题\""), json);
        assertTrue(json.contains("\"prompt\":\"消息通知\""), json);
        assertTrue(json.contains("\"thumbnail\":{\"url\":\"https://e.com/t.png\"}"), json);
        assertTrue(json.contains("\"fields\":[{\"name\":\"当前等级：黄金\"}"), json);
        assertTrue(json.contains("{\"name\":\"之前等级：白银\"}"), json);
    }

    @Test
    void omitsThumbnailWhenBlank() {
        Embed embed = Embed.of("标题", "提示", "  ", List.of("一行"));
        assertNull(embed.thumbnail(), "空白缩略图不应生成节点");
        assertEquals(1, embed.fields().size());
        assertEquals("一行", embed.fields().get(0).name());
    }

    @Test
    void simpleFactoryKeepsFieldsOnly() {
        Embed embed = Embed.of("标题", List.of("a", "b"));
        assertNull(embed.prompt());
        assertNull(embed.thumbnail());
        assertEquals(List.of("a", "b"), embed.fields().stream().map(Embed.Field::name).toList());
    }

    @Test
    void emptyFieldsAreAllowed() {
        Embed embed = Embed.of("标题", null);
        assertEquals(0, embed.fields().size());
    }
}
