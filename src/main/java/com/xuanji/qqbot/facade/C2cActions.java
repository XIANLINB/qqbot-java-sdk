package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.api.MessageApi;
import com.xuanji.qqbot.event.Event;
import com.xuanji.qqbot.model.message.MessageIdResult;
import com.xuanji.qqbot.model.message.MsgType;
import com.xuanji.qqbot.model.message.OutgoingMessage;
import com.xuanji.qqbot.model.message.InputNotify;
import com.xuanji.qqbot.model.message.PostMessage;
import com.xuanji.qqbot.model.message.StreamMessage;
import com.xuanji.qqbot.model.message.StreamMessageResult;
import com.xuanji.qqbot.reply.ReplyRouter;

/**
 * 单聊场景门面：主动发送、被动回复、输入中。
 */
public final class C2cActions {
    /** 流式分片长度（字符）：单帧不宜过长，800 字符约等于一段 Markdown */
    private static final int STREAM_CHUNK = 800;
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
     * @param userOpenid 用户
     * @param markdown   Markdown
     * @return 发送结果
     */
    public MessageIdResult sendMarkdown(String userOpenid, String markdown) {
        return messageApi.postC2c(userOpenid, PostMessage.markdown(markdown));
    }

    /**
     * @param userOpenid 用户
     * @param fileInfo   富媒体 file_info
     * @return 发送结果
     */
    public MessageIdResult sendMedia(String userOpenid, String fileInfo) {
        return messageApi.postC2c(userOpenid, PostMessage.media(fileInfo));
    }

    /**
     * @param event 事件
     * @param markdown Markdown
     * @return 发送结果
     */
    public MessageIdResult replyMarkdown(Event event, String markdown) {
        return replyRouter.reply(event, OutgoingMessage.markdown(markdown));
    }

    /**
     * @param event 事件
     * @param fileInfo 富媒体 file_info
     * @return 发送结果
     */
    public MessageIdResult replyMedia(Event event, String fileInfo) {
        return replyRouter.reply(event, OutgoingMessage.media(fileInfo));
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

    /**
     * @param userOpenid 用户
     * @param content    文本
     * @return 发送结果
     */
    public MessageIdResult wakeup(String userOpenid, String content) {
        return messageApi.postC2c(userOpenid, PostMessage.wakeupText(content));
    }

    /**
     * @param userOpenid 用户
     * @param markdown   Markdown
     * @return 发送结果
     */
    public MessageIdResult wakeupMarkdown(String userOpenid, String markdown) {
        return messageApi.postC2c(userOpenid, new PostMessage(
                MsgType.MARKDOWN.code(), null, com.xuanji.qqbot.model.message.Markdown.of(markdown),
                null, null, null, null, null, null, Boolean.TRUE, null, null, null));
    }

    /**
     * @param userOpenid 用户
     * @param msgId      被回复消息 id
     * @param content    首片
     * @return 流式结果
     */
    public StreamMessageResult streamFirst(String userOpenid, String msgId, String content) {
        return messageApi.postC2cStream(userOpenid,
                StreamMessage.first(content, StreamMessage.CONTENT_MARKDOWN, msgId, 1));
    }

    /**
     * @param userOpenid   用户
     * @param streamMsgId 流式消息 id
     * @param index        分片序号
     * @param content      内容
     * @param msgId        被回复消息 id
     * @return 流式结果
     */
    public StreamMessageResult streamAppend(String userOpenid, String streamMsgId, int index,
                                            String content, String msgId) {
        return messageApi.postC2cStream(userOpenid,
                StreamMessage.append(streamMsgId, index, content, StreamMessage.CONTENT_MARKDOWN, msgId, 1));
    }

    /**
     * @param userOpenid   用户
     * @param streamMsgId 流式消息 id
     * @param index        分片序号
     * @param content      结束片增量内容，可为空串（正文已发完时只收尾）
     * @param msgId        被回复消息 id
     * @return 流式结果
     */
    public StreamMessageResult streamFinishAppend(String userOpenid, String streamMsgId, int index,
                                                  String content, String msgId) {
        return messageApi.postC2cStream(userOpenid,
                StreamMessage.finishAppend(streamMsgId, index, content, StreamMessage.CONTENT_MARKDOWN, msgId, 1));
    }

    /**
     * 结束片（replace 全量）：content 必须是完整正文，且以已下发内容开头。
     *
     * @param userOpenid   用户
     * @param streamMsgId 流式消息 id；单帧完成时可为 null
     * @param index        分片序号
     * @param content      完整正文
     * @param msgId        被回复消息 id
     * @return 流式结果
     */
    public StreamMessageResult streamFinish(String userOpenid, String streamMsgId, int index,
                                            String content, String msgId) {
        return messageApi.postC2cStream(userOpenid,
                StreamMessage.finishReplace(streamMsgId, index, content, StreamMessage.CONTENT_MARKDOWN, msgId, 1));
    }

    /**
     * 把整段 Markdown 拆片流式发出：首片 replace（全量=第一片），中间片 append 增量，
     * 结束片 append（只带最后一段增量，没有剩余内容时为空串）。
     * <p>
     * 空文本没有可追加内容，直接发一帧 replace + state=10 完成整条流
     * （此前未下发任何分片，replace 的全量即空串，不违反前缀约束）。
     *
     * @param userOpenid 用户
     * @param msgId      被回复消息 id
     * @param markdown   完整 Markdown
     * @return 结束片结果
     */
    public StreamMessageResult streamText(String userOpenid, String msgId, String markdown) {
        if (markdown == null || markdown.isEmpty()) {
            return messageApi.postC2cStream(userOpenid, StreamMessage.finishReplace(null, 0, "",
                    StreamMessage.CONTENT_MARKDOWN, msgId, 1));
        }
        final int chunk = STREAM_CHUNK;
        StreamMessageResult first = streamFirst(userOpenid, msgId,
                markdown.substring(0, Math.min(chunk, markdown.length())));
        String streamId = first == null ? null : first.id();
        if (streamId == null || streamId.isBlank()) {
            throw new com.xuanji.qqbot.exception.QqBotException("流式消息首片未返回 stream_msg_id，无法续发");
        }
        int idx = 1;
        for (int from = chunk; from < markdown.length(); from += chunk) {
            int to = Math.min(markdown.length(), from + chunk);
            if (to >= markdown.length()) {
                return streamFinishAppend(userOpenid, streamId, idx, markdown.substring(from, to), msgId);
            }
            streamAppend(userOpenid, streamId, idx, markdown.substring(from, to), msgId);
            idx++;
        }
        // 正文正好是分片大小的整数倍：末尾已经发完，用空增量结束片收尾
        return streamFinishAppend(userOpenid, streamId, idx, "", msgId);
    }
}
