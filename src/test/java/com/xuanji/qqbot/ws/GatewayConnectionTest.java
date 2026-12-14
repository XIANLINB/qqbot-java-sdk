package com.xuanji.qqbot.ws;

import com.xuanji.qqbot.event.Events;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.net.http.WebSocket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertFalse;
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

    /**
     * 心跳 ACK 竞态：服务端可能在 sendText 返回<b>之前</b>就回 op=11。
     * 若发送完成之后才把「未确认」置位，这条 ACK 就被覆盖，连接会被误判心跳超时。
     */
    @Test
    void heartbeatAckArrivingBeforeSendReturnsDoesNotKillConnection() throws Exception {
        AtomicInteger sends = new AtomicInteger();
        AtomicReference<GatewayConnection> holder = new AtomicReference<>();
        WebSocket ws = (WebSocket) Proxy.newProxyInstance(
                GatewayConnectionTest.class.getClassLoader(),
                new Class<?>[]{WebSocket.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "sendText" -> {
                            sends.incrementAndGet();
                            GatewayConnection c = holder.get();
                            if (c != null) {
                                // 模拟「ACK 在 sendText 期间到达」
                                c.onText("{\"op\":11}");
                            }
                            return CompletableFuture.completedFuture(proxy);
                        }
                        case "sendClose" -> {
                            return CompletableFuture.completedFuture(proxy);
                        }
                        default -> {
                            return method.getReturnType() == CompletionStage.class
                                    ? CompletableFuture.completedFuture(null) : null;
                        }
                    }
                });
        GatewayConnection conn = new GatewayConnection("token", 0L, new Events(null),
                new int[]{0, 1}, ws, false, "test", d -> {
        });
        holder.set(conn);
        try {
            // Hello：心跳间隔压到 20ms，让竞态在测试时间内稳定复现
            conn.onText("{\"op\":10,\"d\":{\"heartbeat_interval\":20}}");
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (!conn.isClosed() && sends.get() < 4 && System.nanoTime() < deadline) {
                Thread.sleep(10);
            }
            assertFalse(conn.isClosed(), "ACK 在 sendText 返回前到达时不能误判心跳超时");
            assertTrue(sends.get() >= 4, "心跳应按固定频率持续发出，实际发送次数=" + sends.get());
        } finally {
            conn.close();
        }
    }
}
