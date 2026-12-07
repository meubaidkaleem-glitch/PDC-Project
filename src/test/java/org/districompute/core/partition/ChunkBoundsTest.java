package org.districompute.core.partition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ChunkBoundsTest {

    @Test
    void endIsOffsetPlusLength() {
        ChunkBounds c = new ChunkBounds(100, 25);
        assertEquals(125, c.end());
        assertEquals(25, c.elementCount());
    }

    @Test
    void rejectsNegativeValues() {
        assertThrows(IllegalArgumentException.class, () -> new ChunkBounds(-1, 1));
        assertThrows(IllegalArgumentException.class, () -> new ChunkBounds(0, -1));
    }
}
