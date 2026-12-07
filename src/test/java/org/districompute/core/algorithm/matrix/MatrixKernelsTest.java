package org.districompute.core.algorithm.matrix;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.execution.CancellationToken;
import org.districompute.core.execution.ProgressReporter;
import org.junit.jupiter.api.Test;

class MatrixKernelsTest {

    @Test
    void multiplyAddAccumulatesIntoC() {
        double[] a = {1, 2, 3, 4};
        double[] b = {5, 6, 7, 8};
        double[] c = {1, 1, 1, 1};
        MatrixKernels.multiplyAdd(a, 0, 2, b, 0, 2, c, 0, 2, 2, 2, 2, 1, CancellationToken.NONE,
                ProgressReporter.NONE);
        assertArrayEquals(new double[] {20, 23, 44, 51}, c);
    }

    @Test
    void multiplyAddHonoursOffsetsAndStrides() {
        double[] a = {9, 9, 1, 2};
        double[] b = {0, 3, 0, 4};
        double[] c = new double[3];
        MatrixKernels.multiplyAdd(a, 2, 2, b, 1, 2, c, 2, 1, 1, 2, 1, 4, CancellationToken.NONE,
                ProgressReporter.NONE);
        assertArrayEquals(new double[] {0, 0, 11}, c);
    }

    @Test
    void multiplyAddRejectsNonPositiveBlocks() {
        assertThrows(IllegalArgumentException.class, () -> MatrixKernels.multiplyAdd(new double[1], 0, 1,
                new double[1], 0, 1, new double[1], 0, 1, 1, 1, 1, 0, CancellationToken.NONE, ProgressReporter.NONE));
    }

    @Test
    void addTouchesOnlyTheRange() {
        double[] c = new double[4];
        MatrixKernels.add(new double[] {1, 2, 3, 4}, new double[] {10, 20, 30, 40}, c, 1, 3);
        assertArrayEquals(new double[] {0, 22, 33, 0}, c);
    }
}
