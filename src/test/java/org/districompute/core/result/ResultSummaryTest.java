package org.districompute.core.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ResultSummaryTest {

    private static final String DIGEST = "sha256:" + "a".repeat(64);

    @Test
    void acceptsAWellFormedDigestAndNormalisesValues() {
        ResultSummary summary = new ResultSummary("matrix", DIGEST, Map.of("rows", 3));
        assertEquals(3L, summary.values().get("rows"));
        assertEquals(DIGEST, summary.digest());
    }

    @Test
    void rejectsMalformedDigests() {
        assertThrows(IllegalArgumentException.class, () -> new ResultSummary("t", "a".repeat(64), Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new ResultSummary("t", "sha256:" + "A".repeat(64), Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new ResultSummary("t", "sha256:" + "a".repeat(63), Map.of()));
    }

    @Test
    void requiresTypeAndDigest() {
        assertThrows(NullPointerException.class, () -> new ResultSummary(null, DIGEST, Map.of()));
        assertThrows(NullPointerException.class, () -> new ResultSummary("t", null, Map.of()));
    }
}
