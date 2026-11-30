package com.xuanji.qqbot.exception;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ErrorCodesTest {

    @Test
    void tableIsLoadedAndLarge() {
        // 官方公共码 + 机器人业务码，2026-11 版约 290 条
        assertTrue(ErrorCodes.size() > 200, "错误码表条数异常: " + ErrorCodes.size());
    }

    @Test
    void knownCodesHaveMeaning() {
        for (int code : new int[]{40034005, 40034128, 40054003, 11253, 40035010, 630003, 304019}) {
            assertTrue(ErrorCodes.of(code).isPresent(), "缺少错误码 " + code);
            assertNotNull(ErrorCodes.meaning(code), "缺少含义 " + code);
        }
    }

    @Test
    void recallCodesAreIdempotentFriendly() {
        assertTrue(ErrorCodes.isAlreadyRecalled(40064009));
        assertTrue(ErrorCodes.isAlreadyRecalled(40064010));
        assertFalse(ErrorCodes.isAlreadyRecalled(40064004));
        assertNotNull(ErrorCodes.hint(ErrorCodes.RECALLED_BY_SELF));
    }

    @Test
    void mapsToTypedExceptions() {
        assertInstanceOf(PermissionException.class,
                ErrorCodes.toException(11253, "no privilege", "t", 200));
        assertInstanceOf(PermissionException.class,
                ErrorCodes.toException(ErrorCodes.AT_EVERYONE_LIMIT, "at everyone", "t", 200));
        assertInstanceOf(RateLimitException.class,
                ErrorCodes.toException(40034100, "rate", "t", 200));
        assertInstanceOf(AuthException.class,
                ErrorCodes.toException(100007, "appid invalid", "t", 200));
        assertInstanceOf(MessageStateException.class,
                ErrorCodes.toException(40034005, "expired", "t", 200));
        assertInstanceOf(MediaException.class,
                ErrorCodes.toException(40035007, "quota", "t", 200));
        assertInstanceOf(RateLimitException.class,
                ErrorCodes.toException(999999, "unknown but 429", "t", 429));
        assertInstanceOf(AuthException.class,
                ErrorCodes.toException(999999, "unknown but 401", "t", 401));
    }

    @Test
    void permissionExceptionExplainsWhatIsMissing() {
        PermissionException e = new PermissionException(
                ErrorCodes.AT_EVERYONE_LIMIT, "@全体超限", null, 200);
        assertNotNull(e.requiredRole());
        assertTrue(e.describe().contains("需要"));
    }

    @Test
    void unknownCodeFallsBackGracefully() {
        assertNull(ErrorCodes.hint(999999));
        assertEquals(ErrorCodes.Category.COMMON, ErrorCodes.categoryOf(999999));
        // 号段推断：40034xxx 属消息发送
        assertEquals(ErrorCodes.Category.MESSAGE, ErrorCodes.categoryOf(40034999));
        assertEquals("素材管理", ErrorCodes.domain(40035999));
    }

    @Test
    void retryableFlagFromOfficialDocs() {
        assertTrue(ErrorCodes.isRetryable(11281));
        assertTrue(ErrorCodes.isRetryable(50055001));
        assertFalse(ErrorCodes.isRetryable(40034005));
    }

    @Test
    void apiExceptionExposesHint() {
        ApiException e = ErrorCodes.toException(40054003, "not in group", "tid", 200);
        assertEquals(ErrorCodes.Category.PERMISSION, e.category());
        assertNotNull(e.hint());
        assertTrue(e.describe().contains("排查建议"));
        assertEquals("tid", e.traceId());
    }
}
