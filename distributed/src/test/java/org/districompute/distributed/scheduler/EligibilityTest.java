package org.districompute.distributed.scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.districompute.core.algorithm.AlgorithmRef;
import org.districompute.core.execution.ExecutionMode;
import org.districompute.core.task.TaskPriority;
import org.districompute.distributed.protocol.AlgorithmSupport;
import org.districompute.distributed.protocol.WorkerCapabilities;
import org.districompute.distributed.registry.WorkerStatus;
import org.junit.jupiter.api.Test;

class EligibilityTest {

    private static WorkerCapabilities caps(String version, List<ExecutionMode> modes, long taskMemory, int message) {
        return new WorkerCapabilities(WorkerCapabilities.SCHEMA_VERSION, "h", null, null, null, null, null, 4,
                1L << 30, 1L << 30, 2, taskMemory, message,
                List.of(new AlgorithmSupport(AlgorithmRef.of("primes.count", version), modes)), null, Map.of(), false);
    }

    private static final WorkerCapabilities GOOD = caps("1.2.0",
            List.of(ExecutionMode.SEQUENTIAL_CPU, ExecutionMode.DISTRIBUTED_CPU), 1L << 20, 1 << 20);

    private static TaskRequirements req(String version, long payload, long memory) {
        return new TaskRequirements(AlgorithmRef.of("primes.count", version), 1, payload, memory,
                TaskPriority.NORMAL);
    }

    private static Candidate candidate(String id, WorkerStatus status, int max, int assigned) {
        return new Candidate(id, status, max, assigned, 4, 1L << 20, 1 << 20, 0, 0, 0, 0, 0, 0);
    }

    @Test
    void capableWorkersPass() {
        assertTrue(Eligibility.incapable(GOOD, req("1.0.0", 10, 10)).isEmpty());
    }

    @Test
    void explainsIncapability() {
        assertEquals("does not offer sort.merge", Eligibility.incapable(GOOD, new TaskRequirements(
                AlgorithmRef.of("sort.merge", "1.0.0"), 1, 1, 1, TaskPriority.NORMAL)).orElseThrow());
        WorkerCapabilities seqOnly = caps("1.0.0", List.of(ExecutionMode.SEQUENTIAL_CPU), 1L << 20, 1 << 20);
        assertEquals("does not run primes.count partitions",
                Eligibility.incapable(seqOnly, req("1.0.0", 1, 1)).orElseThrow());
        assertEquals("offers primes.count@1.2.0, needs 1.3.0",
                Eligibility.incapable(GOOD, req("1.3.0", 1, 1)).orElseThrow());
        assertTrue(Eligibility.incapable(GOOD, req("1.0.0", 1, 2L << 20)).orElseThrow().contains("per attempt"));
        assertTrue(Eligibility.incapable(GOOD, req("1.0.0", 2L << 20, 1)).orElseThrow().contains("message limit"));
    }

    @Test
    void filterSeparatesEligibleFromRejected() {
        SchedulingRequest request = new SchedulingRequest("t", "t/p0", 1, req("1.0.0", 1, 1), Set.of(), Set.of());
        List<Candidate> eligible = new ArrayList<>();
        List<Rejection> rejected = Eligibility.filter(request, List.of(
                candidate("w1", WorkerStatus.ACTIVE, 2, 0),
                candidate("w2", WorkerStatus.DRAINING, 2, 0),
                candidate("w3", WorkerStatus.ACTIVE, 1, 1)), id -> GOOD, eligible);
        assertEquals(List.of("w1"), eligible.stream().map(Candidate::workerId).toList());
        assertEquals(List.of(new Rejection("w2", "status DRAINING"), new Rejection("w3", "no free slot (1 of 1 busy)")),
                rejected);
    }

    @Test
    void allowedWorkersLimitTheChoice() {
        SchedulingRequest request = new SchedulingRequest("t", "t/p0", 1, req("1.0.0", 1, 1), Set.of(), Set.of("w2"));
        List<Candidate> eligible = new ArrayList<>();
        List<Rejection> rejected = Eligibility.filter(request, List.of(candidate("w1", WorkerStatus.ACTIVE, 1, 0),
                candidate("w2", WorkerStatus.ACTIVE, 1, 0)), id -> GOOD, eligible);
        assertEquals("w2", eligible.get(0).workerId());
        assertEquals("outside the task's worker limit", rejected.get(0).reason());
    }

    @Test
    void excludedWorkersAreAFallback() {
        SchedulingRequest request = new SchedulingRequest("t", "t/p0", 2, req("1.0.0", 1, 1), Set.of("w1"),
                Set.of());
        List<Candidate> eligible = new ArrayList<>();
        Eligibility.filter(request, List.of(candidate("w1", WorkerStatus.ACTIVE, 1, 0)), id -> GOOD, eligible);
        assertEquals("w1", eligible.get(0).workerId());

        List<Candidate> preferOthers = new ArrayList<>();
        List<Rejection> rejected = Eligibility.filter(request, List.of(candidate("w1", WorkerStatus.ACTIVE, 1, 0),
                candidate("w2", WorkerStatus.ACTIVE, 1, 0)), id -> GOOD, preferOthers);
        assertEquals(List.of("w2"), preferOthers.stream().map(Candidate::workerId).toList());
        assertEquals(new Rejection("w1", "already failed this partition"), rejected.get(0));
    }

    @Test
    void excludedWorkersWaitWhenAnotherCapableWorkerIsBusy() {
        SchedulingRequest request = new SchedulingRequest("t", "t/p0", 2, req("1.0.0", 1, 1), Set.of("w1"),
                Set.of());
        List<Candidate> eligible = new ArrayList<>();
        Eligibility.filter(request, List.of(candidate("w1", WorkerStatus.ACTIVE, 1, 0),
                candidate("w2", WorkerStatus.ACTIVE, 1, 1)), id -> GOOD, eligible);
        assertTrue(eligible.isEmpty());
    }
}
