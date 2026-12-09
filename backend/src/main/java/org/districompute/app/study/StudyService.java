package org.districompute.app.study;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.districompute.app.analysis.AnalysisService;
import org.districompute.app.analysis.AnalysisViews.Stats;
import org.districompute.app.api.ApiException;
import org.districompute.app.api.ApiException.FieldViolation;
import org.districompute.app.batch.BatchService;
import org.districompute.app.batch.BatchViews.BatchItem;
import org.districompute.app.batch.BatchViews.BatchView;
import org.districompute.app.batch.BatchViews.CreateBatch;
import org.districompute.app.catalog.CatalogService;
import org.districompute.app.config.AppProperties;
import org.districompute.app.config.JsonSupport;
import org.districompute.app.persistence.AppUser;
import org.districompute.app.persistence.AppUserRepository;
import org.districompute.app.persistence.Enums.RunStatus;
import org.districompute.app.persistence.Enums.StudyKind;
import org.districompute.app.persistence.Experiment;
import org.districompute.app.persistence.ExperimentRepository;
import org.districompute.app.persistence.ExperimentResult;
import org.districompute.app.persistence.ExperimentResultRepository;
import org.districompute.app.persistence.ExperimentRun;
import org.districompute.app.persistence.ExperimentRunRepository;
import org.districompute.app.persistence.RunMetric;
import org.districompute.app.persistence.RunMetricRepository;
import org.districompute.app.persistence.Study;
import org.districompute.app.persistence.StudyRepository;
import org.districompute.app.security.AuditService;
import org.districompute.app.security.CurrentUser;
import org.districompute.app.study.StudyViews.AlgorithmGrowth;
import org.districompute.app.study.StudyViews.AlgorithmStrategy;
import org.districompute.app.study.StudyViews.ModeRanking;
import org.districompute.app.study.StudyViews.ModeResult;
import org.districompute.app.study.StudyViews.StrategyView;
import org.districompute.app.study.StudyViews.ComplexityView;
import org.districompute.app.study.StudyViews.CreateStudy;
import org.districompute.app.study.StudyViews.Finding;
import org.districompute.app.study.StudyViews.FitView;
import org.districompute.app.study.StudyViews.PointResult;
import org.districompute.app.study.StudyViews.ProgramView;
import org.districompute.app.study.StudyViews.ScalingView;
import org.districompute.app.study.StudyViews.SeriesView;
import org.districompute.app.study.StudyViews.SizeComparison;
import org.districompute.app.study.StudyViews.StudyDefinition;
import org.districompute.app.study.StudyViews.StudyPoint;
import org.districompute.app.study.StudyViews.StudySummary;
import org.districompute.app.study.StudyViews.StudyView;
import org.districompute.app.task.ExecutionSettings;
import org.districompute.app.task.TaskDraft;
import org.districompute.app.task.TaskFactory;
import org.districompute.core.algorithm.AlgorithmDescriptor;
import org.districompute.core.algorithm.Complexity;
import org.districompute.core.algorithm.ComplexityClass;
import org.districompute.core.registry.AlgorithmInfo;
import org.districompute.distributed.coordinator.Coordinator;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Studies ({@code docs/studies.md}): a scaling study runs one task sequentially and with an increasing number of
 * threads or workers; a complexity study runs one or more algorithms sequentially at increasing sizes. Each runs as
 * a batch of ordinary experiments, so every measurement is also an experiment that can be inspected, compared and
 * reported on its own. The analysis is computed from the experiments' completed runs whenever a study is read; it
 * is provisional until every experiment has finished.
 */
@Service
public class StudyService {

    /** Measured runs per experiment unless the request says otherwise. */
    static final int DEFAULT_REPETITIONS = 3;
    /**
     * Runs at the start of every experiment that are not analysed: the first run of new code includes class
     * loading and just-in-time compilation, which would make the first points of a study look slower than they are.
     */
    static final int WARM_UP_RUNS = 1;
    /** Bounds of a complexity study's sizes per algorithm. */
    static final int MIN_SIZES = 3;
    static final int MAX_SIZES = 10;
    /** Below this baseline time (ms), start-up overhead dominates a scaling study. */
    static final double SMALL_BASELINE_MS = 50;
    /** Below this largest time (ms), timer resolution and warm-up dominate a complexity series. */
    static final double SMALL_SERIES_MS = 2;
    /** Above this coefficient of variation, repeated runs disagree noticeably. */
    static final double NOISY = 0.2;

    private static final String SEQUENTIAL = "SEQUENTIAL_CPU";
    private static final String THREADS = "MULTITHREADED_CPU";
    private static final String WORKERS = "DISTRIBUTED_CPU";
    private static final String GPU = "GPU";
    /** Modes a strategy study compares, in the order they run and are shown. */
    static final List<String> STRATEGY_MODES = List.of(SEQUENTIAL, THREADS, WORKERS, GPU);
    private static final String TIME = "execution_time";
    private static final String MEMORY = "allocated_memory";

    private final StudyRepository studies;
    private final BatchService batches;
    private final ExperimentRepository experiments;
    private final ExperimentRunRepository runs;
    private final ExperimentResultRepository results;
    private final RunMetricRepository metrics;
    private final AppUserRepository users;
    private final CatalogService catalog;
    private final TaskFactory tasks;
    private final Coordinator coordinator;
    private final CurrentUser currentUser;
    private final AuditService audit;
    private final JsonSupport json;
    private final TransactionTemplate tx;
    private final AppProperties.Limits limits;
    private final Clock clock;

    StudyService(StudyRepository studies, BatchService batches, ExperimentRepository experiments,
            ExperimentRunRepository runs, ExperimentResultRepository results, RunMetricRepository metrics, AppUserRepository users, CatalogService catalog,
            TaskFactory tasks, Coordinator coordinator, CurrentUser currentUser, AuditService audit, JsonSupport json,
            TransactionTemplate tx, AppProperties properties, Clock clock) {
        this.studies = studies;
        this.batches = batches;
        this.experiments = experiments;
        this.runs = runs;
        this.results = results;
        this.metrics = metrics;
        this.users = users;
        this.catalog = catalog;
        this.tasks = tasks;
        this.coordinator = coordinator;
        this.currentUser = currentUser;
        this.audit = audit;
        this.json = json;
        this.tx = tx;
        this.limits = properties.limits();
        this.clock = clock;
    }

    private record Planned(List<BatchItem> items, StudyDefinition definition) {
    }

