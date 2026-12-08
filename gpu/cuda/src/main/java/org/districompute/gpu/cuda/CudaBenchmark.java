package org.districompute.gpu.cuda;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.districompute.core.execution.EngineConfig;
import org.districompute.core.execution.ExecutionMode;
import org.districompute.core.execution.ExecutionOutcome;
import org.districompute.core.execution.LocalExecutionEngine;
import org.districompute.core.registry.AlgorithmRegistry;
import org.districompute.core.resource.GpuBackend;
import org.districompute.core.result.TaskResult;
import org.districompute.core.task.TaskSpec;
import org.districompute.core.task.TaskStatus;

/**
 * Compares sequential CPU, multithreaded CPU and GPU execution of every algorithm the CUDA backend implements, on
 * this machine, without the application (docs/gpu-cuda.md). Meant for a GPU machine such as Google Colab:
 *
 * <pre>
 * java --enable-native-access=ALL-UNNAMED -jar districompute-gpu-cuda-0.1.0-SNAPSHOT-bench.jar \
 *      [--preset small|medium|large] [--repetitions 3] [--algorithms matrix.multiply,...] [--json out.json]
 * </pre>
 *
 * <p>Every configuration runs one warm-up run and then the measured runs, one after another. Times are Core's
 * execution time (the computation, input preparation excluded); for GPU runs this includes both transfers, which
 * are also shown separately. Every result is verified on the CPU by Core, and the GPU result's digest is compared
 * with the sequential one: "identical" means bit for bit the same output.
 */
public final class CudaBenchmark {

    private static final Map<String, Map<String, Map<String, Object>>> PRESETS = new LinkedHashMap<>();

    static {
        PRESETS.put("small", Map.of(
                "matrix.multiply", Map.of("rowsA", 256, "colsA", 256, "colsB", 256),
                "matrix.add", Map.of("rows", 1024, "cols", 1024),
                "image.mandelbrot", Map.of("width", 640, "height", 480, "maxIterations", 256),
                "numeric.monte-carlo", Map.of("samples", 10_000_000L)));
        PRESETS.put("medium", Map.of(
                "matrix.multiply", Map.of("rowsA", 1024, "colsA", 1024, "colsB", 1024),
                "matrix.add", Map.of("rows", 4096, "cols", 4096),
                "image.mandelbrot", Map.of("width", 1920, "height", 1080, "maxIterations", 2000),
                "numeric.monte-carlo", Map.of("samples", 200_000_000L)));
        PRESETS.put("large", Map.of(
                "matrix.multiply", Map.of("rowsA", 2048, "colsA", 2048, "colsB", 2048),
                "matrix.add", Map.of("rows", 8192, "cols", 8192),
                "image.mandelbrot", Map.of("width", 4096, "height", 4096, "maxIterations", 4000),
                "numeric.monte-carlo", Map.of("samples", 2_000_000_000L)));
    }

    private CudaBenchmark() {
    }

    /** One measured configuration. */
    record Row(String algorithm, String mode, int threads, String status, double bestMs, double medianMs,
            double toDeviceMs, double kernelMs, double toHostMs, boolean verified, String digest, String device,
            String error) {
    }

