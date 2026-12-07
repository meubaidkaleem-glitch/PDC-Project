package org.districompute.core.execution;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class CancellationTokenTest {

    private static CancellationToken cancelled(CancellationReason reason) {
        return new CancellationToken() {
            @Override
            public boolean isCancelled() {
                return true;
            }

            @Override
            public Optional<CancellationReason> reason() {
                return Optional.ofNullable(reason);
            }
        };
    }

    @Test
    void noneIsNeverCancelled() {
        assertTrue(CancellationToken.NONE.reason().isEmpty());
        assertDoesNotThrow(CancellationToken.NONE::throwIfCancelled);
    }

    @Test
    void throwIfCancelledCarriesTheReason() {
        TaskCancelledException e = assertThrows(TaskCancelledException.class,
                () -> cancelled(CancellationReason.SHUTDOWN).throwIfCancelled());
        assertEquals(CancellationReason.SHUTDOWN, e.reason());
    }

    @Test
    void missingReasonDefaultsToUserRequested() {
        TaskCancelledException e = assertThrows(TaskCancelledException.class,
                () -> cancelled(null).throwIfCancelled());
        assertEquals(CancellationReason.USER_REQUESTED, e.reason());
    }
}