    /**
     * Plans the study's experiments, validates every one of them, and submits them as a batch.
     *
     * @param request the study
     * @return the study
     */
    public StudyView create(CreateStudy request) {
        AppUser owner = currentUser.require();
        boolean admin = currentUser.isAdmin();
        int repetitions = request.repetitions() == null ? DEFAULT_REPETITIONS : request.repetitions();
        Planned planned = switch (request.kind()) {
            case SCALING -> planScaling(request, repetitions, owner, admin);
            case COMPLEXITY -> planComplexity(request, repetitions);
            case STRATEGY -> planStrategy(request, repetitions, owner, admin);
            case PROGRAM -> throw invalid("kind", "USE_PROGRAMS", "Program comparisons start from Your programs "
                    + "(POST /api/v1/programs/{id}/compare)");
        };
        String name = request.name().strip();
        Study study = tx.execute(status -> {
            BatchView batch = batches.create(new CreateBatch(name, planned.items()), owner, admin);
            Study saved = studies.save(new Study(UUID.randomUUID().toString(), owner.getId(), name, request.kind(),
                    batch.id(), json.write(planned.definition()), clock.instant()));
            audit.record(owner.getUsername(), "STUDY_CREATED", "STUDY", saved.getId(), request.kind() + ", "
                    + planned.items().size() + " experiments", null);
            return saved;
        });
        return get(study.getId());
    }

    /**
     * Submits a planned study (program comparisons, planned by the Program Lab) as one batch.
     *
     * @param name study name
     * @param kind study kind
     * @param items the experiments, in order
     * @param definition the stored definition
     * @return the study
     */
    public StudyView createPlanned(String name, StudyKind kind, List<BatchItem> items, StudyDefinition definition) {
        AppUser owner = currentUser.require();
        boolean admin = currentUser.isAdmin();
        Study study = tx.execute(status -> {
            BatchView batch = batches.create(new CreateBatch(name, items), owner, admin);
            Study saved = studies.save(new Study(UUID.randomUUID().toString(), owner.getId(), name, kind, batch.id(),
                    json.write(definition), clock.instant()));
            audit.record(owner.getUsername(), "STUDY_CREATED", "STUDY", saved.getId(), kind + ", " + items.size()
                    + " experiments", null);
            return saved;
        });
        return get(study.getId());
    }

    /**
     * Studies of the current user (all studies for administrators), newest first.
     *
     * @param limit how many
     * @return the studies
     */
    @Transactional(readOnly = true)
    public List<StudySummary> list(int limit) {
        AppUser user = currentUser.require();
        PageRequest page = PageRequest.of(0, Math.min(100, Math.max(1, limit)), Sort.by("createdAt").descending());
        List<Study> found = currentUser.isAdmin() ? studies.findAll(page).getContent()
                : studies.findByOwnerId(user.getId(), page);
        Map<Long, String> names = new TreeMap<>();
        return found.stream().map(s -> {
            StudyDefinition d = definition(s);
            BatchView batch = s.getBatchId() == null ? null : batches.get(s.getBatchId(), user, true);
            String subject = d.kind() == StudyKind.SCALING ? d.task().algorithm()
                    : d.kind() == StudyKind.PROGRAM ? d.program().programName() : String.join(", ", d.algorithms());
            return new StudySummary(s.getId(), s.getName(), s.getKind(), names.computeIfAbsent(s.getOwnerId(),
                    this::username), s.getCreatedAt(), batch == null ? "DELETED" : batch.status(), d.points().size(),
                    subject);
        }).toList();
    }

    /**
     * A study with its analysis, as far as its experiments have run.
     *
     * @param id study
     * @return the study
     */
    @Transactional(readOnly = true)
    public StudyView get(String id) {
        Study study = require(id);
        BatchView batch = study.getBatchId() == null ? null
                : batches.get(study.getBatchId(), currentUser.require(), true);
        return analyse(study, batch);
    }

    /**
     * Cancels the study's experiments that have not finished.
     *
     * @param id study
     * @return the study
     */
    public StudyView cancel(String id) {
        Study study = require(id);
        if (study.getBatchId() != null) {
            batches.cancel(study.getBatchId(), currentUser.require(), true);
        }
        return get(id);
    }

    private Study require(String id) {
        Study study = studies.findById(id).orElseThrow(() -> ApiException.notFound("Study", id));
        if (!currentUser.isAdmin() && !study.getOwnerId().equals(currentUser.require().getId())) {
            throw ApiException.notFound("Study", id);
        }
        return study;
    }

    // ---- planning ----

    private Planned planScaling(CreateStudy request, int repetitions, AppUser owner, boolean admin) {
        TaskDraft task = request.task();
        if (task == null) {
            throw invalid("task", "REQUIRED", "A scaling study needs the task to scale");
        }
        String mode = task.execution().mode();
        if (!THREADS.equals(mode) && !WORKERS.equals(mode)) {
            throw invalid("task.execution.mode", "NOT_PARALLEL", "A scaling study varies the threads "
                    + "(MULTITHREADED_CPU) or the workers (DISTRIBUTED_CPU)");
        }
        boolean threads = THREADS.equals(mode);
        // Validates the task as a whole before anything else, so that errors point at the task.
        tasks.prepare(task, owner, admin);
        List<Integer> levels;
        if (request.levels() == null || request.levels().isEmpty()) {
            int available = threads ? tasks.maxThreads() : eligibleWorkers(task, owner, admin);
            if (available == 0) {
                throw invalid("levels", "NO_WORKERS", "No connected worker can run " + task.algorithm()
                        + " now; start workers, or scale threads instead");
            }
            levels = defaultLevels(available);
        } else {
            levels = request.levels().stream().distinct().sorted().toList();
        }
        boolean sequential = request.includeSequential() == null || request.includeSequential();
        if (levels.size() + (sequential ? 1 : 0) < 2) {
            throw invalid("levels", "TOO_FEW", "A speedup needs at least two measurements: add a level or the "
                    + "sequential baseline");
        }
        String unit = threads ? "thread" : "worker";
        List<BatchItem> items = new ArrayList<>();
        List<StudyPoint> points = new ArrayList<>();
        if (sequential) {
            items.add(new BatchItem("Sequential baseline", "Scaling study baseline: " + task.algorithm()
                    + " on one core", new TaskDraft(task.algorithm(), task.parameters(), task.inputs(),
                    settings(task.execution(), SEQUENTIAL, null, null, repetitions + WARM_UP_RUNS)), null));
            points.add(new StudyPoint(items.size(), "Sequential", task.algorithm(), SEQUENTIAL, null, null));
        }
        for (int p : levels) {
            String label = p + " " + unit + (p == 1 ? "" : "s");
            items.add(new BatchItem(label, "Scaling study: " + task.algorithm() + " with " + label,
                    new TaskDraft(task.algorithm(), task.parameters(), task.inputs(), settings(task.execution(), mode,
                            threads ? p : null, threads ? null : p, repetitions + WARM_UP_RUNS)), null));
            points.add(new StudyPoint(items.size(), label, task.algorithm(), mode, p, null));
        }
        return new Planned(items, new StudyDefinition(StudyKind.SCALING, repetitions, WARM_UP_RUNS, task, levels,
                sequential,
                null, null, null, Runtime.getRuntime().availableProcessors(), points, null, null));
    }

