package org.districompute.app.report;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import org.districompute.app.study.ScalingFit;
import org.districompute.app.study.StudyViews.AlgorithmGrowth;
import org.districompute.app.study.StudyViews.AlgorithmStrategy;
import org.districompute.app.study.StudyViews.ModeRanking;
import org.districompute.app.study.StudyViews.ModeResult;
import org.districompute.app.study.StudyViews.StrategyView;
import org.districompute.app.study.StudyViews.Finding;
import org.districompute.app.study.StudyViews.FitView;
import org.districompute.app.study.StudyViews.PointResult;
import org.districompute.app.study.StudyViews.ProgramRow;
import org.districompute.app.study.StudyViews.ProgramView;
import org.districompute.app.study.StudyViews.ScalingView;
import org.districompute.app.study.StudyViews.SeriesView;
import org.districompute.app.study.StudyViews.SizeComparison;
import org.districompute.app.study.StudyViews.StudyView;

/** The findings report of a study ({@code docs/studies.md}): PDF with charts, or CSV of its points. */
final class StudyReports {

    private static final DateTimeFormatter READABLE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'")
            .withZone(ZoneOffset.UTC);

    private StudyReports() {
    }

    /**
     * One row per point with its measurements and, in a scaling study, its speedup.
     *
     * @param study the study
     * @return CSV bytes
     */
    static byte[] csv(StudyView study) {
        CsvTable csv = new CsvTable(List.of("study_id", "study_kind", "position", "label", "algorithm", "mode",
                "level", "size", "experiment_id", "status", "completed_runs", "repetitions", "time_ms",
                "median_time_ms", "time_cv",
                "memory_bytes", "memory_cv", "speedup", "efficiency", "karp_flatt", "amdahl_speedup",
                "gpu_transfer_share"));
        ScalingFit.Result fit = study.scaling() == null ? null : study.scaling().fit();
        for (PointResult p : study.points()) {
            ScalingFit.Point s = fit == null || p.level() == null ? null : fit.points().stream()
                    .filter(q -> q.p() == p.level()).findFirst().orElse(null);
            ModeResult m = study.strategy() == null ? null : study.strategy().algorithms().stream()
                    .filter(a -> a.algorithm().equals(p.algorithm())).flatMap(a -> a.modes().stream())
                    .filter(r -> r.mode().equals(p.mode())).findFirst().orElse(null);
            csv.row(Arrays.asList(study.id(), study.kind(), p.position(), p.label(), p.algorithm(), p.mode(),
                    p.level(), p.size(), p.experimentId(), p.status(), p.completedRuns(), p.repetitions(), p.timeMs(),
                    p.medianTimeMs(), p.timeCv(), p.memoryBytes(), p.memoryCv(),
                    // Boxed on both sides: a primitive branch would unbox a missing strategy value (null).
                    s != null ? (Double) s.speedup() : m == null ? null : m.speedup(),
                    s != null ? (Double) s.efficiency() : m == null ? null : m.efficiency(),
                    s == null ? null : s.karpFlatt(),
                    s == null ? null : s.amdahlSpeedup(), m == null ? null : m.transferShare()));
        }
        return csv.bytes();
    }

