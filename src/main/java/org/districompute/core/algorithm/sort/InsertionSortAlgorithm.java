package org.districompute.core.algorithm.sort;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.districompute.core.algorithm.AlgorithmCategory;
import org.districompute.core.algorithm.AlgorithmDescriptor;
import org.districompute.core.algorithm.AlgorithmId;
import org.districompute.core.algorithm.AlgorithmVersion;
import org.districompute.core.algorithm.ComputeAlgorithm;
import org.districompute.core.algorithm.Complexity;
import org.districompute.core.algorithm.ComplexityClass;
import org.districompute.core.algorithm.ParameterSpec;
import org.districompute.core.algorithm.Parameters;
import org.districompute.core.algorithm.support.Sizes;
import org.districompute.core.execution.ExecutionContext;
import org.districompute.core.resource.DataDependency;
import org.districompute.core.resource.ParallelismProfile;
import org.districompute.core.resource.WorkloadProfile;
import org.districompute.core.result.ResultSummary;
import org.districompute.core.validation.VerificationReport;
import org.districompute.core.validation.Violation;

/**
 * {@code sort.insertion}: straight insertion sort, a quadratic baseline for comparing growth with
 * {@code sort.merge}. It runs sequentially only (each insertion depends on the sorted prefix before it). It takes
 * the same inputs as {@code sort.merge} and produces the same result, so the two can be compared on identical data;
 * verification and summary are shared with it.
 */
public class InsertionSortAlgorithm implements ComputeAlgorithm<long[], long[]> {

    /** Algorithm identifier. */
    public static final String ID = "sort.insertion";

    /** Largest generated input: about 10^10 comparisons on average, minutes on one core. */
    public static final long MAX_SIZE = 200_000L;

    private static final Complexity COMPLEXITY = Complexity.of("number of elements", "size",
            ComplexityClass.QUADRATIC, ComplexityClass.LINEAR,
            "Average case of uniform data (about n²/4 comparisons and moves); sorted input is linear. "
                    + "Space: the sorted copy of n elements",
            4_000L, 8_000L, 16_000L, 32_000L, 64_000L);

    private static final MergeSortAlgorithm MERGE_SORT = new MergeSortAlgorithm();

    private static final AlgorithmDescriptor DESCRIPTOR = new AlgorithmDescriptor(
            AlgorithmId.of(ID), AlgorithmVersion.parse("1.0.0"), "Insertion sort",
            "Sorts 64-bit signed integers in ascending order by straight insertion (quadratic baseline).",
            AlgorithmCategory.SORTING,
            List.of(
                    ParameterSpec.choice("input", "Where the values come from", List.of("GENERATED", "INLINE"))
                            .defaultValue("GENERATED").build(),
                    ParameterSpec.integer("size", "Number of generated values (input = GENERATED)")
                            .range(0, MAX_SIZE).defaultValue(20_000).unit("elements").build(),
                    ParameterSpec.choice("distribution", "Distribution of generated values (input = GENERATED)",
                            Arrays.stream(SortDistribution.values()).map(Enum::name).toList())
                            .defaultValue("UNIFORM").build(),
                    ParameterSpec.integer("seed", "Generator seed (input = GENERATED)")
                            .range(0, Long.MAX_VALUE).defaultValue(42).build(),
                    ParameterSpec.integerArray("values", "Values to sort (input = INLINE)")
                            .length(0, (int) MAX_SIZE).build()),
            "long-array",
            "As for sort.merge: output is checked to be non-decreasing and to be a permutation of the input",
            List.of("Sequential only: each insertion depends on the sorted prefix",
                    "Quadratic: generated inputs are limited to 200,000 elements",
                    "Elements are 64-bit signed integers only"))
            .withComplexity(COMPLEXITY);

    @Override
    public AlgorithmDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public List<Violation> validate(Parameters parameters) {
        return MERGE_SORT.validate(parameters);
    }

    @Override
    public WorkloadProfile analyze(Parameters parameters) {
        long n = "INLINE".equals(parameters.getString("input"))
                ? parameters.getLongArray("values").length : parameters.getLong("size");
        long bytes = Sizes.wordBytes(n);
        return new WorkloadProfile(DESCRIPTOR.ref(), Map.of("size", n), n * (double) n / 4,
                "comparisons (average case)", "O(n²)", bytes, bytes, Sizes.saturatedProduct(bytes, 2),
                ParallelismProfile.sequentialOnly(DataDependency.ITERATIVE));
    }

    @Override
    public long[] prepareInput(Parameters parameters, ExecutionContext context) {
        return MERGE_SORT.prepareInput(parameters, context);
    }

    @Override
    public long[] computeSequential(long[] input, ExecutionContext context) {
        long[] values = input.clone();
        context.progress().start(values.length, "elements");
        for (int i = 1; i < values.length; i++) {
            if ((i & 1023) == 0) {
                context.cancellation().throwIfCancelled();
                context.progress().advance(1024);
            }
            long value = values[i];
            int j = i - 1;
            while (j >= 0 && values[j] > value) {
                values[j + 1] = values[j];
                j--;
            }
            values[j + 1] = value;
        }
        return values;
    }

    @Override
    public VerificationReport verify(long[] input, long[] result, ExecutionContext context) {
        return MergeSortAlgorithm.verifySorted(input, result);
    }

    @Override
    public ResultSummary summarize(long[] result) {
        return MERGE_SORT.summarize(result);
    }
}
