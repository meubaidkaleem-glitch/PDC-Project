package org.districompute.core.algorithm.sort;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.districompute.core.execution.CancellationToken;
import org.junit.jupiter.api.Test;

class SortDistributionTest {

    private static long[] gen(SortDistribution d, int size) {
        return d.generate(size, 42, CancellationToken.NONE);
    }

    private static boolean ascending(long[] values) {
        for (int i = 1; i < values.length; i++) {
            if (values[i - 1] > values[i]) {
                return false;
            }
        }
        return true;
    }

    @Test
    void generationIsDeterministic() {
        for (SortDistribution d : SortDistribution.values()) {
            assertArrayEquals(gen(d, 500), gen(d, 500), d.name());
        }
    }

    @Test
    void sortedIsAscendingAndReversedIsDescending() {
        assertTrue(ascending(gen(SortDistribution.SORTED, 1000)));
        long[] reversed = gen(SortDistribution.REVERSED, 1000);
        for (int i = 1; i < reversed.length; i++) {
            assertTrue(reversed[i - 1] > reversed[i]);
        }
    }

    @Test
    void nearlySortedIsNotQuiteSorted() {
        long[] values = gen(SortDistribution.NEARLY_SORTED, 10_000);
        long inversions = 0;
        for (int i = 1; i < values.length; i++) {
            if (values[i - 1] > values[i]) {
                inversions++;
            }
        }
        assertTrue(inversions > 0 && inversions <= 2L * values.length / 100, "inversions=" + inversions);
    }

    @Test
    void fewUniqueHasAtMostSixteenValues() {
        assertTrue(Arrays.stream(gen(SortDistribution.FEW_UNIQUE, 5000)).distinct().count() <= 16);
    }

    @Test
    void handlesEmptyAndSingleElementArrays() {
        for (SortDistribution d : SortDistribution.values()) {
            assertEquals(0, gen(d, 0).length);
            assertEquals(1, gen(d, 1).length);
        }
    }
}
