package com.xuanji.qqbot.test;

import com.xuanji.qqbot.Bot;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 随主 jar 发布的测试工具（{@code com.xuanji.qqbot.test}）自检：
 * 接入方不需要真实机器人就能写契约测试。
 */
class FakeTransportTest {

    @Test
    void botRunsOnFakeTransport() {
        FakeTransport fake = new FakeTransport()
                .withAccessToken()
                .respond("/users/@me", "{\"id\":\"BOT1\",\"username\":\"测试机器人\"}");
        Bot bot = Bot.builder().appId("1").appSecret("s").transport(fake).build();

        assertEquals("BOT1", bot.getBotInfo().id());
        assertEquals("/users/@me", fake.last().uri().getPath());
        // token 获取不算业务请求
        assertEquals(1, fake.apiRequests().size());
    }

    @Test
    void dynamicResponseSeesTheRequest() {
        FakeTransport fake = new FakeTransport()
                .withAccessToken()
                .respond("/v2/groups/G1/messages", r -> "{\"id\":\"M-" + r.uri().getPath().length() + "\"}");
        Bot bot = Bot.builder().appId("1").appSecret("s").transport(fake).build();

        assertEquals("M-22", bot.proactiveMsgGroup("G1", "hi").id());
    }

    /** 预签名直传 PUT 也会被拦截，媒体链路可离线断言。 */
    @Test
    void presignedPutIsIntercepted() {
        FakeTransport fake = new FakeTransport()
                .withAccessToken()
                .respond("/v2/media-images/prepare",
                        "{\"upload_id\":\"UP1\",\"presigned_url\":\"http://cdn.test/x\"}")
                .respond("/v2/media-images/complete", "{\"image_id\":\"IMG1\"}");
        Bot bot = Bot.builder().appId("1").appSecret("s").transport(fake).build();

        assertNotNull(bot.mediaLibrary().upload(new byte[]{1, 2, 3}, "a.png"));
        assertEquals(1, fake.putRequests().size());
        assertEquals("http://cdn.test/x", fake.putRequests().get(0).uri().toString());
        assertEquals(3, fake.putRequests().get(0).body().length);
    }

    @Test
    void clearResetsRecord() {
        FakeTransport fake = new FakeTransport().withAccessToken();
        Bot bot = Bot.builder().appId("1").appSecret("s").transport(fake).build();
        bot.getBotInfo();
        assertTrue(fake.requests().size() > 0);
        fake.clear();
        assertEquals(List.of(), fake.requests());
    }

    @Test
    void fixturesLoadFromClasspath() throws Exception {
        String raw = PayloadFixtures.read("/fixtures/guild-roles-wrapped.json");
        assertTrue(raw.contains("\"roles\""));
        assertEquals("4", PayloadFixtures.json("/fixtures/guild-roles-wrapped.json")
                .get("roles").get(0).get("id").asText());
    }

    @Test
    void fixturesLoadFromFileSystem() throws Exception {
        var tmp = java.nio.file.Files.createTempFile("fixture", ".json");
        java.nio.file.Files.writeString(tmp, "{\"a\":1}");
        try {
            assertEquals(1, PayloadFixtures.json(tmp.toString()).get("a").asInt());
        } finally {
            java.nio.file.Files.deleteIfExists(tmp);
        }
    }

    @Test
    void missingFixtureFailsFast() {
        assertThrows(IllegalStateException.class, () -> PayloadFixtures.read("/fixtures/nope.json"));
    }
}
