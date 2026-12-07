package org.districompute.core.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import org.districompute.core.task.TaskStatus;
import org.junit.jupiter.api.Test;

class ProgressEventTest {

    @Test
    void holdsProgressCounters() {
        ProgressEvent event = new ProgressEvent("t1", 4, Instant.EPOCH, TaskStatus.RUNNING, 50, 100, "rows", 2, 4);
        assertEquals("t1", event.taskId());
        assertEquals(4, event.sequence());
        assertEquals(50, event.completedUnits());
        assertEquals(100, event.totalUnits());
        assertEquals("rows", event.unit());
        assertEquals(2, event.completedPartitions());
        assertEquals(4, event.totalPartitions());
    }

    @Test
    void rejectsMissingFields() {
        assertThrows(NullPointerException.class,
                () -> new ProgressEvent(null, 0, Instant.EPOCH, TaskStatus.RUNNING, 0, 0, "u", 0, 0));
        assertThrows(NullPointerException.class,
                () -> new ProgressEvent("t", 0, null, TaskStatus.RUNNING, 0, 0, "u", 0, 0));
        assertThrows(NullPointerException.class,
                () -> new ProgressEvent("t", 0, Instant.EPOCH, null, 0, 0, "u", 0, 0));
        assertThrows(NullPointerException.class,
                () -> new ProgressEvent("t", 0, Instant.EPOCH, TaskStatus.RUNNING, 0, 0, null, 0, 0));
    }
}
