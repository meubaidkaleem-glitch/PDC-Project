package org.districompute.app.study;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.districompute.core.algorithm.ComplexityClass;

/**
 * Fits measurements taken at several problem sizes to Core's growth classes ({@link ComplexityClass}), to compare
 * an algorithm's measured growth with the complexity Core declares for it.
 *
 * <p>For each class with growth {@code g(n)}, the one-parameter model {@code y ≈ c · g(n)} is fitted by least
 * squares on the <em>relative</em> error {@code (y − c·g(n)) / y}, so that the small sizes weigh as much as the large
 * ones; the fit's error is the root mean square of those relative errors. Independently, the measured exponent is
 * the slope of {@code log y} against {@code log n}; each class's expected exponent over the same range is
 * {@code log(g(n_max) / g(n_min)) / log(n_max / n_min)}.
 *
 * <p>Classes whose error is within {@link #TOLERANCE_FACTOR} × the best error plus a margin cannot be told apart by
 * these measurements; the declared class is consistent with the measurements when it is one of them. The margin is
 * the larger of {@link #TOLERANCE_MARGIN} and the measurements' own noise (the spread of repeated runs), since a
 * difference in fit smaller than the noise says nothing. When the classes that fit equally well range over more than
 * {@link #MAX_AMBIGUITY} in exponent, the measurements are too noisy, or follow no single class, and no verdict is
 * given.
 */
public final class GrowthFit {

    /** A class fits as well as the best one when its error is at most this factor of the best error, ... */
    static final double TOLERANCE_FACTOR = 1.25;
    /** ... plus at least this absolute margin (relative error). */
    static final double TOLERANCE_MARGIN = 0.03;
    /** Smallest number of sizes for a verdict. */
    static final int MIN_POINTS = 3;
    /** Smallest ratio between the largest and smallest size for a verdict. */
    static final double MIN_SPAN = 4;
    /**
     * Largest spread of expected exponents among the classes that fit equally well; beyond it, the measurements
     * cannot tell, say, O(n) from O(n²), and no verdict is given.
     */
    static final double MAX_AMBIGUITY = 1.0;

    private GrowthFit() {
    }

    /** Outcome of comparing a measured series with a declared class. */
    public enum Verdict {
        /** The declared class fits as well as any class. */
        CONSISTENT,
        /** The measurements grow faster than the declared class. */
        GROWS_FASTER,
        /** The measurements grow more slowly than the declared class. */
        GROWS_SLOWER,
        /** Too few sizes, or too narrow a range, for a verdict. */
        INSUFFICIENT_DATA
    }

    /**
     * One measurement.
     *
     * @param size problem size {@code n}
     * @param value measured value (time or bytes), positive
     */
    public record Point(double size, double value) {
    }

    /**
     * The fit of one class.
     *
     * @param complexity the class
     * @param notation its notation
     * @param coefficient fitted constant {@code c}
     * @param relativeError root mean square relative error of {@code c · g(n)}
     * @param expectedExponent the exponent the class predicts over the measured range
     * @param indistinguishable whether it fits as well as the best class
     */
    public record ClassFit(ComplexityClass complexity, String notation, double coefficient, double relativeError,
            double expectedExponent, boolean indistinguishable) {
    }

    /**
     * The result.
     *
     * @param points the measurements, by size
     * @param fits every applicable class, best first
     * @param best the best-fitting class, or {@code null} without enough data
     * @param measuredExponent slope of {@code log y} against {@code log n}, or {@code null} with fewer than two
     *        sizes
     * @param declared the declared class, or {@code null}
     * @param declaredExpectedExponent the exponent the declared class predicts, or {@code null}
     * @param verdict comparison of the declared class with the measurements
     * @param explanation the verdict in words
     */
    public record Result(List<Point> points, List<ClassFit> fits, ComplexityClass best, Double measuredExponent,
            ComplexityClass declared, Double declaredExpectedExponent, Verdict verdict, String explanation) {
    }

