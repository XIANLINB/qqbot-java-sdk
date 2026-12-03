package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.Bot;
import com.xuanji.qqbot.event.Event;
import com.xuanji.qqbot.model.message.MessageIdResult;
import com.xuanji.qqbot.model.message.PostMessage;
import com.xuanji.qqbot.model.message.StreamMessageResult;

/**
 * 消息能力门面：被动回复、主动发送、撤回、输入中、流式。
 * <p>
 * 这是从 {@link Bot} 拆出的领域入口，新代码建议使用 {@code bot.messaging()}；
 * {@code Bot} 上原有方法继续保留，作为兼容层。
 */
public final class Messaging {
    private final Bot bot;

    /**
     * @param bot 所属机器人
     */
    public Messaging(Bot bot) {
        this.bot = bot;
    }

    /**
     * @param event   收到的事件
     * @param content 文本回复
     * @return 发送结果
     */
    public MessageIdResult reply(Event event, String content) {
        return bot.reply(event, content);
    }

    /**
     * @param event 收到的事件
     * @param body  消息体
     * @return 发送结果
     */
    public MessageIdResult reply(Event event, PostMessage body) {
        return bot.reply(event, body);
    }

    /**
     * @param event    收到的事件
     * @param markdown Markdown
     * @return 发送结果
     */
    public MessageIdResult replyMarkdown(Event event, String markdown) {
        return bot.replyMarkdown(event, markdown);
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param content     文本
     * @return 发送结果
     */
    public MessageIdResult proactiveGroup(String groupOpenid, String content) {
        return bot.proactiveMsgGroup(groupOpenid, content);
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param content    文本
     * @return 发送结果
     */
    public MessageIdResult proactiveC2c(String userOpenid, String content) {
        return bot.proactiveMsgC2c(userOpenid, content);
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param msgId       原消息 id
     * @param content     文本
     * @param msgSeq      序号
     * @return 发送结果
     */
    public MessageIdResult passiveGroup(String groupOpenid, String msgId, String content, int msgSeq) {
        return bot.passiveMsgGroup(groupOpenid, msgId, content, msgSeq);
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param msgId      原消息 id
     * @param content    文本
     * @param msgSeq     序号
     * @return 发送结果
     */
    public MessageIdResult passiveC2c(String userOpenid, String msgId, String content, int msgSeq) {
        return bot.passiveMsgC2c(userOpenid, msgId, content, msgSeq);
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param messageId   消息 id
     */
    public void recallGroup(String groupOpenid, String messageId) {
        bot.recallGroupMsg(groupOpenid, messageId);
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param messageId  消息 id
     */
    public void recallC2c(String userOpenid, String messageId) {
        bot.recallC2cMsg(userOpenid, messageId);
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param seconds    秒数
     * @return 发送结果
     */
    public MessageIdResult typingC2c(String userOpenid, int seconds) {
        return bot.typingC2c(userOpenid, seconds);
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param msgId      原消息 id
     * @param content    首片内容
     * @return 流式结果
     */
    public StreamMessageResult streamFirst(String userOpenid, String msgId, String content) {
        return bot.streamC2cFirst(userOpenid, msgId, content);
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param streamMsgId 流式消息 id
     * @param index      分片序号
     * @param content    追加内容
     * @param msgId      原消息 id
     * @return 流式结果
     */
    public StreamMessageResult streamAppend(String userOpenid, String streamMsgId, int index,
                                            String content, String msgId) {
        return bot.streamC2cAppend(userOpenid, streamMsgId, index, content, msgId);
    }

    /**
     * @param userOpenid  用户 OpenID
     * @param streamMsgId 流式消息 id
     * @param index       分片序号
     * @param content     结束内容
     * @param msgId       原消息 id
     * @return 流式结果
     */
    public StreamMessageResult streamFinish(String userOpenid, String streamMsgId, int index,
                                            String content, String msgId) {
        return bot.streamC2cFinish(userOpenid, streamMsgId, index, content, msgId);
    }
}
