package com.xuanji.qqbot.api;

import com.xuanji.qqbot.http.ApiCall;
import com.xuanji.qqbot.http.Transport;
import com.xuanji.qqbot.model.user.UserInfo;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserApiTest {

    static final class FakeTransport implements Transport {
        final List<Transport.RawRequest> requests = new ArrayList<>();

        @Override
        public Transport.RawResponse exchange(Transport.RawRequest request) {
            requests.add(request);
            String body = """
                    {"union_openid":"UNION1","username":"小明",
                     "avatar":"https://q.example/a.png","allow_proactive_msg":false}
                    """;
            return new Transport.RawResponse(200, Map.of(), body.getBytes(StandardCharsets.UTF_8));
        }
    }

    @Test
    void parsesUserInfo() {
        FakeTransport t = new FakeTransport();
        UserApi api = new UserApi(new ApiCall(t, URI.create("https://api.bot.qq.com"), () -> "T"));
        UserInfo info = api.getUserInfo("U1");
        assertEquals("/v2/users/U1/info", t.requests.get(0).uri().getPath());
        assertEquals("GET", t.requests.get(0).method());
        assertEquals("小明", info.username());
        assertEquals("UNION1", info.unionOpenid());
        assertFalse(info.allowProactive());
    }

    @Test
    void missingFlagMeansAllowed() {
        UserInfo info = new UserInfo(null, "a", null, null);
        assertTrue(info.allowProactive());
    }
}
