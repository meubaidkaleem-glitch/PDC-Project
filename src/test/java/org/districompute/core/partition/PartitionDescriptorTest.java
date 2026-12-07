package org.districompute.core.partition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.DistriComputeException;
import org.districompute.core.algorithm.AlgorithmRef;
import org.districompute.core.serialization.SchemaVersion;
import org.junit.jupiter.api.Test;

class PartitionDescriptorTest {

    private static final AlgorithmRef ALG = AlgorithmRef.of("primes.count");
    private static final RangeBounds BOUNDS = new RangeBounds(0, 10);

    private static PartitionDescriptor descriptor(String id, int index, int count) {
        return new PartitionDescriptor(SchemaVersion.CURRENT, id, "task", ALG, index, count, BOUNDS, "count", true);
    }

    @Test
    void idOfJoinsTaskAndIndex() {
        assertEquals("task/p3", PartitionDescriptor.idOf("task", 3));
    }

    @Test
    void acceptsAConsistentDescriptor() {
        assertEquals(2, descriptor("task/p2", 2, 4).index());
    }

    @Test
    void rejectsIndexOutsideCount() {
        assertThrows(IllegalArgumentException.class, () -> descriptor("task/p4", 4, 4));
        assertThrows(IllegalArgumentException.class, () -> descriptor("task/p-1", -1, 4));
        assertThrows(IllegalArgumentException.class, () -> descriptor("task/p0", 0, 0));
    }

    @Test
    void rejectsAMismatchedPartitionId() {
        assertThrows(IllegalArgumentException.class, () -> descriptor("task/p1", 2, 4));
    }

    @Test
    void rejectsIncompatibleSchemaVersion() {
        assertThrows(DistriComputeException.class, () -> new PartitionDescriptor(
                "2.0", "task/p0", "task", ALG, 0, 1, BOUNDS, "count", true));
    }
}
