package org.districompute.core.registry;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.districompute.core.execution.ExecutionMode;
import org.districompute.core.partition.PartitionStrategyType;
import org.junit.jupiter.api.Test;

class AlgorithmCapabilitiesTest {

    @Test
    void reportsSupportedModes() {
        AlgorithmCapabilities caps = new AlgorithmCapabilities(
                List.of(ExecutionMode.SEQUENTIAL_CPU, ExecutionMode.MULTITHREADED_CPU, ExecutionMode.DISTRIBUTED_CPU),
                PartitionStrategyType.RANGE, true, false);
        assertTrue(caps.supports(ExecutionMode.DISTRIBUTED_CPU));
        assertFalse(caps.supports(ExecutionMode.GPU));
    }

    @Test
    void sequentialIsMandatory() {
        assertThrows(IllegalArgumentException.class, () -> new AlgorithmCapabilities(
                List.of(ExecutionMode.MULTITHREADED_CPU), null, false, false));
    }

    @Test
    void flagsMustMatchModes() {
        assertThrows(IllegalArgumentException.class, () -> new AlgorithmCapabilities(
                List.of(ExecutionMode.SEQUENTIAL_CPU), PartitionStrategyType.RANGE, true, false));
        assertThrows(IllegalArgumentException.class, () -> new AlgorithmCapabilities(
                List.of(ExecutionMode.SEQUENTIAL_CPU, ExecutionMode.GPU), null, false, false));
    }

    @Test
    void distributableNeedsAPartitionStrategy() {
        assertThrows(NullPointerException.class, () -> new AlgorithmCapabilities(
                List.of(ExecutionMode.SEQUENTIAL_CPU, ExecutionMode.DISTRIBUTED_CPU), null, true, false));
    }
}
