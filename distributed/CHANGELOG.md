# Changelog

> **Commit hashes.** The hashes cited here are those of the commits CI ran on. On 2026-12-05 every commit was
> rewritten to add co-author lines, which changed every hash but no file; [commit-map.md](docs/commit-map.md) gives
> the current hash of each.

All notable changes to DistriCompute-Distributed. The project is pre-release (`0.1.0-SNAPSHOT`): the protocol
(version `0.1`) and the Java API may still change after review by the other contributors.

## [Unreleased] — 0.1.0

### Changed

* **Core updated** (2026-12-05): this branch merges `feature/core-engine` with declared complexities, the image
  algorithms `image.mandelbrot` and `image.filter`, and the sequential `sort.insertion`. Workers advertise the two
  image algorithms (12 distributable algorithms); no Distributed code changed. `DistributedExecutionTest` runs all
  12 on 1 and 3 workers, and the image results are bitwise identical to sequential runs. `sort.insertion` is not
  distributable, so workers do not offer it.

### Added

* **Protocol** (`b209326`): versioned newline-delimited JSON over TCP with 11 message types, size-limited framing,
  validation with specific error codes, a duplicate-message filter, and mutual HMAC-SHA256 registration with replay
  protection. Optional TLS.
* **Coordinator and registry** (`43891c5`): TCP server, per-connection reader and writer with bounded queues,
  a single-threaded control loop, worker registry with capabilities, status, load and performance history.
* **Worker process** (`d137e0e`): capability detection, execution of Core partitions on a bounded pool, progress,
  heartbeats, attempt timeouts, cancellation, reconnection with backoff, graceful drain.
* **Dispatch and result collection** (`00da46b`): partitions and attempts, bounded priority queues, dynamic
  assignment to free slots, result validation through Core, completion with Core aggregation and verification.
* **Scheduling policies** (`90e2044`): round robin, least loaded, capability-aware, performance-aware and dynamic,
  with a recorded explanation for every assignment.
* **Fault tolerance** (`a62b8be`): attempt and acceptance timeouts, task deadlines, heartbeat reconciliation,
  quarantine, explicit retry policy, coordinator shutdown with worker reconnection.
* **Metrics, events and HTTP API** (`309ea1d`): task metrics separating computation, communication and scheduling;
  coordinator metrics; event bus with replay; HTTP API with Server-Sent Events.
* **Fault simulation** (`148cf87`): explicitly enabled fault profiles on real workers (slowdown, delays, link
  latency, disconnection, stopped heartbeats, hanging, failing, corrupt and duplicate results, capacity changes).
* **MPI demonstrations** (`c4bc7b3`): point-to-point, broadcast, scatter and gather, and parallel prime counting in
  C, with a run script and a CI job.
* **Application integration** (`0c6e724`): execution advice from Core's strategy advisor with runtime resources,
  local sequential and multithreaded modes through Core, recorded manual overrides, calibrations, `submit`,
  `advise` and `status` clients.
* **Release preparation** (`055cb18`): `bench` command and measured benchmark results, deployment guide, start
  scripts, local multi-worker demonstration, example configurations and tasks; implementation report.

* **Requested by the Application** (Contributor 3, integration): `Coordinator.submit(spec, options, ResultSink)`
  delivers the full, verified result value of a completed task once, before its future completes; worker
  administration with `deactivateWorker`, `activateWorker`, `disconnectWorker` (reconnect or stop) and
  `forgetWorker`, and a new worker status `DEACTIVATED` that survives reconnection.

### Fixed

* Finished tasks kept their Core session, and with it the input, every partial result and the full value, for as
  long as they were retained (up to 1000 tasks). They now release it when they finish. Results that arrive later
  are classified `LATE` without it, exactly as Core would. Found while adding result delivery for the
  Application.

* `309ea1d`: a heartbeat built before an acknowledgement could be sent after it, so a running attempt looked lost
  (a CI failure on `a62b8be`). Heartbeats are now built atomically with acknowledgements, and the coordinator
  requires two consecutive omissions.
* `6256429`: a draining worker could close its connection before its last result was sent (seen in CI on
  `148cf87` and `c4bc7b3`).
* `a0a6b4a`, `3bf1a14`, `5cd6ef0`: the MPI demonstrations did not start with Open MPI 5 on the latest Ubuntu
  image. The causes, found one after another in CI, were a missing slot declaration, a version check that failed
  because the distribution package lacks Open MPI's help files, and Open MPI 5's default process binding. CI run
  45206004346 verified every demonstration with Open MPI 5.0.10.
* `055cb18`: the first version of the local demonstration left the coordinator and workers running after it
  ended (it stopped the shell around each JVM, not the JVM). Fixed before the commit.

### Known limitations

See [docs/implementation-report.md](docs/implementation-report.md) §2, §3 and §6. The most important: one
coordinator without persistence, no protection of messages after registration without TLS, and no defence
against a much slower worker delaying the end of a task.
