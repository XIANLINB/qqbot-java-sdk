package com.xuanji.qqbot.model.message;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * QQ Markdown / 文本扩展标签：@ 与指令操作。
 * <ul>
 *   <li>@ 成员（旧协议，实测可用）：{@code <@member_openid>} — 见 {@link #at(String)}</li>
 *   <li>@ 成员（新协议）：{@code <qqbot-at-user id="..."/>} — 见 {@link #atUser(String)}</li>
 *   <li>@ 全部成员：{@code <qqbot-at-everyone/>} — 见 {@link #atEveryone()}</li>
 *   <li>回车指令：{@code <qqbot-cmd-enter text="..."/>} 点击后直接发送（仅单聊）</li>
 *   <li>参数指令：{@code <qqbot-cmd-input text="..." show="..." reference="false"/>} 点击后插入输入框</li>
 * </ul>
 * 指令 text/show 最大 100 字符，需 urlencode。
 * <p>
 * 官方文本交互文档同时给出新旧两种 @ 写法，新旧均可用；本类两套都保留，按需选用。
 */
public final class MarkdownTags {
    private static final int MAX_LEN = 100;

    private MarkdownTags() {
    }

    /**
     * @param text 原文
     * @return urlencoded
     */
    public static String urlEncode(String text) {
        return URLEncoder.encode(text == null ? "" : text, StandardCharsets.UTF_8);
    }

    private static String check(String s) {
        if (s == null || s.isBlank()) {
            throw new IllegalArgumentException("指令文本不能为空");
        }
        if (s.length() > MAX_LEN) {
            throw new IllegalArgumentException("指令文本超过 100 字符限制");
        }
        return s;
    }

    /**
     * 回车指令：点击后直接发送（仅单聊可用）。
     *
     * @param text 发送文本（原文，自动 urlencode）
     * @return 标签
     */
    public static String cmdEnter(String text) {
        return "<qqbot-cmd-enter text=\"" + urlEncode(check(text)) + "\" />";
    }

    /**
     * 参数指令：点击后插入输入框（默认 show=text，不带引用）。
     *
     * @param text 插入文本
     * @return 标签
     */
    public static String cmdInput(String text) {
        return cmdInput(text, null, false);
    }

    /**
     * 参数指令完整版。
     *
     * @param text 插入文本
     * @param show 展示文本，null 用 text
     * @param reference 是否带原文引用
     * @return 标签
     */
    public static String cmdInput(String text, String show, boolean reference) {
        String t = urlEncode(check(text));
        String s = show == null || show.isBlank() ? t : urlEncode(check(show));
        return "<qqbot-cmd-input text=\"" + t + "\" show=\"" + s + "\" reference=\"" + reference + "\" />";
    }

    /**
     * 群聊 @（旧协议，实测可用）：{@code <@member_openid>}。
     *
     * @param memberOpenid 群成员 OpenID
     * @return 标签
     */
    public static String at(String memberOpenid) {
        return "<@" + requireOpenid(memberOpenid) + ">";
    }

    /**
     * @ 用户（新协议）：{@code <qqbot-at-user id="member_openid"/>}。
     * <p>
     * 群聊填被 @ 群成员的 {@code member_openid}；文字子频道填 {@code user_openid}。
     * 群聊仅在 markdown 消息中生效。
     *
     * @param openid 被 @ 用户的 openid
     * @return 标签
     */
    public static String atUser(String openid) {
        return "<qqbot-at-user id=\"" + requireOpenid(openid) + "\" />";
    }

    /**
     * @ 全部成员：{@code <qqbot-at-everyone/>}。
     * <p>
     * 群聊要求机器人为该群<b>管理员</b>，且<b>每个群每天仅可发送 1 次</b>（自然日）；
     * 频道要求拥有「发送 @全部成员 消息」权限。群聊支持文本与 markdown，频道还支持图文消息。
     *
     * @return 标签
     */
    public static String atEveryone() {
        return "<qqbot-at-everyone />";
    }

    private static String requireOpenid(String openid) {
        if (openid == null || openid.isBlank()) {
            throw new IllegalArgumentException("openid 不能为空");
        }
        return openid;
    }

    /**
     * 拼接：text + 标签。
     *
     * @param prefix 前缀文本
     * @param tag 标签
     * @return 完整片段
     */
    public static String with(String prefix, String tag) {
        return (prefix == null ? "" : prefix) + tag;
    }
}