    private int eligibleWorkers(TaskDraft task, AppUser owner, boolean admin) {
        return coordinator.advise(tasks.spec(tasks.prepare(task, owner, admin), "study-probe", null)).runtime()
                .eligibleWorkers().size();
    }

    /**
     * 1, 2, 4, … up to the limit, and the limit itself.
     *
     * @param limit largest level
     * @return the levels
     */
    static List<Integer> defaultLevels(int limit) {
        Set<Integer> levels = new LinkedHashSet<>();
        for (int p = 1; p <= limit && levels.size() < 8; p *= 2) {
            levels.add(p);
        }
        levels.add(limit);
        return levels.stream().sorted().toList();
    }

    private Planned planComplexity(CreateStudy request, int repetitions) {
        List<String> algorithms = request.algorithms() == null ? List.of()
                : request.algorithms().stream().map(String::strip).distinct().toList();
        if (algorithms.isEmpty()) {
            throw invalid("algorithms", "REQUIRED", "Choose at least one algorithm");
        }
        List<FieldViolation> violations = new ArrayList<>();
        Map<String, List<Long>> sizes = new LinkedHashMap<>();
        Map<String, Map<String, Object>> parameters = new LinkedHashMap<>();
        for (String algorithm : algorithms) {
            String field = "algorithms[" + algorithm + "]";
            AlgorithmInfo info = catalog.find(algorithm).orElse(null);
            if (info == null) {
                violations.add(new FieldViolation(field, "UNKNOWN_ALGORITHM", "No algorithm '" + algorithm
                        + "' is registered in DistriCompute-Core"));
                continue;
            }
            Complexity complexity = info.descriptor().complexity();
            if (complexity == null) {
                violations.add(new FieldViolation(field, "NO_COMPLEXITY", algorithm + " does not declare its "
                        + "complexity, so it cannot be studied"));
                continue;
            }
            List<Long> chosen = request.sizes() == null || request.sizes().get(algorithm) == null
                    ? complexity.suggestedSizes() : request.sizes().get(algorithm);
            List<Long> sorted = chosen.stream().filter(Objects::nonNull).distinct().sorted().toList();
            if (sorted.size() < MIN_SIZES || sorted.size() > MAX_SIZES || sorted.get(0) < 1) {
                violations.add(new FieldViolation("sizes." + algorithm, "INVALID_SIZES", "Give " + MIN_SIZES + " to "
                        + MAX_SIZES + " different positive sizes"));
                continue;
            }
            sizes.put(algorithm, sorted);
            Map<String, Object> base = request.parameters() == null || request.parameters().get(algorithm) == null
                    ? Map.of() : request.parameters().get(algorithm);
            for (String p : complexity.sizeParameters()) {
                if (base.containsKey(p)) {
                    violations.add(new FieldViolation("parameters." + algorithm + "." + p, "SIZE_PARAMETER",
                            p + " is set to each size by the study"));
                }
            }
            parameters.put(algorithm, base);
        }
        if (!violations.isEmpty()) {
            throw ApiException.invalid("The study is invalid; nothing was submitted", violations);
        }
        int total = sizes.values().stream().mapToInt(List::size).sum();
        if (total > limits.maxBatchSize()) {
            throw invalid("sizes", "STUDY_TOO_LARGE", "The study needs " + total + " experiments; at most "
                    + limits.maxBatchSize() + " can run as one batch");
        }
        List<BatchItem> items = new ArrayList<>();
        List<StudyPoint> points = new ArrayList<>();
        for (String algorithm : sizes.keySet()) {
            Complexity complexity = catalog.find(algorithm).orElseThrow().descriptor().complexity();
            // Largest first: the just-in-time compiler warms up on the longest run, where compiling costs little,
            // instead of inflating the times of the smallest sizes.
            for (long n : sizes.get(algorithm).reversed()) {
                Map<String, Object> values = new LinkedHashMap<>(parameters.get(algorithm));
                complexity.sizeParameters().forEach(p -> values.put(p, n));
                String label = algorithm + ", n = " + Numbers.compact(n);
                items.add(new BatchItem(label, "Complexity study: " + complexity.sizeDescription() + " = " + n,
                        new TaskDraft(algorithm, values, Map.of(), settings(ExecutionSettings.of(SEQUENTIAL),
                                SEQUENTIAL, null, null, repetitions + WARM_UP_RUNS)), null));
                points.add(new StudyPoint(items.size(), label, algorithm, SEQUENTIAL, null, n));
            }
        }
        return new Planned(items, new StudyDefinition(StudyKind.COMPLEXITY, repetitions, WARM_UP_RUNS, null, null,
                false,
                List.copyOf(sizes.keySet()), sizes, parameters, Runtime.getRuntime().availableProcessors(), points,
                null, null));
    }

