package org.districompute.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ErrorCodeTest {

    private static final Set<ErrorCode> RETRYABLE = EnumSet.of(
            ErrorCode.PARTITION_FAILED,
            ErrorCode.INVALID_PARTIAL_RESULT,
            ErrorCode.MISSING_PARTIAL_RESULT,
            ErrorCode.VERIFICATION_FAILED,
            ErrorCode.SERIALIZATION_FAILED,
            ErrorCode.TIMEOUT,
            ErrorCode.EXECUTION_FAILED);

    @Test
    void transientFailuresAreRetryable() {
        for (ErrorCode code : RETRYABLE) {
            assertTrue(code.retryable(), code.name());
        }
    }

    @Test
    void permanentFailuresAreNotRetryable() {
        for (ErrorCode code : EnumSet.complementOf(EnumSet.copyOf(RETRYABLE))) {
            assertFalse(code.retryable(), code.name());
        }
    }
}
