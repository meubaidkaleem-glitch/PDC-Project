package org.districompute.core.partition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class PartitioningOptionsTest {

    @Test
    void defaultsLeaveEverythingUnset() {
        PartitioningOptions d = PartitioningOptions.defaults();
        assertSame(d, PartitioningOptions.defaults());
        assertNull(d.targetPartitions());
        assertNull(d.partitionSize());
        assertNull(d.blockRows());
        assertNull(d.blockCols());
    }

    @Test
    void factoriesSetOneDimension() {
        assertEquals(4, PartitioningOptions.ofPartitions(4).targetPartitions());
        assertEquals(1000L, PartitioningOptions.ofPartitionSize(1000).partitionSize());
        PartitioningOptions blocks = PartitioningOptions.ofBlocks(32, 64);
        assertEquals(32, blocks.blockRows());
        assertEquals(64, blocks.blockCols());
    }

    @Test
    void rejectsNonPositiveValues() {
        assertThrows(IllegalArgumentException.class, () -> PartitioningOptions.ofPartitions(0));
        assertThrows(IllegalArgumentException.class, () -> PartitioningOptions.ofPartitionSize(-5));
        assertThrows(IllegalArgumentException.class, () -> PartitioningOptions.ofBlocks(1, 0));
    }
}
