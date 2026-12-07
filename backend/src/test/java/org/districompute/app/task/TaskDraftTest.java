package org.districompute.app.task;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class TaskDraftTest {

    @Test
    void nullMapsBecomeEmpty() {
        TaskDraft draft = new TaskDraft("primes.count", null, null, ExecutionSettings.of("SEQUENTIAL_CPU"));
        assertTrue(draft.parameters().isEmpty());
        assertTrue(draft.inputs().isEmpty());
    }

    @Test
    void keepsGivenMaps() {
        TaskDraft draft = new TaskDraft("primes.count", Map.of("limit", 100), Map.of("data", "upload-1"),
                ExecutionSettings.of("SEQUENTIAL_CPU"));
        assertEquals(100, draft.parameters().get("limit"));
        assertEquals("upload-1", draft.inputs().get("data"));
        assertEquals("SEQUENTIAL_CPU", draft.execution().mode());
    }
}
