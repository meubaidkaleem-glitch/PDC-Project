package org.districompute.core.algorithm.image;

import java.util.Objects;
import org.districompute.core.DistriComputeException;
import org.districompute.core.ErrorCode;
import org.districompute.core.serialization.BinaryPayloadReader;
import org.districompute.core.serialization.BinaryPayloadWriter;
import org.districompute.core.serialization.PayloadCodec;

/**
 * Work unit of an image-filter partition: output rows {@code [rowStart, rowEnd)}, computed from a band of input
 * rows that includes the filter's halo. Locally the band is the whole input image; a decoded work unit carries only
 * the rows it needs.
 *
 * @param filter the filter
 * @param radius the radius
 * @param imageHeight height of the whole image, for clamping at its edges
 * @param band input rows: pixels, width and the image row of its first row
 * @param rowStart first output row
 * @param rowEnd row after the last
 */
public record FilterWork(ImageFilter filter, int radius, int imageHeight, ImageFilter.Source band, int rowStart,
        int rowEnd) {

    /**
     * Binary codec, format {@code image-filter-work/1}: filter code, radius, width, image height, rowStart, rowEnd,
     * first band row, band rows, then the band's pixels.
     */
    public static final PayloadCodec<FilterWork> CODEC = new PayloadCodec<>() {
        @Override
        public String format() {
            return "image-filter-work/1";
        }

        @Override
        public byte[] encode(FilterWork work) {
            int halo = work.filter().halo(work.radius());
            int first = Math.max(0, work.rowStart() - halo);
            int last = Math.min(work.imageHeight(), work.rowEnd() + halo);
            int width = work.band().width();
            int count = (last - first) * width;
            BinaryPayloadWriter writer = new BinaryPayloadWriter(format(), 8L * Integer.BYTES + 4L * count);
            writer.putInt(work.filter().code()).putInt(work.radius()).putInt(width).putInt(work.imageHeight())
                    .putInt(work.rowStart()).putInt(work.rowEnd()).putInt(first).putInt(last - first);
            writer.putInts(work.band().pixels(), (first - work.band().firstRow()) * width, count);
            return writer.finish();
        }

        @Override
        public FilterWork decode(byte[] bytes) {
            BinaryPayloadReader reader = new BinaryPayloadReader(bytes, format());
            ImageFilter filter;
            try {
                filter = ImageFilter.ofCode(reader.getInt());
            } catch (IllegalArgumentException e) {
                throw new DistriComputeException(ErrorCode.SERIALIZATION_FAILED,
                        "Malformed image-filter work unit: " + e.getMessage(), e);
            }
            int radius = reader.getBoundedInt("radius", FilterImageAlgorithm.MAX_RADIUS);
            int width = reader.getBoundedInt("width", RgbImage.MAX_DIMENSION);
            int imageHeight = reader.getBoundedInt("imageHeight", RgbImage.MAX_DIMENSION);
            int rowStart = reader.getBoundedInt("rowStart", imageHeight);
            int rowEnd = reader.getBoundedInt("rowEnd", imageHeight);
            int first = reader.getBoundedInt("bandStart", imageHeight);
            int rows = reader.getBoundedInt("bandRows", imageHeight);
            int[] pixels = reader.getInts((long) rows * width);
            reader.requireFullyConsumed();
            return new FilterWork(filter, radius, imageHeight, new ImageFilter.Source(pixels, width, first,
                    imageHeight), rowStart, rowEnd);
        }
    };

    /** Validates that the band covers the output rows and their halo. */
    public FilterWork {
        Objects.requireNonNull(filter, "filter");
        Objects.requireNonNull(band, "band");
        int width = band.width();
        if (width < 1 || band.pixels().length % width != 0) {
            throw new IllegalArgumentException("Invalid band width " + width);
        }
        int halo = filter.halo(radius);
        int bandEnd = band.firstRow() + band.pixels().length / width;
        if (rowStart < 0 || rowEnd < rowStart || rowEnd > imageHeight
                || band.firstRow() > Math.max(0, rowStart - halo) || bandEnd < Math.min(imageHeight, rowEnd + halo)) {
            throw new IllegalArgumentException("Band rows [" + band.firstRow() + ", " + bandEnd
                    + ") do not cover output rows [" + rowStart + ", " + rowEnd + ") with halo " + halo);
        }
    }
}
