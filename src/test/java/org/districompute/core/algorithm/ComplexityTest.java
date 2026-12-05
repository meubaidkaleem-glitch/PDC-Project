package org.districompute.core.algorithm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.districompute.core.execution.EngineConfig;
import org.districompute.core.execution.ExecutionMode;
import org.districompute.core.execution.ExecutionOutcome;
import org.districompute.core.execution.LocalExecutionEngine;
import org.districompute.core.registry.AlgorithmInfo;
import org.districompute.core.registry.AlgorithmRegistry;
import org.districompute.core.serialization.ContractJson;
import org.districompute.core.task.TaskSpec;
import org.districompute.core.task.TaskStatus;
import org.junit.jupiter.api.Test;

/** Declared complexities: validation, growth functions, and the declarations of the built-in algorithms. */
class ComplexityTest {

    private static final List<ParameterSpec> PARAMETERS = List.of(
            ParameterSpec.integer("size", "Size").build(),
            ParameterSpec.decimal("tolerance", "Tolerance").build());

    @Test
    void everyBuiltInAlgorithmDeclaresItsComplexity() {
        for (AlgorithmInfo info : AlgorithmRegistry.loadDefault().catalog()) {
            assertNotNull(info.descriptor().complexity(), () -> info.descriptor().id() + " declares no complexity");
        }
    }

    @Test
    void suggestedSizesAreAllowedByTheSizeParameters() {
        for (AlgorithmInfo info : AlgorithmRegistry.loadDefault().catalog()) {
            AlgorithmDescriptor descriptor = info.descriptor();
            Complexity complexity = descriptor.complexity();
            for (String name : complexity.sizeParameters()) {
                ParameterSpec spec = descriptor.parameters().stream().filter(p -> p.name().equals(name))
                        .findFirst().orElseThrow();
                for (long n : complexity.suggestedSizes()) {
                    assertTrue(spec.minimum() == null || n >= spec.minimum().longValue(),
                            () -> descriptor.id() + ": " + n + " is below the minimum of " + name);
                    assertTrue(spec.maximum() == null || n <= spec.maximum().longValue(),
                            () -> descriptor.id() + ": " + n + " is above the maximum of " + name);
                }
            }
        }
    }

    @Test
    void everyAlgorithmCompletesAtItsSmallestSuggestedSize() {
        try (LocalExecutionEngine engine = new LocalExecutionEngine(AlgorithmRegistry.loadDefault(),
                EngineConfig.defaults())) {
            for (AlgorithmInfo info : engine.registry().catalog()) {
                Complexity complexity = info.descriptor().complexity();
                long n = complexity.suggestedSizes().get(0);
                TaskSpec.Builder builder = TaskSpec.builder(info.descriptor().id().value())
                        .mode(ExecutionMode.SEQUENTIAL_CPU);
                for (String name : complexity.sizeParameters()) {
                    builder.parameter(name, n);
                }
                ExecutionOutcome outcome = engine.execute(builder.build());
                assertEquals(TaskStatus.COMPLETED, outcome.status(),
                        () -> info.descriptor().id() + " at n = " + n + ": " + outcome.taskResult().error());
                assertTrue(outcome.taskResult().verification().passed());
            }
        }
    }

    @Test
    void growthFunctionsArePositiveAndOrderedFromSlowestToFastest() {
        for (double n : new double[] {1, 2, 1_000, 1_000_000}) {
            double previous = 0;
            for (ComplexityClass c : ComplexityClass.values()) {
                double value = c.growth(n);
                assertTrue(value > 0, c + " at " + n);
                if (n >= 1_000) {
                    assertTrue(value >= previous, c + " grows slower than the class before it at " + n);
                }
                previous = value;
            }
        }
        assertEquals("O(n log n)", ComplexityClass.N_LOG_N.notation());
        assertEquals(1_000_000.0, ComplexityClass.QUADRATIC.growth(1_000), 0.0);
    }

    @Test
    void complexityIsPartOfTheCatalogJson() {
        AlgorithmInfo info = AlgorithmRegistry.loadDefault().catalog().stream()
                .filter(i -> i.descriptor().id().value().equals("sort.merge")).findFirst().orElseThrow();
        String json = ContractJson.toJson(info);
        assertTrue(json.contains("\"complexity\":{\"sizeDescription\":\"number of elements\","
                + "\"sizeParameters\":[\"size\"],\"time\":\"N_LOG_N\",\"space\":\"LINEAR\""), json);
        assertEquals(info, ContractJson.fromJson(json, AlgorithmInfo.class));
    }

    @Test
    void rejectsInvalidDeclarations() {
        assertThrows(IllegalArgumentException.class, () -> Complexity.of(" ", "size",
                ComplexityClass.LINEAR, ComplexityClass.CONSTANT, "", 1L, 2L, 3L));
        assertThrows(IllegalArgumentException.class, () -> Complexity.of("n", "size",
                ComplexityClass.LINEAR, ComplexityClass.CONSTANT, "", 1L, 2L));
        assertThrows(IllegalArgumentException.class, () -> Complexity.of("n", "size",
                ComplexityClass.LINEAR, ComplexityClass.CONSTANT, "", 1L, 3L, 3L));
        assertThrows(IllegalArgumentException.class, () -> Complexity.of("n", "size",
                ComplexityClass.LINEAR, ComplexityClass.CONSTANT, "", 0L, 1L, 2L));
        assertThrows(IllegalArgumentException.class, () -> new Complexity("n", List.of(),
                ComplexityClass.LINEAR, ComplexityClass.CONSTANT, "", List.of(1L, 2L, 3L)));
    }

    @Test
    void sizeParametersMustBeIntegerParametersOfTheAlgorithm() {
        AlgorithmDescriptor plain = descriptor(null);
        Complexity onSize = Complexity.of("n", "size", ComplexityClass.LINEAR, ComplexityClass.CONSTANT, null,
                10L, 20L, 40L);
        assertEquals("", onSize.note());
        assertEquals(onSize, plain.withComplexity(onSize).complexity());
        assertThrows(IllegalArgumentException.class, () -> plain.withComplexity(Complexity.of("n", "missing",
                ComplexityClass.LINEAR, ComplexityClass.CONSTANT, "", 10L, 20L, 40L)));
        assertThrows(IllegalArgumentException.class, () -> plain.withComplexity(Complexity.of("n", "tolerance",
                ComplexityClass.LINEAR, ComplexityClass.CONSTANT, "", 10L, 20L, 40L)));
    }

    private static AlgorithmDescriptor descriptor(Complexity complexity) {
        return new AlgorithmDescriptor(AlgorithmId.of("test.complexity"), AlgorithmVersion.parse("1.0.0"), "Test",
                "Test algorithm", AlgorithmCategory.DATA_PROCESSING, PARAMETERS, "count", "none",
                List.of(), complexity);
    }
}
