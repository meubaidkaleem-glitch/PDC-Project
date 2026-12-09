package org.districompute.app.study;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.districompute.app.persistence.Enums.StudyKind;
import org.districompute.app.task.TaskDraft;

/** Request and response records of studies ({@code docs/studies.md}). */
public final class StudyViews {

    private StudyViews() {
    }

    /**
     * A new study.
     *
     * @param name name
     * @param kind {@code SCALING} or {@code COMPLEXITY}
     * @param task scaling: the task, in {@code MULTITHREADED_CPU} or {@code DISTRIBUTED_CPU} mode
     * @param levels scaling: thread or worker counts (default: powers of two up to the cores or workers available)
     * @param includeSequential scaling: also run the task sequentially as the baseline (default {@code true})
     * @param algorithms complexity and strategy: the algorithms to compare (complexity: each must declare its
     *     complexity)
     * @param sizes complexity: sizes per algorithm (default: the sizes Core suggests)
     * @param parameters complexity and strategy: other parameters per algorithm (default: Core's defaults)
     * @param repetitions measured runs per experiment (default 3), after one warm-up run; the fastest is analysed
     * @param modes strategy: the execution modes to compare (default: every mode that can run here; the sequential
     *     baseline is always included)
     * @param threads strategy: threads of the parallel CPU runs (default: all the server's processors)
     */
    public record CreateStudy(
            @NotBlank @Size(max = 160) String name,
            @NotNull StudyKind kind,
            @Valid TaskDraft task,
            @Size(max = 16) List<@NotNull @Min(1) @Max(1024) Integer> levels,
            Boolean includeSequential,
            @Size(max = 6) List<@NotBlank String> algorithms,
            Map<String, List<Long>> sizes,
            Map<String, Map<String, Object>> parameters,
            @Min(1) @Max(10) Integer repetitions,
            @Size(max = 4) List<@NotBlank String> modes,
            @Min(1) @Max(1024) Integer threads) {
    }

    /**
     * What one experiment of a study measures.
     *
     * @param position the experiment's position in the study's batch
     * @param label short description
     * @param algorithm Core algorithm id
     * @param mode execution mode
     * @param level threads or workers (scaling), or {@code null} for the sequential baseline and complexity points
     * @param size problem size (complexity), or {@code null}
     * @param variant program studies: the algorithm variant, or the JVM setting of a {@code main} program, else
     *     {@code null}
     */
    public record StudyPoint(int position, String label, String algorithm, String mode, Integer level, Long size,
            String variant) {

        /**
         * A point without a variant.
         *
         * @param position batch position
         * @param label description
         * @param algorithm algorithm
         * @param mode mode
         * @param level threads or workers
         * @param size problem size
         */
        public StudyPoint(int position, String label, String algorithm, String mode, Integer level, Long size) {
            this(position, label, algorithm, mode, level, size, null);
        }
    }