    /**
     * Runs the benchmark.
     *
     * @param args see the class description
     * @throws IOException if the JSON file cannot be written
     */
    public static void main(String[] args) throws IOException {
        String preset = "medium";
        int repetitions = 3;
        List<String> algorithms = new ArrayList<>(CudaGpuBackend.ALGORITHMS.stream().sorted().toList());
        Path json = null;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--preset" -> preset = args[++i];
                case "--repetitions" -> repetitions = Integer.parseInt(args[++i]);
                case "--algorithms" -> algorithms = Arrays.stream(args[++i].split(",")).map(String::strip).toList();
                case "--json" -> json = Path.of(args[++i]);
                case "--help", "-h" -> {
                    System.out.println("Options: --preset small|medium|large  --repetitions N  "
                            + "--algorithms a,b  --json file");
                    return;
                }
                default -> throw new IllegalArgumentException("Unknown option " + args[i]);
            }
        }
        Map<String, Map<String, Object>> sizes = PRESETS.get(preset);
        if (sizes == null) {
            throw new IllegalArgumentException("Unknown preset " + preset + "; use small, medium or large");
        }
        PrintStream out = System.out;
        AlgorithmRegistry registry = AlgorithmRegistry.loadDefault();
        out.println("GPU: " + registry.gpuStatus().summary());
        for (GpuBackend backend : registry.gpuStatus().available()) {
            backend.probe().devices().forEach(d -> out.println("     " + d.name() + " — " + d.api() + ", "
                    + (d.globalMemoryBytes() >> 20) + " MiB, " + d.computeUnits() + " SMs"));
        }
        int cores = Runtime.getRuntime().availableProcessors();
        out.println("CPU: " + cores + " logical processors, Java " + Runtime.version());
        out.println("Preset " + preset + ", " + repetitions + " measured run(s) after 1 warm-up run each");
        out.println();

        List<Row> rows = new ArrayList<>();
        try (LocalExecutionEngine engine = new LocalExecutionEngine(registry, EngineConfig.defaults())) {
            for (String algorithm : algorithms) {
                Map<String, Object> parameters = sizes.get(algorithm);
                if (parameters == null) {
                    out.println("Skipping " + algorithm + ": no CUDA implementation");
                    continue;
                }
                rows.add(measure(engine, algorithm, parameters, ExecutionMode.SEQUENTIAL_CPU, 1, repetitions));
                rows.add(measure(engine, algorithm, parameters, ExecutionMode.MULTITHREADED_CPU, cores, repetitions));
                boolean gpu = registry.info(org.districompute.core.algorithm.AlgorithmId.of(algorithm)).map(i -> i.capabilities().gpu()).orElse(false);
                if (gpu) {
                    rows.add(measure(engine, algorithm, parameters, ExecutionMode.GPU, 1, repetitions));
                }
                print(out, rows, algorithm, parameters);
            }
        }
        if (json != null) {
            Files.writeString(json, toJson(rows, preset, repetitions, registry.gpuStatus().summary()),
                    StandardCharsets.UTF_8);
            out.println("Wrote " + json.toAbsolutePath());
        }
    }

    private static Row measure(LocalExecutionEngine engine, String algorithm, Map<String, Object> parameters,
            ExecutionMode mode, int threads, int repetitions) {
        double[] times = new double[repetitions];
        double toDevice = 0;
        double kernel = 0;
        double toHost = 0;
        TaskResult last = null;
        for (int run = 0; run <= repetitions; run++) {
            TaskSpec.Builder builder = TaskSpec.builder(algorithm).parameters(parameters).mode(mode);
            if (mode == ExecutionMode.MULTITHREADED_CPU) {
                builder.maxThreads(threads);
            }
            ExecutionOutcome outcome = engine.execute(builder.build());
            last = outcome.taskResult();
            if (last.status() != TaskStatus.COMPLETED) {
                return new Row(algorithm, mode.name(), threads, last.status().name(), Double.NaN, Double.NaN,
                        Double.NaN, Double.NaN, Double.NaN, false, null, null,
                        last.error() == null ? null : last.error().message());
            }
            if (run > 0) {
                times[run - 1] = last.metrics().executionNanos() / 1e6;
                if (mode == ExecutionMode.GPU) {
                    toDevice += last.metrics().partitioningNanos() / 1e6 / repetitions;
                    kernel += last.metrics().computeNanos() / 1e6 / repetitions;
                    toHost += last.metrics().aggregationNanos() / 1e6 / repetitions;
                }
            }
        }
        double[] sorted = times.clone();
        Arrays.sort(sorted);
        double median = sorted.length % 2 == 1 ? sorted[sorted.length / 2]
                : (sorted[sorted.length / 2 - 1] + sorted[sorted.length / 2]) / 2;
        Object device = last.result().values().get("gpuDevice");
        return new Row(algorithm, mode.name(), threads, "COMPLETED", sorted[0], median,
                mode == ExecutionMode.GPU ? toDevice : Double.NaN, mode == ExecutionMode.GPU ? kernel : Double.NaN,
                mode == ExecutionMode.GPU ? toHost : Double.NaN, last.verification().passed(), last.result().digest(),
                device == null ? null : device.toString(), null);
    }

    private static void print(PrintStream out, List<Row> rows, String algorithm, Map<String, Object> parameters) {
        List<Row> own = rows.stream().filter(r -> r.algorithm().equals(algorithm)).toList();
        Row sequential = own.stream().filter(r -> r.mode().equals("SEQUENTIAL_CPU")).findFirst().orElse(null);
        out.println("## " + algorithm + " " + parameters);
        out.println(String.format(Locale.ROOT, "| %-22s | %11s | %11s | %8s | %28s | %-9s |", "mode", "best",
                "median", "speedup", "GPU: to device/kernel/back", "result"));
        out.println("|" + "-".repeat(24) + "|" + "-".repeat(13) + "|" + "-".repeat(13) + "|" + "-".repeat(10) + "|"
                + "-".repeat(30) + "|" + "-".repeat(11) + "|");
        for (Row r : own) {
            String label = switch (r.mode()) {
                case "SEQUENTIAL_CPU" -> "sequential CPU";
                case "MULTITHREADED_CPU" -> "parallel CPU (" + r.threads() + " thr)";
                case "GPU" -> "GPU (CUDA)";
                default -> r.mode();
            };
            if (!"COMPLETED".equals(r.status())) {
                out.println(String.format(Locale.ROOT, "| %-22s | %s: %s", label, r.status(), r.error()));
                continue;
            }
            double speedup = sequential == null || Double.isNaN(sequential.bestMs()) ? Double.NaN
                    : sequential.bestMs() / r.bestMs();
            String breakdown = Double.isNaN(r.kernelMs()) ? "" : String.format(Locale.ROOT, "%.1f / %.1f / %.1f ms",
                    r.toDeviceMs(), r.kernelMs(), r.toHostMs());
            String result = !r.verified() ? "FAILED" : sequential == null || sequential.digest() == null ? "verified"
                    : sequential.digest().equals(r.digest()) ? "identical" : "verified";
            out.println(String.format(Locale.ROOT, "| %-22s | %8.1f ms | %8.1f ms | %7.2fx | %28s | %-9s |", label,
                    r.bestMs(), r.medianMs(), speedup, breakdown, result));
        }
        Row fastest = own.stream().filter(r -> "COMPLETED".equals(r.status()))
                .min((x, y) -> Double.compare(x.bestMs(), y.bestMs())).orElse(null);
        if (fastest != null) {
            out.println("Fastest: " + fastest.mode());
        }
        out.println();
    }

    private static String toJson(List<Row> rows, String preset, int repetitions, String gpu) {
        StringBuilder json = new StringBuilder("{\"preset\":").append(quote(preset)).append(",\"repetitions\":")
                .append(repetitions).append(",\"gpu\":").append(quote(gpu)).append(",\"rows\":[");
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            json.append(i == 0 ? "" : ",").append("{\"algorithm\":").append(quote(r.algorithm()))
                    .append(",\"mode\":").append(quote(r.mode())).append(",\"threads\":").append(r.threads())
                    .append(",\"status\":").append(quote(r.status())).append(",\"bestMs\":").append(number(r.bestMs()))
                    .append(",\"medianMs\":").append(number(r.medianMs())).append(",\"toDeviceMs\":")
                    .append(number(r.toDeviceMs())).append(",\"kernelMs\":").append(number(r.kernelMs()))
                    .append(",\"toHostMs\":").append(number(r.toHostMs())).append(",\"verified\":")
                    .append(r.verified()).append(",\"digest\":").append(quote(r.digest())).append(",\"device\":")
                    .append(quote(r.device())).append(",\"error\":").append(quote(r.error())).append('}');
        }
        return json.append("]}\n").toString();
    }

    private static String number(double value) {
        return Double.isFinite(value) ? String.format(Locale.ROOT, "%.4f", value) : "null";
    }

    private static String quote(String value) {
        if (value == null) {
            return "null";
        }
        StringBuilder out = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }
}
