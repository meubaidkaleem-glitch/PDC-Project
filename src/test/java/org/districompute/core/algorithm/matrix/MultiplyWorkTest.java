package org.districompute.core.algorithm.matrix;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.partition.BlockBounds;
import org.junit.jupiter.api.Test;

class MultiplyWorkTest {

    private static final Matrix A = new Matrix(3, 2, new double[] {1, 2, 3, 4, 5, 6});
    private static final Matrix B = new Matrix(2, 3, new double[] {7, 8, 9, 10, 11, 12});

    @Test
    void codecShipsTheRowAndColumnBands() {
        BlockBounds block = new BlockBounds(1, 3, 2, 3);
        MultiplyWork decoded = MultiplyWork.CODEC.decode(
                MultiplyWork.CODEC.encode(new MultiplyWork(A, 1, B, 2, block, 8)));
        assertEquals(8, decoded.blockSize());
        assertEquals(block, decoded.block());
        assertArrayEquals(new double[] {3, 4, 5, 6}, decoded.a().data());
        assertArrayEquals(new double[] {9, 12}, decoded.b().data());
    }

    @Test
    void validatesShapesAndOffsets() {
        BlockBounds block = new BlockBounds(0, 1, 0, 1);
        assertThrows(IllegalArgumentException.class, () -> new MultiplyWork(A, 0, A, 0, block, 1));
        assertThrows(IllegalArgumentException.class, () -> new MultiplyWork(A, 3, B, 0, block, 1));
        assertThrows(IllegalArgumentException.class, () -> new MultiplyWork(A, 0, B, 3, block, 1));
        assertThrows(IllegalArgumentException.class, () -> new MultiplyWork(A, 0, B, 0, block, 0));
    }
}
