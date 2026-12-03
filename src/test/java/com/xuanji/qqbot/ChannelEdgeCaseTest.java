package com.xuanji.qqbot;

import com.xuanji.qqbot.event.AudioChannelMemberEvent;
import com.xuanji.qqbot.event.Event;
import com.xuanji.qqbot.event.EventCatalog;
import com.xuanji.qqbot.event.EventType;
import com.xuanji.qqbot.event.Events;
import com.xuanji.qqbot.json.Json;
import com.xuanji.qqbot.test.FakeTransport;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelEdgeCaseTest {

    @Test
    void createsDmWithSourceGuildAndParsesDms() {
        FakeTransport fake = new FakeTransport().withAccessToken()
                .respond("/users/@me/dms",
                        "{\"guild_id\":\"D1\",\"channel_id\":\"C1\",\"create_time\":\"1\"}");
        try (Bot bot = Bot.builder().appId("1").appSecret("s").transport(fake).build()) {
            var dms = bot.dm().create("U1", "G1");
            assertEquals("D1", dms.guildId());
            assertEquals("C1", dms.channelId());
        }
        String body = new String(fake.last().body(), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(body.contains("\"source_guild_id\":\"G1\""));
    }

    @Test
    void recallsDmAndChannelMessageWithHidetip() {
        FakeTransport fake = new FakeTransport().withAccessToken();
        try (Bot bot = Bot.builder().appId("1").appSecret("s").transport(fake).build()) {
            bot.dm().recall("D1", "M1", true);
            assertEquals("DELETE", fake.last().method());
            assertTrue(fake.last().uri().getQuery().contains("hidetip=true"));

            bot.channels().recall("C1", "M2", true);
            assertTrue(fake.last().uri().getQuery().contains("hidetip=true"));
        }
    }

    @Test
    void readsOnlineNumsAndRoleMembers() {
        FakeTransport fake = new FakeTransport().withAccessToken()
                .respond("/channels/C1/online_nums", "{\"online_nums\":3}")
                .respond("/guilds/G1/roles/R1/members",
                        "{\"data\":[{\"nick\":\"n\",\"joined_at\":\"0\"}],\"next\":\"N1\"}");
        try (Bot bot = Bot.builder().appId("1").appSecret("s").transport(fake).build()) {
            assertEquals(3, bot.channels().onlineNums("C1"));
            var page = bot.channels().roleMembers("G1", "R1", "0", 10);
            assertEquals(1, page.data().size());
            assertEquals("N1", page.next());
        }
    }

    @Test
    void parsesAudioMemberEventsAndCatalog() throws Exception {
        Event event = Events.parse(EventType.AUDIO_OR_LIVE_CHANNEL_MEMBER_ENTER,
                Json.mapper().readTree("{\"guild_id\":\"G1\",\"channel_id\":\"C1\","
                        + "\"channel_type\":2,\"user_id\":\"U1\"}"), "E1");
        AudioChannelMemberEvent audio = assertInstanceOf(AudioChannelMemberEvent.class, event);
        assertEquals("G1", audio.guildId());
        assertEquals(2, audio.channelType());
        assertEquals("U1", audio.userId());

        assertTrue(EventCatalog.all().stream()
                .anyMatch(d -> d.type().equals(EventType.AUDIO_OR_LIVE_CHANNEL_MEMBER_EXIT)));
    }
}
