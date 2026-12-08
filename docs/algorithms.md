# Algorithms

This page covers every algorithm registered in DistriCompute-Core: what it computes, its parameters, how it
generates inputs and verifies results, and its known limitations. The catalog is also available at runtime
(`AlgorithmRegistry.loadDefault().catalog()`), serialized as JSON with the full parameter schema.

| Id | Version | Category | Modes implemented | Verification |
|---|---|---|---|---|
| `primes.count` | 1.0.0 | Number theory | sequential, multithreaded, distributed-compatible (`RANGE`) | Independent algorithm (exact) |
| `sort.merge` | 1.0.0 | Sorting | sequential, multithreaded, distributed-compatible (`CHUNK`) | Sortedness and multiset fingerprint |
| `sort.insertion` | 1.0.0 | Sorting | sequential only | Sortedness and multiset fingerprint (shared with `sort.merge`) |
| `matrix.add` | 1.0.0 | Linear algebra | sequential, multithreaded, distributed-compatible (`BLOCK_2D`) | Exact recomputation |
| `matrix.multiply` | 1.0.0 | Linear algebra | sequential, multithreaded, distributed-compatible (`BLOCK_2D`) | Freivalds with a floating-point error bound |
| `numeric.integrate` | 1.0.0 | Numerical | sequential, multithreaded, distributed-compatible (`RANGE`) | Closed-form antiderivative within error bounds |
| `numeric.polynomial-eval` | 1.0.0 | Numerical | sequential, multithreaded, distributed-compatible (`CHUNK`) | 512 exact (BigDecimal) samples within Horner's bound |
| `numeric.root-find` | 1.0.0 | Numerical | sequential, multithreaded, distributed-compatible (`RANGE`) | Sign-change bracket of every reported root |
| `numeric.monte-carlo` | 1.0.0 | Numerical | sequential, multithreaded, distributed-compatible (`RANGE`) | Statistical (5 standard errors) |
| `data.statistics` | 1.0.0 | Data processing | sequential, multithreaded, distributed-compatible (`CHUNK`) | Independent two-pass recomputation |
| `data.filter` | 1.0.0 | Data processing | sequential, multithreaded, distributed-compatible (`CHUNK`) | Exact sequential rescan |
| `image.mandelbrot` | 1.0.0 | Image processing | sequential, multithreaded, distributed-compatible (`RANGE` of rows) | Exact recomputation of up to 65,536 sampled pixels |
| `image.filter` | 1.0.0 | Image processing | sequential, multithreaded, distributed-compatible (`RANGE` of rows) | Exact recomputation of every pixel |

"Distributed-compatible" means Core provides the partition plan, payload codecs, partial-result validation and
aggregation. Actual distributed execution needs Contributor 2's runtime. GPU is not implemented for any
algorithm.

### Partitioning per algorithm

| Algorithm | Partition | Partial result | Aggregation | Default plan |
|---|---|---|---|---|
| `primes.count` | sub-range of integers | count, with the range echoed back | sum (overflow-checked) | ≤ 4 × threads parts, each at least 2^20 integers |
| `sort.merge` | contiguous chunk | sorted run, checked for sortedness on arrival | k-way heap merge, O(n log k), sequential | ≤ 4 × threads chunks, each at least 2^14 elements |
| `matrix.add` | 2-D block (default: row bands) | result block | copy into C | 4 × threads row bands |
| `matrix.multiply` | 2-D result block (default: row bands) | result block | copy into C | 4 × threads row bands; `blockRows`/`blockCols` for 2-D |

Partition options come from `constraints.partitioning`: `targetPartitions` or `partitionSize` for ranges and
chunks, and `blockRows` with `blockCols` (or `targetPartitions` row bands) for matrices. Plans are deterministic.
`Partitioners.requireExactCover` checks that they cover the input exactly once.

### Declared complexity

