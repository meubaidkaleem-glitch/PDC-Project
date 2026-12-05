# Commit map of `feature/distributed-engine`

On 2026-12-05 every commit of this branch after the initial commit was rewritten to add two co-author lines,
crediting the other two members of the team:

```
Co-authored-by: Asim1234554321 <291867851+Asim1234554321@users.noreply.github.com>
Co-authored-by: rizwan1611 <291834508+rizwan1611@users.noreply.github.com>
```

Nothing else changed: the files, the author, the existing `Co-Authored-By` line for Claude, and the dates are the
same. A commit's hash covers its message, so every hash changed. The documents on this branch cite the earlier hashes,
which are the commits CI ran on. This table gives the current hash of each, oldest first; the first 11 are Core's
commits, from `feature/core-engine`.

Core's implementation report (`docs/implementation-report.md`) also gives, for each Core commit, its hash before the
first rewrite on 2026-11-22, which made meubaidkaleem-glitch the author in place of Claude.

| Current | Before 2026-12-05 | Date | Subject |
|---|---|---|---|
| `93a2d01` | `c284084` | 2026-11-19 | docs(core): Phase 1 architecture review, plan and build foundation |
| `42af64d` | `6291c11` | 2026-11-19 | feat(task): universal task model, lifecycle, algorithm SPI and registry |
| `7033591` | `3d12b7a` | 2026-11-22 | feat(algorithms): sequential P1 algorithms with independent verification |
| `4126799` | `2f17606` | 2026-11-22 | feat(parallel): bounded worker pool, admission control and progress events |
| `b217cd7` | `bc98d77` | 2026-11-22 | feat(partition): partitioning, aggregation, partial-result validation, codecs |
| `119a695` | `227b085` | 2026-11-22 | feat(numeric): numerical and data-processing operations |
| `6be384d` | `0cde4a0` | 2026-11-22 | feat(metrics): benchmark framework with verified, repeated measurements |
| `9595fdf` | `6c64002` | 2026-11-22 | feat(scheduling): strategy advisor and optional GPU backend abstraction |
| `d44a425` | `dd1f9ce` | 2026-11-22 | feat(cli): examples, end-to-end tests, CLI and release documentation |
| `5c044c2` | `ac3a3c1` | 2026-11-22 | docs(report): record CI verification of the integration commit |
| `15a9cc1` | `f269bf6` | 2026-11-22 | docs(report): update commit references after re-authoring |
| `8869216` | `f50a3e1` | 2026-11-22 | docs(distributed): Phase 1 inspection, architecture, plan and build foundation |
| `3197f12` | `b209326` | 2026-11-22 | feat(protocol): versioned NDJSON worker protocol with framing limits and HMAC registration |
| `56a4a78` | `43891c5` | 2026-11-22 | feat(coordinator): coordinator server, connections and worker registry |
| `7faa32a` | `d137e0e` | 2026-11-22 | feat(worker): worker process executing Core partitions |
| `5578273` | `00da46b` | 2026-11-22 | feat(coordinator): implement task dispatch and result collection |
| `c2a65a8` | `90e2044` | 2026-11-22 | feat(scheduler): add round-robin, capability, performance and dynamic policies |
| `6d90fe0` | `a62b8be` | 2026-11-22 | feat(recovery): add timeouts, heartbeat reconciliation, quarantine and retry policy |
| `342c891` | `309ea1d` | 2026-11-22 | feat(monitoring): add runtime events, coordinator metrics and an HTTP API with SSE |
| `a4016a1` | `148cf87` | 2026-11-22 | feat(simulation): add explicitly enabled fault simulation on workers |
| `1bfb0fe` | `c4bc7b3` | 2026-11-22 | feat(mpi): add MPI demonstrations of point-to-point and collective communication |
| `f37634c` | `6256429` | 2026-11-22 | fix(worker): wait for final messages before closing a draining worker |
| `92bcd5a` | `a0a6b4a` | 2026-11-22 | fix(mpi): start the demos with Open MPI 5 as well as Open MPI 4 |
| `e29ee6c` | `0c6e724` | 2026-11-23 | feat(integration): add execution advice, local modes and recorded overrides for the Application |
| `4a08bd3` | `3bf1a14` | 2026-11-23 | fix(mpi): recognise Open MPI when its version text is missing |
| `c2e585a` | `5cd6ef0` | 2026-11-23 | fix(mpi): turn process binding off so Open MPI 5 starts the demos |
| `f5b9c26` | `055cb18` | 2026-11-23 | feat(release): add benchmarks, deployment guide, start scripts and a local demo |
| `7cab80e` | `d2563ad` | 2026-11-23 | docs(distributed): add the implementation report and complete Phase 12 |
| `960699c` | `1931fd0` | 2026-11-23 | feat(coordinator): deliver result values and add worker administration for the Application |
| `d7a491d` | `fc5f20e` | 2026-11-24 | docs(report): record the changes requested by the Application and the new integration commit |
