# GPU Backend: Status, Options and Integration Path

## Status

Core ships the `GpuBackend` SPI, capability detection (`GpuStatus.detect`) and **GPU dispatch in the local engine**,
but no backend, so the core library has no native dependency. The DistriCompute application provides one: the CUDA
backend in its `gpu/cuda` module (see the application's `docs/gpu-cuda.md`), which implements `matrix.multiply`,
`matrix.add`, `image.mandelbrot` and `numeric.monte-carlo`.

How the engine runs a `GPU` task:

* `checkMode` resolves the backend for the algorithm (`GpuStatus.backendFor`); without one the task fails with
  `UNSUPPORTED_EXECUTION_MODE` and the detection summary. It is never run on the CPU under a GPU label.
* Like `SEQUENTIAL_CPU`, a GPU task runs on one host thread and is not partitioned (`maxThreads` other than 1 or
  partitioning options are `INCONSISTENT`).
* The input is prepared on the CPU, then `GpuBackend.executeTimed` runs it and returns the result with its
  host-to-device, kernel and device-to-host times. They are stored as `partitioningNanos`, `computeNanos` and
  `aggregationNanos`; `executionNanos` covers all three.
* The result is verified on the CPU with the algorithm's own verifier; a failure is `VERIFICATION_FAILED` ("GPU
  result failed CPU verification"). The result summary records `gpuBackend` and `gpuDevice`.

Without a backend everything behaves as before: `AlgorithmCapabilities.gpu` is `false`, `GPU` is not in
`supportedModes`, the strategy advisor marks it `UNSUPPORTED` with the reason, and the application stays fully
functional. Tests cover detection (no backend, missing native library, detection-only double) and the dispatch
(`GpuExecutionTest`, with a CPU-emulating double that exists only in test code).

The history below records how the technology was chosen; the CUDA backend went the FFM route (Java 22+), which needs
no JNI library and no fixed CUDA version, instead of JOCL.

## Java GPU technologies considered

| Option | GPUs | Integration cost | Testable without a GPU | Notes |
|---|---|---|---|---|
| **JOCL** (OpenCL bindings) | NVIDIA, AMD, Intel; also CPUs | Low: Maven artifact with bundled native libraries; kernels written in OpenCL C | **Yes**, against POCL (a portable OpenCL implementation on the CPU) | Vendor-neutral; fp64 needs `cl_khr_fp64` |
| JCuda (CUDA bindings) | NVIDIA only | Medium: native libraries must match the CUDA version | No | Mature; cuBLAS available through JCublas |
| TornadoVM | NVIDIA, AMD, Intel (OpenCL, PTX, SPIR-V) | High: its own runtime, JVM flags and installation | Partly | Compiles Java methods to GPU code; heavy for the other repositories' builds |
| Aparapi | OpenCL | Medium | Partly | Limited maintenance |
| Panama FFM + `jextract` (CUDA or OpenCL C APIs) | Any with a C API | Medium | No | FFM is final only in Java 22+; Core targets Java 21 |
| Project Babylon / HAT | Research | — | — | OpenJDK incubation, not production-ready |

**Recommendation: JOCL first, for `matrix.multiply` first.** It is vendor-neutral, adds only a Maven dependency,
and its code path can be tested in CI with POCL on the CPU. Results from POCL validate correctness, not GPU
performance.

## Integration path (future work)

1. Add an optional module or artifact `districompute-core-gpu-jocl`, so the core library gains no native
   dependency. It registers `JoclGpuBackend` in `META-INF/services/org.districompute.core.resource.GpuBackend`.
2. `probe()`: enumerate OpenCL platforms and devices. Require fp64 (`cl_khr_fp64`), because Core's matrices are
   `double`. Report `globalMemoryBytes`. Turn every failure into a reason.
3. `execute(matrix.multiply)`:
   * check that `A + B + C` fits in device memory (otherwise use tiled transfers or decline);
   * copy A and B to the device;
   * run a tiled DGEMM kernel;
   * copy C back;
   * report **transfer to device**, **kernel** and **transfer back** times separately, so transfer overhead is
     never hidden. One-time **initialization** (context creation, kernel compilation) must be measured and
     reported separately as well.
4. Engine dispatch for `GPU` mode: run the backend, then verify with the existing CPU verifier (Freivalds with
   the floating-point error bound). GPU results are not bitwise identical to the CPU kernel: the summation order
   differs and fused multiply-add may be used. Verification therefore relies on the error bound, not on the
   digest.
5. Fallback: if no backend supports the algorithm, the advisor never recommends `GPU`, and an explicit `GPU`
   request fails with `UNSUPPORTED_EXECUTION_MODE`. It is never silently run on the CPU under a GPU label.
6. Benchmark separately: a `matmul-gpu` suite comparing `SEQUENTIAL_CPU`, `MULTITHREADED_CPU` and `GPU`
   (including transfer time) across sizes. Small matrices are expected to lose on the GPU because of transfer and
   launch overhead. This has to be shown by measurement, not assumed.

## Hardware and runtime requirements (for the future backend)

* An OpenCL 1.2+ device with `cl_khr_fp64`, and its vendor driver (NVIDIA, AMD or Intel).
* For CI: POCL installed on the runner (functional tests only).
* Device memory of at least `8·(m·k + k·n + m·n)` bytes for a single-pass product.
