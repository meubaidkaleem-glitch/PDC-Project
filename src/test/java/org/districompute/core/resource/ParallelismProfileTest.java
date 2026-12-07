package org.districompute.core.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.partition.PartitionStrategyType;
import org.junit.jupiter.api.Test;

class ParallelismProfileTest {

    @Test
    void sequentialOnlyHasOnePartitionAndNoStrategy() {
        ParallelismProfile p = ParallelismProfile.sequentialOnly(DataDependency.ITERATIVE);
        assertFalse(p.partitionable());
        assertNull(p.strategy());
        assertEquals(1, p.maxUsefulPartitions());
        assertEquals(DataDependency.ITERATIVE, p.dataDependency());
        assertEquals("none", p.aggregationComplexity());
    }

    @Test
    void partitionableProfilesNeedAStrategy() {
        assertThrows(IllegalArgumentException.class,
                () -> new ParallelismProfile(true, null, 4, DataDependency.REDUCTION, "O(p)"));
        assertEquals(PartitionStrategyType.RANGE,
                new ParallelismProfile(true, PartitionStrategyType.RANGE, 4, DataDependency.REDUCTION, "O(p)")
                        .strategy());
    }

    @Test
    void needsAtLeastOneUsefulPartition() {
        assertThrows(IllegalArgumentException.class,
                () -> new ParallelismProfile(false, null, 0, DataDependency.NONE, "none"));
    }
}
