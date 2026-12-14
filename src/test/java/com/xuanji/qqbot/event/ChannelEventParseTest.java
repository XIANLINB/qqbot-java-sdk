package com.xuanji.qqbot.event;

import com.xuanji.qqbot.json.Json;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 频道域事件解析：AT_MESSAGE_CREATE / MESSAGE_CREATE / DIRECT_MESSAGE_CREATE 共用一个模型，
 * 类型来自信封 t（载荷里没有），删除事件单独一个模型。
 */
class ChannelEventParseTest {

    private static Event parse(String type, String json) throws Exception {
        return Events.parse(type, Json.mapper().readTree(json), "ENV1");
    }

    @Test
    void atMessageCreateIsParsed() throws Exception {
        Event e = parse(EventType.AT_MESSAGE_CREATE, """
                {"id":"MSG1","channel_id":"735171495","guild_id":"15858443518502423204",
                 "content":"<@!6771269244017454166> 你好","timestamp":"2026-11-30T20:30:00+08:00",
                 "author":{"id":"11254671736250490786","username":"Yolo.H","bot":false}}
                """);
        ChannelMessageEvent msg = assertInstanceOf(ChannelMessageEvent.class, e);
        assertEquals(EventType.AT_MESSAGE_CREATE, msg.type());
        assertEquals("ENV1", msg.eventId());
        assertEquals("MSG1", msg.messageId());
        assertEquals("735171495", msg.channelId());
        assertEquals("15858443518502423204", msg.guildId());
        assertEquals("<@!6771269244017454166> 你好", msg.content());
        assertEquals("11254671736250490786", msg.userId());
        assertFalse(msg.isDirectMessage());
        assertTrue(msg.mentions() == null || msg.mentions().isEmpty());
    }

    @Test
    void directMessageCreateIsFlagged() throws Exception {
        Event e = parse(EventType.DIRECT_MESSAGE_CREATE, """
                {"id":"DM1","channel_id":"dm_ch","guild_id":"dm_guild","content":"私信内容",
                 "direct_message":true,"author":{"id":"999","username":"某人"}}
                """);
        ChannelMessageEvent msg = assertInstanceOf(ChannelMessageEvent.class, e);
        assertEquals(EventType.DIRECT_MESSAGE_CREATE, msg.type());
        assertTrue(msg.isDirectMessage(), "直接由 direct_message 字段判定");
        assertEquals("dm_guild", msg.guildId());
        assertEquals("私信内容", msg.content());
    }

    @Test
    void messageDeleteIsParsed() throws Exception {
        Event e = parse(EventType.MESSAGE_DELETE, """
                {"id":"MSG1","channel_id":"735171495","guild_id":"15858443518502423204",
                 "op_user":{"id":"11254671736250490786","username":"Yolo.H"}}
                """);
        ChannelMessageDelete del = assertInstanceOf(ChannelMessageDelete.class, e);
        assertEquals("MSG1", del.messageId());
        assertEquals("735171495", del.channelId());
        assertEquals("11254671736250490786", del.opUser().id());
    }

    @Test
    void channelEventsMapToChannelIntents() {
        // 官方 intents：AT_MESSAGE_CREATE / PUBLIC_MESSAGE_DELETE 属公域 1<<30；
        // MESSAGE_CREATE / MESSAGE_DELETE 属私域 1<<9；私信属 DIRECT_MESSAGE 1<<12
        assertEquals(Intents.PUBLIC_GUILD_MESSAGES, EventCatalog.intentOf(EventType.AT_MESSAGE_CREATE));
        assertEquals(Intents.PUBLIC_GUILD_MESSAGES, EventCatalog.intentOf(EventType.PUBLIC_MESSAGE_DELETE));
        assertEquals(Intents.GUILD_MESSAGES, EventCatalog.intentOf(EventType.MESSAGE_CREATE));
        assertEquals(Intents.GUILD_MESSAGES, EventCatalog.intentOf(EventType.MESSAGE_DELETE));
        assertEquals(Intents.DIRECT_MESSAGE, EventCatalog.intentOf(EventType.DIRECT_MESSAGE_CREATE));
        assertEquals(Intents.DIRECT_MESSAGE, EventCatalog.intentOf(EventType.DIRECT_MESSAGE_DELETE));
        // 帖子里 @机器人 走论坛事件，需要 FORUMS_EVENT
        assertEquals(Intents.FORUMS_EVENT, EventCatalog.intentOf(EventType.FORUM_REPLY_CREATE));
    }

