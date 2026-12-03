package com.xuanji.qqbot.util;

import java.util.List;

/**
 * 统一分页结果：平台不同接口的包装字段不一致，SDK 内部先归一成 items + nextCursor + hasMore。
 *
 * @param items      当前页数据
 * @param nextCursor 下一页游标；null 表示没有下一页
 * @param hasMore    是否还有下一页
 * @param <T>        元素类型
 */
public record Page<T>(List<T> items, String nextCursor, boolean hasMore) {
    public Page {
        items = items == null ? List.of() : List.copyOf(items);
    }

    /**
     * @param items 数据
     * @param <T>   元素类型
     * @return 单页且无下一页
     */
    public static <T> Page<T> single(List<T> items) {
        return new Page<>(items, null, false);
    }

    /**
     * @param <T> 元素类型
     * @return 空页
     */
    public static <T> Page<T> empty() {
        return new Page<>(List.of(), null, false);
    }
}
