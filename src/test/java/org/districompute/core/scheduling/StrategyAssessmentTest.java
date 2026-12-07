package org.districompute.core.scheduling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.districompute.core.execution.ExecutionMode;
import org.junit.jupiter.api.Test;

class StrategyAssessmentTest {

    @Test
    void withVerdictKeepsEverythingElse() {
        StrategyAssessment a = new StrategyAssessment(ExecutionMode.MULTITHREADED_CPU,
                StrategyAssessment.Verdict.SUITABLE, 4, 1.5, List.of("fast"));
        StrategyAssessment b = a.withVerdict(StrategyAssessment.Verdict.RECOMMENDED);
        assertEquals(StrategyAssessment.Verdict.RECOMMENDED, b.verdict());
        assertEquals(a.mode(), b.mode());
        assertEquals(a.threads(), b.threads());
        assertEquals(a.estimatedSeconds(), b.estimatedSeconds());
        assertEquals(a.reasons(), b.reasons());
    }

    @Test
    void reasonsAreCopied() {
        List<String> reasons = new ArrayList<>(List.of("r"));
        StrategyAssessment a = new StrategyAssessment(ExecutionMode.SEQUENTIAL_CPU,
                StrategyAssessment.Verdict.SUITABLE, null, null, reasons);
        reasons.add("later");
        assertEquals(List.of("r"), a.reasons());
    }

    @Test
    void requiresModeVerdictAndReasons() {
        assertThrows(NullPointerException.class,
                () -> new StrategyAssessment(null, StrategyAssessment.Verdict.SUITABLE, null, null, List.of()));
        assertThrows(NullPointerException.class,
                () -> new StrategyAssessment(ExecutionMode.GPU, null, null, null, List.of()));
        assertThrows(NullPointerException.class, () -> new StrategyAssessment(ExecutionMode.GPU,
                StrategyAssessment.Verdict.UNSUPPORTED, null, null, null));
    }
}
