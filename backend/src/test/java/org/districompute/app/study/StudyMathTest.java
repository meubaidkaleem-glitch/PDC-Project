package org.districompute.app.study;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.districompute.app.study.GrowthFit.Point;
import org.districompute.app.study.GrowthFit.Verdict;
import org.districompute.app.study.ScalingFit.Level;
import org.districompute.core.algorithm.ComplexityClass;
import org.junit.jupiter.api.Test;

/** The fitting behind complexity and scaling studies, on series with known answers. */
class StudyMathTest {

    private static final long[] SIZES = {4_000, 8_000, 16_000, 32_000, 64_000};

    private static List<Point> series(ComplexityClass c, double constant, double offset, double noise, long seed) {
        Random random = new Random(seed);
        List<Point> points = new ArrayList<>();
        for (long n : SIZES) {
            points.add(new Point(n, (constant * c.growth(n) + offset) * (1 + noise * (2 * random.nextDouble() - 1))));
        }
        return points;
    }

    @Test
    void recognisesEachClassFromCleanMeasurements() {
        for (ComplexityClass c : List.of(ComplexityClass.LINEAR, ComplexityClass.N_LOG_N, ComplexityClass.QUADRATIC,
                ComplexityClass.CUBIC)) {
            GrowthFit.Result result = GrowthFit.fit(series(c, 1e-6, 0, 0, 1), c, "the time", 0);
            assertEquals(c, result.best(), c::name);
            assertEquals(Verdict.CONSISTENT, result.verdict(), result.explanation());
            // n log n is not a power law, so the fitted slope and the end-to-end exponent differ slightly.
            assertEquals(result.declaredExpectedExponent(), result.measuredExponent(), 1e-3);
        }
    }

    @Test
    void toleratesTimingNoiseAndAFixedOverhead() {
        for (long seed = 0; seed < 20; seed++) {
            GrowthFit.Result quadratic = GrowthFit.fit(series(ComplexityClass.QUADRATIC, 2e-7, 0.5, 0.08, seed),
                    ComplexityClass.QUADRATIC, "the time", 0);
            assertEquals(Verdict.CONSISTENT, quadratic.verdict(), quadratic.explanation());
            assertEquals(2.0, quadratic.measuredExponent(), 0.1);
        }
    }

    @Test
    void detectsAMeasurementThatGrowsFasterOrSlowerThanDeclared() {
        GrowthFit.Result faster = GrowthFit.fit(series(ComplexityClass.QUADRATIC, 1e-6, 0, 0.03, 3),
                ComplexityClass.N_LOG_N, "the time", 0);
        assertEquals(Verdict.GROWS_FASTER, faster.verdict(), faster.explanation());
        assertEquals(ComplexityClass.QUADRATIC, faster.best());
        assertTrue(faster.explanation().contains("faster than the declared O(n log n)"), faster.explanation());

        GrowthFit.Result slower = GrowthFit.fit(series(ComplexityClass.LINEAR, 1e-3, 0, 0.03, 4),
                ComplexityClass.QUADRATIC, "the memory", 0);
        assertEquals(Verdict.GROWS_SLOWER, slower.verdict(), slower.explanation());
    }

    @Test
    void neighbouringClassesCannotBeToldApartWithinTheNoise() {
        List<Point> nLogN = series(ComplexityClass.N_LOG_N, 1e-6, 0, 0.05, 7);
        // Over a 16× range n log n grows only a third more than n: precise measurements separate them ...
        assertEquals(Verdict.GROWS_FASTER, GrowthFit.fit(nLogN, ComplexityClass.LINEAR, "the time", 0.01).verdict());
        // ... but not measurements whose repeated runs differ by 12%.
        GrowthFit.Result noisy = GrowthFit.fit(nLogN, ComplexityClass.LINEAR, "the time", 0.12);
        assertEquals(Verdict.CONSISTENT, noisy.verdict(), noisy.explanation());
        assertEquals(ComplexityClass.N_LOG_N, noisy.best());
        assertTrue(noisy.explanation().contains("fit equally well"), noisy.explanation());
        assertTrue(noisy.fits().stream().filter(GrowthFit.ClassFit::indistinguishable).count() >= 2);
    }

