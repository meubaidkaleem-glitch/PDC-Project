package org.districompute.core.algorithm.matrix;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.districompute.core.result.ResultSummary;
import org.junit.jupiter.api.Test;

class MatrixSummariesTest {

    @Test
    void summarisesShapeSumAndMaximum() {
        Matrix m = new Matrix(2, 2, new double[] {1, -7, 2.5, 0});
        ResultSummary summary = MatrixSummaries.summarize(m);
        assertEquals("matrix", summary.type());
        assertEquals(m.digest(), summary.digest());
        assertEquals(2L, summary.values().get("rows"));
        assertEquals(2L, summary.values().get("cols"));
        assertEquals(-3.5, summary.values().get("sum"));
        assertEquals(7.0, summary.values().get("maxAbs"));
    }

    @Test
    void sumIsCompensated() {
        double[] data = new double[10_001];
        data[0] = 1e16;
        for (int i = 1; i < data.length; i++) {
            data[i] = 1.0;
        }
        assertEquals(1e16 + 10_000, (double) MatrixSummaries.summarize(new Matrix(1, data.length, data))
                .values().get("sum"));
    }

    @Test
    void emptyMatrixSummary() {
        ResultSummary summary = MatrixSummaries.summarize(Matrix.zeros(0, 3));
        assertEquals(0.0, summary.values().get("sum"));
        assertEquals(0.0, summary.values().get("maxAbs"));
    }
}
