package org.districompute.core.algorithm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class AlgorithmVersionTest {

    @Test
    void parseTrimsWhitespace() {
        assertEquals(new AlgorithmVersion(2, 0, 1), AlgorithmVersion.parse("  2.0.1 "));
    }

    @Test
    void rejectsNullAndNegativeParts() {
        assertThrows(IllegalArgumentException.class, () -> AlgorithmVersion.parse(null));
        assertThrows(IllegalArgumentException.class, () -> new AlgorithmVersion(-1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new AlgorithmVersion(0, 0, -1));
    }

    @Test
    void rejectsPartsThatWouldOverflow() {
        assertThrows(IllegalArgumentException.class, () -> AlgorithmVersion.parse("1234567890.0.0"));
    }

    @Test
    void patchBreaksTies() {
        assertTrue(AlgorithmVersion.parse("1.0.2").compareTo(AlgorithmVersion.parse("1.0.1")) > 0);
        assertEquals(0, AlgorithmVersion.parse("1.0.1").compareTo(new AlgorithmVersion(1, 0, 1)));
    }

    @Test
    void sortsAscending() {
        List<AlgorithmVersion> versions = new ArrayList<>(List.of(
                AlgorithmVersion.parse("1.2.0"), AlgorithmVersion.parse("0.9.9"), AlgorithmVersion.parse("1.10.0")));
        Collections.sort(versions);
        assertEquals("[0.9.9, 1.2.0, 1.10.0]", versions.toString());
    }

    @Test
    void patchDoesNotAffectCompatibility() {
        assertTrue(AlgorithmVersion.parse("1.2.0").satisfies(AlgorithmVersion.parse("1.2.7")));
    }
}
