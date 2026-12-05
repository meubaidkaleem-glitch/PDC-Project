package org.districompute.core.algorithm.image;

import java.util.ArrayList;
import java.util.Arrays;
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
 * {@code image.filter}: applies one {@link ImageFilter} to an RGB image, generated ({@link TestPattern}) or
 * supplied inline as packed {@code 0xRRGGBB} pixels (for example decoded from an uploaded picture). The image is
 * partitioned into row bands; each band's work unit carries its input rows plus the filter's halo, so partitions
 * are independent. Integer arithmetic makes every mode produce identical pixels, and verification recomputes every
 * output pixel.
 */
public class FilterImageAlgorithm implements PartitionedAlgorithm<FilterInput, FilterWork, ImageRows, RgbImage> {

    /** Algorithm identifier. */
    public static final String ID = "image.filter";

    /** Largest radius of the box blur. */
    public static final int MAX_RADIUS = 8;

    /** Largest generated image (4096 × 4096 pixels). */
    public static final long MAX_PIXELS = 1L << 24;

    /** Largest inline image (4,194,304 pixels, for example 2048 × 2048). */
    public static final int MAX_INLINE_PIXELS = 1 << 22;

    private static final int MIN_PARTITION_ROWS = 8;

    private static final Complexity COMPLEXITY = new Complexity("side of the square image (n × n pixels)",
            List.of("width", "height"), ComplexityClass.QUADRATIC, ComplexityClass.QUADRATIC,
            "Time for a fixed filter and radius (the kernel size does not grow with n); space: the n × n output image",
            List.of(256L, 512L, 768L, 1024L, 1536L, 2048L));

    private static final AlgorithmDescriptor DESCRIPTOR = buildDescriptor().withComplexity(COMPLEXITY);

    private static AlgorithmDescriptor buildDescriptor() {
        List<ParameterSpec> parameters = new ArrayList<>();
        parameters.add(ParameterSpec.choice("filter", "Filter to apply",
                Arrays.stream(ImageFilter.values()).map(Enum::name).toList())
                .defaultValue(ImageFilter.GAUSSIAN_BLUR.name()).build());
        parameters.add(ParameterSpec.integer("radius", "Neighbourhood radius (BOX_BLUR only)")
                .range(1, MAX_RADIUS).defaultValue(2).unit("pixels").build());
        parameters.add(ParameterSpec.choice("input", "Where the image comes from", List.of("GENERATED", "INLINE"))
                .defaultValue("GENERATED").build());
        parameters.add(ParameterSpec.integer("width", "Image width")
                .range(1, RgbImage.MAX_DIMENSION).defaultValue(1024).unit("pixels").build());
        parameters.add(ParameterSpec.integer("height", "Image height")
                .range(1, RgbImage.MAX_DIMENSION).defaultValue(768).unit("pixels").build());
        parameters.add(ParameterSpec.integer("seed", "Noise seed of the generated test image (input = GENERATED)")
                .range(0, Long.MAX_VALUE).defaultValue(42).build());
        parameters.add(ParameterSpec.integerArray("pixels",
                        "Pixels 0xRRGGBB in row-major order, width × height of them (input = INLINE)")
                .range(0, RgbImage.MAX_PIXEL).length(1, MAX_INLINE_PIXELS).build());
        return new AlgorithmDescriptor(AlgorithmId.of(ID), AlgorithmVersion.parse("1.0.0"), "Image filter",
                "Applies a filter (grayscale, invert, sepia, box or Gaussian blur, sharpen, edge detection, emboss) "
                        + "to an RGB image.",
                AlgorithmCategory.IMAGE_PROCESSING, parameters, "image",
                "Exact recomputation of every output pixel, compared bit for bit",
                List.of("8-bit RGB only; transparency is not kept",
                        "Generated images up to 16,777,216 pixels; inline images up to 4,194,304 pixels",
                        "Pixels outside the image are taken from the nearest edge"));
    }

    @Override
    public AlgorithmDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public List<Violation> validate(Parameters parameters) {
        List<Violation> violations = new ArrayList<>();
        long pixels = parameters.getLong("width") * parameters.getLong("height");
        boolean inline = "INLINE".equals(parameters.getString("input"));
        if (inline) {
            if (!parameters.has("pixels")) {
                violations.add(Violation.ofParameter("pixels", Violation.Codes.REQUIRED,
                        "is required when input = INLINE"));
            } else if (parameters.getLongArray("pixels").length != pixels) {
                violations.add(Violation.ofParameter("pixels", Violation.Codes.DIMENSION_MISMATCH,
                        "has " + parameters.getLongArray("pixels").length + " values; width × height is " + pixels));
            }
        } else {
            if (parameters.has("pixels")) {
                violations.add(Violation.ofParameter("pixels", Violation.Codes.INCONSISTENT,
                        "is only allowed when input = INLINE"));
            }
            if (pixels > MAX_PIXELS) {
                violations.add(Violation.ofParameter("width", Violation.Codes.TOO_LARGE,
                        "width × height is " + pixels + " pixels, above the limit of " + MAX_PIXELS));
            }
        }
        return violations;
    }

