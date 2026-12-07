package org.districompute.core.algorithm.sort;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.DistriComputeException;
import org.districompute.core.serialization.BinaryPayloadWriter;
import org.junit.jupiter.api.Test;

class SortChunkTest {

    @Test
    void codecSendsOnlyTheSlice() {
        SortChunk chunk = new SortChunk(new long[] {9, 8, 7, 6}, 1, 3, 100);
        SortChunk decoded = SortChunk.CODEC.decode(SortChunk.CODEC.encode(chunk));
        assertArrayEquals(new long[] {8, 7}, decoded.values());
        assertEquals(0, decoded.from());
        assertEquals(2, decoded.to());
        assertEquals(100, decoded.offset());
    }

    @Test
    void validatesBoundsAndOffset() {
        assertThrows(IndexOutOfBoundsException.class, () -> new SortChunk(new long[2], 1, 3, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> new SortChunk(new long[2], 2, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new SortChunk(new long[2], 0, 2, -1));
        assertThrows(NullPointerException.class, () -> new SortChunk(null, 0, 0, 0));
    }

    @Test
    void decodeRejectsNegativeOffsets() {
        byte[] bytes = new BinaryPayloadWriter("sort-chunk/1", 12).putLong(-5).putInt(0).finish();
        assertThrows(DistriComputeException.class, () -> SortChunk.CODEC.decode(bytes));
    }
}
