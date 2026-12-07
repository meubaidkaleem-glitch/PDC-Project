package org.districompute.core.algorithm.sort;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class MultisetFingerprintTest {

    @Test
    void ignoresOrder() {
        assertEquals(MultisetFingerprint.of(new long[] {3, 1, 2}), MultisetFingerprint.of(new long[] {1, 2, 3}));
    }

    @Test
    void distinguishesDifferentMultisets() {
        assertNotEquals(MultisetFingerprint.of(new long[] {1, 1, 2}), MultisetFingerprint.of(new long[] {1, 2, 2}));
        assertNotEquals(MultisetFingerprint.of(new long[] {0}), MultisetFingerprint.EMPTY);
    }

    @Test
    void combinesPartsAdditively() {
        long[] values = {5, 9, -3, 7, 7, 0};
        MultisetFingerprint whole = MultisetFingerprint.of(values);
        MultisetFingerprint parts = MultisetFingerprint.of(values, 0, 2).plus(MultisetFingerprint.of(values, 2, 6));
        assertEquals(whole, parts);
        assertEquals(6, whole.count());
    }

    @Test
    void emptyIsTheIdentity() {
        MultisetFingerprint f = MultisetFingerprint.of(new long[] {42});
        assertEquals(f, f.plus(MultisetFingerprint.EMPTY));
        assertEquals(MultisetFingerprint.EMPTY, MultisetFingerprint.of(new long[0]));
    }
}