    /**
     * The PDF report: summary, findings, charts, tables and the method.
     *
     * @param study the study
     * @param footer page footer
     * @param created creation time
     * @param now generation time
     * @return PDF bytes
     */
    static byte[] pdf(StudyView study, String footer, Calendar created, Instant now) {
        boolean scaling = study.scaling() != null;
        boolean strategy = study.strategy() != null;
        boolean program = study.program() != null;
        String subject = program ? study.program().definition().programName() : scaling ? study.points().get(0).algorithm() + ", " + study.scaling().unit()
                : strategy ? String.join(", ", study.strategy().algorithms().stream()
                        .map(AlgorithmStrategy::algorithm).toList())
                : String.join(", ", study.complexity().algorithms().stream().map(AlgorithmGrowth::algorithm)
                        .toList());
        PdfReport pdf = new PdfReport(plain("Study report: " + study.name()), plain((program ? "Program comparison: "
                : scaling ? "Scaling study of " : strategy ? "Strategy comparison of " : "Complexity study of ")
                + subject), footer, created);
        pdf.keyValues(List.of(kv("Study", study.id()), kv("Owner", study.owner()),
                kv("Created", READABLE.format(study.createdAt())), kv("Status", study.status() + (study.complete()
                        ? "" : " (the analysis is provisional)")),
                kv("Experiments", study.points().size() + ", each with " + study.warmUpRuns()
                        + " warm-up run and " + study.repetitions() + " measured run"
                        + (study.repetitions() == 1 ? "" : "s")),
                kv("Time", ("EXECUTION_TIME".equals(study.basis()) ? "Core's execution time" : "wall time")
                        + ", fastest measured run"),
                kv("Generated", READABLE.format(now))));

        pdf.heading("Findings");
        for (String severity : List.of("WARNING", "INFO", "NOTE")) {
            for (Finding f : study.findings()) {
                if (f.severity().equals(severity)) {
                    pdf.bullet(plain(f.title() + ": " + f.text()));
                }
            }
        }
        if (program) {
            programSections(pdf, study.program());
        } else if (scaling) {
            scalingSections(pdf, study.scaling(), study.points());
        } else if (strategy) {
            strategySections(pdf, study.strategy());
        } else {
            complexitySections(pdf, study);
        }
        pdf.heading("Experiments");
        List<String[]> rows = new ArrayList<>();
        for (PointResult p : study.points()) {
            rows.add(new String[] {String.valueOf(p.position()), plain(p.label()), p.status(),
                p.completedRuns() + "/" + p.repetitions(), p.experimentId() == null ? "-" : p.experimentId()});
        }
        pdf.table(new String[] {"#", "Point", "Status", "Runs", "Experiment"}, new float[] {4, 30, 12, 7, 47},
                rows, false, false, false, false, true);
        pdf.heading("Method");
        method(pdf, scaling, strategy || program);
        if (strategy) {
            pdf.paragraph("A strategy comparison runs every algorithm with the same parameters in each execution "
                    + "mode: sequentially on one core (the baseline), on all the server's threads, on the connected "
                    + "workers and on the GPU. Speedup = sequential time / time in the mode. For GPU runs the time "
                    + "includes copying the inputs to the GPU and the result back; the share of that copying is "
                    + "reported separately. Every result, GPU results included, is verified by Core on the CPU.");
        }
        return pdf.finish();
    }

    private static void strategySections(PdfReport pdf, StrategyView s) {
        pdf.heading("Execution modes compared");
        List<String> modes = s.modes();
        List<String> headers = new ArrayList<>(List.of("Algorithm"));
        modes.forEach(m -> headers.add(plain(StudyServiceNames.label(m))));
        headers.add("Fastest");
        float[] widths = new float[headers.size()];
        widths[0] = 24;
        for (int i = 1; i < widths.length; i++) {
            widths[i] = 76f / (widths.length - 1);
        }
        List<String[]> rows = new ArrayList<>();
        for (AlgorithmStrategy a : s.algorithms()) {
            String[] row = new String[headers.size()];
            row[0] = plain(a.displayName());
            for (int i = 0; i < modes.size(); i++) {
                String mode = modes.get(i);
                ModeResult r = a.modes().stream().filter(x -> x.mode().equals(mode)).findFirst().orElse(null);
                row[i + 1] = r == null ? "not run" : r.timeMs() == null ? r.status().toLowerCase(Locale.ROOT)
                        : millis(r.timeMs()) + (r.speedup() == null ? ""
                                : String.format(Locale.ROOT, " (%.2fx)", r.speedup()));
            }
            row[row.length - 1] = a.fastest() == null ? "-" : plain(StudyServiceNames.label(a.fastest()));
            rows.add(row);
        }
        pdf.table(headers.toArray(String[]::new), widths, rows);
        pdf.paragraph("Each cell: the fastest measured run and, in brackets, the speedup over the sequential run.");
        List<ModeRanking> ranked = s.ranking().stream().filter(r -> r.meanSpeedup() != null).toList();
        if (!ranked.isEmpty()) {
            pdf.barChart("Mean speedup over sequential (geometric mean across algorithms)",
                    ranked.stream().map(r -> plain(r.label())).toList(),
                    ranked.stream().map(ModeRanking::meanSpeedup).toList(),
                    v -> String.format(Locale.ROOT, "%.2fx", v), 1.0);
        }
        if (!s.skipped().isEmpty()) {
            pdf.heading("Not run here");
            s.skipped().forEach(line -> pdf.bullet(plain(line)));
        }
    }

