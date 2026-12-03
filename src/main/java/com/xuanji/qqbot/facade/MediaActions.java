package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.Bot;
import com.xuanji.qqbot.api.MediaLibraryApi;
import com.xuanji.qqbot.event.Event;
import com.xuanji.qqbot.model.media.FileInfo;
import com.xuanji.qqbot.model.media.FileType;
import com.xuanji.qqbot.model.media.Scope;
import com.xuanji.qqbot.model.message.MessageIdResult;
import com.xuanji.qqbot.model.message.ReplyTarget;

import java.nio.file.Path;

/**
 * 富媒体能力门面：上传、发送、素材库。
 */
public final class MediaActions {
    private final Bot bot;

    /**
     * @param bot 所属机器人
     */
    public MediaActions(Bot bot) {
        this.bot = bot;
    }

    /**
     * @param groupOpenid 群 OpenID
     * @param fileType    类型
     * @param url         公网 URL
     * @return 上传结果
     */
    public FileInfo uploadGroupUrl(String groupOpenid, FileType fileType, String url) {
        return bot.uploadGroupMediaUrl(groupOpenid, fileType, url);
    }

    /**
     * @param userOpenid 用户 OpenID
     * @param fileType   类型
     * @param url        公网 URL
     * @return 上传结果
     */
    public FileInfo uploadC2cUrl(String userOpenid, FileType fileType, String url) {
        return bot.uploadC2cMediaUrl(userOpenid, fileType, url);
    }

    /**
     * @param scope    场景
     * @param openid   OpenID
     * @param fileType 类型
     * @param file     本地文件
     * @return 上传结果
     */
    public FileInfo upload(Scope scope, String openid, FileType fileType, Path file) {
        return bot.uploadMedia(scope, openid, fileType, file);
    }

    /**
     * @param scope    场景
     * @param openid   OpenID
     * @param fileInfo 上传返回的 file_info
     * @param target   被动/主动目标
     * @return 发送结果
     */
    public MessageIdResult send(Scope scope, String openid, String fileInfo, ReplyTarget target) {
        return bot.sendMedia(scope, openid, fileInfo, target);
    }

    /**
     * @param event    收到的事件
     * @param fileInfo 上传返回的 file_info
     * @return 发送结果
     */
    public MessageIdResult replyMedia(Event event, String fileInfo) {
        return bot.replyMedia(event, fileInfo);
    }

    /**
     * @return 素材管理 API
     */
    public MediaLibraryApi library() {
        return bot.mediaLibrary();
    }
}