    @Test
    void forumReplyIsParsedWithIdsAndRaw() throws Exception {
        Event e = parse(EventType.FORUM_REPLY_CREATE, """
                {"guild_id":"15858443518502423204","channel_id":"735171487",
                 "author":{"id":"11254671736250490786","username":"Yolo.H"},
                 "thread":{"id":"T1"},"post":{"post_id":"P1","content":"帖子正文"},
                 "reply":{"reply_id":"R1","content":"<@!6771269244017454166> 你好"},
                 "timestamp":"2026-11-30T21:00:00+08:00"}
                """);
        ForumEvent forum = assertInstanceOf(ForumEvent.class, e);
        assertEquals("735171487", forum.channelId());
        assertEquals("T1", forum.threadId());
        assertEquals("P1", forum.postId());
        assertEquals("R1", forum.replyId());
        assertEquals("R1", forum.messageId());
        assertEquals("11254671736250490786", forum.userId());
        assertTrue(forum.raw().has("reply"), "保留原始报文供自取");
    }

    /**
     * 实测报文（帖子广场里 @机器人 发帖触发）：作者在 author_id、主题在 thread_info、
     * 标题/正文是 QQ 富文本 JSON 字符串。
     */
    @Test
    void realForumThreadPayloadIsParsed() throws Exception {
        Event e = parse(EventType.FORUM_THREAD_CREATE, """
                {"author_id":"11254671736250490786","channel_id":"735171487",
                 "guild_id":"15858443518502423204","thread_info":{
                   "content":"{\\"paragraphs\\":[{\\"elems\\":[{}],\\"props\\":{}},{\\"elems\\":[{\\"text\\":{\\"text\\":\\" 哈哈\\"},\\"type\\":1}],\\"props\\":{}},{\\"elems\\":[{\\"text\\":{\\"text\\":\\"\\ud83d\\ude03\\"},\\"type\\":1}],\\"props\\":{}}]}",
                   "date_time":"2026-11-30T20:46:33+08:00",
                   "thread_id":"31_B_1a700d6b09250a001441152186777027130X60",
                   "title":"{\\"paragraphs\\":[{\\"elems\\":[{\\"text\\":{\\"text\\":\\"@清璃 哈哈\\ud83d\\ude03\\"},\\"type\\":1}],\\"props\\":{}}]}"}}
                """);
        ForumEvent forum = assertInstanceOf(ForumEvent.class, e);
        assertEquals("735171487", forum.channelId());
        assertEquals("15858443518502423204", forum.guildId());
        assertEquals("11254671736250490786", forum.userId());
        assertEquals("31_B_1a700d6b09250a001441152186777027130X60", forum.threadId());
        assertEquals("@清璃 哈哈\uD83D\uDE03", forum.title(), "富文本标题应转成纯文本");
        assertEquals(" 哈哈\n\uD83D\uDE03", forum.content(), "多段落应逐行拼接");
        assertEquals("2026-11-30T20:46:33+08:00", forum.timestamp());
        assertNotNull(forum.titleRaw(), "原始富文本要保留");
        assertEquals(forum.threadId(), forum.messageId(), "主题事件没有消息 id 时回落到 thread_id");
    }

    /** 实测报文：帖子下评论触发 FORUM_POST_CREATE，thread_id 在 post_info 里。 */
    @Test
    void realForumPostPayloadIsParsed() throws Exception {
        Event e = parse(EventType.FORUM_POST_CREATE, """
                {"author_id":"11254671736250490786","channel_id":"735171487",
                 "guild_id":"15858443518502423204","post_info":{
                   "content":"{\\"paragraphs\\":[{\\"elems\\":[{}],\\"props\\":{}},{\\"elems\\":[{\\"text\\":{\\"text\\":\\" 你好\\"},\\"type\\":1}],\\"props\\":{}}]}",
                   "date_time":"2026-11-30T20:47:39+08:00",
                   "post_id":"c_68700d6b55bd04001441152186777027130X60",
                   "thread_id":"B_446e0d6b990c0f001441152186777027130X60"}}
                """);
        ForumEvent forum = assertInstanceOf(ForumEvent.class, e);
        assertEquals("735171487", forum.channelId());
        assertEquals("11254671736250490786", forum.userId());
        assertEquals("B_446e0d6b990c0f001441152186777027130X60", forum.threadId(),
                "帖子事件的 thread_id 在 post_info 内");
        assertEquals("c_68700d6b55bd04001441152186777027130X60", forum.postId());
        assertEquals(" 你好", forum.content());
        assertEquals(forum.postId(), forum.messageId());
        assertEquals("2026-11-30T20:47:39+08:00", forum.timestamp());
    }

