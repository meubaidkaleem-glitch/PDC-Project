# Testing

What is tested, how to run it, and what is not covered yet. Section 2 of
[implementation-plan.md](implementation-plan.md) records which phases are done.

## 1. Suites

| Suite | Where | Needs | Command |
| --- | --- | --- | --- |
| Backend unit tests | `backend/src/test/java/.../task`, `.../analysis`, `.../report` and others without a tag | JDK 25 | `./mvnw -pl backend test` |
| Persistence tests | `PersistenceTest` | Docker (MySQL 8.4 in Testcontainers) | part of `./mvnw -pl backend verify` |
| Backend integration tests | `ApplicationOnMysqlTest` and `ApplicationStandaloneTest` (both run the tests of `ApplicationIntegrationTest`, `@Tag("integration")`) | Docker for the MySQL variant | part of `./mvnw -pl backend verify` |
| Frontend unit tests | `frontend/src/**/*.test.ts(x)` | Node.js 22 | `cd frontend && npm test` |
| Component suites | Core and Distributed, at the pinned commits | JDK 25 | `./mvnw -pl components/core,components/distributed/distributed,gpu/cuda,plugins/collatz,program/lab install` |
| End-to-end tests | `frontend/e2e/*.spec.ts` (Playwright) | JDK 25, Node.js 22, Docker (or an empty MySQL database) | `scripts/build.sh && scripts/e2e.sh` |
| Standalone package tests | `scripts/standalone-smoke.sh` (Linux), `scripts/standalone-smoke.ps1` (Windows) | A package from `scripts/package-standalone.sh`; curl and python3, or PowerShell 7 | section 6 |

Tests tagged `e2e` are excluded from the default backend run (`test.excludedGroups` in `backend/pom.xml`); the
end-to-end tests are the Playwright suite of section 4.

Before the backend suites, install the components once: `./mvnw -B -ntp install -pl
components/core,components/distributed/distributed -DskipTests` (or run `scripts/build.sh`).

## 2. Backend integration tests

`ApplicationIntegrationTest` starts the whole application on a random port, with the embedded coordinator on a
loopback port and **two Distributed `WorkerNode`s in the same JVM** that connect to it over TCP. Its tests run twice:
`ApplicationOnMysqlTest` against MySQL 8.4 (Testcontainers) and `ApplicationStandaloneTest` with the standalone
profile against the embedded H2 database and its migrations ([standalone.md](standalone.md)); the latter also checks
that the console notice shows the initial password only while it is the administrator's password. It drives the application only through HTTP, as the browser does: form login, CSRF token, JSON
API, multipart upload, Server-Sent Events. It covers:

- anonymous access (401 problem), missing CSRF token (403 problem), public version information;
- the OpenAPI document;
- the catalog (categories without Core algorithms are reported as unavailable);
- Core's validation errors, with the field path the form uses (`parameters.rowsA`);
- the advisor (every mode explained, the cluster's resources);
- matrix multiplication in sequential, multithreaded and distributed mode: all three produce the same result
  digest; preview, download, events and the live view;
- uploaded matrices added exactly;
- comparison of one workload in three modes: Core's execution time as the default basis, speedup and efficiency
  values checked against the stored medians, wall-time basis, breakdown, identical results, a different size
  refused as not comparable, workload groups, request validation and hiding other users' experiments;
- reports: an experiment report as PDF (read back with PDFBox's text extraction), CSV (one row per run, metric
  columns) and JSON; a comparison report as PDF and CSV (quoting of names); the history export as CSV and JSON;
  unknown formats, a single experiment, and other users' experiments refused;
- the fault lab: all eight scenarios through the API (six recover with detection by the faulty worker and recovered
  partitions, two unaffected, every result equal to the fault-free reference), one run at a time, events marked
  simulated and absent from the application's events, lab workers absent from the application's workers,
  administrators only;
- templates: validated before saving, unique names, from an experiment, personal; batches: three modes run one after
  another in the given order (each starts after the previous completed), filterable in the history, an invalid
  item rejects the whole batch with `items[i]` violations and creates nothing, cancellation, personal;
- pictures: a 23 × 17 PNG uploaded for the image filter and inverted on three threads (every pixel checked in the
  stored PNG, its preview and its inline download), a picture too large for Core refused from its header before it
  is decoded, a text file named `.png` refused, a picture for a parameter that takes numbers refused, and a
  distributed Mandelbrot rendering stored as a PNG;
- studies: a complexity study of merge sort and insertion sort at n = 8,000 to 64,000 (each verdict agrees with the
  fits it was drawn from and its explanation quotes the measured exponent; insertion sort's exponent is above 1.2,
  faster than n log n, and above merge sort's: checks that hold on a busy machine too, where the runs may be too
  noisy for a verdict; the head-to-head at the largest size, the findings, the PDF, CSV and JSON reports,
  invalid algorithms and sizes, other users' studies hidden); a scaling study of prime counting on threads against
  the sequential run (speedup, Karp–Flatt, Amdahl's law or the superlinear finding, whichever the measurements show)
  and one on workers with the default levels against one worker; parallel modes required, sequential-only
  algorithms refused;
- the polynomial parser endpoint;
- visibility between users (another user's experiment is 404);
- worker administration (deactivate, activate, remove; forbidden for users);
- cancellation;
- the SSE stream (named events with ids for resumption).

The worker processes of a real deployment are separate JVMs; the end-to-end tests (section 4) start them as
processes.

## 3. Frontend tests

Vitest with Testing Library in jsdom. The tests render the real application (routes, session check, shell) and
replace the network with a fake backend (`src/test/server.ts`) that answers with **responses recorded from a
running backend** (`src/test/fixtures`, see its README). `EventSource` is replaced by a fake that a test can
open and push events through. Covered:

- sign-in (wrong and right password, CSRF header, form fields), session expiry, administrator-only navigation,
  settings (password change, limits for users, default policy and user management for administrators);
- overview: figures from the API, stream state, reload on a finished experiment, error with retry;
- new task: categories Core implements, beginner form fields, analysis request body, advice display, submission
  with the chosen mode, Core's violations next to their field, syntax errors blocking analysis, GPU and hybrid
  listed as unavailable;
- advisor panel: unreliable advice is not presented as a recommendation, reliable advice with basis and estimate,
  override selection, unavailable modes disabled;
- experiment: runs, results with download links, metrics with units, configuration with Core defaults marked,
  live events from the stream, reload when a run finishes, cancellation, not-found;
- history: filters and sorting sent to the API, comparison selection, empty state;
- reports: download links for the preselected or chosen experiment, comparisons of workload groups, the history
  export with its filters;
- batches: building a benchmark batch (modes, thread counts, repetitions) from an experiment, no mode chosen, the
  batch page in order with comparison and report links, cancellation; templates: starting from one and saving the
  current task; the batch builder's settings per mode;
- fault lab: the simulated notice, running a scenario, detection, recovery and per-worker attempts of a recorded run,
  disabled lab, seed in advanced mode;
- performance analysis: workload groups, comparing a group, speedups, efficiencies and findings shown as computed,
  new requests for another basis or baseline, no speedups when not comparable, a single selection;
- workers: reported capabilities, deactivation with a reason (administrator);
- assignment timeline lanes; formatting of durations, sizes and metrics.

The fixtures are never part of the build: production code imports nothing under `src/test`.

## 4. End-to-end tests

`scripts/e2e.sh` runs Playwright (`@playwright/test` 1.63.0, Chromium) against the real platform: the packaged
backend jar serving the built interface, **two independent worker processes** started from the Distributed jar
(`java -jar ...-all.jar worker`), and MySQL 8.4 (a throwaway Docker container with a generated password, unless
`DISTRICOMPUTE_DB_URL` names an empty database). The harness (`frontend/e2e/stack.ts`) keeps the process ids so
that tests can kill a worker or crash and restart the backend. Tests run one at a time.

| Test | What it shows |
|---|---|
| `01-journey` | Sign-in; both worker processes on the Workers page; a 256 × 256 matrix multiplication created in the form, analysed, run in distributed mode; the live monitor's timeline over 2 workers; the verified result downloaded as CSV (257 lines); the experiment report downloaded as PDF; the history row |
| `02-batch` | A benchmark batch built in the interface from a completed experiment (sequential, 2 threads, distributed, 2 repetitions each), run to completion; the comparison's findings; the comparison report as PDF |
| `03-faults` (1) | A third worker process is killed with SIGKILL while it runs partitions of a 1500 × 1500 distributed multiplication: the experiment completes, its result is verified, at least one partition was retried, the event log shows it and the worker shows as lost |
| `03-faults` (2) | The backend is killed with SIGKILL during a run and started again: the experiment is marked failed because of the restart, both worker processes reconnect, and a new distributed experiment completes |
| `04-studies` (1) | A complexity study of merge sort and insertion sort created in the form at n = 8,000 to 64,000 with 3 measured runs: insertion sort's measured time exponent is above 1.2 and above merge sort's; the verdict table, the log-log chart, the head-to-head and the growth ranking are shown; the study report downloads as PDF |
| `04-studies` (2) | A completed experiment turned into a scaling study with its **Scaling study** link (form prefilled with its name and parameters), on 1 and 2 threads; the speedup chart and the best speedup are shown |
| `04-studies` (3) | A 48 × 32 PNG picture uploaded for the image filter (width and height filled in from it), inverted on threads; the result is shown as a 48 × 32 picture and served as `image/png` |

All four passed locally (43 s) on the first run. Backend and worker logs stay in the directory the script prints.

## 5. Manual checks in a browser

The pages were also exercised in Chromium against the packaged jar, MySQL and two worker processes while they were
built (screens of every page, dark theme, a 390-pixel-wide viewport, PDF reports rendered to images). These checks
found the defects fixed in the commits that mention them; they are not automated beyond section 4. The screenshots
in [screenshots/](screenshots/) were taken in Chromium from the packaged jar in the standalone mode, after running a
benchmark batch, three experiments and a fault lab run through the API.

## 6. Standalone packages

`scripts/standalone-smoke.sh <linux package>` and `scripts/standalone-smoke.ps1 -Archive <windows package>` test a
package the way a user starts it: unpacked into a folder whose name contains a space, the launcher started with a
data folder whose name contains a space, then

1. the ready notice and the generated initial password appear on the console;
2. (Windows) the application listens only on 127.0.0.1;
3. sign-in with that password, CSRF token included;
4. both local workers are active;
5. a distributed matrix multiplication completes with a verified result;
6. starting the launcher again only reports the running instance;
7. after a stop (on Windows a forced one) and a restart, the experiment is still there;
8. the console has no error and no exception.

The Linux script runs the launcher in an `ubuntu:24.04` container, which has neither Java nor curl, when
`STANDALONE_SMOKE_IMAGE` names it; the Windows script removes every `PATH` entry with a `java.exe` and every
`JAVA_HOME*` variable first. While these tests were written, the console output revealed two defects, fixed before
the first package was published: worker events rejected during shutdown, and H2 closing the database before the
application had stopped (an exception at every stop, caught by step 8).

## 7. CI

`.github/workflows/application-ci.yml`:

1. `frontend`: `npm ci`, typecheck, tests, build; the built files are passed on.
2. `build-and-test`: verifies the submodule pins, builds Core and Distributed with their own quality gates, then
   `./mvnw verify -pl backend -Pwith-frontend` (unit, persistence and integration tests; Docker is available on
   the runner) and checks that the jar contains the interface.
3. `e2e`: builds the jars and runs `scripts/e2e.sh` (MySQL in Docker, two worker processes, Chromium); on failure
   it keeps the Playwright report and the backend and worker logs.
4. `component-tests`: the Core and Distributed suites at the pinned commits.

`.github/workflows/standalone.yml` ([standalone.md](standalone.md) §7): builds both packages, runs the Linux package
test in an Ubuntu container without Java and the Windows package test on a `windows-2025` runner, keeps the
packages as artifacts, and for a `v*` tag publishes them as a GitHub release only after both tests passed.
