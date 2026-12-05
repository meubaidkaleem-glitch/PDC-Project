package org.districompute.core.algorithm.image;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.districompute.core.DistriComputeException;
import org.districompute.core.execution.CancellationToken;
import org.districompute.core.execution.ExecutionContext;
import org.districompute.core.execution.ExecutionMode;
import org.districompute.core.execution.LocalExecutionEngine;
import org.districompute.core.execution.ProgressReporter;
import org.districompute.core.partition.PartitioningOptions;
import org.districompute.core.partition.RangeBounds;
import org.districompute.core.result.TaskResult;
import org.districompute.core.task.TaskSpec;
import org.districompute.core.task.TaskStatus;
import org.districompute.core.validation.Violation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@code image.mandelbrot} and {@code image.filter}: pixels, verification, partitioning and codecs. */
class ImageAlgorithmsTest {

    private static LocalExecutionEngine engine;

    @BeforeAll
    static void start() {
        engine = LocalExecutionEngine.withDefaults();
    }

    @AfterAll
    static void stop() {
        engine.close();
    }

    private static TaskResult run(String algorithm, Map<String, Object> parameters, ExecutionMode mode,
            PartitioningOptions options) {
        TaskSpec.Builder builder = TaskSpec.builder(algorithm).parameters(parameters).mode(mode);
        if (options != null) {
            builder.maxThreads(4).partitioning(options);
        }
        TaskResult result = engine.execute(builder.build()).taskResult();
        assertEquals(TaskStatus.COMPLETED, result.status(), () -> algorithm + " " + parameters + ": "
                + result.error());
        assertTrue(result.verification().passed());
        return result;
    }

    private static void assertEveryDecompositionMatchesSequential(String algorithm, Map<String, Object> parameters) {
        String expected = run(algorithm, parameters, ExecutionMode.SEQUENTIAL_CPU, null).result().digest();
        for (PartitioningOptions options : List.of(PartitioningOptions.defaults(), PartitioningOptions.ofPartitions(1),
                PartitioningOptions.ofPartitions(7), PartitioningOptions.ofPartitionSize(3))) {
            assertEquals(expected, run(algorithm, parameters, ExecutionMode.MULTITHREADED_CPU, options).result()
                    .digest(), algorithm + " " + parameters + " " + options);
        }
    }

    @Test
    void mandelbrotIsIdenticalForEveryDecomposition() {
        assertEveryDecompositionMatchesSequential(MandelbrotAlgorithm.ID, Map.of("width", 97, "height", 61));
        assertEveryDecompositionMatchesSequential(MandelbrotAlgorithm.ID, Map.of("width", 40, "height", 30,
                "centerX", -0.743, "centerY", 0.131, "viewWidth", 0.01, "maxIterations", 1000));
    }

    @Test
    void mandelbrotColoursPointsInsideTheSetBlack() {
        MandelbrotView view = new MandelbrotView(101, 101, 0, 0, 4.0, 200);
        assertEquals(200, view.iterations(50, 50), "c = 0 never escapes");
        assertEquals(0, view.pixel(50, 50));
        assertTrue(view.iterations(0, 0) < 3, "c = -2 + 2i escapes at once");
        assertNotEquals(0, view.pixel(0, 0) | view.pixel(100, 0) | view.pixel(0, 100));
    }

    @Test
    void mandelbrotVerificationDetectsAWrongPixel() {
        MandelbrotAlgorithm algorithm = new MandelbrotAlgorithm();
        MandelbrotView view = new MandelbrotView(64, 48, -0.5, 0, 3, 100);
        RgbImage image = new RgbImage(64, 48, view.renderRows(0, 48, CancellationToken.NONE, ProgressReporter.NONE));
        assertTrue(algorithm.verify(view, image, ExecutionContext.unmanaged()).passed());
        image.pixels()[64 * 20 + 7] ^= 1;
        assertFalse(algorithm.verify(view, image, ExecutionContext.unmanaged()).passed());
        assertFalse(algorithm.verify(view, RgbImage.black(64, 47), ExecutionContext.unmanaged()).passed());
    }

    @Test
    void everyFilterIsIdenticalForEveryDecomposition() {
        for (ImageFilter filter : ImageFilter.values()) {
            Map<String, Object> parameters = new HashMap<>(Map.of("width", 53, "height", 37,
                    "filter", filter.name(), "radius", 3));
            assertEveryDecompositionMatchesSequential(FilterImageAlgorithm.ID, parameters);
        }
    }

    @Test
    void filtersComputeTheDocumentedValues() {
        RgbImage flat = new RgbImage(5, 5, filled(25, 0x336699));
        ImageFilter.Source source = new ImageFilter.Source(flat.pixels(), 5, 0, 5);
        assertEquals(0xCC9966, ImageFilter.INVERT.apply(source, 2, 2, 1));
        int l = (77 * 0x33 + 150 * 0x66 + 29 * 0x99 + 128) >> 8;
        assertEquals(RgbImage.rgb(l, l, l), ImageFilter.GRAYSCALE.apply(source, 0, 0, 1));
        for (ImageFilter smoothing : List.of(ImageFilter.BOX_BLUR, ImageFilter.GAUSSIAN_BLUR, ImageFilter.SHARPEN,
                ImageFilter.EMBOSS)) {
            assertEquals(0x336699, smoothing.apply(source, 0, 4, 2), smoothing + " keeps a flat image");
        }
        assertEquals(0, ImageFilter.EDGE_DETECT.apply(source, 2, 2, 1), "a flat image has no edges");

        int[] edge = new int[9];
        edge[2] = RgbImage.MAX_PIXEL;
        edge[5] = RgbImage.MAX_PIXEL;
        edge[8] = RgbImage.MAX_PIXEL;
        ImageFilter.Source column = new ImageFilter.Source(edge, 3, 0, 3);
        assertEquals(RgbImage.MAX_PIXEL, ImageFilter.EDGE_DETECT.apply(column, 1, 1, 1), "a hard edge saturates");
    }

