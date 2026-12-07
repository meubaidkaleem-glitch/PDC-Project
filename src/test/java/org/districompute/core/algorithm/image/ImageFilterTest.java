package org.districompute.core.algorithm.image;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ImageFilterTest {

    private static ImageFilter.Source uniform(int pixel, int size) {
        int[] pixels = new int[size * size];
        Arrays.fill(pixels, pixel);
        return new ImageFilter.Source(pixels, size, 0, size);
    }

    @Test
    void codesRoundTrip() {
        for (ImageFilter f : ImageFilter.values()) {
            assertEquals(f, ImageFilter.ofCode(f.code()));
        }
        assertThrows(IllegalArgumentException.class, () -> ImageFilter.ofCode(99));
    }

    @Test
    void onlyBoxBlurUsesTheRadius() {
        assertTrue(ImageFilter.BOX_BLUR.usesRadius());
        assertEquals(3, ImageFilter.BOX_BLUR.halo(3));
        assertFalse(ImageFilter.INVERT.usesRadius());
        assertEquals(0, ImageFilter.INVERT.halo(3));
        assertEquals(2, ImageFilter.GAUSSIAN_BLUR.halo(7));
        assertEquals(1, ImageFilter.SHARPEN.halo(7));
    }

    @Test
    void pointFilters() {
        ImageFilter.Source source = uniform(RgbImage.rgb(200, 100, 50), 1);
        assertEquals(RgbImage.rgb(55, 155, 205), ImageFilter.INVERT.apply(source, 0, 0, 1));
        int gray = ImageFilter.GRAYSCALE.apply(source, 0, 0, 1);
        assertEquals(RgbImage.red(gray), RgbImage.green(gray));
        assertEquals(RgbImage.green(gray), RgbImage.blue(gray));
        int sepia = ImageFilter.SEPIA.apply(source, 0, 0, 1);
        assertTrue(RgbImage.red(sepia) >= RgbImage.green(sepia) && RgbImage.green(sepia) >= RgbImage.blue(sepia));
    }

    @Test
    void neighbourhoodFiltersLeaveUniformImagesAlone() {
        int pixel = RgbImage.rgb(90, 120, 30);
        ImageFilter.Source source = uniform(pixel, 5);
        assertEquals(pixel, ImageFilter.BOX_BLUR.apply(source, 2, 2, 2));
        assertEquals(pixel, ImageFilter.GAUSSIAN_BLUR.apply(source, 2, 2, 1));
        assertEquals(pixel, ImageFilter.SHARPEN.apply(source, 2, 2, 1));
        assertEquals(0, ImageFilter.EDGE_DETECT.apply(source, 2, 2, 1));
    }

    @Test
    void edgeDetectFindsAVerticalEdge() {
        int[] pixels = new int[9];
        for (int y = 0; y < 3; y++) {
            pixels[y * 3 + 2] = 0xFFFFFF;
        }
        int edge = ImageFilter.EDGE_DETECT.apply(new ImageFilter.Source(pixels, 3, 0, 3), 1, 1, 1);
        assertTrue(RgbImage.red(edge) > 200);
    }

    @Test
    void sourceClampsCoordinatesAtTheBorder() {
        ImageFilter.Source source = new ImageFilter.Source(new int[] {1, 2, 3, 4}, 2, 0, 2);
        assertEquals(1, source.get(-5, -5));
        assertEquals(4, source.get(9, 9));
        ImageFilter.Source band = new ImageFilter.Source(new int[] {3, 4}, 2, 1, 2);
        assertEquals(3, band.get(0, 1));
    }
}
