package org.districompute.core.algorithm.matrix;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class MatrixPairTest {

    @Test
    void holdsBothOperands() {
        Matrix a = Matrix.zeros(1, 1);
        Matrix b = Matrix.zeros(2, 2);
        MatrixPair pair = new MatrixPair(a, b);
        assertSame(a, pair.a());
        assertSame(b, pair.b());
    }

    @Test
    void rejectsNulls() {
        assertThrows(NullPointerException.class, () -> new MatrixPair(null, Matrix.zeros(1, 1)));
        assertThrows(NullPointerException.class, () -> new MatrixPair(Matrix.zeros(1, 1), null));
    }
}
