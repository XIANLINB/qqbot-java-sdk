package com.xuanji.qqbot;

import com.xuanji.qqbot.event.C2cMessageCreate;
import com.xuanji.qqbot.event.Event;
import com.xuanji.qqbot.event.GroupAtMessageCreate;
import com.xuanji.qqbot.event.GroupMessageCreate;
import com.xuanji.qqbot.event.Intents;
import com.xuanji.qqbot.model.message.OutgoingMessage;
import com.xuanji.qqbot.model.message.PostMessage;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;
import java.util.regex.Pattern;

/**
 * 极简启动器：纯 Java 五到八行跑起一个机器人。
 * <pre>{@code
 * public static void main(String[] args) {
 *     Bot.start(System.getenv("QQBOT_APP_ID"), System.getenv("QQBOT_APP_SECRET"))
 *        .onC2c("你好", (msg, bot) -> "你也好")
 *        .onGroupAt("你好", (msg, bot) -> "你也好")
 *        .onGroupMessageRegex("禁言\\s*(\\d+)", (msg, bot) -> {
 *            bot.groups().muteMentioned(msg, Duration.ofMinutes(1));
 *            return "已禁言";
 *        })
 *        .await();
 * }
 * }</pre>
 * 事件处理器返回 {@link String}、{@link PostMessage} 或 {@link OutgoingMessage} 时自动回复。
 */
public final class QuickStart implements AutoCloseable {
    private final Bot bot;
    private final CountDownLatch stop = new CountDownLatch(1);
    private final AtomicBoolean started = new AtomicBoolean();
    private final AtomicBoolean closed = new AtomicBoolean();

    private QuickStart(Bot bot) {
        this.bot = Objects.requireNonNull(bot, "bot");
    }

    /**
     * @param appId     AppID
     * @param appSecret AppSecret
     * @return 启动器
     */
    public static QuickStart start(String appId, String appSecret) {
        return new QuickStart(Bot.builder().appId(appId).appSecret(appSecret).build());
    }

    /**
     * 单聊精确命令。
     *
     * @param command 命令文本
     * @param handler (事件, 当前 Bot) -> 回复内容
     * @return this
     */
    public QuickStart onC2c(String command, BiFunction<C2cMessageCreate, Bot, ?> handler) {
        return onC2c(value -> eq(value, command), handler);
    }

    /**
     * 单聊自定义匹配。
     *
     * @param matcher 内容匹配
     * @param handler 处理器
     * @return this
     */
    public QuickStart onC2c(java.util.function.Predicate<String> matcher,
                            BiFunction<C2cMessageCreate, Bot, ?> handler) {
        Objects.requireNonNull(matcher, "matcher");
        Objects.requireNonNull(handler, "handler");
        bot.events().onC2cMessageCreate(msg -> {
            String text = msg.content() == null ? "" : msg.content().trim();
            if (matcher.test(text)) {
                reply(bot, msg, handler.apply(msg, bot));
            }
        });
        return this;
    }

    /**
     * 群 @ 精确命令。
     *
     * @param command 命令文本
     * @param handler 处理器
     * @return this
     */
    public QuickStart onGroupAt(String command, BiFunction<GroupAtMessageCreate, Bot, ?> handler) {
        Objects.requireNonNull(handler, "handler");
        bot.events().onGroupAtMessageCreate(msg -> {
            String text = msg.contentAsText() == null ? "" : msg.contentAsText().trim();
            if (eq(text, command)) {
                reply(bot, msg, handler.apply(msg, bot));
            }
        });
        return this;
    }

    /**
     * 群全量消息精确命令。
     *
     * @param command 命令文本
     * @param handler 处理器
     * @return this
     */
    public QuickStart onGroupMessage(String command, BiFunction<GroupMessageCreate, Bot, ?> handler) {
        return onGroupMessage(value -> eq(value, command), handler);
    }

    /**
     * 群全量消息正则命令（整段匹配）。
     *
     * @param regex   正则
     * @param handler 处理器
     * @return this
     */
    public QuickStart onGroupMessageRegex(String regex, BiFunction<GroupMessageCreate, Bot, ?> handler) {
        return onGroupMessage(Pattern.compile(regex), handler);
    }

    /**
     * 群全量消息正则命令（整段匹配）。
     *
     * @param pattern 正则
     * @param handler 处理器
     * @return this
     */
    public QuickStart onGroupMessage(Pattern pattern, BiFunction<GroupMessageCreate, Bot, ?> handler) {
        Objects.requireNonNull(pattern, "pattern");
        return onGroupMessage(value -> pattern.matcher(value).matches(), handler);
    }

    /**
     * 群全量消息自定义匹配。
     *
     * @param matcher 内容匹配
     * @param handler 处理器
     * @return this
     */
    public QuickStart onGroupMessage(java.util.function.Predicate<String> matcher,
                                     BiFunction<GroupMessageCreate, Bot, ?> handler) {
        Objects.requireNonNull(matcher, "matcher");
        Objects.requireNonNull(handler, "handler");
        bot.events().onGroupMessageCreate(msg -> {
            String text = msg.contentWithoutMentions() == null ? "" : msg.contentWithoutMentions().trim();
            if (matcher.test(text)) {
                reply(bot, msg, handler.apply(msg, bot));
            }
        });
        return this;
    }

    /**
     * 连接网关并阻塞当前线程，直到 {@link #close()} 或 Ctrl+C。
     */
    public void await() {
        await(null);
    }

    /**
     * @param timeout 最长等待；null 表示一直等
     */
    public void await(Duration timeout) {
        if (started.compareAndSet(false, true)) {
            Runtime.getRuntime().addShutdownHook(new Thread(this::close, "qqbot-shutdown"));
            bot.connectGateway(Intents.recommended());
        }
        try {
            if (timeout == null) {
                stop.await();
            } else {
                stop.await(Math.max(1L, timeout.toMillis()), TimeUnit.MILLISECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            close();
        }
    }

    /**
     * @return 底层 Bot
     */
    public Bot bot() {
        return bot;
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            try {
                bot.close();
            } finally {
                stop.countDown();
            }
        }
    }

    private static boolean eq(String actual, String expected) {
        return expected != null && expected.trim().equalsIgnoreCase(actual);
    }

    private static void reply(Bot bot, Event event, Object result) {
        if (result instanceof String s) {
            if (!s.isBlank()) {
                bot.messaging().reply(event, s);
            }
        } else if (result instanceof PostMessage pm) {
            bot.messaging().reply(event, pm);
        } else if (result instanceof OutgoingMessage om) {
            bot.messaging().reply(event, om);
        }
    }
}
