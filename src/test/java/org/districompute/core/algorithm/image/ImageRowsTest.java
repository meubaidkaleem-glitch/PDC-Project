package org.districompute.core.algorithm.image;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.districompute.core.execution.CancellationToken;
import org.districompute.core.partition.ChunkBounds;
import org.districompute.core.partition.PartitionBounds;
import org.districompute.core.partition.RangeBounds;
import org.junit.jupiter.api.Test;

class ImageRowsTest {

    @Test
    void codecRoundTrips() {
        ImageRows rows = new ImageRows(3, 2, new int[] {1, 2, 3, 4});
        assertEquals(rows, ImageRows.CODEC.decode(ImageRows.CODEC.encode(rows)));
        assertEquals(2, rows.rows());
    }

    @Test
    void validatesShape() {
        assertThrows(IllegalArgumentException.class, () -> new ImageRows(-1, 1, new int[1]));
        assertThrows(IllegalArgumentException.class, () -> new ImageRows(0, 0, new int[0]));
        assertThrows(IllegalArgumentException.class, () -> new ImageRows(0, 2, new int[3]));
    }

    @Test
    void problemChecksBoundsAndPixels() {
        ImageRows rows = new ImageRows(2, 1, new int[] {0, 0xFFFFFF});
        assertTrue(ImageRows.problem(new RangeBounds(2, 4), rows).isEmpty());
        assertTrue(ImageRows.problem(new ChunkBounds(2, 2), rows).isPresent());
        assertTrue(ImageRows.problem(new RangeBounds(1, 3), rows).isPresent());
        assertTrue(ImageRows.problem(new RangeBounds(2, 4), new ImageRows(2, 1, new int[] {0, 0x1000000}))
                .isPresent());
    }

    @Test
    void assembleStacksRows() {
        List<PartitionBounds> plan = List.of(new RangeBounds(0, 1), new RangeBounds(1, 3));
        RgbImage image = ImageRows.assemble(plan, List.of(new ImageRows(1, 2, new int[] {3, 4, 5, 6}),
                new ImageRows(0, 2, new int[] {1, 2})), CancellationToken.NONE);
        assertEquals(2, image.width());
        assertEquals(3, image.height());
        assertArrayEquals(new int[] {1, 2, 3, 4, 5, 6}, image.pixels());
    }

    @Test
    void assembleRejectsMixedWidths() {
        List<PartitionBounds> plan = List.of(new RangeBounds(0, 1), new RangeBounds(1, 2));
        assertThrows(IllegalStateException.class, () -> ImageRows.assemble(plan,
                List.of(new ImageRows(0, 2, new int[2]), new ImageRows(1, 1, new int[1])), CancellationToken.NONE));
    }
}
