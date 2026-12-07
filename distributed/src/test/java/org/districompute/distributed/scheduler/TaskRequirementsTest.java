package org.districompute.distributed.scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.algorithm.AlgorithmRef;
import org.districompute.core.task.TaskPriority;
import org.junit.jupiter.api.Test;

class TaskRequirementsTest {

    @Test
    void holdsTheRequirements() {
        TaskRequirements req = new TaskRequirements(AlgorithmRef.of("sort.merge", "1.0.0"), 1e6, 2048, 4096,
                TaskPriority.HIGH);
        assertEquals(2048, req.payloadBytes());
        assertEquals(TaskPriority.HIGH, req.priority());
    }

    @Test
    void needsAVersionedAlgorithmAndPriority() {
        assertThrows(NullPointerException.class,
                () -> new TaskRequirements(AlgorithmRef.of("sort.merge"), 1, 1, 1, TaskPriority.LOW));
        assertThrows(NullPointerException.class, () -> new TaskRequirements(null, 1, 1, 1, TaskPriority.LOW));
        assertThrows(NullPointerException.class,
                () -> new TaskRequirements(AlgorithmRef.of("sort.merge", "1.0.0"), 1, 1, 1, null));
    }
}
