package com.xuanji.qqbot.exception;

/**
 * 权限不足：白名单未开通、机器人不在群内、需要群管理员、管理端开关未打开等。
 * <p>
 * 典型错误码与「需要什么」的对应关系可用 {@link #requiredRole()} 直接拿到，
 * 配合 {@link #hint()} 给出修复路径，不用再去翻文档。
 */
public class PermissionException extends ApiException {

    /**
     * @param errCode    官方错误码
     * @param message    官方 message
     * @param traceId    链路追踪 ID
     * @param httpStatus HTTP 状态码
     */
    public PermissionException(int errCode, String message, String traceId, int httpStatus) {
        super(errCode, message, traceId, httpStatus);
    }

    /**
     * 该错误要求的前置条件（人能看懂的一句话）。
     *
     * @return 条件描述；未知错误码返回 null
     */
    public String requiredRole() {
        return switch (errCode()) {
            case ErrorCodes.APP_PRIVILEGE_DENIED -> "平台白名单：该接口仅白名单机器人可用，需向平台运营申请";
            case ErrorCodes.AT_EVERYONE_LIMIT -> "机器人为群管理员，且每个群每天仅可发 1 次 @全体";
            case 304004, 304014, 304036, 304037, 40034127 -> "相应模板/组件的使用权限（需申请）";
            case 304064 -> "用户已授权订阅消息";
            case 40034105, 1100303, 1100304, 1100306, 1100307 -> "机器人自身权限设置";
            case 40054002 -> "机器人未被禁言";
            case ErrorCodes.BOT_NOT_IN_GROUP, 40034101 -> "机器人须在该群/会话内";
            case 40062003, 306004 -> "群管理员身份（普通成员只能操作自己发的消息）";
            case 40103011 -> "开发者 WEB 管理端「移除群成员」开关已打开";
            case 40103012 -> "群主已给机器人打开「移除群成员」权限";
            case 11282 -> "管理员添加机器人时授予该接口权限（引导用户重新授权）";
            case 11254, 11265 -> "机器人/接口未被封禁（需联系平台）";
            default -> null;
        };
    }

    @Override
    public String describe() {
        String role = requiredRole();
        String base = super.describe();
        return role == null ? base : base + "；需要：" + role;
    }
}
