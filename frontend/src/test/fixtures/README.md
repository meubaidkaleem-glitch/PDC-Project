# Test fixtures

Responses recorded from a running DistriCompute backend (MySQL, two worker processes) on 2026-11-24, used **only by the
frontend unit tests**. They are never bundled into the application: nothing under `src/test` is imported by
production code, and the production build does not include it.

| File | Endpoint |
| --- | --- |
| `session.json` | `GET /api/v1/auth/session` (administrator) |
| `categories.json` | `GET /api/v1/categories` (re-recorded on 2026-12-05 from the standalone mode, with the image algorithms) |
| `algorithms.json` | `GET /api/v1/algorithms` (re-recorded on 2026-12-05, with Core's declared complexities) |
| `advice.json` | `POST /api/v1/tasks/analyze` (matrix multiplication 64 × 64 × 64) |
| `dashboard.json` | `GET /api/v1/dashboard` |
| `experiments.json` | `GET /api/v1/experiments` |
| `experiment.json`, `live.json` | `GET /api/v1/experiments/{id}` and `/live` (distributed run, 3 repetitions) |
| `events.json` | first 24 events of `GET /api/v1/experiments/{id}/events` |
| `workers.json` | `GET /api/v1/workers` |
| `workloads.json` | `GET /api/v1/analysis/workloads` |
| `comparison.json` | `POST /api/v1/analysis/compare` (four 768 × 768 matrix multiplications, default basis) |
| `fault-lab.json` | `GET /api/v1/fault-lab` (lab enabled) |
| `lab-run.json`, `lab-events.json` | A `CORRUPTED_RESULTS` lab run (seed 7) and its first 30 events |
| `input-picture.json` | `POST /api/v1/inputs` of a 96 × 64 PNG picture for `image.filter` (2026-12-05, standalone mode) |
| `experiment-image.json`, `live-image.json` | `GET /api/v1/experiments/{id}` and `/live`: edge detection of that picture on 2 threads |
| `study-scaling.json` | `GET /api/v1/studies/{id}`: 512 × 512 matrix multiplication sequentially and on 1, 2 and 4 threads, 3 measured runs each (2026-12-05, standalone mode, 4 cores) |
| `study-scaling-queued.json` | `POST /api/v1/studies` answer of that study, before any experiment ran |
| `study-complexity.json` | `GET /api/v1/studies/{id}`: merge sort and insertion sort at n = 4,000 to 64,000, 3 measured runs each |
| `studies.json` | `GET /api/v1/studies` with those two studies |

To refresh them, record the same endpoints again from a running stack; tests that depend on specific values say so.
