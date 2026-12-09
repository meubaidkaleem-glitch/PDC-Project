package org.districompute.program.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.districompute.core.algorithm.AlgorithmCategory;
import org.districompute.core.algorithm.AlgorithmDescriptor;
import org.districompute.core.algorithm.AlgorithmId;
import org.districompute.core.algorithm.AlgorithmVersion;
import org.districompute.core.algorithm.ParameterSpec;
import org.districompute.core.algorithm.Parameters;
import org.districompute.core.algorithm.PartitionedAlgorithm;
import org.districompute.core.execution.CancellationToken;
import org.districompute.core.execution.ExecutionContext;
import org.districompute.core.partition.PartitionBounds;
import org.districompute.core.partition.PartitionStrategyType;
import org.districompute.core.partition.Partitioners;
import org.districompute.core.partition.PartitioningOptions;
import org.districompute.core.partition.RangeBounds;
import org.districompute.core.resource.DataDependency;
import org.districompute.core.resource.ParallelismProfile;
import org.districompute.core.resource.WorkloadProfile;
import org.districompute.core.result.ResultSummary;
import org.districompute.core.serialization.PayloadCodec;
import org.districompute.core.validation.VerificationKind;
import org.districompute.core.validation.VerificationReport;
import org.districompute.core.validation.Violation;
import org.districompute.program.runner.ProgramBundle;
import org.districompute.program.runner.ProgramLauncher;

/**
 * {@code program.variant}: one algorithm ({@code @Variant}) of a user's {@code Benchmark} at one problem size, in a
 * child JVM that warms it up once and then times it.
 * <ul>
 *   <li>{@code SEQUENTIAL_CPU}: on one thread;</li>
 *   <li>{@code MULTITHREADED_CPU}: on {@code threads} threads (a parallel variant's {@code Parallel}, or a
 *       distributed variant's slices on a pool);</li>
 *   <li>{@code DISTRIBUTED_CPU} with {@code slices > 0}: each slice of a distributed variant on a worker; the
 *       coordinator merges them with {@code combine} in another child JVM. Its time is the slowest slice plus the
 *       merge.</li>
 * </ul>
 * The result's digest is a digest of the value, so variants that compute the same answer have equal digests.
 */