Every algorithm declares its time and space complexity in terms of one problem size `n`
(`AlgorithmDescriptor.complexity()`), so that measurements at several sizes can be compared with the declaration.
A size study sets each size parameter to `n` and keeps the other parameters at their defaults. Space is the memory
the computation itself allocates (its output and working memory), not the input, which is prepared before the
computation starts and is not measured.

| Algorithm | `n` (size parameters) | Time | Space | Suggested sizes |
|---|---|---|---|---|
| `primes.count` | upper bound (`upperBound`) | O(n log log n) | O(√n) | 2M … 64M |
| `sort.merge` | number of elements (`size`) | O(n log n) | O(n) | 125k … 4M |
| `sort.insertion` | number of elements (`size`) | O(n²) | O(n) | 4k … 64k |
| `matrix.add` | side of square matrices (`rows`, `cols`) | O(n²) | O(n²) | 256 … 2048 |
| `matrix.multiply` | side of square matrices (`rowsA`, `colsA`, `rowsB`, `colsB`) | O(n³) | O(n²) | 64 … 512 |
| `numeric.integrate` | panels (`panels`) | O(n) | O(1) | 1M … 32M |
| `numeric.polynomial-eval` | points (`points`) | O(n) | O(n) | 500k … 16M |
| `numeric.root-find` | subintervals (`subintervals`) | O(n) | O(1) | 250k … 8M |
| `numeric.monte-carlo` | samples (`samples`) | O(n) | O(1) | 2M … 64M |
| `data.statistics` | values (`size`) | O(n) | O(1) | 1M … 16M |
| `data.filter` | values (`size`) | O(n) | O(1) | 1M … 16M |
| `image.mandelbrot` | side of a square image (`width`, `height`) | O(n²) | O(n²) | 128 … 1024 |
| `image.filter` | side of a square image (`width`, `height`) | O(n²) | O(n²) | 256 … 2048 |

Notes on assumptions:

* `primes.count` keeps one fixed 256 KiB sieve segment, which dominates its O(√n) base primes for every `n` below
  about 10¹², so its measured memory is nearly constant at practical sizes.
* `numeric.polynomial-eval` returns one value per point, hence O(n) space.
* `image.mandelbrot` keeps the view and `maxIterations` fixed, so the work per pixel does not change with `n`;
  `image.filter` keeps the filter and radius fixed.
* `numeric.polynomial-eval` and `numeric.root-find` assume a fixed polynomial degree (time O(n·d) in general).
* `numeric.root-find` returns only the roots it finds and `data.filter` the indices of at most `limit` matches,
  so their output does not grow with `n`.

Each declaration is checked by `ComplexityTest`: the size parameters are integer parameters of the algorithm,
the suggested sizes are within their bounds, and every algorithm completes at its smallest suggested size.
`ComplexityClass.growth(n)` gives each class's growth function, so a measured series can be fitted to it.

## Deterministic input generation

Generated inputs depend only on the parameters, so every node, thread and repetition sees identical data.
Element `e` of the input on stream `s` is computed by `CounterRandom.longAt(seed, s, e)`. This is SplitMix64
mixing applied to `seed + (e + 1)·0x9E3779B97F4A7C15 + s·0xD1B54A32D192ED03` (mod 2^64). With stream 0 it
reproduces the published SplitMix64 reference sequence, and a unit test checks that. The formula is fully
specified in the `CounterRandom` Javadoc, so other repositories or languages can reproduce the inputs.

---

## `primes.count` — prime counting

Counts the primes in the inclusive range `[lowerBound, upperBound]`.

| Parameter | Type | Default | Constraints |
|---|---|---|---|
| `lowerBound` | integer | 0 | 0 ≤ value ≤ 10^11, ≤ `upperBound` |
| `upperBound` | integer | 10,000,000 | 0 ≤ value ≤ 10^11 |

