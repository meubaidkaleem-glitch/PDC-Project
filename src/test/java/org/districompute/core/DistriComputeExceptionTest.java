package org.districompute.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.districompute.core.task.TaskStatus;
import org.junit.jupiter.api.Test;

class DistriComputeExceptionTest {

    @Test
    void keepsCodeMessageAndCause() {
        IllegalStateException cause = new IllegalStateException("boom");
        DistriComputeException e = new DistriComputeException(ErrorCode.EXECUTION_FAILED, "failed", cause);
        assertEquals(ErrorCode.EXECUTION_FAILED, e.code());
        assertEquals("failed", e.getMessage());
        assertSame(cause, e.getCause());
        assertTrue(e.violations().isEmpty());
        assertTrue(e.partitionIndex().isEmpty());
    }

    @Test
    void requiresACode() {
        assertThrows(NullPointerException.class, () -> new DistriComputeException(null, "message"));
    }

    @Test
    void forPartitionRecordsThePartitionIndex() {
        DistriComputeException e = DistriComputeException.forPartition(ErrorCode.PARTITION_FAILED, 7, "p7", null);
        assertEquals(Optional.of(7), e.partitionIndex());
        assertEquals(ErrorCode.PARTITION_FAILED, e.code());
    }

    @Test
    void convertsToErrorInfo() {
        DistriComputeException e = DistriComputeException.forPartition(ErrorCode.TIMEOUT, 3, "too slow", null);
        ErrorInfo info = e.toErrorInfo(TaskStatus.FAILED);
        assertEquals(ErrorCode.TIMEOUT, info.code());
        assertEquals("too slow", info.message());
        assertTrue(info.retryable());
        assertEquals(TaskStatus.FAILED, info.status());
        assertEquals(3, info.partitionIndex());
        assertTrue(info.violations().isEmpty());
    }

    @Test
    void findInWalksTheCauseChain() {
        DistriComputeException inner = new DistriComputeException(ErrorCode.CANCELLED, "stop");
        RuntimeException outer = new RuntimeException(new RuntimeException(inner));
        assertSame(inner, DistriComputeException.findIn(outer).orElseThrow());
    }

    @Test
    void findInReturnsEmptyWithoutAMatch() {
        assertFalse(DistriComputeException.findIn(new RuntimeException("plain")).isPresent());
        assertFalse(DistriComputeException.findIn(null).isPresent());
    }

    @Test
    void findInStopsOnCyclicCauses() {
        RuntimeException a = new RuntimeException("a");
        RuntimeException b = new RuntimeException("b", a);
        a.initCause(b);
        assertFalse(DistriComputeException.findIn(a).isPresent());
    }
}
