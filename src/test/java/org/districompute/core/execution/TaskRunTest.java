package org.districompute.core.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TaskRunTest {

    @Test
    void computesQueueAndBusyTime() {
        TaskRun<String> run = new TaskRun<>(0, "v", 100, 150, 400, "worker-1", 64);
        assertEquals(50, run.queueNanos());
        assertEquals(250, run.busyNanos());
        assertEquals("v", run.value());
        assertEquals("worker-1", run.worker());
        assertEquals(64, run.allocatedBytes());
    }

    @Test
    void zeroDurationsWhenEverythingHappensAtOnce() {
        TaskRun<Integer> run = new TaskRun<>(3, 1, 10, 10, 10, null, 0);
        assertEquals(0, run.queueNanos());
        assertEquals(0, run.busyNanos());
    }
}
