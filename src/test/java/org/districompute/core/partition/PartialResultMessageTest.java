package org.districompute.core.partition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.DistriComputeException;
import org.districompute.core.serialization.EncodedPayload;
import org.districompute.core.serialization.SchemaVersion;
import org.junit.jupiter.api.Test;

class PartialResultMessageTest {

    private static final EncodedPayload PAYLOAD = EncodedPayload.of("raw", new byte[] {1, 2});

    @Test
    void holdsTheResult() {
        PartialResultMessage m = new PartialResultMessage(SchemaVersion.CURRENT, "t", "t/p0", 0, 1, "count",
                PAYLOAD, 1000, "w1");
        assertEquals("w1", m.workerId());
        assertEquals(1000, m.computeNanos());
        assertEquals(PAYLOAD, m.payload());
    }

    @Test
    void rejectsMissingFields() {
        assertThrows(NullPointerException.class, () -> new PartialResultMessage(SchemaVersion.CURRENT, null,
                "t/p0", 0, 1, "count", PAYLOAD, 0, "w"));
        assertThrows(NullPointerException.class, () -> new PartialResultMessage(SchemaVersion.CURRENT, "t",
                "t/p0", 0, 1, "count", null, 0, "w"));
        assertThrows(NullPointerException.class, () -> new PartialResultMessage(SchemaVersion.CURRENT, "t",
                "t/p0", 0, 1, "count", PAYLOAD, 0, null));
    }

    @Test
    void rejectsIncompatibleSchema() {
        assertThrows(DistriComputeException.class, () -> new PartialResultMessage(null, "t", "t/p0", 0, 1,
                "count", PAYLOAD, 0, "w"));
    }
}
