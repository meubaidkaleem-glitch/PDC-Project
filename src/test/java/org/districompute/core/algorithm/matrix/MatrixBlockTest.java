package org.districompute.core.algorithm.matrix;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.districompute.core.execution.CancellationToken;
import org.districompute.core.partition.BlockBounds;
import org.districompute.core.partition.PartitionBounds;
import org.districompute.core.partition.RangeBounds;
import org.junit.jupiter.api.Test;

class MatrixBlockTest {

    private static final MatrixBlock BLOCK = new MatrixBlock(2, 4, new Matrix(1, 2, new double[] {1.5, -2}));

    @Test
    void codecRoundTrips() {
        MatrixBlock decoded = MatrixBlock.CODEC.decode(MatrixBlock.CODEC.encode(BLOCK));
        assertEquals(2, decoded.rowStart());
        assertEquals(4, decoded.colStart());
        assertTrue(decoded.data().equalsExactly(BLOCK.data()));
    }

    @Test
    void rejectsNegativeOrigins() {
        assertThrows(IllegalArgumentException.class, () -> new MatrixBlock(-1, 0, Matrix.zeros(1, 1)));
        assertThrows(NullPointerException.class, () -> new MatrixBlock(0, 0, null));
    }

    @Test
    void problemAcceptsAMatchingBlock() {
        assertTrue(MatrixBlock.problem(new BlockBounds(2, 3, 4, 6), BLOCK).isEmpty());
    }

    @Test
    void problemReportsMismatches() {
        assertTrue(MatrixBlock.problem(new RangeBounds(0, 2), BLOCK).isPresent());
        assertTrue(MatrixBlock.problem(new BlockBounds(0, 1, 4, 6), BLOCK).isPresent());
        assertTrue(MatrixBlock.problem(new BlockBounds(2, 4, 4, 6), BLOCK).isPresent());
        MatrixBlock nan = new MatrixBlock(0, 0, new Matrix(1, 1, new double[] {Double.NaN}));
        assertEquals("block contains a non-finite element",
                MatrixBlock.problem(new BlockBounds(0, 1, 0, 1), nan).orElseThrow());
    }

    @Test
    void assemblePlacesBlocks() {
        List<PartitionBounds> plan = List.of(new BlockBounds(0, 1, 0, 2), new BlockBounds(1, 2, 0, 2));
        List<MatrixBlock> blocks = List.of(
                new MatrixBlock(1, 0, new Matrix(1, 2, new double[] {3, 4})),
                new MatrixBlock(0, 0, new Matrix(1, 2, new double[] {1, 2})));
        Matrix assembled = MatrixBlock.assemble(plan, blocks, CancellationToken.NONE);
        assertArrayEquals(new double[] {1, 2, 3, 4}, assembled.data());
    }
}
