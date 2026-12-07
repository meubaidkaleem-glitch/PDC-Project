package org.districompute.core.algorithm.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SizesTest {

    @Test
    void productMultipliesAndSaturates() {
        assertEquals(1, Sizes.saturatedProduct());
        assertEquals(24, Sizes.saturatedProduct(2, 3, 4));
        assertEquals(0, Sizes.saturatedProduct(Long.MAX_VALUE, 0));
        assertEquals(Long.MAX_VALUE, Sizes.saturatedProduct(Long.MAX_VALUE, 2));
    }

    @Test
    void sumAddsAndSaturates() {
        assertEquals(0, Sizes.saturatedSum());
        assertEquals(6, Sizes.saturatedSum(1, 2, 3));
        assertEquals(Long.MAX_VALUE, Sizes.saturatedSum(Long.MAX_VALUE, 1));
    }

    @Test
    void rejectsNegativeInputs() {
        assertThrows(IllegalArgumentException.class, () -> Sizes.saturatedProduct(2, -1));
        assertThrows(IllegalArgumentException.class, () -> Sizes.saturatedSum(-1));
    }

    @Test
    void wordBytesUsesEightBytesPerElement() {
        assertEquals(80, Sizes.wordBytes(10));
        assertEquals(Long.MAX_VALUE, Sizes.wordBytes(Long.MAX_VALUE / 4));
    }

    @Test
    void fitsInArrayChecksJavaLimits() {
        assertTrue(Sizes.fitsInArray(0));
        assertTrue(Sizes.fitsInArray(Sizes.MAX_ARRAY_LENGTH));
        assertFalse(Sizes.fitsInArray(Sizes.MAX_ARRAY_LENGTH + 1));
        assertFalse(Sizes.fitsInArray(-1));
    }
}
