package org.districompute.core.execution;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ExecutionModeTest {

    @Test
    void cpuModesOnThisMachineAreLocal() {
        assertTrue(ExecutionMode.SEQUENTIAL_CPU.isLocal());
        assertTrue(ExecutionMode.MULTITHREADED_CPU.isLocal());
    }

    @Test
    void remoteAndAcceleratedModesAreNotLocal() {
        assertFalse(ExecutionMode.DISTRIBUTED_CPU.isLocal());
        assertFalse(ExecutionMode.GPU.isLocal());
        assertFalse(ExecutionMode.HYBRID.isLocal());
    }
}
