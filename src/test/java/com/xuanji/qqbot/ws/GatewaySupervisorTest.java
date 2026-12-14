package com.xuanji.qqbot.ws;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GatewaySupervisorTest {
    @Test
    void backoffGrowsAndCaps() {
        long a1 = GatewaySupervisor.backoffMs(1);
        long a3 = GatewaySupervisor.backoffMs(3);
        long a20 = GatewaySupervisor.backoffMs(20);
        assertTrue(a1 >= 1000 && a1 < 1400);
        assertTrue(a3 > a1);
        assertTrue(a20 <= 60_000 + 300);
    }

    @Test
    void decideFollowsOfficialErrorTable() {
        // 无 close code（op7/op9/心跳/网络）→ 保持会话 Resume
        assertEquals(GatewaySupervisor.Action.RESUME, GatewaySupervisor.decide(-1));
        // 官方明确可 Resume
        assertEquals(GatewaySupervisor.Action.RESUME, GatewaySupervisor.decide(4009));
        assertEquals(GatewaySupervisor.Action.RESUME, GatewaySupervisor.decide(4008));
        // 无效 session/seq → 丢弃会话重新 Identify
        assertEquals(GatewaySupervisor.Action.IDENTIFY, GatewaySupervisor.decide(4006));
        assertEquals(GatewaySupervisor.Action.IDENTIFY, GatewaySupervisor.decide(4007));
        assertEquals(GatewaySupervisor.Action.IDENTIFY, GatewaySupervisor.decide(4900));
        assertEquals(GatewaySupervisor.Action.IDENTIFY, GatewaySupervisor.decide(4913));
        // 下架/封禁/配置类错误 → 停止重连
        assertEquals(GatewaySupervisor.Action.STOP, GatewaySupervisor.decide(4914));
        assertEquals(GatewaySupervisor.Action.STOP, GatewaySupervisor.decide(4915));
        assertEquals(GatewaySupervisor.Action.STOP, GatewaySupervisor.decide(4013));
        assertEquals(GatewaySupervisor.Action.STOP, GatewaySupervisor.decide(4014));
    }

    @Test
    void identifyCloseDropsSessionForNextConnect() {
        GatewayConnection.SessionState previous = new GatewayConnection.SessionState("S1", 5);
        GatewayConnection.SessionState after = GatewaySupervisor.sessionAfterClose(
                GatewaySupervisor.Action.IDENTIFY, previous, null);
        assertTrue(after.sessionId() == null, "4006/4007 后必须丢弃 session，否则下一轮仍会 Resume");
        assertEquals(-1, after.seq());
    }

    @Test
    void resumeCloseKeepsPreviousSessionWhenConnectionHasNoSession() {
        GatewayConnection.SessionState previous = new GatewayConnection.SessionState("S1", 5);
        GatewayConnection.SessionState after = GatewaySupervisor.sessionAfterClose(
                GatewaySupervisor.Action.RESUME, previous, null);
        assertEquals("S1", after.sessionId(), "握手期断开不能把上一轮可用 session 清空");
        assertEquals(5, after.seq());
    }

    /**
     * op=9（会话无效）没有关闭帧，closeCode=-1。若按错误码表走 RESUME，
     * 就会把作废的 session_id 原样带回下一轮，形成永久的 Resume 循环。
     */
    @Test
    void invalidSessionOp9IdentifiesAndClearsSession() {
        assertEquals(GatewaySupervisor.Action.IDENTIFY,
                GatewaySupervisor.decide(WsCloseReason.INVALID_SESSION, -1),
                "op=9 必须改走 Identify，不能按 closeCode=-1 走 Resume");

        GatewayConnection.SessionState previous = new GatewayConnection.SessionState("S1", 5);
        GatewayConnection.SessionState after = GatewaySupervisor.sessionAfterClose(
                GatewaySupervisor.decide(WsCloseReason.INVALID_SESSION, -1), previous, null);
        assertNull(after.sessionId(), "op=9 后必须清空 session_id，否则下一轮仍会 Resume 同一个作废会话");
        assertEquals(-1, after.seq());
    }

    /** 其他无 close code 的原因（op=7 / 心跳超时）仍应保留会话走 Resume。 */
    @Test
    void otherReasonsStillFollowCloseCodeTable() {
        assertEquals(GatewaySupervisor.Action.RESUME,
                GatewaySupervisor.decide(WsCloseReason.SERVER_RECONNECT, -1));
        assertEquals(GatewaySupervisor.Action.RESUME,
                GatewaySupervisor.decide(WsCloseReason.HEARTBEAT_TIMEOUT, -1));
        assertEquals(GatewaySupervisor.Action.IDENTIFY,
                GatewaySupervisor.decide(WsCloseReason.SOCKET_CLOSED, 4006));
        assertEquals(GatewaySupervisor.Action.STOP,
                GatewaySupervisor.decide(WsCloseReason.SOCKET_CLOSED, 4915));
    }
}
