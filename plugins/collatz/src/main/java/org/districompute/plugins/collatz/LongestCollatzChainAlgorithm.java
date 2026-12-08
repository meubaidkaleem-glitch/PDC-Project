package org.districompute.plugins.collatz;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.districompute.core.algorithm.AlgorithmCategory;
import org.districompute.core.algorithm.AlgorithmDescriptor;
import org.districompute.core.algorithm.AlgorithmId;
import org.districompute.core.algorithm.AlgorithmVersion;
import org.districompute.core.algorithm.Complexity;
import org.districompute.core.algorithm.ComplexityClass;
import org.districompute.core.algorithm.ParameterSpec;
import org.districompute.core.algorithm.Parameters;
import org.districompute.core.algorithm.PartitionedAlgorithm;
import org.districompute.core.algorithm.support.CounterRandom;
import org.districompute.core.algorithm.support.NumericPayload;
import org.districompute.core.execution.ExecutionContext;
import org.districompute.core.partition.PartitionBounds;
import org.districompute.core.partition.PartitionStrategyType;
import org.districompute.core.partition.Partitioners;
import org.districompute.core.partition.PartitioningOptions;
import org.districompute.core.partition.RangeBounds;
import org.districompute.core.resource.DataDependency;
import org.districompute.core.resource.ParallelismProfile;
import org.districompute.core.resource.WorkloadProfile;
import org.districompute.core.result.DigestBuilder;
import org.districompute.core.result.ResultSummary;
import org.districompute.core.serialization.PayloadCodec;
import org.districompute.core.validation.VerificationKind;
import org.districompute.core.validation.VerificationReport;
import org.districompute.core.validation.Violation;

/**
 * {@code custom.collatz}: the starting number in {@code [1, limit]} with the longest Collatz chain
 * ({@code n → n/2} if even, {@code 3n + 1} if odd, until 1), ties going to the smaller number. An embarrassingly
 * parallel search with a max-reduction, and the example of how a plug-in adds an algorithm with every execution
 * mode: implementing {@link PartitionedAlgorithm} is all it takes.
 *
 * <p>Verification recomputes the winner's chain exactly and checks that 4,096 sampled numbers have chains no
 * longer than it (a probabilistic check that the maximum was not missed).
 */
