package org.districompute.distributed.scheduler;

import static org.districompute.distributed.scheduler.PolicyTestSupport.request;
import static org.districompute.distributed.scheduler.PolicyTestSupport.simple;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class LeastLoadedPolicyTest {

    private final LeastLoadedPolicy policy = new LeastLoadedPolicy();

    @Test
    void picksTheLowestUtilization() {
        SchedulingPolicy.Choice choice = policy.choose(request(1, 1, 1),
                List.of(simple("w1", 2, 1), simple("w2", 4, 1), simple("w3", 1, 0)), 0);
        assertEquals("w3", choice.selected().workerId());
        assertTrue(choice.explanation().contains("the lowest of 3 eligible workers"));
    }

    @Test
    void breaksTiesByAssignedThenId() {
        assertEquals("w2", policy.choose(request(1, 1, 1), List.of(simple("w1", 4, 2), simple("w2", 2, 1)), 0)
                .selected().workerId());
        assertEquals("a", policy.choose(request(1, 1, 1), List.of(simple("b", 2, 0), simple("a", 2, 0)), 0)
                .selected().workerId());
    }

    @Test
    void explainsASingleCandidate() {
        assertEquals("least loaded: w1 uses 1 of 4 slots (25%)",
                policy.choose(request(1, 1, 1), List.of(simple("w1", 4, 1)), 0).explanation());
        assertEquals(PolicyName.LEAST_LOADED, policy.name());
    }
}
