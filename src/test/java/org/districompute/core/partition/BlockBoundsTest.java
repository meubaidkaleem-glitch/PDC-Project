package org.districompute.core.partition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class BlockBoundsTest {

    @Test
    void computesSizes() {
        BlockBounds b = new BlockBounds(2, 5, 10, 14);
        assertEquals(3, b.rows());
        assertEquals(4, b.cols());
        assertEquals(12, b.elementCount());
    }

    @Test
    void emptyBlocksAreAllowed() {
        assertEquals(0, new BlockBounds(3, 3, 0, 5).elementCount());
    }

    @Test
    void elementCountDoesNotOverflow() {
        BlockBounds big = new BlockBounds(0, Integer.MAX_VALUE, 0, Integer.MAX_VALUE);
        assertEquals((long) Integer.MAX_VALUE * Integer.MAX_VALUE, big.elementCount());
    }

    @Test
    void rejectsInvalidBounds() {
        assertThrows(IllegalArgumentException.class, () -> new BlockBounds(-1, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new BlockBounds(0, 0, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> new BlockBounds(5, 4, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new BlockBounds(0, 0, 5, 4));
    }
}
