package org.districompute.core.algorithm.matrix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.districompute.core.execution.CancellationToken;
import org.districompute.core.execution.ProgressReporter;
import org.districompute.core.validation.VerificationKind;
import org.districompute.core.validation.VerificationReport;
import org.junit.jupiter.api.Test;

class FreivaldsVerifierTest {

    private static final Matrix A = ValueDistribution.UNIFORM.generate(30, 20, 1, 1, CancellationToken.NONE);
    private static final Matrix B = ValueDistribution.UNIFORM.generate(20, 25, 1, 2, CancellationToken.NONE);
    private static final Matrix C = MatrixOps.multiply(A, B, 8, CancellationToken.NONE, ProgressReporter.NONE);

    @Test
    void acceptsACorrectProduct() {
        VerificationReport report = FreivaldsVerifier.verify(A, B, C, 10, 7, CancellationToken.NONE);
        assertTrue(report.passed(), report.message());
        assertEquals(VerificationKind.PROBABILISTIC, report.kind());
        assertEquals(Math.pow(0.5, 10), report.details().get("missProbabilityBound"));
    }

    @Test
    void acceptsAProductComputedWithADifferentBlockSize() {
        Matrix other = MatrixOps.multiply(A, B, 1, CancellationToken.NONE, ProgressReporter.NONE);
        assertTrue(FreivaldsVerifier.verify(A, B, other, 10, 7, CancellationToken.NONE).passed());
    }

    @Test
    void rejectsACorruptedElement() {
        double[] corrupted = C.data().clone();
        corrupted[57] += 1e-3;
        VerificationReport report = FreivaldsVerifier.verify(A, B, new Matrix(C.rows(), C.cols(), corrupted), 10, 7,
                CancellationToken.NONE);
        assertFalse(report.passed());
        assertEquals(2L, report.details().get("failedRow"));
    }

    @Test
    void rejectsTheWrongShape() {
        VerificationReport report = FreivaldsVerifier.verify(A, B, Matrix.zeros(25, 30), 3, 1,
                CancellationToken.NONE);
        assertFalse(report.passed());
        assertEquals("30x25", report.details().get("expectedShape"));
    }

    @Test
    void rejectsNonFiniteResults() {
        double[] data = C.data().clone();
        data[0] = Double.NaN;
        assertFalse(FreivaldsVerifier.verify(A, B, new Matrix(C.rows(), C.cols(), data), 5, 1,
                CancellationToken.NONE).passed());
    }
}
