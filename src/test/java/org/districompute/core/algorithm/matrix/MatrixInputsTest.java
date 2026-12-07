package org.districompute.core.algorithm.matrix;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.districompute.core.algorithm.Parameters;
import org.districompute.core.execution.CancellationToken;
import org.districompute.core.validation.ParameterValidator;
import org.districompute.core.validation.Violation;
import org.junit.jupiter.api.Test;

class MatrixInputsTest {

    private static Parameters params(Map<String, ?> raw) {
        return ParameterValidator.validate(MatrixInputs.sourceParameters(), raw);
    }

    @Test
    void generatedIsTheDefault() {
        Parameters p = params(Map.of());
        assertFalse(MatrixInputs.isInline(p));
        assertTrue(MatrixInputs.validate(p, 2, 2, 2, 2).isEmpty());
        MatrixPair pair = MatrixInputs.prepare(p, 2, 3, 3, 4, CancellationToken.NONE);
        assertEquals(3, pair.a().cols());
        assertEquals(4, pair.b().cols());
    }

    @Test
    void inlineOperandsAreUsedAsGiven() {
        Parameters p = params(Map.of("input", "INLINE", "matrixA", List.of(1.0, 2.0), "matrixB", List.of(3.0, 4.0)));
        assertTrue(MatrixInputs.validate(p, 1, 2, 2, 1).isEmpty());
        MatrixPair pair = MatrixInputs.prepare(p, 1, 2, 2, 1, CancellationToken.NONE);
        assertArrayEquals(new double[] {1, 2}, pair.a().data());
        assertArrayEquals(new double[] {3, 4}, pair.b().data());
    }

    @Test
    void inlineOperandsMustBePresentAndMatchTheShape() {
        Parameters missing = params(Map.of("input", "INLINE", "matrixA", List.of(1.0)));
        List<Violation> violations = MatrixInputs.validate(missing, 1, 2, 1, 1);
        assertEquals(List.of(Violation.Codes.DIMENSION_MISMATCH, Violation.Codes.REQUIRED),
                violations.stream().map(Violation::code).toList());
    }

    @Test
    void inlineArraysAreRejectedForGeneratedInput() {
        Parameters p = params(Map.of("matrixA", List.of(1.0)));
        assertEquals(Violation.Codes.INCONSISTENT, MatrixInputs.validate(p, 1, 1, 1, 1).get(0).code());
    }

    @Test
    void requireFitsFlagsHugeMatrices() {
        List<Violation> violations = new ArrayList<>();
        MatrixInputs.requireFits(violations, "matrixA", 10, "2x5");
        assertTrue(violations.isEmpty());
        MatrixInputs.requireFits(violations, "matrixA", Long.MAX_VALUE, "huge");
        assertEquals("parameters.matrixA", violations.get(0).field());
        assertEquals(Violation.Codes.TOO_LARGE, violations.get(0).code());
    }

    @Test
    void generationIsSeeded() {
        Parameters a = params(Map.of("seed", 5));
        Parameters b = params(Map.of("seed", 5, "distribution", "UNIFORM"));
        assertTrue(MatrixInputs.prepare(a, 3, 3, 3, 3, CancellationToken.NONE).a()
                .equalsExactly(MatrixInputs.prepare(b, 3, 3, 3, 3, CancellationToken.NONE).a()));
    }
}