    @Test
    void filtersAnInlineImage() {
        int[] pixels = new int[12];
        List<Long> values = new ArrayList<>();
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = i * 0x101010;
            values.add((long) pixels[i]);
        }
        TaskResult result = run(FilterImageAlgorithm.ID, Map.of("input", "INLINE", "width", 4, "height", 3,
                "filter", "INVERT", "pixels", values), ExecutionMode.SEQUENTIAL_CPU, null);
        int[] expected = pixels.clone();
        for (int i = 0; i < expected.length; i++) {
            expected[i] ^= RgbImage.MAX_PIXEL;
        }
        assertEquals(new RgbImage(4, 3, expected).digest(), result.result().digest());
    }

    @Test
    void rejectsInconsistentImages() {
        assertViolation(Map.of("input", "INLINE", "width", 4, "height", 3), "pixels", Violation.Codes.REQUIRED);
        assertViolation(Map.of("input", "INLINE", "width", 4, "height", 3, "pixels", List.of(1, 2, 3)), "pixels",
                Violation.Codes.DIMENSION_MISMATCH);
        assertViolation(Map.of("input", "INLINE", "width", 1, "height", 1, "pixels", List.of(0x1000000)), "pixels",
                Violation.Codes.ABOVE_MAXIMUM);
        assertViolation(Map.of("width", 2, "height", 1, "pixels", List.of(1, 2)), "pixels",
                Violation.Codes.INCONSISTENT);
        assertViolation(Map.of("width", 8192, "height", 8192), "width", Violation.Codes.TOO_LARGE);
    }

    private static void assertViolation(Map<String, Object> parameters, String field, String code) {
        TaskResult result = engine.execute(TaskSpec.builder(FilterImageAlgorithm.ID).parameters(parameters).build())
                .taskResult();
        assertEquals(TaskStatus.FAILED, result.status(), parameters::toString);
        assertTrue(result.error().violations().stream()
                        .anyMatch(v -> v.field().startsWith("parameters." + field) && v.code().equals(code)),
                () -> parameters + ": " + result.error().violations());
    }

    @Test
    void workUnitsCarryOnlyTheirRowsAndHalo() {
        RgbImage image = TestPattern.generate(30, 20, 7, CancellationToken.NONE);
        FilterImageAlgorithm algorithm = new FilterImageAlgorithm();
        FilterInput input = new FilterInput(image, ImageFilter.GAUSSIAN_BLUR, 1);
        FilterWork local = algorithm.extract(input, new RangeBounds(5, 9));
        byte[] bytes = FilterWork.CODEC.encode(local);
        FilterWork decoded = FilterWork.CODEC.decode(bytes);
        assertEquals(3, decoded.band().firstRow());
        assertEquals((11 - 3) * 30, decoded.band().pixels().length);
        ImageRows fromLocal = algorithm.computePartition(local, ExecutionContext.unmanaged());
        assertEquals(fromLocal, algorithm.computePartition(decoded, ExecutionContext.unmanaged()));
        assertEquals(fromLocal, ImageRows.CODEC.decode(ImageRows.CODEC.encode(fromLocal)));

        MandelbrotWork work = new MandelbrotWork(new MandelbrotView(30, 20, -0.75, 0.1, 2.5, 300), 4, 12);
        assertEquals(work, MandelbrotWork.CODEC.decode(MandelbrotWork.CODEC.encode(work)));

        bytes[bytes.length - 6] ^= 1;
        assertThrows(DistriComputeException.class, () -> FilterWork.CODEC.decode(bytes));
    }

    @Test
    void partialResultsMustMatchTheirPartition() {
        ImageRows rows = new ImageRows(4, 10, new int[30]);
        assertTrue(ImageRows.problem(new RangeBounds(4, 7), rows).isEmpty());
        assertTrue(ImageRows.problem(new RangeBounds(5, 8), rows).isPresent());
        assertTrue(ImageRows.problem(new RangeBounds(4, 8), rows).isPresent());
        assertTrue(ImageRows.problem(new RangeBounds(4, 7), new ImageRows(4, 10, filled(30, -1))).isPresent());
        int[] assembled = ImageRows.assemble(List.of(new RangeBounds(0, 1), new RangeBounds(1, 2)),
                List.of(new ImageRows(1, 2, new int[] {3, 4}), new ImageRows(0, 2, new int[] {1, 2})),
                CancellationToken.NONE).pixels();
        assertArrayEquals(new int[] {1, 2, 3, 4}, assembled);
    }

    @Test
    void testPatternIsDeterministic() {
        RgbImage a = TestPattern.generate(64, 40, 3, CancellationToken.NONE);
        assertEquals(a, TestPattern.generate(64, 40, 3, CancellationToken.NONE));
        assertNotEquals(a, TestPattern.generate(64, 40, 4, CancellationToken.NONE));
        for (int pixel : a.pixels()) {
            assertTrue(pixel >= 0 && pixel <= RgbImage.MAX_PIXEL);
        }
    }

    private static int[] filled(int length, int value) {
        int[] pixels = new int[length];
        Arrays.fill(pixels, value);
        return pixels;
    }
}
