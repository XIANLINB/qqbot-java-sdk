package com.xuanji.qqbot.exception;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 官方错误码字典：码 → 分类 / 含义 / 中文排查建议 / 是否可重试。
 * <p>
 * 数据来源（2026-11 版官方文档）：
 * <ul>
 *   <li>API 调用指南 · 公共错误码（全量，含频道遗留段）</li>
 *   <li>发送群聊消息 / 发送单聊消息 / 撤回群聊消息</li>
 *   <li>群成员、群成员详情、批量移除、群黑名单、机器人群内状态</li>
 *   <li>素材管理、互动事件响应、获取访问凭证</li>
 * </ul>
 * 用法：{@code ErrorCodes.of(code)} 拿结构体，{@code ErrorCodes.hint(code)} 拿排查建议。
 * 未收录的码不会抛错，会按号段推断所属模块（{@link #domain(int)}）后兜底处理。
 * <p>
 * 约定：官方明确要求「不要用 message 判定成败」，本类里的含义仅用于展示与排错。
 */
public final class ErrorCodes {

    /** 当前官方 AccessToken 无效或过期错误码 */
    public static final int ACCESS_TOKEN_INVALID = 40011027;

    // ==================== 需要代码分支的常量 ====================

    // ---- 消息撤回 ----
    /** 已超出消息撤回时限（2 分钟） */
    public static final int RECALL_TIMEOUT = 40064004;
    /** 操作失败，消息已被其他成员撤回 */
    public static final int RECALLED_BY_OTHER = 40064009;
    /** 操作失败，消息已被本机器人撤回，无法重复操作 */
    public static final int RECALLED_BY_SELF = 40064010;

    // ---- 被动回复 ----
    /** 被动回复时间或次数超限（群 60 分钟 / 5 次，群主或管理员 50 次） */
    public static final int PASSIVE_LIMIT_EXCEEDED = 40034128;
    /** 请求参数 msg_id 无效或越权 */
    public static final int MSG_ID_INVALID = 40034024;
    /** 请求参数 event_id 无效 */
    public static final int EVENT_ID_INVALID = 40034025;
    /** 该事件不支持回复消息 */
    public static final int EVENT_NOT_REPLYABLE = 40034027;
    /** 被动回复的 msg_id 已过期 */
    public static final int MSG_ID_EXPIRED = 40034005;

    // ---- 主动消息 ----
    /** 主动消息发送超过频控限制 */
    public static final int PROACTIVE_RATE_LIMIT = 40034100;
    /** 消息被去重（同 msg_id+msg_seq 重复发送） */
    public static final int MESSAGE_DEDUP = 40054005;
    /** 用户与机器人无好友关系，无法查询/发送消息 */
    public static final int NO_FRIEND_RELATION = 40184001;

    // ---- 权限 ----
    /** 应用无接口访问权限（该接口仅白名单机器人可用） */
    public static final int APP_PRIVILEGE_DENIED = 11253;
    /** 机器人不是群成员 */
    public static final int BOT_NOT_IN_GROUP = 40054003;
    /** {@code @全体成员} 次数超限（每群每天 1 次） */
    public static final int AT_EVERYONE_LIMIT = 304019;

    // ---- 素材管理 ----
    /** 图片数量超过上限（100 张） */
    public static final int MEDIA_QUOTA_EXCEEDED = 40035007;
    /** 图片不存在或已被删除 */
    public static final int MEDIA_NOT_FOUND = 40035008;
    /** 图片已过期或已被删除，引用链接不再可用 */
    public static final int MEDIA_EXPIRED = 40035009;
    /** 引用链接无效，或不属于当前机器人 */
    public static final int MEDIA_REF_INVALID = 40035010;
    /** 上传任务不存在、已过期（4 小时）或不属于当前机器人 */
    public static final int MEDIA_UPLOAD_TICKET_INVALID = 40035003;

    /**
     * 是否为「消息已处于撤回状态」类错误——这类失败可视为撤回成功（幂等）。
     *
     * @param errCode 官方错误码
     * @return true 表示已被自己或其他成员撤回
     */
    public static boolean isAlreadyRecalled(int errCode) {
        return errCode == RECALLED_BY_OTHER || errCode == RECALLED_BY_SELF;
    }

    // ==================== 分类 ====================

    /** 错误码分类，决定映射成哪种异常。 */
    public enum Category {
        /** 鉴权/凭据（token、appid、secret） */
        AUTH,
        /** 权限/白名单/身份/开关 */
        PERMISSION,
        /** 频控 */
        RATE_LIMIT,
        /** 消息内容与被动回复状态 */
        MESSAGE,
        /** 撤回 */
        RECALL,
        /** 富媒体与素材管理 */
        MEDIA,
        /** 互动回调 */
        INTERACTION,
        /** 频道域（频道/子频道/身份组/公告/日程/论坛/音频等） */
        CHANNEL,
        /** 服务端内部错误 */
        SERVER,
        /** 其它/未知 */
        COMMON
    }

    /**
     * 单条错误码信息。
     *
     * @param code      错误码
     * @param category  分类
     * @param meaning   含义（官方描述，仅用于展示）
     * @param hint      中文排查建议，可为 null
     * @param retryable 官方标注为「系统错误/可重试」
     */
    public record Info(int code, Category category, String meaning, String hint, boolean retryable) {
    }

    // ==================== 数据表 ====================
    // 格式：code|CATEGORY|含义|排查建议(- 表示无)|R 表示可重试

        /** 错误码表资源（随 jar 分发，改表只改这个文件） */
    private static final String TABLE_RESOURCE = "/qqbot-error-codes.txt";

    private static final Map<Integer, Info> TABLE = load();

    private static Map<Integer, Info> load() {
        Map<Integer, Info> map = new LinkedHashMap<>();
        java.io.InputStream in = ErrorCodes.class.getResourceAsStream(TABLE_RESOURCE);
        if (in == null) {
            throw new IllegalStateException("缺少错误码表资源: " + TABLE_RESOURCE);
        }
        try (in) {
            for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                String s = line.trim();
                if (s.isEmpty() || s.startsWith("#")) {
                    continue;
                }
                String[] f = s.split("\\|", -1);
                if (f.length < 3) {
                    throw new IllegalStateException("错误码表行格式错误: " + s);
                }
                int code = Integer.parseInt(f[0].trim());
                Category cat = Category.valueOf(f[1].trim());
                String meaning = f[2].trim();
                String hint = f.length > 3 && !"-".equals(f[3].trim()) ? f[3].trim() : null;
                boolean retryable = f.length > 4 && "R".equalsIgnoreCase(f[4].trim());
                if (map.put(code, new Info(code, cat, meaning, hint, retryable)) != null) {
                    throw new IllegalStateException("错误码表重复定义: " + code);
                }
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("读取错误码表失败: " + TABLE_RESOURCE, e);
        }
        return Collections.unmodifiableMap(map);
    }

    /**
     * 全部错误码（按码升序），便于导出、对表做版本 diff。
     *
     * @return 不可变列表
     */
    public static java.util.List<Info> entries() {
        return TABLE.values().stream()
                .sorted(java.util.Comparator.comparingInt(Info::code))
                .toList();
    }

    private ErrorCodes() {
    }

    /**
     * 查询错误码详情。
     *
     * @param code 官方 err_code
     * @return 命中时返回详情，未收录返回空
     */
    public static Optional<Info> of(int code) {
        return Optional.ofNullable(TABLE.get(code));
    }

    /**
     * @param code 官方 err_code
     * @return 中文排查建议；未收录返回 null
     */
    public static String hint(int code) {
        Info i = TABLE.get(code);
        return i == null ? null : i.hint();
    }

    /**
     * @param code 官方 err_code
     * @return 含义（官方描述）；未收录返回 null
     */
    public static String meaning(int code) {
        Info i = TABLE.get(code);
        return i == null ? null : i.meaning();
    }

    /**
     * 分类：优先查表，未收录时按号段推断。
     *
     * @param code 官方 err_code
     * @return 分类（未收录且无法推断时为 COMMON）
     */
    public static Category categoryOf(int code) {
        Info i = TABLE.get(code);
        if (i != null) {
            return i.category();
        }
        String domain = domain(code);
        if (domain == null) {
            return Category.COMMON;
        }
        return switch (domain) {
            case "鉴权/权限" -> Category.AUTH;
            case "消息发送" -> Category.MESSAGE;
            case "素材管理" -> Category.MEDIA;
            case "撤回消息" -> Category.RECALL;
            case "群管理" -> Category.PERMISSION;
            case "互动回调" -> Category.INTERACTION;
            case "服务端" -> Category.SERVER;
            default -> Category.CHANNEL;
        };
    }

    /**
     * @param code 官方 err_code
     * @return 官方标注为可重试（系统错误类）
     */
    public static boolean isRetryable(int code) {
        Info i = TABLE.get(code);
        return i != null && i.retryable();
    }

    /**
     * 按号段推断所属业务模块，便于在未收录错误码时给出方向。
     *
     * @param code 官方 err_code
     * @return 模块名；无法判断返回 null
     */
    public static String domain(int code) {
        if (code >= 10000 && code < 14000) {
            return "鉴权/权限";
        }
        if (code >= 300000 && code < 301000) {
            return "子频道权限";
        }
        if (code >= 301000 && code < 302000) {
            return "子频道权限";
        }
        if (code >= 302000 && code < 303000) {
            return "日程";
        }
        if (code >= 304000 && code < 305000) {
            return "消息发送";
        }
        if (code >= 306000 && code < 307000) {
            return "撤回消息";
        }
        if (code >= 40034000 && code < 40035000) {
            return "消息发送";
        }
        if (code >= 40035000 && code < 40036000) {
            return "素材管理";
        }
        if (code >= 40054000 && code < 40055000) {
            return "消息发送";
        }
        if (code >= 40064000 && code < 40065000) {
            return "撤回消息";
        }
        if (code >= 40100000 && code < 40200000) {
            return "群管理";
        }
        if (code >= 501000 && code < 502000) {
            return "公告";
        }
        if (code >= 502000 && code < 503000) {
            return "禁言";
        }
        if (code >= 503000 && code < 504000) {
            return "帖子";
        }
        if (code >= 504000 && code < 505000) {
            return "消息频率";
        }
        if (code >= 610000 && code < 620000) {
            return "频道权限";
        }
        if (code >= 620000 && code < 630000) {
            return "表情表态";
        }
        if (code >= 630000 && code < 640000) {
            return "互动回调";
        }
        if (code >= 1000000 && code < 3000000) {
            return "消息发送";
        }
        if (code >= 3000000 && code < 4000000) {
            return "编辑消息";
        }
        if (code >= 500 && code < 600) {
            return "版本兼容/消息体";
        }
        return null;
    }

    /**
     * 把官方错误码映射成对应异常类型。
     *
     * @param code       官方 err_code
     * @param message    官方 message（仅作展示，不要用于分支）
     * @param traceId    链路追踪 ID
     * @param httpStatus HTTP 状态码
     * @return 异常实例
     */
    public static ApiException toException(int code, String message, String traceId, int httpStatus) {
        Category cat = categoryOf(code);
        if (httpStatus == 429) {
            return new RateLimitException(code, message, traceId, httpStatus);
        }
        if (httpStatus == 401 && cat != Category.PERMISSION) {
            return new AuthException(code, message, traceId, httpStatus);
        }
        return switch (cat) {
            case AUTH -> new AuthException(code, message, traceId, httpStatus);
            case PERMISSION -> new PermissionException(code, message, traceId, httpStatus);
            case RATE_LIMIT -> new RateLimitException(code, message, traceId, httpStatus);
            case RECALL, MESSAGE -> new MessageStateException(code, message, traceId, httpStatus);
            case MEDIA -> new MediaException(code, message, traceId, httpStatus);
            case INTERACTION, CHANNEL, SERVER, COMMON -> new ApiException(code, message, traceId, httpStatus);
        };
    }

    /**
     * 已收录错误码数量（用于自检/文档统计）。
     *
     * @return 条数
     */
    public static int size() {
        return TABLE.size();
    }
}
