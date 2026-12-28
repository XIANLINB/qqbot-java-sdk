package com.xuanji.qqbot.exception;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 错误码表资源（{@code /qqbot-error-codes.txt}）的完整性回归。
 * <p>
 * 表从代码里搬到了资源文件，改表只改文件、git diff 一目了然。
 * 官方错误码表更新时：改文件 → 跑本测试 → 若条目数变化请同步更新
 * {@link #tableRowCountIsPinned()} 里的断言，让表变更在 review 中显形。
 */
class ErrorCodesResourceTest {

    private static String table() throws Exception {
        try (InputStream in = ErrorCodesResourceTest.class.getResourceAsStream("/qqbot-error-codes.txt")) {
            assertNotNull(in, "错误码表资源缺失");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** 资源可加载，且条目数与 entries() 一致。 */
    @Test
    void tableLoadsFromClasspath() {
        assertTrue(ErrorCodes.size() > 250, "条目数异常: " + ErrorCodes.size());
        assertEquals(ErrorCodes.size(), ErrorCodes.entries().size());
    }

    /** 每行格式合法：code|CATEGORY|含义|hint|-、码唯一、分类是枚举值。 */
    @Test
    void resourceFormatIsValid() throws Exception {
        Set<Integer> codes = new HashSet<>();
        for (String line : table().split("\\R")) {
            String s = line.trim();
            if (s.isEmpty() || s.startsWith("#")) {
                continue;
            }
            String[] f = s.split("\\|", -1);
            assertTrue(f.length >= 3 && f.length <= 5, "列数不对: " + s);
            int code = Integer.parseInt(f[0].trim());
            assertTrue(codes.add(code), "重复错误码: " + code);
            assertNotNull(ErrorCodes.Category.valueOf(f[1].trim()), "分类不合法: " + s);
            assertFalse(f[2].trim().isEmpty(), "含义为空: " + s);
        }
        assertEquals(ErrorCodes.size(), codes.size());
    }

    /** 已知关键码能取到含义 / 建议 / 分类（这些是代码分支会用到的）。 */
    @Test
    void knownCodesAreQueryable() {
        assertNotNull(ErrorCodes.hint(ErrorCodes.AT_EVERYONE_LIMIT));
        assertNotNull(ErrorCodes.hint(40011030), "权限类码应带中文建议");
        assertEquals(ErrorCodes.Category.PERMISSION, ErrorCodes.categoryOf(40011030));
        assertEquals(ErrorCodes.Category.PERMISSION, ErrorCodes.categoryOf(40012010));
        assertEquals(ErrorCodes.Category.MESSAGE, ErrorCodes.categoryOf(40093007));
        assertNotNull(ErrorCodes.meaning(40034128));
        assertNotNull(ErrorCodes.hint(40034145));
        assertNotNull(ErrorCodes.hint(40011036));
        assertNotNull(ErrorCodes.hint(50015001));
    }

    /** entries() 按码升序，便于导出与版本 diff。 */
    @Test
    void entriesAreSorted() {
        List<ErrorCodes.Info> entries = ErrorCodes.entries();
        for (int i = 1; i < entries.size(); i++) {
            assertTrue(entries.get(i - 1).code() < entries.get(i).code(),
                    "应在第 " + i + " 项处按码升序");
        }
    }

    /**
     * 表行数钉死：改表请同步改这里的数字。
     * <p>
     * 这不是限制，而是让「官方错误码表更新」这类变更在 diff 与 CI 里显形。
     */
    @Test
    void tableRowCountIsPinned() {
        assertEquals(306, ErrorCodes.size(),
                "错误码表条目数变化：确认是官方表更新后，同步改本断言");
    }
}
