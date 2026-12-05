package org.districompute.core.algorithm.image;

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

/**
 * {@code image.mandelbrot}: renders a view of the Mandelbrot set as an RGB image ({@link MandelbrotView} defines
 * the view and the colours). Pixels are independent, so the image is partitioned into row bands; rows that cross
 * the set cost up to {@code maxIterations} per pixel while others escape after a few iterations, which makes the
 * workload uneven and shows the benefit of more, smaller partitions. Verification recomputes a sample of pixels
 * spread over every row.
 */
public class MandelbrotAlgorithm implements PartitionedAlgorithm<MandelbrotView, MandelbrotWork, ImageRows, RgbImage> {

    /** Algorithm identifier. */
    public static final String ID = "image.mandelbrot";

    /** Largest iteration limit. */
    public static final int MAX_ITERATIONS = 100_000;

    /** Largest number of pixels (4096 × 4096). */
    public static final long MAX_PIXELS = 1L << 24;

    /** Most pixels recomputed by verification. */
    static final int VERIFIED_PIXELS = 1 << 16;

    private static final int MIN_PARTITION_ROWS = 4;

    private static final Complexity COMPLEXITY = new Complexity("side of the square image (n × n pixels)",
            List.of("width", "height"), ComplexityClass.QUADRATIC, ComplexityClass.QUADRATIC,
            "Time for a fixed view and iteration limit: the work per pixel depends on the view, not on n; "
                    + "space: the n × n image",
            List.of(128L, 256L, 384L, 512L, 768L, 1024L));

    private static final AlgorithmDescriptor DESCRIPTOR = buildDescriptor().withComplexity(COMPLEXITY);

    private static AlgorithmDescriptor buildDescriptor() {
        List<ParameterSpec> parameters = new ArrayList<>();
        parameters.add(ParameterSpec.integer("width", "Image width")
                .range(1, RgbImage.MAX_DIMENSION).defaultValue(800).unit("pixels").build());
        parameters.add(ParameterSpec.integer("height", "Image height")
                .range(1, RgbImage.MAX_DIMENSION).defaultValue(600).unit("pixels").build());
        parameters.add(ParameterSpec.integer("maxIterations", "Iterations before a point counts as inside the set")
                .range(1, MAX_ITERATIONS).defaultValue(256).unit("iterations").build());
        parameters.add(ParameterSpec.decimal("centerX", "Real part of the view's centre")
                .range(-4, 4).defaultValue(-0.5).build());
        parameters.add(ParameterSpec.decimal("centerY", "Imaginary part of the view's centre")
                .range(-4, 4).defaultValue(0.0).build());
        parameters.add(ParameterSpec.decimal("viewWidth", "Width of the view in the complex plane (smaller zooms in)")
                .range(1e-12, 8).defaultValue(3.0).build());
        return new AlgorithmDescriptor(AlgorithmId.of(ID), AlgorithmVersion.parse("1.0.0"), "Mandelbrot set",
                "Renders a view of the Mandelbrot set as an RGB image, one escape-time computation per pixel.",
                AlgorithmCategory.IMAGE_PROCESSING, parameters, "image",
                "Exact recomputation of up to 65,536 pixels spread over every row, compared bit for bit",
                List.of("At most 16,777,216 pixels (4096 × 4096)",
                        "Double precision: zooming below a view width of about 1e-12 shows rounding artefacts",
                        "The work per row is uneven: rows crossing the set cost up to maxIterations per pixel"));
    }

    @Override
    public AlgorithmDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public List<Violation> validate(Parameters parameters) {
        long pixels = parameters.getLong("width") * parameters.getLong("height");
        if (pixels > MAX_PIXELS) {
            return List.of(Violation.ofParameter("width", Violation.Codes.TOO_LARGE,
                    "width × height is " + pixels + " pixels, above the limit of " + MAX_PIXELS));
        }
        return List.of();
    }

    @Override
    public WorkloadProfile analyze(Parameters parameters) {
        long width = parameters.getLong("width");
        long height = parameters.getLong("height");
        long iterations = parameters.getLong("maxIterations");
        long pixels = width * height;
        Map<String, Long> dimensions = new LinkedHashMap<>();
        dimensions.put("width", width);
        dimensions.put("height", height);
        dimensions.put("maxIterations", iterations);
        return new WorkloadProfile(DESCRIPTOR.ref(), dimensions, (double) pixels * iterations,
                "escape-time iterations (upper bound)", "O(w·h·maxIterations)", 64, 4 * pixels, 8 * pixels,
                parallelism(height));
    }

