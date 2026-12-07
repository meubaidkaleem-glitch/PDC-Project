package org.districompute.distributed.registry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.districompute.core.algorithm.AlgorithmId;
import org.junit.jupiter.api.Test;

class WorkerSnapshotTest {

    private static WorkerSnapshot snapshot(int max, int assigned, List<PerformanceStats> performance) {
        return new WorkerSnapshot("w1", WorkerStatus.ACTIVE, null, Instant.EPOCH, "s1", "127.0.0.1:1", "host",
                Instant.EPOCH, 1, null, null, max, assigned, WorkerLoad.NONE,
                new WorkerCounters(0, 0, 0, 0, 0, 0, 0, 0), performance);
    }

    @Test
    void freeSlotsIsNeverNegative() {
        assertEquals(3, snapshot(4, 1, List.of()).freeSlots());
        assertEquals(0, snapshot(2, 5, List.of()).freeSlots());
    }

    @Test
    void performanceIsCopied() {
        List<PerformanceStats> stats = new ArrayList<>(List.of(
                new PerformanceStats(AlgorithmId.of("primes.count"), 1, 1, 0, 1)));
        WorkerSnapshot snapshot = snapshot(1, 0, stats);
        stats.clear();
        assertEquals(1, snapshot.performance().size());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.performance().clear());
    }
}
