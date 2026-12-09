package org.districompute.app.program;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.Semaphore;
import org.districompute.app.api.ApiException;
import org.districompute.app.api.ApiException.FieldViolation;
import org.districompute.app.batch.BatchViews.BatchItem;
import org.districompute.app.config.AppProperties;
import org.districompute.app.persistence.AppUser;
import org.districompute.app.persistence.Enums.StudyKind;
import org.districompute.app.persistence.UserProgram;
import org.districompute.app.persistence.UserProgramRepository;
import org.districompute.app.program.ProgramViews.CheckView;
import org.districompute.app.program.ProgramViews.CompareRequest;
import org.districompute.app.program.ProgramViews.Example;
import org.districompute.app.program.ProgramViews.Message;
import org.districompute.app.program.ProgramViews.ProgramDraft;
import org.districompute.app.program.ProgramViews.ProgramSummary;
import org.districompute.app.program.ProgramViews.ProgramView;
import org.districompute.app.program.ProgramViews.RunView;
import org.districompute.app.program.ProgramViews.SourceRequest;
import org.districompute.app.program.ProgramViews.StatusView;
import org.districompute.app.program.ProgramViews.VariantCheck;
import org.districompute.app.security.AuditService;
import org.districompute.app.security.CurrentUser;
import org.districompute.app.settings.SettingsService;
import org.districompute.app.study.StudyService;
import org.districompute.app.study.StudyViews.ProgramDefinition;
import org.districompute.app.study.StudyViews.StudyDefinition;
import org.districompute.app.study.StudyViews.StudyPoint;
import org.districompute.app.study.StudyViews.StudyView;
import org.districompute.app.task.ExecutionSettings;
import org.districompute.app.task.TaskDraft;
import org.districompute.app.task.TaskFactory;
import org.districompute.distributed.coordinator.Coordinator;
import org.districompute.program.core.ProgramMainAlgorithm;
import org.districompute.program.core.ProgramSpec;
import org.districompute.program.core.ProgramStore;
import org.districompute.program.core.ProgramVariantAlgorithm;
import org.districompute.program.runner.ProgramBundle;
import org.districompute.program.runner.ProgramCompiler;
import org.districompute.program.runner.ProgramLauncher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The Program Lab ({@code docs/program-lab.md}): users save their own Java programs, check them (compile, allow-list,
 * load, and for benchmarks a trial run of every variant), run {@code main} programs and see their output, and compare
 * them sequentially, on threads, on workers and with different JVM settings. Comparisons are studies of kind
 * {@code PROGRAM} whose experiments run the Core algorithms {@code program.main} and {@code program.variant}.
 *
 * <p>Off until an administrator enables it. Every program runs in a separate, short-lived JVM.
 */
@Service
public class ProgramService {

    /** Most saved programs per user. */
    static final int MAX_PROGRAMS = 100;
    /** Synchronous checks and runs at a time, server-wide. */
    private static final Semaphore SYNC_RUNS = new Semaphore(2);
    private static final int CHECK_TIMEOUT_SECONDS = 60;
    private static final List<String> MODES = List.of("SEQUENTIAL_CPU", "MULTITHREADED_CPU", "DISTRIBUTED_CPU");

    private final UserProgramRepository programs;
    private final SettingsService settings;
    private final StudyService studies;
    private final TaskFactory tasks;
    private final Coordinator coordinator;
    private final CurrentUser currentUser;
    private final AuditService audit;
    private final AppProperties.Limits limits;
    private final Clock clock;

    ProgramService(UserProgramRepository programs, SettingsService settings, StudyService studies, TaskFactory tasks,
            Coordinator coordinator, CurrentUser currentUser, AuditService audit, AppProperties properties,
            Clock clock) {
        this.programs = programs;
        this.settings = settings;
        this.studies = studies;
        this.tasks = tasks;
        this.coordinator = coordinator;
        this.currentUser = currentUser;
        this.audit = audit;
        this.limits = properties.limits();
        this.clock = clock;
    }

