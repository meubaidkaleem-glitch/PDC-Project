package org.districompute.app.faultlab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class FaultScenarioTest {

    @ParameterizedTest
    @EnumSource(FaultScenario.class)
    void everyScenarioIsFullyDescribed(FaultScenario scenario) {
        assertFalse(scenario.title().isBlank());
        assertFalse(scenario.fault().isBlank());
        assertFalse(scenario.expectedDetection().isBlank());
        assertFalse(scenario.expectedRecovery().isBlank());
        assertTrue(scenario.attemptTimeout().isPositive());
        assertTrue(scenario.maxAttempts() >= 1);
        assertNotNull(scenario.profile(7));
    }

    @Test
    void titlesAreUnique() {
        Set<String> titles = new HashSet<>();
        for (FaultScenario scenario : FaultScenario.values()) {
            assertTrue(titles.add(scenario.title()), scenario.title());
        }
    }

    @Test
    void labLimitsMatchTheScenarios() {
        assertEquals(Duration.ofSeconds(2), FaultScenario.HANGING_ATTEMPTS.attemptTimeout());
        assertEquals(6, FaultScenario.KERNEL_FAILURES.maxAttempts());
        assertEquals(Duration.ofSeconds(60), FaultScenario.SLOW_WORKER.attemptTimeout());
    }

    @Test
    void profilesUseTheGivenSeed() {
        assertEquals(FaultScenario.SLOW_NETWORK.profile(11), FaultScenario.SLOW_NETWORK.profile(11));
    }
}
