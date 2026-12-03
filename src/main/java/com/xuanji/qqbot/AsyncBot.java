package com.xuanji.qqbot;

import com.xuanji.qqbot.model.media.FileInfo;
import com.xuanji.qqbot.model.media.FileType;
import com.xuanji.qqbot.model.media.Scope;
import com.xuanji.qqbot.model.keyboard.Keyboard;
import com.xuanji.qqbot.model.message.MessageIdResult;
import com.xuanji.qqbot.model.message.PostMessage;
import com.xuanji.qqbot.event.Event;

import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * {@link Bot} 的异步门面：把阻塞动作提交到独立有界线程池，返回 {@link CompletableFuture}。
 * <p>
 * 适用场景：需要并行编排多个请求、给每个请求设超时、或在非事件线程里批量发送。
 * 同步 API 不做任何改动，两者共用同一个 Bot 与连接。
 * <p>
 * 线程池默认 8 线程（守护线程，命名 {@code qqbot-async-N}），由 {@link Bot#close()} 统一关闭。
 */
public final class AsyncBot implements AutoCloseable {
    /** 有界队列：异步只是编排工具，不能成为无界内存缓冲。 */
    private static final int QUEUE_CAPACITY = 1000;
    private final Bot bot;
    private final ExecutorService pool;

    AsyncBot(Bot bot, int poolSize) {
        this.bot = bot;
        AtomicInteger idx = new AtomicInteger();
        int n = Math.max(1, poolSize);
        this.pool = new ThreadPoolExecutor(n, n, 60L, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(QUEUE_CAPACITY), r -> {
            Thread t = new Thread(r, "qqbot-async-" + idx.incrementAndGet());
            t.setDaemon(true);
            return t;
        }, new ThreadPoolExecutor.AbortPolicy());
    }

    /**
     * @return 被包装的 Bot
     */
    public Bot bot() {
        return bot;
    }

    /**
     * 提交任意阻塞调用。
     *
     * @param call 调用
     * @param <T>  返回类型
     * @return 异步结果
     */
    public <T> CompletableFuture<T> supply(Supplier<T> call) {
        try {
            return CompletableFuture.supplyAsync(call, pool);
        } catch (RejectedExecutionException e) {
            // 有界队列满：明确失败，不静默排队到 OOM
            return CompletableFuture.failedFuture(
                    new com.xuanji.qqbot.exception.QqBotException("异步任务队列已满", e));
        }
    }

    /**
     * 提交任意阻塞调用并设置超时。
     *
     * @param call    调用
     * @param timeout 超时时间
     * @param <T>     返回类型
     * @return 异步结果；超时后 future 以 TimeoutException 完成
     */
    public <T> CompletableFuture<T> supply(Supplier<T> call, Duration timeout) {
        CompletableFuture<T> future = supply(call);
        return timeout == null ? future : future.orTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS);
    }

    /**
     * @param event   事件
     * @param content 文本
     * @return 异步发送结果
     */
    public CompletableFuture<MessageIdResult> reply(Event event, String content) {
        return supply(() -> bot.reply(event, content));
    }

    /**
     * @param event    事件
     * @param body     消息体
     * @return 异步发送结果
     */
    public CompletableFuture<MessageIdResult> reply(Event event, PostMessage body) {
        return supply(() -> bot.reply(event, body));
    }

    /**
     * @param event    事件
     * @param markdown Markdown
     * @return 异步发送结果
     */
    public CompletableFuture<MessageIdResult> replyMarkdown(Event event, String markdown) {
        return supply(() -> bot.replyMarkdown(event, markdown));
    }

    /**
     * @param event    事件
     * @param markdown Markdown
     * @param keyboard 键盘
     * @return 异步发送结果
     */
    public CompletableFuture<MessageIdResult> replyMarkdown(Event event, String markdown, Keyboard keyboard) {
        return supply(() -> bot.replyMarkdown(event, markdown, keyboard));
    }

    /**
     * @param groupOpenid 群
     * @param content     文本
     * @return 异步发送结果
     */
    public CompletableFuture<MessageIdResult> proactiveMsgGroup(String groupOpenid, String content) {
        return supply(() -> bot.proactiveMsgGroup(groupOpenid, content));
    }

    /**
     * @param userOpenid 用户
     * @param content    文本
     * @return 异步发送结果
     */
    public CompletableFuture<MessageIdResult> proactiveMsgC2c(String userOpenid, String content) {
        return supply(() -> bot.proactiveMsgC2c(userOpenid, content));
    }

    /**
     * @param scope    场景
     * @param openid   OpenID
     * @param fileType 类型
     * @param file     本地文件
     * @return 异步上传结果
     */
    public CompletableFuture<FileInfo> uploadMedia(Scope scope, String openid, FileType fileType, Path file) {
        return supply(() -> bot.uploadMedia(scope, openid, fileType, file));
    }

    @Override
    public void close() {
        pool.shutdown();
        try {
            if (!pool.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS)) {
                pool.shutdownNow();
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
