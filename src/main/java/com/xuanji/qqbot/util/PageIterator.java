package com.xuanji.qqbot.util;

import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.Function;

/**
 * 自动翻页迭代器：调用方只提供「游标 → 一页」的函数，其余交给它。
 * <p>
 * 用法：
 * <pre>{@code
 * for (Member m : new PageIterator<>(cursor -> bot.group().members(gid, cursor, 100))) { ... }
 * }</pre>
 * 默认最多 10,000 页，防止服务端游标不前进造成死循环。
 *
 * @param <T> 元素类型
 */
public final class PageIterator<T> implements Iterable<T> {
    /** 防止服务端游标不前进导致无限翻页 */
    private static final int DEFAULT_MAX_PAGES = 10_000;

    private final Function<String, Page<T>> fetcher;
    private final int maxPages;

    /**
     * @param fetcher 游标 → 一页
     */
    public PageIterator(Function<String, Page<T>> fetcher) {
        this(fetcher, DEFAULT_MAX_PAGES);
    }

    /**
     * @param fetcher  游标 → 一页
     * @param maxPages 最大页数
     */
    public PageIterator(Function<String, Page<T>> fetcher, int maxPages) {
        this.fetcher = Objects.requireNonNull(fetcher, "fetcher");
        this.maxPages = Math.max(1, maxPages);
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<>() {
            private Page<T> page;
            private int index;
            private String cursor;
            private int pages;
            private boolean finished;

            @Override
            public boolean hasNext() {
                while (true) {
                    if (page != null && index < page.items().size()) {
                        return true;
                    }
                    if (finished) {
                        return false;
                    }
                    if (pages >= maxPages) {
                        throw new IllegalStateException("分页超过上限 " + maxPages + " 页，疑似游标未推进");
                    }
                    String before = cursor;
                    page = fetcher.apply(cursor);
                    pages++;
                    index = 0;
                    if (page == null || page.items().isEmpty()) {
                        finished = true;
                        return false;
                    }
                    cursor = page.nextCursor();
                    if (!page.hasMore() || cursor == null || cursor.isBlank() || cursor.equals(before)) {
                        finished = true;
                    }
                }
            }

            @Override
            public T next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                return page.items().get(index++);
            }
        };
    }
}
