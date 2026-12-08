# Studies: scaling and complexity

A **study** runs a whole series of experiments in one go and analyses them together. There are three kinds:

- A **strategy comparison** runs several algorithms in every execution mode (sequentially, on all the server's
  threads, on the connected workers and on the GPU) and compares the modes automatically: the speedup of each mode
  for each algorithm, the fastest one, and how the modes rank across all the algorithms (section 9).

- A **scaling study** runs one task sequentially and with 1, 2, 4, … threads or workers and reports the speedup, the
  efficiency, the Karp–Flatt metric and the serial fraction of Amdahl's law.
- A **complexity study** runs up to six algorithms at growing problem sizes n, measures their time and the memory
  their computation allocates, and compares the measured growth with the time and space complexity DistriCompute-Core
  declares for each algorithm. Algorithms whose sizes mean the same thing are also compared head to head.

Both end in **findings** (what the measurements show, in words), charts and a PDF, CSV or JSON report. The interface
is the Studies page (`/studies`); an experiment's page has a **Scaling study** link that opens the form prefilled with
its task, and the new-task page links an algorithm's declared complexity to a complexity study of it.

Nothing here is estimated or simulated: every number comes from experiments that ran, and the analysis is recomputed
from their stored runs each time the study is read.

## 1. How a study runs

A study is planned and validated as a whole, then submitted as one **batch** ([batches-and-templates.md](batches-and-templates.md)):
its experiments run one after another, never two at once, so they do not compete for the processors. If anything in
the request is invalid, nothing is submitted.

| | Scaling | Complexity |
|---|---|---|
| Experiments | The sequential baseline (unless `includeSequential` is `false`), then one per level | One per algorithm and size, largest size first |
| Mode | `MULTITHREADED_CPU` with `threads` = level, or `DISTRIBUTED_CPU` with `maxWorkers` = level | `SEQUENTIAL_CPU` |
| Default levels or sizes | Powers of two up to the server's processors (threads) or the connected workers that can run the task, plus that number itself, at most eight | The sizes Core suggests for the algorithm |
| Parameters | The task's, the same at every level | Core's defaults, with the size parameters (for example `size`, or `width` and `height`) set to n |

**Repetitions and warm-up.** Every experiment runs `repetitions` measured runs (default 3, at most 10) after **one
warm-up run** that is not analysed: the first run of a task loads classes and triggers the just-in-time compiler. The
analysis uses the **fastest** measured run of each experiment; the median and the coefficient of variation of the
measured runs are reported next to it. Other processes, garbage collection and the operating system only ever add
time, so the fastest run is the least disturbed measurement of the computation itself.

**Largest sizes first.** A complexity study runs each algorithm's sizes from the largest down, so the compiler warms
up on the long runs (where compiling costs little relative to the run) instead of inflating the smallest sizes.

**What is measured.**

- *Time* is Core's `execution_time` of the computation (input preparation excluded) when every run reports it,
  otherwise the application's wall time; the study says which (`basis`).
- *Memory* is Core's `allocated_memory`: the heap the threads of the computation allocated while it ran. It is the
  algorithm's working memory and result, not the input (prepared before) and not the heap in use at any moment:
  memory freed and allocated again counts again. For a sequential algorithm it follows the space complexity.

## 2. Scaling analysis

With the baseline time T₁ (the sequential run, or one thread or worker without it) and the time Tₚ at level p:

- **Speedup** S(p) = T₁ / Tₚ, **efficiency** E(p) = S(p) / p.
- **Karp–Flatt metric** e(p) = (1/S − 1/p) / (1 − 1/p), the experimentally determined serial fraction (for p > 1).
  Roughly constant: a fixed serial part limits the speedup, as Amdahl's law assumes. Rising: overhead grows with p
  (thread coordination, memory bandwidth, communication, load imbalance). Falling: usually caching, each share of the
  data fitting better in cache as it gets smaller. The trend counts when the change exceeds 0.02 + 25% of the first
  value.
