package org.districompute.core.partition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.algorithm.AlgorithmRef;
import org.districompute.core.serialization.EncodedPayload;
import org.districompute.core.serialization.SchemaVersion;
import org.junit.jupiter.api.Test;

class WorkUnitMessageTest {

    private static final PartitionDescriptor DESCRIPTOR = new PartitionDescriptor(SchemaVersion.CURRENT, "t/p0",
            "t", AlgorithmRef.of("primes.count"), 0, 1, new RangeBounds(0, 100), "count", true);
    private static final EncodedPayload PAYLOAD = EncodedPayload.of("raw", new byte[0]);

    @Test
    void firstAttemptIsOne() {
        assertEquals(1, new WorkUnitMessage(DESCRIPTOR, 1, PAYLOAD).attempt());
        assertThrows(IllegalArgumentException.class, () -> new WorkUnitMessage(DESCRIPTOR, 0, PAYLOAD));
    }

    @Test
    void requiresDescriptorAndPayload() {
        assertThrows(NullPointerException.class, () -> new WorkUnitMessage(null, 1, PAYLOAD));
        assertThrows(NullPointerException.class, () -> new WorkUnitMessage(DESCRIPTOR, 1, null));
    }
}
