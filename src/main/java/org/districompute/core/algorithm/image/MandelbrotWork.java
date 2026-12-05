package org.districompute.core.algorithm.image;

import java.util.Objects;
import org.districompute.core.serialization.BinaryPayloadReader;
import org.districompute.core.serialization.BinaryPayloadWriter;
import org.districompute.core.serialization.PayloadCodec;

/**
 * Work unit of a Mandelbrot partition: rows {@code [rowStart, rowEnd)} of the view.
 *
 * @param view the whole view
 * @param rowStart first row
 * @param rowEnd row after the last
 */
public record MandelbrotWork(MandelbrotView view, int rowStart, int rowEnd) {

    /**
     * Binary codec, format {@code mandelbrot-work/1}: width, height, maxIterations, rowStart, rowEnd, then the IEEE-754
     * bits of centerX, centerY and viewWidth.
     */
    public static final PayloadCodec<MandelbrotWork> CODEC = new PayloadCodec<>() {
        @Override
        public String format() {
            return "mandelbrot-work/1";
        }

        @Override
        public byte[] encode(MandelbrotWork work) {
            MandelbrotView view = work.view();
            return new BinaryPayloadWriter(format(), 5L * Integer.BYTES + 3L * Long.BYTES)
                    .putInt(view.width()).putInt(view.height()).putInt(view.maxIterations())
                    .putInt(work.rowStart()).putInt(work.rowEnd())
                    .putLong(Double.doubleToRawLongBits(view.centerX()))
                    .putLong(Double.doubleToRawLongBits(view.centerY()))
                    .putLong(Double.doubleToRawLongBits(view.viewWidth()))
                    .finish();
        }

        @Override
        public MandelbrotWork decode(byte[] bytes) {
            BinaryPayloadReader reader = new BinaryPayloadReader(bytes, format());
            int width = reader.getBoundedInt("width", RgbImage.MAX_DIMENSION);
            int height = reader.getBoundedInt("height", RgbImage.MAX_DIMENSION);
            int maxIterations = reader.getBoundedInt("maxIterations", MandelbrotAlgorithm.MAX_ITERATIONS);
            int rowStart = reader.getBoundedInt("rowStart", height);
            int rowEnd = reader.getBoundedInt("rowEnd", height);
            double centerX = Double.longBitsToDouble(reader.getLong());
            double centerY = Double.longBitsToDouble(reader.getLong());
            double viewWidth = Double.longBitsToDouble(reader.getLong());
            reader.requireFullyConsumed();
            return new MandelbrotWork(new MandelbrotView(width, height, centerX, centerY, viewWidth, maxIterations),
                    rowStart, rowEnd);
        }
    };

    /** Validates that the rows lie inside the view. */
    public MandelbrotWork {
        Objects.requireNonNull(view, "view");
        if (rowStart < 0 || rowEnd < rowStart || rowEnd > view.height()) {
            throw new IllegalArgumentException("Rows [" + rowStart + ", " + rowEnd + ") are outside the view");
        }
    }
}