    private void requireEnabled() {
        if (!settings.programsEnabled()) {
            throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "PROGRAMS_DISABLED",
                    "Running your own programs is switched off; an administrator can enable it in Settings",
                    List.of());
        }
    }

    // ---- status and examples ----

    /**
     * What the Program Lab can do here.
     *
     * @return the status
     */
    public StatusView status() {
        int workers = 0;
        try {
            workers = (int) coordinator.workers().stream().filter(w -> w.capabilities() != null && w.capabilities()
                    .algorithm(org.districompute.core.algorithm.AlgorithmId.of(ProgramMainAlgorithm.ID)).isPresent())
                    .count();
        } catch (RuntimeException e) {
            // the coordinator is starting or stopping
        }
        return new StatusView(settings.programsEnabled(), javax.tools.ToolProvider.getSystemJavaCompiler() == null
                ? "ecj" : "javac", ProgramLauncher.canPin(), Runtime.getRuntime().availableProcessors(), workers);
    }

    /**
     * The example programs.
     *
     * @return the examples
     */
    public List<Example> examples() {
        return ProgramExamples.all();
    }

    // ---- saved programs ----

    @Transactional(readOnly = true)
    public List<ProgramSummary> list() {
        return programs.findByOwnerIdOrderByUpdatedAtDesc(currentUser.require().getId()).stream()
                .map(p -> new ProgramSummary(p.getId(), p.getName(), p.getKind(), p.getUpdatedAt())).toList();
    }

    @Transactional(readOnly = true)
    public ProgramView get(long id) {
        return view(require(id));
    }

    @Transactional
    public ProgramView create(ProgramDraft draft) {
        requireEnabled();
        AppUser owner = currentUser.require();
        if (programs.countByOwnerId(owner.getId()) >= MAX_PROGRAMS) {
            throw ApiException.conflict("TOO_MANY_PROGRAMS", "You can keep at most " + MAX_PROGRAMS + " programs");
        }
        UserProgram p = new UserProgram(owner.getId(), draft.name().strip(), clock.instant());
        apply(p, draft);
        UserProgram saved = programs.save(p);
        audit.record(owner.getUsername(), "PROGRAM_SAVED", "PROGRAM", String.valueOf(saved.getId()), saved.getName(),
                null);
        return view(saved);
    }

    @Transactional
    public ProgramView update(long id, ProgramDraft draft) {
        requireEnabled();
        UserProgram p = require(id);
        p.setName(draft.name().strip());
        apply(p, draft);
        p.setUpdatedAt(clock.instant());
        return view(programs.save(p));
    }

    @Transactional
    public void delete(long id) {
        UserProgram p = require(id);
        programs.delete(p);
        audit.record(currentUser.require().getUsername(), "PROGRAM_DELETED", "PROGRAM", String.valueOf(id),
                p.getName(), null);
    }

    private void apply(UserProgram p, ProgramDraft draft) {
        p.setSource(draft.source());
        p.setStdin(draft.stdin());
        p.setArguments(draft.arguments());
        ProgramCompiler.Compilation c = ProgramCompiler.compile(draft.source());
        p.setEntryClass(c.ok() ? c.bundle().entryClass() : null);
        p.setKind(c.ok() ? kindOf(c.bundle()) : null);
    }

    private UserProgram require(long id) {
        UserProgram p = programs.findById(id).orElseThrow(() -> ApiException.notFound("Program", id));
        if (!p.getOwnerId().equals(currentUser.require().getId())) {
            throw ApiException.notFound("Program", id);
        }
        return p;
    }

    private static ProgramView view(UserProgram p) {
        return new ProgramView(p.getId(), p.getName(), p.getKind(), p.getEntryClass(), p.getSource(), p.getStdin(),
                p.getArguments(), p.getCreatedAt(), p.getUpdatedAt());
    }

    // ---- check and run ----

    private static List<Message> messages(ProgramCompiler.Compilation c) {
        return c.messages().stream().map(m -> new Message(m.kind(), m.line(), m.column(), m.message())).toList();
    }

    private static <T> T synchronous(java.util.function.Supplier<T> work) {
        if (!SYNC_RUNS.tryAcquire()) {
            throw ApiException.tooManyRequests("Two programs are already being checked or run; try again in a moment");
        }
        try {
            return work.get();
        } finally {
            SYNC_RUNS.release();
        }
    }

    private static ProgramLauncher.Result launch(ProgramBundle bundle, String mode, List<String> args, String stdin,
            int timeoutSeconds) {
        return ProgramLauncher.run(new ProgramLauncher.Request(bundle, mode, args, stdin, 512, timeoutSeconds, false,
                List.of(), Map.of()), () -> false, List.of());
    }

    /** Kind of a compiled program, found by loading it in a child JVM. */
    private static String kindOf(ProgramBundle bundle) {
        ProgramLauncher.Result d = launch(bundle, "describe", List.of(), null, CHECK_TIMEOUT_SECONDS);
        return d.ok() ? d.reply().getProperty("kind") : null;
    }

    /**
     * Compiles a source, checks it against the allow-list, loads it and, for a benchmark, runs every variant once.
     *
     * @param request the source and the size to try
     * @return the outcome
     */
    public CheckView check(SourceRequest request) {
        requireEnabled();
        return synchronous(() -> {
            ProgramCompiler.Compilation c = ProgramCompiler.compile(request.source());
            if (!c.ok()) {
                return new CheckView(false, null, null, c.compiler(), messages(c), List.of(), null, null);
            }
            ProgramLauncher.Result d = launch(c.bundle(), "describe", List.of(), null, CHECK_TIMEOUT_SECONDS);
            if (!d.ok()) {
                return new CheckView(false, null, c.bundle().entryClass(), c.compiler(), messages(c), List.of(), null,
                        "The program could not be loaded: " + d.failure());
            }
            String kind = d.reply().getProperty("kind");
            if (!"BENCHMARK".equals(kind)) {
                return new CheckView(true, kind, c.bundle().entryClass(), c.compiler(), messages(c), List.of(), null,
                        null);
            }
            int size = request.size() == null ? 1000 : request.size();
            ProgramLauncher.Result t = launch(c.bundle(), "check", List.of(Integer.toString(size), "42"), null,
                    CHECK_TIMEOUT_SECONDS);
            List<VariantCheck> variants = new ArrayList<>();
            Properties described = d.reply();
            Properties tried = t.reply();
            int count = Integer.parseInt(described.getProperty("variants", "0"));
            List<String> names = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                names.add(described.getProperty("variant." + i + ".name"));
            }
            String first = null;
            for (int i : sourceOrder(names, request.source())) {
                String digest = tried.getProperty("variant." + i + ".digest");
                first = first == null ? digest : first;
                String nanos = tried.getProperty("variant." + i + ".nanos");
                variants.add(new VariantCheck(described.getProperty("variant." + i + ".name"),
                        described.getProperty("variant." + i + ".kind"), nanos == null ? null
                        : Long.parseLong(nanos) / 1e6, digest, tried.getProperty("variant." + i + ".preview"),
                        digest == null || first == null ? null : first.equals(digest)));
            }
            return new CheckView(t.ok(), kind, c.bundle().entryClass(), c.compiler(), messages(c), variants, size,
                    t.ok() ? null : "Trying the variants at n = " + size + " failed: " + t.failure());
        });
    }

    /**
     * Compiles and runs a {@code main} program once, on all cores, and returns its output.
     *
     * @param request the source, standard input and arguments
     * @return the outcome
     */
    public RunView run(SourceRequest request) {
        requireEnabled();
        return synchronous(() -> {
            ProgramCompiler.Compilation c = ProgramCompiler.compile(request.source());
            if (!c.ok()) {
                return new RunView(false, messages(c), null, false, "", "", null, null, "The program did not compile");
            }
            String kind = kindOf(c.bundle());
            if (!"MAIN".equals(kind)) {
                return new RunView(false, messages(c), null, false, "", "", null, null, "BENCHMARK".equals(kind)
                        ? "This is an algorithm comparison (Benchmark): use Check to try its variants, or Compare"
                        : "The program has no public static void main(String[] args)");
            }
            List<List<String>> sets = argumentSets(request.arguments());
            ProgramLauncher.Result r = launch(c.bundle(), "main", sets.get(0), request.stdin(), limits.maxRunDuration()
                    .toSeconds() > 300 ? 300 : (int) limits.maxRunDuration().toSeconds());
            boolean ok = r.ok() && r.exitCode() == 0;
            return new RunView(ok, messages(c), r.exitCode(), r.timedOut(), r.stdout(), r.stderr(),
                    r.programNanos() < 0 ? null : r.programNanos() / 1e6, r.wallNanos() / 1e6, ok ? null
                    : r.failure());
        });
    }

    /** One argument list per non-empty line; words separated by spaces, "quoted words" kept together. */
    static List<List<String>> argumentSets(String text) {
        List<List<String>> sets = new ArrayList<>();
        if (text != null) {
            for (String line : text.split("\\R")) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> args = new ArrayList<>();
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"([^\"]*)\"|(\\S+)").matcher(line);
                while (m.find()) {
                    args.add(m.group(1) != null ? m.group(1) : m.group(2));
                }
                sets.add(args);
            }
        }
        if (sets.isEmpty()) {
            sets.add(List.of());
        }
        if (sets.size() > 32) {
            throw invalid("arguments", "TOO_MANY", "At most 32 input sets (lines)");
        }
        return sets;
    }

    // ---- comparison ----

    private static ApiException invalid(String field, String code, String message) {
        return ApiException.invalid(message, List.of(new FieldViolation(field, code, message)));
    }

    private static ExecutionSettings settings(String mode, Integer threads, int repetitions, Integer timeoutSeconds) {
        return new ExecutionSettings(mode, threads, null, null, null, null, null, null, null, null, null,
                timeoutSeconds, null, null, repetitions);
    }

    private int eligibleWorkers(TaskDraft probe, AppUser owner, boolean admin) {
        try {
            return coordinator.advise(tasks.spec(tasks.prepare(probe, owner, admin), "program-probe", null))
                    .runtime().eligibleWorkers().size();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /**
     * Compiles a saved program, registers it, plans the comparison and submits it as a study.
     *
     * @param id the saved program
     * @param request what to compare
     * @return the study
     */
    public StudyView compare(long id, CompareRequest request) {
        requireEnabled();
        AppUser owner = currentUser.require();
        boolean admin = currentUser.isAdmin();
        UserProgram saved = require(id);
        ProgramCompiler.Compilation c = ProgramCompiler.compile(saved.getSource());
        if (!c.ok()) {
            throw ApiException.invalid("The program does not compile or uses things programs may not use",
                    c.messages().stream().map(m -> new FieldViolation("source", m.kind(), (m.line() > 0 ? "line "
                            + m.line() + ": " : "") + m.message())).toList());
        }
        ProgramLauncher.Result described = synchronous(() -> launch(c.bundle(), "describe", List.of(), null,
                CHECK_TIMEOUT_SECONDS));
        if (!described.ok()) {
            throw invalid("source", "NOT_LOADABLE", "The program could not be loaded: " + described.failure());
        }
        String kind = described.reply().getProperty("kind");
        int repetitions = request.repetitions() == null ? 3 : request.repetitions();
        int heap = request.heapMb() == null ? 512 : request.heapMb();
        int timeout = request.timeoutSeconds() == null ? 120 : request.timeoutSeconds();
        long maxRun = limits.maxRunDuration().toSeconds();
        if (timeout > maxRun) {
            throw invalid("timeoutSeconds", "TOO_LONG", "Runs may take at most " + maxRun + " s here");
        }
        Set<String> modes = new LinkedHashSet<>(request.modes() == null || request.modes().isEmpty() ? MODES
                : request.modes());
        for (String m : modes) {
            if (!MODES.contains(m)) {
                throw invalid("modes", "UNKNOWN_MODE", m + " is not one of " + MODES);
            }
        }
        List<String> variants = new ArrayList<>();
        List<String> variantKinds = new ArrayList<>();
        int count = Integer.parseInt(described.reply().getProperty("variants", "0"));
        List<String> found = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            found.add(described.reply().getProperty("variant." + i + ".name"));
        }
        for (int i : sourceOrder(found, saved.getSource())) {
            variants.add(found.get(i));
            variantKinds.add(described.reply().getProperty("variant." + i + ".kind"));
        }
        List<List<String>> sets = argumentSets(saved.getArguments());
        ProgramSpec spec = new ProgramSpec(ProgramStore.newId(), owner.getId(), c.bundle(), kind,
                java.util.stream.IntStream.range(0, count).mapToObj(i -> new ProgramSpec.VariantInfo(variants.get(i),
                        variantKinds.get(i))).toList(), sets, saved.getStdin(), heap, timeout);
        ProgramStore.register(spec);

        List<BatchItem> items = new ArrayList<>();
        List<StudyPoint> points = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        List<Integer> sizes = List.of();
        String name = request.name() == null || request.name().isBlank() ? "Program: " + saved.getName()
                : request.name().strip();
        if ("MAIN".equals(kind)) {
            Map<String, Object> base = Map.of("spec", spec.id(), "gc", "DEFAULT");
            int threads = Math.max(1, Math.min(tasks.maxThreads(), sets.size()));
            if (modes.contains("SEQUENTIAL_CPU")) {
                add(items, points, "Serial (one core)", new TaskDraft(ProgramMainAlgorithm.ID, base, Map.of(),
                        settings("SEQUENTIAL_CPU", null, repetitions, null)), "SEQUENTIAL_CPU", null, null, "DEFAULT");
            }
            if (modes.contains("MULTITHREADED_CPU")) {
                add(items, points, "Parallel (all cores" + (sets.size() > 1 ? ", " + threads + " input sets at once"
                        : "") + ")", new TaskDraft(ProgramMainAlgorithm.ID, base, Map.of(), settings(
                        "MULTITHREADED_CPU", threads, repetitions, null)), "MULTITHREADED_CPU", threads, null,
                        "DEFAULT");
            }
            if (modes.contains("DISTRIBUTED_CPU")) {
                TaskDraft draft = new TaskDraft(ProgramMainAlgorithm.ID, base, Map.of(), settings("DISTRIBUTED_CPU",
                        null, repetitions, null));
                if (eligibleWorkers(draft, owner, admin) > 0) {
                    add(items, points, "Distributed (workers)", draft, "DISTRIBUTED_CPU", null, null, "DEFAULT");
                } else {
                    skipped.add("Distributed: no connected worker runs user programs (start workers with "
                            + "DISTRICOMPUTE_ALLOW_USER_PROGRAMS=1)");
                }
            }
            if (Boolean.TRUE.equals(request.gcVariants())) {
                for (String gc : List.of("SERIAL", "PARALLEL", "G1")) {
                    add(items, points, gc.charAt(0) + gc.substring(1).toLowerCase(java.util.Locale.ROOT)
                            + " garbage collector (all cores)", new TaskDraft(ProgramMainAlgorithm.ID,
                            Map.of("spec", spec.id(), "gc", gc), Map.of(), settings("MULTITHREADED_CPU", threads,
                            repetitions, null)), "MULTITHREADED_CPU", threads, null, gc);
                }
            }
        } else if ("BENCHMARK".equals(kind)) {
            sizes = request.sizes() == null || request.sizes().isEmpty() ? List.of(1000, 10_000, 100_000)
                    : request.sizes().stream().distinct().sorted().toList();
            int largest = sizes.get(sizes.size() - 1);
            long seed = request.seed() == null ? 42 : request.seed();
            List<Integer> levels = request.threads() == null || request.threads().isEmpty()
                    ? defaultThreads(tasks.maxThreads()) : request.threads().stream().distinct().sorted().toList();
            for (int s : sizes) {
                for (int v = 0; v < count; v++) {
                    if (modes.contains("SEQUENTIAL_CPU")) {
                        add(items, points, variants.get(v) + ", n = " + s, variantDraft(spec, v, s, seed, 1, 0,
                                "SEQUENTIAL_CPU", null, repetitions), "SEQUENTIAL_CPU", 1, (long) s, variants.get(v));
                    }
                }
            }
            for (int v = 0; v < count; v++) {
                String vk = variantKinds.get(v);
                if (!"SEQUENTIAL".equals(vk) && modes.contains("MULTITHREADED_CPU")) {
                    for (int t : levels) {
                        add(items, points, variants.get(v) + ", n = " + largest + ", " + t + " threads",
                                variantDraft(spec, v, largest, seed, t, 0, "MULTITHREADED_CPU", 1, repetitions),
                                "MULTITHREADED_CPU", t, (long) largest, variants.get(v));
                    }
                }
                if (modes.contains("DISTRIBUTED_CPU") && "DISTRIBUTED".equals(vk)) {
                    TaskDraft probe = variantDraft(spec, v, largest, seed, 1, 4, "DISTRIBUTED_CPU", null, 1);
                    int workers = eligibleWorkers(probe, owner, admin);
                    if (workers > 0) {
                        int slices = Math.min(64, Math.max(2, workers * 4));
                        add(items, points, variants.get(v) + ", n = " + largest + ", " + slices + " slices on "
                                + workers + " worker" + (workers == 1 ? "" : "s"), variantDraft(spec, v, largest,
                                seed, 1, slices, "DISTRIBUTED_CPU", null, repetitions), "DISTRIBUTED_CPU", null,
                                (long) largest, variants.get(v));
                    } else {
                        skipped.add(variants.get(v) + " on workers: no connected worker runs user programs");
                    }
                } else if (modes.contains("DISTRIBUTED_CPU") && !"DISTRIBUTED".equals(vk)) {
                    skipped.add(variants.get(v) + " on workers: only map-reduce variants (distributed = true) can be "
                            + "split over workers");
                }
            }
        } else {
            throw invalid("source", "NOT_RUNNABLE", "The program has neither main(String[]) nor Benchmark variants");
        }
        if (items.isEmpty()) {
            throw invalid("modes", "NOTHING_TO_RUN", "Nothing can run with these settings: " + String.join("; ",
                    skipped));
        }
        if (items.size() > limits.maxBatchSize()) {
            throw invalid("sizes", "TOO_LARGE", "The comparison needs " + items.size() + " experiments; at most "
                    + limits.maxBatchSize() + " run as one batch. Use fewer sizes, threads or variants.");
        }
        ProgramDefinition program = new ProgramDefinition(saved.getId(), saved.getName(), kind,
                c.bundle().entryClass(), sets.size(), variants, variantKinds, sizes, ProgramLauncher.canPin());
        StudyDefinition definition = new StudyDefinition(StudyKind.PROGRAM, repetitions, 0, null, null, true, null,
                null, null, Runtime.getRuntime().availableProcessors(), points, List.copyOf(modes), List.copyOf(skipped),
                program);
        audit.record(owner.getUsername(), "PROGRAM_COMPARED", "PROGRAM", String.valueOf(id), kind + ", "
                + items.size() + " experiments", null);
        return studies.createPlanned(name, StudyKind.PROGRAM, items, definition);
    }

    /**
     * Indexes of the variants in the order their names appear in the source (reflection returns methods in no
     * particular order).
     */
    static List<Integer> sourceOrder(List<String> names, String source) {
        return java.util.stream.IntStream.range(0, names.size()).boxed().sorted(java.util.Comparator.comparingInt(i -> {
            int at = source.indexOf("\"" + names.get(i) + "\"");
            return at < 0 ? Integer.MAX_VALUE : at;
        })).toList();
    }

    static List<Integer> defaultThreads(int max) {
        Set<Integer> levels = new LinkedHashSet<>();
        for (int t = 2; t <= max && levels.size() < 4; t *= 2) {
            levels.add(t);
        }
        levels.add(Math.max(1, max));
        return levels.stream().sorted().toList();
    }

    private static TaskDraft variantDraft(ProgramSpec spec, int variant, int size, long seed, int threads, int slices,
            String mode, Integer engineThreads, int repetitions) {
        Map<String, Object> params = new java.util.LinkedHashMap<>();
        params.put("spec", spec.id());
        params.put("variant", variant);
        params.put("size", size);
        params.put("seed", seed);
        params.put("threads", threads);
        params.put("slices", slices);
        return new TaskDraft(ProgramVariantAlgorithm.ID, params, Map.of(), settings(mode, engineThreads, repetitions,
                null));
    }

    private static void add(List<BatchItem> items, List<StudyPoint> points, String label, TaskDraft draft, String mode,
            Integer threads, Long size, String variant) {
        items.add(new BatchItem(label, "Program Lab", draft, null));
        points.add(new StudyPoint(items.size(), label, draft.algorithm(), mode, threads, size, variant));
    }
}
