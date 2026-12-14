package com.xuanji.qqbot.model.message;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 流式帧构造：input_mode 与 input_state 相互独立，结束片也必须落在合法模式上。
 */
class StreamMessageTest {

    @Test
    void firstIsReplaceGenerating() {
        StreamMessage m = StreamMessage.first("hi", StreamMessage.CONTENT_MARKDOWN, "M1", null);
        assertEquals(StreamMessage.MODE_REPLACE, m.inputMode());
        assertEquals(StreamMessage.STATE_GENERATING, m.inputState());
        assertEquals(0, m.index());
        assertEquals("hi", m.contentRaw());
        assertEquals(1, m.msgSeq());
        assertNull(m.streamMsgId());
    }

    @Test
    void appendCarriesIncrementOnly() {
        StreamMessage m = StreamMessage.append("S1", 3, "tail", StreamMessage.CONTENT_MARKDOWN, "M1", 1);
        assertEquals(StreamMessage.MODE_APPEND, m.inputMode());
        assertEquals(StreamMessage.STATE_GENERATING, m.inputState());
        assertEquals(3, m.index());
        assertEquals("tail", m.contentRaw());
        assertEquals("S1", m.streamMsgId());
    }

    /** 结束片可以走 append：content_raw 只是最后一段增量，允许空串。 */
    @Test
    void finishAppendKeepsIncrementalSemantics() {
        StreamMessage m = StreamMessage.finishAppend("S1", 2, "", StreamMessage.CONTENT_MARKDOWN, "M1", 1);
        assertEquals(StreamMessage.MODE_APPEND, m.inputMode());
        assertEquals(StreamMessage.STATE_FINISHED, m.inputState());
        assertEquals(2, m.index());
        assertEquals("", m.contentRaw());

        StreamMessage withTail = StreamMessage.finishAppend("S1", 2, "ok",
                StreamMessage.CONTENT_MARKDOWN, "M1", 1);
        assertEquals("ok", withTail.contentRaw());
    }

    /** 结束片也可以走 replace：content_raw 必须是全量（前缀约束由调用方保证）。 */
    @Test
    void finishReplaceCarriesFullText() {
        StreamMessage m = StreamMessage.finishReplace(null, 0, "完整正文",
                StreamMessage.CONTENT_MARKDOWN, "M1", 1);
        assertEquals(StreamMessage.MODE_REPLACE, m.inputMode());
        assertEquals(StreamMessage.STATE_FINISHED, m.inputState());
        assertEquals("完整正文", m.contentRaw());
        assertNull(m.streamMsgId());
    }

    /** 兼容入口 finish 等价 replace（全量），不再被当作「只传最后一片」。 */
    @Test
    void legacyFinishDelegatesToReplace() {
        StreamMessage m = StreamMessage.finish("S1", 4, "全量正文",
                StreamMessage.CONTENT_MARKDOWN, "M1", 2);
        assertEquals(StreamMessage.MODE_REPLACE, m.inputMode());
        assertEquals(StreamMessage.STATE_FINISHED, m.inputState());
        assertEquals(4, m.index());
        assertEquals("全量正文", m.contentRaw());
        assertEquals(2, m.msgSeq());
        assertEquals("S1", m.streamMsgId());
    }

    @Test
    void chunkPicksLegalMode() {
        StreamMessage firstFrame = StreamMessage.chunk(null, 0, "a",
                StreamMessage.CONTENT_MARKDOWN, "M1", 1, false);
        assertEquals(StreamMessage.MODE_REPLACE, firstFrame.inputMode());
        assertEquals(StreamMessage.STATE_GENERATING, firstFrame.inputState());
        assertEquals(0, firstFrame.index());

        StreamMessage middle = StreamMessage.chunk("S1", 2, "b",
                StreamMessage.CONTENT_MARKDOWN, "M1", 1, false);
        assertEquals(StreamMessage.MODE_APPEND, middle.inputMode());
        assertEquals(StreamMessage.STATE_GENERATING, middle.inputState());
        assertEquals(2, middle.index());

        StreamMessage appendedFinish = StreamMessage.chunk("S1", 3, "c",
                StreamMessage.CONTENT_MARKDOWN, "M1", 1, true);
        assertEquals(StreamMessage.MODE_APPEND, appendedFinish.inputMode(),
                "已有 stream_msg_id 时结束片必须走 append，否则会覆盖已下发正文");
        assertEquals(StreamMessage.STATE_FINISHED, appendedFinish.inputState());
        assertEquals("c", appendedFinish.contentRaw());

        StreamMessage singleFrame = StreamMessage.chunk(null, 0, "全量",
                StreamMessage.CONTENT_MARKDOWN, "M1", 1, true);
        assertEquals(StreamMessage.MODE_REPLACE, singleFrame.inputMode());
        assertEquals(StreamMessage.STATE_FINISHED, singleFrame.inputState());
        assertEquals("全量", singleFrame.contentRaw());
    }
}
