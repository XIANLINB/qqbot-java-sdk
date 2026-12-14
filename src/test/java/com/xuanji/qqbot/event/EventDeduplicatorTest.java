package com.xuanji.qqbot.event;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventDeduplicatorTest {

    @Test
    void dropsDuplicateByMessageId() {
        EventDeduplicator d = new EventDeduplicator();
        Event e1 = sample("MSG1", "ENV1");
        assertFalse(d.isDuplicate(e1));
        // 同 msgId 不同信封 id（典型重复推送）
        assertTrue(d.isDuplicate(sample("MSG1", "ENV2")));
        assertTrue(d.isDuplicate(sample("MSG1", "ENV3")));
    }

    @Test
    void differentMessagesOk() {
        EventDeduplicator d = new EventDeduplicator();
        assertFalse(d.isDuplicate(sample("A", "1")));
        assertFalse(d.isDuplicate(sample("B", "2")));
    }

    @Test
    void usesEnvelopeIdWhenNoMessageId() {
        EventDeduplicator d = new EventDeduplicator();
        Event join = new GroupAddRobot("G1", null, null, "OP", 0L, "ENV-JOIN");
        assertFalse(d.isDuplicate(join));
        assertTrue(d.isDuplicate(new GroupAddRobot("G1", null, null, "OP", 0L, "ENV-JOIN")));
    }

    @Test
    void differentEventTypesOnSameMessageAreNotDuplicates() {
        EventDeduplicator d = new EventDeduplicator();
        ChannelMessageEvent create = new ChannelMessageEvent("MESSAGE_CREATE", "E1", "M1", "C1", "G1",
                "hi", null, "t", false, null);
        ChannelRawEvent reaction = new ChannelRawEvent("MESSAGE_REACTION_ADD", "E2", "G1", "C1", "U1", "M1", null);
        ChannelMessageDelete delete = new ChannelMessageDelete("MESSAGE_DELETE", "E3", "M1", "C1", "G1", null);

        assertFalse(d.isDuplicate(create));
        assertFalse(d.isDuplicate(reaction), "表情表态不能被消息事件误判为重复");
        assertFalse(d.isDuplicate(delete), "消息删除不能被消息事件误判为重复");
        assertTrue(d.isDuplicate(reaction), "同类型同 id 仍应去重");
    }

    @Test
    void supportsExternalDedupStore() {
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        DedupStore store = (key, now, ttl) -> calls.incrementAndGet() == 1;
        EventDeduplicator d = new EventDeduplicator(store);
        assertFalse(d.isDuplicate(sample("MSG-EXT", "ENV")));
        assertTrue(d.isDuplicate(sample("MSG-EXT", "ENV2")));
        assertEquals(2, calls.get());
    }

    /** Redis 故障不能变成「事件被丢弃」：降级到本地内存表，事件照常放行。 */
    @Test
    void externalStoreFailureFallsBackToLocalDedup() {
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        DedupStore broken = (key, now, ttl) -> {
            calls.incrementAndGet();
            throw new IllegalStateException("redis down");
        };
        EventDeduplicator d = new EventDeduplicator(broken);

        assertFalse(d.isDuplicate(sample("MSG-DOWN", "E1")), "外部存储故障时事件必须放行");
        assertTrue(d.isDuplicate(sample("MSG-DOWN", "E2")), "降级后本地仍应拦住同一实例内的重复推送");
        assertEquals(2, calls.get(), "每次都应先尝试外部存储");
    }

    /** 表态事件：同一目标消息上不同用户/不同表情的操作是独立事件，不能被去重吃掉。 */
    @Test
    void reactionsOnSameMessageFromDifferentAuthorsOrEmojiAreNotDuplicates() throws Exception {
        EventDeduplicator d = new EventDeduplicator();
        var like = com.xuanji.qqbot.json.Json.mapper().readTree("{\"emoji\":{\"id\":\"4\"}}");
        var heart = com.xuanji.qqbot.json.Json.mapper().readTree("{\"emoji\":{\"id\":\"5\"}}");
        ChannelRawEvent alice = new ChannelRawEvent("MESSAGE_REACTION_ADD", "E1", "G1", "C1", "U1", "M1", like);
        ChannelRawEvent bob = new ChannelRawEvent("MESSAGE_REACTION_ADD", "E2", "G1", "C1", "U2", "M1", like);
        ChannelRawEvent aliceRemove = new ChannelRawEvent("MESSAGE_REACTION_REMOVE", "E3", "G1", "C1", "U1", "M1", like);

        assertFalse(d.isDuplicate(alice));
        assertFalse(d.isDuplicate(bob), "不同用户对同一条消息的表态必须各自处理");
        assertFalse(d.isDuplicate(aliceRemove), "取消表态与表态是不同事件");
        assertFalse(d.isDuplicate(new ChannelRawEvent("MESSAGE_REACTION_ADD", "E4", "G1", "C1", "U1", "M1", heart)),
                "同一用户对同一消息的不同表情是不同事件");
        assertTrue(d.isDuplicate(new ChannelRawEvent("MESSAGE_REACTION_ADD", "E5", "G1", "C1", "U1", "M1", like)),
                "同一用户对同一消息的同一表情重复推送仍应去重");
    }

    /** 论坛帖子更新：同一 thread_id 会被多次修改，必须按信封 event_id 去重。 */
    @Test
    void forumThreadUpdateUsesEventIdInsteadOfThreadId() {
        EventDeduplicator d = new EventDeduplicator();
        assertFalse(d.isDuplicate(forumThreadUpdate("E1")));
        assertFalse(d.isDuplicate(forumThreadUpdate("E2")), "同一帖子的第二次修改不能当成重复");
        assertTrue(d.isDuplicate(forumThreadUpdate("E1")), "同一个信封重推仍应去重");
    }

    private static ForumEvent forumThreadUpdate(String envelopeId) {
        return new ForumEvent("FORUM_THREAD_UPDATE", envelopeId, "G1", "C1", "U1",
                "THREAD1", null, null, "t", "c", "0", null, null, null);
    }

    private static Event sample(String msgId, String envelopeId) {
        return new GroupMessageCreate(
                msgId, null, "你好", "g", "g", null, "t", 0,
                null, null, null, null, null, envelopeId
        );
    }
}