    private static void programSections(PdfReport pdf, ProgramView p) {
        pdf.heading("Configurations compared");
        if (p.recommendation() != null) {
            pdf.paragraph(plain("Recommendation: " + p.recommendation()));
        }
        List<String[]> rows = new ArrayList<>();
        for (ProgramRow r : p.rows()) {
            rows.add(new String[] {plain(r.label()), r.status().toLowerCase(Locale.ROOT),
                r.programMs() == null ? "-" : millis(r.programMs()),
                r.endToEndMs() == null ? "-" : millis(r.endToEndMs()),
                r.speedup() == null ? "-" : String.format(Locale.ROOT, "%.2fx", r.speedup()),
                r.matchesBaseline() == null ? "-" : r.matchesBaseline() ? "same" : "DIFFERENT"});
        }
        pdf.table(new String[] {"Configuration", "Status", "Program time", "End to end", "Speedup", "Result"},
                new float[] {40, 11, 13, 13, 11, 12}, rows);
        pdf.paragraph("Program time is measured inside the JVM that ran the program (starting it is not counted); "
                + "end to end is Core's execution time of the run. Speedups are against " + plain(p.baseline() == null
                        ? "the first configuration" : p.baseline()) + ".");
        pdf.paragraph(plain(p.gpu()));
    }

    /** Mode names as the strategy study shows them. */
    private static final class StudyServiceNames {
        static String label(String mode) {
            return switch (mode) {
                case "SEQUENTIAL_CPU" -> "Sequential CPU";
                case "MULTITHREADED_CPU" -> "Parallel CPU";
                case "DISTRIBUTED_CPU" -> "Distributed";
                case "GPU" -> "GPU";
                default -> mode;
            };
        }
    }

