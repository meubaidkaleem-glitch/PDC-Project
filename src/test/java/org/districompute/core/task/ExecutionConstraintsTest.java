package org.districompute.core.task;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.execution.ExecutionMode;
import org.districompute.core.partition.PartitioningOptions;
import org.junit.jupiter.api.Test;

class ExecutionConstraintsTest {

    @Test
    void ofLeavesLimitsUnsetAndUsesDefaultPartitioning() {
        ExecutionConstraints c = ExecutionConstraints.of(ExecutionMode.MULTITHREADED_CPU);
        assertEquals(ExecutionMode.MULTITHREADED_CPU, c.mode());
        assertNull(c.maxThreads());
        assertNull(c.timeoutMillis());
        assertNull(c.maxMemoryBytes());
        assertSame(PartitioningOptions.defaults(), c.partitioning());
    }

    @Test
    void keepsExplicitPartitioning() {
        PartitioningOptions options = PartitioningOptions.ofPartitions(8);
        assertSame(options,
                new ExecutionConstraints(ExecutionMode.SEQUENTIAL_CPU, 2, options, 1000L, 1L << 20).partitioning());
    }

    @Test
    void rejectsNonPositiveLimits() {
        assertThrows(IllegalArgumentException.class,
                () -> new ExecutionConstraints(ExecutionMode.SEQUENTIAL_CPU, 0, null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> new ExecutionConstraints(ExecutionMode.SEQUENTIAL_CPU, null, null, 0L, null));
        assertThrows(IllegalArgumentException.class,
                () -> new ExecutionConstraints(ExecutionMode.SEQUENTIAL_CPU, null, null, null, -1L));
    }

    @Test
    void requiresAMode() {
        assertThrows(NullPointerException.class, () -> ExecutionConstraints.of(null));
    }
}
