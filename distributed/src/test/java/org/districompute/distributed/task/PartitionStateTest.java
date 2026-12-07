package org.districompute.distributed.task;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.districompute.core.algorithm.AlgorithmRef;
import org.districompute.core.partition.PartitionDescriptor;
import org.districompute.core.partition.PartitionStatus;
import org.districompute.core.partition.RangeBounds;
import org.districompute.core.serialization.SchemaVersion;
import org.junit.jupiter.api.Test;

class PartitionStateTest {

    private static PartitionState state() {
        return new PartitionState(new PartitionDescriptor(SchemaVersion.CURRENT, "t1/p2", "t1",
                AlgorithmRef.of("primes.count"), 2, 4, new RangeBounds(0, 10), "count", true));
    }

    @Test
    void startsPendingWithNoAttempts() {
        PartitionState state = state();
        assertEquals(PartitionStatus.PENDING, state.status());
        assertEquals(2, state.index());
        assertEquals(1, state.nextAttemptNumber());
        assertTrue(state.attempts().isEmpty());
        assertTrue(state.live().isEmpty());
        assertFalse(state.queued());
    }

    @Test
    void failuresExcludeTheWorker() {
        PartitionState state = state();
        state.countFailure("w1");
        state.countFailure("w1");
        assertEquals(2, state.countedFailures());
        assertEquals(Set.of("w1"), state.excludedWorkers());
    }

    @Test
    void rejectionsExcludeOnlyWhenAsked() {
        PartitionState state = state();
        state.countRejection("w1", false);
        state.countRejection("w2", true);
        assertEquals(2, state.rejections());
        assertEquals(Set.of("w2"), state.excludedWorkers());
        assertEquals(0, state.countedFailures());
    }

    @Test
    void excludedWorkersAreReadOnly() {
        assertThrows(UnsupportedOperationException.class, () -> state().excludedWorkers().add("w9"));
    }

    @Test
    void settersUpdateStatusAndQueueFlag() {
        PartitionState state = state();
        state.setStatus(PartitionStatus.RUNNING);
        state.setQueued(true);
        assertEquals(PartitionStatus.RUNNING, state.status());
        assertTrue(state.queued());
    }

    @Test
    void snapshotCarriesIdentityAndStatus() {
        PartitionSnapshot snapshot = state().snapshot();
        assertEquals(2, snapshot.index());
        assertEquals("t1/p2", snapshot.partitionId());
        assertEquals(PartitionStatus.PENDING, snapshot.status());
        assertEquals(List.of(), snapshot.attempts());
    }
}
