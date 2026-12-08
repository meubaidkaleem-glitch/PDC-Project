package org.districompute.core.algorithm.simulation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.districompute.core.algorithm.AlgorithmCategory;
import org.districompute.core.algorithm.matrix.Matrix;
import org.districompute.core.execution.CancellationSource;
import org.districompute.core.execution.EngineConfig;
import org.districompute.core.execution.ExecutionContext;
import org.districompute.core.execution.ExecutionMode;
import org.districompute.core.execution.LocalExecutionEngine;
import org.districompute.core.execution.ProgressReporter;
import org.districompute.core.partition.BlockBounds;
import org.districompute.core.partition.PartitioningOptions;
import org.districompute.core.registry.AlgorithmRegistry;
import org.districompute.core.result.TaskResult;
import org.districompute.core.task.TaskSpec;
import org.districompute.core.task.TaskStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The simulations give bitwise identical results sequentially and in every partitioning, their work units survive
 * the wire format, and verification catches a wrong cell or body.
 */
class SimulationAlgorithmsTest {

    private LocalExecutionEngine engine;

    @BeforeEach
    void start() {
        engine = new LocalExecutionEngine(AlgorithmRegistry.loadDefault(), EngineConfig.defaults());
    }

    @AfterEach
    void stop() {
        engine.close();
    }

    private TaskResult run(TaskSpec.Builder spec) {
        TaskResult result = engine.execute(spec.build()).taskResult();
        assertEquals(TaskStatus.COMPLETED, result.status(), String.valueOf(result.error()));
        assertTrue(result.verification().passed(), result.verification().message());
        return result;
    }

    @Test
    void heatDiffusionIsTheSameSequentiallyAndInEveryPartitioning() {
        String sequential = run(TaskSpec.builder(HeatDiffusionAlgorithm.ID).parameter("size", 97)
                .parameter("steps", 23)).result().digest();
        for (PartitioningOptions options : List.of(PartitioningOptions.defaults(),
                new PartitioningOptions(7, null, null, null), new PartitioningOptions(null, null, 13, 29),
                new PartitioningOptions(null, null, 1, 97))) {
            TaskResult threaded = run(TaskSpec.builder(HeatDiffusionAlgorithm.ID).parameter("size", 97)
                    .parameter("steps", 23).mode(ExecutionMode.MULTITHREADED_CPU).maxThreads(4)
                    .partitioning(options));
            assertEquals(sequential, threaded.result().digest(), "partitioned as " + options);
        }
    }

    @Test
    void theHaloKernelReproducesTheWholePlateForAnyBlock() {
        HeatProblem problem = new HeatProblem(40, 9, 0.21);
        double[] whole = problem.evolve(0, 40, 0, 40, new CancellationSource(), null);
        double[] block = problem.evolve(5, 17, 30, 40, new CancellationSource(), null);
        for (int i = 0; i < 12; i++) {
            for (int j = 0; j < 10; j++) {
                assertEquals(Double.doubleToRawLongBits(whole[(5 + i) * 40 + 30 + j]),
                        Double.doubleToRawLongBits(block[i * 10 + j]));
            }
        }
        assertEquals(0.0, whole[0]);
        assertTrue(whole[20 * 40 + 20] > 0 && whole[20 * 40 + 20] < HeatProblem.MAX_TEMPERATURE, "heat spread");
    }

    @Test
    void heatVerificationCatchesAWrongCellAndAViolatedMaximumPrinciple() {
        HeatDiffusionAlgorithm algorithm = new HeatDiffusionAlgorithm();
        HeatProblem problem = new HeatProblem(33, 5, 0.25);
        ExecutionContext context = ExecutionContext.of(new CancellationSource(), ProgressReporter.NONE);
        Matrix field = algorithm.computeSequential(problem, context);
        assertTrue(algorithm.verify(problem, field, context).passed());
        field.data()[16 * 33 + 16] += 1e-9;
        assertFalse(algorithm.verify(problem, field, context).passed(), "the centre cell is always sampled");
        field.data()[16 * 33 + 16] = 101;
        assertFalse(algorithm.verify(problem, field, context).passed());
    }

    @Test
    void nBodyIsTheSameSequentiallyOnThreadsAndAcrossTheWire() {
        String sequential = run(TaskSpec.builder(NBodyAlgorithm.ID).parameter("bodies", 700)).result().digest();
        String threaded = run(TaskSpec.builder(NBodyAlgorithm.ID).parameter("bodies", 700)
                .mode(ExecutionMode.MULTITHREADED_CPU).maxThreads(3)
                .partitioning(new PartitioningOptions(null, 97L, null, null))).result().digest();
        assertEquals(sequential, threaded);

        NBodySystem system = new NBodySystem(300, 11, 0.01, 0.05);
        NBodyWork work = NBodyWork.CODEC.decode(NBodyWork.CODEC.encode(new NBodyWork(system, 120, 180)));
        assertArrayEquals(system.advance(120, 180, new CancellationSource()),
                work.system().advance(work.from(), work.to(), new CancellationSource()));
    }

    @Test
    void heatWorkSurvivesTheWire() {
        HeatWork work = new HeatWork(new HeatProblem(64, 12, 0.2), new BlockBounds(8, 24, 0, 64));
        HeatWork decoded = HeatWork.CODEC.decode(HeatWork.CODEC.encode(work));
        assertEquals(work, decoded);
    }

    @Test
    void nBodyVerificationCatchesAWrongBody() {
        NBodyAlgorithm algorithm = new NBodyAlgorithm();
        NBodySystem system = new NBodySystem(50, 3, 0.01, 0.05);
        ExecutionContext context = ExecutionContext.of(new CancellationSource(), ProgressReporter.NONE);
        Matrix state = algorithm.computeSequential(system, context);
        assertTrue(algorithm.verify(system, state, context).passed());
        state.data()[7 * NBodySystem.STATE + 4] *= 1.0000001;
        assertFalse(algorithm.verify(system, state, context).passed(), "all 50 bodies are recomputed");
    }

    @Test
    void bothAreSimulationsWithADeclaredComplexity() {
        AlgorithmRegistry registry = AlgorithmRegistry.loadDefault();
        for (String id : List.of(HeatDiffusionAlgorithm.ID, NBodyAlgorithm.ID)) {
            var info = registry.catalog().stream().filter(i -> i.descriptor().id().value().equals(id)).findFirst()
                    .orElseThrow();
            assertEquals(AlgorithmCategory.SIMULATION, info.descriptor().category());
            assertTrue(info.capabilities().distributable());
            assertTrue(info.descriptor().complexity() != null);
        }
    }
}
