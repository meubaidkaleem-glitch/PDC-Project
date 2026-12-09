package org.districompute.program.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.districompute.core.execution.EngineConfig;
import org.districompute.core.execution.ExecutionMode;
import org.districompute.core.execution.LocalExecutionEngine;
import org.districompute.core.partition.PartitioningOptions;
import org.districompute.core.registry.AlgorithmRegistry;
import org.districompute.core.result.TaskResult;
import org.districompute.core.task.TaskSpec;
import org.districompute.core.task.TaskStatus;
import org.districompute.program.runner.ProgramCompiler;
import org.districompute.program.runner.RunnerTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Both algorithms through Core's engine, as the application runs them. */
class ProgramAlgorithmsTest {

    private static LocalExecutionEngine engine;

    @BeforeAll
    static void start() {
        System.setProperty(ProgramProvider.PROPERTY, "true");
        engine = new LocalExecutionEngine(AlgorithmRegistry.loadDefault(), EngineConfig.defaults());
    }

    @AfterAll
    static void stop() {
        engine.close();
        System.clearProperty(ProgramProvider.PROPERTY);
    }

    private static TaskResult run(TaskSpec.Builder spec) {
        TaskResult r = engine.execute(spec.build()).taskResult();
        assertEquals(TaskStatus.COMPLETED, r.status(), String.valueOf(r.error()));
        return r;
    }

    @Test
    void mainProgramsRunSeriallyAndInParallelWithTheSameOutput() {
        ProgramSpec spec = new ProgramSpec(ProgramStore.newId(), 1, ProgramCompiler.compile(RunnerTest.HELLO_ARGS)
                .bundle(), "MAIN", List.of(), List.of(List.of("one"), List.of("two")), "", 128, 60);
        ProgramStore.register(spec);
        TaskResult serial = run(TaskSpec.builder(ProgramMainAlgorithm.ID).parameter("spec", spec.id()));
        TaskResult parallel = run(TaskSpec.builder(ProgramMainAlgorithm.ID).parameter("spec", spec.id())
                .mode(ExecutionMode.MULTITHREADED_CPU).maxThreads(2));
        assertEquals(serial.result().digest(), parallel.result().digest(), "same output in both modes");
        assertTrue(String.valueOf(serial.result().values().get("outputPreview")).startsWith("args=[one]"));
        assertEquals(2, ((Number) parallel.result().values().get("runs")).intValue());
    }

    @Test
    void aFailingProgramFailsWithItsError() {
        ProgramSpec spec = new ProgramSpec(ProgramStore.newId(), 1, ProgramCompiler.compile(
                "public class Boom { public static void main(String[] a) { throw new IllegalStateException(\"bad\"); }"
                        + " }").bundle(), "MAIN", List.of(), List.of(), "", 128, 60);
        ProgramStore.register(spec);
        TaskResult r = engine.execute(TaskSpec.builder(ProgramMainAlgorithm.ID).parameter("spec", spec.id()).build())
                .taskResult();
        assertEquals(TaskStatus.FAILED, r.status());
        assertTrue(r.error().message().contains("IllegalStateException: bad"), r.error().message());
    }

    @Test
    void variantsAgreeSequentiallyOnThreadsAndInSlices() {
        ProgramSpec spec = new ProgramSpec(ProgramStore.newId(), 1, ProgramCompiler.compile(RunnerTest.PRIMES)
                .bundle(), "BENCHMARK", List.of(new ProgramSpec.VariantInfo("Trial division", "SEQUENTIAL"),
                new ProgramSpec.VariantInfo("Parallel trial division", "PARALLEL"),
                new ProgramSpec.VariantInfo("Map-reduce", "DISTRIBUTED")), List.of(), "", 256, 60);
        ProgramStore.register(spec);
        String sequential = run(TaskSpec.builder(ProgramVariantAlgorithm.ID).parameter("spec", spec.id())
                .parameter("variant", 0).parameter("size", 30000)).result().digest();
        String threads = run(TaskSpec.builder(ProgramVariantAlgorithm.ID).parameter("spec", spec.id())
                .parameter("variant", 1).parameter("size", 30000).parameter("threads", 3)
                .mode(ExecutionMode.MULTITHREADED_CPU).maxThreads(1)).result().digest();
        TaskResult sliced = run(TaskSpec.builder(ProgramVariantAlgorithm.ID).parameter("spec", spec.id())
                .parameter("variant", 2).parameter("size", 30000).parameter("slices", 4)
                .mode(ExecutionMode.MULTITHREADED_CPU).maxThreads(4).partitioning(PartitioningOptions.defaults()));
        assertEquals(sequential, threads);
        assertEquals(sequential, sliced.result().digest(), "slices merged with combine()");
        assertEquals(4, ((Number) sliced.result().values().get("slices")).intValue());
        assertEquals("3245", sliced.result().values().get("preview"), "primes below 30,000");
    }

    @Test
    void workAndPartsSurviveTheWire() {
        ProgramVariantAlgorithm a = new ProgramVariantAlgorithm();
        ProgramVariantAlgorithm.Work w = new ProgramVariantAlgorithm.Work(7, new byte[] {1, 2, 3}, "v", 10, 1, 2, 3,
                4, 128, 30);
        ProgramVariantAlgorithm.Work back = a.workCodec().decode(a.workCodec().encode(w));
        assertEquals(w.variant(), back.variant());
        assertEquals(7, back.specId());
        assertEquals(4, back.to());
        ProgramMainAlgorithm m = new ProgramMainAlgorithm();
        ProgramMainAlgorithm.Run run = new ProgramMainAlgorithm.Run(1, 0, false, 5, 9, "out", "", true, null);
        ProgramMainAlgorithm.Run decoded = m.partialCodec().decode(m.partialCodec().encode(run));
        assertEquals(run, decoded);
        assertNotNull(m.workCodec());
    }
}
