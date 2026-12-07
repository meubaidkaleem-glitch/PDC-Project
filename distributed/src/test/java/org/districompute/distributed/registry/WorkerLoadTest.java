package org.districompute.distributed.registry;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class WorkerLoadTest {

    @Test
    void noneMarksUnknownGauges() {
        assertEquals(0, WorkerLoad.NONE.activeTasks());
        assertEquals(-1, WorkerLoad.NONE.freeMemoryBytes());
        assertEquals(-1, WorkerLoad.NONE.systemLoadAverage());
        assertEquals(-1, WorkerLoad.NONE.processCpuLoad());
        assertEquals(0, WorkerLoad.NONE.completedTasks());
    }
}
