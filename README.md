# DistriCompute

DistriCompute is an adaptive heterogeneous computing platform: users submit computational workloads (linear
algebra, numerical methods, data processing, image processing), see how the workload can be executed (sequentially, on several
threads, or across independent worker machines), run it, watch it live, and compare and report the measured
performance.

This branch, `feature/application-gui`, is **DistriCompute-Application** (Contributor 3): the web application and
the integration of the two other components, which are included as pinned Git submodules:

| Component | Path | Owner |
|---|---|---|
| DistriCompute-Core: algorithms, validation, workload analysis, local execution, verification | [components/core](components/core) | Contributor 1 |
| DistriCompute-Distributed: coordinator, worker processes, scheduling, fault tolerance | [components/distributed](components/distributed) | Contributor 2 |
| DistriCompute-Application: Spring Boot backend, React frontend, MySQL | [backend](backend), [frontend](frontend), [database](database) | Contributor 3 |

> Status: all sixteen phases of [docs/implementation-plan.md](docs/implementation-plan.md) are implemented; the
> [implementation report](docs/implementation-report.md) lists what was tested, what is limited and what is not
> provided.

## Install on Windows or Linux in one step

Download [DistriCompute-windows-x64.zip](https://github.com/meubaidkaleem-glitch/PDC-Project/releases/latest/download/DistriCompute-windows-x64.zip) or
[DistriCompute-linux-x64.tar.gz](https://github.com/meubaidkaleem-glitch/PDC-Project/releases/latest/download/DistriCompute-linux-x64.tar.gz) (newest
[release](https://github.com/meubaidkaleem-glitch/PDC-Project/releases)), unzip it and double-click
`DistriCompute.cmd` (Windows) or run `districompute.sh` (Linux). Java, the database and two workers are included;
nothing has to be installed. The window shows the address and the password for the first sign-in
([docs/standalone.md](docs/standalone.md)). The server installation with MySQL and worker machines is below.

![Overview page](docs/screenshots/02-overview.png)

## What it does

- Run a task from Core's catalog (matrix operations, numerical methods, data processing, image processing,
  scientific simulations: heat diffusion and N-body gravity) or from an algorithm plug-in, with
  generated, pasted or uploaded data, including pictures, sequentially, on threads, on worker machines or on an
  NVIDIA GPU through CUDA; Core validates it first and verifies every result, GPU results included, on the CPU.
  Image results are shown as pictures and downloaded as PNG.
- See the advisor's recommendation for the task with its reasons and the basis of every estimate, and record why
  when you choose otherwise.
- Watch runs live (partitions, attempts, workers, events), read verified results and every measurement.
- Compare experiments: speedup, efficiency, Amdahl's law and the Karp–Flatt metric, throughput, every run's time,
  the GPU's transfer and kernel time, and an overview of the fastest strategy for every workload, with the caveats
  that apply; run benchmark batches one experiment after another.
- Run your own Java programs (New task › Your programs): compiled, run in a sandboxed JVM with their output shown,
  and compared serially, in parallel, on the workers and with JVM settings; or several algorithms for the same job
  compared at growing sizes, with a recommendation of the best ([docs/program-lab.md](docs/program-lab.md)).
- Compare strategies automatically: a **strategy comparison** runs several algorithms sequentially, in parallel,
  on the workers and on the GPU, and reports each one's speedups, the fastest strategy and a ranking across them.
- Run on a Google Colab GPU: [colab/DistriCompute_GPU_Colab.ipynb](colab/DistriCompute_GPU_Colab.ipynb) builds the
  project there, benchmarks CPU against GPU and runs a strategy comparison ([docs/gpu-cuda.md](docs/gpu-cuda.md)).
- Run studies: a **scaling study** measures a task on 1, 2, 4, … threads or workers (speedup, efficiency,
  Karp–Flatt, Amdahl's serial fraction); a **complexity study** measures up to six algorithms at growing sizes and
  checks their time and memory growth against the complexity Core declares. Both explain their findings in words.
- Download experiment, comparison and study reports as PDF, CSV or JSON.
- Manage worker processes; for administrators, a fault lab on an isolated coordinator, settings and users.

## Quick start with Docker Compose

Requirements: Git, JDK 25 (the GPU backend needs Java 22 or newer), Node.js 22, Docker.

```bash
git clone --recurse-submodules --branch feature/application-gui https://github.com/meubaidkaleem-glitch/PDC-Project.git districompute
```

```bash
cd districompute && scripts/build.sh
```

```bash
cp .env.example .env
```

Set `DISTRICOMPUTE_DB_PASSWORD` (and optionally `DISTRICOMPUTE_ADMIN_PASSWORD`) in `.env`, then:

```bash
docker compose up -d --build
```

Open <http://localhost:8080> and sign in as `admin` (password from `.env`, or
`docker compose exec app cat /data/initial-admin-password`). Two workers are running;
`docker compose up -d --scale worker=4` adds more. [docs/deployment.md](docs/deployment.md) covers running without
Docker, workers on other machines and operations.

## Tests

```bash
scripts/build.sh
```

runs the frontend tests and the backend's unit, persistence and integration tests (MySQL in Testcontainers, so
Docker is needed).

```bash
scripts/e2e.sh
```

runs the Playwright end-to-end tests against the packaged application, MySQL and worker processes, and

```bash
scripts/compose-smoke.sh
```

checks the Docker Compose deployment. [docs/testing.md](docs/testing.md) describes the suites.

## Documentation

| Document | Contents |
|---|---|
| [docs/architecture.md](docs/architecture.md) | Repository inspection, decisions, logical architecture, security model |
| [docs/implementation-plan.md](docs/implementation-plan.md) | Phases, acceptance criteria, status |
| [docs/integration.md](docs/integration.md) | Submodules, pinned versions, build, component change requests, updating a component |
| [docs/api.md](docs/api.md) | REST API conventions (authentication, CSRF, errors, paging, live events) and endpoints |
| [docs/database.md](docs/database.md) | Schema, relationships, constraints, file storage, migrations |
| [docs/advisor.md](docs/advisor.md) | How execution strategies are assessed, estimate basis and confidence, overrides |
| [docs/metrics.md](docs/metrics.md) | Every stored metric: name, unit, source, definition |
| [docs/analysis.md](docs/analysis.md) | Comparison: basis, baseline, speedup, efficiency, breakdown, compatibility checks |
| [docs/studies.md](docs/studies.md) | Strategy, scaling and complexity studies: how they run, the analysis, findings, API, an example |
| [docs/gpu-cuda.md](docs/gpu-cuda.md) | GPU execution with CUDA: how it works, exactness, measurements, Google Colab |
| [docs/program-lab.md](docs/program-lab.md) | Your programs: compile, run and compare your own Java programs; safety; API |
| [docs/plugins.md](docs/plugins.md) | Adding algorithms as plug-ins; the example `plugins/collatz` |
| [docs/reports.md](docs/reports.md) | Experiment, comparison and study reports, history export: contents and formats |
| [docs/fault-lab.md](docs/fault-lab.md) | Fault lab: isolation, scenarios, outcome, measured behaviour |
| [docs/batches-and-templates.md](docs/batches-and-templates.md) | Templates and batches run in order |
| [docs/testing.md](docs/testing.md) | Test suites, what they cover, how to run them, CI |
| [docs/user-guide.md](docs/user-guide.md) | Using the interface: tasks, advisor, monitoring, comparison, batches, reports, workers |
| [docs/standalone.md](docs/standalone.md) | Windows and Linux packages: one-step installation, data folder, settings, building and releasing them |
| [docs/screenshots/](docs/screenshots/) | Screenshots of every page, taken from the running application |
| [docs/deployment.md](docs/deployment.md) | Build, Docker Compose, running without Docker, operations |
| [docs/configuration.md](docs/configuration.md) | Every setting and environment variable |
| [docs/security.md](docs/security.md) | Authentication, access, input, workers, secrets, audit, what to add in production |
| [docs/workers.md](docs/workers.md) | Starting and managing worker processes, TLS |
| [docs/fault-tolerance.md](docs/fault-tolerance.md) | Failures at each level and how they are handled and tested |
| [docs/implementation-report.md](docs/implementation-report.md) | What was built and tested, known limitations, component versions |
| [docs/presentations/DistriCompute-Application.pptx](docs/presentations/DistriCompute-Application.pptx) | Presentation of the application in plain English (PowerPoint, 15 slides with speaker notes); the Core and Distributed presentations are on their branches |
| [Project document (PDF)](docs/project-document/DistriCompute-Project-Documentation.pdf), [Word](docs/project-document/DistriCompute-Project-Documentation.docx) | The whole project in one document: components, features, architecture, results, tests, limitations (24 pages) |
| [CHANGELOG.md](CHANGELOG.md) | Release notes |
