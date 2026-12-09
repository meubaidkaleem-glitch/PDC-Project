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
import org.districompute.program.runner.ResultDigest;

/**
 * {@code program.main}: runs a user's ordinary Java program ({@code main(String[])}) once per input set, each run in
 * its own child JVM, and captures its output. The execution mode decides how:
 * <ul>
 *   <li>{@code SEQUENTIAL_CPU}: the runs one after another, each pinned to one CPU core ("serial");</li>
 *   <li>{@code MULTITHREADED_CPU}: each run on all cores, input sets at the same time;</li>
 *   <li>{@code DISTRIBUTED_CPU}: each input set on a worker, which receives the compiled program.</li>
 * </ul>
 * The {@code gc} parameter picks the child JVM's garbage collector. Verification: every run exited normally.
 */
public class ProgramMainAlgorithm
        implements PartitionedAlgorithm<ProgramMainAlgorithm.Job, ProgramMainAlgorithm.Work, ProgramMainAlgorithm.Run,
                ProgramMainAlgorithm.Outcome> {

    /** Algorithm identifier. */
    public static final String ID = "program.main";

    /** JVM options per {@code gc} choice. */
    static final Map<String, List<String>> GC = Map.of("DEFAULT", List.of(), "SERIAL", List.of("-XX:+UseSerialGC"),
            "PARALLEL", List.of("-XX:+UseParallelGC"), "G1", List.of("-XX:+UseG1GC"));

    private static final AlgorithmDescriptor DESCRIPTOR = new AlgorithmDescriptor(AlgorithmId.of(ID),
            AlgorithmVersion.parse("1.0.0"), "Your program (main)",
            "Runs your Java program in a separate JVM and captures its output (Program Lab).",
            AlgorithmCategory.NUMERICAL,
            List.of(ParameterSpec.integer("spec", "The registered program").range(1, (1L << 53) - 1).required()
                            .build(),
                    ParameterSpec.choice("gc", "Garbage collector of the program's JVM",
                            List.of("DEFAULT", "SERIAL", "PARALLEL", "G1")).defaultValue("DEFAULT").build()),
            "output", "Every run of the program exited normally (exit code 0, within the time limit)",
            List.of("Runs in a separate JVM with a memory cap and a time limit",
                    "Only computation-only parts of the JDK are available to programs"));

    /**
     * A program to run.
     *
     * @param spec the program
     * @param gc garbage collector choice
     */
    public record Job(ProgramSpec spec, String gc) {
    }

    /**
     * One run, as sent to a thread or a worker.
     *
     * @param bundle the encoded program
     * @param set index of the input set
     * @param args its arguments
     * @param stdin standard input
     * @param heapMb heap cap
     * @param timeoutSeconds time limit
     * @param gc garbage collector choice
     */
    public record Work(byte[] bundle, int set, List<String> args, String stdin, int heapMb, int timeoutSeconds,
            String gc) {
    }

    /**
     * What one run did.
     *
     * @param set input set
     * @param exitCode exit code
     * @param timedOut whether the time limit stopped it
     * @param programNanos time of {@code main} and its threads, measured in the child
     * @param wallNanos time of the child JVM, start-up included
     * @param stdout its standard output
     * @param stderr its standard error
     * @param pinned whether it ran pinned to one core
     * @param failure why it failed, or {@code null}
     */
    public record Run(int set, int exitCode, boolean timedOut, long programNanos, long wallNanos, String stdout,
            String stderr, boolean pinned, String failure) {
    }

    /**
     * All runs, in input-set order.
     *
     * @param runs the runs
     */
    public record Outcome(List<Run> runs) {
    }

    private static final PayloadCodec<Work> WORK = Wire.codec("program-main-work/1", (w, out) -> {
        Wire.bytes(out, w.bundle());
        out.writeInt(w.set());
        out.writeInt(w.args().size());
        for (String a : w.args()) {
            Wire.text(out, a);
        }
        Wire.text(out, w.stdin());
        out.writeInt(w.heapMb());
        out.writeInt(w.timeoutSeconds());
        out.writeUTF(w.gc());
    }, in -> {
        byte[] bundle = Wire.bytes(in);
        int set = in.readInt();
        int count = in.readInt();
        if (count < 0 || count > 1000) {
            throw new java.io.IOException("too many arguments");
        }
        List<String> args = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            args.add(Wire.text(in));
        }
        return new Work(bundle, set, args, Wire.text(in), in.readInt(), in.readInt(), in.readUTF());
    });

    private static final PayloadCodec<Run> RUN = Wire.codec("program-main-run/1", (r, out) -> {
        out.writeInt(r.set());
        out.writeInt(r.exitCode());
        out.writeBoolean(r.timedOut());
        out.writeLong(r.programNanos());
        out.writeLong(r.wallNanos());
        Wire.text(out, r.stdout());
        Wire.text(out, r.stderr());
        out.writeBoolean(r.pinned());
        Wire.text(out, r.failure());
    }, in -> new Run(in.readInt(), in.readInt(), in.readBoolean(), in.readLong(), in.readLong(), Wire.text(in),
            Wire.text(in), in.readBoolean(), Wire.text(in)));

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
        if (!"MAIN".equals(spec.get().kind())) {
            return List.of(Violation.ofParameter("spec", Violation.Codes.INCONSISTENT, "is not a main() program"));
        }
        return List.of();
    }

    @Override
    public WorkloadProfile analyze(Parameters parameters) {
        ProgramSpec spec = ProgramStore.require(parameters.getLong("spec"));
        int sets = spec.inputSets().size();
        return new WorkloadProfile(DESCRIPTOR.ref(), Map.of("inputSets", (long) sets), sets, "program runs",
                "unknown (your program)", spec.bundle().encode().length, 4096, 1L << 20,
                new ParallelismProfile(true, PartitionStrategyType.RANGE, sets, DataDependency.NONE,
                        "O(sets): collect each run's output"));
    }

    @Override
    public Job prepareInput(Parameters parameters, ExecutionContext context) {
        return new Job(ProgramStore.require(parameters.getLong("spec")), parameters.getString("gc"));
    }

    static Run execute(Work work, boolean pinned, CancellationToken cancellation) {
        ProgramLauncher.Result r = ProgramLauncher.run(new ProgramLauncher.Request(ProgramBundle.decode(work.bundle()),
                "main", work.args(), work.stdin(), work.heapMb(), work.timeoutSeconds(), pinned,
                GC.getOrDefault(work.gc(), List.of()), Map.of()), cancellation::isCancelled, List.of());
        cancellation.throwIfCancelled();
        return new Run(work.set(), r.exitCode(), r.timedOut(), r.programNanos(), r.wallNanos(), r.stdout(),
                r.stderr(), r.pinned(), r.ok() && r.exitCode() == 0 ? null : r.failure());
    }

    private Work work(Job job, int set) {
        ProgramSpec s = job.spec();
        return new Work(s.bundle().encode(), set, s.inputSets().get(set), s.stdin(), s.heapMb(), s.timeoutSeconds(),
                job.gc());
    }

    @Override
    public Outcome computeSequential(Job job, ExecutionContext context) {
        int sets = job.spec().inputSets().size();
        context.progress().start(sets, "runs");
        List<Run> runs = new ArrayList<>();
        for (int i = 0; i < sets; i++) {
            runs.add(execute(work(job, i), true, context.cancellation()));
            context.progress().advance(1);
        }
        return new Outcome(runs);
    }

    @Override
    public VerificationReport verify(Job job, Outcome outcome, ExecutionContext context) {
        String method = "every run exited normally";
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("runs", outcome.runs().size());
        for (Run r : outcome.runs()) {
            if (r.failure() != null || r.exitCode() != 0) {
                details.put("set", r.set() + 1);
                details.put("exitCode", r.exitCode());
                String tail = r.stderr().length() > 1500 ? r.stderr().substring(r.stderr().length() - 1500)
                        : r.stderr();
                details.put("stderr", tail);
                return VerificationReport.failed(method, VerificationKind.STRUCTURAL, "Input set " + (r.set() + 1)
                        + ": " + (r.failure() == null ? "exit code " + r.exitCode() : r.failure()), details);
            }
        }
        if (outcome.runs().size() != job.spec().inputSets().size()) {
            return VerificationReport.failed(method, VerificationKind.STRUCTURAL, "Runs are missing", details);
        }
        return VerificationReport.passed(method, VerificationKind.STRUCTURAL,
                outcome.runs().size() + " run(s) exited with code 0", details);
    }

    @Override
    public ResultSummary summarize(Outcome outcome) {
        List<String> outputs = outcome.runs().stream().map(Run::stdout).toList();
        long total = outcome.runs().stream().mapToLong(r -> Math.max(0, r.programNanos())).sum();
        long max = outcome.runs().stream().mapToLong(r -> Math.max(0, r.programNanos())).max().orElse(0);
        long wallMax = outcome.runs().stream().mapToLong(Run::wallNanos).max().orElse(0);
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("runs", outcome.runs().size());
        values.put("programMsTotal", total / 1e6);
        values.put("programMsMax", max / 1e6);
        values.put("jvmWallMsMax", wallMax / 1e6);
        values.put("pinned", outcome.runs().stream().allMatch(Run::pinned));
        String first = outcome.runs().isEmpty() ? "" : outcome.runs().get(0).stdout();
        values.put("outputPreview", first.length() > 2000 ? first.substring(0, 2000) + "…" : first);
        values.put("outputDigests", String.join(",", outputs.stream().map(ResultDigest::ofText).toList()));
        return new ResultSummary("program-output", ResultDigest.of(outputs), values);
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
        int sets = ProgramStore.require(parameters.getLong("spec")).inputSets().size();
        return List.copyOf(Partitioners.equalRanges(0, sets, sets));
    }

    @Override
    public String workUnit() {
        return "runs";
    }

    @Override
    public long workUnits(PartitionBounds bounds) {
        return bounds.elementCount();
    }

    @Override
    public Work extract(Job job, PartitionBounds bounds) {
        return work(job, Math.toIntExact(((RangeBounds) bounds).start()));
    }

    @Override
    public Run computePartition(Work work, ExecutionContext context) {
        ProgramProvider.requireAllowed();
        Run run = execute(work, false, context.cancellation());
        context.progress().advance(1);
        return run;
    }

    @Override
    public String partialResultType() {
        return "program-run";
    }

    @Override
    public Optional<String> partialProblem(PartitionBounds bounds, Run partial) {
        return partial.set() == ((RangeBounds) bounds).start() ? Optional.empty()
                : Optional.of("run of set " + partial.set() + " for partition " + bounds);
    }

    @Override
    public Outcome aggregate(List<PartitionBounds> plan, List<Run> partials, ExecutionContext context) {
        return new Outcome(List.copyOf(partials));
    }

    @Override
    public PayloadCodec<Work> workCodec() {
        return WORK;
    }

    @Override
    public PayloadCodec<Run> partialCodec() {
        return RUN;
    }
}