    /**
     * A study's stored definition: the normalized request and its points.
     *
     * @param kind kind
     * @param repetitions measured runs per experiment
     * @param warmUpRuns runs at the start of each experiment that warm up the JVM and are not analysed
     * @param task scaling task
     * @param levels scaling levels
     * @param includeSequential whether the scaling study has a sequential baseline
     * @param algorithms complexity algorithms
     * @param sizes complexity sizes per algorithm
     * @param parameters complexity parameters per algorithm
     * @param localCores processors of the application's machine when the study was created
     * @param points the experiments, in batch order
     * @param modes strategy: the modes compared, in order ({@code null} for other kinds)
     * @param skipped strategy and program: why some points were not run ({@code null} for other kinds)
     * @param program program: which program was compared ({@code null} for other kinds)
     */
    public record StudyDefinition(StudyKind kind, int repetitions, int warmUpRuns, TaskDraft task, List<Integer> levels,
            boolean includeSequential, List<String> algorithms, Map<String, List<Long>> sizes,
            Map<String, Map<String, Object>> parameters, int localCores, List<StudyPoint> points, List<String> modes,
            List<String> skipped, ProgramDefinition program) {

        /**
         * A definition of a study that is not a program comparison.
         *
         * @param kind kind
         * @param repetitions measured runs
         * @param warmUpRuns warm-up runs
         * @param task scaling task
         * @param levels scaling levels
         * @param includeSequential scaling baseline
         * @param algorithms algorithms
         * @param sizes sizes
         * @param parameters parameters
         * @param localCores processors
         * @param points points
         * @param modes strategy modes
         * @param skipped strategy skips
         */
        public StudyDefinition(StudyKind kind, int repetitions, int warmUpRuns, TaskDraft task, List<Integer> levels,
                boolean includeSequential, List<String> algorithms, Map<String, List<Long>> sizes,
                Map<String, Map<String, Object>> parameters, int localCores, List<StudyPoint> points,
                List<String> modes, List<String> skipped) {
            this(kind, repetitions, warmUpRuns, task, levels, includeSequential, algorithms, sizes, parameters,
                    localCores, points, modes, skipped, null);
        }
    }

    /**
     * The program a program comparison ran.
     *
     * @param programId the saved program
     * @param programName its name at the time
     * @param kind {@code MAIN} or {@code BENCHMARK}
     * @param entryClass the class that ran
     * @param inputSets {@code MAIN}: number of argument lists
     * @param variants {@code BENCHMARK}: variant names, in order
     * @param variantKinds their kinds ({@code SEQUENTIAL}, {@code PARALLEL}, {@code DISTRIBUTED})
     * @param sizes {@code BENCHMARK}: the sizes measured
     * @param pinned whether serial runs could be pinned to one core on the server
     */
    public record ProgramDefinition(long programId, String programName, String kind, String entryClass,
            int inputSets, List<String> variants, List<String> variantKinds, List<Integer> sizes, boolean pinned) {
    }

    /**
     * One measured configuration of a program comparison.
     *
     * @param position batch position
     * @param label description
     * @param variant the algorithm variant, or the JVM setting
     * @param mode execution mode
     * @param threads threads of a parallel run
     * @param size problem size ({@code BENCHMARK})
     * @param status the experiment's status
     * @param experimentId the experiment
     * @param programMs the program's own time (fastest measured run): measured inside the JVM that ran it, so JVM
     *     start-up is not included; for slices on workers, the slowest slice plus the merge
     * @param endToEndMs Core's execution time of that run: JVM start-up, transfers and scheduling included
     * @param speedup baseline time divided by {@code programMs}
     * @param digest the result's digest
     * @param matchesBaseline whether the result equals the baseline's
     * @param preview the start of the output or a short rendering of the result
     * @param error why it failed, or {@code null}
     */
    public record ProgramRow(int position, String label, String variant, String mode, Integer threads, Long size,
            String status, String experimentId, Double programMs, Double endToEndMs, Double speedup, String digest,
            Boolean matchesBaseline, String preview, String error) {
    }

    /**
     * A program comparison's analysis.
     *
     * @param definition what ran
     * @param baseline the row every speedup is measured against
     * @param rows every configuration
     * @param growth {@code BENCHMARK}: each variant's time against the size, fitted to growth classes
     * @param recommendation the best choice, in words
     * @param resultsIdentical whether every completed configuration produced the same result
     * @param gpu why GPU execution does not apply to user programs
     */
    public record ProgramView(ProgramDefinition definition, String baseline, List<ProgramRow> rows,
            List<AlgorithmGrowth> growth, String recommendation, Boolean resultsIdentical, String gpu) {
    }

