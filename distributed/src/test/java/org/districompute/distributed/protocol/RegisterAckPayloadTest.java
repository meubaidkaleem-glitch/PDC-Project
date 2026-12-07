package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class RegisterAckPayloadTest {

    private static final String HEX = ProtocolFixtures.HEX;

    @Test
    void acceptsAValidAck() {
        RegisterAckPayload ack = new RegisterAckPayload("s1", "coord", null, 1000, 5000, 1 << 20, HEX);
        assertEquals(5000, ack.heartbeatTimeoutMillis());
    }

    @Test
    void timeoutMustExceedTheInterval() {
        assertThrows(IllegalArgumentException.class,
                () -> new RegisterAckPayload("s", "c", null, 1000, 1000, 1 << 20, HEX));
        assertThrows(IllegalArgumentException.class, () -> new RegisterAckPayload("s", "c", null, 0, 10, 1 << 20, HEX));
    }

    @Test
    void validatesSizesAndProof() {
        assertThrows(IllegalArgumentException.class, () -> new RegisterAckPayload("s", "c", null, 1, 2, 1023, HEX));
        assertThrows(IllegalArgumentException.class,
                () -> new RegisterAckPayload("s", "c", null, 1, 2, 2048, HEX.toUpperCase()));
        assertThrows(IllegalArgumentException.class, () -> new RegisterAckPayload("s", "c", null, 1, 2, 2048, null));
        assertThrows(IllegalArgumentException.class,
                () -> new RegisterAckPayload("s".repeat(65), "c", null, 1, 2, 2048, HEX));
    }
}
