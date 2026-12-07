package org.districompute.distributed.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.districompute.core.execution.ExecutionMode;
import org.districompute.core.scheduling.StrategyAssessment;
import org.junit.jupiter.api.Test;

class StrategyOverrideTest {

    @Test
    void copiesTheReasons() {
        List<String> reasons = new ArrayList<>(List.of("small input"));
        StrategyOverride o = new StrategyOverride(Instant.EPOCH, ExecutionMode.values()[0],
                ExecutionMode.values()[0], StrategyAssessment.Verdict.values()[0], reasons, "user choice");
        reasons.add("later");
        assertEquals(List.of("small input"), o.chosenReasons());
        assertThrows(UnsupportedOperationException.class, () -> o.chosenReasons().add("x"));
        assertEquals("user choice", o.reason());
    }

    @Test
    void rejectsNullReasons() {
        assertThrows(NullPointerException.class, () -> new StrategyOverride(Instant.EPOCH, null, null, null,
                null, "r"));
    }
}
