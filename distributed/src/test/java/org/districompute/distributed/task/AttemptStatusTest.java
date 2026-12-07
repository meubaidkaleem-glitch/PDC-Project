package org.districompute.distributed.task;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class AttemptStatusTest {

    private static final EnumSet<AttemptStatus> ACTIVE = EnumSet.of(AttemptStatus.DISPATCHING,
            AttemptStatus.DISPATCHED, AttemptStatus.ACCEPTED, AttemptStatus.RUNNING);

    @ParameterizedTest
    @EnumSource(AttemptStatus.class)
    void onlyStatesAfterRunningAreTerminal(AttemptStatus status) {
        assertTrue(status.isTerminal() != ACTIVE.contains(status));
    }

    @Test
    void runningIsTheLastActiveState() {
        assertFalse(AttemptStatus.RUNNING.isTerminal());
        assertTrue(AttemptStatus.SUCCEEDED.isTerminal());
        assertTrue(AttemptStatus.SUPERSEDED.isTerminal());
    }
}
