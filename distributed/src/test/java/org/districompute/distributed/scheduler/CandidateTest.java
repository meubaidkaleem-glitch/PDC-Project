package org.districompute.distributed.scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.districompute.distributed.registry.WorkerStatus;
import org.junit.jupiter.api.Test;

class CandidateTest {

    static Candidate candidate(String id, int max, int assigned) {
        return new Candidate(id, WorkerStatus.ACTIVE, max, assigned, 4, 1L << 30, 1 << 20, 1L << 30, 0, 0, 0, 0, 0);
    }

    @Test
    void freeSlots() {
        assertEquals(3, candidate("w", 4, 1).freeSlots());
        assertEquals(0, candidate("w", 2, 3).freeSlots());
    }

    @Test
    void utilization() {
        assertEquals(0.25, candidate("w", 4, 1).utilization());
        assertEquals(1.0, candidate("w", 0, 0).utilization());
    }
}
