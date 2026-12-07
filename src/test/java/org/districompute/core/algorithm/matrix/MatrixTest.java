package org.districompute.core.algorithm.matrix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MatrixTest {

    private static final Matrix M = new Matrix(2, 3, new double[] {1, 2, 3, 4, 5, 6});

    @Test
    void indexesInRowMajorOrder() {
        assertEquals(2, M.rows());
        assertEquals(3, M.cols());
        assertEquals(1, M.get(0, 0));
        assertEquals(6, M.get(1, 2));
        assertEquals(4, M.get(1, 0));
    }

    @Test
    void getChecksBounds() {
        assertThrows(IndexOutOfBoundsException.class, () -> M.get(2, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> M.get(0, 3));
        assertThrows(IndexOutOfBoundsException.class, () -> M.get(-1, 0));
    }

    @Test
    void constructorValidatesShape() {
        assertThrows(IllegalArgumentException.class, () -> new Matrix(2, 2, new double[3]));
        assertThrows(IllegalArgumentException.class, () -> new Matrix(-1, 0, new double[0]));
        assertThrows(NullPointerException.class, () -> new Matrix(0, 0, null));
    }

    @Test
    void zerosAllocatesOrRefuses() {
        Matrix z = Matrix.zeros(3, 4);
        assertEquals(12, z.data().length);
        assertEquals(0, z.get(2, 3));
        assertEquals(0, Matrix.zeros(0, 5).data().length);
        assertThrows(IllegalArgumentException.class, () -> Matrix.zeros(-1, 1));
        assertThrows(IllegalArgumentException.class, () -> Matrix.zeros(100_000, 100_000));
    }

    @Test
    void equalsExactlyComparesShapeAndValues() {
        assertTrue(M.equalsExactly(new Matrix(2, 3, new double[] {1, 2, 3, 4, 5, 6})));
        assertFalse(M.equalsExactly(new Matrix(3, 2, new double[] {1, 2, 3, 4, 5, 6})));
        assertFalse(M.equalsExactly(new Matrix(2, 3, new double[] {1, 2, 3, 4, 5, 7})));
    }

    @Test
    void digestDependsOnShapeAndValues() {
        assertEquals(M.digest(), new Matrix(2, 3, M.data().clone()).digest());
        assertNotEquals(M.digest(), new Matrix(3, 2, M.data().clone()).digest());
        assertTrue(M.digest().startsWith("sha256:"));
    }

    @Test
    void toStringShowsTheShape() {
        assertEquals("Matrix[2x3]", M.toString());
    }
}
