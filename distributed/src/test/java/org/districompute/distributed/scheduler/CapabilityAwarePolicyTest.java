package org.districompute.distributed.scheduler;

import static org.districompute.distributed.scheduler.PolicyTestSupport.request;
import static org.districompute.distributed.scheduler.PolicyTestSupport.worker;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class CapabilityAwarePolicyTest {

    private final CapabilityAwarePolicy policy = new CapabilityAwarePolicy();

    @Test
    void idleCoresScaleWithFreeSlots() {
        assertEquals(6.0, CapabilityAwarePolicy.idleCores(worker("w", 4, 1, 8, 1, 0, 0, 0, 0)));
        assertEquals(0.0, CapabilityAwarePolicy.idleCores(worker("w", 0, 0, 8, 1, 0, 0, 0, 0)));
    }

    @Test
    void prefersMoreIdleCores() {
        SchedulingPolicy.Choice choice = policy.choose(request(1, 1, 100), List.of(
                worker("small", 2, 0, 2, 1000, 0, 0, 0, 0),
                worker("big", 2, 0, 16, 1000, 0, 0, 0, 0)), 0);
        assertEquals("big", choice.selected().workerId());
        assertTrue(choice.explanation().startsWith("capability-aware: big has 16.0 idle cores"));
    }

    @Test
    void memoryHeadroomBreaksCoreTies() {
        assertEquals("roomy", policy.choose(request(1, 1, 100), List.of(
                worker("tight", 1, 0, 4, 200, 0, 0, 0, 0),
                worker("roomy", 1, 0, 4, 800, 0, 0, 0, 0)), 0).selected().workerId());
    }

    @Test
    void lowerIdWinsFullTies() {
        assertEquals("a", policy.choose(request(1, 1, 1), List.of(
                worker("b", 1, 0, 4, 1, 0, 0, 0, 0), worker("a", 1, 0, 4, 1, 0, 0, 0, 0)), 0).selected().workerId());
        assertEquals(PolicyName.CAPABILITY_AWARE, policy.name());
    }
}
