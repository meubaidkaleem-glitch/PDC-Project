package org.districompute.core.execution;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ExecutionContextTest {

    @Test
    void unmanagedNeverCancelsAndIgnoresProgress() {
        ExecutionContext context = ExecutionContext.unmanaged();
        assertSame(CancellationToken.NONE, context.cancellation());
        assertSame(ProgressReporter.NONE, context.progress());
        assertFalse(context.cancellation().isCancelled());
        assertSame(context, ExecutionContext.unmanaged());
    }

    @Test
    void ofKeepsTheGivenParts() {
        CancellationToken token = CancellationToken.NONE;
        ProgressReporter reporter = ProgressReporter.NONE;
        ExecutionContext context = ExecutionContext.of(token, reporter);
        assertSame(token, context.cancellation());
        assertSame(reporter, context.progress());
    }

    @Test
    void ofRejectsNulls() {
        assertThrows(NullPointerException.class, () -> ExecutionContext.of(null, ProgressReporter.NONE));
        assertThrows(NullPointerException.class, () -> ExecutionContext.of(CancellationToken.NONE, null));
    }
}
