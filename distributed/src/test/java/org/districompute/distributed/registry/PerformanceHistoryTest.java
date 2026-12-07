package org.districompute.distributed.registry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.districompute.core.algorithm.AlgorithmId;
import org.junit.jupiter.api.Test;

class PerformanceHistoryTest {

    private static final AlgorithmId PRIMES = AlgorithmId.of("primes.count");
    private static final AlgorithmId SORT = AlgorithmId.of("sort.merge");

    @Test
    void unknownAlgorithmsHaveNoStats() {
        assertTrue(new PerformanceHistory().stats(PRIMES).isEmpty());
        assertTrue(new PerformanceHistory().all().isEmpty());
    }

    @Test
    void firstSampleSetsTheRate() {
        PerformanceHistory history = new PerformanceHistory();
        history.observe(PRIMES, 1e6, 1_000_000_000L, 0, 0);
        PerformanceStats stats = history.stats(PRIMES).orElseThrow();
        assertEquals(1, stats.samples());
        assertEquals(1e6, stats.operationsPerSecond(), 1e-6);
        assertEquals(1000, stats.meanKernelMillis(), 1e-9);
        assertEquals(0, stats.transferBytesPerSecond());
    }

    @Test
    void laterSamplesAreSmoothed() {
        PerformanceHistory history = new PerformanceHistory();
        history.observe(PRIMES, 1e6, 1_000_000_000L, 1000, 1_000_000_000L);
        history.observe(PRIMES, 2e6, 1_000_000_000L, 3000, 1_000_000_000L);
        PerformanceStats stats = history.stats(PRIMES).orElseThrow();
        assertEquals(PerformanceHistory.ALPHA * 2e6 + (1 - PerformanceHistory.ALPHA) * 1e6,
                stats.operationsPerSecond(), 1e-6);
        assertEquals(PerformanceHistory.ALPHA * 3000 + (1 - PerformanceHistory.ALPHA) * 1000,
                stats.transferBytesPerSecond(), 1e-6);
        assertEquals(2, stats.samples());
    }

    @Test
    void samplesWithoutTimingStillCount() {
        PerformanceHistory history = new PerformanceHistory();
        history.observe(PRIMES, 0, 0, 0, 0);
        PerformanceStats stats = history.stats(PRIMES).orElseThrow();
        assertEquals(1, stats.samples());
        assertEquals(0, stats.operationsPerSecond());
    }

    @Test
    void tracksAlgorithmsSeparatelyInFirstSeenOrder() {
        PerformanceHistory history = new PerformanceHistory();
        history.observe(SORT, 10, 10, 0, 0);
        history.observe(PRIMES, 10, 10, 0, 0);
        assertEquals(SORT, history.all().get(0).algorithm());
        assertEquals(PRIMES, history.all().get(1).algorithm());
    }
}
