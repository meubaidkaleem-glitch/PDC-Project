package org.districompute.core.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.districompute.core.ErrorCode;
import org.districompute.core.algorithm.AlgorithmId;
import org.districompute.core.algorithm.ComputeAlgorithm;
import org.districompute.core.algorithm.matrix.Matrix;
import org.districompute.core.algorithm.matrix.MatrixMultiplyAlgorithm;
import org.districompute.core.registry.AlgorithmRegistry;
import org.districompute.core.resource.GpuBackend;
import org.districompute.core.resource.GpuDevice;
import org.districompute.core.resource.GpuStatus;
import org.districompute.core.result.TaskResult;
import org.districompute.core.task.TaskSpec;
import org.districompute.core.task.TaskStatus;
import org.junit.jupiter.api.Test;

/**
 * The engine's GPU path with test doubles: a backend that computes on the CPU and reports fixed transfer and kernel
 * times (so the dispatch, the metrics and the CPU verification can be tested without a GPU), and one that returns a
 * wrong result. Neither exists outside the tests; the real backend is the application's gpu/cuda module.
 */
class GpuExecutionTest {

    private static final long TO_DEVICE = 3_000_000;
    private static final long KERNEL = 5_000_000;
    private static final long TO_HOST = 2_000_000;

    @Test
    void gpuTasksRunOnTheBackendAndAreVerifiedOnTheCpu() {
        try (LocalExecutionEngine engine = engine(new EmulatedBackend(false))) {
            TaskSpec.Builder spec = TaskSpec.builder(MatrixMultiplyAlgorithm.ID).parameter("rowsA", 48)
                    .parameter("colsA", 32).parameter("colsB", 40);
            TaskResult sequential = engine.execute(spec.mode(ExecutionMode.SEQUENTIAL_CPU).build()).taskResult();
            TaskResult gpu = engine.execute(spec.taskId("gpu").mode(ExecutionMode.GPU).build()).taskResult();
            assertEquals(TaskStatus.COMPLETED, gpu.status(), String.valueOf(gpu.error()));
            assertEquals(ExecutionMode.GPU, gpu.mode());
            assertTrue(gpu.verification().passed());
            assertEquals(sequential.result().digest(), gpu.result().digest(), "the same result as the CPU");
            assertEquals("emulated", gpu.result().values().get("gpuBackend"));
            assertEquals("Emulated device", gpu.result().values().get("gpuDevice"));
            assertEquals(TO_DEVICE, gpu.metrics().partitioningNanos(), "host-to-device copy");
            assertEquals(KERNEL, gpu.metrics().computeNanos(), "kernels");
            assertEquals(TO_HOST, gpu.metrics().aggregationNanos(), "device-to-host copy");
            assertEquals(1, gpu.threads());
            assertTrue(gpu.metrics().executionNanos() > 0);
        }
    }

    @Test
    void aWrongGpuResultFailsVerification() {
        try (LocalExecutionEngine engine = engine(new EmulatedBackend(true))) {
            TaskResult gpu = engine.execute(TaskSpec.builder(MatrixMultiplyAlgorithm.ID).parameter("rowsA", 16)
                    .parameter("colsA", 16).parameter("colsB", 16).mode(ExecutionMode.GPU).build()).taskResult();
            assertEquals(TaskStatus.FAILED, gpu.status());
            assertEquals(ErrorCode.VERIFICATION_FAILED, gpu.error().code());
            assertTrue(gpu.error().message().startsWith("GPU result failed CPU verification"), gpu.error().message());
        }
    }

    @Test
    void gpuTasksAreNotPartitionedOrThreaded() {
        try (LocalExecutionEngine engine = engine(new EmulatedBackend(false))) {
            TaskResult threaded = engine.execute(TaskSpec.builder(MatrixMultiplyAlgorithm.ID).mode(ExecutionMode.GPU)
                    .maxThreads(4).build()).taskResult();
            assertEquals(ErrorCode.VALIDATION_FAILED, threaded.error().code());
        }
    }

    @Test
    void algorithmsWithoutAGpuImplementationAreRefused() {
        try (LocalExecutionEngine engine = new LocalExecutionEngine(AlgorithmRegistry.of(
                List.of(new MatrixMultiplyAlgorithm()), new GpuStatus(List.of(new EmulatedBackend(false) {
                    @Override
                    public boolean supports(AlgorithmId algorithm) {
                        return false;
                    }
                }), List.of())), EngineConfig.defaults())) {
            TaskResult gpu = engine.execute(TaskSpec.builder(MatrixMultiplyAlgorithm.ID).mode(ExecutionMode.GPU)
                    .build()).taskResult();
            assertEquals(ErrorCode.UNSUPPORTED_EXECUTION_MODE, gpu.error().code());
        }
    }

    private static LocalExecutionEngine engine(GpuBackend backend) {
        return new LocalExecutionEngine(AlgorithmRegistry.of(List.of(new MatrixMultiplyAlgorithm()),
                new GpuStatus(List.of(backend), List.of())), EngineConfig.defaults());
    }

    /** Test double: "runs on the GPU" by computing sequentially on the CPU, optionally corrupting the result. */
    static class EmulatedBackend implements GpuBackend {
        private final boolean corrupt;

        EmulatedBackend(boolean corrupt) {
            this.corrupt = corrupt;
        }

        @Override
        public String name() {
            return "emulated";
        }

        @Override
        public Probe probe() {
            return new Probe(true, List.of(new GpuDevice("Emulated device", "test", "none", 1L << 30, 1, true)), "");
        }

        @Override
        public boolean supports(AlgorithmId algorithm) {
            return algorithm.value().equals(MatrixMultiplyAlgorithm.ID);
        }

        @Override
        public <I, R> R execute(ComputeAlgorithm<I, R> algorithm, I input, ExecutionContext context) {
            R result = algorithm.computeSequential(input, context);
            if (corrupt && result instanceof Matrix matrix) {
                matrix.data()[0] += 1;
            }
            return result;
        }

        @Override
        public <I, R> Timed<R> executeTimed(ComputeAlgorithm<I, R> algorithm, I input, ExecutionContext context) {
            return new Timed<>(execute(algorithm, input, context), TO_DEVICE, KERNEL, TO_HOST, "Emulated device");
        }
    }
}