public class LongestCollatzChainAlgorithm
        implements PartitionedAlgorithm<Long, LongestCollatzChainAlgorithm.Range, LongestCollatzChainAlgorithm.Best,
                LongestCollatzChainAlgorithm.Best> {

    /** Algorithm identifier. */
    public static final String ID = "custom.collatz";
    /** Largest limit. */
    public static final long MAX_LIMIT = 2_000_000_000L;

    private static final long MIN_PARTITION = 1L << 16;
    private static final int SAMPLES = 4096;

    /**
     * Numbers {@code [first, end)} to search.
     *
     * @param first first number
     * @param end number after the last
     */
    public record Range(long first, long end) {
    }

    /**
     * The longest chain found.
     *
     * @param start its starting number
     * @param steps its length in steps (0 for 1)
     */
    public record Best(long start, long steps) {

        /** The better of two results: longer chain, then smaller start. */
        Best max(Best other) {
            if (other.steps > steps || other.steps == steps && other.start < start) {
                return other;
            }
            return this;
        }
    }

    private static final PayloadCodec<Range> RANGE_CODEC = NumericPayload.codec("collatz-range/1",
            r -> new NumericPayload(new long[] {r.first(), r.end()}, new double[0]),
            p -> new Range(p.integers()[0], p.integers()[1]));

    private static final PayloadCodec<Best> BEST_CODEC = NumericPayload.codec("collatz-best/1",
            b -> new NumericPayload(new long[] {b.start(), b.steps()}, new double[0]),
            p -> new Best(p.integers()[0], p.integers()[1]));

    private static final AlgorithmDescriptor DESCRIPTOR = new AlgorithmDescriptor(AlgorithmId.of(ID),
            AlgorithmVersion.parse("1.0.0"), "Longest Collatz chain (plug-in)",
            "Finds the starting number up to a limit whose Collatz sequence (n/2 or 3n+1) takes the most steps to "
                    + "reach 1. Provided by the example plug-in, not by DistriCompute-Core.",
            AlgorithmCategory.NUMBER_THEORY,
            List.of(ParameterSpec.integer("limit", "Search the numbers 1 to limit")
                    .range(1, MAX_LIMIT).defaultValue(5_000_000).unit("numbers").build()),
            "estimate",
            "The winner's chain recomputed exactly; " + SAMPLES + " sampled numbers checked to be no longer",
            List.of("64-bit arithmetic; chains of numbers up to 2·10⁹ stay far below the overflow",
                    "Example plug-in: also install it on workers that should run it"))
            .withComplexity(Complexity.of("upper limit", "limit", ComplexityClass.N_LOG_N, ComplexityClass.CONSTANT,
                    "Average chain length grows like log n; constant extra space",
                    250_000L, 500_000L, 1_000_000L, 2_000_000L, 4_000_000L));

    /**
     * Steps of the Collatz chain of {@code n}.
     *
     * @param n starting number, at least 1
     * @return steps to reach 1
     */
    static long steps(long n) {
        long steps = 0;
        long value = n;
        while (value != 1) {
            value = (value & 1) == 0 ? value >>> 1 : 3 * value + 1;
            steps++;
        }
        return steps;
    }

    private static Best search(long first, long end, ExecutionContext context) {
        Best best = new Best(first, steps(first));
        for (long n = first + 1; n < end; n++) {
            if (((n - first) & 0xFFFF) == 0) {
                context.cancellation().throwIfCancelled();
                context.progress().advance(0x10000);
            }
            long s = steps(n);
            if (s > best.steps()) {
                best = new Best(n, s);
            }
        }
        return best;
    }

    @Override
    public AlgorithmDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public WorkloadProfile analyze(Parameters parameters) {
        long limit = parameters.getLong("limit");
        double meanSteps = 10.0 * Math.log(Math.max(2, limit));
        return new WorkloadProfile(DESCRIPTOR.ref(), Map.of("limit", limit), limit * meanSteps, "chain steps",
                "O(n log n)", 16, 16, 4096, new ParallelismProfile(true, PartitionStrategyType.RANGE,
                        Math.max(1, limit / MIN_PARTITION), DataDependency.REDUCTION, "O(p): the best of p partials"));
    }

    @Override
    public Long prepareInput(Parameters parameters, ExecutionContext context) {
        return parameters.getLong("limit");
    }

    @Override
    public Best computeSequential(Long limit, ExecutionContext context) {
        context.progress().start(limit, "numbers");
        return search(1, limit + 1, context);
    }

    @Override
    public VerificationReport verify(Long limit, Best result, ExecutionContext context) {
        String method = "exact recomputation of the winner and sampled upper-bound checks";
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("start", result.start());
        details.put("steps", result.steps());
        if (result.start() < 1 || result.start() > limit || steps(result.start()) != result.steps()) {
            return VerificationReport.failed(method, VerificationKind.EXACT_RECOMPUTATION,
                    "The reported chain does not match its recomputation", details);
        }
        for (int i = 0; i < SAMPLES; i++) {
            long n = 1 + (long) (CounterRandom.unitAt(0xC011A72L, 1, i) * limit);
            if (steps(Math.min(n, limit)) > result.steps()) {
                details.put("longerChainAt", n);
                return VerificationReport.failed(method, VerificationKind.PROBABILISTIC,
                        "A sampled number has a longer chain than the reported maximum", details);
            }
        }
        return VerificationReport.passed(method, VerificationKind.PROBABILISTIC, "The winner's chain of "
                + result.steps() + " steps is exact and no sampled number beats it", details);
    }

    @Override
    public ResultSummary summarize(Best result) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("start", result.start());
        values.put("steps", result.steps());
        return new ResultSummary("collatz-best", new DigestBuilder("collatz-best").putLong(result.start())
                .putLong(result.steps()).finish(), values);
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
        return List.copyOf(Partitioners.planLinear(1, parameters.getLong("limit") + 1, options, defaultPartitions,
                MIN_PARTITION));
    }

    @Override
    public String workUnit() {
        return "numbers";
    }

    @Override
    public long workUnits(PartitionBounds bounds) {
        return bounds.elementCount();
    }

    @Override
    public Range extract(Long limit, PartitionBounds bounds) {
        RangeBounds range = (RangeBounds) bounds;
        return new Range(range.start(), range.endExclusive());
    }

    @Override
    public Best computePartition(Range work, ExecutionContext context) {
        return search(work.first(), work.end(), context);
    }

    @Override
    public String partialResultType() {
        return "collatz-best";
    }

    @Override
    public Optional<String> partialProblem(PartitionBounds bounds, Best partial) {
        RangeBounds range = (RangeBounds) bounds;
        return partial.start() < range.start() || partial.start() >= range.endExclusive() || partial.steps() < 0
                ? Optional.of("the best number " + partial.start() + " is outside the partition")
                : Optional.empty();
    }

    @Override
    public Best aggregate(List<PartitionBounds> plan, List<Best> partials, ExecutionContext context) {
        Best best = partials.get(0);
        for (Best partial : partials) {
            best = best.max(partial);
        }
        return best;
    }

    @Override
    public PayloadCodec<Range> workCodec() {
        return RANGE_CODEC;
    }

    @Override
    public PayloadCodec<Best> partialCodec() {
        return BEST_CODEC;
    }
}
