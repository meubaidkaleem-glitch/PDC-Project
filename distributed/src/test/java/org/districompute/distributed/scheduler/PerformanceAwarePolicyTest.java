package org.districompute.distributed.scheduler;

import static org.districompute.distributed.scheduler.PolicyTestSupport.request;
import static org.districompute.distributed.scheduler.PolicyTestSupport.worker;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class PerformanceAwarePolicyTest {

    private final PerformanceAwarePolicy policy = new PerformanceAwarePolicy();

    @Test
    void estimateAddsComputeAndTransferTime() {
        SchedulingRequest request = request(1e6, 2_000_000, 1);
        assertEquals(1.0 + 2.0, PerformanceAwarePolicy.estimate(request, worker("w", 1, 0, 1, 1, 1e6, 1e6, 0, 0)),
                1e-9);
        assertEquals(1.0, PerformanceAwarePolicy.estimate(request, worker("w", 1, 0, 1, 1, 1e6, 0, 0, 0)), 1e-9);
    }

    @Test
    void measuresUnknownWorkersFirst() {
        SchedulingPolicy.Choice choice = policy.choose(request(1e6, 0, 1), List.of(
                worker("fast", 1, 0, 1, 1, 1e9, 0, 0, 0), worker("new", 1, 0, 1, 1, 0, 0, 0, 0)), 0);
        assertEquals("new", choice.selected().workerId());
        assertTrue(choice.explanation().contains("measured first"));
    }

    @Test
    void picksTheFastestEstimate() {
        SchedulingPolicy.Choice choice = policy.choose(request(1e6, 1_000_000, 1), List.of(
                worker("cpu", 1, 0, 1, 1, 4e6, 1e5, 0, 0),
                worker("net", 1, 0, 1, 1, 2e6, 1e8, 0, 0)), 0);
        assertEquals("net", choice.selected().workerId());
        assertTrue(choice.explanation().contains("; cpu "));
        assertEquals(PolicyName.PERFORMANCE_AWARE, policy.name());
    }
}
