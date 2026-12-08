package org.districompute.core.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import org.districompute.core.partition.PartitioningOptions;
import org.districompute.core.serialization.SchemaVersion;
import org.junit.jupiter.api.Test;

class BenchmarkSuiteTest {

    private static final List<Map<String, Object>> PARAMS = List.of(Map.of("n", 1000));

    private static BenchmarkSuite suite(int warmup, int measured, List<Map<String, Object>> params,
            List<Integer> threads, boolean baseline) {
        return new BenchmarkSuite(SchemaVersion.CURRENT, "s", null, warmup, measured, "primes.count", params,
                threads, null, baseline);
    }

    @Test
    void fillsDefaults() {
        BenchmarkSuite s = suite(0, 1, PARAMS, null, true);
        assertEquals("", s.description());
        assertEquals(List.of(), s.threads());
        assertEquals(List.of(PartitioningOptions.defaults()), s.partitionings());
        assertEquals(1000L, s.parameterSets().get(0).get("n"));
    }

    @Test
    void validatesRunCounts() {
        assertThrows(IllegalArgumentException.class, () -> suite(-1, 1, PARAMS, null, true));
        assertThrows(IllegalArgumentException.class, () -> suite(0, 0, PARAMS, null, true));
    }

    @Test
    void needsParameterSets() {
        assertThrows(IllegalArgumentException.class, () -> suite(0, 1, List.of(), null, true));
        assertThrows(IllegalArgumentException.class, () -> suite(0, 1, null, null, true));
    }

    @Test
    void validatesThreadCounts() {
        assertThrows(IllegalArgumentException.class, () -> suite(0, 1, PARAMS, List.of(2, 0), true));
    }

    @Test
    void needsSomethingToRun() {
        assertThrows(IllegalArgumentException.class, () -> suite(0, 1, PARAMS, List.of(), false));
        assertEquals(List.of(4), suite(0, 1, PARAMS, List.of(4), false).threads());
    }
}
