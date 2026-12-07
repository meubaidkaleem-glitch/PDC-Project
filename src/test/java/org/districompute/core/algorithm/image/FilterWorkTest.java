package org.districompute.core.algorithm.image;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.DistriComputeException;
import org.districompute.core.serialization.BinaryPayloadWriter;
import org.junit.jupiter.api.Test;

class FilterWorkTest {

    private static final int[] PIXELS = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10};

    @Test
    void codecShipsOnlyRowsPlusHalo() {
        ImageFilter.Source whole = new ImageFilter.Source(PIXELS, 2, 0, 5);
        FilterWork work = new FilterWork(ImageFilter.SHARPEN, 1, 5, whole, 2, 3);
        FilterWork decoded = FilterWork.CODEC.decode(FilterWork.CODEC.encode(work));
        assertEquals(ImageFilter.SHARPEN, decoded.filter());
        assertEquals(2, decoded.rowStart());
        assertEquals(3, decoded.rowEnd());
        assertEquals(1, decoded.band().firstRow());
        assertArrayEquals(new int[] {3, 4, 5, 6, 7, 8}, decoded.band().pixels());
    }

    @Test
    void bandMustCoverTheRowsAndHalo() {
        ImageFilter.Source partial = new ImageFilter.Source(new int[] {5, 6}, 2, 2, 5);
        assertEquals(2, new FilterWork(ImageFilter.INVERT, 1, 5, partial, 2, 3).rowStart());
        assertThrows(IllegalArgumentException.class, () -> new FilterWork(ImageFilter.SHARPEN, 1, 5, partial, 2, 3));
        assertThrows(IllegalArgumentException.class,
                () -> new FilterWork(ImageFilter.INVERT, 1, 5, new ImageFilter.Source(new int[3], 2, 0, 5), 0, 1));
    }

    @Test
    void decodeRejectsUnknownFilterCodes() {
        byte[] bytes = new BinaryPayloadWriter("image-filter-work/1", 4).putInt(42).finish();
        assertThrows(DistriComputeException.class, () -> FilterWork.CODEC.decode(bytes));
    }
}
