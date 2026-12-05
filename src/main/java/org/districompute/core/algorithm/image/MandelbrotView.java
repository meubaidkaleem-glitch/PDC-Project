package org.districompute.core.algorithm.image;

import org.districompute.core.execution.CancellationToken;
import org.districompute.core.execution.ProgressReporter;

/**
 * The region of the complex plane rendered by {@code image.mandelbrot}, and the rendering itself.
 *
 * <p>Pixel {@code (x, y)} samples the point {@code c = (centerX + (x + ½ − width/2)·s) + (centerY − (y + ½ −
 * height/2)·s)·i} with {@code s = viewWidth / width}, so the view keeps its region when the resolution changes. The
 * pixel counts the iterations of {@code z ← z² + c} from {@code z = 0} until {@code |z| > 2}, up to
 * {@code maxIterations}. Points that do not escape are black; the others are coloured by the polynomial gradient
 * {@code (9(1−t)t³, 15(1−t)²t², 8.5(1−t)³t)} of {@code t = iterations / maxIterations}. Java's floating-point
 * arithmetic is reproducible, so every thread and worker computes identical pixels.
 *
 * @param width image width in pixels
 * @param height image height in pixels
 * @param centerX real part of the view's centre
 * @param centerY imaginary part of the view's centre
 * @param viewWidth width of the view in the complex plane
 * @param maxIterations iteration limit
 */
public record MandelbrotView(int width, int height, double centerX, double centerY, double viewWidth,
        int maxIterations) {

    /** Validates the view. */
    public MandelbrotView {
        if (width < 1 || height < 1 || width > RgbImage.MAX_DIMENSION || height > RgbImage.MAX_DIMENSION) {
            throw new IllegalArgumentException("Invalid image size " + width + "x" + height);
        }
        if (!(viewWidth > 0) || !Double.isFinite(viewWidth) || !Double.isFinite(centerX)
                || !Double.isFinite(centerY)) {
            throw new IllegalArgumentException("Invalid view");
        }
        if (maxIterations < 1) {
            throw new IllegalArgumentException("maxIterations must be positive");
        }
    }

    /**
     * Number of iterations before the orbit of pixel {@code (x, y)} escapes.
     *
     * @param x column
     * @param y row
     * @return 0 to {@code maxIterations}; {@code maxIterations} means the point did not escape
     */
    public int iterations(int x, int y) {
        double step = viewWidth / width;
        double cr = centerX + (x + 0.5 - width / 2.0) * step;
        double ci = centerY - (y + 0.5 - height / 2.0) * step;
        double zr = 0;
        double zi = 0;
        int n = 0;
        while (n < maxIterations) {
            double zr2 = zr * zr;
            double zi2 = zi * zi;
            if (zr2 + zi2 > 4.0) {
                break;
            }
            zi = 2 * zr * zi + ci;
            zr = zr2 - zi2 + cr;
            n++;
        }
        return n;
    }

    /**
     * The colour of pixel {@code (x, y)}.
     *
     * @param x column
     * @param y row
     * @return {@code 0xRRGGBB}
     */
    public int pixel(int x, int y) {
        int n = iterations(x, y);
        if (n >= maxIterations) {
            return 0;
        }
        double t = (double) n / maxIterations;
        double u = 1 - t;
        return RgbImage.rgb((int) (9 * u * t * t * t * 255), (int) (15 * u * u * t * t * 255),
                (int) (8.5 * u * u * u * t * 255));
    }

    /**
     * Renders rows {@code [rowStart, rowEnd)}.
     *
     * @param rowStart first row
     * @param rowEnd row after the last
     * @param cancellation checked once per row
     * @param progress advanced by one per row
     * @return the rows' pixels
     */
    public int[] renderRows(int rowStart, int rowEnd, CancellationToken cancellation, ProgressReporter progress) {
        int[] out = new int[(rowEnd - rowStart) * width];
        for (int y = rowStart; y < rowEnd; y++) {
            cancellation.throwIfCancelled();
            int offset = (y - rowStart) * width;
            for (int x = 0; x < width; x++) {
                out[offset + x] = pixel(x, y);
            }
            progress.advance(1);
        }
        return out;
    }
}
