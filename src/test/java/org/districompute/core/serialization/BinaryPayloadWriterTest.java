package org.districompute.core.serialization;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.districompute.core.DistriComputeException;
import org.districompute.core.ErrorCode;
import org.junit.jupiter.api.Test;

class BinaryPayloadWriterTest {

    @Test
    void writesHeaderBodyAndChecksum() {
        byte[] bytes = new BinaryPayloadWriter("ab", 12).putInt(7).putLong(9).finish();
        assertEquals(4 + 4 + 2 + 12 + 4, bytes.length);
        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(BinaryPayloadWriter.MAGIC, buffer.getInt());
        assertEquals(2, buffer.getInt());
        assertEquals('a', buffer.get());
        assertEquals('b', buffer.get());
        assertEquals(7, buffer.getInt());
        assertEquals(9L, buffer.getLong());
    }

    @Test
    void finishRequiresTheDeclaredBody() {
        BinaryPayloadWriter writer = new BinaryPayloadWriter("f", 8).putInt(1);
        assertThrows(IllegalStateException.class, writer::finish);
    }

    @Test
    void rejectsNegativeAndOversizedBodies() {
        assertEquals(ErrorCode.SERIALIZATION_FAILED,
                assertThrows(DistriComputeException.class, () -> new BinaryPayloadWriter("f", -1)).code());
        assertThrows(DistriComputeException.class, () -> new BinaryPayloadWriter("f", Integer.MAX_VALUE));
    }

    @Test
    void writesArraySlices() {
        byte[] bytes = new BinaryPayloadWriter("f", 4 + 8 + 8)
                .putInts(new int[] {5, 6}, 1, 1)
                .putLongs(new long[] {1, 2, 3}, 2, 3)
                .putDoubles(new double[] {0.5}, 0, 1)
                .finish();
        BinaryPayloadReader reader = new BinaryPayloadReader(bytes, "f");
        assertEquals(6, reader.getInt());
        assertEquals(3L, reader.getLong());
        assertEquals(0.5, reader.getDoubles(1)[0]);
        reader.requireFullyConsumed();
    }
}
