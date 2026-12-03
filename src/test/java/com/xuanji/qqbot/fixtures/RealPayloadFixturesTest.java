package com.xuanji.qqbot.fixtures;

import com.xuanji.qqbot.api.ChannelApi;
import com.xuanji.qqbot.api.GroupAdminApi;
import com.xuanji.qqbot.api.MediaLibraryApi;
import com.xuanji.qqbot.api.MenuPanelApi;
import com.xuanji.qqbot.event.Events;
import com.xuanji.qqbot.event.EventType;
import com.xuanji.qqbot.event.ForumEvent;
import com.xuanji.qqbot.http.ApiCall;
import com.xuanji.qqbot.http.Transport;
import com.xuanji.qqbot.json.Json;
import com.xuanji.qqbot.model.channel.ChannelModels;
import com.xuanji.qqbot.model.group.GroupBotState;
import com.xuanji.qqbot.model.group.JoinRequestPage;
import com.xuanji.qqbot.model.media.MediaImagePage;
import com.xuanji.qqbot.model.media.UploadPrepare;
import com.xuanji.qqbot.model.panel.PanelModels;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 真实报文回归测试。
 * <p>
 * {@code src/test/resources/fixtures/} 里的每一份都是真机联调抓到的<b>平台原始响应</b>
 * （超长的 URL / token 做了截断，字段名与结构保持原样）。
 * <p>
 * 为什么要有这批测试：平台文档与实际返回经常不一致（分享链接包一层 {@code data}、
 * 身份组包一层 {@code roles}、精华消息给 {@code message_ids}、论坛富文本是字符串化的
 * paragraphs、分片序号从 1 开始…）。离线契约测试只校验「请求打到哪个路径」，
 * 这里校验「响应能不能被正确解析」——这两件事都对，接口才算真正可用。
 * <p>
 * 新发现平台结构异常时：把原始报文存进 fixtures/，在这里加一条断言。
 */
class RealPayloadFixturesTest {

    /** 假传输：任何请求都回 fixture 内容。 */
    private static final class FixtureTransport implements Transport {
        private final byte[] body;

        FixtureTransport(String fixture) throws IOException {
            this.body = load(fixture).getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public RawResponse exchange(RawRequest request) {
            return new RawResponse(200, Map.of(), body);
        }
    }

