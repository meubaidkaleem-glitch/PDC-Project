package org.districompute.core.algorithm.image;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import org.districompute.core.result.DigestBuilder;
import org.districompute.core.result.ResultSummary;

/**
 * An RGB image of {@code width × height} pixels in row-major order. Each pixel is {@code 0xRRGGBB} (8 bits per
 * channel, no alpha), so the value of every pixel is in {@code [0, 0xFFFFFF]}.
 *
 * <p>The pixel array is shared, not copied: an image created from an array is a view of it.
 */
public final class RgbImage {

    /** Largest pixel value, white. */
    public static final int MAX_PIXEL = 0xFFFFFF;

    /** Largest width or height. */
    public static final int MAX_DIMENSION = 8192;

    private final int width;
    private final int height;
    private final int[] pixels;

    /**
     * Wraps a pixel array.
     *
     * @param width width in pixels, 1 to {@link #MAX_DIMENSION}
     * @param height height in pixels, 1 to {@link #MAX_DIMENSION}
     * @param pixels {@code width × height} pixels in row-major order
     */
    public RgbImage(int width, int height, int[] pixels) {
        if (width < 1 || height < 1 || width > MAX_DIMENSION || height > MAX_DIMENSION) {
            throw new IllegalArgumentException("Invalid image size " + width + "x" + height);
        }
        if (pixels.length != width * height) {
            throw new IllegalArgumentException(
                    "Expected " + (width * height) + " pixels for " + width + "x" + height + ", got " + pixels.length);
        }
        this.width = width;
        this.height = height;
        this.pixels = pixels;
    }

    /**
     * A black image.
     *
     * @param width width in pixels
     * @param height height in pixels
     * @return the image
     */
    public static RgbImage black(int width, int height) {
        return new RgbImage(width, height, new int[width * height]);
    }

    /**
     * Width in pixels.
     *
     * @return the width
     */
    public int width() {
        return width;
    }

    /**
     * Height in pixels.
     *
     * @return the height
     */
    public int height() {
        return height;
    }

    /**
     * The pixel array (not a copy).
     *
     * @return {@code width × height} pixels in row-major order
     */
    public int[] pixels() {
        return pixels;
    }

    /**
     * One pixel.
     *
     * @param x column, 0 to {@code width - 1}
     * @param y row, 0 to {@code height - 1}
     * @return {@code 0xRRGGBB}
     */
    public int pixel(int x, int y) {
        return pixels[y * width + x];
    }

    /**
     * Canonical digest of the size and every pixel, equal for equal images on every platform.
     *
     * @return {@code sha256:…}
     */
    public String digest() {
        return new DigestBuilder("rgb-image").putLong(width).putLong(height).putInts(pixels, 0, pixels.length)
                .finish();
    }

    /**
     * Summary of an image result: size, mean of each channel and the digest.
     *
     * @return the summary
     */
    public ResultSummary summary() {
        long red = 0;
        long green = 0;
        long blue = 0;
        for (int p : pixels) {
            red += p >>> 16 & 0xFF;
            green += p >>> 8 & 0xFF;
            blue += p & 0xFF;
        }
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("width", width);
        values.put("height", height);
        values.put("pixels", pixels.length);
        values.put("meanRed", Math.round(red * 100.0 / pixels.length) / 100.0);
        values.put("meanGreen", Math.round(green * 100.0 / pixels.length) / 100.0);
        values.put("meanBlue", Math.round(blue * 100.0 / pixels.length) / 100.0);
        return new ResultSummary("image", digest(), values);
    }

    /**
     * Red channel of a pixel.
     *
     * @param pixel {@code 0xRRGGBB}
     * @return 0 to 255
     */
    public static int red(int pixel) {
        return pixel >>> 16 & 0xFF;
    }

    /**
     * Green channel of a pixel.
     *
     * @param pixel {@code 0xRRGGBB}
     * @return 0 to 255
     */
    public static int green(int pixel) {
        return pixel >>> 8 & 0xFF;
    }

    /**
     * Blue channel of a pixel.
     *
     * @param pixel {@code 0xRRGGBB}
     * @return 0 to 255
     */
    public static int blue(int pixel) {
        return pixel & 0xFF;
    }

    /**
     * Packs three channels, each clamped to {@code [0, 255]}.
     *
     * @param red red
     * @param green green
     * @param blue blue
     * @return {@code 0xRRGGBB}
     */
    public static int rgb(int red, int green, int blue) {
        return clamp(red) << 16 | clamp(green) << 8 | clamp(blue);
    }

    private static int clamp(int channel) {
        return Math.max(0, Math.min(255, channel));
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof RgbImage image && image.width == width && image.height == height
                && Arrays.equals(image.pixels, pixels);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * width + height) + Arrays.hashCode(pixels);
    }

    @Override
    public String toString() {
        return "RgbImage[" + width + "x" + height + "]";
    }
}
