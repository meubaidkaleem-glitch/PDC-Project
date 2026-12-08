# Changelog

> **Commit hashes.** The hashes cited here are those of the commits CI ran on. On 2026-12-05 every commit was
> rewritten to add co-author lines, which changed every hash but no file; [commit-map.md](docs/commit-map.md) gives
> the current hash of each.

## Unreleased

### Changed
- Overview: repeated activity events take one line with a count, each line links to its experiment by name, and
  long ids are shortened.
- Overview and every table fit a phone screen: smaller cell padding on phones, and the recent experiments table
  shows short mode names with the status under the name.
- Cluster topology: a panel beside the drawing shows each worker's slots in use, cores, memory, CPU load, last
  heartbeat and five most recent attempts.

- Java 25 LTS everywhere at run time and in CI: the standalone packages bundle Eclipse Temurin 25.0.5.1+2 (pinned,
  SHA-256 checked), the Docker images use `eclipse-temurin:25-jre` (pinned by digest), and every CI job builds on
  JDK 25. The GPU backend needs Java 22 or newer, so on Java 21 GPU mode could never be available.

### Fixed
- Strategy studies rank only the modes that ran: a mode that was asked for but ran for no algorithm (GPU on a
  machine without one, workers when none are connected) is listed as skipped with its reason, not ranked.
- The complexity-study tests (backend and end-to-end) no longer fail on a busy machine; they check what holds on any
  machine.

## 0.2.0 — image processing and studies (released 2026-12-07)