    private static String load(String fixture) throws IOException {
        try (InputStream in = RealPayloadFixturesTest.class.getResourceAsStream("/fixtures/" + fixture)) {
            if (in == null) {
                throw new IOException("fixture 不存在: " + fixture);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static ApiCall call(String fixture) throws IOException {
        return new ApiCall(new FixtureTransport(fixture),
                URI.create("https://api.bot.qq.com"), () -> "T");
    }

    /** 分享链接实际返回 {@code {"retcode":0,"data":{"url":…}}}，不是文档说的顶层 url_link。 */
    @Test
    void shareUrlLinkIsUnwrapped() throws Exception {
        MenuPanelApi.ShareUrlLink link = new MenuPanelApi(call("share-url-link-wrapped.json"))
                .generateShareUrl();
        assertEquals("https://bot.q.qq.com/s/x9tXuXzzKU", link.url());
        assertEquals(0, link.retcode());
    }

    /** 频道身份组实际返回 {"roles":[…]} 包装，不是数组。 */
    @Test
    void guildRolesAreUnwrapped() throws Exception {
        List<ChannelModels.Role> roles = new ChannelApi(call("guild-roles-wrapped.json")).roles("G1");
        assertEquals(3, roles.size());
        assertEquals("频道主", roles.get(0).name());
        assertEquals("4", roles.get(0).id());
    }

    /** 精华消息实际返回 {"message_ids":[…]}，且只有 id 没有消息体。 */
    @Test
    void pinsAreMessageIdsNotMessages() throws Exception {
        List<String> pins = new ChannelApi(call("pins-message-ids.json")).pins("C1");
        assertEquals(List.of("M1", "M2"), pins);
    }

    /** 素材列表：total 是字符串，images 里带 created_at/expires_at 字符串。 */
    @Test
    void mediaImagePageIsParsed() throws Exception {
        MediaImagePage page = new MediaLibraryApi(call("media-image-page.json")).list(null);
        assertEquals(1L, page.total());
        assertEquals(1, page.images().size());
        assertEquals("102915166_71e4609ecf32ba46", page.images().get(0).imageId());
        assertEquals("d3Sy6bGWuqbMj11.jpeg", page.images().get(0).fileName());
    }

    /** 机器人群状态：allow_proactive_msg 决定主动消息是否可用。 */
    @Test
    void groupBotStateIsParsed() throws Exception {
        GroupBotState state = new GroupAdminApi(call("group-bot-state.json")).getBotState("B0E1");
        assertEquals("admin", state.memberRole());
        assertEquals("only_mention", state.recvMsgSetting());
        assertEquals(Boolean.TRUE, state.allowProactiveMsg());
    }

    /** 频道消息响应：id / seq_in_channel 等字段名与群聊不同。 */
    @Test
    void channelMessageResponseIsParsed() throws Exception {
        ChannelModels.ChannelMessage msg = new ChannelApi(call("channel-message-send.json"))
                .sendText("C1", "x", null);
        assertEquals("08cc9a97fcf3a5b9d7e501109fe38688ccdfa35f380548b7f2b5d806", msg.id());
        assertEquals("53637461796041119", msg.channelId());
    }

    /** 入群申请：list + next_cursor 的分页结构。 */
    @Test
    void joinRequestPageIsParsed() throws Exception {
        JoinRequestPage page = new GroupAdminApi(call("group-join-requests.json"))
                .listJoinRequests("G1", null, 10);
        assertEquals(1, page.list().size());
        assertEquals("JR1", page.list().get(0).joinRequestId());
        assertEquals("tester", page.list().get(0).username());
        assertTrue(page.list().get(0).isSelfApply());
        assertEquals("next-page", page.nextCursor());
    }

    /** 指令面板：只有 is_end 也要能解析。 */
    @Test
    void panelPageIsParsed() throws Exception {
        PanelModels.PanelPage page = new MenuPanelApi(call("panel-page.json"))
                .listPanels("group", null, 10);
        assertEquals(Boolean.TRUE, page.isEnd());
    }

    /** 论坛主题事件（实测）：标题与正文是字符串化的 paragraphs，需要转纯文本。 */
    @Test
    void forumThreadParagraphsAreParsed() throws Exception {
        var node = Json.mapper().readTree(load("forum-thread-paragraphs.json"));
        ForumEvent forum = (ForumEvent) Events.parse(EventType.FORUM_THREAD_CREATE,
                node.get("d"), node.get("id").asText());
        assertNotNull(forum);
        assertEquals("@清璃 哈哈", forum.title());
        assertEquals(" 哈哈", forum.content());
        assertEquals("31_B_1a700d6b09250a001441152186777027130X60", forum.threadId());
        assertEquals("11254671736250490786", forum.authorId());
    }

    /** 论坛帖子事件（实测）：thread_id 在 post_info 里。 */
    @Test
    void forumPostParagraphsAreParsed() throws Exception {
        var node = Json.mapper().readTree(load("forum-post-paragraphs.json"));
        ForumEvent forum = (ForumEvent) Events.parse(EventType.FORUM_POST_CREATE,
                node.get("d"), node.get("id").asText());
        assertNotNull(forum);
        assertEquals("B_446e0d6b990c0f001441152186777027130X60", forum.threadId());
        assertEquals("c_68700d6b55bd04001441152186777027130X60", forum.postId());
        assertEquals(" 你好", forum.content());
    }

    /** 论坛主题事件（官方文档形态）：标题与正文是数组结构。 */
    @Test
    void forumThreadDocArrayIsParsed() throws Exception {
        var node = Json.mapper().readTree(load("forum-thread-doc-array.json"));
        ForumEvent forum = (ForumEvent) Events.parse(EventType.FORUM_THREAD_CREATE,
                node, "ENV");
        assertNotNull(forum);
        assertEquals("Test", forum.title());
        assertEquals("tencent Apple109", forum.content());
    }

    /**
     * 分片上传准备（实测）：parts[].index 从 1 开始。
     * <p>
     * 这里断言「字段原样保留」；按 index 算偏移导致唯一分片被跳过的回归，
     * 由 {@code MediaApiTest.uploadBase64GoesThroughChunkedFlow} 覆盖。
     */
    @Test
    void chunkedPrepareKeepsOneBasedIndex() throws Exception {
        var node = Json.mapper().readTree(load("chunked-prepare-1based.json"));
        UploadPrepare prepare = Json.mapper().treeToValue(node, UploadPrepare.class);
        assertEquals("upload_1796043695257071591_314730", prepare.uploadId());
        assertEquals(1, prepare.parts().get(0).index(), "平台返回的 part_index 是 1 起始");
        assertEquals(70L, prepare.blockSizeBytes());
        assertFalse(prepare.parts().get(0).presignedUrl().isBlank());
    }
}
