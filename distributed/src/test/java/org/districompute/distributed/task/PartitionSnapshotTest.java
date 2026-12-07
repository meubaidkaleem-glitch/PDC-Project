package org.districompute.distributed.task;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.districompute.core.partition.PartitionStatus;
import org.junit.jupiter.api.Test;

class PartitionSnapshotTest {

    @Test
    void copiesTheAttemptList() {
        List<AttemptSnapshot> attempts = new ArrayList<>();
        PartitionSnapshot snapshot = new PartitionSnapshot(0, "t1/p0", PartitionStatus.PENDING, attempts);
        attempts.add(null);
        assertTrue(snapshot.attempts().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.attempts().add(null));
    }

    @Test
    void keepsItsFields() {
        PartitionSnapshot snapshot = new PartitionSnapshot(3, "t1/p3", PartitionStatus.RUNNING, List.of());
        assertEquals(3, snapshot.index());
        assertEquals("t1/p3", snapshot.partitionId());
        assertEquals(PartitionStatus.RUNNING, snapshot.status());
    }
}
