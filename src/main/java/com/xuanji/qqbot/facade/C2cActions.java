package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.api.MessageApi;
import com.xuanji.qqbot.event.Event;
import com.xuanji.qqbot.model.message.MessageIdResult;
import com.xuanji.qqbot.model.message.MsgType;
import com.xuanji.qqbot.model.message.OutgoingMessage;
import com.xuanji.qqbot.model.message.InputNotify;
import com.xuanji.qqbot.reply.ReplyRouter;

/**
 * 单聊场景门面：主动发送、被动回复、输入中。
 */
public final class C2cActions {
    private final MessageApi messageApi;
    private final ReplyRouter replyRouter;

    /**
     * @param messageApi  消息 API
     * @param replyRouter 被动回复路由器
     */
    public C2cActions(MessageApi messageApi, ReplyRouter replyRouter) {
        this.messageApi = messageApi;
        this.replyRouter = replyRouter;
    }

    /**
     * 被动回复（自动带 msg_id + msg_seq）。
     *
     * @param event 收到的事件
     * @param text  文本
     * @return 发送结果
     */
    public MessageIdResult reply(Event event, String text) {
        return replyRouter.reply(event, OutgoingMessage.text(text));
    }

    /**
     * @param event 收到的事件
     * @param msg   统一消息体
     * @return 发送结果
     */
    public MessageIdResult reply(Event event, OutgoingMessage msg) {
        return replyRouter.reply(event, msg);
    }

    /**
     * 主动发送文本。
     *
     * @param userOpenid 用户 OpenID
     * @param text       文本
     * @return 发送结果
     */
    public MessageIdResult send(String userOpenid, String text) {
        return send(userOpenid, OutgoingMessage.text(text));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param msg        统一消息体
     * @return 发送结果
     */
    public MessageIdResult send(String userOpenid, OutgoingMessage msg) {
        return messageApi.postC2c(userOpenid, msg.post());
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param seconds    1~60 秒
     * @return 发送结果
     */
    public MessageIdResult typing(String userOpenid, int seconds) {
        int sec = Math.max(1, Math.min(seconds, 60));
        return messageApi.postC2c(userOpenid, new com.xuanji.qqbot.model.message.PostMessage(
                MsgType.INPUT_NOTIFY.code(), null, null, null, null, null, null, null, null, null,
                InputNotify.typing(sec), null, null));
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param messageId  消息 id
     */
    public void recall(String userOpenid, String messageId) {
        messageApi.recallC2c(userOpenid, messageId);
    }
}