public class ProgramVariantAlgorithm
        implements PartitionedAlgorithm<ProgramVariantAlgorithm.Job, ProgramVariantAlgorithm.Work,
                ProgramVariantAlgorithm.Part, ProgramVariantAlgorithm.Outcome> {

    /** Algorithm identifier. */
    public static final String ID = "program.variant";

    private static final AlgorithmDescriptor DESCRIPTOR = new AlgorithmDescriptor(AlgorithmId.of(ID),
            AlgorithmVersion.parse("1.0.0"), "Your program (algorithm variant)",
            "Runs one algorithm of your Benchmark at one size in a separate JVM (Program Lab).",
            AlgorithmCategory.NUMERICAL,
            List.of(ParameterSpec.integer("spec", "The registered program").range(1, (1L << 53) - 1).required()
                            .build(),
                    ParameterSpec.integer("variant", "Index of the variant").range(0, 255).required().build(),
                    ParameterSpec.integer("size", "Problem size n").range(1, Integer.MAX_VALUE).defaultValue(1000)
                            .build(),
                    ParameterSpec.integer("seed", "Seed of prepare(n, seed)").range(0, Long.MAX_VALUE)
                            .defaultValue(42).build(),
                    ParameterSpec.integer("threads", "Threads of the run").range(1, 1024).defaultValue(1).build(),
                    ParameterSpec.integer("slices", "Slices sent to workers (distributed variants), 0 for one run")
                            .range(0, 4096).defaultValue(0).build()),
            "value", "The variant produced a result (equality across variants is compared by the Program Lab)",
            List.of("Runs in a separate JVM with a memory cap and a time limit"));

    /**
     * A run to prepare.
     *
     * @param spec the program
     * @param variant the variant
     * @param size n
     * @param seed seed
     * @param threads threads
     * @param slices slices for workers, or 0
     */
    public record Job(ProgramSpec spec, ProgramSpec.VariantInfo variant, int size, long seed, int threads,
            int slices) {
    }

    /**
     * A run or a slice, as sent to a thread or a worker.
     *
     * @param specId the registered program, echoed back so the coordinator can merge slices
     * @param bundle encoded program
     * @param variant variant name
     * @param size n
     * @param seed seed
     * @param threads threads ({@code from < 0}) of a whole run
     * @param from slice start, or -1 for a whole run
     * @param to slice end
     * @param heapMb heap cap
     * @param timeoutSeconds time limit
     */
    public record Work(long specId, byte[] bundle, String variant, int size, long seed, int threads, long from,
            long to, int heapMb, int timeoutSeconds) {
    }

    /**
     * A whole run's result (digest) or a slice's (serialized value).
     *
     * @param specId the registered program
     * @param from slice start, or -1
     * @param digest the value's digest (whole runs)
     * @param preview a short rendering (whole runs)
     * @param slice the serialized slice result
     * @param programNanos time of the variant, measured in the child
     */
    public record Part(long specId, long from, String digest, String preview, byte[] slice, long programNanos) {
    }

    /**
     * The variant's result.
     *
     * @param digest digest of the value
     * @param preview short rendering
     * @param programNanos variant time (slowest slice plus merge for distributed runs)
     * @param slices slices used (0 for one run)
     * @param combineNanos the merge (distributed runs)
     */
    public record Outcome(String digest, String preview, long programNanos, int slices, long combineNanos) {
    }

    private static final PayloadCodec<Work> WORK = Wire.codec("program-variant-work/1", (w, out) -> {
        out.writeLong(w.specId());
        Wire.bytes(out, w.bundle());
        out.writeUTF(w.variant());
        out.writeInt(w.size());
        out.writeLong(w.seed());
        out.writeInt(w.threads());
        out.writeLong(w.from());
        out.writeLong(w.to());
        out.writeInt(w.heapMb());
        out.writeInt(w.timeoutSeconds());
    }, in -> new Work(in.readLong(), Wire.bytes(in), in.readUTF(), in.readInt(), in.readLong(), in.readInt(), in.readLong(),
            in.readLong(), in.readInt(), in.readInt()));

    private static final PayloadCodec<Part> PART = Wire.codec("program-variant-part/1", (p, out) -> {
        out.writeLong(p.specId());
        out.writeLong(p.from());
        Wire.text(out, p.digest());
        Wire.text(out, p.preview());
        Wire.bytes(out, p.slice());
        out.writeLong(p.programNanos());
    }, in -> new Part(in.readLong(), in.readLong(), Wire.text(in), Wire.text(in), Wire.bytes(in), in.readLong()));

    @Override
    public AlgorithmDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public List<Violation> validate(Parameters parameters) {
        Optional<ProgramSpec> spec = ProgramStore.find(parameters.getLong("spec"));
        if (spec.isEmpty()) {
            return List.of(Violation.ofParameter("spec", Violation.Codes.NOT_ALLOWED,
                    "is not a loaded program; start it from Your programs"));
        }
        int variant = parameters.getInt("variant");
        if (!"BENCHMARK".equals(spec.get().kind()) || variant >= spec.get().variants().size()) {
            return List.of(Violation.ofParameter("variant", Violation.Codes.ABOVE_MAXIMUM, "is not a variant of "
                    + "the program"));
        }
        if (parameters.getInt("slices") > 0 && !"DISTRIBUTED".equals(spec.get().variants().get(variant).kind())) {
            return List.of(Violation.ofParameter("slices", Violation.Codes.INCONSISTENT, "only distributed "
                    + "variants can be split into slices"));
        }
        return List.of();
    }

    @Override
    public WorkloadProfile analyze(Parameters parameters) {
        ProgramSpec spec = ProgramStore.require(parameters.getLong("spec"));
        long size = parameters.getLong("size");
        int slices = parameters.getInt("slices");
        return new WorkloadProfile(DESCRIPTOR.ref(), Map.of("size", size), size, "problem size n",
                "unknown (your algorithm)", spec.bundle().encode().length, 4096, 1L << 20,
                new ParallelismProfile(true, PartitionStrategyType.RANGE, Math.max(1, slices),
                        DataDependency.REDUCTION, "combine(parts) in a child JVM"));
    }

    @Override
    public Job prepareInput(Parameters parameters, ExecutionContext context) {
        ProgramSpec spec = ProgramStore.require(parameters.getLong("spec"));
        return new Job(spec, spec.variants().get(parameters.getInt("variant")), parameters.getInt("size"),
                parameters.getLong("seed"), parameters.getInt("threads"), parameters.getInt("slices"));
    }

    private static ProgramLauncher.Result launch(Work w, String mode, List<String> args, Map<String, byte[]> files,
            List<String> keep, CancellationToken cancellation) {
        ProgramLauncher.Result r = ProgramLauncher.run(new ProgramLauncher.Request(ProgramBundle.decode(w.bundle()),
                mode, args, null, w.heapMb(), w.timeoutSeconds(), false, List.of(), files), cancellation::isCancelled,
                keep);
        cancellation.throwIfCancelled();
        if (!r.ok()) {
            throw new IllegalStateException(w.variant() + " failed: " + r.failure());
        }
        return r;
    }

    static Part execute(Work w, CancellationToken cancellation) {
        if (w.from() < 0) {
            ProgramLauncher.Result r = launch(w, "variant", List.of(w.variant(), Integer.toString(w.size()),
                    Long.toString(w.seed()), Integer.toString(w.threads()), "1"), Map.of(), List.of(), cancellation);
            return new Part(w.specId(), -1, r.reply().getProperty("digest"), r.reply().getProperty("preview"), null,
                    r.programNanos());
        }
        ProgramLauncher.Result r = launch(w, "slice", List.of(w.variant(), Integer.toString(w.size()),
                Long.toString(w.seed()), Long.toString(w.from()), Long.toString(w.to()), "part.bin"), Map.of(),
                List.of("part.bin"), cancellation);
        byte[] slice = r.outputFiles().get("part.bin");
        if (slice == null) {
            throw new IllegalStateException(w.variant() + ": the slice wrote no result");
        }
        return new Part(w.specId(), w.from(), null, null, slice, r.programNanos());
    }

    private Work work(Job job, long from, long to) {
        ProgramSpec s = job.spec();
        return new Work(s.id(), s.bundle().encode(), job.variant().name(), job.size(), job.seed(), job.threads(),
                from, to, s.heapMb(), s.timeoutSeconds());
    }

    @Override
    public Outcome computeSequential(Job job, ExecutionContext context) {
        context.progress().start(1, "runs");
        Part part = execute(new Work(job.spec().id(), job.spec().bundle().encode(), job.variant().name(), job.size(), job.seed(), 1,
                -1, -1, job.spec().heapMb(), job.spec().timeoutSeconds()), context.cancellation());
        context.progress().advance(1);
        return new Outcome(part.digest(), part.preview(), part.programNanos(), 0, 0);
    }

    @Override
    public VerificationReport verify(Job job, Outcome outcome, ExecutionContext context) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("variant", job.variant().name());
        return outcome.digest() != null && outcome.digest().startsWith("sha256:")
                ? VerificationReport.passed("the variant returned a value", VerificationKind.STRUCTURAL,
                        "The variant returned a value; the Program Lab compares it with the other variants", details)
                : VerificationReport.failed("the variant returned a value", VerificationKind.STRUCTURAL,
                        "The variant returned no value", details);
    }

    @Override
    public ResultSummary summarize(Outcome outcome) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("programMs", outcome.programNanos() / 1e6);
        values.put("preview", outcome.preview() == null ? "" : outcome.preview());
        values.put("slices", outcome.slices());
        values.put("combineMs", outcome.combineNanos() / 1e6);
        return new ResultSummary("program-value", outcome.digest(), values);
    }

    @Override
    public PartitionStrategyType partitionStrategy() {
        return PartitionStrategyType.RANGE;
    }

    @Override
    public List<Violation> validatePartitioning(Parameters parameters, PartitioningOptions options) {
        return Partitioners.validateLinear(options);
    }

    @Override
    public List<PartitionBounds> plan(Parameters parameters, PartitioningOptions options, int defaultPartitions) {
        int slices = parameters.getInt("slices");
        if (slices == 0) {
            return List.of(new RangeBounds(0, 1));
        }
        return List.copyOf(Partitioners.equalRanges(0, parameters.getInt("size"), slices));
    }

    @Override
    public String workUnit() {
        return "runs";
    }

    @Override
    public long workUnits(PartitionBounds bounds) {
        return 1;
    }

    @Override
    public Work extract(Job job, PartitionBounds bounds) {
        RangeBounds r = (RangeBounds) bounds;
        return job.slices() == 0 ? work(job, -1, -1) : work(job, r.start(), r.endExclusive());
    }

    @Override
    public Part computePartition(Work work, ExecutionContext context) {
        ProgramProvider.requireAllowed();
        Part part = execute(work, context.cancellation());
        context.progress().advance(1);
        return part;
    }

    @Override
    public String partialResultType() {
        return "program-variant-part";
    }

    @Override
    public Optional<String> partialProblem(PartitionBounds bounds, Part partial) {
        if (partial.from() < 0) {
            return partial.digest() == null ? Optional.of("no digest") : Optional.empty();
        }
        long start = ((RangeBounds) bounds).start();
        if (partial.from() != start) {
            return Optional.of("part of slice " + partial.from() + " for partition starting at " + start);
        }
        return partial.slice() == null ? Optional.of("no slice result") : Optional.empty();
    }

    @Override
    public Outcome aggregate(List<PartitionBounds> plan, List<Part> partials, ExecutionContext context) {
        if (partials.size() == 1 && partials.get(0).from() < 0) {
            Part p = partials.get(0);
            return new Outcome(p.digest(), p.preview(), p.programNanos(), 0, 0);
        }
        // Merge the slices on the coordinator, in a child JVM of its own: combine(parts) is the user's code too.
        ProgramSpec spec = ProgramStore.require(partials.get(0).specId());
        Map<String, byte[]> files = new LinkedHashMap<>();
        List<String> args = new ArrayList<>(List.of("0"));
        long slowest = 0;
        for (int i = 0; i < partials.size(); i++) {
            files.put("part" + i + ".bin", partials.get(i).slice());
            args.add("part" + i + ".bin");
            slowest = Math.max(slowest, partials.get(i).programNanos());
        }
        Work merge = new Work(spec.id(), spec.bundle().encode(), "combine", 0, 0, 1, -1, -1, spec.heapMb(),
                spec.timeoutSeconds());
        ProgramLauncher.Result r = launch(merge, "combine", args, files, List.of(), context.cancellation());
        long combine = r.programNanos();
        return new Outcome(r.reply().getProperty("digest"), r.reply().getProperty("preview"), slowest + combine,
                partials.size(), combine);
    }

    @Override
    public PayloadCodec<Work> workCodec() {
        return WORK;
    }

    @Override
    public PayloadCodec<Part> partialCodec() {
        return PART;
    }
}
