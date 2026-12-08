package org.districompute.core.algorithm.simulation;

import java.util.Objects;
import org.districompute.core.serialization.BinaryPayloadReader;
import org.districompute.core.serialization.BinaryPayloadWriter;
import org.districompute.core.serialization.PayloadCodec;

/**
 * Bodies {@code [from, to)} of a system to advance. A worker regenerates the whole system from its parameters
 * (O(n), far cheaper than the O(n·(to − from)) force computation), so 40 bytes travel instead of the positions.
 *
 * @param system the system
 * @param from first body
 * @param to body after the last
 */
public record NBodyWork(NBodySystem system, int from, int to) {

    /** Binary codec for remote workers. */
    public static final PayloadCodec<NBodyWork> CODEC = new PayloadCodec<>() {
        @Override
        public String format() {
            return "n-body-work/1";
        }

        @Override
        public byte[] encode(NBodyWork work) {
            NBodySystem s = work.system();
            return new BinaryPayloadWriter(format(), 3L * Integer.BYTES + 3L * Long.BYTES)
                    .putInt(s.bodies()).putInt(work.from()).putInt(work.to()).putLong(s.seed())
                    .putLong(Double.doubleToRawLongBits(s.dt())).putLong(Double.doubleToRawLongBits(s.softening()))
                    .finish();
        }

        @Override
        public NBodyWork decode(byte[] bytes) {
            BinaryPayloadReader reader = new BinaryPayloadReader(bytes, format());
            int bodies = reader.getBoundedInt("bodies", NBodyAlgorithm.MAX_BODIES);
            int from = reader.getBoundedInt("from", bodies);
            int to = reader.getBoundedInt("to", bodies);
            long seed = reader.getLong();
            double dt = Double.longBitsToDouble(reader.getLong());
            double softening = Double.longBitsToDouble(reader.getLong());
            reader.requireFullyConsumed();
            return new NBodyWork(new NBodySystem(bodies, seed, dt, softening), from, to);
        }
    };

    /** Validates the range. */
    public NBodyWork {
        Objects.requireNonNull(system, "system");
        if (from < 0 || to < from || to > system.bodies()) {
            throw new IllegalArgumentException("Bodies [" + from + ", " + to + ") are outside the system");
        }
    }
}
