package org.districompute.core.algorithm.matrix;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.partition.BlockBounds;
import org.junit.jupiter.api.Test;

class AddWorkTest {

    private static final Matrix A = new Matrix(3, 3, new double[] {1, 2, 3, 4, 5, 6, 7, 8, 9});
    private static final Matrix B = new Matrix(3, 3, new double[] {10, 20, 30, 40, 50, 60, 70, 80, 90});

    @Test
    void codecShipsOnlyTheBlock() {
        BlockBounds block = new BlockBounds(1, 3, 1, 3);
        AddWork decoded = AddWork.CODEC.decode(AddWork.CODEC.encode(new AddWork(A, B, 1, 1, block)));
        assertEquals(block, decoded.block());
        assertEquals(0, decoded.rowOffset());
        assertArrayEquals(new double[] {5, 6, 8, 9}, decoded.a().data());
        assertArrayEquals(new double[] {50, 60, 80, 90}, decoded.b().data());
    }

    @Test
    void rejectsMismatchedOperands() {
        assertThrows(IllegalArgumentException.class,
                () -> new AddWork(A, Matrix.zeros(3, 2), 0, 0, new BlockBounds(0, 1, 0, 1)));
    }

    @Test
    void rejectsBlocksOutsideTheOperands() {
        assertThrows(IllegalArgumentException.class, () -> new AddWork(A, B, 2, 0, new BlockBounds(0, 2, 0, 1)));
        assertThrows(IllegalArgumentException.class, () -> new AddWork(A, B, -1, 0, new BlockBounds(0, 1, 0, 1)));
    }
}