    private static void scalingSections(PdfReport pdf, ScalingView s, List<PointResult> points) {
        pdf.heading("Speedup");
        ScalingFit.Result fit = s.fit();
        String unit = s.unit();
        if (fit == null) {
            pdf.paragraph("No speedup can be computed until the baseline and a level have completed.");
        } else {
            pdf.keyValues(List.of(kv("Baseline", ("SEQUENTIAL".equals(s.baseline()) ? "the sequential run, "
                            : "one " + unit.replaceAll("s$", "") + ", ") + ReportService.ms(s.baselineMs())),
                    kv("Best speedup", String.format(Locale.ROOT, "%.2fx with %d %s", fit.bestSpeedup(), fit.bestP(),
                            unit)),
                    kv("Efficient up to", fit.efficientUpTo() == null ? "no level reaches 50%"
                            : fit.efficientUpTo() + " " + unit + " (efficiency at least 50%)"),
                    kv("Amdahl serial fraction", fit.superlinear() || fit.serialFraction() == null ? "not estimated"
                            : String.format(Locale.ROOT, "%.1f%%, bound %s, model error %.0f%%",
                                    100 * fit.serialFraction(), fit.maxSpeedup() == null ? "none"
                                            : String.format(Locale.ROOT, "%.1fx", fit.maxSpeedup()),
                                    100 * fit.fitError())),
                    kv("Karp-Flatt trend", fit.trend() == null ? "-" : fit.trend().name().toLowerCase(Locale.ROOT)),
                    kv("Machine", s.localCores() + " cores")));
            List<double[]> measured = fit.points().stream().map(p -> new double[] {p.p(), p.speedup()}).toList();
            List<double[]> ideal = fit.points().stream().map(p -> new double[] {p.p(), p.p()}).toList();
            List<PdfReport.Series> series = new ArrayList<>(List.of(new PdfReport.Series("Measured speedup", measured,
                    false), new PdfReport.Series("Ideal (speedup = " + unit + ")", ideal, true)));
            if (!fit.superlinear() && fit.serialFraction() != null) {
                series.add(new PdfReport.Series(String.format(Locale.ROOT, "Amdahl, f = %.1f%%",
                        100 * fit.serialFraction()), fit.points().stream().map(p -> new double[] {p.p(),
                            p.amdahlSpeedup()}).toList(), true));
            }
            pdf.lineChart("Speedup against the number of " + unit, series, true, false, "Number of " + unit,
                    "Speedup", StudyReports::whole, v -> String.format(Locale.ROOT, "%.1fx", v));
            pdf.lineChart("Time", List.of(new PdfReport.Series("Time", fit.points().stream()
                    .map(p -> new double[] {p.p(), p.timeMs()}).toList(), false)), true, true, "Number of " + unit,
                    "Milliseconds", StudyReports::whole, StudyReports::millis);
            List<String[]> rows = new ArrayList<>();
            for (ScalingFit.Point p : fit.points()) {
                PointResult point = points.stream().filter(q -> Integer.valueOf(p.p()).equals(q.level())).findFirst()
                        .orElse(null);
                rows.add(new String[] {String.valueOf(p.p()), ReportService.ms(p.timeMs()), cv(point),
                    String.format(Locale.ROOT, "%.2fx", p.speedup()),
                    String.format(Locale.ROOT, "%.0f%%", 100 * p.efficiency()),
                    p.karpFlatt() == null ? "-" : String.format(Locale.ROOT, "%.3f", p.karpFlatt()),
                    p.amdahlSpeedup() == null || fit.superlinear() ? "-"
                            : String.format(Locale.ROOT, "%.2fx", p.amdahlSpeedup())});
            }
            pdf.table(new String[] {capitalized(unit), "Time", "Variation", "Speedup", "Efficiency",
                "Karp-Flatt", "Amdahl model"}, new float[] {10, 16, 13, 13, 14, 14, 20}, rows);
        }
    }

