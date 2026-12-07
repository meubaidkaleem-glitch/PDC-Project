package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class TaskAcceptedPayloadTest {

    @Test
    void acceptsValidCounts() {
        assertEquals(0, new TaskAcceptedPayload(0, 1).activeTasks());
    }

    @Test
    void rejectsInvalidCounts() {
        assertThrows(IllegalArgumentException.class, () -> new TaskAcceptedPayload(-1, 1));
        assertThrows(IllegalArgumentException.class, () -> new TaskAcceptedPayload(0, 0));
    }
}
