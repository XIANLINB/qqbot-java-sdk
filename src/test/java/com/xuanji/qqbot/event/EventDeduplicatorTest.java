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

    private static Event sample(String msgId, String envelopeId) {
        return new GroupMessageCreate(
                msgId, null, "你好", "g", "g", null, "t", 0,
                null, null, null, null, null, envelopeId
        );
    }
}
