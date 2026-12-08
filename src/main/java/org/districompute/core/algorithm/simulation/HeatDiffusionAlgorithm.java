package org.districompute.core.algorithm.simulation;

import java.util.ArrayList;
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
import org.districompute.core.algorithm.matrix.Matrix;
import org.districompute.core.algorithm.matrix.MatrixBlock;
import org.districompute.core.algorithm.support.CounterRandom;
import org.districompute.core.algorithm.support.Sizes;
import org.districompute.core.execution.ExecutionContext;
import org.districompute.core.partition.BlockBounds;
import org.districompute.core.partition.PartitionBounds;
import org.districompute.core.partition.PartitionStrategyType;
import org.districompute.core.partition.Partitioners;
import org.districompute.core.partition.PartitioningOptions;
import org.districompute.core.resource.DataDependency;
import org.districompute.core.resource.ParallelismProfile;
import org.districompute.core.resource.WorkloadProfile;
import org.districompute.core.result.DigestBuilder;
import org.districompute.core.result.ResultSummary;
import org.districompute.core.serialization.PayloadCodec;
import org.districompute.core.validation.VerificationKind;
import org.districompute.core.validation.VerificationReport;

/**
 * {@code simulation.heat-diffusion}: explicit finite-difference simulation of heat spreading over a square plate
 * ({@link HeatProblem}). The result is the plate's temperature field after the last step, as a matrix.
 *
 * <p>Partitions are blocks of the plate (row bands, or 2-D blocks). Each evolves its block with a halo of
 * {@code steps} cells, a "ghost zone" that replaces the per-step halo exchange of a message-passing code: no
 * communication during the run, at the price of recomputing the halo. Sequential, multithreaded and distributed
 * runs give bitwise identical fields.
 *
 * <p>Verification recomputes sampled cells independently from the initial plate (each from its own dependency cone)
 * and compares them bit for bit, and checks the maximum principle (every temperature within [0, 100]) over the
 * whole field.
 */
public class HeatDiffusionAlgorithm implements PartitionedAlgorithm<HeatProblem, HeatWork, MatrixBlock, Matrix> {

    /** Algorithm identifier. */
    public static final String ID = "simulation.heat-diffusion";
    /** Largest plate side. */
    public static final int MAX_SIZE = 4096;
    /** Most time steps (the verification cost grows with steps³). */
    public static final int MAX_STEPS = 500;

    /** Budget of cell updates spent on recomputing sampled cells. */
    private static final double VERIFICATION_BUDGET = 1.5e8;
    private static final long VERIFICATION_SEED = 0x4EA7L;

    private static final Complexity COMPLEXITY = Complexity.of("side of the square plate (n × n cells)", "size",
            ComplexityClass.QUADRATIC, ComplexityClass.QUADRATIC,
            "For a fixed number of steps: each step updates every cell once; space: two n × n buffers",
            64L, 128L, 256L, 384L, 512L, 768L);

    private static final AlgorithmDescriptor DESCRIPTOR = buildDescriptor().withComplexity(COMPLEXITY);

    private static AlgorithmDescriptor buildDescriptor() {
        List<ParameterSpec> parameters = new ArrayList<>();
        parameters.add(ParameterSpec.integer("size", "Cells per side of the square plate")
                .range(3, MAX_SIZE).defaultValue(512).unit("cells").build());
        parameters.add(ParameterSpec.integer("steps", "Time steps to simulate")
                .range(1, MAX_STEPS).defaultValue(100).unit("steps").build());
        parameters.add(ParameterSpec.decimal("alpha", "Diffusion number κ·Δt/Δx² (stable up to 0.25)")
                .range(0.01, 0.25).defaultValue(0.2).build());
        return new AlgorithmDescriptor(AlgorithmId.of(ID), AlgorithmVersion.parse("1.0.0"), "Heat diffusion (2-D)",
                "Simulates heat spreading over a square plate with cold edges, by explicit finite differences, and "
                        + "returns the temperature field.",
                AlgorithmCategory.SIMULATION, parameters, "matrix",
                "Independent recomputation of sampled cells from the initial plate, compared bit for bit, and the "
                        + "maximum principle checked on every cell",
                List.of("Explicit scheme: stable only for alpha ≤ 0.25",
                        "Generated initial temperatures (two hot squares); edges held at 0",
                        "Partitions recompute a halo of `steps` cells, so many small partitions waste work",
                        "At most " + MAX_STEPS + " steps"));
    }

    @Override
    public AlgorithmDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public WorkloadProfile analyze(Parameters parameters) {
        long n = parameters.getLong("size");
        long steps = parameters.getLong("steps");
        long cells = n * n;
        Map<String, Long> dimensions = new LinkedHashMap<>();
        dimensions.put("size", n);
        dimensions.put("steps", steps);
        long field = Sizes.wordBytes(cells);
        return new WorkloadProfile(DESCRIPTOR.ref(), dimensions, 6.0 * cells * steps, "floating-point operations",
                "O(n²·steps)", 64, field, Sizes.saturatedSum(field, field, field), new ParallelismProfile(true,
                        PartitionStrategyType.BLOCK_2D, Math.max(1, n / Math.max(1, steps)), DataDependency.ITERATIVE,
                        "O(n²): copy blocks into the field; each block recomputes a halo of `steps` cells"));
    }

    @Override
    public HeatProblem prepareInput(Parameters parameters, ExecutionContext context) {
        return new HeatProblem(parameters.getInt("size"), parameters.getInt("steps"),
                parameters.getDouble("alpha"));
    }

