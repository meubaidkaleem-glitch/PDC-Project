package org.districompute.distributed.scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashSet;
import java.util.Set;
import org.districompute.core.algorithm.AlgorithmRef;
import org.districompute.core.task.TaskPriority;
import org.junit.jupiter.api.Test;

class SchedulingRequestTest {

    private static final TaskRequirements REQ = new TaskRequirements(AlgorithmRef.of("primes.count", "1.0.0"), 1, 1,
            1, TaskPriority.NORMAL);

    @Test
    void setsAreCopied() {
        Set<String> excluded = new HashSet<>(Set.of("w1"));
        SchedulingRequest request = new SchedulingRequest("t", "t/p0", 1, REQ, excluded, Set.of());
        excluded.add("w2");
        assertEquals(Set.of("w1"), request.excludedWorkers());
    }

    @Test
    void requiresRequirementsAndSets() {
        assertThrows(NullPointerException.class, () -> new SchedulingRequest("t", "p", 1, null, Set.of(), Set.of()));
        assertThrows(NullPointerException.class, () -> new SchedulingRequest("t", "p", 1, REQ, null, Set.of()));
    }
}
