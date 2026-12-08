package org.districompute.core.algorithm.image;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.districompute.core.execution.CancellationToken;
import org.districompute.core.execution.ProgressReporter;
import org.junit.jupiter.api.Test;

class MandelbrotViewTest {

    @Test
    void originIsInsideTheSet() {
        MandelbrotView view = new MandelbrotView(1, 1, 0, 0, 0.001, 500);
        assertEquals(500, view.iterations(0, 0));
        assertEquals(0, view.pixel(0, 0));
    }

    @Test
    void farPointsEscapeQuickly() {
        MandelbrotView view = new MandelbrotView(1, 1, 3, 3, 0.001, 500);
        assertTrue(view.iterations(0, 0) <= 1);
        assertTrue(view.pixel(0, 0) >= 0);
    }

    @Test
    void renderRowsMatchesPixel() {
        MandelbrotView view = new MandelbrotView(8, 6, -0.5, 0, 3, 64);
        int[] rows = view.renderRows(2, 4, CancellationToken.NONE, ProgressReporter.NONE);
        assertEquals(16, rows.length);
        for (int x = 0; x < 8; x++) {
            assertEquals(view.pixel(x, 3), rows[8 + x]);
        }
    }

    @Test
    void imageIsSymmetricAboutTheRealAxis() {
        MandelbrotView view = new MandelbrotView(16, 10, -0.5, 0, 3, 100);
        int[] top = view.renderRows(0, 1, CancellationToken.NONE, ProgressReporter.NONE);
        int[] bottom = view.renderRows(9, 10, CancellationToken.NONE, ProgressReporter.NONE);
        assertArrayEquals(top, bottom);
    }

    @Test
    void validatesTheView() {
        assertThrows(IllegalArgumentException.class, () -> new MandelbrotView(0, 1, 0, 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new MandelbrotView(1, 1, 0, 0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new MandelbrotView(1, 1, Double.NaN, 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new MandelbrotView(1, 1, 0, 0, 1, 0));
    }
}
