package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class WorkerTimingTest {

    @Test
    void holdsDurations() {
        WorkerTiming timing = new WorkerTiming(1, 2, 3);
        assertEquals(1, timing.queueNanos());
        assertEquals(2, timing.executeNanos());
        assertEquals(3, timing.residenceNanos());
    }

    @Test
    void rejectsNegativeDurations() {
        assertThrows(IllegalArgumentException.class, () -> new WorkerTiming(-1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new WorkerTiming(0, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> new WorkerTiming(0, 0, -1));
    }
}