    /**
     * Fits a series.
     *
     * @param measured the measurements (any order; non-positive values are ignored)
     * @param declared the declared class, or {@code null}
     * @param quantity what is measured, in words, for example {@code "the time"}
     * @param noise relative spread of repeated measurements (for example their median coefficient of variation), 0
     *        if unknown
     * @return the result
     */
    public static Result fit(List<Point> measured, ComplexityClass declared, String quantity, double noise) {
        List<Point> points = measured.stream().filter(p -> p.size() > 0 && p.value() > 0 && Double.isFinite(p.value()))
                .sorted(Comparator.comparingDouble(Point::size)).toList();
        Double exponent = points.size() >= 2 ? slope(points) : null;
        if (points.size() < MIN_POINTS || points.get(points.size() - 1).size() / points.get(0).size() < MIN_SPAN) {
            String why = points.size() < MIN_POINTS
                    ? "Only " + points.size() + " size" + (points.size() == 1 ? "" : "s") + " with measurements; at "
                            + "least " + MIN_POINTS + " are needed to tell growth classes apart."
                    : "The sizes span less than a factor of " + (int) MIN_SPAN + ", too narrow to tell growth "
                            + "classes apart.";
            return new Result(points, List.of(), null, exponent, declared,
                    declared == null || points.size() < 2 ? null : expectedExponent(declared, points),
                    Verdict.INSUFFICIENT_DATA, why);
        }
        List<ClassFit> raw = new ArrayList<>();
        for (ComplexityClass c : ComplexityClass.values()) {
            ClassFit fit = fitClass(c, points);
            if (fit != null) {
                raw.add(fit);
            }
        }
        raw.sort(Comparator.comparingDouble(ClassFit::relativeError));
        double margin = Math.max(TOLERANCE_MARGIN, Double.isFinite(noise) ? noise : 0);
        double threshold = raw.get(0).relativeError() * TOLERANCE_FACTOR + margin;
        List<ClassFit> fits = raw.stream().map(f -> new ClassFit(f.complexity(), f.notation(), f.coefficient(),
                f.relativeError(), f.expectedExponent(), f.relativeError() <= threshold)).toList();
        ComplexityClass best = fits.get(0).complexity();
        Double declaredExponent = declared == null ? null : expectedExponent(declared, points);
        Verdict verdict;
        String explanation;
        double first = points.get(0).size();
        double last = points.get(points.size() - 1).size();
        String growth = String.format(java.util.Locale.ROOT, "From n = %s to n = %s (×%s), %s grew ×%s; the measured "
                + "exponent is %.2f, so doubling n multiplies it by about %.2f.", Numbers.compact(first),
                Numbers.compact(last), Numbers.compact(last / first), quantity,
                Numbers.compact(points.get(points.size() - 1).value() / points.get(0).value()), exponent,
                Math.pow(2, exponent));
        List<String> alike = fits.stream().filter(ClassFit::indistinguishable).map(ClassFit::notation).toList();
        double lowest = fits.stream().filter(ClassFit::indistinguishable).mapToDouble(ClassFit::expectedExponent)
                .min().orElse(0);
        double highest = fits.stream().filter(ClassFit::indistinguishable).mapToDouble(ClassFit::expectedExponent)
                .max().orElse(0);
        if (highest - lowest > MAX_AMBIGUITY) {
            verdict = Verdict.INSUFFICIENT_DATA;
            explanation = growth + String.format(java.util.Locale.ROOT, " No growth class fits clearly better than "
                    + "the others (the best fits %s with an error of %.0f%%, and classes from %s to %s fit about as "
                    + "well%s), so no verdict is given. Use more repetitions or larger sizes.", best.notation(),
                    100 * fits.get(0).relativeError(), notation(fits, lowest), notation(fits, highest),
                    noise > TOLERANCE_MARGIN ? String.format(java.util.Locale.ROOT, "; repeated runs differ by %.0f%%",
                            100 * noise) : "");
            return new Result(points, fits, best, exponent, declared, declaredExponent, verdict, explanation);
        }
        if (declared == null) {
            verdict = Verdict.INSUFFICIENT_DATA;
            explanation = growth + " Core declares no class to compare with; the best fit is "
                    + best.notation() + ".";
        } else {
            ClassFit declaredFit = fits.stream().filter(f -> f.complexity() == declared).findFirst().orElse(null);
            if (declaredFit != null && declaredFit.indistinguishable()) {
                verdict = Verdict.CONSISTENT;
                explanation = growth + " This is consistent with the declared " + declared.notation()
                        + (alike.size() > 1 ? " (over this range " + String.join(", ", alike)
                                + " fit equally well)." : ", the best fit.");
            } else {
                verdict = best.ordinal() > declared.ordinal() ? Verdict.GROWS_FASTER : Verdict.GROWS_SLOWER;
                explanation = growth + " That grows " + (verdict == Verdict.GROWS_FASTER ? "faster" : "more slowly")
                        + " than the declared " + declared.notation() + String.format(java.util.Locale.ROOT,
                                " (expected exponent %.2f); the best fit is %s.", declaredExponent, best.notation());
            }
        }
        return new Result(points, fits, best, exponent, declared, declaredExponent, verdict, explanation);
    }

    private static ClassFit fitClass(ComplexityClass c, List<Point> points) {
        double sumRatio = 0;
        double sumSquare = 0;
        for (Point p : points) {
            double g = c.growth(p.size());
            if (!(g > 0) || !Double.isFinite(g)) {
                return null;
            }
            double r = g / p.value();
            sumRatio += r;
            sumSquare += r * r;
        }
        double coefficient = sumRatio / sumSquare;
        double error = 0;
        for (Point p : points) {
            double e = (p.value() - coefficient * c.growth(p.size())) / p.value();
            error += e * e;
        }
        return new ClassFit(c, c.notation(), coefficient, Math.sqrt(error / points.size()),
                expectedExponent(c, points), false);
    }

    private static String notation(List<ClassFit> fits, double exponent) {
        return fits.stream().filter(f -> f.indistinguishable() && f.expectedExponent() == exponent).findFirst()
                .map(ClassFit::notation).orElse("?");
    }

    static double expectedExponent(ComplexityClass c, List<Point> points) {
        double first = points.get(0).size();
        double last = points.get(points.size() - 1).size();
        double ratio = c.growth(last) / c.growth(first);
        return ratio > 0 && Double.isFinite(ratio) ? Math.log(ratio) / Math.log(last / first) : Double.NaN;
    }

    static double slope(List<Point> points) {
        double mx = 0;
        double my = 0;
        for (Point p : points) {
            mx += Math.log(p.size());
            my += Math.log(p.value());
        }
        mx /= points.size();
        my /= points.size();
        double sxy = 0;
        double sxx = 0;
        for (Point p : points) {
            double dx = Math.log(p.size()) - mx;
            sxy += dx * (Math.log(p.value()) - my);
            sxx += dx * dx;
        }
        return sxx == 0 ? 0 : sxy / sxx;
    }
}
