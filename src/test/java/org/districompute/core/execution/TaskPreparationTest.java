package org.districompute.core.execution;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.districompute.core.DistriComputeException;
import org.districompute.core.ErrorCode;
import org.districompute.core.algorithm.AlgorithmRef;
import org.districompute.core.resource.DataDependency;
import org.districompute.core.resource.ParallelismProfile;
import org.districompute.core.resource.WorkloadProfile;
import org.junit.jupiter.api.Test;

class TaskPreparationTest {

    private static WorkloadProfile needing(long bytes) {
        return new WorkloadProfile(AlgorithmRef.of("matrix.multiply"), Map.of(), 1, "op", "O(1)", 0, 0, bytes,
                ParallelismProfile.sequentialOnly(DataDependency.NONE));
    }

    @Test
    void smallWorkloadsFit() {
        assertDoesNotThrow(() -> TaskPreparation.checkMemory(needing(1024), null, 0.8));
    }

    @Test
    void theTaskCapLimitsTheBudget() {
        DistriComputeException e = assertThrows(DistriComputeException.class,
                () -> TaskPreparation.checkMemory(needing(2048), 1024L, 1.0));
        assertEquals(ErrorCode.RESOURCE_EXHAUSTED, e.code());
        assertTrue(e.getMessage().contains("task cap"));
    }

    @Test
    void workloadsLargerThanTheHeapAreRefused() {
        long tooMuch = Runtime.getRuntime().maxMemory() + 1;
        DistriComputeException e = assertThrows(DistriComputeException.class,
                () -> TaskPreparation.checkMemory(needing(tooMuch), null, 1.0));
        assertEquals(ErrorCode.RESOURCE_EXHAUSTED, e.code());
    }
}