    private static void complexitySections(PdfReport pdf, StudyView study) {
        List<AlgorithmGrowth> algorithms = study.complexity().algorithms();
        pdf.heading("Growth", PdfReport.lineChartHeight(algorithms.size()));
        List<PdfReport.Series> times = new ArrayList<>();
        List<PdfReport.Series> memory = new ArrayList<>();
        for (AlgorithmGrowth a : algorithms) {
            List<PointResult> own = study.points().stream().filter(p -> p.algorithm().equals(a.algorithm())).toList();
            times.add(new PdfReport.Series(a.displayName(), own.stream().filter(p -> p.timeMs() != null)
                    .map(p -> new double[] {p.size(), p.timeMs()}).toList(), false));
            memory.add(new PdfReport.Series(a.displayName(), own.stream().filter(p -> p.memoryBytes() != null)
                    .map(p -> new double[] {p.size(), p.memoryBytes()}).toList(), false));
        }
        String size = algorithms.stream().map(AlgorithmGrowth::sizeDescription).distinct().count() == 1
                ? capitalized(algorithms.get(0).sizeDescription()) + " (n)" : "Size n";
        pdf.lineChart("Time against the problem size (on log-log axes, the slope is the exponent)", times,
                true, true, size, "Milliseconds", StudyReports::whole, StudyReports::millis);
        if (memory.stream().anyMatch(s -> !s.points().isEmpty())) {
            // Plotted in B, KiB or MiB (by the largest value) so that the ticks fall on round numbers of that unit.
            double largest = memory.stream().flatMap(s -> s.points().stream()).mapToDouble(p -> p[1]).max().orElse(1);
            int power = largest >= 1024 * 1024 ? 2 : largest >= 1024 ? 1 : 0;
            double unit = Math.pow(1024, power);
            String unitName = List.of("B", "KiB", "MiB").get(power);
            List<PdfReport.Series> scaled = memory.stream().map(s -> new PdfReport.Series(s.name(), s.points().stream()
                    .map(p -> new double[] {p[0], p[1] / unit}).toList(), s.dashed())).toList();
            pdf.lineChart("Memory allocated by the computation against the problem size", scaled, true, true, size,
                    unitName, StudyReports::whole, v -> whole(v) + " " + unitName);
        }
        List<String[]> summary = new ArrayList<>();
        for (AlgorithmGrowth a : algorithms) {
            summary.add(new String[] {plain(a.displayName()), "time", plain(notation(a.time().declaredNotation())),
                exponent(a.time()), plain(notation(a.time().bestNotation())), verdict(a.time().verdict())});
            if (a.memory() != null) {
                summary.add(new String[] {"", "memory", plain(notation(a.memory().declaredNotation())),
                    exponent(a.memory()), plain(notation(a.memory().bestNotation())), verdict(a.memory().verdict())});
            }
        }
        pdf.table(new String[] {"Algorithm", "Measured", "Declared", "Exponent (expected)", "Best fit", "Verdict"},
                new float[] {20, 11, 15, 20, 15, 19}, summary);

        if (!study.complexity().comparison().isEmpty()) {
            pdf.heading("Times at common sizes");
            List<String> ids = algorithms.stream().map(AlgorithmGrowth::algorithm).toList();
            List<String> headers = new ArrayList<>(List.of("n"));
            algorithms.forEach(a -> headers.add(a.displayName()));
            headers.add("Slowest / fastest");
            List<String[]> rows = new ArrayList<>();
            for (SizeComparison c : study.complexity().comparison()) {
                List<String> row = new ArrayList<>(List.of(whole(c.size())));
                ids.forEach(id -> row.add(ReportService.ms(c.timeMs().get(id))));
                row.add(String.format(Locale.ROOT, "%.1fx", c.ratio()));
                rows.add(row.toArray(String[]::new));
            }
            float[] widths = new float[headers.size()];
            Arrays.fill(widths, 1);
            pdf.table(headers.stream().map(StudyReports::plain).toArray(String[]::new), widths, rows);
        }

        for (AlgorithmGrowth a : algorithms) {
            pdf.heading(plain(a.displayName() + " (" + a.algorithm() + ")"));
            pdf.keyValues(List.of(kv("Size n", plain(a.sizeDescription() + ", set through "
                    + String.join(", ", a.sizeParameters()))), kv("Core's note", plain(a.note() == null
                            || a.note().isBlank() ? "-" : a.note()))));
            List<String[]> rows = new ArrayList<>();
            for (PointResult p : study.points()) {
                if (p.algorithm().equals(a.algorithm())) {
                    rows.add(new String[] {whole(p.size()), ReportService.ms(p.timeMs()),
                        ReportService.ms(p.medianTimeMs()), cv(p),
                        p.memoryBytes() == null ? "-" : ReportService.bytes(Math.round(p.memoryBytes())),
                        p.completedRuns() + "/" + p.repetitions()});
                }
            }
            pdf.table(new String[] {"n", "Time (fastest)", "Median", "Variation", "Memory allocated", "Runs"},
                    new float[] {15, 17, 15, 13, 24, 10}, rows);
            fits(pdf, "Time", a.time());
            if (a.memory() != null) {
                fits(pdf, "Memory", a.memory());
            }
        }
    }

    private static void fits(PdfReport pdf, String what, SeriesView series) {
        pdf.paragraph(plain(what + ": " + series.explanation()));
        if (series.fits().isEmpty()) {
            return;
        }
        List<String[]> rows = new ArrayList<>();
        for (FitView f : series.fits()) {
            rows.add(new String[] {plain(notation(f.notation())) + (f.complexity().equals(series.declared())
                    ? " (declared)" : ""), String.format(Locale.ROOT, "%.1f%%", 100 * f.relativeError()),
                String.format(Locale.ROOT, "%.2f", f.expectedExponent()), f.indistinguishable() ? "yes" : "no"});
        }
        pdf.table(new String[] {what + " class", "Fit error (RMS, relative)", "Expected exponent",
            "Fits as well as the best"}, new float[] {28, 26, 20, 26}, rows);
    }

