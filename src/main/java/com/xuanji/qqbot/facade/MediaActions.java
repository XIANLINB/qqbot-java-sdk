package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.api.MediaApi;
import com.xuanji.qqbot.api.MediaLibraryApi;
import com.xuanji.qqbot.api.MessageApi;
import com.xuanji.qqbot.event.Event;
import com.xuanji.qqbot.model.media.FileInfo;
import com.xuanji.qqbot.model.media.FileType;
import com.xuanji.qqbot.model.media.Scope;
import com.xuanji.qqbot.model.message.MessageIdResult;
import com.xuanji.qqbot.model.message.OutgoingMessage;
import com.xuanji.qqbot.model.message.PostMessage;
import com.xuanji.qqbot.model.message.ReplyTarget;
import com.xuanji.qqbot.reply.ReplyRouter;

import java.nio.file.Path;
import java.util.Objects;

/**
 * 富媒体能力门面：上传、发送、素材库。
 */
public final class MediaActions {
    private final MediaApi mediaApi;
    private final MessageApi messageApi;
    private final MediaLibraryApi libraryApi;
    private final ReplyRouter replyRouter;

    /**
     * @param mediaApi    富媒体上传 API
     * @param messageApi  消息发送 API
     * @param libraryApi  素材库 API
     * @param replyRouter 被动回复路由器
     */
    public MediaActions(MediaApi mediaApi, MessageApi messageApi, MediaLibraryApi libraryApi,
                        ReplyRouter replyRouter) {
        this.mediaApi = mediaApi;
        this.messageApi = messageApi;
        this.libraryApi = libraryApi;
        this.replyRouter = replyRouter;
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param fileType    类型
     * @param url         公网 URL
     * @return 上传结果
     */
    public FileInfo uploadGroupUrl(String groupOpenid, FileType fileType, String url) {
        return mediaApi.uploadUrl(Scope.GROUP, groupOpenid, fileType, url);
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param fileType   类型
     * @param url        公网 URL
     * @return 上传结果
     */
    public FileInfo uploadC2cUrl(String userOpenid, FileType fileType, String url) {
        return mediaApi.uploadUrl(Scope.C2C, userOpenid, fileType, url);
    }

    /**
     * @param scope    场景
     * @param openid   OpenID
     * @param fileType 类型
     * @param file     本地文件
     * @return 上传结果
     */
    public FileInfo upload(Scope scope, String openid, FileType fileType, Path file) {
        return mediaApi.uploadFile(scope, openid, fileType, file);
    }

    /**
     * @param scope    场景
     * @param openid   OpenID
     * @param fileInfo 上传返回的 file_info
     * @param target   被动/主动目标
     * @return 发送结果
     */
    public MessageIdResult send(Scope scope, String openid, String fileInfo, ReplyTarget target) {
        PostMessage body = PostMessage.media(fileInfo);
        if (target != null) {
            body = target.apply(body);
        }
        return scope == Scope.GROUP
                ? messageApi.postGroup(openid, body)
                : messageApi.postC2c(openid, body);
    }

    /**
     * @param event    收到的事件
     * @param fileInfo 上传返回的 file_info
     * @return 发送结果
     */
    public MessageIdResult replyMedia(Event event, String fileInfo) {
        return replyRouter.reply(event, OutgoingMessage.media(fileInfo));
    }

    /**
     * @return 素材管理 API
     */
    public MediaLibraryApi library() {
        return Objects.requireNonNull(libraryApi);
    }
}
