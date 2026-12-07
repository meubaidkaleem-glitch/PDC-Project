package org.districompute.distributed.scheduler;

import static org.districompute.distributed.scheduler.PolicyTestSupport.request;
import static org.districompute.distributed.scheduler.PolicyTestSupport.simple;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class RoundRobinPolicyTest {

    private final List<Candidate> workers = List.of(simple("w1", 1, 0), simple("w2", 1, 0), simple("w3", 1, 0));

    @Test
    void rotatesThroughWorkersInIdOrder() {
        RoundRobinPolicy policy = new RoundRobinPolicy();
        assertEquals(PolicyName.ROUND_ROBIN, policy.name());
        StringBuilder order = new StringBuilder();
        for (int i = 0; i < 5; i++) {
            order.append(policy.choose(request(1, 1, 1), workers, 0).selected().workerId()).append(' ');
        }
        assertEquals("w1 w2 w3 w1 w2 ", order.toString());
    }

    @Test
    void skipsWorkersThatAreNotEligible() {
        RoundRobinPolicy policy = new RoundRobinPolicy();
        policy.choose(request(1, 1, 1), workers, 0);
        SchedulingPolicy.Choice choice = policy.choose(request(1, 1, 1), List.of(workers.get(0), workers.get(2)), 0);
        assertEquals("w3", choice.selected().workerId());
        assertTrue(choice.explanation().contains("follows w1"));
    }

    @Test
    void firstChoiceStartsTheRotation() {
        assertTrue(new RoundRobinPolicy().choose(request(1, 1, 1), workers, 0).explanation()
                .contains("starts the rotation"));
    }
}
