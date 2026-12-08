package org.districompute.core.algorithm.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class CompensatedSumTest {

    @Test
    void startsAtZero() {
        assertEquals(0.0, new CompensatedSum().value());
    }

    @Test
    void recoversPrecisionLostByNaiveSummation() {
        CompensatedSum sum = new CompensatedSum();
        double naive = 0;
        sum.add(1.0);
        naive += 1.0;
        for (int i = 0; i < 10_000; i++) {
            sum.add(1e-16);
            naive += 1e-16;
        }
        assertEquals(1.0 + 1e-12, sum.value(), 1e-18);
        assertNotEquals(1.0 + 1e-12, naive);
    }

    @Test
    void handlesLargeValuesAddedAfterSmallOnes() {
        CompensatedSum sum = new CompensatedSum();
        sum.add(1.0);
        sum.add(1e100);
        sum.add(1.0);
        sum.add(-1e100);
        assertEquals(2.0, sum.value());
    }

    @Test
    void mergesPartialSums() {
        CompensatedSum a = new CompensatedSum();
        CompensatedSum b = new CompensatedSum();
        a.add(0.1);
        a.add(0.2);
        b.add(0.3);
        a.add(b);
        assertEquals(0.6, a.value(), 1e-15);
    }

    @Test
    void ofRestoresState() {
        CompensatedSum sum = CompensatedSum.of(10.0, 0.5);
        assertEquals(10.0, sum.rawSum());
        assertEquals(0.5, sum.compensation());
        assertEquals(10.5, sum.value());
    }
}
