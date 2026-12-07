package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.districompute.core.algorithm.AlgorithmRef;
import org.districompute.core.execution.ExecutionMode;
import org.junit.jupiter.api.Test;

class AlgorithmSupportTest {

    @Test
    void reportsModes() {
        AlgorithmSupport support = ProtocolFixtures.primes(ExecutionMode.SEQUENTIAL_CPU);
        assertTrue(support.supports(ExecutionMode.SEQUENTIAL_CPU));
        assertFalse(support.supports(ExecutionMode.MULTITHREADED_CPU));
    }

    @Test
    void requiresAVersionedAlgorithm() {
        assertThrows(NullPointerException.class,
                () -> new AlgorithmSupport(AlgorithmRef.of("primes.count"), List.of()));
        assertThrows(NullPointerException.class, () -> new AlgorithmSupport(null, List.of()));
    }

    @Test
    void nullModesMeanNone() {
        assertTrue(new AlgorithmSupport(AlgorithmRef.of("primes.count", "1.0.0"), null).modes().isEmpty());
    }

    @Test
    void limitsTheModeList() {
        List<ExecutionMode> tooMany = List.of(ExecutionMode.values()[0], ExecutionMode.values()[0],
                ExecutionMode.values()[0], ExecutionMode.values()[0], ExecutionMode.values()[0],
                ExecutionMode.values()[0]);
        assertThrows(IllegalArgumentException.class,
                () -> new AlgorithmSupport(AlgorithmRef.of("primes.count", "1.0.0"), tooMany));
    }
}
