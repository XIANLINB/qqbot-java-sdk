package com.xuanji.qqbot.model.message;

/**
 * 被动回复 msg_seq 存储 SPI。
 * <p>
 * 默认是 {@link MsgSeqAllocator} 的内存实现；多实例/重启需要连续序号时，
 * 可提供 Redis/DB 实现并用 {@code new MsgSeqAllocator(store)} 注入。
 */
public interface MsgSeqStore {

    /**
     * @param msgId 原消息 id
     * @return 下一个序号（首次为 1）
     */
    int next(String msgId);
}
