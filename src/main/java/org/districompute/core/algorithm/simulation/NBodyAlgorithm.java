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
 * {@code simulation.n-body}: one time step of a gravitational N-body system by direct summation, the O(n²)
 * all-pairs kernel at the heart of astrophysical and molecular simulations ({@link NBodySystem}). The result is
 * every body's new position and velocity, an {@code n × 6} matrix.
 *
 * <p>Partitions are ranges of bodies; each needs the positions of all bodies, which a worker regenerates from the
 * seed. Every body's forces are summed in the same order in every mode, so the results are bitwise identical.
 * Verification recomputes sampled bodies independently and compares them bit for bit.
 */
public class NBodyAlgorithm implements PartitionedAlgorithm<NBodySystem, NBodyWork, MatrixBlock, Matrix> {

    /** Algorithm identifier. */
    public static final String ID = "simulation.n-body";
    /** Most bodies. */
    public static final int MAX_BODIES = 100_000;

    private static final int VERIFIED_BODIES = 256;
    private static final long VERIFICATION_SEED = 0xB0D1L;
    private static final int MIN_PARTITION_BODIES = 64;

    private static final Complexity COMPLEXITY = Complexity.of("number of bodies", "bodies",
            ComplexityClass.QUADRATIC, ComplexityClass.LINEAR,
            "Direct summation: every body feels every other body; space: the bodies' state",
            1000L, 2000L, 4000L, 6000L, 8000L, 12000L);

    private static final AlgorithmDescriptor DESCRIPTOR = buildDescriptor().withComplexity(COMPLEXITY);

    private static AlgorithmDescriptor buildDescriptor() {
        List<ParameterSpec> parameters = new ArrayList<>();
        parameters.add(ParameterSpec.integer("bodies", "Number of bodies")
                .range(2, MAX_BODIES).defaultValue(4000).unit("bodies").build());
        parameters.add(ParameterSpec.integer("seed", "Seed of the generated system")
                .range(0, Long.MAX_VALUE).defaultValue(7).build());
        parameters.add(ParameterSpec.decimal("dt", "Time step").range(1e-9, 1).defaultValue(0.001).build());
        parameters.add(ParameterSpec.decimal("softening", "Plummer softening length (avoids infinite forces)")
                .range(1e-6, 1).defaultValue(0.01).build());
        return new AlgorithmDescriptor(AlgorithmId.of(ID), AlgorithmVersion.parse("1.0.0"), "N-body gravity step",
                "Computes the gravitational pull of every body on every other (direct O(n²) summation) and advances "
                        + "the system by one time step.",
                AlgorithmCategory.SIMULATION, parameters, "matrix",
                "Independent recomputation of up to " + VERIFIED_BODIES + " sampled bodies, compared bit for bit",
                List.of("Generated system (uniform cube, G = 1, total mass about 1)",
                        "One symplectic-Euler step; the result has one row per body: x, y, z, vx, vy, vz",
                        "At most " + MAX_BODIES + " bodies"));
    }

    @Override
    public AlgorithmDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public WorkloadProfile analyze(Parameters parameters) {
        long n = parameters.getLong("bodies");
        Map<String, Long> dimensions = new LinkedHashMap<>();
        dimensions.put("bodies", n);
        long state = Sizes.wordBytes(7 * n);
        long out = Sizes.wordBytes(NBodySystem.STATE * n);
        return new WorkloadProfile(DESCRIPTOR.ref(), dimensions, 20.0 * n * (n - 1), "floating-point operations",
                "O(n²)", state, out, Sizes.saturatedSum(state, out, out), new ParallelismProfile(true,
                        PartitionStrategyType.RANGE, Math.max(1, n / MIN_PARTITION_BODIES), DataDependency.NONE,
                        "O(n): copy the bodies' new state"));
    }

    @Override
    public NBodySystem prepareInput(Parameters parameters, ExecutionContext context) {
        return new NBodySystem(parameters.getInt("bodies"), parameters.getLong("seed"), parameters.getDouble("dt"),
                parameters.getDouble("softening"));
    }

    @Override
    public Matrix computeSequential(NBodySystem system, ExecutionContext context) {
        context.progress().start(system.bodies(), "bodies");
        Matrix result = new Matrix(system.bodies(), NBodySystem.STATE,
                system.advance(0, system.bodies(), context.cancellation()));
        context.progress().advance(system.bodies());
        return result;
    }

