package org.districompute.core.algorithm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ParameterValuesTest {

    @Test
    void widensIntegersAndFloats() {
        assertEquals(3L, ParameterValues.normalize("n", 3));
        assertEquals(3L, ParameterValues.normalize("n", (short) 3));
        assertEquals(3L, ParameterValues.normalize("n", (byte) 3));
        assertEquals(1.5d, ParameterValues.normalize("x", 1.5f));
        assertEquals(2.25d, ParameterValues.normalize("x", new BigDecimal("2.25")));
    }

    @Test
    void keepsCanonicalTypes() {
        assertEquals(7L, ParameterValues.normalize("n", 7L));
        assertEquals("s", ParameterValues.normalize("s", "s"));
        assertEquals(true, ParameterValues.normalize("b", true));
    }

    @Test
    void bigIntegersShrinkOnlyWhenTheyFit() {
        assertEquals(42L, ParameterValues.normalize("n", BigInteger.valueOf(42)));
        BigInteger huge = BigInteger.ONE.shiftLeft(80);
        assertEquals(huge, ParameterValues.normalize("n", huge));
    }

    @Test
    void normalisesCollectionsAndArrays() {
        assertEquals(List.of(1L, 2L), ParameterValues.normalize("v", List.of(1, 2)));
        assertEquals(List.of(1.0d, 2.0d), ParameterValues.normalize("v", new double[] {1.0, 2.0}));
        assertEquals(List.of(List.of(1L), List.of(2L)), ParameterValues.normalize("m", new int[][] {{1}, {2}}));
    }

    @Test
    void rejectsNullsAndUnsupportedTypes() {
        assertThrows(IllegalArgumentException.class, () -> ParameterValues.normalize("n", null));
        assertThrows(IllegalArgumentException.class, () -> ParameterValues.normalize("n", new Object()));
        assertThrows(NullPointerException.class, () -> ParameterValues.normalize(null, 1));
    }

    @Test
    void normalizeAllKeepsOrderAndIsUnmodifiable() {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("b", 1);
        raw.put("a", "x");
        Map<String, Object> normalized = ParameterValues.normalizeAll(raw);
        assertEquals(List.of("b", "a"), List.copyOf(normalized.keySet()));
        assertThrows(UnsupportedOperationException.class, () -> normalized.put("c", 1L));
        assertTrue(ParameterValues.normalizeAll(null).isEmpty());
    }

    @Test
    void normalizeAllRejectsBlankNames() {
        assertThrows(IllegalArgumentException.class, () -> ParameterValues.normalizeAll(Map.of(" ", 1)));
    }
}
