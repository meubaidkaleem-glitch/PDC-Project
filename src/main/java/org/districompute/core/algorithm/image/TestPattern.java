package org.districompute.core.algorithm.image;

import org.districompute.core.algorithm.support.CounterRandom;
import org.districompute.core.execution.CancellationToken;

/**
 * Deterministic test image for {@code image.filter} with generated input: a red-green gradient, concentric rings
 * around the centre, a checkerboard in the lowest quarter, and noise of ±16 per channel from
 * {@link CounterRandom} (streams 0, 1 and 2 for red, green and blue, indexed by pixel). It has smooth areas, hard
 * edges and noise, so every filter visibly changes it. Every pixel depends only on its position and the seed.
 */
public final class TestPattern {

    private TestPattern() {
    }

    /**
     * Generates the pattern.
     *
     * @param width width in pixels
     * @param height height in pixels
     * @param seed noise seed
     * @param cancellation checked once per row
     * @return the image
     */
    public static RgbImage generate(int width, int height, long seed, CancellationToken cancellation) {
        int[] pixels = new int[width * height];
        int ring = Math.max(1, Math.min(width, height) / 16);
        int square = Math.max(1, Math.min(width, height) / 12);
        long cx = width / 2;
        long cy = height / 2;
        for (int y = 0; y < height; y++) {
            cancellation.throwIfCancelled();
            for (int x = 0; x < width; x++) {
                int r = width > 1 ? x * 255 / (width - 1) : 128;
                int g = height > 1 ? y * 255 / (height - 1) : 128;
                int b = 128;
                long dx = x - cx;
                long dy = y - cy;
                int band = (int) (Math.sqrt((double) (dx * dx + dy * dy)) / ring);
                if (band < 6 && band % 2 == 0) {
                    r = (r + 255) / 2;
                    g = (g + 255) / 2;
                    b = (b + 255) / 2;
                }
                if (y >= height - height / 4 && (x / square + y / square) % 2 == 0) {
                    r /= 4;
                    g /= 4;
                    b /= 4;
                }
                long index = (long) y * width + x;
                r += CounterRandom.boundedAt(seed, 0, index, 33) - 16;
                g += CounterRandom.boundedAt(seed, 1, index, 33) - 16;
                b += CounterRandom.boundedAt(seed, 2, index, 33) - 16;
                pixels[(int) index] = RgbImage.rgb(r, g, b);
            }
        }
        return new RgbImage(width, height, pixels);
    }
}