- **Amdahl's law** S(p) = 1 / (f + (1 − f)/p). The serial fraction f is fitted by least squares on
  Tₚ/T₁ = f + (1 − f)/p over all levels and clamped to [0, 1]; 1/f bounds the speedup however many threads or workers
  are added. The study reports the model's speedups at each level and their RMS relative difference from the measured
  ones; above 25% the bound is flagged as untrustworthy, because overhead that grows with p, not a fixed serial part,
  limits the task.
- **Superlinear speedup**: when some level's efficiency exceeds 110% (beyond the noise of repeated runs), Amdahl's
  law cannot describe the series, so no serial fraction, bound or model speedups are given.
- **Efficient up to**: the largest level whose efficiency is at least 50%.

For workers, the level is the number of workers; each worker may run several partitions at once (its slots), so a
worker's "efficiency" can exceed what one core would give. In the standalone mode the workers share the computer with
the application ([standalone.md](standalone.md)).

## 3. Complexity analysis

Core declares for each algorithm (`complexity` in `GET /api/v1/algorithms`): what n is, which parameters it sets,
the time and space complexity as one of the growth classes O(1), O(log n), O(√n), O(n), O(n log log n), O(n log n),
O(n√n), O(n²), O(n³), a note on the assumptions (for example the average case of uniform data), and suggested sizes.

For each algorithm and each measured quantity (time, memory), with measurements yᵢ at sizes nᵢ:

1. **Every class is fitted.** For a class with growth g(n), the model y ≈ c·g(n) is fitted by least squares on the
   *relative* error (y − c·g(n)) / y, so small sizes weigh as much as large ones. Its error is the RMS relative error.
2. **The measured exponent** is the slope of log y against log n. Each class's **expected exponent** over the same
   sizes is log(g(n_max)/g(n_min)) / log(n_max/n_min), so O(n log n) between 4,000 and 64,000 expects 1.10, not 1.
3. **Classes that fit as well as the best** are those whose error is at most 1.25 × the best error plus a margin; the
   margin is the larger of 0.03 and the measurements' own noise (the median coefficient of variation of the repeated
   runs), since a difference smaller than the noise says nothing.
4. **The verdict**:
   - `CONSISTENT`: the declared class is among the classes that fit as well as the best.
   - `GROWS_FASTER` or `GROWS_SLOWER`: it is not, and the best class grows faster or more slowly.
   - `INSUFFICIENT_DATA` (shown as "no verdict"): fewer than three sizes, sizes spanning less than a factor of 4, or
     classes fitting equally well whose expected exponents differ by more than 1.0 (the measurements cannot tell, say,
     O(n) from O(n²)).

Each verdict comes with an explanation such as: *"From n = 4,000 to n = 64,000 (×16), the time grew ×438; the
measured exponent is 2.17, so doubling n multiplies it by about 4.49. This is consistent with the declared O(n²), the
best fit."*

When the algorithms' sizes mean the same thing, the study also compares them at every size all of them were measured
at (fastest, slowest, ratio), ranks them by measured exponent and reports where one overtakes another (crossover).

## 4. Findings

Findings are short statements with a severity: `WARNING` (something limits what the measurements mean), `INFO` (a
result) and `NOTE` (how to read a result). They include, depending on the study:

| Scaling | Complexity | Both |
|---|---|---|
| Best speedup, Efficiency or Inefficient at every level, Amdahl's law or Amdahl's law does not apply, Karp–Flatt metric, Slower with more threads/workers, Superlinear speedup, More threads than cores, Workers not cores, Small problem (baseline under 50 ms) | Time and memory of each algorithm against its declared class, Short times (under 2 ms), What memory means, Growth ranking, Different sizes, At the largest common size, Crossover | Warm-up and estimator, Wall time (when Core's times are missing), Provisional (while experiments are still running), failed or cancelled experiments, Noisy measurements (a coefficient of variation above 20%) |

## 5. API

| Method and path | Purpose |
|---|---|
| `POST /api/v1/studies` | Plan, validate and submit a study (202 with the study) |
| `GET /api/v1/studies?limit=` | The user's studies, newest first (administrators: everyone's) |
| `GET /api/v1/studies/{id}` | A study with its points, analysis and findings, computed now |
| `POST /api/v1/studies/{id}/cancel` | Cancel its unfinished experiments |
| `GET /api/v1/studies/{id}/report?format=pdf\|csv\|json` | The study report ([reports.md](reports.md)) |

