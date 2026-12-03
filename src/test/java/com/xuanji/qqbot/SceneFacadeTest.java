package com.xuanji.qqbot;

import com.xuanji.qqbot.event.GroupMessageCreate;
import com.xuanji.qqbot.model.message.User;
import com.xuanji.qqbot.test.FakeTransport;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SceneFacadeTest {

    @Test
    void groupAndC2cSendUseScenePaths() {
        FakeTransport fake = new FakeTransport()
                .withAccessToken()
                .respond("/v2/groups/G1/messages", "{\"id\":\"M1\"}")
                .respond("/v2/users/U1/messages", "{\"id\":\"M2\"}");
        try (Bot bot = Bot.builder().appId("1").appSecret("s").transport(fake).build()) {
            assertEquals("M1", bot.groups().send("G1", "hi").id());
            assertEquals("M2", bot.c2c().send("U1", "hello").id());
        }
        assertTrue(fake.requests().stream()
                .anyMatch(r -> "/v2/groups/G1/messages".equals(r.uri().getPath())));
        assertTrue(fake.requests().stream()
                .anyMatch(r -> "/v2/users/U1/messages".equals(r.uri().getPath())));
    }

    @Test
    void muteMembersPostsBatchPayload() {
        FakeTransport fake = new FakeTransport().withAccessToken();
        try (Bot bot = Bot.builder().appId("1").appSecret("s").transport(fake).build()) {
            int n = bot.groups().muteMembers("G1", List.of("A", "B"), Duration.ofMinutes(1));
            assertEquals(2, n);
        }
        var request = fake.last();
        assertEquals("/v2/groups/G1/restrict_chat_setting", request.uri().getPath());
        String body = new String(request.body(), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(body.contains("member_openid"));
        assertTrue(body.contains("\"A\""));
        assertTrue(body.contains("\"B\""));
    }

    @Test
    void muteMentionedExtractsUsers() {
        GroupMessageCreate msg = new GroupMessageCreate(
                "M1", null, "<@A> 禁言 1", "G1", "G1", null, "0", 0, null, null,
                List.of(new User("A", "张三", null, false, false, null, null, null, null, "A", "member", null)),
                null, null, "E1");
        FakeTransport fake = new FakeTransport().withAccessToken();
        try (Bot bot = Bot.builder().appId("1").appSecret("s").transport(fake).build()) {
            assertEquals(1, bot.groups().muteMentioned(msg, Duration.ofMinutes(1)));
        }
        assertTrue(new String(fake.last().body(), java.nio.charset.StandardCharsets.UTF_8)
                .contains("\"A\""));
    }
}
