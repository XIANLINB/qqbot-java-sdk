package com.xuanji.qqbot.api;

import com.xuanji.qqbot.json.Json;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 分享链接响应解析：平台实测返回的是 {@code {"retcode":0,"data":{"url":...}}} 两层结构，
 * 与文档写的顶层 {@code url_link} 不一致，两种都要能取到。
 */
class ShareUrlLinkTest {

    @Test
    void parsesWrappedResponse() throws Exception {
        MenuPanelApi.ShareUrlLink link = Json.mapper().readValue(
                "{\"retcode\":0,\"msg\":\"success\",\"data\":{\"url\":\"https://bot.q.qq.com/s/x9nHlPNBxC\"}}",
                MenuPanelApi.ShareUrlLink.class);
        assertEquals("https://bot.q.qq.com/s/x9nHlPNBxC", link.url());
        assertEquals(0, link.retcode());
        assertEquals("success", link.msg());
        assertNull(link.urlLink(), "两层结构里没有顶层 url_link");
    }

    @Test
    void parsesFlatResponse() throws Exception {
        MenuPanelApi.ShareUrlLink link = Json.mapper().readValue(
                "{\"url_link\":\"https://bot.q.qq.com/s/flat\"}", MenuPanelApi.ShareUrlLink.class);
        assertEquals("https://bot.q.qq.com/s/flat", link.url());
        assertNull(link.retcode());
    }

    @Test
    void urlIsNullWhenNothingReturned() throws Exception {
        MenuPanelApi.ShareUrlLink link = Json.mapper().readValue(
                "{\"retcode\":0,\"msg\":\"success\",\"data\":{}}", MenuPanelApi.ShareUrlLink.class);
        assertNull(link.url());
    }
}
