package org.districompute.core.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.districompute.core.algorithm.AlgorithmRef;
import org.junit.jupiter.api.Test;

class WorkloadProfileTest {

    private static final ParallelismProfile SEQ = ParallelismProfile.sequentialOnly(DataDependency.NONE);

    private static WorkloadProfile profile(Map<String, Long> dims, double ops, long in, long out, long peak) {
        return new WorkloadProfile(AlgorithmRef.of("matrix.add"), dims, ops, "flop", "O(n^2)", in, out, peak, SEQ);
    }

    @Test
    void dimensionsKeepOrderAndAreImmutable() {
        Map<String, Long> dims = new LinkedHashMap<>();
        dims.put("rows", 2L);
        dims.put("cols", 3L);
        WorkloadProfile p = profile(dims, 6, 0, 0, 0);
        dims.put("extra", 1L);
        assertEquals(List.of("rows", "cols"), List.copyOf(p.dimensions().keySet()));
        assertThrows(UnsupportedOperationException.class, () -> p.dimensions().put("x", 1L));
    }

    @Test
    void rejectsNegativeOrNanOperations() {
        assertThrows(IllegalArgumentException.class, () -> profile(Map.of(), -1, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> profile(Map.of(), Double.NaN, 0, 0, 0));
    }

    @Test
    void rejectsNegativeByteCounts() {
        assertThrows(IllegalArgumentException.class, () -> profile(Map.of(), 0, -1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> profile(Map.of(), 0, 0, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> profile(Map.of(), 0, 0, 0, -1));
    }

    @Test
    void requiresAlgorithmAndParallelism() {
        assertThrows(NullPointerException.class,
                () -> new WorkloadProfile(null, Map.of(), 0, "op", "O(1)", 0, 0, 0, SEQ));
        assertThrows(NullPointerException.class,
                () -> new WorkloadProfile(AlgorithmRef.of("a.b"), Map.of(), 0, "op", "O(1)", 0, 0, 0, null));
    }
}
