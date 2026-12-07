package org.districompute.core.algorithm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class AlgorithmDescriptorTest {

    private static final AlgorithmId ID = AlgorithmId.of("test.algo");
    private static final AlgorithmVersion V1 = AlgorithmVersion.parse("1.0.0");
    private static final ParameterSpec N = ParameterSpec.integer("n", "size").build();
    private static final ParameterSpec X = ParameterSpec.decimal("x", "value").build();

    private static AlgorithmDescriptor descriptor(List<ParameterSpec> parameters) {
        return new AlgorithmDescriptor(ID, V1, "Test", "A test algorithm", AlgorithmCategory.NUMERICAL,
                parameters, "number", "recompute", null);
    }

    @Test
    void refCombinesIdAndVersion() {
        assertEquals(new AlgorithmRef(ID, V1), descriptor(List.of(N)).ref());
    }

    @Test
    void limitationsDefaultToEmptyAndComplexityToNull() {
        AlgorithmDescriptor d = descriptor(List.of(N));
        assertTrue(d.limitations().isEmpty());
        assertNull(d.complexity());
    }

    @Test
    void rejectsDuplicateParameters() {
        assertThrows(IllegalArgumentException.class, () -> descriptor(List.of(N, N)));
    }

    @Test
    void rejectsBlankText() {
        assertThrows(IllegalArgumentException.class, () -> new AlgorithmDescriptor(ID, V1, " ", "d",
                AlgorithmCategory.NUMERICAL, List.of(), "r", "v", null));
        assertThrows(IllegalArgumentException.class, () -> new AlgorithmDescriptor(ID, V1, "n", "d",
                AlgorithmCategory.NUMERICAL, List.of(), "", "v", null));
    }

    @Test
    void complexitySizeParametersMustBeIntegerParameters() {
        AlgorithmDescriptor d = descriptor(List.of(N, X));
        Complexity onN = Complexity.of("n", "n", ComplexityClass.LINEAR, ComplexityClass.CONSTANT, null,
                10L, 100L, 1000L);
        assertEquals(onN, d.withComplexity(onN).complexity());
        Complexity onX = Complexity.of("x", "x", ComplexityClass.LINEAR, ComplexityClass.CONSTANT, null,
                10L, 100L, 1000L);
        assertThrows(IllegalArgumentException.class, () -> d.withComplexity(onX));
        Complexity onMissing = Complexity.of("m", "m", ComplexityClass.LINEAR, ComplexityClass.CONSTANT, null,
                10L, 100L, 1000L);
        assertThrows(IllegalArgumentException.class, () -> d.withComplexity(onMissing));
    }
}