* **Algorithm:** odd-only segmented sieve of Eratosthenes. It first sieves the base primes up to √upper. Each
  segment holds 2^18 odd candidates (256 KiB). The next multiple of every base prime is carried from one segment
  to the next, so no division per prime per segment is needed. Work: about (range/2)·Σ1/p composite marks.
  Memory: O(√upper) plus one segment.
* **Verification (independent algorithm):** the Lucy–Hedgehog prime-counting function π(x), which runs in
  O(x^3/4) time and shares no code path with the sieve. The check is count = π(upper) − π(lower − 1), compared
  exactly.
* **Tests:** every range within [0, 300] against trial division; the published values π(10^k) for k ≤ 8 (sieve)
  and k ≤ 11 (π function); 200 random ranges where sieve and π(x) must agree; ranges spanning many segments; a
  wrong count must be rejected.
* **Limitations:** upperBound ≤ 10^11. Cancellation and progress granularity is one segment (2^19 integers).

## `sort.merge` — merge sort

Sorts 64-bit signed integers in ascending order.

| Parameter | Type | Default | Notes |
|---|---|---|---|
| `input` | enum | `GENERATED` | `GENERATED` or `INLINE` |
| `size` | integer | 1,000,000 | 0 – 10^8, generated input only |
| `distribution` | enum | `UNIFORM` | `UNIFORM`, `SORTED`, `REVERSED`, `NEARLY_SORTED` (1% random swaps), `FEW_UNIQUE` (16 values) |
| `seed` | integer | 42 | generated input only |
| `values` | integer array | — | required for `INLINE`, at most 10^6 elements; rejected for `GENERATED` |

* **Algorithm:** top-down merge sort with ping-pong buffers (one copy instead of one per level), insertion sort
  for runs of 32 or fewer elements, and the merge skipped when two runs are already in order. The input is never
  modified.
* **Verification:** the output must be non-decreasing, and must be a permutation of the input: same element count
  and the same two order-independent 64-bit hash sums (`MultisetFingerprint`). A non-permutation passes only if
  both hash sums collide.
* **Tests:** every size from 0 to 200 against `Arrays.sort`; 250,000 elements including `Long.MIN_VALUE` and
  `Long.MAX_VALUE`; every distribution; rejection of unsorted, non-permutation and truncated outputs; inline-input
  validation.
* **Limitations:** 64-bit integers only. About 24 bytes of heap per element (input, output and merge buffer).

## `matrix.add` — matrix addition

Computes `C = A + B` for two dense `rows × cols` matrices of doubles.

| Parameter | Type | Default | Notes |
|---|---|---|---|
| `rows`, `cols` | integer | 1024 | 1 – 100,000; `rows·cols` must fit in one Java array |
| `input` | enum | `GENERATED` | `GENERATED` or `INLINE` |
| `distribution` | enum | `UNIFORM` | `UNIFORM` in [−1, 1), or `INTEGER` in [−8, 8] |
| `seed` | integer | 42 | stream 1 for A, stream 2 for B |
| `matrixA`, `matrixB` | decimal arrays | — | row-major, `INLINE` only, length must equal `rows·cols` |

* **Verification (exact recomputation):** every element is compared bit for bit with `A[i] + B[i]`.
* **Limitations:** memory-bound (24 bytes moved per addition), so core count does not set the speedup; memory
  bandwidth does.

## `matrix.multiply` — matrix multiplication (main demonstration)

Computes `C = A × B`, where A is `rowsA × colsA`, B is `rowsB × colsB` and `rowsB = colsA`.

| Parameter | Type | Default | Notes |
|---|---|---|---|
| `rowsA`, `colsA`, `colsB` | integer | 512 | 1 – 20,000 |
| `rowsB` | integer | — | required for `INLINE`, must equal `colsA` (`DIMENSION_MISMATCH` otherwise) |
| `blockSize` | integer | 64 | 8 – 4096, cache tile edge |
| `input`, `distribution`, `seed`, `matrixA`, `matrixB` | | | as for `matrix.add`; `matrixA` length must be `rowsA·colsA` and `matrixB` length `rowsB·colsB` |

