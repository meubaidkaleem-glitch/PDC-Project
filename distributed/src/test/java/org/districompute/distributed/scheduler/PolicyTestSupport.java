package org.districompute.distributed.scheduler;

import java.util.Set;
import org.districompute.core.algorithm.AlgorithmRef;
import org.districompute.core.task.TaskPriority;
import org.districompute.distributed.registry.WorkerStatus;

/** Builders for the scheduling policy tests. */
final class PolicyTestSupport {

    private PolicyTestSupport() {
    }

    static SchedulingRequest request(double operations, long payloadBytes, long memoryBytes) {
        return new SchedulingRequest("t", "t/p0", 1, new TaskRequirements(AlgorithmRef.of("primes.count", "1.0.0"),
                operations, payloadBytes, memoryBytes, TaskPriority.NORMAL), Set.of(), Set.of());
    }

    static Candidate worker(String id, int maxSlots, int assigned, int cores, long taskMemory, double opsPerSecond,
            double transferPerSecond, long idleNanos, long lastAssignedNanos) {
        return new Candidate(id, WorkerStatus.ACTIVE, maxSlots, assigned, cores, taskMemory, 1 << 20, -1,
                opsPerSecond, transferPerSecond, opsPerSecond > 0 ? 3 : 0, idleNanos, lastAssignedNanos);
    }

    static Candidate simple(String id, int maxSlots, int assigned) {
        return worker(id, maxSlots, assigned, 4, 1L << 30, 0, 0, 0, 0);
    }
}
