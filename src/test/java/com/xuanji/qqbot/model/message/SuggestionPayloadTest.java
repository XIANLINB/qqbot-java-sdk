package com.xuanji.qqbot.model.message;

import com.fasterxml.jackson.databind.JsonNode;
import com.xuanji.qqbot.json.Json;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SuggestionPayloadTest {

    @Test
    void postMessageSerializesSuggestPromptAndPreservesItAcrossReplies() throws Exception {
        PostMessage message = PostMessage.text("你好")
                .withSuggestPrompt(SuggestPrompt.list("继续", "换个说法", "举个例子"))
                .reply("M1", 2);

        JsonNode json = Json.mapper().readTree(Json.mapper().writeValueAsString(message));

        assertEquals("你好", json.path("content").asText());
        assertEquals("M1", json.path("msg_id").asText());
        assertEquals(2, json.path("msg_seq").asInt());
        assertEquals(3, json.path("suggest_prompt").size());
        assertEquals("继续", json.path("suggest_prompt").get(0).path("text").asText());
    }

    @Test
    void suggestPromptLimitsAndMessageTypeAreValidated() {
        assertThrows(IllegalArgumentException.class,
                () -> SuggestPrompt.of(" ".repeat(1)));
        assertThrows(IllegalArgumentException.class,
                () -> SuggestPrompt.of("字".repeat(SuggestPrompt.MAX_TEXT_CODE_POINTS + 1)));
        assertEquals("字".repeat(SuggestPrompt.MAX_TEXT_CODE_POINTS),
                SuggestPrompt.of("字".repeat(SuggestPrompt.MAX_TEXT_CODE_POINTS)).text());
        assertThrows(IllegalArgumentException.class,
                () -> PostMessage.text("x").withSuggestions("1", "2", "3", "4"));
        assertThrows(IllegalArgumentException.class,
                () -> PostMessage.media("file-info").withSuggestions("建议"));
        assertFalse(PostMessage.text("x").withSuggestPrompt(List.of()).toString().contains("suggest_prompt"));
    }

    @Test
    void streamCompletedMessageCarriesSuggestionsButGeneratingDoesNot() throws Exception {
        StreamMessage completed = StreamMessage.finishWithSuggestions(
                "S1", 2, "", StreamMessage.CONTENT_MARKDOWN, "M1", 3,
                SuggestPrompt.list("继续", "总结"));

        JsonNode json = Json.mapper().readTree(Json.mapper().writeValueAsString(completed));

        assertEquals(20, json.path("input_state").asInt());
        assertEquals("append", json.path("input_mode").asText());
        assertEquals(3, json.path("msg_seq").asInt());
        assertEquals(2, json.path("suggest_prompt").size());
        assertFalse(completed.withEventId("EV1").suggestPrompt().isEmpty());

        StreamMessage generating = StreamMessage.suggestionsGenerating(
                "S1", 3, StreamMessage.CONTENT_MARKDOWN, "M1", 4);
        assertEquals(11, generating.inputState());
        assertTrue(Json.mapper().writeValueAsString(generating).contains("input_state"));
        assertThrows(IllegalArgumentException.class,
                () -> StreamMessage.append("S1", 2, "x", StreamMessage.CONTENT_MARKDOWN, "M1", 3)
                        .withSuggestions(SuggestPrompt.list("继续")));
    }
}