    /**
     * Parallelism characteristics of an image with the given number of rows.
     *
     * @param rows image height
     * @return the parallelism profile
     */
    protected ParallelismProfile parallelism(long rows) {
        return new ParallelismProfile(true, PartitionStrategyType.RANGE, Math.max(1, rows / MIN_PARTITION_ROWS),
                DataDependency.NONE, "O(w·h): copy row bands into the image");
    }

    @Override
    public MandelbrotView prepareInput(Parameters parameters, ExecutionContext context) {
        return new MandelbrotView(parameters.getInt("width"), parameters.getInt("height"),
                parameters.getDouble("centerX"), parameters.getDouble("centerY"), parameters.getDouble("viewWidth"),
                parameters.getInt("maxIterations"));
    }

    @Override
    public RgbImage computeSequential(MandelbrotView view, ExecutionContext context) {
        context.progress().start(view.height(), "rows");
        return new RgbImage(view.width(), view.height(),
                view.renderRows(0, view.height(), context.cancellation(), context.progress()));
    }

    @Override
    public VerificationReport verify(MandelbrotView view, RgbImage result, ExecutionContext context) {
        String method = "exact recomputation of sampled pixels";
        Map<String, Object> details = new LinkedHashMap<>();
        if (result.width() != view.width() || result.height() != view.height()) {
            details.put("expectedSize", view.width() + "x" + view.height());
            details.put("actualSize", result.width() + "x" + result.height());
            return VerificationReport.failed(method, VerificationKind.EXACT_RECOMPUTATION,
                    "Image size does not match the view", details);
        }
        int total = view.width() * view.height();
        int stride = Math.max(1, total / VERIFIED_PIXELS);
        long checked = 0;
        long mismatches = 0;
        int first = -1;
        for (int i = stride / 2; i < total; i += stride) {
            if ((checked & 0xFFF) == 0) {
                context.cancellation().throwIfCancelled();
            }
            int x = i % view.width();
            int y = i / view.width();
            checked++;
            if (view.pixel(x, y) != result.pixels()[i]) {
                mismatches++;
                if (first < 0) {
                    first = i;
                }
            }
        }
        details.put("pixelsChecked", checked);
        details.put("mismatches", mismatches);
        if (mismatches == 0) {
            return VerificationReport.passed(method, VerificationKind.EXACT_RECOMPUTATION,
                    checked + " sampled pixels equal their recomputation bit for bit", details);
        }
        details.put("firstMismatchX", first % view.width());
        details.put("firstMismatchY", first / view.width());
        return VerificationReport.failed(method, VerificationKind.EXACT_RECOMPUTATION,
                mismatches + " of " + checked + " sampled pixels differ from their recomputation", details);
    }

    @Override
    public ResultSummary summarize(RgbImage result) {
        return result.summary();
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
        return List.copyOf(Partitioners.planLinear(0, parameters.getLong("height"), options, defaultPartitions,
                MIN_PARTITION_ROWS));
    }

    @Override
    public String workUnit() {
        return "rows";
    }

    @Override
    public long workUnits(PartitionBounds bounds) {
        return bounds.elementCount();
    }

    @Override
    public MandelbrotWork extract(MandelbrotView view, PartitionBounds bounds) {
        RangeBounds range = (RangeBounds) bounds;
        return new MandelbrotWork(view, Math.toIntExact(range.start()), Math.toIntExact(range.endExclusive()));
    }

    @Override
    public ImageRows computePartition(MandelbrotWork work, ExecutionContext context) {
        return new ImageRows(work.rowStart(), work.view().width(), work.view().renderRows(work.rowStart(),
                work.rowEnd(), context.cancellation(), context.progress()));
    }

    @Override
    public String partialResultType() {
        return "image-rows";
    }

    @Override
    public Optional<String> partialProblem(PartitionBounds bounds, ImageRows partial) {
        return ImageRows.problem(bounds, partial);
    }

    @Override
    public RgbImage aggregate(List<PartitionBounds> plan, List<ImageRows> partials, ExecutionContext context) {
        return ImageRows.assemble(plan, partials, context.cancellation());
    }

    @Override
    public PayloadCodec<MandelbrotWork> workCodec() {
        return MandelbrotWork.CODEC;
    }

    @Override
    public PayloadCodec<ImageRows> partialCodec() {
        return ImageRows.CODEC;
    }
}
