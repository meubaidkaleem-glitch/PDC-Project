package org.districompute.core.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.ErrorCode;
import org.junit.jupiter.api.Test;

class TaskCancelledExceptionTest {

    @Test
    void timeoutMapsToTheTimeoutCode() {
        TaskCancelledException e = new TaskCancelledException(CancellationReason.TIMEOUT);
        assertEquals(ErrorCode.TIMEOUT, e.code());
        assertEquals(CancellationReason.TIMEOUT, e.reason());
        assertEquals("Execution cancelled: TIMEOUT", e.getMessage());
    }

    @Test
    void otherReasonsMapToCancelled() {
        for (CancellationReason reason : new CancellationReason[] {
            CancellationReason.USER_REQUESTED, CancellationReason.SHUTDOWN, CancellationReason.FAILURE}) {
            assertEquals(ErrorCode.CANCELLED, new TaskCancelledException(reason).code());
        }
    }

    @Test
    void requiresAReason() {
        assertThrows(NullPointerException.class, () -> new TaskCancelledException(null));
    }
}
