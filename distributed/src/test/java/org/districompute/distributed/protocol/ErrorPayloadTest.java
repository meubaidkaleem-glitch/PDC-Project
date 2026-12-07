package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ErrorPayloadTest {

    @Test
    void blankMessagesUseTheCodeName() {
        assertEquals("TASK_REJECTED", new ErrorPayload(ProtocolErrorCode.TASK_REJECTED, " ", false, false, null)
                .message());
        assertEquals("UNKNOWN_TASK", new ErrorPayload(ProtocolErrorCode.UNKNOWN_TASK, null, false, false, null)
                .message());
    }

    @Test
    void longMessagesAreTruncated() {
        ErrorPayload payload = new ErrorPayload(ProtocolErrorCode.INTERNAL_ERROR, "e".repeat(5000), true, true, null);
        assertEquals(ErrorPayload.MAX_MESSAGE_LENGTH, payload.message().length());
    }

    @Test
    void requiresACode() {
        assertThrows(NullPointerException.class, () -> new ErrorPayload(null, "x", false, false, null));
    }
}
