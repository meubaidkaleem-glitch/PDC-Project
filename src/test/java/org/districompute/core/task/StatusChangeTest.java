package org.districompute.core.task;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class StatusChangeTest {

    @Test
    void holdsStatusAndTime() {
        Instant now = Instant.parse("2026-12-07T10:15:30Z");
        StatusChange change = new StatusChange(TaskStatus.RUNNING, now);
        assertEquals(TaskStatus.RUNNING, change.status());
        assertEquals(now, change.at());
    }

    @Test
    void rejectsNulls() {
        assertThrows(NullPointerException.class, () -> new StatusChange(null, Instant.EPOCH));
        assertThrows(NullPointerException.class, () -> new StatusChange(TaskStatus.CREATED, null));
    }
}
