package org.districompute.core.algorithm.image;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.result.ResultSummary;
import org.junit.jupiter.api.Test;

class RgbImageTest {

    @Test
    void packsAndUnpacksChannels() {
        int p = RgbImage.rgb(0x12, 0x34, 0x56);
        assertEquals(0x123456, p);
        assertEquals(0x12, RgbImage.red(p));
        assertEquals(0x34, RgbImage.green(p));
        assertEquals(0x56, RgbImage.blue(p));
    }

    @Test
    void rgbClampsChannels() {
        assertEquals(0xFF00FF, RgbImage.rgb(300, -20, 255));
    }

    @Test
    void validatesSize() {
        assertThrows(IllegalArgumentException.class, () -> RgbImage.black(0, 1));
        assertThrows(IllegalArgumentException.class, () -> RgbImage.black(RgbImage.MAX_DIMENSION + 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new RgbImage(2, 2, new int[3]));
    }

    @Test
    void pixelReadsRowMajor() {
        RgbImage image = new RgbImage(2, 2, new int[] {1, 2, 3, 4});
        assertEquals(2, image.pixel(1, 0));
        assertEquals(3, image.pixel(0, 1));
    }

    @Test
    void summaryReportsMeanChannels() {
        RgbImage image = new RgbImage(2, 1, new int[] {RgbImage.rgb(255, 0, 10), RgbImage.rgb(0, 0, 11)});
        ResultSummary summary = image.summary();
        assertEquals("image", summary.type());
        assertEquals(2L, summary.values().get("pixels"));
        assertEquals(127.5, summary.values().get("meanRed"));
        assertEquals(0.0, summary.values().get("meanGreen"));
        assertEquals(10.5, summary.values().get("meanBlue"));
    }

    @Test
    void equalityAndDigestFollowContent() {
        RgbImage a = new RgbImage(2, 1, new int[] {1, 2});
        RgbImage b = new RgbImage(2, 1, new int[] {1, 2});
        RgbImage tall = new RgbImage(1, 2, new int[] {1, 2});
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertEquals(a.digest(), b.digest());
        assertNotEquals(a, tall);
        assertNotEquals(a.digest(), tall.digest());
        assertEquals("RgbImage[2x1]", a.toString());
    }
}
