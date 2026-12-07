package org.districompute.app.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumSet;
import java.util.Set;
import org.districompute.app.persistence.Enums.ExperimentStatus;
import org.districompute.app.persistence.Enums.RunStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class EnumsTest {

    private static final Set<String> TERMINAL = Set.of("COMPLETED", "FAILED", "CANCELLED");

    @ParameterizedTest
    @EnumSource(ExperimentStatus.class)
    void experimentStatusTerminalStates(ExperimentStatus status) {
        assertEquals(TERMINAL.contains(status.name()), status.isTerminal());
    }

    @ParameterizedTest
    @EnumSource(RunStatus.class)
    void runStatusTerminalStates(RunStatus status) {
        assertEquals(TERMINAL.contains(status.name()), status.isTerminal());
    }

    @Test
    void runsHaveAPendingStateExperimentsDoNot() {
        assertEquals(RunStatus.PENDING, RunStatus.valueOf("PENDING"));
        assertEquals(EnumSet.of(ExperimentStatus.QUEUED, ExperimentStatus.RUNNING),
                EnumSet.complementOf(EnumSet.of(ExperimentStatus.COMPLETED, ExperimentStatus.FAILED,
                        ExperimentStatus.CANCELLED)));
    }

    @Test
    void storedNamesStayStable() {
        assertEquals("VERIFICATION_FAILED", Enums.ValidationStatus.VERIFICATION_FAILED.name());
        assertEquals(Enums.Role.ADMIN, Enums.Role.valueOf("ADMIN"));
        assertEquals(Enums.StorageFormat.PNG, Enums.StorageFormat.valueOf("PNG"));
    }
}
