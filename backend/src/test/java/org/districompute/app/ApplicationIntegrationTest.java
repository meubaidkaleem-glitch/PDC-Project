package org.districompute.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.StreamSupport;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.districompute.app.testing.ApiClient;
import org.districompute.app.testing.ApiClient.Response;
import org.districompute.distributed.coordinator.Coordinator;
import org.districompute.distributed.scheduler.PolicyName;
import org.districompute.distributed.security.SharedSecret;
import org.districompute.distributed.worker.WorkerConfig;
import org.districompute.distributed.worker.WorkerNode;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

/**
 * The application end to end over real HTTP: the embedded coordinator, two worker nodes on loopback TCP, the
 * browser's session and CSRF handling. No component is mocked. The same tests run against each supported database:
 * MySQL ({@link ApplicationOnMysqlTest}) and the standalone mode's embedded H2
 * ({@link ApplicationStandaloneTest}).
 */
@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class ApplicationIntegrationTest {

    private static final String SECRET = "integration-test-cluster-secret";
    static final String ADMIN_PASSWORD = "admin-password-for-tests";
    private static final String USER_PASSWORD = "alice-password-for-tests";
    private static final Path DATA;

    static {
        try {
            DATA = Files.createTempDirectory("districompute-it");
            Files.writeString(DATA.resolve("cluster.secret"), SECRET);
            Files.writeString(DATA.resolve("admin.password"), ADMIN_PASSWORD);
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("districompute.coordinator.secret-file", () -> DATA.resolve("cluster.secret").toString());
        registry.add("districompute.security.admin-password-file", () -> DATA.resolve("admin.password").toString());
    }

    static String newDataDirectory(String name) {
        try {
            return Files.createDirectories(DATA.resolve(name)).toString();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @LocalServerPort
    private int port;
    @Autowired
    private org.districompute.app.execution.ExecutionService execution;
    @Autowired
    private Coordinator coordinator;

    private final List<WorkerNode> workers = new ArrayList<>();
    private ApiClient admin;
    private ApiClient alice;

    @BeforeAll
    void start() {
        for (String id : List.of("w1", "w2")) {
            WorkerNode node = WorkerNode.start(WorkerConfig.builder("127.0.0.1", coordinator.port(),
                    SharedSecret.of(SECRET)).workerId(id).maxConcurrentTasks(2).build());
            assertTrue(node.awaitRegistered(Duration.ofSeconds(20)), node.lastError());
            workers.add(node);
        }
        admin = new ApiClient(port);
        assertEquals(200, admin.login("admin", ADMIN_PASSWORD).status());
        Response created = admin.post("/api/v1/users", Map.of("username", "alice", "password", USER_PASSWORD,
                "role", "USER"));
        assertEquals(201, created.status(), created.body());
        alice = new ApiClient(port);
        assertEquals(200, alice.login("alice", USER_PASSWORD).status());
    }

    @AfterAll
    void stop() {
        workers.forEach(WorkerNode::abort);
    }

    @Test
    void anonymousCallsAreRejectedAndWritesNeedTheCsrfToken() {
        ApiClient anonymous = new ApiClient(port);
        Response unauthenticated = anonymous.get("/api/v1/experiments");
        assertEquals(401, unauthenticated.status());
        assertEquals("UNAUTHENTICATED", unauthenticated.json().path("code").stringValue(), "a problem, not a redirect");
        assertEquals(200, anonymous.get("/api/v1/system/info").status(), "versions are public");
        assertFalse(anonymous.get("/api/v1/auth/session").json().path("authenticated").asBoolean());
        assertEquals(401, new ApiClient(port).login("alice", "wrong-password").status());
        Response withoutToken = alice.postWithoutCsrf("/api/v1/tasks/validate", draft("primes.count",
                Map.of("upperBound", 1000), "SEQUENTIAL_CPU"));
        assertEquals(403, withoutToken.status());
        assertEquals("CSRF_TOKEN_INVALID", withoutToken.json().path("code").stringValue(), withoutToken.body());
        assertEquals("alice", alice.get("/api/v1/auth/session").json().path("username").stringValue());
        JsonNode info = anonymous.get("/api/v1/system/info").json();
        assertEquals("0.1", info.path("protocol").stringValue());
    }

    @Test
    void repeatedFailedSignInsAreRefusedForAWhile() {
        for (int i = 0; i < 5; i++) {
            assertEquals(401, new ApiClient(port).login("mallory", "guess-" + i).status());
        }
        Response blocked = new ApiClient(port).login("mallory", "guess-5");
        assertEquals(429, blocked.status(), blocked.body());
        assertEquals("TOO_MANY_LOGIN_ATTEMPTS", blocked.json().path("code").stringValue());
        assertEquals(200, new ApiClient(port).login("alice", USER_PASSWORD).status(), "other users can still sign in");
    }

    @Test
    void theOpenApiDocumentDescribesTheApi() {
        assertEquals(401, new ApiClient(port).get("/v3/api-docs").status(), "documentation needs a session");
        Response docs = alice.get("/v3/api-docs");
        assertEquals(200, docs.status(), docs.body());
        JsonNode paths = docs.json().path("paths");
        for (String path : List.of("/api/v1/experiments", "/api/v1/experiments/{id}", "/api/v1/tasks/analyze",
                "/api/v1/algorithms", "/api/v1/workers", "/api/v1/workers/{id}/deactivate", "/api/v1/inputs")) {
            assertTrue(paths.has(path), "missing " + path);
        }
    }

    @Test
    void theCatalogIsCoresRegistry() {
        JsonNode algorithms = alice.get("/api/v1/algorithms").json();
        assertEquals(16, algorithms.size(), "15 built into Core and the example plug-in");
        JsonNode multiply = alice.get("/api/v1/algorithms/matrix.multiply").json();
        assertEquals("MATRIX", multiply.path("category").stringValue());
        Map<String, Boolean> executable = new LinkedHashMap<>();
        multiply.path("modes").forEach(m -> executable.put(m.path("mode").stringValue(),
                m.path("executable").asBoolean()));
        assertEquals(Map.of("SEQUENTIAL_CPU", true, "MULTITHREADED_CPU", true, "DISTRIBUTED_CPU", true, "GPU", false,
                "HYBRID", false), executable, "GPU and hybrid are never offered as available");
        Map<String, Boolean> categories = new LinkedHashMap<>();
        alice.get("/api/v1/categories").json().forEach(c -> categories.put(c.path("id").stringValue(),
                c.path("available").asBoolean()));
        assertTrue(categories.get("MATRIX") && categories.get("NUMERICAL") && categories.get("DATA")
                && categories.get("IMAGE_SIGNAL"));
        assertTrue(categories.get("SIMULATION") && categories.get("CUSTOM"),
                "simulations are built in; the example plug-in is a custom algorithm");
        JsonNode collatz = alice.get("/api/v1/algorithms/custom.collatz").json();
        assertEquals("CUSTOM", collatz.path("category").stringValue());
        assertEquals("SIMULATION", alice.get("/api/v1/algorithms/simulation.heat-diffusion").json().path("category")
                .stringValue());

        JsonNode merge = alice.get("/api/v1/algorithms/sort.merge").json().path("complexity");
        assertEquals("O(n log n)", merge.path("timeNotation").stringValue());
        assertEquals("LINEAR", merge.path("space").stringValue());
        assertEquals("size", merge.path("sizeParameters").path(0).stringValue());
        JsonNode insertion = alice.get("/api/v1/algorithms/sort.insertion").json();
        assertEquals("QUADRATIC", insertion.path("complexity").path("time").stringValue());
        assertTrue(insertion.path("partitionStrategy").isNull() || insertion.path("partitionStrategy").isMissingNode(),
                "a sequential-only algorithm has no partition strategy");
        assertEquals("IMAGE_SIGNAL", alice.get("/api/v1/algorithms/image.mandelbrot").json().path("category")
                .stringValue());
        assertEquals(404, alice.get("/api/v1/algorithms/no.such").status());
    }

    @Test
    void invalidTasksAreRejectedWithCoresViolations() {
        Response invalid = alice.post("/api/v1/tasks/validate", draft("matrix.multiply",
                Map.of("rowsA", -3, "colsA", 4, "colsB", 4), "SEQUENTIAL_CPU"));
        assertEquals(400, invalid.status(), invalid.body());
        assertEquals("VALIDATION_FAILED", invalid.json().path("code").stringValue());
        // The path is the one the form uses to place the message next to its field.
        assertEquals("parameters.rowsA", invalid.json().path("violations").path(0).path("field").stringValue(),
                invalid.body());

        Response gpu = alice.post("/api/v1/tasks/validate", draft("primes.count", Map.of("upperBound", 1000), "GPU"));
        assertEquals(400, gpu.status());
        assertTrue(gpu.body().contains("execution.mode") && gpu.body().contains("GPU execution is not available"),
                gpu.body());

        Response valid = alice.post("/api/v1/tasks/validate", draft("matrix.multiply",
                Map.of("rowsA", 64, "colsA", 48, "colsB", 40), "MULTITHREADED_CPU"));
        assertEquals(200, valid.status(), valid.body());
        assertTrue(valid.json().path("workload").path("estimatedOperations").asDouble() > 0);
    }

    @Test
    void theAdvisorExplainsEveryModeWithTheClustersResources() {
        Response response = alice.post("/api/v1/tasks/analyze", draft("primes.count",
                Map.of("upperBound", 20_000_000), "DISTRIBUTED_CPU"));
        assertEquals(200, response.status(), response.body());
        JsonNode advice = response.json();
        assertEquals(5, advice.path("modes").size());
        Set<String> eligible = new HashSet<>();
        advice.path("resources").path("eligibleWorkers").forEach(w -> eligible.add(w.stringValue()));
        assertEquals(Set.of("w1", "w2"), eligible);
        advice.path("modes").forEach(m -> {
            if (Set.of("GPU", "HYBRID").contains(m.path("mode").stringValue())) {
                assertFalse(m.path("executable").asBoolean());
            }
            assertTrue(Set.of("MEASURED", "HISTORICAL", "THEORETICAL", "NONE")
                    .contains(m.path("estimateBasis").stringValue()));
        });
        assertTrue(Set.of("HIGH", "MEDIUM", "LOW", "NONE").contains(advice.path("confidence").stringValue()));
        assertFalse(advice.path("explanation").stringValue().isBlank());
    }

    @Test
    void aMatrixMultiplicationRunsInEveryModeWithTheSameVerifiedResult() {
        Map<String, Object> parameters = Map.of("rowsA", 96, "colsA", 64, "colsB", 80, "seed", 7);
        String sequential = create("seq", draft("matrix.multiply", parameters, "SEQUENTIAL_CPU",
                Map.of("repetitions", 2)));
        String multithreaded = create("mt", draft("matrix.multiply", parameters, "MULTITHREADED_CPU",
                Map.of("threads", 2)));
        String distributed = create("dist", draft("matrix.multiply", parameters, "DISTRIBUTED_CPU",
                Map.of("schedulingPolicy", "DYNAMIC", "partitionsPerSlot", 2)));
        Set<String> digests = new HashSet<>();
        for (String id : List.of(sequential, multithreaded, distributed)) {
            JsonNode detail = await(alice, id);
            assertEquals("COMPLETED", detail.path("summary").path("status").stringValue(), detail.toString());
            for (JsonNode run : detail.path("runs")) {
                assertEquals("COMPLETED", run.path("status").stringValue());
                assertTrue(run.path("verificationPassed").asBoolean());
                digests.add(run.path("resultDigest").stringValue());
            }
            for (JsonNode result : detail.path("results")) {
                assertEquals("VERIFIED", result.path("validationStatus").stringValue());
                assertTrue(result.path("stored").asBoolean(), result.toString());
                assertTrue(result.path("storedDigestMatch").asBoolean(), "the stored value is the verified one");
            }
            assertTrue(metricNames(detail).contains("wall_time"));
        }
        assertEquals(1, digests.size(), "sequential, multithreaded and distributed results are bitwise equal");

        JsonNode seq = await(alice, sequential);
        assertEquals(2, seq.path("runs").size());
        JsonNode wall = stat(seq, "wall_time");
        assertEquals(2, wall.path("count").asInt(), "statistics over both repetitions");

        JsonNode dist = await(alice, distributed);
        Set<String> names = metricNames(dist);
        assertTrue(names.containsAll(Set.of("kernel_time_sum", "transfer_time_sum", "bytes_sent", "workers_used",
                "communication_ratio")), names.toString());
        JsonNode live = alice.get("/api/v1/experiments/" + distributed + "/live").json();
        assertTrue(live.path("totalPartitions").asInt() >= 1);
        assertEquals(live.path("totalPartitions").asInt(), live.path("completedPartitions").asInt());
        assertFalse(live.path("partitions").isEmpty());

        Response preview = alice.get("/api/v1/experiments/" + distributed + "/runs/1/result/preview?rows=5&columns=4");
        assertEquals(200, preview.status(), preview.body());
        assertEquals(96, preview.json().path("totalRows").asInt());
        assertEquals(5, preview.json().path("rows").size());
        assertEquals(4, preview.json().path("rows").get(0).size());
        Response download = alice.get("/api/v1/experiments/" + distributed + "/runs/1/result/download");
        assertEquals(200, download.status());
        assertTrue(download.disposition().contains("attachment"));
        assertEquals(97, download.body().split("\n").length, "header plus 96 rows");

        List<String> types = new ArrayList<>();
        alice.get("/api/v1/experiments/" + distributed + "/events?limit=1000").json()
                .forEach(e -> types.add(e.path("type").stringValue()));
        assertTrue(types.containsAll(List.of("RUN_SUBMITTED", "ATTEMPT_ASSIGNED", "TASK_FINISHED", "RUN_FINISHED")),
                types.toString());
        JsonNode task = alice.get("/api/v1/tasks/" + distributed + "-r1").json();
        assertEquals("COMPLETED", task.path("run").path("status").stringValue());
    }

    @Test
    void experimentsOfOneWorkloadAreComparedAgainstTheSequentialBaseline() {
        Map<String, Object> parameters = Map.of("rowsA", 80, "colsA", 72, "colsB", 64, "seed", 11);
        String parallel = create("cmp-mt", draft("matrix.multiply", parameters, "MULTITHREADED_CPU",
                Map.of("threads", 2, "repetitions", 2)));
        String sequential = create("cmp-seq", draft("matrix.multiply", parameters, "SEQUENTIAL_CPU",
                Map.of("repetitions", 3)));
        String distributed = create("cmp-dist", draft("matrix.multiply", parameters, "DISTRIBUTED_CPU"));
        Map<String, Double> walls = new HashMap<>();
        Map<String, Double> executions = new HashMap<>();
        for (String id : List.of(parallel, sequential, distributed)) {
            JsonNode detail = await(alice, id);
            assertEquals("COMPLETED", detail.path("summary").path("status").stringValue(), detail.toString());
            walls.put(id, detail.path("summary").path("medianWallTimeMs").asDouble());
            executions.put(id, stat(detail, "execution_time").path("median").asDouble());
        }

        Response response = alice.post("/api/v1/analysis/compare",
                Map.of("experimentIds", List.of(parallel, sequential, distributed)));
        assertEquals(200, response.status(), response.body());
        JsonNode comparison = response.json();
        assertTrue(comparison.path("comparable").asBoolean(), comparison.toString());
        assertEquals(sequential, comparison.path("baselineId").stringValue(), "a sequential experiment is the baseline");
        assertEquals("EXECUTION_TIME", comparison.path("basis").stringValue(), "Core's time is the default basis");
        JsonNode mt = comparison.path("experiments").get(0);
        assertEquals(parallel, mt.path("id").stringValue(), "experiments keep the requested order");
        assertEquals(2, mt.path("completedRuns").asInt());
        assertEquals(executions.get(sequential) / executions.get(parallel), mt.path("speedup").asDouble(), 1e-9);
        assertEquals(mt.path("speedup").asDouble() / 2, mt.path("efficiency").asDouble(), 1e-9);
        assertEquals("thread", mt.path("efficiencyBasis").stringValue());
        JsonNode seq = comparison.path("experiments").get(1);
        assertEquals(1.0, seq.path("speedup").asDouble(), 1e-12);
        assertEquals(3, seq.path("wallTime").path("count").asInt());
        assertTrue(seq.path("breakdown").has("waiting") && seq.path("breakdown").has("compute_time")
                && seq.path("breakdown").has("other"), seq.path("breakdown").toString());
        JsonNode byWall = alice.post("/api/v1/analysis/compare", Map.of("experimentIds",
                List.of(parallel, sequential, distributed), "basis", "WALL_TIME")).json();
        assertEquals(walls.get(sequential) / walls.get(parallel),
                byWall.path("experiments").get(0).path("speedup").asDouble(), 1e-9);
        assertEquals(400, alice.post("/api/v1/analysis/compare", Map.of("experimentIds",
                List.of(parallel, sequential), "basis", "CPU_TIME")).status());
        JsonNode dist = comparison.path("experiments").get(2);
        assertEquals("worker", dist.path("efficiencyBasis").stringValue());
        assertTrue(dist.path("indicators").has("communication_ratio"), dist.path("indicators").toString());
        Set<String> codes = new HashSet<>();
        comparison.path("issues").forEach(i -> codes.add(i.path("code").stringValue()));
        assertTrue(codes.containsAll(Set.of("RESULTS_IDENTICAL", "SINGLE_RUN")), codes.toString());
        assertFalse(comparison.path("summary").isEmpty());

        String smaller = create("cmp-small", draft("matrix.multiply", Map.of("rowsA", 16, "colsA", 16, "colsB", 16),
                "SEQUENTIAL_CPU"));
        await(alice, smaller);
        JsonNode mismatch = alice.post("/api/v1/analysis/compare",
                Map.of("experimentIds", List.of(sequential, smaller))).json();
        assertFalse(mismatch.path("comparable").asBoolean(), "different sizes are not compared");
        assertTrue(mismatch.path("issues").toString().contains("DIMENSIONS_DIFFER"), mismatch.toString());
        assertTrue(mismatch.path("experiments").get(1).path("speedup").isNull());

        JsonNode group = null;
        for (JsonNode g : alice.get("/api/v1/analysis/workloads").json()) {
            if (g.path("experimentIds").toString().contains(sequential)) {
                group = g;
            }
        }
        assertTrue(group != null, "the workload is listed");
        assertEquals(3, group.path("modes").size(), group.toString());
        assertFalse(group.path("experimentIds").toString().contains(smaller), "another size is another workload");

        assertEquals(400, alice.post("/api/v1/analysis/compare", Map.of("experimentIds", List.of(sequential)))
                .status());
        assertEquals("DUPLICATE_EXPERIMENT", alice.post("/api/v1/analysis/compare",
                Map.of("experimentIds", List.of(sequential, sequential))).json().path("code").stringValue());
        assertEquals("BASELINE_NOT_COMPARED", alice.post("/api/v1/analysis/compare", Map.of("experimentIds",
                List.of(sequential, parallel), "baselineId", distributed)).json().path("code").stringValue());
        assertEquals(404, anotherUser().post("/api/v1/analysis/compare",
                Map.of("experimentIds", List.of(sequential, parallel))).status(), "other users' experiments stay hidden");
    }

    @Test
    void reportsAndExportsAreGeneratedFromStoredData() throws Exception {
        Map<String, Object> parameters = Map.of("rowsA", 40, "colsA", 30, "colsB", 20);
        String sequential = create("report seq", draft("matrix.multiply", parameters, "SEQUENTIAL_CPU",
                Map.of("repetitions", 2)));
        String parallel = create("report, \"mt\" =1+1", draft("matrix.multiply", parameters, "MULTITHREADED_CPU",
                Map.of("threads", 2)));
        await(alice, sequential);
        await(alice, parallel);

        Response pdf = alice.get("/api/v1/experiments/" + sequential + "/report?format=pdf");
        assertEquals(200, pdf.status(), pdf.body());
        assertEquals("application/pdf", pdf.contentType());
        assertTrue(pdf.disposition().startsWith("attachment") && pdf.disposition().contains(".pdf"),
                pdf.disposition());
        try (PDDocument document = Loader.loadPDF(alice.bytes("/api/v1/experiments/" + sequential
                + "/report?format=pdf"))) {
            String text = new PDFTextStripper().getText(document);
            for (String expected : List.of("Experiment report", "report seq", sequential, "matrix.multiply",
                    "Measurements over completed runs", "wall_time", "Freivalds")) {
                assertTrue(text.contains(expected), expected + " missing from the PDF");
            }
        }

        Response csv = alice.get("/api/v1/experiments/" + sequential + "/report?format=csv");
        assertEquals(200, csv.status());
        assertTrue(csv.contentType().startsWith("text/csv"), csv.contentType());
        String[] lines = csv.body().replace("\uFEFF", "").split("\r\n");
        assertEquals(3, lines.length, "header and one line per run");
        assertTrue(lines[0].startsWith("experiment_id,run_index,") && lines[0].contains("wall_time [ms]")
                && lines[0].contains("execution_time [ms]"), lines[0]);

        JsonNode json = alice.get("/api/v1/experiments/" + sequential + "/report?format=json").json();
        assertEquals("experiment", json.path("report").stringValue());
        assertEquals(sequential, json.path("experiment").path("summary").path("id").stringValue());
        assertEquals("0.1", json.path("versions").path("protocol").stringValue());
        assertTrue(json.path("metricValues").size() > 10);

        String ids = sequential + "," + parallel;
        try (PDDocument document = Loader.loadPDF(alice.bytes("/api/v1/analysis/report?format=pdf&ids=" + ids))) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Comparison report") && text.contains("Findings") && text.contains("(baseline)"),
                    text);
        }
        String comparisonCsv = alice.get("/api/v1/analysis/report?format=csv&basis=WALL_TIME&ids=" + ids).body();
        assertTrue(comparisonCsv.contains(",WALL_TIME,"), comparisonCsv);
        assertTrue(comparisonCsv.contains(",\"report, \"\"mt\"\" =1+1\","), "names are quoted: " + comparisonCsv);

        String history = alice.get("/api/v1/experiments/export?format=csv&algorithm=matrix.multiply").body();
        assertTrue(history.contains(sequential) && history.contains(parallel), history);
        JsonNode historyJson = alice.get("/api/v1/experiments/export?format=json&status=COMPLETED").json();
        assertEquals("history", historyJson.path("report").stringValue());
        assertFalse(historyJson.path("truncated").asBoolean());

        assertEquals("INVALID_FORMAT", alice.get("/api/v1/experiments/" + sequential + "/report?format=docx").json()
                .path("code").stringValue());
        assertEquals(400, alice.get("/api/v1/experiments/export?format=pdf").status());
        assertEquals(400, alice.get("/api/v1/analysis/report?ids=" + sequential).status());
        assertEquals(404, anotherUser().get("/api/v1/experiments/" + sequential + "/report?format=pdf").status(),
                "other users' experiments stay hidden");
        String bobsHistory = anotherUser().get("/api/v1/experiments/export?format=csv").body();
        assertFalse(bobsHistory.contains(sequential), "the history export only holds what the user may see");
    }

    @Test
    void theFaultLabShowsDetectionAndRecoveryOnAnIsolatedCoordinator() {
        assertEquals(403, alice.get("/api/v1/fault-lab").status(), "administrators only");
        JsonNode status = admin.get("/api/v1/fault-lab").json();
        assertTrue(status.path("enabled").asBoolean());
        assertEquals(8, status.path("scenarios").size());
        int workersBefore = admin.get("/api/v1/workers").json().size();

        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("MISSED_HEARTBEATS", "RECOVERED");
        expected.put("WORKER_DISCONNECT", "RECOVERED");
        expected.put("CORRUPTED_RESULTS", "RECOVERED");
        expected.put("DUPLICATE_RESULTS", "RECOVERED");
        expected.put("KERNEL_FAILURES", "RECOVERED");
        expected.put("HANGING_ATTEMPTS", "RECOVERED");
        expected.put("SLOW_WORKER", "UNAFFECTED");
        expected.put("SLOW_NETWORK", "UNAFFECTED");
        boolean checkedBusy = false;
        for (Map.Entry<String, String> scenario : expected.entrySet()) {
            Response started = admin.post("/api/v1/fault-lab/runs", Map.of("scenario", scenario.getKey(), "seed", 7));
            assertEquals(202, started.status(), started.body());
            String id = started.json().path("id").stringValue();
            assertTrue(started.json().path("simulated").asBoolean());
            if (!checkedBusy) {
                Response busy = admin.post("/api/v1/fault-lab/runs", Map.of("scenario", "SLOW_WORKER"));
                assertEquals("FAULT_LAB_BUSY", busy.json().path("code").stringValue(), "one lab run at a time");
                checkedBusy = true;
            }
            JsonNode run = awaitLab(id);
            assertEquals("COMPLETED", run.path("status").stringValue(), run.toString());
            JsonNode outcome = run.path("outcome");
            assertEquals(scenario.getValue(), outcome.path("verdict").stringValue(), scenario.getKey() + ": " + outcome);
            assertTrue(outcome.path("task").path("resultMatchesReference").asBoolean(), outcome.toString());
            if ("RECOVERED".equals(scenario.getValue())) {
                assertFalse(outcome.path("detection").isNull(), scenario.getKey() + " detected");
                assertTrue(outcome.path("detection").path("workerId").stringValue().endsWith("-faulty"));
                if (!"DUPLICATE_RESULTS".equals(scenario.getKey())) {
                    assertTrue(outcome.path("recovery").path("recoveredPartitions").asInt() > 0, outcome.toString());
                }
            }
            JsonNode events = admin.get("/api/v1/fault-lab/runs/" + id + "/events").json();
            assertTrue(events.size() > 10);
            events.forEach(e -> assertTrue(e.path("simulated").asBoolean(), "every lab event is marked simulated"));
        }

        admin.get("/api/v1/events?limit=500").json().forEach(e ->
                assertFalse(e.path("simulated").asBoolean(), "lab events stay out of the application's events"));
        assertEquals(workersBefore, admin.get("/api/v1/workers").json().size(),
                "lab workers never join the application's coordinator");
        assertEquals("UNKNOWN_SCENARIO", admin.post("/api/v1/fault-lab/runs", Map.of("scenario", "METEOR"))
                .json().path("code").stringValue());
        assertEquals(8, admin.get("/api/v1/fault-lab/runs?limit=50").json().size());
    }

    private JsonNode awaitLab(String id) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(120);
        while (true) {
            JsonNode run = admin.get("/api/v1/fault-lab/runs/" + id).json();
            if (!"RUNNING".equals(run.path("status").stringValue())) {
                return run;
            }
            assertTrue(System.nanoTime() < deadline, "lab run " + id + " did not finish");
            sleep(200);
        }
    }

    @Test
    void templatesKeepAValidatedTaskForTheirOwner() {
        Map<String, Object> task = draft("primes.count", Map.of("upperBound", 50_000), "MULTITHREADED_CPU",
                Map.of("threads", 2, "repetitions", 2));
        Response saved = alice.post("/api/v1/templates", Map.of("name", "primes small", "task", task));
        assertEquals(201, saved.status(), saved.body());
        long id = saved.json().path("id").asLong();
        JsonNode stored = alice.get("/api/v1/templates/" + id).json();
        assertEquals("primes.count", stored.path("task").path("algorithm").stringValue());
        assertEquals(2, stored.path("task").path("execution").path("threads").asInt());
        assertEquals(50_000, stored.path("task").path("parameters").path("upperBound").asInt());

        assertEquals("TEMPLATE_NAME_TAKEN", alice.post("/api/v1/templates", Map.of("name", "primes small", "task",
                task)).json().path("code").stringValue());
        Response invalid = alice.post("/api/v1/templates", Map.of("name", "broken", "task",
                draft("primes.count", Map.of("upperBound", -5), "SEQUENTIAL_CPU")));
        assertEquals(400, invalid.status(), "Core validates a template before it is saved");

        String experiment = create("for a template", draft("matrix.multiply", Map.of("rowsA", 8, "colsA", 8,
                "colsB", 8), "SEQUENTIAL_CPU"));
        await(alice, experiment);
        Response copied = alice.post("/api/v1/templates/from-experiment/" + experiment, Map.of("name", "mm 8"));
        assertEquals(201, copied.status(), copied.body());
        assertEquals("matrix.multiply", copied.json().path("task").path("algorithm").stringValue());

        ApiClient bob = anotherUser();
        assertEquals(404, bob.get("/api/v1/templates/" + id).status(), "templates are personal");
        assertEquals(404, bob.post("/api/v1/templates/from-experiment/" + experiment, Map.of("name", "x")).status());
        assertTrue(bob.get("/api/v1/templates").json().isEmpty());
        assertEquals(2, alice.get("/api/v1/templates").json().size());
        assertEquals(204, alice.delete("/api/v1/templates/" + id).status());
        assertEquals(404, alice.get("/api/v1/templates/" + id).status());
    }

    @Test
    void aBatchRunsItsExperimentsOneAfterAnotherInOrder() {
        Map<String, Object> parameters = Map.of("rowsA", 64, "colsA", 64, "colsB", 64);
        List<Map<String, Object>> items = List.of(
                Map.of("name", "b-seq", "task", draft("matrix.multiply", parameters, "SEQUENTIAL_CPU",
                        Map.of("repetitions", 2))),
                Map.of("name", "b-mt", "task", draft("matrix.multiply", parameters, "MULTITHREADED_CPU",
                        Map.of("threads", 2))),
                Map.of("name", "b-dist", "task", draft("matrix.multiply", parameters, "DISTRIBUTED_CPU")));
        Response created = alice.post("/api/v1/batches", Map.of("name", "three modes", "items", items));
        assertEquals(202, created.status(), created.body());
        String batch = created.json().path("id").stringValue();
        assertEquals(3, created.json().path("experiments").size());

        JsonNode done = awaitBatch(alice, batch);
        assertEquals("COMPLETED", done.path("status").stringValue(), done.toString());
        List<String> names = new ArrayList<>();
        JsonNode previous = null;
        for (JsonNode e : done.path("experiments")) {
            names.add(e.path("name").stringValue());
            assertEquals("COMPLETED", e.path("status").stringValue());
            assertEquals(batch, e.path("batchId").stringValue());
            if (previous != null) {
                assertFalse(java.time.Instant.parse(e.path("startedAt").stringValue())
                        .isBefore(java.time.Instant.parse(previous.path("completedAt").stringValue())),
                        "an experiment starts after the previous one completed");
            }
            previous = e;
        }
        assertEquals(List.of("b-seq", "b-mt", "b-dist"), names, "the given order");
        assertEquals(3, alice.get("/api/v1/experiments?batch=" + batch).json().path("totalItems").asInt());

        int before = alice.get("/api/v1/batches").json().size();
        Response invalid = alice.post("/api/v1/batches", Map.of("name", "bad", "items", List.of(items.get(0),
                Map.of("name", "broken", "task", draft("matrix.multiply", Map.of("rowsA", 0), "SEQUENTIAL_CPU")))));
        assertEquals(400, invalid.status());
        assertTrue(invalid.body().contains("items[1].parameters.rowsA"), invalid.body());
        assertEquals(before, alice.get("/api/v1/batches").json().size(), "nothing is created for an invalid batch");

        Map<String, Object> slow = Map.of("name", "slow", "task", draft("matrix.multiply",
                Map.of("rowsA", 400, "colsA", 400, "colsB", 400), "SEQUENTIAL_CPU", Map.of("repetitions", 3)));
        String cancelled = alice.post("/api/v1/batches", Map.of("name", "to cancel", "items",
                List.of(slow, slow, slow))).json().path("id").stringValue();
        assertEquals(202, alice.post("/api/v1/batches/" + cancelled + "/cancel", null).status());
        JsonNode stopped = awaitBatch(alice, cancelled);
        assertEquals("CANCELLED", stopped.path("status").stringValue(), stopped.toString());
        assertEquals("CANCELLED", stopped.path("experiments").get(2).path("status").stringValue());
        assertEquals(404, anotherUser().get("/api/v1/batches/" + batch).status());
    }

    @Test
    void aRestartDoesNotResumeTheRestOfABatch() {
        Map<String, Object> slow = Map.of("name", "slow", "task", draft("matrix.multiply",
                Map.of("rowsA", 300, "colsA", 300, "colsB", 300), "SEQUENTIAL_CPU", Map.of("repetitions", 2)));
        String batch = alice.post("/api/v1/batches", Map.of("name", "interrupted", "items",
                List.of(slow, slow, slow))).json().path("id").stringValue();
        execution.recoverInterrupted(); // what the application does at startup after a restart
        sleep(1500);
        JsonNode after = alice.get("/api/v1/batches/" + batch).json();
        // The runtime keeps running in this simulation, so the first experiment may also finish before recovery
        // reaches it; what matters is that the queued experiments are not started.
        assertTrue(Set.of("FAILED", "COMPLETED").contains(after.path("experiments").get(0).path("status")
                .stringValue()), after.toString());
        for (int i = 1; i < 3; i++) {
            assertEquals("FAILED", after.path("experiments").get(i).path("status").stringValue(), after.toString());
        }
        for (int i = 1; i < 3; i++) {
            JsonNode detail = alice.get("/api/v1/experiments/" + after.path("experiments").get(i).path("id")
                    .stringValue()).json();
            detail.path("runs").forEach(r -> assertTrue(r.path("submittedAt").isNull(),
                    "queued experiments of the batch were not started: " + detail));
        }
    }

    @Test
    void administratorsChangeTheDefaultSchedulingPolicy() {
        JsonNode forUser = alice.get("/api/v1/settings").json();
        assertTrue(forUser.has("limits") && !forUser.has("server"), "users see limits, not the server configuration");
        JsonNode forAdmin = admin.get("/api/v1/settings").json();
        assertTrue(forAdmin.path("server").has("workerPort"));
        assertFalse(forAdmin.toString().toLowerCase().contains("secret"), "no secret is shown");
        String previous = forAdmin.path("schedulingPolicy").stringValue();

        assertEquals(403, alice.patch("/api/v1/settings", Map.of("schedulingPolicy", "ROUND_ROBIN")).status());
        assertEquals("UNKNOWN_POLICY", admin.patch("/api/v1/settings", Map.of("schedulingPolicy", "FASTEST")).json()
                .path("code").stringValue());
        JsonNode changed = admin.patch("/api/v1/settings", Map.of("schedulingPolicy", "ROUND_ROBIN")).json();
        assertEquals("ROUND_ROBIN", changed.path("schedulingPolicy").stringValue());
        assertEquals("admin", changed.path("schedulingPolicyChangedBy").stringValue());
        assertEquals(PolicyName.ROUND_ROBIN, coordinator.schedulingPolicy(), "the running coordinator uses it");
        admin.patch("/api/v1/settings", Map.of("schedulingPolicy", previous));
    }

    @Test
    void complexityStudiesCompareMeasuredGrowthWithTheDeclaredComplexity() throws IOException {
        // Large enough that the smallest insertion sort takes milliseconds: the shorter a run, the more a busy machine
        // (a shared CI runner, say) distorts its time.
        List<Integer> sizes = List.of(8_000, 16_000, 32_000, 64_000);
        Response created = alice.post("/api/v1/studies", Map.of("name", "Sorting growth", "kind", "COMPLEXITY",
                "algorithms", List.of("sort.merge", "sort.insertion"),
                "sizes", Map.of("sort.merge", sizes, "sort.insertion", sizes), "repetitions", 3));
        assertEquals(202, created.status(), created.body());
        assertEquals(8, created.json().path("points").size());
        JsonNode study = awaitStudy(alice, created.json().path("id").stringValue());
        assertTrue(study.path("complete").asBoolean(), study.toString());
        assertEquals("COMPLETED", study.path("status").stringValue(), study.toString());
        assertEquals("EXECUTION_TIME", study.path("basis").stringValue());
        study.path("points").forEach(p -> {
            assertEquals(3, p.path("completedRuns").asInt(), p.toString());
            assertTrue(p.path("timeMs").asDouble() > 0, p.toString());
        });

        Map<String, JsonNode> growth = new HashMap<>();
        study.path("complexity").path("algorithms").forEach(a -> growth.put(a.path("algorithm").stringValue(), a));
        JsonNode insertion = growth.get("sort.insertion").path("time");
        JsonNode merge = growth.get("sort.merge").path("time");
        assertEquals("QUADRATIC", insertion.path("declared").stringValue());
        assertEquals("N_LOG_N", merge.path("declared").stringValue());
        // Measured times depend on the machine and on what else it is doing: on a busy one the verdict may be that
        // the runs are too noisy to tell. So this test checks what holds on any machine, and StudyMathTest checks the
        // fit and its verdicts on exact data.
        for (JsonNode series : List.of(insertion, merge)) {
            assertTrue(series.path("fits").size() > 3, series.toString());
            assertTrue(series.path("explanation").stringValue().contains(String.format(java.util.Locale.ROOT,
                    "the measured exponent is %.2f", series.path("measuredExponent").asDouble())), series.toString());
            boolean declaredFits = false;
            for (JsonNode fit : series.path("fits")) {
                if (fit.path("complexity").stringValue().equals(series.path("declared").stringValue())) {
                    declaredFits = fit.path("indistinguishable").asBoolean();
                }
            }
            switch (series.path("verdict").stringValue()) {
                case "CONSISTENT" -> assertTrue(declaredFits, "the declared class fits: " + series);
                case "GROWS_FASTER", "GROWS_SLOWER" -> assertFalse(declaredFits, "it does not fit: " + series);
                case "INSUFFICIENT_DATA" -> assertTrue(series.path("explanation").stringValue()
                        .contains("no verdict is given"), series.toString());
                default -> throw new AssertionError("unknown verdict: " + series);
            }
        }
        // From the smallest size to the largest, insertion sort's time grows about ×64 and merge sort's about ×9.
        assertTrue(insertion.path("measuredExponent").asDouble() > 1.2,
                "insertion sort grows faster than n log n (exponent 1.10 over these sizes): " + insertion);
        assertTrue(insertion.path("measuredExponent").asDouble() > merge.path("measuredExponent").asDouble(),
                "insertion sort grows faster than merge sort: " + study);
        assertTrue(growth.get("sort.merge").path("memory").path("measuredExponent").isNumber(),
                "the memory Core's computation allocated is measured: " + growth.get("sort.merge"));

        JsonNode largest = study.path("complexity").path("comparison").get(3);
        assertEquals(64_000, largest.path("size").asInt());
        assertEquals("sort.merge", largest.path("fastest").stringValue(), largest.toString());
        Set<String> titles = new HashSet<>();
        study.path("findings").forEach(f -> titles.add(f.path("title").stringValue()));
        assertTrue(titles.containsAll(Set.of("Insertion sort: time", "Merge sort: time", "Growth ranking",
                "At the largest common size", "What memory means")), titles.toString());

        String id = study.path("id").stringValue();
        try (PDDocument document = Loader.loadPDF(alice.bytes("/api/v1/studies/" + id + "/report?format=pdf"))) {
            String text = new PDFTextStripper().getText(document);
            for (String expected : List.of("Study report: Sorting growth", "Findings", "Growth",
                    "Times at common sizes", "Insertion sort (sort.insertion)", "Fits as well as the best",
                    "Method", "Experiments")) {
                assertTrue(text.contains(expected), expected + " missing from the study report: " + text);
            }
        }
        // The CSV starts with a byte order mark, for spreadsheet programs.
        String csv = alice.get("/api/v1/studies/" + id + "/report?format=csv").body().replace("﻿", "");
        assertEquals(9, csv.strip().split("\n").length, csv);
        assertTrue(csv.startsWith("study_id,study_kind,position,label,algorithm"), csv);
        assertEquals(id, alice.get("/api/v1/studies/" + id + "/report?format=json").json().path("study")
                .path("id").stringValue());
        assertEquals(404, anotherUser().get("/api/v1/studies/" + id + "/report?format=pdf").status());

        assertEquals(404, anotherUser().get("/api/v1/studies/" + study.path("id").stringValue()).status());
        assertTrue(alice.get("/api/v1/studies").body().contains(study.path("id").stringValue()));

        Response unknown = alice.post("/api/v1/studies", Map.of("name", "x", "kind", "COMPLEXITY",
                "algorithms", List.of("no.such"), "repetitions", 1));
        assertEquals(400, unknown.status());
        assertTrue(unknown.body().contains("UNKNOWN_ALGORITHM"), unknown.body());
        Response tooFew = alice.post("/api/v1/studies", Map.of("name", "x", "kind", "COMPLEXITY",
                "algorithms", List.of("sort.merge"), "sizes", Map.of("sort.merge", List.of(10, 20))));
        assertTrue(tooFew.body().contains("INVALID_SIZES"), tooFew.body());
        Response tooBig = alice.post("/api/v1/studies", Map.of("name", "x", "kind", "COMPLEXITY",
                "algorithms", List.of("sort.insertion"), "sizes", Map.of("sort.insertion",
                        List.of(1_000, 2_000, 10_000_000))));
        assertEquals(400, tooBig.status());
        assertTrue(tooBig.body().contains("ABOVE_MAXIMUM") || tooBig.body().contains("parameters.size"),
                "Core's own limits apply to every point: " + tooBig.body());
    }

    @Test
    void scalingStudiesMeasureSpeedupAgainstTheSequentialRun() throws IOException {
        Response threads = alice.post("/api/v1/studies", Map.of("name", "Primes on threads", "kind", "SCALING",
                "task", draft("primes.count", Map.of("upperBound", 3_000_000), "MULTITHREADED_CPU"),
                "levels", List.of(1, 2), "repetitions", 1));
        assertEquals(202, threads.status(), threads.body());
        JsonNode study = awaitStudy(alice, threads.json().path("id").stringValue());
        assertEquals("COMPLETED", study.path("status").stringValue(), study.toString());
        JsonNode scaling = study.path("scaling");
        assertEquals("SEQUENTIAL", scaling.path("baseline").stringValue());
        assertEquals("threads", scaling.path("unit").stringValue());
        JsonNode points = scaling.path("fit").path("points");
        assertEquals(2, points.size(), scaling.toString());
        assertTrue(points.get(1).path("speedup").asDouble() > 0 && points.get(1).path("karpFlatt").isNumber());
        // Measured, so either outcome is possible for a problem this small; the analysis must be consistent.
        if (scaling.path("fit").path("superlinear").asBoolean()) {
            assertTrue(scaling.path("fit").path("serialFraction").isNull()
                    && study.toString().contains("Amdahl's law does not apply"), study.toString());
        } else {
            assertTrue(scaling.path("fit").path("serialFraction").isNumber()
                    && study.toString().contains("Fitting Amdahl's law"), study.toString());
        }
        assertTrue(study.toString().contains("Best speedup"), study.toString());
        try (PDDocument document = Loader.loadPDF(alice.bytes("/api/v1/studies/" + study.path("id").stringValue()
                + "/report?format=pdf"))) {
            String text = new PDFTextStripper().getText(document);
            for (String expected : List.of("Scaling study of primes.count, threads", "Speedup against the number of "
                    + "threads", "Karp-Flatt", "Ideal (speedup = threads)")) {
                assertTrue(text.contains(expected), expected + " missing from the study report: " + text);
            }
        }
        String csv = alice.get("/api/v1/studies/" + study.path("id").stringValue() + "/report?format=csv").body();
        assertTrue(csv.lines().skip(2).allMatch(l -> l.split(",", -1)[17].length() > 0), "speedups: " + csv);

        // Without levels, a distributed study uses 1, 2, ... up to the workers that can run the task.
        Response workers = alice.post("/api/v1/studies", Map.of("name", "Primes on workers", "kind", "SCALING",
                "task", draft("primes.count", Map.of("upperBound", 2_000_000), "DISTRIBUTED_CPU"),
                "includeSequential", false, "repetitions", 1));
        assertEquals(202, workers.status(), workers.body());
        List<Integer> levels = new ArrayList<>();
        workers.json().path("points").forEach(p -> levels.add(p.path("level").asInt()));
        assertEquals(List.of(1, 2), levels, "two workers are connected in these tests");
        JsonNode distributed = awaitStudy(alice, workers.json().path("id").stringValue());
        assertEquals("ONE", distributed.path("scaling").path("baseline").stringValue(), distributed.toString());
        assertTrue(distributed.toString().contains("Workers, not cores"));

        Response sequential = alice.post("/api/v1/studies", Map.of("name", "x", "kind", "SCALING",
                "task", draft("primes.count", Map.of("upperBound", 1000), "SEQUENTIAL_CPU")));
        assertEquals(400, sequential.status());
        assertTrue(sequential.body().contains("NOT_PARALLEL"), sequential.body());
        Response insertion = alice.post("/api/v1/studies", Map.of("name", "x", "kind", "SCALING",
                "task", draft("sort.insertion", Map.of("size", 1000), "MULTITHREADED_CPU")));
        assertEquals(400, insertion.status(), "sort.insertion cannot run on threads: " + insertion.body());
    }

    @Test
    void strategyStudiesCompareEveryAlgorithmInEveryMode() throws IOException {
        Response created = alice.post("/api/v1/studies", Map.of("name", "Strategies", "kind", "STRATEGY",
                "algorithms", List.of("matrix.multiply", "numeric.monte-carlo", "sort.insertion"),
                "parameters", Map.of("matrix.multiply", Map.of("rowsA", 128, "colsA", 128, "colsB", 128),
                        "numeric.monte-carlo", Map.of("samples", 2_000_000), "sort.insertion", Map.of("size", 2000)),
                "repetitions", 1));
        assertEquals(202, created.status(), created.body());
        boolean gpu = false;
        for (JsonNode mode : alice.get("/api/v1/algorithms/matrix.multiply").json().path("modes")) {
            gpu |= "GPU".equals(mode.path("mode").stringValue()) && mode.path("executable").asBoolean();
        }
        List<String> planned = new ArrayList<>();
        created.json().path("points").forEach(p -> planned.add(p.path("algorithm").stringValue() + " "
                + p.path("mode").stringValue()));
        // Distributed points need a connected worker at planning time; without one they are skipped, with the reason.
        String plannedSkips = created.json().path("strategy").path("skipped").toString();
        boolean workersUp = !plannedSkips.contains("distributed workers: no connected worker");
        List<String> expected = new ArrayList<>();
        for (String algorithm : List.of("matrix.multiply", "numeric.monte-carlo")) {
            expected.addAll(List.of(algorithm + " SEQUENTIAL_CPU", algorithm + " MULTITHREADED_CPU"));
            if (workersUp) {
                expected.add(algorithm + " DISTRIBUTED_CPU");
            }
            if (gpu) {
                expected.add(algorithm + " GPU");
            }
        }
        expected.add("sort.insertion SEQUENTIAL_CPU");
        assertEquals(expected, planned, "every algorithm in every mode it can run here, sequential first");

        JsonNode study = awaitStudy(alice, created.json().path("id").stringValue());
        assertEquals("COMPLETED", study.path("status").stringValue(), study.toString());
        JsonNode strategy = study.path("strategy");
        assertEquals(List.of("SEQUENTIAL_CPU", "MULTITHREADED_CPU", "DISTRIBUTED_CPU", "GPU"),
                StreamSupport.stream(strategy.path("modes").spliterator(), false).map(JsonNode::stringValue).toList());
        JsonNode matrix = strategy.path("algorithms").get(0);
        assertEquals("matrix.multiply", matrix.path("algorithm").stringValue());
        assertTrue(matrix.path("sequentialMs").asDouble() > 0, matrix.toString());
        assertEquals(2 + (workersUp ? 1 : 0) + (gpu ? 1 : 0), matrix.path("modes").size(), matrix.toString());
        matrix.path("modes").forEach(m -> assertTrue(m.path("speedup").asDouble() > 0, m.toString()));
        assertEquals(1.0, matrix.path("modes").get(0).path("speedup").asDouble(), 1e-9);
        assertTrue(matrix.path("modes").get(1).path("efficiency").isNumber(), "threads report efficiency");
        assertTrue(matrix.path("fastest").isString(), matrix.toString());
        // Only modes that ran for at least one algorithm are ranked; GPU without a GPU and workers without workers
        // stay in "modes" (asked for) and "skipped" (why not), not in the ranking.
        assertEquals(2 + (workersUp ? 1 : 0) + (gpu ? 1 : 0), strategy.path("ranking").size(),
                "every mode that ran is ranked: " + strategy);
        strategy.path("ranking").forEach(r -> assertTrue(r.path("measured").asInt() > 0, r.toString()));
        String skipped = strategy.path("skipped").toString();
        assertTrue(skipped.contains("Insertion sort, parallel CPU: Core does not implement"), skipped);
        assertEquals(!gpu, skipped.contains("Matrix multiplication (cache-blocked), GPU:"), skipped);
        assertTrue(study.toString().contains("\"title\":\"Overall\""), study.toString());

        String id = study.path("id").stringValue();
        try (PDDocument document = Loader.loadPDF(alice.bytes("/api/v1/studies/" + id + "/report?format=pdf"))) {
            String text = new PDFTextStripper().getText(document);
            for (String part : List.of("Strategy comparison of matrix.multiply", "Execution modes compared",
                    "Mean speedup over sequential", "Not run here")) {
                assertTrue(text.contains(part), part + " missing from the study report: " + text);
            }
        }
        String csv = alice.get("/api/v1/studies/" + id + "/report?format=csv").body();
        assertTrue(csv.lines().findFirst().orElseThrow().endsWith("gpu_transfer_share"), csv);

        Response none = alice.post("/api/v1/studies", Map.of("name", "x", "kind", "STRATEGY"));
        assertEquals(400, none.status());
        Response hybrid = alice.post("/api/v1/studies", Map.of("name", "x", "kind", "STRATEGY",
                "algorithms", List.of("matrix.multiply"), "modes", List.of("HYBRID")));
        assertTrue(hybrid.status() == 400 && hybrid.body().contains("UNKNOWN_MODE"), hybrid.body());
        Response nothing = alice.post("/api/v1/studies", Map.of("name", "x", "kind", "STRATEGY",
                "algorithms", List.of("sort.insertion"), "modes", List.of("MULTITHREADED_CPU")));
        assertTrue(nothing.status() == 400 && nothing.body().contains("NOTHING_TO_COMPARE"), nothing.body());
        Response invalid = alice.post("/api/v1/studies", Map.of("name", "x", "kind", "STRATEGY",
                "algorithms", List.of("matrix.multiply"), "parameters", Map.of("matrix.multiply",
                        Map.of("rowsA", -1))));
        assertTrue(invalid.status() == 400 && invalid.body().contains("parameters.matrix.multiply.rowsA"),
                invalid.body());
    }

    @Test
    void usersRunAndCompareTheirOwnProgramsOnceEnabled() {
        String source = """
                public class Squares {
                    public static void main(String[] args) {
                        long n = Long.parseLong(args[0]), sum = 0;
                        for (long i = 1; i <= n; i++) sum += i * i;
                        System.out.println("sum=" + sum);
                    }
                }
                """;
        Response off = alice.post("/api/v1/programs/run", Map.of("source", source, "arguments", "10"));
        assertEquals(403, off.status(), "off until an administrator enables it");
        assertEquals(200, admin.patch("/api/v1/settings", Map.of("userProgramsEnabled", true)).status());
        try {
            Response forbidden = alice.post("/api/v1/programs/check", Map.of("source",
                    "public class E { public static void main(String[] a) throws Exception { "
                            + "new java.net.Socket(\"example.org\", 80); } }"));
            assertFalse(forbidden.json().path("ok").asBoolean());
            assertTrue(forbidden.body().contains("java.net.Socket"), forbidden.body());

            Response run = alice.post("/api/v1/programs/run", Map.of("source", source, "arguments", "1000"));
            assertTrue(run.json().path("ok").asBoolean(), run.body());
            assertEquals("sum=333833500", run.json().path("stdout").stringValue().strip());

            Response saved = alice.post("/api/v1/programs", Map.of("name", "Squares", "source", source,
                    "arguments", "200000\n300000"));
            assertEquals(201, saved.status(), saved.body());
            assertEquals("MAIN", saved.json().path("kind").stringValue());
            long id = saved.json().path("id").asLong();
            assertEquals(404, anotherUser().get("/api/v1/programs/" + id).status(), "programs are private");
            Response compared = alice.post("/api/v1/programs/" + id + "/compare", Map.of("modes",
                    List.of("SEQUENTIAL_CPU", "MULTITHREADED_CPU"), "gcVariants", false, "repetitions", 1));
            assertEquals(202, compared.status(), compared.body());
            JsonNode study = awaitStudy(alice, compared.json().path("id").stringValue());
            assertEquals("COMPLETED", study.path("status").stringValue(), study.toString());
            JsonNode program = study.path("program");
            assertTrue(program.path("resultsIdentical").asBoolean(), program.toString());
            assertEquals(2, program.path("rows").size());
            program.path("rows").forEach(r -> assertTrue(r.path("programMs").asDouble() >= 0, r.toString()));
            assertEquals(1.0, program.path("rows").get(0).path("speedup").asDouble(), 1e-9, "serial is the baseline");
            assertTrue(study.toString().contains("CUDA"), "explains why GPU does not apply");
            assertFalse(alice.get("/api/v1/algorithms").body().contains("program.main"), "not a catalog task");
        } finally {
            admin.patch("/api/v1/settings", Map.of("userProgramsEnabled", false));
        }
    }

    private static JsonNode awaitStudy(ApiClient client, String id) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(180);
        while (true) {
            JsonNode study = client.get("/api/v1/studies/" + id).json();
            if (study.path("complete").asBoolean()) {
                return study;
            }
            assertTrue(System.nanoTime() < deadline, "study " + id + " did not finish: " + study);
            sleep(200);
        }
    }

    private static JsonNode awaitBatch(ApiClient client, String id) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(120);
        while (true) {
            JsonNode batch = client.get("/api/v1/batches/" + id).json();
            if (!Set.of("QUEUED", "RUNNING").contains(batch.path("status").stringValue())) {
                return batch;
            }
            assertTrue(System.nanoTime() < deadline, "batch " + id + " did not finish: " + batch);
            sleep(100);
        }
    }

    @Test
    void uploadedMatricesAreUsedAndTheResultIsExact() {
        String a = alice.upload("/api/v1/inputs?algorithm=matrix.add&parameter=matrixA", "a.csv", "text/csv",
                "c0,c1,c2\n1,2,3\n4,5,6\n").json().path("id").stringValue();
        JsonNode b = alice.upload("/api/v1/inputs?algorithm=matrix.add&parameter=matrixB", "b.csv", "text/csv",
                "10 20 30\n40 50 60\n").json();
        assertEquals(2, b.path("rows").asInt());
        assertEquals(3, b.path("columns").asInt());
        Map<String, Object> task = new LinkedHashMap<>(draft("matrix.add", Map.of("rows", 2, "cols", 3),
                "SEQUENTIAL_CPU"));
        task.put("inputs", Map.of("matrixA", a, "matrixB", b.path("id").stringValue()));
        String id = create("upload", task);
        JsonNode detail = await(alice, id);
        assertEquals("COMPLETED", detail.path("summary").path("status").stringValue(), detail.toString());
        assertEquals("UPLOAD", detail.path("inputSource").stringValue());
        String csv = alice.get("/api/v1/experiments/" + id + "/runs/1/result/download").body();
        assertEquals("c0,c1,c2\n11.0,22.0,33.0\n44.0,55.0,66.0\n", csv);

        Response ragged = alice.upload("/api/v1/inputs?algorithm=matrix.add&parameter=matrixA", "r.csv", "text/csv",
                "1,2\n3\n");
        assertEquals(400, ragged.status());
        assertEquals("RAGGED_ROWS", ragged.json().path("code").stringValue());
        assertEquals(400, alice.upload("/api/v1/inputs?algorithm=matrix.add&parameter=matrixA", "x.exe",
                "application/x-msdownload", "MZ").status());
        assertEquals(200, admin.get("/api/v1/inputs/" + a).status(), "administrators may read uploads");
        assertEquals(404, anotherUser().get("/api/v1/inputs/" + a).status(), "other users may not");
    }

    @Test
    void uploadedPicturesAreFilteredAndStoredAsPng() throws IOException {
        int width = 23;
        int height = 17;
        BufferedImage picture = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                picture.setRGB(x, y, 0x80000000 | (x * 11) << 16 | (y * 15) << 8 | (x + y) * 3);
            }
        }
        JsonNode upload = alice.upload("/api/v1/inputs?algorithm=image.filter&parameter=pixels", "photo.png",
                "image/png", png(picture)).json();
        assertEquals("PNG", upload.path("imageFormat").stringValue(), upload.toString());
        assertEquals(height, upload.path("rows").asInt());
        assertEquals(width, upload.path("columns").asInt());

        Map<String, Object> task = new LinkedHashMap<>(draft("image.filter", Map.of("filter", "INVERT"),
                "MULTITHREADED_CPU", Map.of("threads", 3, "targetPartitions", 5)));
        task.put("inputs", Map.of("pixels", upload.path("id").stringValue()));
        String id = create("picture", task);
        JsonNode detail = await(alice, id);
        assertEquals("COMPLETED", detail.path("summary").path("status").stringValue(), detail.toString());
        JsonNode preview = alice.get("/api/v1/experiments/" + id + "/runs/1/result/preview").json();
        assertEquals("PNG", preview.path("format").stringValue(), preview.toString());
        assertEquals(width, preview.path("totalColumns").asInt());
        assertEquals(height, preview.path("totalRows").asInt());

        Response inline = alice.get("/api/v1/experiments/" + id + "/runs/1/result/download?inline=true");
        assertEquals("image/png", inline.contentType());
        assertTrue(inline.disposition().startsWith("inline"), inline.disposition());
        BufferedImage result = ImageIO.read(new ByteArrayInputStream(alice.bytes("/api/v1/experiments/" + id
                + "/runs/1/result/download")));
        assertEquals(width, result.getWidth());
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                assertEquals(~picture.getRGB(x, y) & 0xFFFFFF, result.getRGB(x, y) & 0xFFFFFF, x + "," + y);
            }
        }

        Response huge = alice.upload("/api/v1/inputs?algorithm=image.filter&parameter=pixels", "huge.png",
                "image/png", png(new BufferedImage(4096, 2048, BufferedImage.TYPE_INT_RGB)));
        assertEquals("IMAGE_TOO_LARGE", huge.json().path("code").stringValue(), huge.body());
        Response fake = alice.upload("/api/v1/inputs?algorithm=image.filter&parameter=pixels", "fake.png",
                "image/png", "1,2,3");
        assertEquals("NOT_AN_IMAGE", fake.json().path("code").stringValue(), fake.body());
        Response elsewhere = alice.upload("/api/v1/inputs?algorithm=sort.merge&parameter=values", "photo.png",
                "image/png", png(picture));
        assertEquals("NOT_AN_IMAGE_INPUT", elsewhere.json().path("code").stringValue(), elsewhere.body());

        String rendered = create("mandelbrot", draft("image.mandelbrot", Map.of("width", 64, "height", 48),
                "DISTRIBUTED_CPU", Map.of("maxWorkers", 2)));
        assertEquals("COMPLETED", await(alice, rendered).path("summary").path("status").stringValue());
        BufferedImage fractal = ImageIO.read(new ByteArrayInputStream(alice.bytes("/api/v1/experiments/" + rendered
                + "/runs/1/result/download")));
        assertEquals(48, fractal.getHeight(), "results computed on workers are stored as pictures too");
    }

    private static byte[] png(BufferedImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    @Test
    void polynomialsAreParsedNeverEvaluated() {
        JsonNode parsed = alice.post("/api/v1/expressions/polynomial", Map.of("expression", "3x^2 - 2x + 1")).json();
        assertEquals("[1.0,-2.0,3.0]", parsed.path("coefficients").toString());
        assertEquals("3x^2 - 2x + 1", parsed.path("normalized").stringValue());
        Response rejected = alice.post("/api/v1/expressions/polynomial", Map.of("expression",
                "Runtime.getRuntime().exec('ls')"));
        assertEquals(400, rejected.status());
    }

    @Test
    void usersSeeOnlyTheirOwnExperiments() {
        String id = create("private", draft("primes.count", Map.of("upperBound", 100_000), "SEQUENTIAL_CPU"));
        await(alice, id);
        ApiClient bob = anotherUser();
        assertEquals(404, bob.get("/api/v1/experiments/" + id).status());
        assertEquals(404, bob.post("/api/v1/experiments/" + id + "/cancel", null).status());
        assertEquals(0, bob.get("/api/v1/experiments").json().path("totalItems").asInt());
        assertEquals(200, admin.get("/api/v1/experiments/" + id).status(), "administrators see every experiment");
        JsonNode page = alice.get("/api/v1/experiments?search=private&size=5").json();
        assertTrue(page.path("totalItems").asInt() >= 1);
    }

    @Test
    void workersAreListedAndAdministered() {
        JsonNode list = alice.get("/api/v1/workers").json();
        Map<String, JsonNode> byId = new LinkedHashMap<>();
        list.forEach(w -> byId.put(w.path("workerId").stringValue(), w));
        assertTrue(byId.keySet().containsAll(Set.of("w1", "w2")), byId.keySet().toString());
        JsonNode w1 = byId.get("w1");
        assertTrue(w1.path("connected").asBoolean());
        assertTrue(w1.path("cpuCores").asInt() > 0);
        assertEquals(2, w1.path("slots").asInt());
        assertFalse(w1.path("algorithms").isEmpty());
        assertFalse(w1.path("gpuAvailable").asBoolean(), "no GPU is reported, so none is shown");

        assertEquals(403, alice.post("/api/v1/workers/w2/deactivate", Map.of("reason", "test")).status());
        JsonNode deactivated = admin.post("/api/v1/workers/w2/deactivate", Map.of("reason", "maintenance")).json();
        assertEquals("DEACTIVATED", deactivated.path("status").stringValue());
        String id = create("only-w1", draft("primes.count", Map.of("upperBound", 2_000_000), "DISTRIBUTED_CPU",
                Map.of("targetPartitions", 6)));
        await(alice, id);
        Set<String> used = new HashSet<>();
        alice.get("/api/v1/experiments/" + id + "/live").json().path("partitions")
                .forEach(p -> p.path("attempts").forEach(at -> used.add(at.path("workerId").stringValue())));
        assertEquals(Set.of("w1"), used, "a deactivated worker receives no work");
        assertEquals("ACTIVE", admin.post("/api/v1/workers/w2/activate", null).json().path("status").stringValue());

        JsonNode test = alice.post("/api/v1/workers/w1/test", null).json();
        assertEquals("OK", test.path("verdict").stringValue(), test.toString());
        assertTrue(test.path("coordinatorListening").asBoolean());

        Response registered = admin.post("/api/v1/workers/register", Map.of("workerId", "lab-pc-99", "notes",
                "room 2"));
        assertEquals(201, registered.status(), registered.body());
        assertTrue(registered.json().path("commandLine").stringValue().contains("--id lab-pc-99"));
        assertFalse(registered.body().contains(SECRET), "the secret is never returned");
        assertEquals("NEVER_CONNECTED", alice.get("/api/v1/workers/lab-pc-99").json().path("status").stringValue());
        assertEquals("NEVER_CONNECTED", alice.post("/api/v1/workers/lab-pc-99/test", null).json().path("verdict")
                .stringValue());
        assertEquals(204, admin.delete("/api/v1/workers/lab-pc-99").status());
        assertEquals(404, alice.get("/api/v1/workers/lab-pc-99").status());
    }

    @Test
    void aRunningExperimentCanBeCancelled() {
        String id = create("cancel", draft("primes.count", Map.of("upperBound", 40_000_000_000L),
                "DISTRIBUTED_CPU", Map.of("targetPartitions", 400)));
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!"RUNNING".equals(alice.get("/api/v1/experiments/" + id).json().path("summary").path("status")
                .stringValue()) && System.nanoTime() < deadline) {
            sleep(50);
        }
        assertEquals(202, alice.post("/api/v1/experiments/" + id + "/cancel", null).status());
        JsonNode detail = await(alice, id);
        assertEquals("CANCELLED", detail.path("summary").path("status").stringValue(), detail.toString());
        assertEquals(409, alice.post("/api/v1/experiments/" + id + "/cancel", null).status());
    }

    @Test
    void liveEventsArriveOverServerSentEvents() throws Exception {
        try (InputStream stream = alice.stream("/api/v1/events/stream")) {
            CompletableFuture<List<String>> received = CompletableFuture.supplyAsync(() -> read(stream,
                    "event:EXPERIMENT_FINISHED"));
            String id = create("sse", draft("primes.count", Map.of("upperBound", 1_000_000), "MULTITHREADED_CPU",
                    Map.of("threads", 2)));
            List<String> lines = received.get(30, TimeUnit.SECONDS);
            assertTrue(lines.stream().anyMatch(l -> l.equals("event:RUN_SUBMITTED")), lines.toString());
            assertTrue(lines.stream().anyMatch(l -> l.startsWith("data:") && l.contains(id)), lines.toString());
            assertTrue(lines.stream().anyMatch(l -> l.startsWith("id:")), "stored events carry ids for resumption");
        }
    }

    private ApiClient anotherUser() {
        ApiClient bob = new ApiClient(port);
        Response created = admin.post("/api/v1/users", Map.of("username", "bob", "password", "bob-password-for-tests",
                "role", "USER"));
        assertTrue(created.status() == 201 || created.status() == 409, created.body());
        assertEquals(200, bob.login("bob", "bob-password-for-tests").status());
        return bob;
    }

    private String create(String name, Map<String, Object> task) {
        Response response = alice.post("/api/v1/experiments", Map.of("name", name, "task", task));
        assertEquals(202, response.status(), response.body());
        return response.json().path("summary").path("id").stringValue();
    }

    private static JsonNode await(ApiClient client, String id) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(90);
        while (true) {
            JsonNode detail = client.get("/api/v1/experiments/" + id).json();
            String status = detail.path("summary").path("status").stringValue();
            if (Set.of("COMPLETED", "FAILED", "CANCELLED").contains(status)) {
                return detail;
            }
            assertTrue(System.nanoTime() < deadline, "experiment " + id + " did not finish: " + detail);
            sleep(100);
        }
    }

    private static Set<String> metricNames(JsonNode detail) {
        Set<String> names = new HashSet<>();
        detail.path("metrics").forEach(m -> names.add(m.path("name").stringValue()));
        return names;
    }

    private static JsonNode stat(JsonNode detail, String name) {
        for (JsonNode m : detail.path("metrics")) {
            if (name.equals(m.path("name").stringValue())) {
                return m;
            }
        }
        throw new AssertionError("no metric " + name);
    }

    static Map<String, Object> draft(String algorithm, Map<String, Object> parameters, String mode) {
        return draft(algorithm, parameters, mode, Map.of());
    }

    static Map<String, Object> draft(String algorithm, Map<String, Object> parameters, String mode,
            Map<String, Object> settings) {
        Map<String, Object> execution = new LinkedHashMap<>(settings);
        execution.put("mode", mode);
        Map<String, Object> task = new LinkedHashMap<>();
        task.put("algorithm", algorithm);
        task.put("parameters", parameters);
        task.put("execution", execution);
        return task;
    }

    private static List<String> read(InputStream stream, String until) {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
                if (line.equals(until)) {
                    return lines;
                }
            }
        } catch (IOException e) {
            lines.add("closed: " + e.getMessage());
        }
        return lines;
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