    @Override
    public WorkloadProfile analyze(Parameters parameters) {
        long width = parameters.getLong("width");
        long height = parameters.getLong("height");
        long pixels = width * height;
        ImageFilter filter = parameters.getEnum("filter", ImageFilter.class);
        int radius = parameters.getInt("radius");
        long taps = switch (filter) {
            case GRAYSCALE, INVERT, SEPIA -> 1;
            case BOX_BLUR -> (2L * radius + 1) * (2L * radius + 1);
            case GAUSSIAN_BLUR -> 25;
            case SHARPEN, EMBOSS, EDGE_DETECT -> 9;
        };
        Map<String, Long> dimensions = new LinkedHashMap<>();
        dimensions.put("width", width);
        dimensions.put("height", height);
        return new WorkloadProfile(DESCRIPTOR.ref(), dimensions, (double) pixels * taps, "pixel reads",
                "O(w·h·k²)", 4 * pixels, 4 * pixels, 8 * pixels, parallelism(height));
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
    public FilterInput prepareInput(Parameters parameters, ExecutionContext context) {
        int width = parameters.getInt("width");
        int height = parameters.getInt("height");
        RgbImage image;
        if ("INLINE".equals(parameters.getString("input"))) {
            long[] values = parameters.getLongArray("pixels");
            int[] pixels = new int[values.length];
            for (int i = 0; i < values.length; i++) {
                pixels[i] = (int) values[i];
            }
            image = new RgbImage(width, height, pixels);
        } else {
            image = TestPattern.generate(width, height, parameters.getLong("seed"), context.cancellation());
        }
        return new FilterInput(image, parameters.getEnum("filter", ImageFilter.class), parameters.getInt("radius"));
    }

    @Override
    public RgbImage computeSequential(FilterInput input, ExecutionContext context) {
        RgbImage image = input.image();
        context.progress().start(image.height(), "rows");
        return new RgbImage(image.width(), image.height(), FilterInput.filterRows(input.filter(), input.radius(),
                source(image), 0, image.height(), context.cancellation(), context.progress()));
    }

    @Override
    public VerificationReport verify(FilterInput input, RgbImage result, ExecutionContext context) {
        String method = "exact recomputation of every pixel";
        Map<String, Object> details = new LinkedHashMap<>();
        RgbImage image = input.image();
        if (result.width() != image.width() || result.height() != image.height()) {
            details.put("expectedSize", image.width() + "x" + image.height());
            details.put("actualSize", result.width() + "x" + result.height());
            return VerificationReport.failed(method, VerificationKind.EXACT_RECOMPUTATION,
                    "Output size does not match the input", details);
        }
        ImageFilter.Source source = source(image);
        long mismatches = 0;
        int first = -1;
        for (int y = 0; y < image.height(); y++) {
            context.cancellation().throwIfCancelled();
            for (int x = 0; x < image.width(); x++) {
                if (input.filter().apply(source, x, y, input.radius()) != result.pixel(x, y)) {
                    mismatches++;
                    if (first < 0) {
                        first = y * image.width() + x;
                    }
                }
            }
        }
        details.put("pixelsChecked", (long) image.width() * image.height());
        details.put("mismatches", mismatches);
        if (mismatches == 0) {
            return VerificationReport.passed(method, VerificationKind.EXACT_RECOMPUTATION,
                    "Every pixel equals its recomputation bit for bit", details);
        }
        details.put("firstMismatchX", first % image.width());
        details.put("firstMismatchY", first / image.width());
        return VerificationReport.failed(method, VerificationKind.EXACT_RECOMPUTATION,
                mismatches + " pixels differ from their recomputation", details);
    }

    private static ImageFilter.Source source(RgbImage image) {
        return new ImageFilter.Source(image.pixels(), image.width(), 0, image.height());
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
    public FilterWork extract(FilterInput input, PartitionBounds bounds) {
        RangeBounds range = (RangeBounds) bounds;
        RgbImage image = input.image();
        return new FilterWork(input.filter(), input.radius(), image.height(), source(image),
                Math.toIntExact(range.start()), Math.toIntExact(range.endExclusive()));
    }

    @Override
    public ImageRows computePartition(FilterWork work, ExecutionContext context) {
        return new ImageRows(work.rowStart(), work.band().width(), FilterInput.filterRows(work.filter(),
                work.radius(), work.band(), work.rowStart(), work.rowEnd(), context.cancellation(),
                context.progress()));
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
    public PayloadCodec<FilterWork> workCodec() {
        return FilterWork.CODEC;
    }

    @Override
    public PayloadCodec<ImageRows> partialCodec() {
        return ImageRows.CODEC;
    }
}
