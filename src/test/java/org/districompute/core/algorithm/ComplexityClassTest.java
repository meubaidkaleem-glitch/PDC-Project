package org.districompute.core.algorithm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ComplexityClassTest {

    @Test
    void notationsAreBigO() {
        for (ComplexityClass c : ComplexityClass.values()) {
            assertTrue(c.notation().startsWith("O("), c.name());
        }
        assertEquals("O(n log n)", ComplexityClass.N_LOG_N.notation());
    }

    @Test
    void growthMatchesTheFormula() {
        assertEquals(1, ComplexityClass.CONSTANT.growth(1024));
        assertEquals(10, ComplexityClass.LOGARITHMIC.growth(1024), 1e-9);
        assertEquals(32, ComplexityClass.SQUARE_ROOT.growth(1024), 1e-9);
        assertEquals(1024, ComplexityClass.LINEAR.growth(1024));
        assertEquals(10240, ComplexityClass.N_LOG_N.growth(1024), 1e-6);
        assertEquals(1024 * 32, ComplexityClass.N_SQRT_N.growth(1024), 1e-6);
        assertEquals(1024.0 * 1024, ComplexityClass.QUADRATIC.growth(1024));
        assertEquals(1024.0 * 1024 * 1024, ComplexityClass.CUBIC.growth(1024));
    }

    @Test
    void logarithmsNeverDropBelowOne() {
        assertEquals(1, ComplexityClass.LOGARITHMIC.growth(1));
        assertEquals(2, ComplexityClass.N_LOG_LOG_N.growth(2), 1e-9);
    }

    @Test
    void classesAreOrderedByGrowthForLargeN() {
        double n = 1e6;
        ComplexityClass[] values = ComplexityClass.values();
        for (int i = 1; i < values.length; i++) {
            assertTrue(values[i].growth(n) > values[i - 1].growth(n), values[i].name());
        }
    }
}
