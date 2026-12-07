package org.districompute.core.algorithm.matrix;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.atomic.AtomicLong;
import org.districompute.core.execution.CancellationToken;
import org.districompute.core.execution.ProgressReporter;
import org.districompute.core.validation.ValidationException;
import org.districompute.core.validation.Violation;
import org.junit.jupiter.api.Test;

class MatrixOpsTest {

    private static final Matrix A = new Matrix(2, 3, new double[] {1, 2, 3, 4, 5, 6});
    private static final Matrix B = new Matrix(3, 2, new double[] {7, 8, 9, 10, 11, 12});

    @Test
    void multipliesMatrices() {
        Matrix c = MatrixOps.multiply(A, B, 1, CancellationToken.NONE, ProgressReporter.NONE);
        assertArrayEquals(new double[] {58, 64, 139, 154}, c.data());
    }

    @Test
    void blockSizeDoesNotChangeTheResult() {
        Matrix big = ValueDistribution.INTEGER.generate(37, 23, 1, 1, CancellationToken.NONE);
        Matrix other = ValueDistribution.INTEGER.generate(23, 41, 1, 2, CancellationToken.NONE);
        Matrix reference = MatrixOps.multiply(big, other, 1, CancellationToken.NONE, ProgressReporter.NONE);
        for (int block : new int[] {2, 8, 64}) {
            assertArrayEquals(reference.data(),
                    MatrixOps.multiply(big, other, block, CancellationToken.NONE, ProgressReporter.NONE).data());
        }
    }

    @Test
    void multiplyRejectsMismatchedInnerDimensions() {
        ValidationException e = assertThrows(ValidationException.class,
                () -> MatrixOps.multiply(A, A, 4, CancellationToken.NONE, ProgressReporter.NONE));
        assertEquals(Violation.Codes.DIMENSION_MISMATCH, e.violations().get(0).code());
    }

    @Test
    void addsMatrices() {
        Matrix c = MatrixOps.add(A, A, CancellationToken.NONE, ProgressReporter.NONE);
        assertArrayEquals(new double[] {2, 4, 6, 8, 10, 12}, c.data());
        assertThrows(ValidationException.class,
                () -> MatrixOps.add(A, B, CancellationToken.NONE, ProgressReporter.NONE));
    }

    @Test
    void addRowsReportsEachRow() {
        AtomicLong rows = new AtomicLong();
        ProgressReporter progress = new ProgressReporter() {
            @Override
            public void start(long totalUnits, String unit) {
            }

            @Override
            public void advance(long units) {
                rows.addAndGet(units);
            }
        };
        Matrix c = Matrix.zeros(2, 3);
        MatrixOps.addRows(A, A, c, 1, 2, CancellationToken.NONE, progress);
        assertArrayEquals(new double[] {0, 0, 0, 8, 10, 12}, c.data());
        assertEquals(1, rows.get());
    }
}
