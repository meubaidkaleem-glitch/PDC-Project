package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class HeartbeatAckPayloadTest {

    @Test
    void acceptsAValidAck() {
        assertEquals("ACTIVE", new HeartbeatAckPayload(1, "ACTIVE").workerStatus());
    }

    @Test
    void validatesSequenceAndStatus() {
        assertThrows(IllegalArgumentException.class, () -> new HeartbeatAckPayload(0, "ACTIVE"));
        assertThrows(IllegalArgumentException.class, () -> new HeartbeatAckPayload(1, ""));
        assertThrows(IllegalArgumentException.class, () -> new HeartbeatAckPayload(1, "S".repeat(33)));
        assertThrows(NullPointerException.class, () -> new HeartbeatAckPayload(1, null));
    }
}
