package org.districompute.core.algorithm.matrix;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.districompute.core.execution.CancellationToken;
import org.junit.jupiter.api.Test;

class ValueDistributionTest {

    @Test
    void uniformValuesLieInMinusOneToOne() {
        Matrix m = ValueDistribution.UNIFORM.generate(50, 50, 7, 1, CancellationToken.NONE);
        for (double v : m.data()) {
            assertTrue(v >= -1 && v <= 1, "value " + v);
        }
    }

    @Test
    void integerValuesAreSmallWholeNumbers() {
        Matrix m = ValueDistribution.INTEGER.generate(40, 40, 7, 1, CancellationToken.NONE);
        for (double v : m.data()) {
            assertTrue(v == Math.rint(v) && v >= -8 && v <= 8, "value " + v);
        }
    }

    @Test
    void sameSeedAndStreamGiveTheSameMatrix() {
        Matrix a = ValueDistribution.UNIFORM.generate(10, 10, 3, 1, CancellationToken.NONE);
        Matrix b = ValueDistribution.UNIFORM.generate(10, 10, 3, 1, CancellationToken.NONE);
        assertTrue(a.equalsExactly(b));
    }

    @Test
    void streamsAreIndependent() {
        Matrix a = ValueDistribution.UNIFORM.generate(10, 10, 3, 1, CancellationToken.NONE);
        Matrix b = ValueDistribution.UNIFORM.generate(10, 10, 3, 2, CancellationToken.NONE);
        assertFalse(a.equalsExactly(b));
    }
}
