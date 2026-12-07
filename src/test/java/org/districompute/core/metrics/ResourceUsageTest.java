package org.districompute.core.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ResourceUsageTest {

    @Test
    void minusSubtractsEachCounter() {
        ResourceUsage end = new ResourceUsage(500, 7, 30, 4096);
        ResourceUsage start = new ResourceUsage(200, 5, 10, 1024);
        assertEquals(new ResourceUsage(300, 2, 20, 3072), end.minus(start));
    }

    @Test
    void unavailableCountersStayUnavailable() {
        ResourceUsage end = new ResourceUsage(-1, 7, 30, 100);
        ResourceUsage start = new ResourceUsage(100, 5, -1, 50);
        ResourceUsage delta = end.minus(start);
        assertEquals(-1, delta.processCpuNanos());
        assertEquals(-1, delta.gcMillis());
        assertEquals(2, delta.gcCount());
    }

    @Test
    void deltasAreNeverNegative() {
        assertEquals(0, new ResourceUsage(1, 1, 1, 1).minus(new ResourceUsage(5, 5, 5, 5)).gcCount());
    }

    @Test
    void captureReturnsPlausibleValues() {
        ResourceUsage usage = ResourceUsage.capture();
        assertTrue(usage.gcCount() >= -1);
        assertTrue(usage.processCpuNanos() >= -1);
        long before = ResourceUsage.currentThreadAllocatedBytes();
        byte[] garbage = new byte[1 << 20];
        long after = ResourceUsage.currentThreadAllocatedBytes();
        assertTrue(before == -1 || after >= before + garbage.length);
    }
}