* **Algorithm:** a cache-blocked classical product. The loop order is `i0, p0, j0, i, p, j` with square tiles of
  edge `blockSize`. The strided kernel (`MatrixKernels.multiplyAdd`) works on whole matrices, views or compact
  sub-matrices, so every execution mode runs the same arithmetic.
* **Bitwise reproducibility:** each `C[i][j]` accumulates `A[i][p]·B[p][j]` in ascending `p`, starting from 0.0,
  whatever the tile size or decomposition. Java floating point is strict IEEE-754 and the kernel uses no fused
  multiply-add, so the result is bitwise identical to the naive triple loop. Tests assert this for 7 shapes and
  5 block sizes. Results produced in different modes therefore compare exactly by digest.
* **Verification:** Freivalds' algorithm with 3 random ±1 vectors, in O(mk + kn + mn). It accepts if
  `|C·r − A·(B·r)|` is within twice the rigorous rounding bound
  `γ_n·|C|·1 + (2γ_k + γ_n + γ_kγ_n)·|A|·(|B|·1)` per row, where `γ_j = j·u/(1 − j·u)` and `u = 2^−53`.
  * A correct product always passes.
  * A single wrong element whose error exceeds three times its row's bound is always detected.
  * Several errors that cancel in a row escape with probability at most 2^−3.
  * Errors below the rounding bound cannot be distinguished from rounding.
* **Tests:** bitwise equality with the naive product; exact products for `INTEGER` inputs; dimension-mismatch
  rejection; a deliberately perturbed element (+10^−6) is detected and its row reported; inline 2×3 · 3×2
  example; profile estimates.
* **Limitations:** dense doubles only. The classical O(mkn) algorithm (no Strassen). Three 20,000² matrices need
  about 9.6 GB, and the memory guard rejects such requests before allocating when the heap is too small.

---

## Numerical operations

