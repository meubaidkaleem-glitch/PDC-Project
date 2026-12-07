package org.districompute.distributed.recovery;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FailureKindTest {

    @Test
    void workerFaultsCountAgainstTheRetryBudget() {
        assertTrue(FailureKind.WORKER_LOST.countsAgainstBudget());
        assertTrue(FailureKind.TIMED_OUT.countsAgainstBudget());
        assertTrue(FailureKind.INVALID_RESULT.countsAgainstBudget());
        assertTrue(FailureKind.NOT_ACCEPTED.countsAgainstBudget());
    }

    @Test
    void schedulingAndAdministrativeEventsDoNot() {
        assertFalse(FailureKind.REJECTED.countsAgainstBudget());
        assertFalse(FailureKind.DISPATCH_FAILED.countsAgainstBudget());
        assertFalse(FailureKind.WORKER_STOPPED.countsAgainstBudget());
        assertFalse(FailureKind.WORKER_QUARANTINED.countsAgainstBudget());
    }
}
