package org.districompute.app.program;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** Request and response records of the Program Lab ({@code docs/program-lab.md}). */
public final class ProgramViews {

    private ProgramViews() {
    }

    /**
     * A program as saved or edited.
     *
     * @param name name
     * @param source Java source
     * @param stdin standard input of {@code main} programs
     * @param arguments one argument list per line ({@code main} programs; several lines are several input sets)
     */
    public record ProgramDraft(@NotBlank @Size(max = 200) String name, @NotBlank @Size(max = 200_000) String source,
            @Size(max = 1_000_000) String stdin, @Size(max = 20_000) String arguments) {
    }

    /**
     * A saved program.
     *
     * @param id id
     * @param name name
     * @param kind {@code MAIN} or {@code BENCHMARK}, once compiled
     * @param entryClass the class that runs
     * @param source source
     * @param stdin standard input
     * @param arguments argument lines
     * @param createdAt created
     * @param updatedAt last changed
     */
    public record ProgramView(long id, String name, String kind, String entryClass, String source, String stdin,
            String arguments, Instant createdAt, Instant updatedAt) {
    }

    /**
     * A program in a list.
     *
     * @param id id
     * @param name name
     * @param kind kind
     * @param updatedAt last changed
     */
    public record ProgramSummary(long id, String name, String kind, Instant updatedAt) {
    }

    /**
     * Checks or runs a source.
     *
     * @param source Java source
     * @param stdin standard input ({@code run})
     * @param arguments first line: the arguments ({@code run})
     * @param size {@code check} of a benchmark: the size to try every variant at (default 1000)
     */
    public record SourceRequest(@NotBlank @Size(max = 200_000) String source, @Size(max = 1_000_000) String stdin,
            @Size(max = 20_000) String arguments, @Min(1) @Max(10_000_000) Integer size) {
    }

    /**
     * A compiler or allow-list message.
     *
     * @param kind {@code ERROR}, {@code WARNING} or {@code FORBIDDEN}
     * @param line line, or 0
     * @param column column, or 0
     * @param message message
     */
    public record Message(String kind, long line, long column, String message) {
    }

    /**
     * A variant of a benchmark, and how it did in the check.
     *
     * @param name name
     * @param kind {@code SEQUENTIAL}, {@code PARALLEL} or {@code DISTRIBUTED}
     * @param timeMs its time at the check size (parallel and distributed on 2 threads)
     * @param digest its result's digest
     * @param preview its result
     * @param matchesFirst whether its result equals the first variant's
     */
    public record VariantCheck(String name, String kind, Double timeMs, String digest, String preview,
            Boolean matchesFirst) {
    }

    /**
     * The outcome of checking a source.
     *
     * @param ok compiled, passed the allow-list and loaded
     * @param kind {@code MAIN} or {@code BENCHMARK}
     * @param entryClass the class that runs
     * @param compiler {@code javac} or {@code ecj}
     * @param messages compiler and allow-list messages
     * @param variants a benchmark's variants with their check results
     * @param size the size the variants were tried at
     * @param error why it could not be loaded or run, or {@code null}
     */
    public record CheckView(boolean ok, String kind, String entryClass, String compiler, List<Message> messages,
            List<VariantCheck> variants, Integer size, String error) {
    }

    /**
     * The outcome of running a {@code main} program once.
     *
     * @param ok compiled and exited with code 0
     * @param messages compiler and allow-list messages
     * @param exitCode exit code, or {@code null} if it did not run
     * @param timedOut whether the time limit stopped it
     * @param stdout standard output
     * @param stderr standard error
     * @param programMs time of {@code main}, measured in its JVM
     * @param wallMs time of its JVM, start-up included
     * @param error why it failed, or {@code null}
     */
    public record RunView(boolean ok, List<Message> messages, Integer exitCode, boolean timedOut, String stdout,
            String stderr, Double programMs, Double wallMs, String error) {
    }

    /**
     * Starts a comparison of a saved program.
     *
     * @param name study name (default: from the program)
     * @param modes {@code main}: which of {@code SEQUENTIAL_CPU} (serial, one core), {@code MULTITHREADED_CPU}
     *     (all cores), {@code DISTRIBUTED_CPU} (workers) to compare; {@code BENCHMARK}: the same, for the variants
     *     that support them (default: all)
     * @param gcVariants {@code main}: also compare garbage collectors (serial, parallel, G1) on all cores
     * @param sizes {@code BENCHMARK}: problem sizes (default 1000, 10000, 100000)
     * @param threads {@code BENCHMARK}: thread counts for parallel variants (default 2, 4, … up to the processors)
     * @param repetitions measured runs per configuration (default 3)
     * @param seed {@code BENCHMARK}: seed of {@code prepare}
     * @param heapMb heap of each program JVM (default 512)
     * @param timeoutSeconds time limit of each program JVM (default 120)
     */
    public record CompareRequest(@Size(max = 160) String name, @Size(max = 3) List<@NotNull String> modes,
            Boolean gcVariants, @Size(max = 8) List<@NotNull @Min(1) Integer> sizes,
            @Size(max = 8) List<@NotNull @Min(1) @Max(1024) Integer> threads, @Min(1) @Max(10) Integer repetitions,
            Long seed, @Min(64) @Max(8192) Integer heapMb, @Min(5) @Max(3600) Integer timeoutSeconds) {
    }

    /**
     * What the Program Lab can do on this server.
     *
     * @param enabled whether an administrator enabled it
     * @param compiler {@code javac} or {@code ecj}
     * @param pinning whether serial runs can be pinned to one core
     * @param processors the server's processors
     * @param workersRunningPrograms connected workers that run user programs
     */
    public record StatusView(boolean enabled, String compiler, boolean pinning, int processors,
            int workersRunningPrograms) {
    }

    /**
     * An example program.
     *
     * @param id id
     * @param title title
     * @param kind {@code MAIN} or {@code BENCHMARK}
     * @param description what it shows
     * @param source source
     * @param stdin standard input
     * @param arguments argument lines
     */
    public record Example(String id, String title, String kind, String description, String source, String stdin,
            String arguments) {
    }
}
