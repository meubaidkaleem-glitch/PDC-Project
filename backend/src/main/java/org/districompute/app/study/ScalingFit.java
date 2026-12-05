package org.districompute.app.study;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Speedup analysis of a scaling series: times measured with {@code p} = 1, 2, 4, … threads or workers against a
 * baseline time.
 *
 * <ul>
 * <li>Speedup {@code S(p) = T_baseline / T(p)}; efficiency {@code E(p) = S(p) / p}.</li>
 * <li>Karp–Flatt metric {@code e(p) = (1/S(p) − 1/p) / (1 − 1/p)} for {@code p > 1}: the experimentally
 * determined serial fraction. If it stays roughly constant, a fixed serial part limits the speedup (Amdahl); if it
 * rises with {@code p}, overhead that grows with {@code p} does (communication, synchronisation, imbalance).</li>
 * <li>Amdahl's law {@code S(p) = 1 / (f + (1 − f) / p)} fitted by least squares on {@code 1/S}, which is linear in
 * {@code 1/p}: {@code 1/S − 1/p = f · (1 − 1/p)}. Its serial fraction {@code f} bounds the speedup by {@code 1/f}
 * however many threads or workers are added.</li>
 * </ul>
 */
public final class ScalingFit {

    /** Efficiency below which a level is not worth its resources. */
    static final double EFFICIENT = 0.5;

    /**
     * How far above 100% an efficiency must be to count as superlinear: a level that is only a few percent faster
     * than the baseline divided by {@code p} (for example one thread against the sequential run) is within the noise
     * of repeated runs.
     */
    static final double SUPERLINEAR_MARGIN = 0.1;

    private ScalingFit() {
    }

    /** How the Karp–Flatt metric changes with {@code p}. */
    public enum Trend {
        /** Roughly constant: a fixed serial fraction. */
        STEADY,
        /** Rising: overhead grows with {@code p}. */
        RISING,
        /** Falling: the parallel part scales better than linearly at first (for example caching). */
        FALLING
    }

    /**
     * A measured level.
     *
     * @param p threads or workers
     * @param timeMs median time
     */
    public record Level(int p, double timeMs) {
    }

    /**
     * A level with its derived metrics.
     *
     * @param p threads or workers
     * @param timeMs median time
     * @param speedup baseline time divided by this time
     * @param efficiency speedup divided by {@code p}
     * @param karpFlatt experimentally determined serial fraction, or {@code null} for {@code p = 1}
     * @param amdahlSpeedup the speedup the fitted Amdahl model predicts, or {@code null} without a fit (no level
     *        above 1, or a superlinear speedup)
     */
    public record Point(int p, double timeMs, double speedup, double efficiency, Double karpFlatt,
            Double amdahlSpeedup) {
    }

    /**
     * The analysis.
     *
     * @param baselineMs the baseline time
     * @param points levels by {@code p}
     * @param serialFraction Amdahl serial fraction {@code f} in [0, 1], or {@code null} without a level above 1 or
     *        when the speedup is superlinear, which Amdahl's law cannot describe
     * @param maxSpeedup {@code 1/f}, the bound on speedup, or {@code null} if {@code f} is 0 or unknown
     * @param fitError root mean square relative error of the Amdahl model's speedups, or {@code null}
     * @param bestP the level with the highest speedup
     * @param bestSpeedup that speedup
     * @param efficientUpTo the largest {@code p} whose efficiency is at least 50%, or {@code null} if none
     * @param trend how the Karp–Flatt metric changes, or {@code null} with fewer than two levels above 1
     * @param superlinear whether some level's efficiency exceeds 1 by more than {@link #SUPERLINEAR_MARGIN}
     */
    public record Result(double baselineMs, List<Point> points, Double serialFraction, Double maxSpeedup,
            Double fitError, int bestP, double bestSpeedup, Integer efficientUpTo, Trend trend, boolean superlinear) {
    }

    /**
     * Analyses a series.
     *
     * @param baselineMs baseline time, positive
     * @param levels measured levels (any order, each {@code p ≥ 1}, positive times)
     * @return the analysis
     */
    public static Result fit(double baselineMs, List<Level> levels) {
        if (!(baselineMs > 0) || levels.isEmpty()) {
            throw new IllegalArgumentException("A positive baseline and at least one level are required");
        }
        List<Level> sorted = levels.stream().sorted(Comparator.comparingInt(Level::p)).toList();
        boolean superlinear = sorted.stream()
                .anyMatch(l -> baselineMs / l.timeMs() / l.p() > 1 + SUPERLINEAR_MARGIN);
        double numerator = 0;
        double denominator = 0;
        for (Level l : sorted) {
            double x = 1.0 / l.p();
            double y = l.timeMs() / baselineMs;
            numerator += (1 - x) * (y - x);
            denominator += (1 - x) * (1 - x);
        }
        Double f = denominator == 0 || superlinear ? null : Math.max(0, Math.min(1, numerator / denominator));

        List<Point> points = new ArrayList<>();
        double squared = 0;
        for (Level l : sorted) {
            double speedup = baselineMs / l.timeMs();
            Double karpFlatt = l.p() > 1 ? (1 / speedup - 1.0 / l.p()) / (1 - 1.0 / l.p()) : null;
            Double predicted = f == null ? null : 1 / (f + (1 - f) / l.p());
            if (predicted != null) {
                double e = (speedup - predicted) / speedup;
                squared += e * e;
            }
            points.add(new Point(l.p(), l.timeMs(), speedup, speedup / l.p(), karpFlatt, predicted));
        }
        Point best = points.stream().max(Comparator.comparingDouble(Point::speedup)).orElseThrow();
        Integer efficientUpTo = points.stream().filter(p -> p.efficiency() >= EFFICIENT).map(Point::p)
                .max(Integer::compare).orElse(null);
        List<Point> multi = points.stream().filter(p -> p.karpFlatt() != null).toList();
        Trend trend = null;
        if (multi.size() >= 2) {
            double first = multi.get(0).karpFlatt();
            double last = multi.get(multi.size() - 1).karpFlatt();
            double tolerance = 0.02 + 0.25 * Math.abs(first);
            trend = last > first + tolerance ? Trend.RISING : last < first - tolerance ? Trend.FALLING : Trend.STEADY;
        }
        return new Result(baselineMs, points, f, f == null || f == 0 ? null : 1 / f,
                f == null ? null : Math.sqrt(squared / points.size()), best.p(), best.speedup(), efficientUpTo, trend,
                superlinear);
    }
}
