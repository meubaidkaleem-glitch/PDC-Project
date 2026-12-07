package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class RegistrationProofTest {

    private static final String NONCE = "abcDEF0123456789_-xy";

    @Test
    void acceptsAWellFormedProof() {
        assertEquals("hmac-sha256", new RegistrationProof("hmac-sha256", NONCE, Instant.EPOCH, ProtocolFixtures.HEX)
                .scheme());
    }

    @Test
    void validatesTheNonce() {
        assertThrows(IllegalArgumentException.class,
                () -> new RegistrationProof("s", "short", Instant.EPOCH, ProtocolFixtures.HEX));
        assertThrows(IllegalArgumentException.class,
                () -> new RegistrationProof("s", "has spaces in it!!!!", Instant.EPOCH, ProtocolFixtures.HEX));
        assertThrows(IllegalArgumentException.class,
                () -> new RegistrationProof("s", null, Instant.EPOCH, ProtocolFixtures.HEX));
    }

    @Test
    void validatesTheSignatureAndTime() {
        assertThrows(IllegalArgumentException.class, () -> new RegistrationProof("s", NONCE, Instant.EPOCH, "abc"));
        assertThrows(NullPointerException.class,
                () -> new RegistrationProof("s", NONCE, null, ProtocolFixtures.HEX));
        assertThrows(IllegalArgumentException.class,
                () -> new RegistrationProof("", NONCE, Instant.EPOCH, ProtocolFixtures.HEX));
    }
}
