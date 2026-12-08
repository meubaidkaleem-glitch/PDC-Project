package org.districompute.plugins.collatz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.districompute.core.algorithm.AlgorithmId;
import org.districompute.core.execution.EngineConfig;
import org.districompute.core.execution.ExecutionMode;
import org.districompute.core.execution.LocalExecutionEngine;
import org.districompute.core.registry.AlgorithmRegistry;
import org.districompute.core.result.TaskResult;
import org.districompute.core.task.TaskSpec;
import org.districompute.core.task.TaskStatus;
import org.junit.jupiter.api.Test;

class LongestCollatzChainAlgorithmTest {

    @Test
    void coreFindsThePlugInAndRunsItInEveryLocalMode() {
        AlgorithmRegistry registry = AlgorithmRegistry.loadDefault();
        assertTrue(registry.info(AlgorithmId.of(LongestCollatzChainAlgorithm.ID)).isPresent(), "ServiceLoader");
        try (LocalExecutionEngine engine = new LocalExecutionEngine(registry, EngineConfig.defaults())) {
            TaskResult sequential = engine.execute(TaskSpec.builder(LongestCollatzChainAlgorithm.ID)
                    .parameter("limit", 1_000_000).build()).taskResult();
            TaskResult threaded = engine.execute(TaskSpec.builder(LongestCollatzChainAlgorithm.ID)
                    .parameter("limit", 1_000_000).mode(ExecutionMode.MULTITHREADED_CPU).maxThreads(4).build())
                    .taskResult();
            for (TaskResult r : new TaskResult[] {sequential, threaded}) {
                assertEquals(TaskStatus.COMPLETED, r.status(), String.valueOf(r.error()));
                // Project Euler 14: below one million, 837,799 has the longest chain, 524 steps.
                assertEquals(837_799L, ((Number) r.result().values().get("start")).longValue());
                assertEquals(524L, ((Number) r.result().values().get("steps")).longValue());
            }
            assertEquals(sequential.result().digest(), threaded.result().digest());
        }
    }

    @Test
    void verificationRejectsAWrongWinner() {
        LongestCollatzChainAlgorithm algorithm = new LongestCollatzChainAlgorithm();
        assertFalse(algorithm.verify(1000L, new LongestCollatzChainAlgorithm.Best(27, 100), null).passed());
        assertEquals(111, LongestCollatzChainAlgorithm.steps(27));
    }
}