A scaling study:

```json
{
  "name": "Matrix multiplication on 1 to 4 threads", "kind": "SCALING",
  "task": { "algorithm": "matrix.multiply", "parameters": { "rowsA": 512, "colsA": 512, "colsB": 512 },
            "inputs": {}, "execution": { "mode": "MULTITHREADED_CPU" } },
  "levels": [1, 2, 4], "includeSequential": true, "repetitions": 3
}
```

A complexity study (`sizes` and `parameters` per algorithm are optional):

```json
{
  "name": "Merge sort against insertion sort", "kind": "COMPLEXITY",
  "algorithms": ["sort.merge", "sort.insertion"],
  "sizes": { "sort.merge": [4000, 8000, 16000, 32000, 64000], "sort.insertion": [4000, 8000, 16000, 32000, 64000] },
  "repetitions": 3
}
```

The answer (`StudyView`) has the study's status and experiment counts, `complete`, `basis`, `repetitions`,
`warmUpRuns`, every point (`label`, `level` or `size`, the experiment id and status, `timeMs` of the fastest run,
`medianTimeMs`, `timeCv`, `memoryBytes`, `memoryCv`), `scaling` (`mode`, `unit`, `baseline`, `baselineMs`,
`localCores` and `fit` with `points`, `serialFraction`, `maxSpeedup`, `fitError`, `bestP`, `bestSpeedup`,
`efficientUpTo`, `trend`, `superlinear`) or `complexity` (per algorithm the `time` and `memory` series with `declared`,
`best`, `measuredExponent`, `declaredExponent`, `noise`, `verdict`, `explanation` and every class's fit; and the
head-to-head `comparison`), and the `findings`.

**Errors** (400 `VALIDATION_FAILED` with violations; nothing is submitted): `task` `REQUIRED`;
`task.execution.mode` `NOT_PARALLEL` (a scaling study varies threads or workers); `levels` `NO_WORKERS` (no connected
worker can run the task) or `TOO_FEW` (fewer than two measurements); `algorithms` `REQUIRED`;
`algorithms[id]` `UNKNOWN_ALGORITHM` or `NO_COMPLEXITY`; `sizes.<id>` `INVALID_SIZES` (3 to 10 different positive
sizes); `parameters.<id>.<p>` `SIZE_PARAMETER` (the study sets it); `sizes` `STUDY_TOO_LARGE` (more experiments than
one batch may hold, `districompute.limits.max-batch-size`, default 50); and Core's own validation of every point, for
example a size above an algorithm's limit. Studies of other users answer 404.

## 6. Storage

Table `studies` (migration `V5__studies.sql`, [database.md](database.md)) keeps the owner, name, kind, the batch and
the definition: the normalized request and which level or size each batch position measures. The analysis itself is
not stored; it is computed from the batch's experiments whenever the study is read, so deleting an experiment removes
it from the analysis. Creating a study is audited (`STUDY_CREATED`), as is generating its report.

## 7. An example

Measured on 2026-12-05 with the standalone mode on a 4-core Linux container (these are that machine's results, not
general ones; the frontend tests use these recordings, `frontend/src/test/fixtures/study-*.json`):

- **Complexity, merge sort against insertion sort**, n = 4,000 to 64,000, 3 measured runs each. Merge sort's time
  exponent was 1.10 (O(n log n) expects 1.10 over this range) and insertion sort's 2.17 (O(n²) expects 2.00): both
  consistent with the declared classes. Both allocated memory linear in n (exponents 0.97 and 0.94, declared O(n)),
  merge sort about twice as much (the sorted copy and a merge buffer). At n = 64,000 insertion sort took 58× as long.