    /**
     * Every chosen algorithm in every chosen mode: sequentially (the baseline), on all the server's threads, on the
     * connected workers and on the GPU. Pairs that cannot run here (no worker, no GPU backend, a mode Core does not
     * implement for the algorithm) are left out and listed with the reason; the rest is validated as a whole.
     */
    private Planned planStrategy(CreateStudy request, int repetitions, AppUser owner, boolean admin) {
        List<String> algorithms = request.algorithms() == null ? List.of()
                : request.algorithms().stream().map(String::strip).distinct().toList();
        if (algorithms.isEmpty()) {
            throw invalid("algorithms", "REQUIRED", "Choose at least one algorithm");
        }
        List<String> modes = new ArrayList<>(List.of(SEQUENTIAL));
        List<String> requested = request.modes() == null || request.modes().isEmpty() ? STRATEGY_MODES
                : request.modes().stream().map(String::strip).toList();
        for (String mode : requested) {
            if (!STRATEGY_MODES.contains(mode)) {
                throw invalid("modes", "UNKNOWN_MODE", mode + " cannot be compared; choose from " + STRATEGY_MODES);
            }
            if (!modes.contains(mode)) {
                modes.add(mode);
            }
        }
        modes.sort(Comparator.comparingInt(STRATEGY_MODES::indexOf));
        if (modes.size() < 2) {
            throw invalid("modes", "TOO_FEW", "Choose at least one mode to compare with the sequential baseline");
        }
        int threads = request.threads() == null ? tasks.maxThreads() : request.threads();
        if (threads > tasks.maxThreads()) {
            throw invalid("threads", "TOO_MANY", "At most " + tasks.maxThreads() + " threads are allowed on this "
                    + "server");
        }
        List<FieldViolation> violations = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        List<BatchItem> items = new ArrayList<>();
        List<StudyPoint> points = new ArrayList<>();
        Map<String, Map<String, Object>> parameters = new LinkedHashMap<>();
        for (String algorithm : algorithms) {
            AlgorithmInfo info = catalog.find(algorithm).orElse(null);
            if (info == null) {
                violations.add(new FieldViolation("algorithms[" + algorithm + "]", "UNKNOWN_ALGORITHM",
                        "No algorithm '" + algorithm + "' is registered in DistriCompute-Core"));
                continue;
            }
            Map<String, Object> values = request.parameters() == null || request.parameters().get(algorithm) == null
                    ? Map.of() : request.parameters().get(algorithm);
            parameters.put(algorithm, values);
            String name = info.descriptor().displayName();
            for (String mode : modes) {
                String unavailable = unavailable(info, mode, values, owner, admin);
                if (unavailable != null) {
                    skipped.add(name + ", " + modeName(mode) + ": " + unavailable);
                    continue;
                }
                boolean parallel = THREADS.equals(mode);
                TaskDraft draft = new TaskDraft(algorithm, values, Map.of(), settings(ExecutionSettings.of(mode), mode,
                        parallel ? threads : null, null, repetitions + WARM_UP_RUNS));
                try {
                    tasks.prepare(draft, owner, admin);
                } catch (ApiException e) {
                    if (e.violations().isEmpty()) {
                        violations.add(new FieldViolation("parameters." + algorithm, e.code(), e.getMessage()));
                    }
                    e.violations().forEach(v -> violations.add(new FieldViolation("parameters." + algorithm + "."
                            + v.field().replaceFirst("^parameters\\.", ""), v.code(), v.message())));
                    break;
                }
                String label = name + ", " + modeName(mode) + (parallel ? " (" + threads + " threads)" : "");
                items.add(new BatchItem(label, "Strategy comparison: " + algorithm + " " + modeName(mode), draft,
                        null));
                points.add(new StudyPoint(items.size(), label, algorithm, mode, parallel ? threads : null, null));
            }
        }
        if (!violations.isEmpty()) {
            throw ApiException.invalid("The study is invalid; nothing was submitted", violations);
        }
        if (items.size() > limits.maxBatchSize()) {
            throw invalid("algorithms", "STUDY_TOO_LARGE", "The study needs " + items.size() + " experiments; at most "
                    + limits.maxBatchSize() + " can run as one batch");
        }
        if (points.stream().noneMatch(p -> !SEQUENTIAL.equals(p.mode()))) {
            throw invalid("modes", "NOTHING_TO_COMPARE", "None of the chosen modes can run these algorithms here: "
                    + String.join("; ", skipped));
        }
        return new Planned(items, new StudyDefinition(StudyKind.STRATEGY, repetitions, WARM_UP_RUNS, null, null, true,
                algorithms, null, parameters, Runtime.getRuntime().availableProcessors(), points, List.copyOf(modes),
                List.copyOf(skipped)));
    }

    /** Why an algorithm cannot run in a mode here, or {@code null} if it can. */
    private String unavailable(AlgorithmInfo info, String mode, Map<String, Object> values, AppUser owner,
            boolean admin) {
        org.districompute.core.execution.ExecutionMode m = org.districompute.core.execution.ExecutionMode.valueOf(mode);
        if (m == org.districompute.core.execution.ExecutionMode.GPU && !info.capabilities().supports(m)) {
            return catalog.gpuAvailable() ? "the GPU backend does not implement this algorithm"
                    : catalog.gpuSummary();
        }
        if (!info.capabilities().supports(m)) {
            return "Core does not implement this mode for the algorithm";
        }
        if (WORKERS.equals(mode)) {
            try {
                TaskDraft probe = new TaskDraft(info.descriptor().id().value(), values, Map.of(),
                        ExecutionSettings.of(WORKERS));
                if (eligibleWorkers(probe, owner, admin) == 0) {
                    return "no connected worker can run it";
                }
            } catch (RuntimeException e) {
                return null; // invalid parameters are reported by the validation of the sequential run
            }
        }
        return null;
    }

    /** Readable name of a mode in labels and findings. */
    static String modeName(String mode) {
        return switch (mode) {
            case SEQUENTIAL -> "sequential CPU";
            case THREADS -> "parallel CPU";
            case WORKERS -> "distributed workers";
            case GPU -> "GPU";
            default -> mode;
        };
    }

    private static ExecutionSettings settings(ExecutionSettings base, String mode, Integer threads,
            Integer maxWorkers, int repetitions) {
        return new ExecutionSettings(mode, threads, base.targetPartitions(), base.partitionSize(), base.blockRows(),
                base.blockCols(), base.partitionsPerSlot(), base.schedulingPolicy(), maxWorkers, base.maxAttempts(),
                base.attemptTimeoutSeconds(), base.timeoutSeconds(), base.maxMemoryMb(), base.priority(),
                repetitions);
    }

    private static ApiException invalid(String field, String code, String message) {
        return ApiException.invalid(message, List.of(new FieldViolation(field, code, message)));
    }

    // ---- analysis ----

