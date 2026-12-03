package com.xuanji.qqbot;

import com.xuanji.qqbot.event.DedupStore;
import com.xuanji.qqbot.http.TokenStore;
import com.xuanji.qqbot.model.message.MsgSeqStore;
import com.xuanji.qqbot.throttle.ProactiveQuotaStore;

/**
 * 跨实例存储集合：可一次注入 token/去重/msg_seq/主动配额。
 * <p>
 * 任一字段为 null 表示该能力使用单实例内存实现。
 *
 * @param tokenStore access_token 共享
 * @param dedupStore 事件去重
 * @param msgSeqStore 被动 msg_seq
 * @param quotaStore 主动消息配额
 */
public record ClusterStores(
        TokenStore tokenStore,
        DedupStore dedupStore,
        MsgSeqStore msgSeqStore,
        ProactiveQuotaStore quotaStore
) {
    /**
     * @return 全部使用内存实现的空集合
     */
    public static ClusterStores none() {
        return new ClusterStores(null, null, null, null);
    }
}
