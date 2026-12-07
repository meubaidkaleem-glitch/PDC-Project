package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class TaskProgressPayloadTest {

    @Test
    void acceptsProgress() {
        assertEquals("rows", new TaskProgressPayload(5, 10, "rows").unit());
        assertEquals(null, new TaskProgressPayload(0, 0, null).unit());
    }

    @Test
    void rejectsNegativeCountsAndLongUnits() {
        assertThrows(IllegalArgumentException.class, () -> new TaskProgressPayload(-1, 0, null));
        assertThrows(IllegalArgumentException.class, () -> new TaskProgressPayload(0, -1, null));
        assertThrows(IllegalArgumentException.class, () -> new TaskProgressPayload(0, 0, "u".repeat(33)));
    }
}