    @Test
    void refusesAVerdictWhenTheNoiseHidesTheGrowth() {
        // A quadratic series whose small sizes were measured before the just-in-time compiler warmed up.
        List<Point> distorted = List.of(new Point(2_000, 3.1), new Point(4_000, 2.2), new Point(8_000, 4.0),
                new Point(16_000, 8.1));
        GrowthFit.Result result = GrowthFit.fit(distorted, ComplexityClass.QUADRATIC, "the time", 0.25);
        assertEquals(Verdict.INSUFFICIENT_DATA, result.verdict(), result.explanation());
        assertTrue(result.explanation().contains("no verdict"), result.explanation());
        assertTrue(result.explanation().contains("repeated runs differ by 25%"), result.explanation());
    }

    @Test
    void refusesAVerdictWithoutEnoughData() {
        GrowthFit.Result two = GrowthFit.fit(List.of(new Point(1000, 1), new Point(8000, 8)), ComplexityClass.LINEAR,
                "the time", 0);
        assertEquals(Verdict.INSUFFICIENT_DATA, two.verdict());
        assertEquals(1.0, two.measuredExponent(), 1e-9);
        GrowthFit.Result narrow = GrowthFit.fit(List.of(new Point(1000, 1), new Point(1500, 1.5),
                new Point(2000, 2)), ComplexityClass.LINEAR, "the time", 0);
        assertEquals(Verdict.INSUFFICIENT_DATA, narrow.verdict());
        assertTrue(narrow.explanation().contains("factor of 4"));
    }

    @Test
    void amdahlsSerialFractionIsRecovered() {
        double f = 0.1;
        double baseline = 1000;
        List<Level> levels = new ArrayList<>();
        for (int p : new int[] {1, 2, 4, 8, 16}) {
            levels.add(new Level(p, baseline * (f + (1 - f) / p)));
        }
        ScalingFit.Result result = ScalingFit.fit(baseline, levels);
        assertEquals(f, result.serialFraction(), 1e-9);
        assertEquals(10, result.maxSpeedup(), 1e-6);
        assertEquals(0, result.fitError(), 1e-9);
        assertEquals(ScalingFit.Trend.STEADY, result.trend(), "Karp–Flatt equals f for every p under Amdahl");
        result.points().stream().filter(p -> p.karpFlatt() != null).forEach(p -> assertEquals(f, p.karpFlatt(), 1e-9));
        assertEquals(16, result.bestP());
        assertEquals(8, result.efficientUpTo(), "E(8) = 4.7/8 ≥ 0.5 > E(16) = 6.4/16");
    }

    @Test
    void growingOverheadShowsAsARisingKarpFlattMetric() {
        double baseline = 1000;
        List<Level> levels = new ArrayList<>();
        for (int p : new int[] {1, 2, 4, 8}) {
            levels.add(new Level(p, baseline / p + 15.0 * p * p));
        }
        ScalingFit.Result result = ScalingFit.fit(baseline, levels);
        assertEquals(ScalingFit.Trend.RISING, result.trend());
        assertEquals(4, result.bestP(), "more workers made it slower beyond 4");
    }

    @Test
    void superlinearSpeedupIsFlaggedAndAmdahlIsNotEstimated() {
        ScalingFit.Result result = ScalingFit.fit(1000, List.of(new Level(1, 1000), new Level(2, 400),
                new Level(4, 200)));
        assertTrue(result.superlinear());
        assertNull(result.serialFraction());
        assertNull(result.maxSpeedup());
        assertNull(result.fitError());
        assertTrue(result.points().stream().allMatch(p -> p.amdahlSpeedup() == null));
    }

    @Test
    void efficiencyWithinTheNoiseAboveOneIsNotSuperlinearAndTheSerialFractionIsClamped() {
        // Measured: one thread 1.4% faster than the sequential run, two threads 4% above linear.
        ScalingFit.Result result = ScalingFit.fit(1000, List.of(new Level(1, 986), new Level(2, 480)));
        assertFalse(result.superlinear());
        assertEquals(0, result.serialFraction());
        assertNull(result.maxSpeedup(), "f = 0 puts no bound on the speedup");
        assertEquals(2.0, result.points().get(1).amdahlSpeedup(), 1e-9);
    }

    @Test
    void formatsNumbersForFindings() {
        assertEquals("64,000", Numbers.compact(64_000));
        assertEquals("3.94", Numbers.compact(3.9381));
        assertEquals("1.24 s", Numbers.millis(1240));
        assertEquals("0.42 ms", Numbers.millis(0.42));
        assertEquals("1.50 MiB", Numbers.bytes(1.5 * 1024 * 1024));
        assertEquals("512 B", Numbers.bytes(512));
    }
}
