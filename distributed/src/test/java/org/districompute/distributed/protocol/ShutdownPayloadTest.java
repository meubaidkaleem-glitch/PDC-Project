package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ShutdownPayloadTest {

    @Test
    void defaultsTheReason() {
        assertEquals("shutdown", new ShutdownPayload(null, true, false).reason());
        assertEquals("shutdown", new ShutdownPayload("  ", true, false).reason());
    }

    @Test
    void keepsFlagsAndTruncatesReason() {
        ShutdownPayload payload = new ShutdownPayload("r".repeat(600), false, true);
        assertEquals(500, payload.reason().length());
        assertTrue(payload.reconnect());
    }
}
