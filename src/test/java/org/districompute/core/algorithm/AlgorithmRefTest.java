package org.districompute.core.algorithm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class AlgorithmRefTest {

    @Test
    void unversionedReferencePrintsTheIdOnly() {
        AlgorithmRef ref = AlgorithmRef.of("primes.count");
        assertNull(ref.version());
        assertEquals("primes.count", ref.toString());
    }

    @Test
    void versionedReferencePrintsIdAtVersion() {
        AlgorithmRef ref = AlgorithmRef.of("primes.count", "1.2.3");
        assertEquals(new AlgorithmVersion(1, 2, 3), ref.version());
        assertEquals("primes.count@1.2.3", ref.toString());
    }

    @Test
    void rejectsBadInput() {
        assertThrows(NullPointerException.class, () -> new AlgorithmRef(null, null));
        assertThrows(IllegalArgumentException.class, () -> AlgorithmRef.of("Primes"));
        assertThrows(IllegalArgumentException.class, () -> AlgorithmRef.of("primes.count", "1"));
    }

    @Test
    void equalityUsesIdAndVersion() {
        assertEquals(AlgorithmRef.of("sort.merge", "1.0.0"), AlgorithmRef.of("sort.merge", "1.0.0"));
    }
}
