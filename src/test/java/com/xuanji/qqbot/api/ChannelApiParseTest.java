package com.xuanji.qqbot.api;

import com.xuanji.qqbot.http.ApiCall;
import com.xuanji.qqbot.http.Transport;
import com.xuanji.qqbot.model.channel.ChannelModels;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 频道域响应结构兼容性：平台对「列表」类接口的返回并不统一，
 * {@code /guilds/{id}/roles} 与 {@code /channels/{id}/pins} 都是包一层的对象。
 */
class ChannelApiParseTest {

    /** 固定返回「包一层」的结构。 */
    static final class ObjectWrapperTransport implements Transport {
        @Override
        public RawResponse exchange(RawRequest request) {
            String path = request.uri().getPath();
            String body = switch (path) {
                case "/guilds/G1/roles" -> """
                        {"guild_id":"G1","role_num_limit":"100","roles":[
                          {"id":"4","name":"频道主","color":4294917938,"hoist":1,"number":1,"member_limit":1}
                        ]}
                        """;
                case "/channels/C1/pins" ->
                        "{\"guild_id\":\"G1\",\"channel_id\":\"C1\",\"message_ids\":[\"m1\",\"m2\"]}";
                default -> "[]";
            };
            return new RawResponse(200, Map.of(), body.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static ChannelApi api(Transport t) {
        return new ChannelApi(new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T"));
    }

    @Test
    void rolesAreUnwrappedFromObject() {
        List<ChannelModels.Role> roles = api(new ObjectWrapperTransport()).roles("G1");
        assertEquals(1, roles.size());
        assertEquals("4", roles.get(0).id());
        assertEquals("频道主", roles.get(0).name());
    }

    @Test
    void pinsReturnMessageIds() {
        assertEquals(List.of("m1", "m2"), api(new ObjectWrapperTransport()).pins("C1"));
    }

    @Test
    void plainArraysStillWork() {
        ChannelApi api = api(new ObjectWrapperTransport());
        assertEquals(0, api.channels("G1").size());
    }
}
