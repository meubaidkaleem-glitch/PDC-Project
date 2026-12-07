package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ProtocolExceptionTest {

    @Test
    void keepsItsDetails() {
        ProtocolException e = new ProtocolException(ProtocolErrorCode.AUTHENTICATION_FAILED, "bad proof", "m7", true);
        assertEquals(ProtocolErrorCode.AUTHENTICATION_FAILED, e.code());
        assertEquals("bad proof", e.getMessage());
        assertEquals("m7", e.messageId());
        assertTrue(e.fatal());
    }

    @Test
    void invalidIsANonFatalInvalidMessage() {
        ProtocolException e = ProtocolException.invalid("oops", "m1");
        assertEquals(ProtocolErrorCode.INVALID_MESSAGE, e.code());
        assertFalse(e.fatal());
    }

    @Test
    void requiresACode() {
        assertThrows(NullPointerException.class, () -> new ProtocolException(null, "x", null, false));
    }
}
