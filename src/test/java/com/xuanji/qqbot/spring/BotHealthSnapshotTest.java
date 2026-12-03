package com.xuanji.qqbot.spring;

import com.xuanji.qqbot.ws.ConnectState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BotHealthSnapshotTest {

    @Test
    void readinessMapsConnectionStates() {
        assertEquals("UP", BotHealthSnapshot.readinessOf(ConnectState.CONNECTED));
        assertEquals("UP", BotHealthSnapshot.readinessOf(ConnectState.WEBHOOK));
        assertEquals("OUT_OF_SERVICE", BotHealthSnapshot.readinessOf(ConnectState.CONNECTING));
        assertEquals("OUT_OF_SERVICE", BotHealthSnapshot.readinessOf(ConnectState.RECONNECTING));
        assertEquals("OUT_OF_SERVICE", BotHealthSnapshot.readinessOf(ConnectState.NOT_STARTED));
        assertEquals("DOWN", BotHealthSnapshot.readinessOf(ConnectState.CLOSED));
    }
}
