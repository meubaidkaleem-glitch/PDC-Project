package org.districompute.core.algorithm.sort;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.districompute.core.execution.CancellationToken;
import org.districompute.core.partition.ChunkBounds;
import org.districompute.core.partition.RangeBounds;
import org.junit.jupiter.api.Test;

class SortedRunTest {

    @Test
    void codecRoundTrips() {
        SortedRun run = new SortedRun(7, new long[] {1, 2, 3});
        SortedRun decoded = SortedRun.CODEC.decode(SortedRun.CODEC.encode(run));
        assertEquals(7, decoded.offset());
        assertArrayEquals(new long[] {1, 2, 3}, decoded.values());
    }

    @Test
    void problemAcceptsAMatchingSortedRun() {
        assertTrue(SortedRun.problem(new ChunkBounds(4, 3), new SortedRun(4, new long[] {1, 1, 2})).isEmpty());
    }

    @Test
    void problemReportsMismatches() {
        assertTrue(SortedRun.problem(new RangeBounds(0, 3), new SortedRun(0, new long[3])).isPresent());
        assertTrue(SortedRun.problem(new ChunkBounds(0, 3), new SortedRun(1, new long[3])).isPresent());
        assertTrue(SortedRun.problem(new ChunkBounds(0, 3), new SortedRun(0, new long[2])).isPresent());
        assertEquals("run is not sorted at index 2",
                SortedRun.problem(new ChunkBounds(0, 3), new SortedRun(0, new long[] {1, 5, 2})).orElseThrow());
    }

    @Test
    void mergeCombinesRunsInOrder() {
        List<SortedRun> runs = List.of(new SortedRun(0, new long[] {1, 4, 9}), new SortedRun(3, new long[0]),
                new SortedRun(3, new long[] {2, 3, 10}), new SortedRun(6, new long[] {4}));
        assertArrayEquals(new long[] {1, 2, 3, 4, 4, 9, 10}, SortedRun.merge(runs, CancellationToken.NONE));
    }

    @Test
    void mergeMatchesAFullSort() {
        Random random = new Random(1);
        List<SortedRun> runs = new ArrayList<>();
        List<Long> all = new ArrayList<>();
        for (int r = 0; r < 7; r++) {
            long[] values = random.longs(random.nextInt(200), -50, 50).sorted().toArray();
            runs.add(new SortedRun(0, values));
            Arrays.stream(values).forEach(all::add);
        }
        long[] expected = all.stream().mapToLong(Long::longValue).sorted().toArray();
        assertArrayEquals(expected, SortedRun.merge(runs, CancellationToken.NONE));
    }

    @Test
    void mergeOfNothingIsEmpty() {
        assertEquals(0, SortedRun.merge(List.of(), CancellationToken.NONE).length);
    }
}
