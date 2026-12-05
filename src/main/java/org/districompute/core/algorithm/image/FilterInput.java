package org.districompute.core.algorithm.image;

import java.util.Objects;
import org.districompute.core.execution.CancellationToken;
import org.districompute.core.execution.ProgressReporter;

/**
 * Input of {@code image.filter}: the image, the filter and its radius.
 *
 * @param image the input image
 * @param filter the filter
 * @param radius neighbourhood radius (read by {@link ImageFilter#BOX_BLUR} only)
 */
public record FilterInput(RgbImage image, ImageFilter filter, int radius) {

    /** Validates the components. */
    public FilterInput {
        Objects.requireNonNull(image, "image");
        Objects.requireNonNull(filter, "filter");
        if (radius < 1 || radius > FilterImageAlgorithm.MAX_RADIUS) {
            throw new IllegalArgumentException("Invalid radius " + radius);
        }
    }

    /**
     * Filters rows {@code [rowStart, rowEnd)} of a band of the input.
     *
     * @param filter the filter
     * @param radius the radius
     * @param source input rows covering the output rows and their halo
     * @param rowStart first output row
     * @param rowEnd row after the last
     * @param cancellation checked once per row
     * @param progress advanced by one per row
     * @return the output rows' pixels
     */
    static int[] filterRows(ImageFilter filter, int radius, ImageFilter.Source source, int rowStart, int rowEnd,
            CancellationToken cancellation, ProgressReporter progress) {
        int width = source.width();
        int[] out = new int[(rowEnd - rowStart) * width];
        for (int y = rowStart; y < rowEnd; y++) {
            cancellation.throwIfCancelled();
            int offset = (y - rowStart) * width;
            for (int x = 0; x < width; x++) {
                out[offset + x] = filter.apply(source, x, y, radius);
            }
            progress.advance(1);
        }
        return out;
    }
}
