package org.districompute.core.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class VerificationReportTest {

    @Test
    void passedAndFailedSetTheFlag() {
        assertTrue(VerificationReport.passed("m", VerificationKind.STRUCTURAL, "ok", Map.of()).passed());
        assertFalse(VerificationReport.failed("m", VerificationKind.STRUCTURAL, "bad", Map.of()).passed());
    }

    @Test
    void normalisesDetailValues() {
        VerificationReport report = VerificationReport.passed(
                "freivalds", VerificationKind.PROBABILISTIC, "ok", Map.of("rounds", 5, "error", 0.5f));
        assertEquals(5L, report.details().get("rounds"));
        assertEquals(0.5d, report.details().get("error"));
    }

    @Test
    void nullDetailsBecomeEmpty() {
        assertTrue(new VerificationReport("m", VerificationKind.STATISTICAL, true, "ok", null).details().isEmpty());
    }

    @Test
    void requiresMethodKindAndMessage() {
        assertThrows(NullPointerException.class,
                () -> new VerificationReport(null, VerificationKind.STATISTICAL, true, "ok", Map.of()));
        assertThrows(NullPointerException.class, () -> new VerificationReport("m", null, true, "ok", Map.of()));
        assertThrows(NullPointerException.class,
                () -> new VerificationReport("m", VerificationKind.STATISTICAL, true, null, Map.of()));
    }
}
