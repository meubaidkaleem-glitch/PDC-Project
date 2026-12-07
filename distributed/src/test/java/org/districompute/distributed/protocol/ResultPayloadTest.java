package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ResultPayloadTest {

    private static final WorkerTiming TIMING = new WorkerTiming(1, 2, 3);

    @Test
    void acceptsAResultForTheEnvelopesAttempt() {
        ResultPayload payload = new ResultPayload(ProtocolFixtures.partial(ProtocolFixtures.PARTITION, 1, "w1"),
                TIMING);
        assertDoesNotThrow(() -> ProtocolFixtures.envelope(MessageType.RESULT, payload));
    }

    @Test
    void rejectsAResultForAnotherAttempt() {
        ResultPayload payload = new ResultPayload(ProtocolFixtures.partial(ProtocolFixtures.PARTITION, 2, "w1"),
                TIMING);
        ProtocolException e = assertThrows(ProtocolException.class,
                () -> ProtocolFixtures.envelope(MessageType.RESULT, payload));
        assertEquals(ProtocolErrorCode.INVALID_MESSAGE, e.code());
    }

    @Test
    void rejectsAResultNamingAnotherWorker() {
        ResultPayload payload = new ResultPayload(ProtocolFixtures.partial(ProtocolFixtures.PARTITION, 1, "w2"),
                TIMING);
        assertThrows(ProtocolException.class, () -> ProtocolFixtures.envelope(MessageType.RESULT, payload));
    }

    @Test
    void requiresResultAndTiming() {
        assertThrows(NullPointerException.class, () -> new ResultPayload(null, TIMING));
        assertThrows(NullPointerException.class,
                () -> new ResultPayload(ProtocolFixtures.partial(ProtocolFixtures.PARTITION, 1, "w1"), null));
    }
}