    @Override
    public Matrix computeSequential(HeatProblem problem, ExecutionContext context) {
        context.progress().start(problem.steps(), "steps");
        int n = problem.size();
        return new Matrix(n, n, problem.evolve(0, n, 0, n, context.cancellation(), context.progress()::advance));
    }

    @Override
    public VerificationReport verify(HeatProblem problem, Matrix result, ExecutionContext context) {
        String method = "independent recomputation of sampled cells and the maximum principle";
        int n = problem.size();
        Map<String, Object> details = new LinkedHashMap<>();
        if (result.rows() != n || result.cols() != n) {
            details.put("expected", n + "x" + n);
            return VerificationReport.failed(method, VerificationKind.EXACT_RECOMPUTATION,
                    "The field is " + result.rows() + "x" + result.cols(), details);
        }
        double[] field = result.data();
        for (int k = 0; k < field.length; k++) {
            double value = field[k];
            if (!(value >= 0 && value <= HeatProblem.MAX_TEMPERATURE)) {
                details.put("row", k / n);
                details.put("col", k % n);
                details.put("value", Double.isFinite(value) ? value : String.valueOf(value));
                return VerificationReport.failed(method, VerificationKind.EXACT_RECOMPUTATION,
                        "A temperature lies outside [0, 100], which the maximum principle forbids", details);
            }
        }
        long t = problem.steps();
        double cone = (double) (2 * t + 1) * (2 * t + 1) * t;
        int samples = (int) Math.max(3, Math.min(32, VERIFICATION_BUDGET / cone));
        int mismatches = 0;
        for (int s = 0; s < samples; s++) {
            context.cancellation().throwIfCancelled();
            int row = s == 0 ? n / 2 : CounterRandom.boundedAt(VERIFICATION_SEED, 1, s, n);
            int col = s == 0 ? n / 2 : CounterRandom.boundedAt(VERIFICATION_SEED, 2, s, n);
            double expected = problem.evolve(row, row + 1, col, col + 1, context.cancellation(), null)[0];
            if (Double.doubleToRawLongBits(expected) != Double.doubleToRawLongBits(field[row * n + col])) {
                if (mismatches == 0) {
                    details.put("firstMismatchRow", row);
                    details.put("firstMismatchCol", col);
                    details.put("expected", expected);
                    details.put("actual", field[row * n + col]);
                }
                mismatches++;
            }
        }
        details.put("cellsRecomputed", samples);
        details.put("mismatches", mismatches);
        if (mismatches == 0) {
            return VerificationReport.passed(method, VerificationKind.EXACT_RECOMPUTATION, samples
                    + " sampled cells equal their independent recomputation bit for bit; every cell is within "
                    + "[0, 100]", details);
        }
        return VerificationReport.failed(method, VerificationKind.EXACT_RECOMPUTATION, mismatches + " of " + samples
                + " sampled cells differ from their recomputation", details);
    }

    @Override
    public ResultSummary summarize(Matrix result) {
        int n = result.rows();
        double[] field = result.data();
        double total = 0;
        double hottest = 0;
        for (double value : field) {
            total += value;
            hottest = Math.max(hottest, value);
        }
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("size", n);
        values.put("totalHeat", total);
        values.put("maxTemperature", hottest);
        values.put("centerTemperature", field[(n / 2) * n + n / 2]);
        return new ResultSummary("temperature-field",
                new DigestBuilder("temperature-field").putLong(n).putDoubles(field, 0, field.length).finish(), values);
    }

    @Override
    public PartitionStrategyType partitionStrategy() {
        return PartitionStrategyType.BLOCK_2D;
    }

    @Override
    public List<org.districompute.core.validation.Violation> validatePartitioning(Parameters parameters,
            PartitioningOptions options) {
        return Partitioners.validateBlocks(options);
    }

    @Override
    public List<PartitionBounds> plan(Parameters parameters, PartitioningOptions options, int defaultPartitions) {
        int n = parameters.getInt("size");
        int steps = parameters.getInt("steps");
        // Bands thinner than the halo mostly recompute their neighbours' cells.
        int worthwhile = (int) Math.max(1, Math.min(defaultPartitions, n / Math.max(4L, steps)));
        return List.copyOf(Partitioners.planBlocks(n, n, options, worthwhile));
    }

    @Override
    public String workUnit() {
        return "cells";
    }

    @Override
    public long workUnits(PartitionBounds bounds) {
        return bounds.elementCount();
    }

    @Override
    public HeatWork extract(HeatProblem problem, PartitionBounds bounds) {
        return new HeatWork(problem, (BlockBounds) bounds);
    }

    @Override
    public MatrixBlock computePartition(HeatWork work, ExecutionContext context) {
        BlockBounds b = work.block();
        double[] values = work.problem().evolve(b.rowStart(), b.rowEnd(), b.colStart(), b.colEnd(),
                context.cancellation(), null);
        context.progress().advance(b.elementCount());
        return new MatrixBlock(b.rowStart(), b.colStart(), new Matrix(b.rows(), b.cols(), values));
    }

    @Override
    public String partialResultType() {
        return "matrix-block";
    }

    @Override
    public Optional<String> partialProblem(PartitionBounds bounds, MatrixBlock partial) {
        return MatrixBlock.problem(bounds, partial);
    }

    @Override
    public Matrix aggregate(List<PartitionBounds> plan, List<MatrixBlock> partials, ExecutionContext context) {
        return MatrixBlock.assemble(plan, partials, context.cancellation());
    }

    @Override
    public PayloadCodec<HeatWork> workCodec() {
        return HeatWork.CODEC;
    }

    @Override
    public PayloadCodec<MatrixBlock> partialCodec() {
        return MatrixBlock.CODEC;
    }
}