The functions are an explicit catalog (`RealFunction`): `POLYNOMIAL` (coefficients `a0, a1, …`, degree < 64),
`SIN`, `COS` and `EXP`. Arbitrary expressions are deliberately not supported. Every catalog function has a
closed-form antiderivative and computable bounds for |f| and |f''''|, which give analytic reference values and
rigorous tolerances.

| Operation | Method | Partitioning | Cross-mode equality | Verification and tolerance | Limitations |
|---|---|---|---|---|---|
| `numeric.integrate` | Composite Simpson on `panels` equal panels, Neumaier-compensated sums | Ranges of panel indices; partial compensated sums are combined | Within rounding (floating-point addition is not associative) | `F(b) − F(a)` within 2 × (Simpson truncation `(b−a)h⁴/2880·max|f''''|` + rounding bound) | Exact only up to cubics; 3 evaluations per panel |
| `numeric.polynomial-eval` | Horner at a uniform grid or inline points | Chunks of points | **Bitwise** | 512 deterministic samples evaluated exactly with `BigDecimal`, within `2·γ_2d·Σ|a_i||x|^i` | Unsampled points are covered by cross-mode equality, not exact checks |
| `numeric.root-find` | Scan `subintervals` for sign changes, then bisect to `tolerance` | Ranges of subintervals (root isolation); bisection of one root stays sequential | **Bitwise** | Each root lies in range, roots increase, and a sign change occurs within ±tolerance (or the value is zero within rounding) | Misses roots without a sign change (even multiplicity) and roots closer than one subinterval; cannot prove completeness |
| `numeric.monte-carlo` | π from `samples` points; sample i uses `CounterRandom(seed, 1/2, i)` | Ranges of sample indices | **Bitwise** (the hit count doesn't depend on partitioning) | Statistical: within 5 standard errors of π (false alarm ≈ 6·10⁻⁷) | Accuracy O(1/√n); statistical verification |

## Data-processing operations

| Operation | Method | Partitioning | Cross-mode equality | Verification | Limitations |
|---|---|---|---|---|---|
| `data.statistics` | One pass per chunk (Welford); chunks merged with Chan–Golub–LeVeque | Chunks | Count, min and max exact; mean and variance within rounding | Independent two-pass recomputation; relative tolerance 1e-9 of the data scale (generous, not a proven bound) | At least one value; `NORMAL` data via Box–Muller |
| `data.filter` | Count values in `[minValue, maxValue]` and return the first `limit` indices | Chunks; counts summed, indices concatenated in chunk order and truncated | **Bitwise** | Exact sequential rescan | 64-bit integers; inclusive range predicate; at most 10,000 indices returned |

Sorting is `sort.merge` (above). Searching and filtering are both served by `data.filter`.

**`sort.insertion`** is straight insertion sort, a quadratic baseline for comparing growth with `sort.merge` in a
size study. It takes the same parameters (`size` up to 200,000, `values` up to 200,000 inline) and produces the
same result and digest for the same input. It runs sequentially only: each insertion depends on the sorted prefix
before it, so it offers no partitioning, and its profile reports `dataDependency = ITERATIVE`.

**Iterative algorithms.** Operations whose steps depend on each other (bisection, Newton iteration, time-stepping
simulations) cannot be freely partitioned. Core parallelizes only their independent parts (for example root
isolation), and their profiles report `dataDependency = ITERATIVE`.

## Image processing

Images are `RgbImage`: `width × height` pixels `0xRRGGBB` in row-major order, at most 8192 pixels on a side. Both
algorithms partition the image into bands of rows (`RANGE` over row indices) and return the bands as
`image-rows/1` partial results, which are copied into the image. Their summary holds the size, the mean of each
channel and the digest `sha256` over the size and every pixel.

### `image.mandelbrot` — Mandelbrot set

| Parameter | Type | Default | Meaning |
|---|---|---|---|
| `width`, `height` | integer, 1–8192 | 800, 600 | Image size; at most 16,777,216 pixels |
| `maxIterations` | integer, 1–100,000 | 256 | Iterations before a point counts as inside the set |
| `centerX`, `centerY` | decimal, −4–4 | −0.5, 0 | Centre of the view in the complex plane |
| `viewWidth` | decimal, 10⁻¹²–8 | 3 | Width of the view; the height follows from the image's aspect ratio |

* **Algorithm:** escape time. Pixel `(x, y)` samples `c = centerX + (x + ½ − width/2)·s + (centerY − (y + ½ −
  height/2)·s)·i` with `s = viewWidth / width` and iterates `z ← z² + c` from 0 until `|z| > 2` or
  `maxIterations`. Points that do not escape are black; the others take the gradient
  `(9(1−t)t³, 15(1−t)²t², 8.5(1−t)³t)·255` of `t = iterations / maxIterations`.
* **Bitwise reproducibility:** Java's floating point is strict IEEE-754, so every thread and worker computes
  identical pixels; tests compare digests for 1, 7 and default partitions and partitions of 3 rows.
* **Uneven work:** rows that cross the set cost up to `maxIterations` per pixel, others a few iterations. More
  partitions than threads or workers balance the load.
* **Verification:** exact recomputation of up to 65,536 pixels spread evenly over the image (every pixel of
  smaller images), which covers every row; a single changed bit is detected in tests.
* **Limitations:** double precision limits zooming to view widths of about 10⁻¹².

### `image.filter` — image filters

| Parameter | Type | Default | Meaning |
|---|---|---|---|
| `filter` | `GRAYSCALE`, `INVERT`, `SEPIA`, `BOX_BLUR`, `GAUSSIAN_BLUR`, `SHARPEN`, `EDGE_DETECT`, `EMBOSS` | `GAUSSIAN_BLUR` | Filter to apply |
| `radius` | integer, 1–8 | 2 | Neighbourhood radius of `BOX_BLUR` |
| `input` | `GENERATED`, `INLINE` | `GENERATED` | Where the image comes from |
| `width`, `height` | integer, 1–8192 | 1024, 768 | Image size |
| `seed` | integer | 42 | Noise seed of the generated test image |
| `pixels` | integer array, values 0–16,777,215, at most 4,194,304 | | `width × height` pixels `0xRRGGBB` in row-major order (`input = INLINE`) |

* **Filters** (integer arithmetic, edges clamped):
  * `GRAYSCALE`: luminance `(77R + 150G + 29B + 128) / 256`; `INVERT`: `255 − c` per channel; `SEPIA`: the usual
    sepia matrix in thousandths.
  * `BOX_BLUR`: rounded mean of the `(2·radius + 1)²` neighbourhood; `GAUSSIAN_BLUR`: 5 × 5 binomial kernel / 256,
    rounded.
  * `SHARPEN`: `[0 −1 0; −1 5 −1; 0 −1 0]`; `EMBOSS`: `[−2 −1 0; −1 1 1; 0 1 2]`, both clamped to 0–255.
  * `EDGE_DETECT`: Sobel on the luminance, `(|Gx| + |Gy|) / 4` clamped, in grey.
* **Generated input** (`TestPattern`): a red-green gradient, concentric rings, a checkerboard in the lowest
  quarter and ±16 noise per channel from `CounterRandom` (streams 0–2). It depends only on the size and the seed.
* **Partitioning:** each work unit (`image-filter-work/1`) carries its rows plus the filter's halo (2 rows for the
  Gaussian, `radius` for the box blur, 1 for 3 × 3 kernels, 0 for point filters), so partitions are independent.
  Results are bitwise identical in every mode.
