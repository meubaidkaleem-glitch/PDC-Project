package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class HeartbeatPayloadTest {

    private static HeartbeatPayload beat(long sequence, int active, int max, long done, long failed) {
        return new HeartbeatPayload(sequence, active, max, 1024, 0.5, 0.1, done, failed, null);
    }

    @Test
    void acceptsAValidHeartbeat() {
        HeartbeatPayload payload = new HeartbeatPayload(3, 1, 2, 1024, -1, -1, 5, 0, List.of("t/p0/a1"));
        assertEquals(List.of("t/p0/a1"), payload.runningAttempts());
        assertTrue(beat(1, 0, 1, 0, 0).runningAttempts().isEmpty());
    }

    @Test
    void validatesCounters() {
        assertThrows(IllegalArgumentException.class, () -> beat(0, 0, 1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> beat(1, -1, 1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> beat(1, 0, 0, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> beat(1, 0, WorkerCapabilities.MAX_CONCURRENT_TASKS + 1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> beat(1, 0, 1, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> beat(1, 0, 1, 0, -1));
    }
}