    /**
     * The measurements of one point.
     *
     * @param position batch position
     * @param label description
     * @param algorithm algorithm
     * @param mode mode
     * @param level threads or workers
     * @param size problem size
     * @param experimentId the experiment, or {@code null} if it was deleted
     * @param status the experiment's status
     * @param completedRuns completed measured runs (warm-up runs excluded)
     * @param repetitions measured runs requested
     * @param timeMs the fastest measured run's time, which the analysis uses: Core's execution time (or wall
     *        time, see the basis), or {@code null}
     * @param medianTimeMs the median of the measured runs' times, or {@code null}
     * @param timeCv coefficient of variation of the times, or {@code null} with fewer than two runs
     * @param memoryBytes the fewest bytes a measured run's computation allocated (Core's {@code allocated_memory}),
     *        or {@code null}
     * @param memoryCv coefficient of variation of the allocated bytes
     */
    public record PointResult(int position, String label, String algorithm, String mode, Integer level, Long size,
            String experimentId, String status, int completedRuns, int repetitions, Double timeMs,
            Double medianTimeMs, Double timeCv, Double memoryBytes, Double memoryCv) {
    }

    /**
     * A finding: something the measurements show, in words.
     *
     * @param severity {@code INFO}, {@code NOTE} or {@code WARNING}
     * @param title short title
     * @param text the finding
     */
    public record Finding(String severity, String title, String text) {
    }

    /**
     * Scaling analysis.
     *
     * @param mode the parallel mode
     * @param unit {@code threads} or {@code workers}
     * @param baseline {@code SEQUENTIAL} (the sequential run) or {@code ONE} (one thread or worker), or
     *        {@code null} without one
     * @param baselineMs the baseline time
     * @param localCores processors of the application's machine
     * @param fit speedup, efficiency, Karp–Flatt and Amdahl, or {@code null} until a baseline and a level have
     *        completed
     */
    public record ScalingView(String mode, String unit, String baseline, Double baselineMs, int localCores,
            ScalingFit.Result fit) {
    }

    /**
     * The fit of one growth class.
     *
     * @param complexity class name
     * @param notation notation
     * @param relativeError RMS relative error
     * @param expectedExponent exponent the class predicts over the measured sizes
     * @param indistinguishable whether it fits as well as the best class
     */
    public record FitView(String complexity, String notation, double relativeError, double expectedExponent,
            boolean indistinguishable) {
    }

    /**
     * A measured series compared with a declared class.
     *
     * @param declared declared class
     * @param declaredNotation its notation
     * @param best best-fitting class, or {@code null}
     * @param bestNotation its notation
     * @param measuredExponent log-log slope
     * @param declaredExponent exponent the declared class predicts
     * @param noise median coefficient of variation of the repeated runs
     * @param verdict {@code CONSISTENT}, {@code GROWS_FASTER}, {@code GROWS_SLOWER} or {@code INSUFFICIENT_DATA}
     * @param explanation the verdict in words
     * @param fits every class, best first
     */
    public record SeriesView(String declared, String declaredNotation, String best, String bestNotation,
            Double measuredExponent, Double declaredExponent, double noise, String verdict, String explanation,
            List<FitView> fits) {
    }

    /**
     * Complexity analysis of one algorithm.
     *
     * @param algorithm Core id
     * @param displayName name
     * @param sizeDescription what the size {@code n} is
     * @param sizeParameters the parameters set to {@code n}
     * @param note Core's assumptions
     * @param time measured time against the declared time complexity
     * @param memory allocated memory against the declared space complexity, or {@code null} if not measured
     */
    public record AlgorithmGrowth(String algorithm, String displayName, String sizeDescription,
            List<String> sizeParameters, String note, SeriesView time, SeriesView memory) {
    }

    /**
     * The algorithms' times at a size they were all measured at.
     *
     * @param size the size
     * @param timeMs median time per algorithm
     * @param fastest the fastest algorithm
     * @param slowest the slowest algorithm
     * @param ratio slowest time divided by fastest time
     */
    public record SizeComparison(long size, Map<String, Double> timeMs, String fastest, String slowest,
            double ratio) {
    }

    /**
     * Complexity analysis.
     *
     * @param algorithms per algorithm
     * @param comparison sizes measured for every algorithm (only when their sizes mean the same thing)
     */
    public record ComplexityView(List<AlgorithmGrowth> algorithms, List<SizeComparison> comparison) {
    }

