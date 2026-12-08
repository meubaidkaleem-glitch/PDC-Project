package org.districompute.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.districompute.core.validation.Violation;
import org.junit.jupiter.api.Test;

class ErrorInfoTest {

    @Test
    void ofUsesTheCodesRetryability() {
        ErrorInfo info = ErrorInfo.of(ErrorCode.TIMEOUT, "slow");
        assertTrue(info.retryable());
        assertEquals("slow", info.message());
        assertNull(info.status());
        assertNull(info.partitionIndex());
        assertFalse(ErrorInfo.of(ErrorCode.VALIDATION_FAILED, "bad").retryable());
    }

    @Test
    void blankMessagesFallBackToTheCodeName() {
        assertEquals("CANCELLED", ErrorInfo.of(ErrorCode.CANCELLED, null).message());
        assertEquals("CANCELLED", ErrorInfo.of(ErrorCode.CANCELLED, "  ").message());
    }

    @Test
    void violationsAreCopiedAndNeverNull() {
        List<Violation> source = new ArrayList<>();
        source.add(new Violation("f", "REQUIRED", "missing"));
        ErrorInfo info = new ErrorInfo(ErrorCode.VALIDATION_FAILED, "x", false, null, null, source);
        source.clear();
        assertEquals(1, info.violations().size());
        assertThrows(UnsupportedOperationException.class, () -> info.violations().clear());
        assertTrue(new ErrorInfo(ErrorCode.INTERNAL_ERROR, "x", false, null, null, null).violations().isEmpty());
    }

    @Test
    void requiresACode() {
        assertThrows(NullPointerException.class, () -> ErrorInfo.of(null, "x"));
    }
}
