package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.districompute.core.algorithm.AlgorithmId;
import org.districompute.core.execution.ExecutionMode;
import org.junit.jupiter.api.Test;

class WorkerCapabilitiesTest {

    @Test
    void findsSupportedAlgorithms() {
        WorkerCapabilities caps = ProtocolFixtures.capabilities(null,
                List.of(ProtocolFixtures.primes(ExecutionMode.SEQUENTIAL_CPU, ExecutionMode.DISTRIBUTED_CPU)));
        AlgorithmId primes = AlgorithmId.of("primes.count");
        assertTrue(caps.algorithm(primes).isPresent());
        assertTrue(caps.supports(primes, ExecutionMode.DISTRIBUTED_CPU));
        assertFalse(caps.supports(primes, ExecutionMode.GPU));
        assertFalse(caps.supports(AlgorithmId.of("sort.merge"), ExecutionMode.SEQUENTIAL_CPU));
    }

    @Test
    void defaultsGpuAndLabels() {
        WorkerCapabilities caps = ProtocolFixtures.capabilities(null, null);
        assertFalse(caps.gpu().available());
        assertEquals(List.of("not reported"), caps.gpu().unavailableReasons());
        assertTrue(caps.labels().isEmpty());
        assertTrue(caps.algorithms().isEmpty());
    }

    @Test
    void validatesLabels() {
        assertEquals(Map.of("zone", "eu-1"), ProtocolFixtures.capabilities(Map.of("zone", "eu-1"), null).labels());
        assertThrows(IllegalArgumentException.class,
                () -> ProtocolFixtures.capabilities(Map.of("bad key", "v"), null));
        assertThrows(IllegalArgumentException.class, () -> ProtocolFixtures.capabilities(Map.of("k", ""), null));
        Map<String, String> many = new HashMap<>();
        for (int i = 0; i < 33; i++) {
            many.put("k" + i, "v");
        }
        assertThrows(IllegalArgumentException.class, () -> ProtocolFixtures.capabilities(many, null));
    }

    @Test
    void validatesNumbersAndSchema() {
        assertThrows(IllegalArgumentException.class, () -> new WorkerCapabilities("9.9", "h", null, null, null, null,
                null, 1, 1, 1, 1, 1, 1024, null, null, null, false));
        assertThrows(IllegalArgumentException.class, () -> new WorkerCapabilities(WorkerCapabilities.SCHEMA_VERSION,
                "h", null, null, null, null, null, 0, 1, 1, 1, 1, 1024, null, null, null, false));
        assertThrows(IllegalArgumentException.class, () -> new WorkerCapabilities(WorkerCapabilities.SCHEMA_VERSION,
                "h", null, null, null, null, null, 1, 1, 1, 0, 1, 1024, null, null, null, false));
        assertThrows(IllegalArgumentException.class, () -> new WorkerCapabilities(WorkerCapabilities.SCHEMA_VERSION,
                "h", null, null, null, null, null, 1, 0, 1, 1, 1, 1024, null, null, null, false));
        assertThrows(IllegalArgumentException.class, () -> new WorkerCapabilities(WorkerCapabilities.SCHEMA_VERSION,
                "h", null, null, null, null, null, 1, 1, 1, 1, 1, 1023, null, null, null, false));
    }
}