    private StudyView analyse(Study study, BatchView batch) {
        StudyDefinition definition = definition(study);
        Map<Integer, Experiment> byPosition = new TreeMap<>();
        if (study.getBatchId() != null) {
            experiments.findByBatchIdOrderByBatchPositionAsc(study.getBatchId())
                    .forEach(e -> byPosition.put(e.getBatchPosition(), e));
        }
        List<String> ids = byPosition.values().stream().map(Experiment::getId).toList();
        Map<String, List<ExperimentRun>> completed = ids.isEmpty() ? Map.of()
                : runs.findByExperimentIdInAndStatus(ids, RunStatus.COMPLETED).stream()
                        .collect(Collectors.groupingBy(ExperimentRun::getExperimentId));
        Map<Long, Map<String, Double>> metricsByRun = new TreeMap<>();
        if (!ids.isEmpty()) {
            for (RunMetric m : metrics.findByExperimentIdIn(ids)) {
                metricsByRun.computeIfAbsent(m.getRunId(), k -> new LinkedHashMap<>())
                        .putIfAbsent(m.getMetricName(), m.getMetricValue());
            }
        }
        boolean coreTime = definition.points().stream().map(p -> byPosition.get(p.position())).filter(Objects::nonNull)
                .flatMap(e -> completed.getOrDefault(e.getId(), List.of()).stream())
                .filter(r -> r.getRunIndex() > definition.warmUpRuns())
                .allMatch(r -> metricsByRun.getOrDefault(r.getId(), Map.of()).containsKey(TIME));
        List<PointResult> points = new ArrayList<>();
        for (StudyPoint p : definition.points()) {
            Experiment e = byPosition.get(p.position());
            List<ExperimentRun> done = e == null ? List.of() : completed.getOrDefault(e.getId(), List.of()).stream()
                    .filter(r -> r.getRunIndex() > definition.warmUpRuns()).toList();
            Stats time = AnalysisService.stats(done.stream().map(r -> coreTime
                    ? metricsByRun.getOrDefault(r.getId(), Map.of()).get(TIME) : r.getWallTimeMs())
                    .filter(Objects::nonNull).mapToDouble(Double::doubleValue).toArray());
            Stats memory = AnalysisService.stats(done.stream().map(r -> metricsByRun.getOrDefault(r.getId(), Map.of())
                    .get(MEMORY)).filter(v -> v != null && v >= 0).mapToDouble(Double::doubleValue).toArray());
            points.add(new PointResult(p.position(), p.label(), p.algorithm(), p.mode(), p.level(), p.size(),
                    e == null ? null : e.getId(), e == null ? "DELETED" : e.getStatus().name(), done.size(),
                    definition.repetitions(), time == null ? null : time.min(), time == null ? null : time.median(),
                    time == null ? null : time.cv(), memory == null ? null : memory.min(),
                    memory == null ? null : memory.cv()));
        }
        if (definition.kind() == StudyKind.COMPLEXITY) {
            points.sort(Comparator.comparingInt((PointResult p) -> definition.algorithms().indexOf(p.algorithm()))
                    .thenComparingLong(PointResult::size));
        }
        boolean complete = byPosition.values().stream().allMatch(e -> e.getStatus().isTerminal())
                && byPosition.size() == definition.points().size();
        List<Finding> findings = new ArrayList<>();
        if (!complete) {
            findings.add(new Finding("NOTE", "Provisional", "Not every experiment has finished; the analysis "
                    + "covers the points measured so far and will change."));
        }
        points.stream().filter(p -> "FAILED".equals(p.status()) || "CANCELLED".equals(p.status()))
                .forEach(p -> findings.add(new Finding("WARNING", p.label() + " " + p.status().toLowerCase(
                        Locale.ROOT), "This point has no measurement and is left out of the analysis.")));
        if (definition.warmUpRuns() > 0) {
            findings.add(new Finding("NOTE", "Warm-up and estimator", "The first run of every experiment warms up "
                    + "the JVM (class loading, just-in-time compilation) and is not analysed. Of the "
                    + definition.repetitions() + " measured run" + (definition.repetitions() == 1 ? "" : "s")
                    + " after it, the fastest is analysed: other processes, garbage collection and the operating "
                    + "system only ever add time, so the fastest run is the least disturbed measurement."));
        }
        if (!coreTime) {
            findings.add(new Finding("NOTE", "Wall time", "Not every run reports Core's execution time, so the "
                    + "study uses wall time, which includes waiting and storing results."));
        }
        ScalingView scaling = null;
        ComplexityView complexity = null;
        StrategyView strategy = null;
        ProgramView program = null;
        if (definition.kind() == StudyKind.PROGRAM) {
            Map<Integer, ProgramAnalysis.Measured> measured = new TreeMap<>();
            Map<String, List<ExperimentResult>> resultsByExperiment = ids.isEmpty() ? Map.of()
                    : results.findByExperimentIdIn(ids).stream()
                            .collect(Collectors.groupingBy(ExperimentResult::getExperimentId));
            boolean main = "MAIN".equals(definition.program().kind());
            for (StudyPoint p : definition.points()) {
                Experiment e = byPosition.get(p.position());
                if (e == null) {
                    continue;
                }
                Set<Long> done = completed.getOrDefault(e.getId(), List.of()).stream().map(ExperimentRun::getId)
                        .collect(Collectors.toSet());
                List<Double> times = new ArrayList<>();
                String digest = null;
                String preview = null;
                for (ExperimentResult r : resultsByExperiment.getOrDefault(e.getId(), List.of())) {
                    Map<String, Object> values = r.getSummary() == null ? Map.of() : json.read(r.getSummary(),
                            Map.class);
                    if (preview == null) {
                        Object text = values.get(main ? "outputPreview" : "preview");
                        preview = text == null ? null : text.toString();
                    }
                    if (!done.contains(r.getRunId())) {
                        continue;
                    }
                    Object t = values.get(main ? ("SEQUENTIAL_CPU".equals(p.mode()) ? "programMsTotal"
                            : "programMsMax") : "programMs");
                    if (t instanceof Number n && n.doubleValue() >= 0) {
                        times.add(n.doubleValue());
                    }
                    digest = digest == null ? r.getDigest() : digest;
                }
                measured.put(p.position(), new ProgramAnalysis.Measured(times, digest, preview,
                        e.getStatus().isTerminal() && e.getErrorMessage() != null ? e.getErrorMessage() : null));
            }
            program = ProgramAnalysis.analyse(definition, points, measured, findings);
        } else if (definition.kind() == StudyKind.SCALING) {
            scaling = scaling(definition, points, findings);
        } else if (definition.kind() == StudyKind.STRATEGY) {
            Map<Integer, Double> transfer = new TreeMap<>();
            for (StudyPoint p : definition.points()) {
                Experiment e = byPosition.get(p.position());
                if (!GPU.equals(p.mode()) || e == null) {
                    continue;
                }
                completed.getOrDefault(e.getId(), List.of()).stream()
                        .filter(r -> r.getRunIndex() > definition.warmUpRuns())
                        .map(r -> metricsByRun.getOrDefault(r.getId(), Map.of()))
                        .filter(m -> m.get(TIME) != null && m.get(TIME) > 0)
                        .min(Comparator.comparingDouble(m -> m.get(TIME)))
                        .ifPresent(m -> transfer.put(p.position(), (m.getOrDefault("partitioning_time", 0.0)
                                + m.getOrDefault("aggregation_time", 0.0)) / m.get(TIME)));
            }
            strategy = strategy(definition, points, transfer, findings);
        } else {
            complexity = complexity(definition, points, findings);
        }
        noise(points, findings);
        return new StudyView(study.getId(), study.getName(), study.getKind(), username(study.getOwnerId()),
                study.getCreatedAt(), batch == null ? "DELETED" : batch.status(), study.getBatchId(),
                batch == null ? Map.of() : batch.counts(), definition.repetitions(), definition.warmUpRuns(), complete,
                coreTime ? AnalysisService.EXECUTION_TIME : AnalysisService.WALL_TIME, points, scaling, complexity,
                strategy, program, findings, clock.instant());
    }

