package org.districompute.core.partition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class RangeBoundsTest {

    @Test
    void countsElementsInTheHalfOpenRange() {
        assertEquals(10, new RangeBounds(5, 15).elementCount());
        assertEquals(0, new RangeBounds(7, 7).elementCount());
    }

    @Test
    void negativeStartsAreAllowed() {
        assertEquals(4, new RangeBounds(-2, 2).elementCount());
    }

    @Test
    void rejectsReversedRanges() {
        assertThrows(IllegalArgumentException.class, () -> new RangeBounds(10, 9));
    }
}