- **Scaling, 512 × 512 matrix multiplication** sequentially and on 1, 2 and 4 threads: 121 ms sequentially, a best
  speedup of 3.44× on 4 threads (efficiency 86%), a fitted serial fraction of 10.5% (bound 9.5×, model error 15%), and
  a falling Karp–Flatt metric (0.218 at 2 threads, 0.055 at 4). One thread took longer than the sequential run (145 ms
  against 121 ms): the parallel code path's partitioning costs something even without parallelism.

## 8. Limits and caveats

- Measurements depend on the machine and its load. The study runs experiments one at a time and reports the noise,
  but other programs still disturb it; the "Noisy measurements" finding says when.
- Times under about 2 ms are dominated by timer resolution and scheduling; use larger sizes.
- A growth class is a statement about large n. Over a narrow range, neighbouring classes (O(n), O(n log log n),
  O(n log n)) are often indistinguishable; the study says so instead of picking one.
- The memory measured is allocation, which can exceed the space in use at any moment (see section 1).
- A scaling study's levels above the server's processors share cores and cannot add speed; the study warns about it.

## 9. Strategy comparison

**What it runs.** For each chosen algorithm (up to six), with the same parameters (Core's defaults unless given):

| Mode | Settings |
|---|---|
| `SEQUENTIAL_CPU` | always: the baseline every speedup is measured against |
| `MULTITHREADED_CPU` | `threads` (default: all the server's processors) |
| `DISTRIBUTED_CPU` | every connected worker that can run the task |
| `GPU` | the GPU backend ([gpu-cuda.md](gpu-cuda.md)) |

`modes` chooses which of the last three to compare (default: all). A pair that cannot run here is left out and listed
with the reason (`skipped`): Core does not implement the mode for the algorithm (for example `sort.insertion` on
threads), no worker is connected, or there is no GPU backend. The study is refused only if nothing remains to compare
(`NOTHING_TO_COMPARE`). Like every study, it runs as one batch: one experiment at a time, each with a warm-up run, so
the modes never compete for the machine and the comparison is fair.

**Analysis** (`strategy` in `StudyView`), computed from the fastest measured run of each experiment:

- per algorithm: every mode's time, median, `speedup` = sequential time ÷ time, `efficiency` = speedup ÷ threads for
  the parallel CPU run, for GPU runs the `transferShare` (copying to and from the GPU ÷ execution time), the
  `fastest` mode and its speedup;
- `ranking` of the modes: `wins` (algorithms for which the mode was fastest) and the geometric mean of its speedups;
- findings: the fastest mode of each algorithm, modes slower than sequential and why (thread coordination, sending
  partitions to workers, GPU transfers), GPU runs dominated by transfers, an overall summary and what was not run.

The PDF report has a table of every algorithm in every mode with its speedup and a chart of the mean speedups; the
CSV has the speedup, efficiency and `gpu_transfer_share` of every point.

```json
{
  "name": "Sequential vs parallel vs GPU", "kind": "STRATEGY",
  "algorithms": ["matrix.multiply", "image.mandelbrot", "numeric.monte-carlo"],
  "parameters": { "matrix.multiply": { "rowsA": 1024, "colsA": 1024, "colsB": 1024 } },
  "modes": ["MULTITHREADED_CPU", "DISTRIBUTED_CPU", "GPU"], "repetitions": 3
}
```

**Errors** (400, nothing is submitted): `algorithms` `REQUIRED`; `algorithms[id]` `UNKNOWN_ALGORITHM`; `modes`
`UNKNOWN_MODE` (only the three above can be compared), `TOO_FEW` or `NOTHING_TO_COMPARE`; `threads` `TOO_MANY`;
`parameters.<algorithm>.<parameter>` for Core's validation of an algorithm's parameters; `algorithms`
`STUDY_TOO_LARGE` (more experiments than one batch may hold). Migration `V6__strategy_studies.sql` allows the kind.