    /** 官方文档形态：content / title 是数组（text_info / url_info / emoji_info）。 */
    @Test
    void docStyleArrayContentIsParsed() throws Exception {
        Event e = parse(EventType.FORUM_THREAD_CREATE, """
                {"guild_id":47129941624960822,"channel_id":1661124,"author_id":144115218182563108,
                 "thread_info":{"thread_id":"B_7c02cb615f8904001441152181825631080X60",
                   "title":[{"type":1,"text_info":{"text":"Test"}}],
                   "content":[{"type":1,"text_info":{"text":"tencent "}},
                              {"type":3,"url_info":{"url":"https://apple.com","display_text":"Apple"}},
                              {"type":4,"emoji_info":{"id":109,"type":"1"}}],
                   "date_time":"2021-12-30T15:17:34+08:00"}}
                """);
        ForumEvent forum = assertInstanceOf(ForumEvent.class, e);
        assertEquals("Test", forum.title());
        assertEquals("tencent Apple109", forum.content(), "文本/链接/表情都要拼出来");
        assertEquals("B_7c02cb615f8904001441152181825631080X60", forum.threadId());
        assertEquals("144115218182563108", forum.userId());
    }

    /** 帖子审核事件：没有 info 对象，字段全在顶层。 */
    @Test
    void forumAuditResultIsParsed() throws Exception {
        Event e = parse(EventType.FORUM_PUBLISH_AUDIT_RESULT, """
                {"guild_id":"1","channel_id":"2","author_id":"3","type":1,"result":0,"err_msg":"",
                 "thread_id":"T1","post_id":"P1","reply_id":"R1"}
                """);
        ForumEvent forum = assertInstanceOf(ForumEvent.class, e);
        assertEquals("T1", forum.threadId());
        assertEquals("P1", forum.postId());
        assertEquals("R1", forum.replyId());
        assertEquals("R1", forum.messageId());
    }

    /** 生命周期 / 成员 / 表态 / 音频 / 审核事件走通用模型。 */
    @Test
    void lifecycleMemberAndReactionEventsUseRawModel() throws Exception {
        ChannelRawEvent guild = assertInstanceOf(ChannelRawEvent.class,
                parse(EventType.GUILD_CREATE, """
                        {"id":"G1","name":"璇玑","op_user_id":"U0"}
                        """));
        assertEquals("G1", guild.guildId());
        assertEquals("U0", guild.authorId());
        assertTrue(guild.raw().has("name"));

        ChannelRawEvent member = assertInstanceOf(ChannelRawEvent.class,
                parse(EventType.GUILD_MEMBER_ADD, """
                        {"guild_id":"G1","user":{"id":"U1","username":"新人"},"joined_at":"2026-11-30T21:00:00+08:00"}
                        """));
        assertEquals("G1", member.guildId());
        assertEquals("U1", member.authorId(), "成员事件从 user.id 取");

        ChannelRawEvent reaction = assertInstanceOf(ChannelRawEvent.class,
                parse(EventType.MESSAGE_REACTION_ADD, """
                        {"guild_id":"G1","channel_id":"C1","user_id":"U2",
                         "target":{"id":"M1","type":0},"emoji":{"id":"4","type":"1"}}
                        """));
        assertEquals("C1", reaction.channelId());
        assertEquals("U2", reaction.authorId());
        assertEquals("M1", reaction.messageId(), "表态事件的目标消息 id");

        ChannelRawEvent audit = assertInstanceOf(ChannelRawEvent.class,
                parse(EventType.MESSAGE_AUDIT_PASS, "{\"guild_id\":\"G1\",\"channel_id\":\"C1\"}"));
        assertEquals("C1", audit.channelId());
        assertNull(audit.authorId());

        ChannelRawEvent auditedMessage = assertInstanceOf(ChannelRawEvent.class,
                parse(EventType.MESSAGE_AUDIT_PASS, """
                        {"guild_id":"G1","channel_id":"C1","message_id":"M_AUDIT",
                         "audit_id":"A1","audit_time":"2026-12-14T00:00:00+08:00"}
                        """));
        assertEquals("M_AUDIT", auditedMessage.messageId());
    }

    @Test
    void channelMessageCarriesSeqMemberAndRaw() throws Exception {
        ChannelMessageEvent event = assertInstanceOf(ChannelMessageEvent.class,
                parse(EventType.AT_MESSAGE_CREATE, """
                        {"id":"M1","channel_id":"C1","guild_id":"G1","content":"hi",
                         "timestamp":"2026-12-14T00:00:00+08:00","seq":42,
                         "author":{"id":"U1","username":"用户"},
                         "member":{"nick":"群昵称","joined_at":"2026-12-01T00:00:00+08:00",
                                   "roles":["R1"]},
                         "mentions":[{"id":"U2","username":"被@用户"}],
                         "extra_field":"kept"}
                        """));
        assertEquals(42, event.seq());
        assertEquals("群昵称", event.member().nick());
        assertEquals("kept", event.raw().path("extra_field").asText());
    }
}
