package com.xuanji.qqbot.throttle;

/**
 * 主动消息配额（官方 2026-11 文档）。
 * <p>
 * 群聊 /v2/groups/{group_openid}/messages：
 * <ul>
 *   <li>Bot 维度：企业认证 / 个人身份证认证 <b>60 qpm</b>；未认证 <b>30 qpm</b></li>
 *   <li>单关系维度（每个群）：<b>20 qpm</b>，每天最多 <b>1000</b> 条</li>
 * </ul>
 * 单聊 /v2/users/{user_openid}/messages：
 * <ul>
 *   <li>Bot 维度：认证 <b>10 qps</b>；未认证 <b>5 qps 且 30 qpm</b></li>
 *   <li>单关系维度（每个用户）：<b>20 qpm</b>，每天最多 <b>1000</b> 条</li>
 * </ul>
 * 注意：被动回复不占主动配额（它走 msg_id / event_id 的时效与次数规则）；
 * 用户可在客户端关闭「允许主动发送」，关闭后主动消息直接失败。
 *
 * @param relationQpm       单关系每分钟条数上限（20）
 * @param relationDailyLimit 单关系每天条数上限（1000）
 * @param botGroupQpm       Bot 维度群聊每分钟上限；0 表示不限制
 * @param botC2cQpm         Bot 维度单聊每分钟上限；0 表示不限制
 */
public record ProactiveLimits(
        int relationQpm,
        int relationDailyLimit,
        int botGroupQpm,
        int botC2cQpm
) {
    /** 官方单关系配额：20 条/分钟、1000 条/天（群聊与单聊相同） */
    public static final int OFFICIAL_RELATION_QPM = 20;
    /** 官方单关系日上限 */
    public static final int OFFICIAL_RELATION_DAILY = 1000;

    public ProactiveLimits {
        if (relationQpm <= 0) {
            throw new IllegalArgumentException("relationQpm 必须大于 0");
        }
        if (relationDailyLimit <= 0) {
            throw new IllegalArgumentException("relationDailyLimit 必须大于 0");
        }
    }

    /**
     * 只按单关系配额限制（默认）：20/分钟、1000/天。
     * <p>
     * Bot 维度上限取决于企业/个人认证状态，SDK 无法自行判断，故默认不限制；
     * 确定认证状态后可用 {@link #certified()} / {@link #uncertified()}。
     *
     * @return 配额
     */
    public static ProactiveLimits relationOnly() {
        return new ProactiveLimits(OFFICIAL_RELATION_QPM, OFFICIAL_RELATION_DAILY, 0, 0);
    }

    /**
     * 已认证机器人配额：群 60 qpm、单聊 600 qpm（10 qps 折算）。
     *
     * @return 配额
     */
    public static ProactiveLimits certified() {
        return new ProactiveLimits(OFFICIAL_RELATION_QPM, OFFICIAL_RELATION_DAILY, 60, 600);
    }

    /**
     * 未认证机器人配额：群 30 qpm、单聊 30 qpm（受 5 qps 与 30 qpm 中更严者约束）。
     *
     * @return 配额
     */
    public static ProactiveLimits uncertified() {
        return new ProactiveLimits(OFFICIAL_RELATION_QPM, OFFICIAL_RELATION_DAILY, 30, 30);
    }
}
