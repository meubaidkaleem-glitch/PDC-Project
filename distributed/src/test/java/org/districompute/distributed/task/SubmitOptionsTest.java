package org.districompute.distributed.task;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import org.districompute.distributed.scheduler.PolicyName;
import org.junit.jupiter.api.Test;

class SubmitOptionsTest {

    @Test
    void defaultsLeaveEverythingUnset() {
        SubmitOptions d = SubmitOptions.DEFAULTS;
        assertNull(d.policy());
        assertNull(d.partitionsPerSlot());
        assertNull(d.attemptTimeout());
        assertNull(d.maxAttempts());
        assertNull(d.maxWorkers());
        assertNull(d.overrideReason());
    }

    @Test
    void withersChangeOneFieldEach() {
        SubmitOptions o = SubmitOptions.DEFAULTS.withPolicy(PolicyName.DYNAMIC).withPartitionsPerSlot(4)
                .withAttemptTimeout(Duration.ofSeconds(30)).withMaxAttempts(3).withMaxWorkers(2)
                .withOverrideReason("why");
        assertEquals(new SubmitOptions(PolicyName.DYNAMIC, 4, Duration.ofSeconds(30), 3, 2, "why"), o);
    }

    @Test
    void rejectsPartitionsPerSlotOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> SubmitOptions.DEFAULTS.withPartitionsPerSlot(0));
        assertThrows(IllegalArgumentException.class, () -> SubmitOptions.DEFAULTS.withPartitionsPerSlot(65));
        assertEquals(64, SubmitOptions.DEFAULTS.withPartitionsPerSlot(64).partitionsPerSlot());
    }

    @Test
    void rejectsNonPositiveTimeouts() {
        assertThrows(IllegalArgumentException.class, () -> SubmitOptions.DEFAULTS.withAttemptTimeout(Duration.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> SubmitOptions.DEFAULTS.withAttemptTimeout(Duration.ofSeconds(-1)));
    }

    @Test
    void rejectsMaxAttemptsOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> SubmitOptions.DEFAULTS.withMaxAttempts(0));
        assertThrows(IllegalArgumentException.class, () -> SubmitOptions.DEFAULTS.withMaxAttempts(21));
        assertEquals(20, SubmitOptions.DEFAULTS.withMaxAttempts(20).maxAttempts());
    }

    @Test
    void rejectsZeroWorkers() {
        assertThrows(IllegalArgumentException.class, () -> SubmitOptions.DEFAULTS.withMaxWorkers(0));
    }

    @Test
    void limitsOverrideReasonLength() {
        assertEquals(500, SubmitOptions.DEFAULTS.withOverrideReason("x".repeat(500)).overrideReason().length());
        assertThrows(IllegalArgumentException.class,
                () -> SubmitOptions.DEFAULTS.withOverrideReason("x".repeat(501)));
    }
}
