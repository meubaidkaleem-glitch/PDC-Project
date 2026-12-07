package org.districompute.core.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ExecutionMetricsTest {

    @Test
    void noneMarksJvmCountersAsUnavailable() {
        assertEquals(0, ExecutionMetrics.NONE.executionNanos());
        assertEquals(-1, ExecutionMetrics.NONE.cpuNanos());
        assertEquals(-1, ExecutionMetrics.NONE.gcCount());
        assertEquals(-1, ExecutionMetrics.NONE.gcMillis());
        assertEquals(-1, ExecutionMetrics.NONE.allocatedBytes());
    }

    @Test
    void overheadIsWallTimeNotExplainedByBusyThreads() {
        assertEquals(200, ExecutionMetrics.schedulingOverhead(1000, 3200, 4));
    }

    @Test
    void overheadIsNeverNegative() {
        assertEquals(0, ExecutionMetrics.schedulingOverhead(100, 1000, 2));
    }

    @Test
    void zeroThreadsCountAsOne() {
        assertEquals(400, ExecutionMetrics.schedulingOverhead(1000, 600, 0));
    }
}