    private static void method(PdfReport pdf, boolean scaling, boolean strategy) {
        pdf.paragraph("Every point is an ordinary experiment of the study's batch, run one after another so that "
                + "they do not compete for the machine. Its first run warms up the JVM (class loading, just-in-time "
                + "compilation) and is not analysed. Of the following runs, the fastest is analysed: interference "
                + "from other processes, garbage collection and the operating system only ever adds time, so the "
                + "fastest run is the least disturbed one (the median is reported alongside). Times are Core's "
                + "execution time: partitioning, computation and aggregation, without validation, input generation "
                + "and verification.");
        if (scaling) {
            pdf.paragraph("Speedup S(p) = baseline time / time with p threads or workers; efficiency E(p) = S(p) / p. "
                    + "The Karp-Flatt metric e(p) = (1/S(p) - 1/p) / (1 - 1/p) is the serial fraction the "
                    + "measurements imply at each p: constant under Amdahl's law, rising when overhead grows with p. "
                    + "Amdahl's law S(p) = 1 / (f + (1 - f) / p) is fitted by least squares on 1/S, which is linear "
                    + "in 1/p; 1/f bounds the speedup. Neither model applies to superlinear speedups.");
        } else if (!strategy) {
            pdf.paragraph("Each of Core's growth classes g(n) is fitted to the times as c * g(n) by least squares on "
                    + "the relative error, so small and large sizes weigh alike. Classes whose error is within 1.25 "
                    + "times the best error plus the larger of 3% and the spread of repeated runs fit as well as the "
                    + "best: the measurements cannot tell them apart. The declared class is consistent when it is one "
                    + "of them; when they range over more than one exponent, no verdict is given. The measured "
                    + "exponent is the slope of log(time) against log(n). Memory is the heap the computation "
                    + "allocated (Core's allocated_memory), which counts freed and reused memory again.");
        }
    }

    private static String exponent(SeriesView s) {
        if (s.measuredExponent() == null) {
            return "-";
        }
        return String.format(Locale.ROOT, "%.2f", s.measuredExponent()) + (s.declaredExponent() == null
                || s.declaredExponent().isNaN() ? "" : String.format(Locale.ROOT, " (%.2f)", s.declaredExponent()));
    }

    private static String verdict(String verdict) {
        return switch (verdict) {
            case "CONSISTENT" -> "consistent";
            case "GROWS_FASTER" -> "grows faster";
            case "GROWS_SLOWER" -> "grows more slowly";
            default -> "no verdict";
        };
    }

    private static String cv(PointResult p) {
        return p == null || p.timeCv() == null ? "-" : String.format(Locale.ROOT, "%.0f%%", 100 * p.timeCv());
    }

    private static String notation(String notation) {
        return notation == null ? "-" : notation;
    }

    private static String whole(double value) {
        return value == Math.rint(value) ? String.format(Locale.ROOT, "%,d", (long) value)
                : String.format(Locale.ROOT, "%.2f", value);
    }

    private static String millis(double value) {
        return value >= 1000 ? String.format(Locale.ROOT, "%.3g s", value / 1000)
                : value >= 1 ? String.format(Locale.ROOT, "%.3g ms", value) : String.format(Locale.ROOT, "%.2g ms",
                        value);
    }

    private static String capitalized(String text) {
        return text == null || text.isEmpty() ? "" : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    /** Replaces the symbols the standard PDF fonts cannot show. */
    static String plain(String text) {
        if (text == null) {
            return "-";
        }
        return text.replace("√n", "sqrt n").replace("√", "sqrt ").replace("→", "->").replace("≥", ">=")
                .replace("≤", "<=").replace("–", "-").replace("≈", "~");
    }

    private static String[] kv(String key, String value) {
        return new String[] {key, value == null ? "-" : value};
    }
}
