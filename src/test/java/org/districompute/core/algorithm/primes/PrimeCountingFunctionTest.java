package org.districompute.core.algorithm.primes;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.districompute.core.execution.CancellationToken;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PrimeCountingFunctionTest {

    @ParameterizedTest
    @CsvSource({"-5,0", "0,0", "1,0", "2,1", "3,2", "10,4", "100,25", "1000,168", "10000,1229", "1000000,78498",
        "1000000000,50847534"})
    void matchesKnownValuesOfPi(long n, long expected) {
        assertEquals(expected, PrimeCountingFunction.primePi(n, CancellationToken.NONE));
    }

    @ParameterizedTest
    @CsvSource({"97", "4096", "65537"})
    void agreesWithTheSieve(long n) {
        long sieved = SegmentedSieve.countPrimes(0, n, SegmentedSieve.oddPrimesUpTo(SegmentedSieve.isqrt(n)),
                CancellationToken.NONE, org.districompute.core.execution.ProgressReporter.NONE);
        assertEquals(sieved, PrimeCountingFunction.primePi(n, CancellationToken.NONE));
    }
}
