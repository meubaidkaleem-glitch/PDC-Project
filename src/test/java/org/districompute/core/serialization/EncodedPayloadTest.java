package org.districompute.core.serialization;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import org.districompute.core.DistriComputeException;
import org.districompute.core.ErrorCode;
import org.junit.jupiter.api.Test;

class EncodedPayloadTest {

    private static final byte[] BYTES = "hello".getBytes(StandardCharsets.UTF_8);

    @Test
    void roundTrips() {
        EncodedPayload payload = EncodedPayload.of("raw", BYTES);
        assertEquals(5, payload.sizeBytes());
        assertEquals("aGVsbG8=", payload.base64());
        assertEquals(8, payload.crc32c().length());
        assertArrayEquals(BYTES, payload.decodeBytes());
    }

    @Test
    void emptyPayloadRoundTrips() {
        assertArrayEquals(new byte[0], EncodedPayload.of("raw", new byte[0]).decodeBytes());
    }

    @Test
    void detectsChecksumMismatch() {
        EncodedPayload good = EncodedPayload.of("raw", BYTES);
        EncodedPayload tampered = new EncodedPayload("raw", 5, good.crc32c(), "aGVsbHA=");
        assertEquals(ErrorCode.SERIALIZATION_FAILED,
                assertThrows(DistriComputeException.class, tampered::decodeBytes).code());
    }

    @Test
    void detectsSizeMismatchAndBadBase64() {
        EncodedPayload good = EncodedPayload.of("raw", BYTES);
        assertThrows(DistriComputeException.class,
                () -> new EncodedPayload("raw", 4, good.crc32c(), good.base64()).decodeBytes());
        assertThrows(DistriComputeException.class,
                () -> new EncodedPayload("raw", 5, good.crc32c(), "not base64!").decodeBytes());
    }

    @Test
    void validatesFields() {
        assertThrows(IllegalArgumentException.class, () -> new EncodedPayload("raw", -1, "0", ""));
        assertThrows(NullPointerException.class, () -> new EncodedPayload(null, 0, "0", ""));
    }
}
