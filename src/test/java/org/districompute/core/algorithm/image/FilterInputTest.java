package org.districompute.core.algorithm.image;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.atomic.AtomicLong;
import org.districompute.core.execution.CancellationToken;
import org.districompute.core.execution.ProgressReporter;
import org.junit.jupiter.api.Test;

class FilterInputTest {

    @Test
    void validatesRadius() {
        RgbImage image = RgbImage.black(2, 2);
        assertEquals(3, new FilterInput(image, ImageFilter.BOX_BLUR, 3).radius());
        assertThrows(IllegalArgumentException.class, () -> new FilterInput(image, ImageFilter.BOX_BLUR, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new FilterInput(image, ImageFilter.BOX_BLUR, FilterImageAlgorithm.MAX_RADIUS + 1));
        assertThrows(NullPointerException.class, () -> new FilterInput(null, ImageFilter.INVERT, 1));
        assertThrows(NullPointerException.class, () -> new FilterInput(image, null, 1));
    }

    @Test
    void filterRowsAppliesTheFilterToTheRequestedRows() {
        int[] pixels = {0x000000, 0x0000FF, 0xFF0000, 0xFFFFFF};
        ImageFilter.Source source = new ImageFilter.Source(pixels, 2, 0, 2);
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
        int[] out = FilterInput.filterRows(ImageFilter.INVERT, 1, source, 1, 2, CancellationToken.NONE, progress);
        assertArrayEquals(new int[] {0x00FFFF, 0x000000}, out);
        assertEquals(1, rows.get());
    }
}