    private ScalingView scaling(StudyDefinition d, List<PointResult> points, List<Finding> findings) {
        String mode = d.task().execution().mode();
        boolean threads = THREADS.equals(mode);
        String unit = threads ? "threads" : "workers";
        PointResult sequential = points.stream().filter(p -> p.level() == null && p.timeMs() != null).findFirst()
                .orElse(null);
        List<ScalingFit.Level> levels = points.stream().filter(p -> p.level() != null && p.timeMs() != null)
                .map(p -> new ScalingFit.Level(p.level(), p.timeMs())).toList();
        PointResult one = points.stream().filter(p -> Integer.valueOf(1).equals(p.level()) && p.timeMs() != null)
                .findFirst().orElse(null);
        String baseline = sequential != null ? "SEQUENTIAL" : one != null ? "ONE" : null;
        Double baselineMs = sequential != null ? sequential.timeMs() : one != null ? one.timeMs() : null;
        if (baselineMs == null || levels.isEmpty()) {
            findings.add(new Finding("NOTE", "No speedup yet", "A speedup needs the baseline ("
                    + (d.includeSequential() ? "the sequential run" : "one " + unit.substring(0, unit.length() - 1))
                    + ") and at least one level to have completed."));
            return new ScalingView(mode, unit, baseline, baselineMs, d.localCores(), null);
        }
        ScalingFit.Result fit = ScalingFit.fit(baselineMs, levels);
        String against = "SEQUENTIAL".equals(baseline) ? "the sequential run" : "one " + unit.replaceAll("s$", "");
        ScalingFit.Point best = fit.points().stream().filter(p -> p.p() == fit.bestP()).findFirst().orElseThrow();
        findings.add(new Finding("INFO", "Best speedup", String.format(Locale.ROOT,
                "%.2f× with %d %s against %s (%s → %s), an efficiency of %.0f%%.", fit.bestSpeedup(), fit.bestP(),
                unit, against, Numbers.millis(baselineMs), Numbers.millis(best.timeMs()), 100 * best.efficiency())));
        if (fit.efficientUpTo() == null) {
            findings.add(new Finding("WARNING", "Inefficient at every level", "Efficiency is below 50% at every "
                    + "level: the work is too small, or too dominated by coordination, to use the extra " + unit
                    + " well."));
        } else {
            int largest = fit.points().get(fit.points().size() - 1).p();
            findings.add(new Finding("INFO", "Efficiency", fit.efficientUpTo() == largest
                    ? "Efficiency stays at or above 50% up to the largest level measured (" + largest + " " + unit
                            + ")."
                    : "Efficiency stays at or above 50% up to " + fit.efficientUpTo() + " " + unit + "; beyond that,"
                            + " the extra " + unit + " cost more than they give."));
        }
        if (fit.superlinear()) {
            findings.add(new Finding("NOTE", "Amdahl's law does not apply", "Some speedups are larger than the "
                    + "number of " + unit + ", which Amdahl's law cannot describe, so no serial fraction is "
                    + "estimated."));
        } else if (fit.serialFraction() != null) {
            String bound = fit.maxSpeedup() == null ? "no bound below infinity"
                    : String.format(Locale.ROOT, "a speedup of at most %.1f× however many %s are added",
                            fit.maxSpeedup(), unit);
            findings.add(new Finding(fit.fitError() != null && fit.fitError() > 0.25 ? "WARNING" : "INFO",
                    "Amdahl's law", String.format(Locale.ROOT, "Fitting Amdahl's law gives a serial "
                            + "fraction f = %.1f%%, which means %s. The model's speedups differ from the measured "
                            + "ones by %.0f%% (RMS)%s", 100 * fit.serialFraction(), bound, 100 * fit.fitError(),
                            fit.fitError() > 0.25 ? ", too much for the bound to be trusted: overhead that grows "
                                    + "with the " + unit + ", not a fixed serial part, limits this task." : ".")));
        }
        if (fit.trend() != null) {
            List<ScalingFit.Point> multi = fit.points().stream().filter(p -> p.karpFlatt() != null).toList();
            String range = String.format(Locale.ROOT, "from %.3f at %d %s to %.3f at %d %s",
                    multi.get(0).karpFlatt(), multi.get(0).p(), unit, multi.get(multi.size() - 1).karpFlatt(),
                    multi.get(multi.size() - 1).p(), unit);
            findings.add(switch (fit.trend()) {
                case STEADY -> new Finding("INFO", "Karp–Flatt metric", "The experimentally determined serial "
                        + "fraction stays roughly constant (" + range + "): a fixed serial part limits the speedup, as"
                        + " Amdahl's law assumes.");
                case RISING -> new Finding("WARNING", "Karp–Flatt metric", "The experimentally determined serial "
                        + "fraction rises " + range + ": overhead grows with the number of " + unit
                        + (threads ? " (thread coordination, memory bandwidth, load imbalance)"
                                : " (communication, scheduling, load imbalance)") + ", so adding more helps less "
                                + "and less.");
                case FALLING -> new Finding("NOTE", "Karp–Flatt metric", "The experimentally determined serial "
                        + "fraction falls " + range + ", usually because each share of the data fits better in "
                        + "cache as the share gets smaller.");
            });
        }
        for (int i = 1; i < fit.points().size(); i++) {
            ScalingFit.Point previous = fit.points().get(i - 1);
            ScalingFit.Point current = fit.points().get(i);
            if (current.timeMs() > previous.timeMs() * 1.05) {
                findings.add(new Finding("WARNING", "Slower with more " + unit, String.format(Locale.ROOT,
                        "Going from %d to %d %s made it slower (%s → %s).", previous.p(), current.p(), unit,
                        Numbers.millis(previous.timeMs()), Numbers.millis(current.timeMs()))));
                break;
            }
        }
        if (fit.superlinear()) {
            findings.add(new Finding("NOTE", "Superlinear speedup", "Some level's efficiency exceeds 100% by more "
                    + "than the noise of repeated runs allows (110%). This usually means each " + unit.replaceAll("s$", "") + "'s share of the data fits in cache, "
                    + "or that the parallel code path does less work than the sequential one."));
        }
        if (threads && d.levels().stream().anyMatch(p -> p > d.localCores())) {
            findings.add(new Finding("WARNING", "More threads than cores", "This machine has " + d.localCores()
                    + " cores; levels above that share cores, so they cannot add speed."));
        }
        if (!threads) {
            findings.add(new Finding("NOTE", "Workers, not cores", "The level is the number of workers; each worker"
                    + " may run several partitions at once, so a worker's efficiency can exceed one core's."));
        }
        if (baselineMs < SMALL_BASELINE_MS) {
            findings.add(new Finding("WARNING", "Small problem", "The baseline takes only "
                    + Numbers.millis(baselineMs) + "; starting " + unit + ", partitioning and collecting results "
                    + "weigh heavily at this size. Use a larger problem for a meaningful study."));
        }
        return new ScalingView(mode, unit, baseline, baselineMs, d.localCores(), fit);
    }

