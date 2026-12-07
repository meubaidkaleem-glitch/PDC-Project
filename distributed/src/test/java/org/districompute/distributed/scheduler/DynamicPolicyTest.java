package org.districompute.distributed.scheduler;

import static org.districompute.distributed.scheduler.PolicyTestSupport.request;
import static org.districompute.distributed.scheduler.PolicyTestSupport.worker;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class DynamicPolicyTest {

    private final DynamicPolicy policy = new DynamicPolicy();

    @Test
    void prefersTheLongestIdleWorker() {
        SchedulingPolicy.Choice choice = policy.choose(request(1, 1, 1), List.of(
                worker("w1", 2, 0, 1, 1, 0, 0, 5_000_000, 0),
                worker("w2", 2, 0, 1, 1, 0, 0, 9_000_000, 0)), 0);
        assertEquals("w2", choice.selected().workerId());
        assertEquals("dynamic: w2 has waited longest for work (idle 9 ms)", choice.explanation());
    }

    @Test
    void withoutIdleWorkersPicksTheLeastRecentlyAssigned() {
        SchedulingPolicy.Choice choice = policy.choose(request(1, 1, 1), List.of(
                worker("w1", 2, 1, 1, 1, 0, 0, 0, 300),
                worker("w2", 2, 1, 1, 1, 0, 0, 0, 100)), 0);
        assertEquals("w2", choice.selected().workerId());
        assertTrue(choice.explanation().startsWith("dynamic: no worker is idle"));
        assertEquals(PolicyName.DYNAMIC, policy.name());
    }
}
