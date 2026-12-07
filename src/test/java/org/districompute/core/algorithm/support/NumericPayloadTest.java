package org.districompute.core.algorithm.support;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.DistriComputeException;
import org.districompute.core.ErrorCode;
import org.districompute.core.serialization.PayloadCodec;
import org.junit.jupiter.api.Test;

class NumericPayloadTest {

    private record Pair(long count, double mean) {
        Pair {
            if (count < 0) {
                throw new IllegalArgumentException("negative count");
            }
        }
    }

    private static final PayloadCodec<Pair> CODEC = NumericPayload.codec("test.pair",
            p -> new NumericPayload(new long[] {p.count()}, new double[] {p.mean()}),
            n -> new Pair(n.integers()[0], n.reals()[0]));

    @Test
    void roundTripsThroughTheCodec() {
        Pair pair = new Pair(42, 3.5);
        assertEquals("test.pair", CODEC.format());
        assertEquals(pair, CODEC.decode(CODEC.encode(pair)));
    }

    @Test
    void emptyArraysRoundTrip() {
        PayloadCodec<NumericPayload> identity = NumericPayload.codec("test.raw", p -> p, p -> p);
        NumericPayload decoded = identity.decode(identity.encode(new NumericPayload(new long[0], new double[0])));
        assertArrayEquals(new long[0], decoded.integers());
        assertArrayEquals(new double[0], decoded.reals());
    }

    @Test
    void invalidContentBecomesASerializationFailure() {
        PayloadCodec<NumericPayload> raw = NumericPayload.codec("test.pair", p -> p, p -> p);
        byte[] bytes = raw.encode(new NumericPayload(new long[] {-1}, new double[] {0}));
        DistriComputeException e = assertThrows(DistriComputeException.class, () -> CODEC.decode(bytes));
        assertEquals(ErrorCode.SERIALIZATION_FAILED, e.code());
    }

    @Test
    void missingValuesBecomeASerializationFailure() {
        PayloadCodec<NumericPayload> raw = NumericPayload.codec("test.pair", p -> p, p -> p);
        byte[] bytes = raw.encode(new NumericPayload(new long[0], new double[0]));
        assertThrows(DistriComputeException.class, () -> CODEC.decode(bytes));
    }

    @Test
    void requiresBothArrays() {
        assertThrows(NullPointerException.class, () -> new NumericPayload(null, new double[0]));
        assertThrows(NullPointerException.class, () -> new NumericPayload(new long[0], null));
    }
}
