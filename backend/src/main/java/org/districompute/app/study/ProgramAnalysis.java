package org.districompute.app.study;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.districompute.app.study.StudyViews.AlgorithmGrowth;
import org.districompute.app.study.StudyViews.Finding;
import org.districompute.app.study.StudyViews.PointResult;
import org.districompute.app.study.StudyViews.ProgramDefinition;
import org.districompute.app.study.StudyViews.ProgramRow;
import org.districompute.app.study.StudyViews.ProgramView;
import org.districompute.app.study.StudyViews.SeriesView;
import org.districompute.app.study.StudyViews.StudyDefinition;
import org.districompute.app.study.StudyViews.StudyPoint;

/**
 * Analysis of a program comparison ({@code docs/program-lab.md}). Times are the program's own, measured inside the
 * JVM that ran it (so starting that JVM is not counted), from the fastest measured run of each configuration; the
 * end-to-end time Core measured is reported next to it.
 */
final class ProgramAnalysis {

    static final String GPU_NOTE = "GPU execution does not apply to your programs: they run on the JVM, and a GPU "
            + "needs CUDA kernels. DistriCompute has CUDA kernels for its built-in matrix multiplication, matrix "
            + "addition, Mandelbrot and Monte Carlo algorithms: compare those on a GPU in a strategy study.";

    private ProgramAnalysis() {
    }

    /**
     * Measurements of one configuration.
     *
     * @param programMs program time of each completed run
     * @param digest the result's digest
     * @param preview output or result preview
     * @param error failure message, or {@code null}
     */
    record Measured(List<Double> programMs, String digest, String preview, String error) {
    }

    static ProgramView analyse(StudyDefinition d, List<PointResult> points, Map<Integer, Measured> measured,
            List<Finding> findings) {
        ProgramDefinition p = d.program();
        Map<Integer, StudyPoint> defined = new TreeMap<>();
        d.points().forEach(sp -> defined.put(sp.position(), sp));
        List<ProgramRow> rows = new ArrayList<>();
        for (PointResult point : points) {
            StudyPoint sp = defined.get(point.position());
            Measured m = measured.getOrDefault(point.position(), new Measured(List.of(), null, null, null));
            Double best = m.programMs().stream().min(Double::compare).orElse(null);
            rows.add(new ProgramRow(point.position(), point.label(), sp == null ? null : sp.variant(), point.mode(),
                    point.level(), point.size(), point.status(), point.experimentId(), best, point.timeMs(), null,
                    m.digest(), null, m.preview(), m.error()));
        }
        return "MAIN".equals(p.kind()) ? main(p, d, rows, findings) : benchmark(p, d, rows, findings);
    }

    private static ProgramRow with(ProgramRow r, Double speedup, Boolean matches) {
        return new ProgramRow(r.position(), r.label(), r.variant(), r.mode(), r.threads(), r.size(), r.status(),
                r.experimentId(), r.programMs(), r.endToEndMs(), r.programMs() == null ? null : speedup, r.digest(),
                matches, r.preview(), r.error());
    }

