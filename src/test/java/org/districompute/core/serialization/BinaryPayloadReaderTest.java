package org.districompute.core.serialization;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.DistriComputeException;
import org.junit.jupiter.api.Test;

class BinaryPayloadReaderTest {

    private static byte[] sample() {
        return new BinaryPayloadWriter("fmt", 4 + 8 * 2 + 4 * 2)
                .putInt(2)
                .putLongs(new long[] {10, 20}, 0, 2)
                .putInts(new int[] {3, 4}, 0, 2)
                .finish();
    }

    @Test
    void readsWhatTheWriterWrote() {
        BinaryPayloadReader reader = new BinaryPayloadReader(sample(), "fmt");
        int count = reader.getBoundedInt("count", 10);
        assertArrayEquals(new long[] {10, 20}, reader.getLongs(count));
        assertArrayEquals(new int[] {3, 4}, reader.getInts(2));
        reader.requireFullyConsumed();
    }

    @Test
    void rejectsShortOrNullInput() {
        assertThrows(DistriComputeException.class, () -> new BinaryPayloadReader(null, "fmt"));
        assertThrows(DistriComputeException.class, () -> new BinaryPayloadReader(new byte[11], "fmt"));
    }

    @Test
    void detectsCorruption() {
        byte[] bytes = sample();
        bytes[12] ^= 1;
        assertThrows(DistriComputeException.class, () -> new BinaryPayloadReader(bytes, "fmt"));
    }

    @Test
    void rejectsTheWrongFormat() {
        DistriComputeException e = assertThrows(DistriComputeException.class,
                () -> new BinaryPayloadReader(sample(), "other"));
        assertEquals("Expected payload format other but got fmt", e.getMessage());
    }

    @Test
    void boundedIntRejectsOutOfRangeValues() {
        BinaryPayloadReader reader = new BinaryPayloadReader(sample(), "fmt");
        assertThrows(DistriComputeException.class, () -> reader.getBoundedInt("count", 1));
    }

    @Test
    void detectsTruncationAndTrailingBytes() {
        BinaryPayloadReader reader = new BinaryPayloadReader(sample(), "fmt");
        reader.getInt();
        assertThrows(DistriComputeException.class, () -> reader.getLongs(100));
        assertThrows(DistriComputeException.class, reader::requireFullyConsumed);
        BinaryPayloadReader empty = new BinaryPayloadReader(new BinaryPayloadWriter("e", 0).finish(), "e");
        assertThrows(DistriComputeException.class, empty::getInt);
        assertThrows(DistriComputeException.class, empty::getLong);
    }
}
