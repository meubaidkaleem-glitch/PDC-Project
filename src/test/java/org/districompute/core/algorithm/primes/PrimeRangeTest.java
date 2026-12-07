package org.districompute.core.algorithm.primes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class PrimeRangeTest {

    @Test
    void lengthIsInclusive() {
        assertEquals(11, new PrimeRange(10, 20).length());
        assertEquals(1, new PrimeRange(7, 7).length());
    }

    @Test
    void rejectsInvalidRanges() {
        assertThrows(IllegalArgumentException.class, () -> new PrimeRange(-1, 5));
        assertThrows(IllegalArgumentException.class, () -> new PrimeRange(5, 4));
    }
}
