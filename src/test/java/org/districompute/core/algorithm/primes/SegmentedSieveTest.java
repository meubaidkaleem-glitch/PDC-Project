package org.districompute.core.algorithm.primes;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.atomic.AtomicLong;
import org.districompute.core.execution.CancellationToken;
import org.districompute.core.execution.ProgressReporter;
import org.junit.jupiter.api.Test;

class SegmentedSieveTest {

    private static long count(long lower, long upper) {
        int[] base = SegmentedSieve.oddPrimesUpTo(SegmentedSieve.isqrt(upper));
        return SegmentedSieve.countPrimes(lower, upper, base, CancellationToken.NONE, ProgressReporter.NONE);
    }

    @Test
    void isqrtIsExact() {
        assertEquals(0, SegmentedSieve.isqrt(0));
        assertEquals(3, SegmentedSieve.isqrt(15));
        assertEquals(4, SegmentedSieve.isqrt(16));
        assertEquals(3_037_000_499L, SegmentedSieve.isqrt(Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> SegmentedSieve.isqrt(-1));
    }

    @Test
    void oddPrimesUpTo() {
        assertArrayEquals(new int[0], SegmentedSieve.oddPrimesUpTo(2));
        assertArrayEquals(new int[] {3, 5, 7, 11, 13}, SegmentedSieve.oddPrimesUpTo(13));
        assertThrows(IllegalArgumentException.class, () -> SegmentedSieve.oddPrimesUpTo(Integer.MAX_VALUE));
    }

    @Test
    void countsPrimesInRanges() {
        assertEquals(4, count(0, 10));
        assertEquals(1, count(2, 2));
        assertEquals(0, count(24, 28));
        assertEquals(21, count(100, 200));
        assertEquals(78498, count(0, 1_000_000));
    }

    @Test
    void rangesSpanningSeveralSegmentsAddUp() {
        long split = 3L * SegmentedSieve.SEGMENT_ODDS + 17;
        long upper = 2_000_000;
        assertEquals(count(0, upper), count(0, split) + count(split + 1, upper));
    }

    @Test
    void reportsProgressForTheWholeRange() {
        AtomicLong advanced = new AtomicLong();
        ProgressReporter progress = new ProgressReporter() {
            @Override
            public void start(long totalUnits, String unit) {
            }

            @Override
            public void advance(long units) {
                advanced.addAndGet(units);
            }
        };
        SegmentedSieve.countPrimes(50, 5000, SegmentedSieve.oddPrimesUpTo(71), CancellationToken.NONE, progress);
        assertEquals(5000 - 50 + 1, advanced.get());
    }

    @Test
    void rejectsInvalidRanges() {
        assertThrows(IllegalArgumentException.class,
                () -> SegmentedSieve.countPrimes(-1, 5, new int[0], CancellationToken.NONE, ProgressReporter.NONE));
        assertThrows(IllegalArgumentException.class,
                () -> SegmentedSieve.countPrimes(9, 5, new int[0], CancellationToken.NONE, ProgressReporter.NONE));
    }
}
