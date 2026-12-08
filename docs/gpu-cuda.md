# GPU execution with CUDA

DistriCompute runs four algorithms on NVIDIA GPUs through CUDA: `matrix.multiply`, `matrix.add`, `image.mandelbrot`
and `numeric.monte-carlo`. GPU is an ordinary execution mode next to sequential, parallel (threads) and distributed
(workers): it can be chosen on the New task page, compared in a strategy study ([studies.md](studies.md)) and is
measured, verified and reported like every other mode.

The quickest way to try it is Google Colab: open [`colab/DistriCompute_GPU_Colab.ipynb`](../colab/DistriCompute_GPU_Colab.ipynb)
in Colab, choose a GPU runtime and run all cells (section 4).

## 1. How it works

| Part | Where | What it does |
|---|---|---|
| `GpuBackend` SPI | DistriCompute-Core (`org.districompute.core.resource`) | The contract: `probe()` never throws; `executeTimed` returns the result with host-to-device, kernel and device-to-host times |
| GPU dispatch | Core's `LocalExecutionEngine` | Validates the task (one host thread, no partitioning), prepares the input on the CPU, runs it on the backend, then **verifies the result on the CPU** with the algorithm's own verifier |
| Routing | Distributed's `Coordinator` | Runs `GPU` tasks on the coordinator's node (the application's machine) when Core detected a backend that implements the algorithm |
| CUDA backend | `gpu/cuda` (this repository) | Found by `ServiceLoader`; calls the CUDA driver API and NVRTC through Java's Foreign Function & Memory API |

**No JNI, no fixed CUDA version.** The backend loads `libcuda.so.1` (`nvcuda.dll` on Windows) and NVRTC, the CUDA
runtime compiler, at start-up and compiles the kernels (`gpu/cuda/src/main/java/.../ffm/Kernels.java`) for the GPU it
finds: first to machine code for exactly that GPU (a cubin, which needs no JIT and runs on older drivers of the same
CUDA major version), otherwise to PTX. It only uses driver entry points that are stable from CUDA 11 to 13 (the
primary context, `cuMemAlloc_v2`, `cuLaunchKernel`, ...). Compilation happens once at start-up, so it is not part of
any measured run.

**Java 22 or newer.** The FFM API is final since Java 22. The standalone packages and the Docker images ship Java 25
LTS, and CI builds and tests on Java 25. The entry point (`CudaGpuBackend`) is compiled for Java 21, so if the
application is started on a Java 21 runtime it still starts normally and reports "needs Java 22 or newer" as the
reason GPU is unavailable. The backend jar's manifest and the application jar carry
`Enable-Native-Access: ALL-UNNAMED`, so `java -jar` needs no extra flag.

**What a GPU run does.** Copies the inputs to device memory through a 64 MiB staging buffer, launches the kernel in
chunks (a cancellation or a timeout takes effect between chunks, and progress advances with them), synchronises,
copies the result back and frees the device memory. Before allocating, it checks free device memory and fails with
`RESOURCE_EXHAUSTED` instead of crashing when the problem does not fit. GPU tasks run one at a time.

## 2. Exactness and verification

Every kernel performs the same IEEE-754 double-precision operations as Core's Java code, in the same order:
`__dmul_rn`, `__dadd_rn`, `__dsub_rn` and `__ddiv_rn` round to nearest and are never fused into multiply-adds, and the
source is compiled with `--fmad=false`. So:

| Algorithm | GPU kernel | Compared with the CPU |
|---|---|---|
| `matrix.multiply` | 16 × 16 shared-memory tiles; each thread sums its element's products in ascending inner index from 0.0, like `MatrixKernels.multiplyAdd` | Bitwise identical; verified by Freivalds' algorithm |
| `matrix.add` | One addition per element | Bitwise identical; verified by exact recomputation |
| `image.mandelbrot` | One pixel per thread, the escape loop and colour gradient of `MandelbrotView.pixel` | Bitwise identical; sampled pixels recomputed exactly |
| `numeric.monte-carlo` | `CounterRandom` (SplitMix64 of the sample index) on the GPU, block reduction, one atomic add per block | Identical hit count; verified statistically |

Core verifies every GPU result on the CPU after the run; a wrong result fails the task with `VERIFICATION_FAILED`.
It is never labelled GPU unless it ran on a GPU: without a backend, or for an algorithm the backend does not
implement, `GPU` is refused with the reason and never silently run on the CPU.

## 3. Measurements

GPU runs store the same metrics as every mode, with these meanings:

| Metric | GPU meaning |
|---|---|
| `execution_time` | Copying the inputs to the GPU + kernels + copying the result back (what the comparison and studies use) |
| `partitioning_time` | Host-to-device copy |
| `compute_time` | The kernels, synchronised |
| `aggregation_time` | Device-to-host copy |
| `threads`, `partitions` | 1, 1 |

The experiment's result shows `gpuBackend` and `gpuDevice` (for example `Tesla T4 (sm_75)`). A strategy study reports
the share of each GPU run spent on transfers and says when it dominates. Input generation happens on the CPU before
the run and is not counted, as for the CPU modes.

What to expect: matrix multiplication, Mandelbrot and Monte Carlo do much computation per byte and gain the most;
matrix addition does one addition per 24 bytes moved and is usually limited by the copies, so the GPU can lose to the
CPU there. Consumer and T4-class GPUs run double precision at a fraction of their single-precision speed, which still
outpaces a few CPU cores for the compute-bound algorithms. These are expectations; the benchmark and the studies
measure them on the actual machine.

## 4. Running it

### Google Colab

1. Open `colab/DistriCompute_GPU_Colab.ipynb` in Colab (File > Upload notebook, or from GitHub).
2. Runtime > Change runtime type > **T4 GPU**; Runtime > Run all.
3. The source comes from a Git branch (set `REPO_URL` and `BRANCH`) or from a zip of the project you upload
   (`UPLOAD_ZIP = True`), which also works before the changes are pushed.

The notebook installs Temurin JDK 25 and Node.js 22 (checksums verified), builds, runs the benchmark, starts the
application in standalone mode, runs a strategy study through the API, downloads its PDF and opens the interface
through Colab's port proxy.

### Any Linux or Windows machine with an NVIDIA GPU

Requirements: the NVIDIA driver, NVRTC (part of the CUDA toolkit, or the `nvidia-cuda-nvrtc` Python package), Java 22+.

```bash
scripts/build.sh --skip-tests
java -jar gpu/cuda/target/districompute-gpu-cuda-0.1.0-SNAPSHOT-bench.jar --preset medium
java -jar backend/target/districompute-backend-0.1.0-SNAPSHOT.jar --spring.profiles.active=standalone
```

The benchmark (`CudaBenchmark`) prints, per algorithm, the best and median time of sequential, multithreaded and GPU
runs, the speedups, the GPU time split into transfers and kernel, and whether the GPU result was identical to the
sequential one. Options: `--preset small|medium|large`, `--repetitions N`, `--algorithms a,b`, `--json file`.

| Setting | Use |
|---|---|
| `DISTRICOMPUTE_CUDA_DEVICE` / `-Ddistricompute.cuda.device` | GPU ordinal (default 0) |
| `DISTRICOMPUTE_LIBCUDA` / `-Ddistricompute.cuda.driver` | Full path of the driver library, if it is not found |
| `DISTRICOMPUTE_NVRTC` / `-Ddistricompute.cuda.nvrtc` | Full path of `libnvrtc.so.*` / `nvrtc64_*.dll`, if it is not found |
| `DISTRICOMPUTE_CUDA_DISABLED=1` / `-Ddistricompute.cuda.disabled=true` | Turn the backend off |

NVRTC is searched in `CUDA_HOME`/`CUDA_PATH`, `/usr/local/cuda*/lib64`, the system library directories and Python's
`nvidia/cuda_nvrtc/lib`; the driver also in `/usr/lib64-nvidia` (Colab) and `/usr/lib/wsl/lib` (WSL).

## 5. Status and limits

- The GPU runs on the application's machine. Workers do not run GPU partitions; distributed GPU (and `HYBRID`) are not
  implemented.
- The backend was written for, and the notebook targets, Colab's NVIDIA T4 (sm_75). **The CUDA kernels have not been
  run in CI or on the development machines, which have no NVIDIA GPU, and no result from a real GPU is recorded in
  this repository.** What is tested automatically, on JDK 25: the backend's "no GPU" path (`CudaGpuBackendTest`), the
  engine's GPU dispatch with a test double (in Core), and the application's tests and package and image smoke tests
  with GPU reported as unavailable. The GPU code path itself runs only in the benchmark and the notebook on a GPU
  machine. Run the benchmark first on a new machine: `identical` in its result column confirms the kernels.
- One matrix must fit into one Java array and all operands into free GPU memory at once (no tiled transfers).
- Double precision only, as in Core.
