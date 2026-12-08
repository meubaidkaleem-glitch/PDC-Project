package org.districompute.core.scheduling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.districompute.core.algorithm.AlgorithmRef;
import org.districompute.core.execution.ExecutionMode;
import org.junit.jupiter.api.Test;

class StrategyRecommendationTest {

    private static StrategyAssessment assessment(ExecutionMode mode, StrategyAssessment.Verdict verdict) {
        return new StrategyAssessment(mode, verdict, null, null, List.of());
    }

    @Test
    void findsTheAssessmentForAMode() {
        StrategyAssessment seq = assessment(ExecutionMode.SEQUENTIAL_CPU, StrategyAssessment.Verdict.SUITABLE);
        StrategyAssessment mt = assessment(ExecutionMode.MULTITHREADED_CPU, StrategyAssessment.Verdict.RECOMMENDED);
        StrategyRecommendation rec = new StrategyRecommendation(AlgorithmRef.of("sort.merge"),
                ExecutionMode.MULTITHREADED_CPU, List.of(seq, mt), false, List.of("no calibration"));
        assertEquals(mt, rec.assessment(ExecutionMode.MULTITHREADED_CPU).orElseThrow());
        assertTrue(rec.assessment(ExecutionMode.GPU).isEmpty());
    }

    @Test
    void listsAreImmutable() {
        StrategyRecommendation rec = new StrategyRecommendation(AlgorithmRef.of("sort.merge"), null,
                List.of(), true, List.of());
        assertThrows(UnsupportedOperationException.class, () -> rec.assumptions().add("x"));
    }

    @Test
    void requiresAnAlgorithm() {
        assertThrows(NullPointerException.class,
                () -> new StrategyRecommendation(null, null, List.of(), false, List.of()));
    }
}