    /**
     * One execution mode of one algorithm in a strategy study.
     *
     * @param mode execution mode
     * @param label readable name of the mode
     * @param level threads of a parallel CPU run, else {@code null}
     * @param timeMs fastest measured run, or {@code null} until measured
     * @param medianTimeMs median of the measured runs
     * @param speedup sequential time ÷ this time, or {@code null}
     * @param efficiency speedup ÷ threads for parallel CPU runs, else {@code null}
     * @param transferShare GPU runs: the share of the time spent copying data to and from the GPU, else
     *     {@code null}
     * @param experimentId the experiment
     * @param status the experiment's status
     */
    public record ModeResult(String mode, String label, Integer level, Double timeMs, Double medianTimeMs,
            Double speedup, Double efficiency, Double transferShare, String experimentId, String status) {
    }

    /**
     * The modes of one algorithm side by side.
     *
     * @param algorithm Core id
     * @param displayName name
     * @param sequentialMs the sequential baseline's time, or {@code null}
     * @param modes every mode measured for it, in the study's order
     * @param fastest the fastest mode, or {@code null} until one has completed
     * @param bestSpeedup the fastest mode's speedup over sequential, or {@code null}
     */
    public record AlgorithmStrategy(String algorithm, String displayName, Double sequentialMs, List<ModeResult> modes,
            String fastest, Double bestSpeedup) {
    }

    /**
     * How each mode did across the algorithms.
     *
     * @param mode execution mode
     * @param label readable name
     * @param wins algorithms for which it was the fastest
     * @param measured algorithms it was measured for
     * @param meanSpeedup geometric mean of its speedups over sequential, or {@code null}
     */
    public record ModeRanking(String mode, String label, int wins, int measured, Double meanSpeedup) {
    }

    /**
     * Strategy comparison: every algorithm in every mode, against its sequential run.
     *
     * @param modes the modes compared, in order
     * @param algorithms per algorithm
     * @param ranking the modes that ran for at least one algorithm, best first
     * @param skipped algorithm and mode pairs that could not run here, with the reason
     */
    public record StrategyView(List<String> modes, List<AlgorithmStrategy> algorithms, List<ModeRanking> ranking,
            List<String> skipped) {
    }

    /**
     * A study with its analysis.
     *
     * @param id id
     * @param name name
     * @param kind kind
     * @param owner owner's user name
     * @param createdAt creation time
     * @param status the batch's status
     * @param batchId the batch, or {@code null}
     * @param counts experiments by status
     * @param repetitions measured runs per experiment
     * @param warmUpRuns warm-up runs per experiment, not analysed
     * @param complete whether every experiment has finished
     * @param basis {@code EXECUTION_TIME} (Core's) or {@code WALL_TIME}
     * @param points every point with its measurements
     * @param scaling scaling analysis, or {@code null}
     * @param complexity complexity analysis, or {@code null}
     * @param strategy strategy comparison, or {@code null}
     * @param program program comparison, or {@code null}
     * @param findings the findings
     * @param computedAt when the analysis was computed
     */
    public record StudyView(String id, String name, StudyKind kind, String owner, Instant createdAt, String status,
            String batchId, Map<String, Integer> counts, int repetitions, int warmUpRuns, boolean complete, String basis,
            List<PointResult> points, ScalingView scaling, ComplexityView complexity, StrategyView strategy,
            ProgramView program, List<Finding> findings, Instant computedAt) {
    }

    /**
     * A study in a list.
     *
     * @param id id
     * @param name name
     * @param kind kind
     * @param owner owner
     * @param createdAt creation time
     * @param status status
     * @param experiments number of experiments
     * @param subject the algorithm or algorithms studied
     */
    public record StudySummary(String id, String name, StudyKind kind, String owner, Instant createdAt,
            String status, int experiments, String subject) {
    }
}
