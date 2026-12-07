package org.districompute.core.algorithm.matrix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class MatrixMultiplyInputTest {

    @Test
    void acceptsCompatibleOperands() {
        assertEquals(16, new MatrixMultiplyInput(Matrix.zeros(2, 3), Matrix.zeros(3, 4), 16).blockSize());
    }

    @Test
    void rejectsIncompatibleOperands() {
        assertThrows(IllegalArgumentException.class,
                () -> new MatrixMultiplyInput(Matrix.zeros(2, 3), Matrix.zeros(2, 3), 16));
    }

    @Test
    void rejectsBadBlockSizeAndNulls() {
        assertThrows(IllegalArgumentException.class,
                () -> new MatrixMultiplyInput(Matrix.zeros(1, 1), Matrix.zeros(1, 1), 0));
        assertThrows(NullPointerException.class, () -> new MatrixMultiplyInput(null, Matrix.zeros(1, 1), 1));
    }
}
