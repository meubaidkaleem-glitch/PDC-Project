# About DistriCompute

DistriCompute is the Parallel and Distributed Computing (PDC) project in this repository. It is a platform for
running computational workloads **sequentially, on several threads, or across worker machines**, watching them run
live, and comparing how fast each strategy really is.

The installation and usage guide is in [README.md](README.md). This page explains what the project is, why it exists
and how its parts fit together.

## Why it exists

Parallel and distributed computing is easy to explain and hard to measure. More threads or more machines do not
always make a task faster: partitioning, communication and coordination cost time, and small problems often get
slower. DistriCompute makes those trade-offs visible. It runs the same task in different ways, measures every run,
verifies that every result is correct, and explains the differences in plain language.

## What it does

- **Runs workloads** from four categories: matrix computations, numerical methods, data processing and image
  processing.
- **Offers three execution modes**: sequential CPU, parallel CPU (threads) and distributed CPU (workers).
- **Recommends a strategy** for each task, with an estimated time and the reasons behind it.
- **Verifies every result**, so a faster run that gives a wrong answer is caught.
- **Monitors runs live**: partitions, retries, active workers and a timeline of who ran what.
- **Compares strategies**: speedup, efficiency, variation and findings in plain words.
- **Runs studies** that check how algorithms scale and whether their measured growth matches their stated complexity.
- **Produces reports** as PDF, CSV or JSON.

## Components

The project has three components. Each is developed on its own branch and kept separate.

| Component | Branch | Responsibility |
|---|---|---|
| DistriCompute-Core | [`feature/core-engine`](https://github.com/meubaidkaleem-glitch/PDC-Project/tree/feature/core-engine) | Algorithms, validation, workload analysis, local parallel execution, result verification |
| DistriCompute-Distributed | [`feature/distributed-engine`](https://github.com/meubaidkaleem-glitch/PDC-Project/tree/feature/distributed-engine) | Coordinator, worker processes, scheduling, fault tolerance |
| DistriCompute-Application | [`feature/application-gui`](https://github.com/meubaidkaleem-glitch/PDC-Project/tree/feature/application-gui) | Web interface, backend and database; integrates Core and Distributed |

The application includes Core and Distributed as pinned Git submodules, so the downloads and the server installation
are built from the `feature/application-gui` branch.

## How a task runs

1. A user chooses an algorithm and its input in the web interface: generated test data, their own numbers, or a
   picture.
2. The advisor estimates the time for each execution mode and recommends one.
3. The backend splits the work into partitions and runs them on threads or sends them to workers through the
   coordinator.
4. If a worker stops, its partitions are retried on the other workers automatically.
5. The result is verified, stored, and shown with its metrics, events and timeline.

## Technology

| Layer | Technology |
|---|---|
| Web interface | React |
| Backend and API | Java 21, Spring Boot, REST under `/api/v1` |
| Database | MySQL 8.4 |
| Workers | Java 21 processes connecting to the coordinator on port 7650 |
| Packaging | Docker Compose, plus self-contained Windows and Linux downloads |
| Testing | Unit and integration tests, Docker-based smoke tests, Playwright end-to-end tests |

## Measuring performance honestly

- Experiments can repeat a run several times, and medians, ranges and standard deviations are reported.
- Studies leave out one warm-up run per experiment.
- Speedup and efficiency are computed against a baseline, sequential by default.
- Scaling studies report the Karp–Flatt metric and Amdahl's serial fraction.
- Warnings appear when experiments are not comparable: different sizes, single runs, high variation, or runs that
  competed with each other.
- Every number in a finding comes from a run that actually happened.

## Fault tolerance

Workers send heartbeats to the coordinator. When a worker disconnects, misses heartbeats, fails, hangs or returns a
corrupted or duplicate result, its work is detected and retried elsewhere. Administrators can rehearse these
situations in the **fault lab**, which injects faults into simulated workers on an isolated test cluster and never
touches real experiments.

## Security

- Users sign in with an account; users see their own experiments, administrators see everything.
- Repeated failed sign-ins are blocked for a while.
- Requests that change data must carry a CSRF token.
- Workers join the cluster only with the shared cluster secret; use TLS or a private network between machines.

## Status

The newest release is **v0.2.0** (7 December 2026), which added image processing, scaling and complexity studies,
and findings reports. Downloads and release notes are on the
[Releases](https://github.com/meubaidkaleem-glitch/PDC-Project/releases) page.

## Learn more

- [README.md](README.md): installation and usage.
- [User guide](https://github.com/meubaidkaleem-glitch/PDC-Project/blob/feature/application-gui/docs/user-guide.md)
- [Implementation report](https://github.com/meubaidkaleem-glitch/PDC-Project/blob/feature/application-gui/docs/implementation-report.md)
- [Project document (PDF)](https://github.com/meubaidkaleem-glitch/PDC-Project/blob/feature/application-gui/docs/project-document/DistriCompute-Project-Documentation.pdf)
