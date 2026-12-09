# Your programs (Program Lab)

**New task › Your programs** lets users write or paste their own Java programs. DistriCompute compiles them, runs
them in a separate, sandboxed JVM, shows their output, and compares them automatically: serially, in parallel, on the
workers and with different JVM settings. A program can also hold several algorithms for the same job, and DistriCompute
finds the best one.

It is **off until an administrator enables it** (Settings › Your programs, or `PATCH /api/v1/settings`
`{"userProgramsEnabled": true}`).

## 1. Two kinds of program

**Any program with `main`.** One Java file with `public static void main(String[] args)`. Give it standard input
and arguments; several argument lines are several *input sets* (the program runs once per line).

- **Run** compiles it, runs it once on all cores and shows its standard output and error, exit code and time.
- **Compare** runs it:

| Configuration | How |
|---|---|
| Serial | Pinned to one CPU core (`start /affinity 1` on Windows, `taskset -c 0` on Linux) and `-XX:ActiveProcessorCount=1`; input sets one after another |
| Parallel | All cores; input sets at the same time |
| Distributed | Each input set on a worker (one set: one run on one worker) |
| JVM settings | The serial, parallel and G1 garbage collectors, on all cores |

Serial against parallel shows how well *your* program uses cores: about 1× means it is single-threaded, and the
findings say so. DistriCompute does not rewrite a single-threaded program into a parallel one; that is what the second
kind is for.

**An algorithm comparison (`Benchmark`).** One class with a `prepare` method and several `@Variant` methods:

```java
import org.districompute.program.*;
import java.util.List;

public class PrimeAlgorithms implements Benchmark {
    public Object prepare(int n, long seed) { return n; }          // the input for size n (deterministic)

    @Variant("Trial division")                                     // sequential
    public Object trial(Object input) { ... }

    @Variant(value = "Parallel trial division", parallel = true)   // uses p's threads
    public Object parallel(Object input, Parallel p) { return p.sum(0, (Integer) input, i -> isPrime(i) ? 1 : 0); }

    @Variant(value = "Map-reduce", distributed = true)             // one slice [from, to) of [0, n)
    public Object slice(Object input, long from, long to) { ... }

    public Object combine(List<Object> parts) { ... }              // merges the slices
}
```

`Parallel` offers `threads()`, `forRange`, `sum`, `sumDouble` and `map`. **Check** compiles the class, lists its
variants and runs each once at a small size to show that they agree. **Compare** runs every variant sequentially at
every size, the parallel and map-reduce ones on 2, 4, … threads at the largest size, and the map-reduce ones as slices
on the workers (each slice in a JVM on a worker; the coordinator merges them with `combine` in another).

The analysis gives every configuration's time and speedup against the best sequential algorithm at the same size,
whether every configuration computed the same result, each algorithm's growth (with three or more sizes, fitted to
O(n), O(n log n), O(n²), …), the crossover size where one algorithm overtakes another, and a **recommendation**, for
example: *"For n = 4,000,000, use Parallel trial division on 12 threads: 210 ms, 6.3× faster than the best
sequential algorithm."*

The page offers three examples: counting primes with `main`, four prime-counting algorithms and four sorting
algorithms.

## 2. What is measured

- **Program time**: measured *inside* the JVM that ran the program, around `main` (and its threads) or the variant,
  so starting that JVM is not counted. A variant is run once untimed first, to warm up the just-in-time compiler.
  For slices on workers it is the slowest slice plus the merge.
- **End to end**: Core's execution time of the run: starting JVMs, sending the program to workers and collecting
  results included. The findings point out when this overhead dominates.
- The fastest of the measured runs of each configuration is analysed; configurations run one after another, never
  at the same time.
- Results are compared by a digest of their value (numbers, strings, arrays, lists and maps by content; other objects
  by `toString()`), and the output of `main` programs by a digest of the output text.

Comparisons are studies of kind `PROGRAM`: they appear under Studies, their experiments under History, and they have
PDF, CSV and JSON reports.

## 3. GPU

User programs do not run on the GPU: they are JVM code, and a GPU needs CUDA kernels. The comparison page says so.
DistriCompute's CUDA backend ([gpu-cuda.md](gpu-cuda.md)) runs its built-in matrix multiplication, matrix addition,
Mandelbrot and Monte Carlo algorithms; compare those against the CPU modes in a strategy study. The Colab notebook
runs both on a GPU machine and checks them against each other (section 6b).

## 4. Safety

Programs are untrusted code. Several layers:

1. **Allow-list on the bytecode** (`BytecodeChecker`, checked after compiling and again before every run): the program
   may use its own classes, the Program Lab API, `java.lang` core types, `java.util` and its sub-packages, `java.math`,
   `java.text`, `java.time` and in-memory `java.io` streams. Refused: files (`java.io.File`, `java.nio.file`),
   network (`java.net`), processes, reflection, class loading, method handles, native code, `System.exit`,
   `Runtime.exec` and similar. Messages name the offending class or call.
2. **A separate JVM per run** (`ProgramLauncher`): `-Xmx` cap (default 512 MiB), a time limit (default 120 s; the
   whole process tree is killed when it is reached or the run is cancelled), a throwaway working directory, an empty
   environment (no secrets leak through environment variables) and at most 1 MiB of captured output per stream.
3. **Off by default**, enabled by an administrator; programs are private to their owner, and their tasks run only
   for the user who registered them. At most two checks or runs execute at once on the server.

This is meant for the trusted users of a shared machine (a lab, a team). Do not expose it to the internet.

## 5. Workers

A worker runs user programs only when it allows them: the standalone mode's local workers do (they are part of the
application), and a separate worker process opts in with the environment variable
`DISTRICOMPUTE_ALLOW_USER_PROGRAMS=1` and the Program Lab jar on its class path:

```bash
DISTRICOMPUTE_ALLOW_USER_PROGRAMS=1 java -cp districompute-distributed-0.1.0-SNAPSHOT-all.jar:districompute-program-lab-0.1.0-SNAPSHOT.jar \
  org.districompute.distributed.DistributedCli worker --coordinator app-host:7650 --secret-file cluster.secret
```

A worker that does not allow them does not offer the program algorithms, so the coordinator never sends it a program;
the comparison lists distributed runs as *not run* with the reason.

## 6. API

| Method and path | Purpose |
|---|---|
| `GET /api/v1/programs/status` | Enabled, compiler (`javac`, or `ecj` on a JRE), whether serial runs can be pinned, processors, workers that run programs |
| `GET /api/v1/programs/examples` | The example programs |
| `GET/POST /api/v1/programs`, `GET/PUT/DELETE /api/v1/programs/{id}` | The user's saved programs `{name, source, stdin, arguments}` (at most 100) |
| `POST /api/v1/programs/check` | `{source, size?}`: compile, allow-list, load; a benchmark's variants tried at `size` |
| `POST /api/v1/programs/run` | `{source, stdin, arguments}`: run a `main` program once; output, exit code, times |
| `POST /api/v1/programs/{id}/compare` | `{modes?, gcVariants?, sizes?, threads?, repetitions?, seed?, heapMb?, timeoutSeconds?}`: a `PROGRAM` study (202) |

The experiments run the Core algorithms `program.main` and `program.variant` (module `program/lab`), which are not
offered in the catalog. Programs are compiled with the JDK's compiler when the application runs on a JDK and with the
Eclipse compiler (ecj) on a JRE (the Docker images and the standalone packages), both for Java 21. Migration
`V7__user_programs.sql` adds the `user_programs` table and the `PROGRAM` study kind.