* **Verification:** exact recomputation of every output pixel.
* **Limitations:** 8-bit RGB without transparency. Inline images are limited to 4,194,304 pixels because they
  travel inside the task's parameters.

## Scientific simulations

### `simulation.heat-diffusion` — 2-D heat diffusion

Explicit finite-difference (FTCS) simulation of heat on an `size × size` plate with edges held at 0:
`u' = u + alpha · (north + south + west + east − 4u)`, for `steps` steps (at most 500), stable for
`alpha ≤ 0.25`. The initial plate is generated (a 100° square in the middle, a 60° square towards a corner), so no
input travels. The result is the temperature field as a matrix.

- **Partitioning** (`BLOCK_2D`): row bands or 2-D blocks. Each partition evolves its block with a halo ("ghost
  zone") of `steps` cells whose outer edge stays frozen; errors from that edge travel one cell per step and never
  reach the block. No communication during the run, at the price of recomputing the halo, so the default plan uses
  no more bands than `size / steps`. One kernel (`HeatProblem.evolve`) serves the whole plate, a block and a single
  cell, so every mode gives bitwise identical fields.
- **Verification**: sampled cells (the centre always) recomputed independently from their dependency cone, bit for
  bit, within a budget of 1.5·10⁸ cell updates; and the maximum principle (every value in [0, 100]) on every cell.
- **Complexity**: n is the plate's side; O(n²) time per step and O(n²) space.

### `simulation.n-body` — N-body gravity step

One symplectic-Euler step of `bodies` self-gravitating bodies (G = 1, Plummer softening) by direct O(n²) summation.
The system is generated from `seed` (uniform cube, small velocities, total mass about 1); the result is an `n × 6`
matrix of new positions and velocities.

- **Partitioning** (`RANGE`): ranges of bodies. A worker regenerates the whole system from the seed (O(n)) and
  computes the forces on its bodies (O(n · range)). Forces on a body are summed in ascending body order in every
  mode, so results are bitwise identical.
- **Verification**: up to 256 sampled bodies recomputed independently, bit for bit.
- **Complexity**: n is the number of bodies; O(n²) time, O(n) space.
