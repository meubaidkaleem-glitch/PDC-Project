package org.districompute.app.task;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class ExecutionSettingsTest {

    @Test
    void ofSetsOnlyTheMode() {
        ExecutionSettings s = ExecutionSettings.of("GPU");
        assertEquals("GPU", s.mode());
        assertNull(s.threads());
        assertNull(s.schedulingPolicy());
        assertNull(s.repetitions());
    }

    @Test
    void repetitionCountDefaultsToOne() {
        assertEquals(1, ExecutionSettings.of("GPU").repetitionCount());
        ExecutionSettings five = new ExecutionSettings("GPU", null, null, null, null, null, null, null, null, null,
                null, null, null, null, 5);
        assertEquals(5, five.repetitionCount());
    }

    @Test
    void withModeKeepsEveryOtherField() {
        ExecutionSettings s = new ExecutionSettings("SEQUENTIAL_CPU", 4, 8, 100L, 2, 3, 2, "DYNAMIC", 5, 3, 60, 600,
                512L, "HIGH", 2);
        ExecutionSettings changed = s.withMode("DISTRIBUTED_CPU");
        assertEquals("DISTRIBUTED_CPU", changed.mode());
        assertEquals(new ExecutionSettings("DISTRIBUTED_CPU", 4, 8, 100L, 2, 3, 2, "DYNAMIC", 5, 3, 60, 600, 512L,
                "HIGH", 2), changed);
    }
}