    private static ProgramView main(ProgramDefinition p, StudyDefinition d, List<ProgramRow> rows,
            List<Finding> findings) {
        ProgramRow serial = rows.stream().filter(r -> "SEQUENTIAL_CPU".equals(r.mode()) && r.programMs() != null)
                .findFirst().orElse(null);
        List<ProgramRow> out = new ArrayList<>();
        for (ProgramRow r : rows) {
            Double speedup = serial == null || r.programMs() == null || r.programMs() <= 0 ? null
                    : serial.programMs() / r.programMs();
            Boolean matches = serial == null || r.digest() == null ? null : serial.digest().equals(r.digest());
            out.add(with(r, speedup, matches));
        }
        Set<String> digests = out.stream().map(ProgramRow::digest).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Boolean identical = digests.isEmpty() ? null : digests.size() == 1;
        ProgramRow fastest = out.stream().filter(r -> r.programMs() != null)
                .min(Comparator.comparingDouble(ProgramRow::programMs)).orElse(null);
        ProgramRow parallel = out.stream().filter(r -> "MULTITHREADED_CPU".equals(r.mode())
                && (r.variant() == null || "DEFAULT".equals(r.variant())) && r.speedup() != null).findFirst()
                .orElse(null);
        ProgramRow distributed = out.stream().filter(r -> "DISTRIBUTED_CPU".equals(r.mode()) && r.speedup() != null)
                .findFirst().orElse(null);
        StringBuilder text = new StringBuilder();
        if (fastest != null) {
            text.append(String.format(Locale.ROOT, "Fastest: %s (%s).", fastest.label(), Numbers.millis(
                    fastest.programMs())));
        }
        if (parallel != null) {
            double s = parallel.speedup();
            text.append(String.format(Locale.ROOT, " On all cores it took %s, %.2f× the speed of one core: ",
                    Numbers.millis(parallel.programMs()), s));
            text.append(s >= 1.5 ? "your program uses several cores."
                    : s >= 0.9 ? "your program is effectively single-threaded, so more cores do not help it. "
                            + "To use them, write parallel versions of its algorithm (the algorithm-comparison "
                            + "template) and compare them."
                            : "it was slower on all cores (more cores bring overhead it cannot use).");
        }
        if (distributed != null) {
            text.append(String.format(Locale.ROOT, " On the workers: %s (%.2f×)%s.",
                    Numbers.millis(distributed.programMs()), distributed.speedup(), p.inputSets() > 1
                            ? ", with the input sets spread over them" : ", one run on one worker"));
        }
        String recommendation = text.toString().strip();
        if (!recommendation.isEmpty()) {
            findings.add(new Finding("INFO", "Recommendation", recommendation));
        }
        out.stream().filter(r -> r.variant() != null && !"DEFAULT".equals(r.variant()) && r.programMs() != null)
                .min(Comparator.comparingDouble(ProgramRow::programMs)).ifPresent(gc -> findings.add(new Finding(
                        "INFO", "JVM settings", "Of the garbage collectors, " + gc.variant().toLowerCase(Locale.ROOT)
                                + " was fastest (" + Numbers.millis(gc.programMs()) + ").")));
        output(identical, out, findings);
        common(p, d, out, findings);
        return new ProgramView(p, serial == null ? null : serial.label(), out, List.of(), recommendation.isEmpty()
                ? null : recommendation, identical, GPU_NOTE);
    }

    private static ProgramView benchmark(ProgramDefinition p, StudyDefinition d, List<ProgramRow> rows,
            List<Finding> findings) {
        Map<Long, ProgramRow> bestSequential = new TreeMap<>();
        Map<Long, String> reference = new TreeMap<>();
        for (ProgramRow r : rows) {
            if (r.size() == null) {
                continue;
            }
            if ("SEQUENTIAL_CPU".equals(r.mode()) && r.programMs() != null) {
                bestSequential.merge(r.size(), r, (a, b) -> a.programMs() <= b.programMs() ? a : b);
            }
            if (r.digest() != null) {
                reference.putIfAbsent(r.size(), r.digest());
            }
        }
        List<ProgramRow> out = new ArrayList<>();
        boolean allSame = true;
        boolean any = false;
        for (ProgramRow r : rows) {
            ProgramRow base = r.size() == null ? null : bestSequential.get(r.size());
            Double speedup = base == null || r.programMs() == null || r.programMs() <= 0 ? null
                    : base.programMs() / r.programMs();
            Boolean matches = r.digest() == null || r.size() == null ? null : reference.get(r.size()).equals(r.digest());
            if (matches != null) {
                any = true;
                allSame &= matches;
            }
            out.add(with(r, speedup, matches));
        }
        Boolean identical = any ? allSame : null;

        List<AlgorithmGrowth> growth = new ArrayList<>();
        for (String variant : p.variants()) {
            List<PointResult> series = out.stream().filter(r -> variant.equals(r.variant())
                    && "SEQUENTIAL_CPU".equals(r.mode()) && r.programMs() != null && r.size() != null)
                    .map(r -> new PointResult(r.position(), r.label(), variant, r.mode(), null, r.size(), null,
                            r.status(), 1, 1, r.programMs(), r.programMs(), null, null, null)).toList();
            if (series.size() >= 2) {
                SeriesView time = StudyService.series(series, PointResult::timeMs, PointResult::timeCv, null,
                        "the time");
                growth.add(new AlgorithmGrowth(variant, variant, "problem size n", List.of("size"), null, time, null));
                findings.add(new Finding(time.measuredExponent() == null ? "NOTE" : "INFO", variant + ": growth",
                        time.explanation()));
            }
        }

        String recommendation = null;
        Long largest = out.stream().map(ProgramRow::size).filter(Objects::nonNull).max(Long::compare).orElse(null);
        if (largest != null) {
            List<ProgramRow> atLargest = out.stream().filter(r -> largest.equals(r.size()) && r.programMs() != null
                    && !Boolean.FALSE.equals(r.matchesBaseline())).toList();
            ProgramRow fastest = atLargest.stream().min(Comparator.comparingDouble(ProgramRow::programMs))
                    .orElse(null);
            ProgramRow slowest = atLargest.stream().filter(r -> "SEQUENTIAL_CPU".equals(r.mode()))
                    .max(Comparator.comparingDouble(ProgramRow::programMs)).orElse(null);
            ProgramRow base = bestSequential.get(largest);
            if (fastest != null && base != null) {
                StringBuilder text = new StringBuilder(String.format(Locale.ROOT, "For n = %s, use %s%s: %s",
                        Numbers.compact(largest), fastest.variant(), describe(fastest),
                        Numbers.millis(fastest.programMs())));
                if (fastest.position() != base.position()) {
                    text.append(String.format(Locale.ROOT, ", %.2f× faster than the best sequential algorithm (%s, "
                            + "%s)", fastest.speedup(), base.variant(), Numbers.millis(base.programMs())));
                }
                if (slowest != null && slowest.position() != fastest.position()
                        && slowest.programMs() > fastest.programMs()) {
                    text.append(String.format(Locale.ROOT, " and %.1f× faster than the slowest (%s)",
                            slowest.programMs() / fastest.programMs(), slowest.variant()));
                }
                recommendation = text.append('.').toString();
                findings.add(new Finding("INFO", "Recommendation", recommendation));
            }
            Long smallest = out.stream().map(ProgramRow::size).filter(Objects::nonNull).min(Long::compare)
                    .orElse(null);
            ProgramRow small = smallest == null ? null : bestSequential.get(smallest);
            if (small != null && base != null && !Objects.equals(small.variant(), base.variant())) {
                findings.add(new Finding("INFO", "Crossover", "At n = " + Numbers.compact(smallest) + " "
                        + small.variant() + " is the fastest sequential algorithm, but at n = "
                        + Numbers.compact(largest) + " " + base.variant() + " is: the better algorithm depends on "
                        + "the size."));
            }
        }
        output(identical, out, findings);
        common(p, d, out, findings);
        return new ProgramView(p, "the best sequential algorithm at each size", out, growth, recommendation,
                identical, GPU_NOTE);
    }

