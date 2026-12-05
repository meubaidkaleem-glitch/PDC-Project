package org.districompute.core.algorithm.image;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.districompute.core.execution.CancellationToken;
import org.districompute.core.partition.PartitionBounds;
import org.districompute.core.partition.RangeBounds;
import org.districompute.core.serialization.BinaryPayloadReader;
import org.districompute.core.serialization.BinaryPayloadWriter;
import org.districompute.core.serialization.PayloadCodec;

/**
 * Partial result of an image partition: the output rows {@code [rowStart, rowStart + rows)} of an image of the
 * given width, in row-major order.
 *
 * @param rowStart first output row
 * @param width image width in pixels
 * @param pixels the rows' pixels, a multiple of {@code width} in length
 */
public record ImageRows(int rowStart, int width, int[] pixels) {

    /** Binary codec, format {@code image-rows/1}: rowStart, width, row count, then the pixels. */
    public static final PayloadCodec<ImageRows> CODEC = new PayloadCodec<>() {
        @Override
        public String format() {
            return "image-rows/1";
        }

        @Override
        public byte[] encode(ImageRows rows) {
            BinaryPayloadWriter writer = new BinaryPayloadWriter(format(), 12L + 4L * rows.pixels().length);
            writer.putInt(rows.rowStart()).putInt(rows.width()).putInt(rows.rows());
            writer.putInts(rows.pixels(), 0, rows.pixels().length);
            return writer.finish();
        }

        @Override
        public ImageRows decode(byte[] bytes) {
            BinaryPayloadReader reader = new BinaryPayloadReader(bytes, format());
            int rowStart = reader.getBoundedInt("rowStart", RgbImage.MAX_DIMENSION);
            int width = reader.getBoundedInt("width", RgbImage.MAX_DIMENSION);
            int count = reader.getBoundedInt("rows", RgbImage.MAX_DIMENSION);
            int[] pixels = reader.getInts((long) width * count);
            reader.requireFullyConsumed();
            return new ImageRows(rowStart, width, pixels);
        }
    };

    /** Validates the shape. */
    public ImageRows {
        if (rowStart < 0 || width < 1 || pixels.length % width != 0) {
            throw new IllegalArgumentException("Invalid image rows: start " + rowStart + ", width " + width
                    + ", " + pixels.length + " pixels");
        }
    }

    /**
     * Number of rows.
     *
     * @return {@code pixels.length / width}
     */
    public int rows() {
        return pixels.length / width;
    }

    /**
     * Checks a partial result against the rows its partition asked for.
     *
     * @param bounds the partition's row range
     * @param rows the partial result
     * @return a description of the problem, or empty when the partial result fits
     */
    public static Optional<String> problem(PartitionBounds bounds, ImageRows rows) {
        if (!(bounds instanceof RangeBounds range)) {
            return Optional.of("image partitions need RANGE bounds over rows, got "
                    + bounds.getClass().getSimpleName());
        }
        if (rows.rowStart() != range.start() || rows.rows() != range.elementCount()) {
            return Optional.of("rows " + rows.rowStart() + "+" + rows.rows() + " do not match partition rows "
                    + range.start() + "+" + range.elementCount());
        }
        for (int pixel : rows.pixels()) {
            if (pixel < 0 || pixel > RgbImage.MAX_PIXEL) {
                return Optional.of("pixel value " + pixel + " is outside 0x000000-0xFFFFFF");
            }
        }
        return Optional.empty();
    }

    /**
     * Assembles accepted partial results into the image. Every partial result must have the same width, and the
     * plan's ranges must cover rows {@code 0} to the image height exactly once.
     *
     * @param plan the partition plan
     * @param partials one partial result per partition
     * @param cancellation cancellation token
     * @return the image
     */
    public static RgbImage assemble(List<PartitionBounds> plan, List<ImageRows> partials,
            CancellationToken cancellation) {
        int height = 0;
        for (PartitionBounds bounds : plan) {
            height = Math.max(height, Math.toIntExact(((RangeBounds) bounds).endExclusive()));
        }
        int width = partials.get(0).width();
        int[] pixels = new int[width * height];
        for (ImageRows rows : partials) {
            cancellation.throwIfCancelled();
            if (rows.width() != width) {
                throw new IllegalStateException("Partial results have different widths: " + width + " and "
                        + rows.width());
            }
            System.arraycopy(rows.pixels(), 0, pixels, rows.rowStart() * width, rows.pixels().length);
        }
        return new RgbImage(width, height, pixels);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ImageRows rows && rows.rowStart == rowStart && rows.width == width
                && Arrays.equals(rows.pixels, pixels);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * rowStart + width) + Arrays.hashCode(pixels);
    }

    @Override
    public String toString() {
        return "ImageRows[start=" + rowStart + ", width=" + width + ", rows=" + rows() + "]";
    }
}
