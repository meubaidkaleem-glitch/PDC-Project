package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class CancelPayloadTest {

    @Test
    void truncatesLongDetails() {
        CancelPayload payload = new CancelPayload(CancelReason.TIMEOUT, "x".repeat(800));
        assertEquals(500, payload.detail().length());
        assertEquals('…', payload.detail().charAt(499));
    }

    @Test
    void keepsShortOrMissingDetails() {
        assertEquals("late", new CancelPayload(CancelReason.SUPERSEDED, "late").detail());
        assertNull(new CancelPayload(CancelReason.SHUTDOWN, null).detail());
    }

    @Test
    void requiresAReason() {
        assertThrows(NullPointerException.class, () -> new CancelPayload(null, "x"));
    }
}
