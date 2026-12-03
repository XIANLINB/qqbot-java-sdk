package com.xuanji.qqbot.ws;

import com.xuanji.qqbot.event.Events;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.net.http.WebSocket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GatewayConnectionTest {

    @Test
    void handshakeFailureCompletesReadyImmediately() throws Exception {
        WebSocket ws = (WebSocket) Proxy.newProxyInstance(
                GatewayConnectionTest.class.getClassLoader(),
                new Class<?>[]{WebSocket.class},
                (proxy, method, args) -> {
                    if (method.getReturnType() == CompletableFuture.class) {
                        return CompletableFuture.completedFuture(null);
                    }
                    return null;
                });
        GatewayConnection conn = new GatewayConnection("token", 0L, new Events(null),
                new int[]{0, 1}, ws, false, "test", d -> {
        });
        conn.markDead(WsCloseReason.SOCKET_ERROR);

        long start = System.nanoTime();
        ExecutionException ex = assertThrows(ExecutionException.class,
                () -> conn.awaitReady().get(1, TimeUnit.SECONDS));
        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
        assertTrue(elapsedMs < 900, "握手期断开应立刻唤醒 awaitReady，而不是等 30s");
        assertTrue(ex.getCause().getMessage().contains("连接失效"));
        conn.close();
    }
}