    private StrategyView strategy(StudyDefinition d, List<PointResult> points, Map<Integer, Double> transfer,
            List<Finding> findings) {
        List<String> modes = d.modes() == null ? STRATEGY_MODES : d.modes();
        List<AlgorithmStrategy> algorithms = new ArrayList<>();
        Map<String, List<Double>> speedups = new LinkedHashMap<>();
        Map<String, Integer> wins = new LinkedHashMap<>();
        modes.forEach(m -> {
            speedups.put(m, new ArrayList<>());
            wins.put(m, 0);
        });
        for (String algorithm : d.algorithms()) {
            String name = catalog.find(algorithm).map(i -> i.descriptor().displayName()).orElse(algorithm);
            List<PointResult> own = points.stream().filter(p -> p.algorithm().equals(algorithm)).toList();
            Double sequential = own.stream().filter(p -> SEQUENTIAL.equals(p.mode())).map(PointResult::timeMs)
                    .filter(Objects::nonNull).findFirst().orElse(null);
            List<ModeResult> results = new ArrayList<>();
            for (PointResult p : own) {
                Double speedup = sequential == null || p.timeMs() == null || p.timeMs() <= 0 ? null
                        : sequential / p.timeMs();
                Double efficiency = speedup == null || p.level() == null || !THREADS.equals(p.mode()) ? null
                        : speedup / p.level();
                results.add(new ModeResult(p.mode(), modeName(p.mode()), p.level(), p.timeMs(), p.medianTimeMs(),
                        speedup, efficiency, transfer.get(p.position()), p.experimentId(), p.status()));
                if (speedup != null && speedups.containsKey(p.mode())) {
                    speedups.get(p.mode()).add(speedup);
                }
            }
            ModeResult fastest = results.stream().filter(r -> r.timeMs() != null)
                    .min(Comparator.comparingDouble(ModeResult::timeMs)).orElse(null);
            if (fastest != null) {
                wins.merge(fastest.mode(), 1, Integer::sum);
            }
            algorithms.add(new AlgorithmStrategy(algorithm, name, sequential, results,
                    fastest == null ? null : fastest.mode(), fastest == null ? null : fastest.speedup()));
            strategyFindings(name, sequential, results, fastest, findings);
        }
        List<ModeRanking> ranking = modes.stream().map(m -> {
            List<Double> s = speedups.get(m);
            Double mean = s.isEmpty() ? null : Math.exp(s.stream().mapToDouble(Math::log).average().orElse(0));
            return new ModeRanking(m, modeName(m), wins.get(m), s.size(), mean);
        }).sorted(Comparator.comparingInt(ModeRanking::wins).reversed()
                .thenComparing(r -> r.meanSpeedup() == null ? 0 : -r.meanSpeedup())).toList();
        List<ModeRanking> measured = ranking.stream().filter(r -> r.measured() > 0).toList();
        if (!measured.isEmpty() && algorithms.stream().anyMatch(a -> a.fastest() != null)) {
            findings.add(new Finding("INFO", "Overall", "Fastest strategy per algorithm: " + measured.stream()
                    .filter(r -> r.wins() > 0).map(r -> r.label() + " for " + r.wins() + " of "
                            + d.algorithms().size()).collect(Collectors.joining(", ")) + ". Mean speedup over "
                    + "sequential (geometric): " + measured.stream().filter(r -> !SEQUENTIAL.equals(r.mode()))
                            .map(r -> String.format(Locale.ROOT, "%s %.2f×", r.label(), r.meanSpeedup()))
                            .collect(Collectors.joining(", ")) + "."));
        }
        List<String> skipped = d.skipped() == null ? List.of() : d.skipped();
        if (!skipped.isEmpty()) {
            findings.add(new Finding("NOTE", "Not run here", String.join("; ", skipped) + "."));
        }
        findings.add(new Finding("NOTE", "Fair comparison", "Every algorithm ran with the same parameters in every "
                + "mode, one experiment at a time, so the modes did not compete for the machine. Each result was "
                + "verified by Core on the CPU, GPU results included."));
        // A mode that ran for no algorithm here (GPU without a GPU, workers without workers) is not ranked: it is in
        // "modes" (what was asked for) and in "skipped" (why it did not run), not among the strategies measured.
        return new StrategyView(modes, algorithms, measured, skipped);
    }

    private static void strategyFindings(String name, Double sequential, List<ModeResult> results, ModeResult fastest,
            List<Finding> findings) {
        if (fastest == null || sequential == null) {
            return;
        }
        if (SEQUENTIAL.equals(fastest.mode())) {
            findings.add(new Finding("WARNING", name + ": sequential is fastest", "No parallel strategy beat the "
                    + "sequential run (" + Numbers.millis(sequential) + "): the problem is too small for the overhead "
                    + "of threads, workers or GPU transfers to pay off. Try larger parameters."));
        } else {
            findings.add(new Finding("INFO", name + ": " + fastest.label() + " is fastest", String.format(
                    Locale.ROOT, "%s took %s against %s sequentially, a speedup of %.2f×.", capitalize(fastest
                            .label()), Numbers.millis(fastest.timeMs()), Numbers.millis(sequential),
                    fastest.speedup())));
        }
        for (ModeResult r : results) {
            if (r.speedup() != null && r.speedup() < 1 && !SEQUENTIAL.equals(r.mode())) {
                findings.add(new Finding("NOTE", name + ": " + r.label() + " slower than sequential",
                        String.format(Locale.ROOT, "%s took %s, %.2f× the sequential time%s.", capitalize(r.label()),
                                Numbers.millis(r.timeMs()), 1 / r.speedup(), WORKERS.equals(r.mode())
                                        ? ": sending partitions to workers and collecting results costs more than "
                                                + "it saves at this size"
                                        : GPU.equals(r.mode()) ? ": copying the data to the GPU and back costs more "
                                                + "than the kernel saves" : ": coordinating threads costs more than "
                                                        + "it saves at this size")));
            }
            if (r.transferShare() != null && r.transferShare() > 0.5) {
                findings.add(new Finding("NOTE", name + ": GPU time is mostly transfers", String.format(Locale.ROOT,
                        "%.0f%% of the GPU run was copying data between host and GPU memory; the kernel itself "
                                + "took the rest. Work that does more computation per byte gains more from the GPU.",
                        100 * r.transferShare())));
            }
        }
    }

