package org.districompute.core.algorithm.simulation;

import java.util.function.LongConsumer;
import org.districompute.core.execution.CancellationToken;

/**
 * Two-dimensional heat diffusion on an {@code size × size} plate whose edges are held at 0 (Dirichlet boundary),
 * advanced by {@code steps} explicit finite-difference (FTCS) steps:
 * {@code u' = u + alpha · (north + south + west + east − 4u)}. The scheme is stable and satisfies the maximum
 * principle for {@code alpha ≤ 0.25}.
 *
 * <p>The initial temperature is generated, not uploaded: a 100° square in the middle of the plate and a 60° square
 * towards one corner, 0 elsewhere. Every node, worker and verifier can therefore regenerate any part of it.
 *
 * <p>{@link #evolve} is the only kernel. It advances a block of the plate together with a halo of {@code steps}
 * cells on every side; the halo's outer edge stays frozen, and an error introduced there travels one cell per
 * step, so after {@code steps} steps it has not reached the block. The block's values are therefore exactly those
 * of the whole plate, operation for operation. The sequential run evolves the whole plate (its edge is the real
 * boundary), partitions evolve their block, and verification evolves single cells: results agree bit for bit.
 *
 * @param size cells per side, at least 3
 * @param steps time steps, at least 1
 * @param alpha diffusion number {@code κ·Δt/Δx²}, in (0, 0.25]
 */
public record HeatProblem(int size, int steps, double alpha) {

    /** Validates the problem. */
    public HeatProblem {
        if (size < 3 || steps < 1) {
            throw new IllegalArgumentException("Need size ≥ 3 and steps ≥ 1, got " + size + " and " + steps);
        }
        if (!(alpha > 0 && alpha <= 0.25)) {
            throw new IllegalArgumentException("alpha must be in (0, 0.25], got " + alpha);
        }
    }

    /** Hottest initial temperature; the maximum principle bounds every later value by it. */
    public static final double MAX_TEMPERATURE = 100.0;

    /**
     * Initial temperature of cell {@code (row, col)}.
     *
     * @param row row
     * @param col column
     * @return the temperature at step 0
     */
    public double initial(int row, int col) {
        if (row == 0 || col == 0 || row == size - 1 || col == size - 1) {
            return 0.0;
        }
        int half = size / 2;
        int radius = Math.max(1, size / 8);
        if (Math.abs(row - half) < radius && Math.abs(col - half) < radius) {
            return MAX_TEMPERATURE;
        }
        int spot = Math.max(1, size / 16);
        if (Math.abs(row - size / 4) < spot && Math.abs(col - 3 * size / 4) < spot) {
            return 60.0;
        }
        return 0.0;
    }

    /**
     * Temperatures of the block {@code [rowStart, rowEnd) × [colStart, colEnd)} after {@link #steps()} steps.
     *
     * @param rowStart first row
     * @param rowEnd row after the last
     * @param colStart first column
     * @param colEnd column after the last
     * @param cancellation checked every few steps
     * @param onStep called after every step (for progress), may be {@code null}
     * @return the block, row-major
     */
    public double[] evolve(int rowStart, int rowEnd, int colStart, int colEnd, CancellationToken cancellation,
            LongConsumer onStep) {
        if (rowStart < 0 || rowEnd > size || rowStart >= rowEnd || colStart < 0 || colEnd > size
                || colStart >= colEnd) {
            throw new IllegalArgumentException("Block outside the plate");
        }
        int top = Math.max(0, rowStart - steps);
        int bottom = Math.min(size, rowEnd + steps);
        int left = Math.max(0, colStart - steps);
        int right = Math.min(size, colEnd + steps);
        int height = bottom - top;
        int width = right - left;
        double[] current = new double[height * width];
        for (int i = 0; i < height; i++) {
            for (int j = 0; j < width; j++) {
                current[i * width + j] = initial(top + i, left + j);
            }
        }
        // Only interior cells are ever written, so both buffers keep the frozen edge.
        double[] next = current.clone();
        for (int s = 0; s < steps; s++) {
            if ((s & 7) == 0) {
                cancellation.throwIfCancelled();
            }
            for (int i = 1; i < height - 1; i++) {
                int row = i * width;
                for (int j = 1; j < width - 1; j++) {
                    int k = row + j;
                    double u = current[k];
                    next[k] = u + alpha * (current[k - width] + current[k + width] + current[k - 1] + current[k + 1]
                            - 4.0 * u);
                }
            }
            double[] swap = current;
            current = next;
            next = swap;
            if (onStep != null) {
                onStep.accept(1);
            }
        }
        int rows = rowEnd - rowStart;
        int cols = colEnd - colStart;
        double[] block = new double[rows * cols];
        for (int i = 0; i < rows; i++) {
            System.arraycopy(current, (rowStart - top + i) * width + (colStart - left), block, i * cols, cols);
        }
        return block;
    }
}
