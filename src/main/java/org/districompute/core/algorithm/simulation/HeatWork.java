package org.districompute.core.algorithm.simulation;

import java.util.Objects;
import org.districompute.core.partition.BlockBounds;
import org.districompute.core.serialization.BinaryPayloadReader;
import org.districompute.core.serialization.BinaryPayloadWriter;
import org.districompute.core.serialization.PayloadCodec;

/**
 * One block of the plate to evolve. Only the problem and the block travel to a worker (36 bytes): the worker
 * regenerates the initial temperatures of the block and its halo itself.
 *
 * @param problem the simulation
 * @param block the cells this partition produces
 */
public record HeatWork(HeatProblem problem, BlockBounds block) {

    /** Binary codec for remote workers. */
    public static final PayloadCodec<HeatWork> CODEC = new PayloadCodec<>() {
        @Override
        public String format() {
            return "heat-diffusion-work/1";
        }

        @Override
        public byte[] encode(HeatWork work) {
            HeatProblem p = work.problem();
            BlockBounds b = work.block();
            return new BinaryPayloadWriter(format(), 6L * Integer.BYTES + Long.BYTES)
                    .putInt(p.size()).putInt(p.steps()).putLong(Double.doubleToRawLongBits(p.alpha()))
                    .putInt(b.rowStart()).putInt(b.rowEnd()).putInt(b.colStart()).putInt(b.colEnd())
                    .finish();
        }

        @Override
        public HeatWork decode(byte[] bytes) {
            BinaryPayloadReader reader = new BinaryPayloadReader(bytes, format());
            int size = reader.getBoundedInt("size", HeatDiffusionAlgorithm.MAX_SIZE);
            int steps = reader.getBoundedInt("steps", HeatDiffusionAlgorithm.MAX_STEPS);
            double alpha = Double.longBitsToDouble(reader.getLong());
            int rowStart = reader.getBoundedInt("rowStart", size);
            int rowEnd = reader.getBoundedInt("rowEnd", size);
            int colStart = reader.getBoundedInt("colStart", size);
            int colEnd = reader.getBoundedInt("colEnd", size);
            reader.requireFullyConsumed();
            return new HeatWork(new HeatProblem(size, steps, alpha), new BlockBounds(rowStart, rowEnd, colStart,
                    colEnd));
        }
    };

    /** Validates the block. */
    public HeatWork {
        Objects.requireNonNull(problem, "problem");
        Objects.requireNonNull(block, "block");
        if (block.rowEnd() > problem.size() || block.colEnd() > problem.size()) {
            throw new IllegalArgumentException("Block outside the plate");
        }
    }
}
