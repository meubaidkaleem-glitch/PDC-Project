package org.districompute.gpu.cuda;

import java.util.Set;
import org.districompute.core.algorithm.AlgorithmId;
import org.districompute.core.algorithm.ComputeAlgorithm;
import org.districompute.core.execution.ExecutionContext;
import org.districompute.core.resource.GpuBackend;

/**
 * CUDA backend for NVIDIA GPUs (docs/gpu-cuda.md), registered for {@link java.util.ServiceLoader} in
 * {@code META-INF/services/org.districompute.core.resource.GpuBackend}.
 *
 * <p>This class is compiled for Java 21 and contains no native code, so loading it never fails. The implementation
 * ({@code org.districompute.gpu.cuda.ffm.FfmCudaBackend}) uses the Foreign Function &amp; Memory API, final since
 * Java 22; on an older runtime {@link #probe()} reports that instead of failing.
 *
 * <p>Supported algorithms, each computed so that the result equals the CPU's bit for bit (IEEE-754 double
 * operations in the CPU's order, no fused multiply-add) and verified on the CPU by Core afterwards:
 * {@code matrix.multiply}, {@code matrix.add}, {@code image.mandelbrot} and {@code numeric.monte-carlo}.
 */
public final class CudaGpuBackend implements GpuBackend {

    /** Algorithms with a CUDA implementation. */
    public static final Set<String> ALGORITHMS = Set.of("matrix.multiply", "matrix.add", "image.mandelbrot",
            "numeric.monte-carlo");

    /** Backend name reported in GPU status and results. */
    public static final String NAME = "cuda";

    private static final String IMPLEMENTATION = "org.districompute.gpu.cuda.ffm.FfmCudaBackend";
    private static final int FFM_FEATURE = 22;

    // One CUDA initialisation per process: the application builds several algorithm registries (coordinator,
    // local workers), and each ServiceLoader creates its own instance of this class.
    private static final Object LOCK = new Object();
    private static volatile GpuBackend delegate;
    private static volatile Probe probe;

    /** Creates the backend; nothing is loaded until {@link #probe()}. */
    public CudaGpuBackend() {
        // ServiceLoader needs a public no-argument constructor.
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Probe probe() {
        Probe known = probe;
        if (known != null) {
            return known;
        }
        synchronized (LOCK) {
            if (probe == null) {
                probe = load();
            }
            return probe;
        }
    }

    private static Probe load() {
        if (Boolean.getBoolean("districompute.cuda.disabled")
                || "1".equals(System.getenv("DISTRICOMPUTE_CUDA_DISABLED"))) {
            return Probe.unavailable("disabled by configuration (districompute.cuda.disabled)");
        }
        int feature = Runtime.version().feature();
        if (feature < FFM_FEATURE) {
            return Probe.unavailable("needs Java " + FFM_FEATURE + " or newer for the Foreign Function & Memory API;"
                    + " this runtime is Java " + feature);
        }
        try {
            GpuBackend implementation = (GpuBackend) Class.forName(IMPLEMENTATION, true,
                    CudaGpuBackend.class.getClassLoader()).getDeclaredConstructor().newInstance();
            Probe result = implementation.probe();
            if (result.available()) {
                delegate = implementation;
            }
            return result;
        } catch (ClassNotFoundException e) {
            return Probe.unavailable("this build contains no CUDA implementation: it was compiled with a JDK older "
                    + "than 22; rebuild with JDK 22 or newer");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Throwable cause = e.getCause() != null && e instanceof ReflectiveOperationException ? e.getCause() : e;
            return Probe.unavailable("could not load the CUDA implementation: " + cause);
        }
    }

    @Override
    public boolean supports(AlgorithmId algorithm) {
        return ALGORITHMS.contains(algorithm.value());
    }

    @Override
    public <I, R> R execute(ComputeAlgorithm<I, R> algorithm, I input, ExecutionContext context) {
        return executeTimed(algorithm, input, context).result();
    }

    @Override
    public <I, R> Timed<R> executeTimed(ComputeAlgorithm<I, R> algorithm, I input, ExecutionContext context) {
        GpuBackend implementation = delegate;
        if (implementation == null) {
            throw new IllegalStateException("CUDA is not available: " + probe().reason());
        }
        return implementation.executeTimed(algorithm, input, context);
    }
}
