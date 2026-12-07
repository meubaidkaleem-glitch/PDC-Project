package org.districompute.core.algorithm.primes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.DistriComputeException;
import org.districompute.core.ErrorCode;
import org.districompute.core.serialization.BinaryPayloadWriter;
import org.junit.jupiter.api.Test;

class PrimeCountTest {

    @Test
    void countCodecRoundTrips() {
        PrimeCount count = new PrimeCount(1, 100, 25);
        assertEquals("primes-count/1", PrimeCount.CODEC.format());
        assertEquals(count, PrimeCount.CODEC.decode(PrimeCount.CODEC.encode(count)));
    }

    @Test
    void rangeCodecRoundTrips() {
        PrimeRange range = new PrimeRange(10, 20);
        assertEquals("primes-range/1", PrimeCount.RANGE_CODEC.format());
        assertEquals(range, PrimeCount.RANGE_CODEC.decode(PrimeCount.RANGE_CODEC.encode(range)));
    }

    @Test
    void rangeCodecRejectsInvalidRanges() {
        byte[] bytes = new BinaryPayloadWriter("primes-range/1", 16).putLong(20).putLong(10).finish();
        DistriComputeException e = assertThrows(DistriComputeException.class,
                () -> PrimeCount.RANGE_CODEC.decode(bytes));
        assertEquals(ErrorCode.SERIALIZATION_FAILED, e.code());
    }

    @Test
    void codecsDoNotAcceptEachOthersPayloads() {
        byte[] range = PrimeCount.RANGE_CODEC.encode(new PrimeRange(1, 2));
        assertThrows(DistriComputeException.class, () -> PrimeCount.CODEC.decode(range));
    }
}
