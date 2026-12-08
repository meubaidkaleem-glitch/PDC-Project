package org.districompute.gpu.cuda.ffm;

import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;
import org.districompute.core.DistriComputeException;
import org.districompute.core.ErrorCode;
import org.districompute.core.algorithm.AlgorithmId;
import org.districompute.core.algorithm.ComputeAlgorithm;
import org.districompute.core.algorithm.image.MandelbrotView;
import org.districompute.core.algorithm.image.RgbImage;
import org.districompute.core.algorithm.matrix.Matrix;
import org.districompute.core.algorithm.matrix.MatrixMultiplyInput;
import org.districompute.core.algorithm.matrix.MatrixPair;
import org.districompute.core.algorithm.numeric.MonteCarloPiAlgorithm;
import org.districompute.core.execution.ExecutionContext;
import org.districompute.core.resource.GpuBackend;
import org.districompute.core.resource.GpuDevice;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The CUDA backend, through the Foreign Function &amp; Memory API (Java 22+). Loaded reflectively by
 * {@code CudaGpuBackend}.
 *
 * <p>{@link #probe()} loads the driver, picks the device ({@code DISTRICOMPUTE_CUDA_DEVICE}, default 0), retains its
 * primary context and compiles the kernels with NVRTC, preferring a cubin for exactly this GPU and falling back to
 * PTX. Compilation happens once, at start-up, so it is not part of any measured run. The backend reports available
 * only if all of that succeeded.
 *
 * <p>Executions are serialised (one GPU task at a time). Each one copies the inputs to the device through a bounded
 * staging buffer, launches the kernel in chunks (so that a cancellation or a timeout takes effect between chunks and
 * progress advances), copies the result back and frees the device memory. Transfer and kernel times are measured
 * separately; every launch is synchronised before its time is taken.
 */
public final class FfmCudaBackend implements GpuBackend {

    private static final Logger LOG = LoggerFactory.getLogger(FfmCudaBackend.class);

    /** Host staging buffer for transfers: bounds the extra host memory of a run. */
    private static final long STAGING_BYTES = 64L << 20;
    /** Device memory left free for the driver and other users. */
    private static final long DEVICE_HEADROOM = 256L << 20;
    /** Target work per kernel launch, so that cancellation is checked often enough. */
    private static final long MATMUL_OPS_PER_LAUNCH = 1L << 31;
    private static final long MANDELBROT_ITERATIONS_PER_LAUNCH = 1L << 32;
    private static final long MONTE_CARLO_SAMPLES_PER_LAUNCH = 1L << 28;

    private final ReentrantLock lock = new ReentrantLock();
    private CudaDriver driver;
    private MemorySegment cudaContext;
    private final Map<String, MemorySegment> functions = new LinkedHashMap<>();
    private String deviceLabel = "";
    private int multiprocessors = 1;

    /** Creates the backend; {@link #probe()} initialises it. */
    public FfmCudaBackend() {
        // Instantiated reflectively.
    }

    @Override
    public String name() {
        return "cuda";
    }

    @Override
    public Probe probe() {
        lock.lock();
        try {
            return initialise();
        } catch (CudaException | IllegalStateException e) {
            return Probe.unavailable(e.getMessage());
        } finally {
            lock.unlock();
        }
    }

    private Probe initialise() {
        List<String> failures = new ArrayList<>();
        NativeLibraries.Loaded library = NativeLibraries.driver(failures);
        if (library == null) {
            return Probe.unavailable("no CUDA driver library found (libcuda.so.1 or nvcuda.dll): is an NVIDIA GPU "
                    + "with its driver present? On Google Colab choose Runtime > Change runtime type > GPU");
        }
        CudaDriver cuda = new CudaDriver(library.lookup());
        try {
            cuda.init();
        } catch (CudaException e) {
            return Probe.unavailable("the CUDA driver found no usable GPU: " + e.getMessage());
        }
        int count = cuda.deviceCount();
        if (count < 1) {
            return Probe.unavailable("the CUDA driver reports no GPU");
        }
        int ordinal = deviceOrdinal(count);
        int device = cuda.device(ordinal);
        String name = cuda.deviceName(device);
        int major = cuda.attribute(device, CudaDriver.ATTRIBUTE_COMPUTE_CAPABILITY_MAJOR);
        int minor = cuda.attribute(device, CudaDriver.ATTRIBUTE_COMPUTE_CAPABILITY_MINOR);
        multiprocessors = Math.max(1, cuda.attribute(device, CudaDriver.ATTRIBUTE_MULTIPROCESSOR_COUNT));
        long memory = cuda.totalMemory(device);
        int version = cuda.driverVersion();
        String driverVersion = version / 1000 + "." + version % 1000 / 10;

        MemorySegment ctx = cuda.retainPrimaryContext(device);
        cuda.setCurrent(ctx);

        List<String> nvrtcFailures = new ArrayList<>();
        List<NativeLibraries.Loaded> compilers = NativeLibraries.nvrtc(nvrtcFailures);
        if (compilers.isEmpty()) {
            return Probe.unavailable("NVRTC (the CUDA runtime compiler, libnvrtc) was not found; install the CUDA "
                    + "toolkit or set DISTRICOMPUTE_NVRTC to the library's path");
        }
        List<String> problems = new ArrayList<>();
        for (NativeLibraries.Loaded compiler : compilers) {
            try {
                Nvrtc nvrtc = new Nvrtc(compiler.lookup(), Kernels.SOURCE);
                String nvrtcVersion = nvrtc.version();
                for (String architecture : architectures(nvrtc, major, minor)) {
                    try (Arena arena = Arena.ofConfined()) {
                        MemorySegment image = nvrtc.compile(architecture, arena);
                        MemorySegment module = cuda.loadModule(image);
                        Map<String, MemorySegment> loaded = new LinkedHashMap<>();
                        for (String kernel : List.of(Kernels.MATMUL, Kernels.MATADD, Kernels.MANDELBROT,
                                Kernels.MONTE_CARLO)) {
                            loaded.put(kernel, cuda.function(module, kernel));
                        }
                        driver = cuda;
                        cudaContext = ctx;
                        functions.clear();
                        functions.putAll(loaded);
                        deviceLabel = name + " (sm_" + major + minor + ")";
                        String api = "CUDA driver " + driverVersion + ", NVRTC " + nvrtcVersion + ", "
                                + (architecture.startsWith("sm_") ? "cubin " : "PTX ") + architecture;
                        LOG.info("CUDA backend ready on {}: {} ({} MiB, {} SMs), NVRTC from {}", deviceLabel, api,
                                memory >> 20, multiprocessors, compiler.source());
                        return new Probe(true, List.of(new GpuDevice(deviceLabel, "NVIDIA", api, memory,
                                multiprocessors, true)), "");
                    } catch (CudaException e) {
                        problems.add(compiler.source() + " " + architecture + ": " + e.getMessage());
                    }
                }
            } catch (CudaException | IllegalStateException e) {
                problems.add(compiler.source() + ": " + e.getMessage());
            }
        }
        LOG.warn("CUDA kernels could not be compiled or loaded: {}", problems);
        return Probe.unavailable("the kernels could not be compiled or loaded for " + name + " (sm_" + major + minor
                + "): " + String.join("; ", problems));
    }

    private static int deviceOrdinal(int count) {
        String configured = System.getenv("DISTRICOMPUTE_CUDA_DEVICE");
        if (configured == null || configured.isBlank()) {
            configured = System.getProperty("districompute.cuda.device", "0");
        }
        try {
            int ordinal = Integer.parseInt(configured.strip());
            if (ordinal >= 0 && ordinal < count) {
                return ordinal;
            }
        } catch (NumberFormatException e) {
            // fall through to device 0
        }
        LOG.warn("Ignoring CUDA device '{}': {} device(s) present; using device 0", configured, count);
        return 0;
    }

    /**
     * Targets to try: machine code for exactly this GPU first (needs no JIT, and runs on older drivers of the same
     * major CUDA version), then PTX for it, then PTX for older targets in case NVRTC does not know this GPU yet.
     */
    private static List<String> architectures(Nvrtc nvrtc, int major, int minor) {
        List<String> out = new ArrayList<>();
        String cc = "" + major + minor;
        if (nvrtc.canProduceCubin()) {
            out.add("sm_" + cc);
        }
        out.add("compute_" + cc);
        for (String fallback : List.of("compute_90", "compute_80", "compute_75", "compute_70", "compute_60",
                "compute_52")) {
            if (Integer.parseInt(fallback.substring(8)) < major * 10 + minor && !out.contains(fallback)) {
                out.add(fallback);
            }
        }
        return out;
    }

    @Override
    public boolean supports(AlgorithmId algorithm) {
        return org.districompute.gpu.cuda.CudaGpuBackend.ALGORITHMS.contains(algorithm.value());
    }

    @Override
    public <I, R> R execute(ComputeAlgorithm<I, R> algorithm, I input, ExecutionContext context) {
        return executeTimed(algorithm, input, context).result();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <I, R> Timed<R> executeTimed(ComputeAlgorithm<I, R> algorithm, I input, ExecutionContext context) {
        if (driver == null) {
            throw new IllegalStateException("The CUDA backend is not initialised");
        }
        lock.lock();
        try {
            context.cancellation().throwIfCancelled();
            driver.setCurrent(cudaContext);
            Clock clock = new Clock();
            Object result = switch (algorithm.descriptor().id().value()) {
                case "matrix.multiply" -> multiply((MatrixMultiplyInput) input, context, clock);
                case "matrix.add" -> add((MatrixPair) input, context, clock);
                case "image.mandelbrot" -> mandelbrot((MandelbrotView) input, context, clock);
                case "numeric.monte-carlo" -> monteCarlo((MonteCarloPiAlgorithm.Problem) input, context, clock);
                default -> throw new DistriComputeException(ErrorCode.UNSUPPORTED_EXECUTION_MODE,
                        "The CUDA backend does not implement " + algorithm.descriptor().id());
            };
            return new Timed<>((R) result, clock.toDevice, clock.kernel, clock.toHost, deviceLabel);
        } catch (CudaException e) {
            throw new DistriComputeException(ErrorCode.EXECUTION_FAILED, "CUDA: " + e.getMessage(), e);
        } finally {
            lock.unlock();
        }
    }

    /** Accumulates the three parts of a GPU run. */
    private static final class Clock {
        long toDevice;
        long kernel;
        long toHost;
    }

    // ---- algorithms ----

    private Matrix multiply(MatrixMultiplyInput input, ExecutionContext context, Clock clock) {
        Matrix a = input.a();
        Matrix b = input.b();
        int m = a.rows();
        int k = a.cols();
        int n = b.cols();
        long bytesA = 8L * m * k;
        long bytesB = 8L * k * n;
        long bytesC = 8L * m * n;
        requireDeviceMemory(bytesA + bytesB + bytesC, "a " + m + "x" + k + " by " + k + "x" + n + " product");
        context.progress().start(m, "rows");
        long dA = 0;
        long dB = 0;
        long dC = 0;
        try {
            dA = driver.malloc(bytesA);
            dB = driver.malloc(bytesB);
            dC = driver.malloc(bytesC);
            long start = System.nanoTime();
            upload(a.data(), dA);
            upload(b.data(), dB);
            clock.toDevice += System.nanoTime() - start;

            MemorySegment kernel = functions.get(Kernels.MATMUL);
            long perRow = Math.max(1, (long) k * n);
            int rowsPerLaunch = (int) Math.min(m, Math.max(Kernels.TILE,
                    MATMUL_OPS_PER_LAUNCH / perRow / Kernels.TILE * Kernels.TILE));
            int gridX = ceilDiv(n, Kernels.TILE);
            for (int rowStart = 0; rowStart < m; rowStart += rowsPerLaunch) {
                context.cancellation().throwIfCancelled();
                int rowEnd = Math.min(m, rowStart + rowsPerLaunch);
                long launch = System.nanoTime();
                driver.launch(kernel, new int[] {gridX, ceilDiv(rowEnd - rowStart, Kernels.TILE)},
                        new int[] {Kernels.TILE, Kernels.TILE}, dA, dB, dC, k, n, rowStart, rowEnd);
                driver.synchronize();
                clock.kernel += System.nanoTime() - launch;
                context.progress().advance(rowEnd - rowStart);
            }

            double[] c = new double[Math.multiplyExact(m, n)];
            start = System.nanoTime();
            download(dC, c);
            clock.toHost += System.nanoTime() - start;
            return new Matrix(m, n, c);
        } finally {
            driver.free(dA);
            driver.free(dB);
            driver.free(dC);
        }
    }

    private Matrix add(MatrixPair input, ExecutionContext context, Clock clock) {
        Matrix a = input.a();
        Matrix b = input.b();
        long count = (long) a.rows() * a.cols();
        long bytes = 8L * count;
        requireDeviceMemory(3 * bytes, "a " + a.rows() + "x" + a.cols() + " sum");
        context.progress().start(a.rows(), "rows");
        long dA = 0;
        long dB = 0;
        long dC = 0;
        try {
            dA = driver.malloc(bytes);
            dB = driver.malloc(bytes);
            dC = driver.malloc(bytes);
            long start = System.nanoTime();
            upload(a.data(), dA);
            upload(b.data(), dB);
            clock.toDevice += System.nanoTime() - start;
            context.cancellation().throwIfCancelled();

            long launch = System.nanoTime();
            int blocks = (int) Math.max(1, Math.min(multiprocessors * 32L, ceilDiv(count, Kernels.THREADS)));
            driver.launch(functions.get(Kernels.MATADD), new int[] {blocks, 1}, new int[] {Kernels.THREADS, 1},
                    dA, dB, dC, count);
            driver.synchronize();
            clock.kernel += System.nanoTime() - launch;

            double[] c = new double[Math.toIntExact(count)];
            start = System.nanoTime();
            download(dC, c);
            clock.toHost += System.nanoTime() - start;
            context.progress().advance(a.rows());
            return new Matrix(a.rows(), a.cols(), c);
        } finally {
            driver.free(dA);
            driver.free(dB);
            driver.free(dC);
        }
    }

    private RgbImage mandelbrot(MandelbrotView view, ExecutionContext context, Clock clock) {
        int width = view.width();
        int height = view.height();
        long bytes = 4L * width * height;
        requireDeviceMemory(bytes, "a " + width + "x" + height + " image");
        context.progress().start(height, "rows");
        long dOut = 0;
        try {
            dOut = driver.malloc(bytes);
            MemorySegment kernel = functions.get(Kernels.MANDELBROT);
            int rowsPerLaunch = (int) Math.min(height, Math.max(1,
                    MANDELBROT_ITERATIONS_PER_LAUNCH / ((long) width * view.maxIterations())));
            int gridX = ceilDiv(width, Kernels.TILE);
            for (int rowStart = 0; rowStart < height; rowStart += rowsPerLaunch) {
                context.cancellation().throwIfCancelled();
                int rowEnd = Math.min(height, rowStart + rowsPerLaunch);
                long launch = System.nanoTime();
                driver.launch(kernel, new int[] {gridX, ceilDiv(rowEnd - rowStart, Kernels.TILE)},
                        new int[] {Kernels.TILE, Kernels.TILE}, dOut, width, height, view.centerX(), view.centerY(),
                        view.viewWidth(), view.maxIterations(), rowStart, rowEnd);
                driver.synchronize();
                clock.kernel += System.nanoTime() - launch;
                context.progress().advance(rowEnd - rowStart);
            }
            int[] pixels = new int[width * height];
            long start = System.nanoTime();
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment host = arena.allocate(bytes, 8);
                driver.copyToHost(host, dOut, bytes);
                MemorySegment.copy(host, JAVA_INT, 0, pixels, 0, pixels.length);
            }
            clock.toHost += System.nanoTime() - start;
            return new RgbImage(width, height, pixels);
        } finally {
            driver.free(dOut);
        }
    }

    private MonteCarloPiAlgorithm.Estimate monteCarlo(MonteCarloPiAlgorithm.Problem problem, ExecutionContext context,
            Clock clock) {
        long samples = problem.samples();
        context.progress().start(samples, "samples");
        long dHits = 0;
        try {
            dHits = driver.malloc(8);
            long start = System.nanoTime();
            driver.zero(dHits, 8);
            clock.toDevice += System.nanoTime() - start;
            MemorySegment kernel = functions.get(Kernels.MONTE_CARLO);
            int blocks = multiprocessors * 32;
            for (long first = 0; first < samples; first += MONTE_CARLO_SAMPLES_PER_LAUNCH) {
                context.cancellation().throwIfCancelled();
                long end = Math.min(samples, first + MONTE_CARLO_SAMPLES_PER_LAUNCH);
                int grid = Math.max(1, Math.min(blocks, ceilDiv(end - first, Kernels.THREADS)));
                long launch = System.nanoTime();
                driver.launch(kernel, new int[] {grid, 1}, new int[] {Kernels.THREADS, 1}, problem.seed(), first,
                        end, dHits);
                driver.synchronize();
                clock.kernel += System.nanoTime() - launch;
                context.progress().advance(end - first);
            }
            long hits;
            start = System.nanoTime();
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment host = arena.allocate(JAVA_LONG);
                driver.copyToHost(host, dHits, 8);
                hits = host.get(JAVA_LONG, 0);
            }
            clock.toHost += System.nanoTime() - start;
            return new MonteCarloPiAlgorithm.Estimate(samples, hits);
        } finally {
            driver.free(dHits);
        }
    }

    // ---- transfers ----

    private void upload(double[] source, long device) {
        try (Arena arena = Arena.ofConfined()) {
            long total = 8L * source.length;
            MemorySegment staging = arena.allocate(Math.max(8, Math.min(STAGING_BYTES, total)), 8);
            int perChunk = (int) (staging.byteSize() / 8);
            for (int offset = 0; offset < source.length; offset += perChunk) {
                int count = Math.min(perChunk, source.length - offset);
                MemorySegment.copy(source, offset, staging, JAVA_DOUBLE, 0, count);
                driver.copyToDevice(device + 8L * offset, staging, 8L * count);
            }
        }
    }

    private void download(long device, double[] target) {
        try (Arena arena = Arena.ofConfined()) {
            long total = 8L * target.length;
            MemorySegment staging = arena.allocate(Math.max(8, Math.min(STAGING_BYTES, total)), 8);
            int perChunk = (int) (staging.byteSize() / 8);
            for (int offset = 0; offset < target.length; offset += perChunk) {
                int count = Math.min(perChunk, target.length - offset);
                driver.copyToHost(staging, device + 8L * offset, 8L * count);
                MemorySegment.copy(staging, JAVA_DOUBLE, 0, target, offset, count);
            }
        }
    }

    private void requireDeviceMemory(long bytes, String what) {
        long free = driver.freeMemory();
        if (bytes + DEVICE_HEADROOM > free) {
            throw new DistriComputeException(ErrorCode.RESOURCE_EXHAUSTED, String.format(java.util.Locale.ROOT,
                    "%s needs %.1f MiB of GPU memory, but only %.1f MiB of %s are free", what, bytes / 1048576.0,
                    free / 1048576.0, deviceLabel));
        }
    }

    private static int ceilDiv(long value, int divisor) {
        return (int) ((value + divisor - 1) / divisor);
    }
}