    @Override
    public VerificationReport verify(NBodySystem system, Matrix result, ExecutionContext context) {
        String method = "independent recomputation of sampled bodies";
        int n = system.bodies();
        Map<String, Object> details = new LinkedHashMap<>();
        if (result.rows() != n || result.cols() != NBodySystem.STATE) {
            details.put("expected", n + "x" + NBodySystem.STATE);
            return VerificationReport.failed(method, VerificationKind.EXACT_RECOMPUTATION,
                    "The state is " + result.rows() + "x" + result.cols(), details);
        }
        int samples = Math.min(n, VERIFIED_BODIES);
        int mismatches = 0;
        for (int s = 0; s < samples; s++) {
            int body = samples == n ? s : CounterRandom.boundedAt(VERIFICATION_SEED, 1, s, n);
            double[] expected = system.advance(body, body + 1, context.cancellation());
            for (int c = 0; c < NBodySystem.STATE; c++) {
                if (Double.doubleToRawLongBits(expected[c])
                        != Double.doubleToRawLongBits(result.data()[body * NBodySystem.STATE + c])) {
                    if (mismatches == 0) {
                        details.put("firstMismatchBody", body);
                    }
                    mismatches++;
                    break;
                }
            }
        }
        details.put("bodiesRecomputed", samples);
        details.put("mismatches", mismatches);
        if (mismatches == 0) {
            return VerificationReport.passed(method, VerificationKind.EXACT_RECOMPUTATION, samples
                    + " sampled bodies equal their independent recomputation bit for bit", details);
        }
        return VerificationReport.failed(method, VerificationKind.EXACT_RECOMPUTATION, mismatches + " of " + samples
                + " sampled bodies differ from their recomputation", details);
    }

    @Override
    public ResultSummary summarize(Matrix result) {
        int n = result.rows();
        double[] s = result.data();
        double maxSpeed = 0;
        double speedSquares = 0;
        double cx = 0;
        double cy = 0;
        double cz = 0;
        for (int i = 0; i < n; i++) {
            int k = i * NBodySystem.STATE;
            cx += s[k];
            cy += s[k + 1];
            cz += s[k + 2];
            double v2 = s[k + 3] * s[k + 3] + s[k + 4] * s[k + 4] + s[k + 5] * s[k + 5];
            speedSquares += v2;
            maxSpeed = Math.max(maxSpeed, Math.sqrt(v2));
        }
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("bodies", n);
        values.put("meanX", cx / n);
        values.put("meanY", cy / n);
        values.put("meanZ", cz / n);
        values.put("rmsSpeed", Math.sqrt(speedSquares / n));
        values.put("maxSpeed", maxSpeed);
        return new ResultSummary("n-body-state",
                new DigestBuilder("n-body-state").putLong(n).putDoubles(s, 0, s.length).finish(), values);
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
        return List.copyOf(Partitioners.planLinear(0, parameters.getLong("bodies"), options, defaultPartitions,
                MIN_PARTITION_BODIES));
    }

    @Override
    public String workUnit() {
        return "bodies";
    }

    @Override
    public long workUnits(PartitionBounds bounds) {
        return bounds.elementCount();
    }

    @Override
    public NBodyWork extract(NBodySystem system, PartitionBounds bounds) {
        RangeBounds range = (RangeBounds) bounds;
        return new NBodyWork(system, Math.toIntExact(range.start()), Math.toIntExact(range.endExclusive()));
    }

    @Override
    public MatrixBlock computePartition(NBodyWork work, ExecutionContext context) {
        double[] state = work.system().advance(work.from(), work.to(), context.cancellation());
        context.progress().advance(work.to() - work.from());
        return new MatrixBlock(work.from(), 0, new Matrix(work.to() - work.from(), NBodySystem.STATE, state));
    }

    @Override
    public String partialResultType() {
        return "body-states";
    }

    @Override
    public Optional<String> partialProblem(PartitionBounds bounds, MatrixBlock partial) {
        RangeBounds range = (RangeBounds) bounds;
        if (partial.rowStart() != range.start() || partial.colStart() != 0) {
            return Optional.of("states start at body " + partial.rowStart() + ", partition starts at "
                    + range.start());
        }
        if (partial.data().rows() != range.elementCount() || partial.data().cols() != NBodySystem.STATE) {
            return Optional.of("states are " + partial.data().rows() + "x" + partial.data().cols()
                    + ", partition needs " + range.elementCount() + "x" + NBodySystem.STATE);
        }
        for (double value : partial.data().data()) {
            if (!Double.isFinite(value)) {
                return Optional.of("states contain a non-finite value");
            }
        }
        return Optional.empty();
    }

    @Override
    public Matrix aggregate(List<PartitionBounds> plan, List<MatrixBlock> partials, ExecutionContext context) {
        int n = 0;
        for (PartitionBounds bounds : plan) {
            n = (int) Math.max(n, ((RangeBounds) bounds).endExclusive());
        }
        double[] state = new double[n * NBodySystem.STATE];
        for (MatrixBlock block : partials) {
            context.cancellation().throwIfCancelled();
            System.arraycopy(block.data().data(), 0, state, block.rowStart() * NBodySystem.STATE,
                    block.data().data().length);
        }
        return new Matrix(n, NBodySystem.STATE, state);
    }

    @Override
    public PayloadCodec<NBodyWork> workCodec() {
        return NBodyWork.CODEC;
    }

    @Override
    public PayloadCodec<MatrixBlock> partialCodec() {
        return MatrixBlock.CODEC;
    }
}