Release [v0.2.0](https://github.com/meubaidkaleem-glitch/PDC-Project/releases/tag/v0.2.0), built from `f111be4` and published by workflow run
[47759344463](https://github.com/meubaidkaleem-glitch/PDC-Project/actions/runs/47759344463) after its Linux and Windows package tests passed.

### Added

- **Image processing** (category "Image and signal processing", available now that Core implements it): Mandelbrot
  rendering and image filters (grayscale, invert, sepia, box and Gaussian blur, sharpen, edge detection, emboss) on
  generated or **uploaded pictures** (PNG, JPEG, GIF or BMP, size checked against Core's limits from the header before
  decoding; width and height taken from the picture). Image results are stored as **PNG**, shown as the picture on
  the experiment page and downloaded as PNG (migration `V4__image_results.sql`).
- **Studies** ([docs/studies.md](docs/studies.md), migration `V5__studies.sql`): a *scaling study* runs a task
  sequentially and on 1, 2, 4, … threads or workers and reports speedup, efficiency, the Karp–Flatt metric and
  Amdahl's serial fraction; a *complexity study* runs up to six algorithms at growing sizes and compares their
  measured time and allocated memory with the complexity Core declares, fitting every growth class, with a verdict,
  an explanation, the measured and expected exponents and a head-to-head comparison. One warm-up run per experiment
  is excluded and the fastest measured run is analysed. Findings in plain words, charts, and a PDF, CSV or JSON
  report. Pages: Studies (create and list), a study's page, a **Scaling study** link on every experiment, and the
  declared complexity on the new-task page.
- The catalog reports each algorithm's declared `complexity`.
- End-to-end tests of studies and picture uploads (`04-studies`).

### Changed

- Core and Distributed pinned at `19eba4a` and `a84964c` ([docs/integration.md](docs/integration.md)).
- Choices that decide what is computed (the image filter's filter, the integrated function) are shown to beginners
  instead of under "More parameters".

### Fixed

- A level only slightly faster than the baseline divided by p (for example one thread 1.4% faster than the
  sequential run) was reported as superlinear, which suppressed the Amdahl finding while the answer still carried a
  serial fraction; superlinear now needs an efficiency above 110%, and a superlinear series has no Amdahl figures.
- Study PDF reports: a section heading no longer ends a page while its chart starts the next; a logarithmic x axis
  with few values (1, 2, 4 threads; doubling sizes) is ticked at those values; memory is plotted on round KiB or MiB
  ticks.
- The Windows and Linux packages report their release version (in reports and on the system page) instead of
  `0.1.0-SNAPSHOT`; both package tests check it.
- CI: every job has its own Maven cache, and downloads refused by Maven Central's rate limit are retried.

## 0.1.0 — Windows and Linux packages (released 2026-11-25)

The application as one download that needs no installation ([docs/standalone.md](docs/standalone.md)). Release
[v0.1.0](https://github.com/meubaidkaleem-glitch/PDC-Project/releases/tag/v0.1.0), built from `146a89d` and published
by workflow run [45673976023](https://github.com/meubaidkaleem-glitch/PDC-Project/actions/runs/45673976023) after its
Linux and Windows package tests passed.

### Added

- **Standalone mode** (profile `standalone`): embedded H2 database in the data folder with its own migrations
  (`database/migrations-h2`, same schema as MySQL), two workers started inside the application and connected to its
  coordinator over loopback TCP, the browser opened when ready, the address and the initial password (while still
  valid) on the console, web and worker ports bound to 127.0.0.1, fault lab enabled.
- **Packages** built by `scripts/package-standalone.sh`: `DistriCompute-<version>-windows-x64.zip` and
  `-linux-x64.tar.gz` with Eclipse Temurin 21.0.13.1+2 (pinned, SHA-256 checked), the application jar and a launcher
  (`DistriCompute.cmd`, `districompute.sh`) that keeps the data in `%LOCALAPPDATA%\DistriCompute\data` or
  `~/.local/share/districompute` and only opens the browser when DistriCompute is already running.
- **Tests:** the integration tests run against MySQL and, with the standalone profile, against H2;
  `scripts/standalone-smoke.sh` and `.ps1` test a package end to end without Java on the machine; the workflow
  `standalone.yml` runs them on Linux and on a Windows runner and publishes the tested packages for `v*` tags.
- Screenshots of every page in [docs/screenshots](docs/screenshots/).

### Fixed

- The fault lab's kernel-failure scenario failed half of the faulty worker's attempts at random, so about one run in
  sixteen showed no failure (seen once in the integration tests); every attempt on the faulty worker now fails and
  is retried elsewhere.
- Worker events arriving during shutdown logged an exception each; they are ignored now.
- `scripts/build.sh` cleans the backend first, so interface bundles of earlier builds no longer end up in the jar.

## 0.1.0-SNAPSHOT — DistriCompute-Application (branch `feature/application-gui`)

First complete version of the application that integrates DistriCompute-Core (`f269bf6`) and
DistriCompute-Distributed (`fc5f20e`) as pinned Git submodules. Not yet tagged as a release.

### Added

- **Build and integration:** one Maven reactor building Core, Distributed (with their own quality gates) and the
  backend; the interface built into the backend jar; `scripts/bootstrap.sh`, `scripts/build.sh`; two additive
  changes requested from and made in Distributed (result values for the application, worker deactivation and
  removal).
- **Backend (Spring Boot 4.1, Java 21, MySQL 8.4, Flyway):** experiments with repetitions, runs as Core tasks on the
  embedded Distributed coordinator in sequential, multithreaded and distributed modes; result values stored after a
  digest check; metrics from Core, Distributed and the application; the execution strategy advisor with estimate
  basis and confidence; runtime events stored and streamed (SSE with replay); worker records and administration;
  comparison and performance analysis; reports in PDF, CSV and JSON; templates and batches run in order; the fault
  lab on an isolated coordinator; settings; session authentication with CSRF protection, roles, rate and workload
  limits, login throttling, audit log. Migrations V1 (schema), V2 (fault lab), V3 (batch order).
- **Interface (React 19, Vite 8, TypeScript, Tailwind CSS 4, Recharts 3):** overview, new task (beginner and
  advanced levels, Core-generated forms, uploads, polynomials, templates), advisor panel, experiment page (live
  monitor with the assignment timeline per worker slot, results, metrics, events, configuration), experiments
  history, performance analysis, batches, workers, cluster topology, reports, fault lab, settings; light and dark
  themes; works at phone width.
- **Deployment:** Dockerfile (images for the application and the worker, unprivileged user, base images pinned by
  digest), Docker Compose with MySQL and scalable workers, `.env.example`, `scripts/compose-smoke.sh`.
- **Tests:** backend unit, persistence and integration tests against MySQL (Testcontainers) with worker nodes;
  frontend tests with recorded API responses; Playwright end-to-end tests against the packaged jar, MySQL and worker
  processes (including a worker killed and the backend crashed during runs); CI jobs for all of them, the Compose
  smoke test and the component suites.
- **Documentation:** architecture, plan, integration, API, database, advisor, metrics, analysis, reports, fault lab,
  batches and templates, testing, user guide, deployment, configuration, security, workers, fault tolerance,
  implementation report.

### Fixed during development (found by checking the running application or by CI)

- SSE streams now open immediately instead of with the first event.
- Core's violation paths are passed through unchanged, so messages appear next to their field.
- 401 and 403 (including a missing CSRF token) answer RFC 9457 problems.
- Speedups default to Core's execution time: wall time included waiting behind other runs on the coordinator's
  single local executor.
- A database deadlock between cancelling an experiment and starting its run (seen in CI) is prevented by
  serialising an experiment's state changes; transactions are retried after lock conflicts.
- Startup recovery no longer continues a batch while it marks interrupted experiments as failed.
- The configured session timeout is applied.

### Known limitations

See [docs/implementation-report.md](docs/implementation-report.md), section "Limitations".
