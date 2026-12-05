package org.districompute.core.algorithm.sort;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.districompute.core.execution.CancellationToken;
import org.districompute.core.execution.ExecutionContext;
import org.districompute.core.execution.ExecutionMode;
import org.districompute.core.execution.LocalExecutionEngine;
import org.districompute.core.registry.AlgorithmInfo;
import org.districompute.core.registry.AlgorithmRegistry;
import org.districompute.core.result.TaskResult;
import org.districompute.core.task.TaskSpec;
import org.districompute.core.task.TaskStatus;
import org.junit.jupiter.api.Test;

/** {@code sort.insertion}: a sequential quadratic baseline that agrees with {@code sort.merge}. */
class InsertionSortTest {

    private final InsertionSortAlgorithm algorithm = new InsertionSortAlgorithm();

    @Test
    void sortsLikeTheJdk() {
        for (SortDistribution distribution : SortDistribution.values()) {
            long[] input = distribution.generate(3_001, 9, CancellationToken.NONE);
            long[] sorted = algorithm.computeSequential(input, ExecutionContext.unmanaged());
            long[] expected = input.clone();
            Arrays.sort(expected);
            assertArrayEquals(expected, sorted, distribution.name());
            assertTrue(algorithm.verify(input, sorted, ExecutionContext.unmanaged()).passed());
        }
        assertArrayEquals(new long[0], algorithm.computeSequential(new long[0], ExecutionContext.unmanaged()));
        assertArrayEquals(new long[] {Long.MIN_VALUE, -1, 0, 0, Long.MAX_VALUE}, algorithm.computeSequential(
                new long[] {0, Long.MAX_VALUE, -1, Long.MIN_VALUE, 0}, ExecutionContext.unmanaged()));
    }

    @Test
    void producesTheSameResultAsMergeSort() {
        try (LocalExecutionEngine engine = LocalExecutionEngine.withDefaults()) {
            Map<String, Object> parameters = Map.of("size", 5_000, "distribution", "FEW_UNIQUE", "seed", 3);
            TaskResult insertion = engine.execute(TaskSpec.builder(InsertionSortAlgorithm.ID)
                    .parameters(parameters).build()).taskResult();
            TaskResult merge = engine.execute(TaskSpec.builder(MergeSortAlgorithm.ID)
                    .parameters(parameters).build()).taskResult();
            assertEquals(TaskStatus.COMPLETED, insertion.status());
            assertEquals(merge.result().digest(), insertion.result().digest());
            TaskResult inline = engine.execute(TaskSpec.builder(InsertionSortAlgorithm.ID)
                    .parameters(Map.of("input", "INLINE", "values", List.of(3, 1, 2))).build()).taskResult();
            assertEquals(List.of(1L, 2L, 3L), inline.result().values().get("head"));
        }
    }

    @Test
    void isSequentialOnlyAndRejectsUnsortedOutput() {
        AlgorithmInfo info = AlgorithmRegistry.of(algorithm).catalog().get(0);
        assertEquals(List.of(ExecutionMode.SEQUENTIAL_CPU), info.capabilities().supportedModes());
        assertFalse(info.capabilities().distributable());
        assertFalse(algorithm.verify(new long[] {2, 1}, new long[] {2, 1}, ExecutionContext.unmanaged()).passed());
        assertFalse(algorithm.verify(new long[] {2, 1}, new long[] {1, 1}, ExecutionContext.unmanaged()).passed());
    }
}
