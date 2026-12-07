package org.districompute.core.registry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.districompute.core.algorithm.AlgorithmId;
import org.districompute.core.algorithm.ComputeAlgorithm;
import org.junit.jupiter.api.Test;

class BuiltInAlgorithmsTest {

    private final List<ComputeAlgorithm<?, ?>> algorithms = new BuiltInAlgorithms().algorithms();

    @Test
    void providesThirteenAlgorithms() {
        assertEquals(13, algorithms.size());
    }

    @Test
    void idsAreUnique() {
        Set<AlgorithmId> ids = algorithms.stream().map(a -> a.descriptor().id()).collect(Collectors.toSet());
        assertEquals(algorithms.size(), ids.size());
    }

    @Test
    void includesTheCoreFamilies() {
        Set<String> ids = algorithms.stream().map(a -> a.descriptor().id().value()).collect(Collectors.toSet());
        assertTrue(ids.contains("matrix.multiply"));
        assertTrue(ids.contains("primes.count"));
        assertTrue(ids.contains("sort.merge"));
    }

    @Test
    void returnsFreshInstancesEachCall() {
        assertNotSame(algorithms.get(0), new BuiltInAlgorithms().algorithms().get(0));
    }
}