    private static String capitalize(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private ComplexityView complexity(StudyDefinition d, List<PointResult> points, List<Finding> findings) {
        List<AlgorithmGrowth> growth = new ArrayList<>();
        boolean anyMemory = false;
        for (String algorithm : d.algorithms()) {
            AlgorithmDescriptor descriptor = catalog.find(algorithm).map(AlgorithmInfo::descriptor).orElse(null);
            Complexity complexity = descriptor == null ? null : descriptor.complexity();
            List<PointResult> own = points.stream().filter(p -> p.algorithm().equals(algorithm)).toList();
            SeriesView time = series(own, PointResult::timeMs, PointResult::timeCv, complexity == null ? null
                    : complexity.time(), "the time");
            List<PointResult> measuredMemory = own.stream().filter(p -> p.memoryBytes() != null).toList();
            SeriesView memory = measuredMemory.isEmpty() ? null : series(measuredMemory, PointResult::memoryBytes,
                    PointResult::memoryCv, complexity == null ? null : complexity.space(), "the allocated memory");
            anyMemory |= memory != null;
            String name = descriptor == null ? algorithm : descriptor.displayName();
            growth.add(new AlgorithmGrowth(algorithm, name, complexity == null ? null : complexity.sizeDescription(),
                    complexity == null ? List.of() : complexity.sizeParameters(), complexity == null ? null
                            : complexity.note(), time, memory));
            findings.add(new Finding(severity(time.verdict()), name + ": time", time.explanation()));
            if (memory != null) {
                findings.add(new Finding(severity(memory.verdict()), name + ": memory", memory.explanation()));
            }
            own.stream().map(PointResult::timeMs).filter(Objects::nonNull).max(Double::compare)
                    .filter(max -> max < SMALL_SERIES_MS).ifPresent(max -> findings.add(new Finding("WARNING",
                            name + ": short times", "Even the largest size takes only " + Numbers.millis(max)
                                    + "; at this scale timer resolution and just-in-time compilation distort the "
                                    + "growth. Use larger sizes.")));
        }
        if (anyMemory) {
            findings.add(new Finding("NOTE", "What memory means", "Memory is the heap Core's computation allocated "
                    + "(allocated_memory): its working memory and result, not the input, which is prepared "
                    + "before the computation. Memory freed and reallocated counts again, so it can exceed the "
                    + "space in use at any moment."));
        }
        List<SizeComparison> comparison = compare(d, points, growth, findings);
        return new ComplexityView(growth, comparison);
    }

    private List<SizeComparison> compare(StudyDefinition d, List<PointResult> points, List<AlgorithmGrowth> growth,
            List<Finding> findings) {
        if (growth.size() < 2) {
            return List.of();
        }
        List<AlgorithmGrowth> ranked = growth.stream().filter(g -> g.time().measuredExponent() != null)
                .sorted(Comparator.comparingDouble(g -> g.time().measuredExponent())).toList();
        if (ranked.size() >= 2) {
            findings.add(new Finding("INFO", "Growth ranking", "Measured time exponents, slowest-growing first: "
                    + ranked.stream().map(g -> String.format(Locale.ROOT, "%s %.2f", g.displayName(),
                            g.time().measuredExponent())).collect(Collectors.joining(", ")) + "."));
        }
        Set<String> meanings = growth.stream().map(AlgorithmGrowth::sizeDescription).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (meanings.size() != 1) {
            findings.add(new Finding("NOTE", "Different sizes", "The algorithms' sizes mean different things ("
                    + String.join("; ", meanings) + "), so only their growth is compared, not their times at the "
                    + "same n."));
            return List.of();
        }
        Map<Long, Map<String, Double>> bySize = new TreeMap<>();
        points.stream().filter(p -> p.timeMs() != null && p.size() != null).forEach(p -> bySize
                .computeIfAbsent(p.size(), k -> new LinkedHashMap<>()).put(p.algorithm(), p.timeMs()));
        List<SizeComparison> rows = new ArrayList<>();
        bySize.forEach((n, times) -> {
            if (times.size() == d.algorithms().size()) {
                String fastest = times.entrySet().stream().min(Map.Entry.comparingByValue()).orElseThrow().getKey();
                String slowest = times.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
                rows.add(new SizeComparison(n, times, fastest, slowest, times.get(slowest) / times.get(fastest)));
            }
        });
        if (!rows.isEmpty()) {
            SizeComparison last = rows.get(rows.size() - 1);
            findings.add(new Finding("INFO", "At the largest common size", String.format(Locale.ROOT,
                    "At n = %s, %s took %s and %s took %s: %s× as long.", Numbers.compact(last.size()),
                    last.fastest(), Numbers.millis(last.timeMs().get(last.fastest())), last.slowest(),
                    Numbers.millis(last.timeMs().get(last.slowest())), Numbers.compact(last.ratio()))));
            SizeComparison first = rows.get(0);
            if (!first.fastest().equals(last.fastest())) {
                findings.add(new Finding("INFO", "Crossover", "At n = " + Numbers.compact(first.size()) + " "
                        + first.fastest() + " is fastest, but at n = " + Numbers.compact(last.size()) + " "
                        + last.fastest() + " is: the faster-growing algorithm wins only on small inputs."));
            }
        }
        return rows;
    }

    static SeriesView series(List<PointResult> points, Function<PointResult, Double> value,
            Function<PointResult, Double> cv, ComplexityClass declared,
            String quantity) {
        List<GrowthFit.Point> measured = points.stream().filter(p -> p.size() != null && value.apply(p) != null)
                .map(p -> new GrowthFit.Point(p.size(), value.apply(p))).toList();
        double[] spreads = points.stream().map(cv).filter(Objects::nonNull).mapToDouble(Double::doubleValue)
                .sorted().toArray();
        double noise = spreads.length == 0 ? 0 : AnalysisService.stats(spreads).median();
        GrowthFit.Result fit = GrowthFit.fit(measured, declared, quantity, noise);
        return new SeriesView(declared == null ? null : declared.name(), declared == null ? null : declared.notation(),
                fit.best() == null ? null : fit.best().name(), fit.best() == null ? null : fit.best().notation(),
                fit.measuredExponent(), fit.declaredExpectedExponent(), noise, fit.verdict().name(),
                fit.explanation(), fit.fits().stream().map(f -> new FitView(f.complexity().name(), f.notation(),
                        f.relativeError(), f.expectedExponent(), f.indistinguishable())).toList());
    }

    private static String severity(String verdict) {
        return switch (verdict) {
            case "CONSISTENT" -> "INFO";
            case "INSUFFICIENT_DATA" -> "NOTE";
            default -> "WARNING";
        };
    }

    private static void noise(List<PointResult> points, List<Finding> findings) {
        points.stream().filter(p -> p.timeCv() != null && p.timeCv() > NOISY)
                .max(Comparator.comparingDouble(PointResult::timeCv))
                .ifPresent(p -> findings.add(new Finding("WARNING", "Noisy measurements", String.format(
                        Locale.ROOT, "Repeated runs of %s differ by %.0f%% (coefficient of variation). "
                                + "The machine was probably busy; the fastest run is used, but treat small "
                                + "differences with care.", p.label(), 100 * p.timeCv()))));
    }

    private StudyDefinition definition(Study study) {
        return json.read(study.getDefinition(), StudyDefinition.class);
    }

    private String username(Long id) {
        return users.findById(id).map(AppUser::getUsername).orElse(null);
    }
}