    private static String describe(ProgramRow r) {
        return switch (r.mode()) {
            case "MULTITHREADED_CPU" -> " on " + r.threads() + " thread" + (r.threads() != null && r.threads() == 1
                    ? "" : "s");
            case "DISTRIBUTED_CPU" -> " on the workers";
            default -> " (sequential)";
        };
    }

    private static void output(Boolean identical, List<ProgramRow> rows, List<Finding> findings) {
        if (Boolean.TRUE.equals(identical)) {
            findings.add(new Finding("INFO", "Same result everywhere", "Every configuration that completed produced "
                    + "the same result, so they did the same work."));
        } else if (Boolean.FALSE.equals(identical)) {
            Set<String> differing = new TreeSet<>();
            rows.stream().filter(r -> Boolean.FALSE.equals(r.matchesBaseline())).forEach(r -> differing.add(r.label()));
            findings.add(new Finding("WARNING", "Results differ", "These configurations produced a different result "
                    + "from the reference: " + String.join("; ", differing) + ". A program whose output includes "
                    + "times, random values or iteration order of a HashMap differs by nature; otherwise one of them "
                    + "is wrong, and it is left out of the recommendation."));
        }
    }

    private static void common(ProgramDefinition p, StudyDefinition d, List<ProgramRow> rows,
            List<Finding> findings) {
        rows.stream().filter(r -> r.error() != null).forEach(r -> findings.add(new Finding("WARNING", r.label()
                + " failed", r.error())));
        if (!p.pinned()) {
            findings.add(new Finding("NOTE", "Serial runs not pinned", "This server cannot pin a process to one core "
                    + "(no taskset), so the serial run only told the JVM it has one processor."));
        }
        rows.stream().filter(r -> "DISTRIBUTED_CPU".equals(r.mode()) && r.programMs() != null
                && r.endToEndMs() != null && r.endToEndMs() > 2 * r.programMs()).findFirst()
                .ifPresent(r -> findings.add(new Finding("NOTE", "Overhead of the workers", String.format(Locale.ROOT,
                        "%s computed for %s but took %s end to end: starting JVMs on the workers, sending the program"
                                + " and collecting results cost the difference. It pays off for longer runs.",
                        r.label(), Numbers.millis(r.programMs()), Numbers.millis(r.endToEndMs())))));
        List<String> skipped = d.skipped() == null ? List.of() : d.skipped();
        if (!skipped.isEmpty()) {
            findings.add(new Finding("NOTE", "Not run", String.join("; ", skipped) + "."));
        }
        findings.add(new Finding("NOTE", "GPU", GPU_NOTE));
        findings.add(new Finding("NOTE", "How it was measured", "Each run started a separate JVM (memory-capped, "
                + "time-limited, no file or network access). The program's time is measured inside that JVM, so "
                + "starting it is not counted; the fastest measured run of each configuration is used. Serial runs "
                + "were pinned to one CPU core."));
    }
}
