package org.districompute.core.task;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.districompute.core.DistriComputeException;
import org.districompute.core.ErrorCode;
import org.junit.jupiter.api.Test;

class TaskLifecycleTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-07T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void startsCreatedWithOneHistoryEntry() {
        TaskLifecycle lifecycle = new TaskLifecycle(clock);
        assertEquals(TaskStatus.CREATED, lifecycle.current());
        assertEquals(List.of(new StatusChange(TaskStatus.CREATED, clock.instant())), lifecycle.history());
    }

    @Test
    void followsTheHappyPathToCompleted() {
        TaskLifecycle lifecycle = new TaskLifecycle(clock);
        for (TaskStatus s : List.of(TaskStatus.VALIDATING, TaskStatus.VALIDATED, TaskStatus.PLANNED,
                TaskStatus.QUEUED, TaskStatus.RUNNING, TaskStatus.AGGREGATING, TaskStatus.VERIFYING,
                TaskStatus.COMPLETED)) {
            lifecycle.transitionTo(s);
        }
        assertEquals(TaskStatus.COMPLETED, lifecycle.current());
        assertEquals(9, lifecycle.history().size());
    }

    @Test
    void rejectsSkippingStates() {
        TaskLifecycle lifecycle = new TaskLifecycle(clock);
        DistriComputeException e = assertThrows(DistriComputeException.class,
                () -> lifecycle.transitionTo(TaskStatus.RUNNING));
        assertEquals(ErrorCode.INVALID_STATE_TRANSITION, e.code());
        assertEquals(TaskStatus.CREATED, lifecycle.current());
    }

    @Test
    void tryTransitionReportsFailureWithoutThrowing() {
        TaskLifecycle lifecycle = new TaskLifecycle(clock);
        assertFalse(lifecycle.tryTransitionTo(TaskStatus.COMPLETED));
        assertTrue(lifecycle.tryTransitionTo(TaskStatus.CANCELLED));
        assertFalse(lifecycle.tryTransitionTo(TaskStatus.FAILED));
        assertEquals(2, lifecycle.history().size());
    }

    @Test
    void historyIsASnapshot() {
        TaskLifecycle lifecycle = new TaskLifecycle(clock);
        List<StatusChange> before = lifecycle.history();
        lifecycle.transitionTo(TaskStatus.VALIDATING);
        assertEquals(1, before.size());
        assertThrows(UnsupportedOperationException.class, () -> before.add(null));
    }
}
