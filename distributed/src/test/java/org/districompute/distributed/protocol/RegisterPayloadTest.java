package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class RegisterPayloadTest {

    private static final RegistrationProof PROOF = new RegistrationProof("hmac-sha256", "0123456789abcdef",
            Instant.EPOCH, ProtocolFixtures.HEX);

    @Test
    void holdsCapabilitiesAndProof() {
        WorkerCapabilities caps = ProtocolFixtures.capabilities(null, List.of());
        RegisterPayload payload = new RegisterPayload(caps, PROOF);
        assertSame(caps, payload.capabilities());
        assertSame(PROOF, payload.proof());
    }

    @Test
    void requiresBoth() {
        assertThrows(NullPointerException.class, () -> new RegisterPayload(null, PROOF));
        assertThrows(NullPointerException.class,
                () -> new RegisterPayload(ProtocolFixtures.capabilities(null, List.of()), null));
    }
}
