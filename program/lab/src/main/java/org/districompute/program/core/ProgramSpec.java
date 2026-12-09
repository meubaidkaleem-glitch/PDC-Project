package org.districompute.program.core;

import java.util.List;
import java.util.Objects;
import org.districompute.program.runner.ProgramBundle;

/**
 * A compiled program prepared for a comparison, registered in {@link ProgramStore} under an unguessable id that the
 * tasks' {@code spec} parameter refers to.
 *
 * @param id registration id
 * @param ownerId the user it belongs to
 * @param bundle the compiled, checked program
 * @param kind {@code MAIN} or {@code BENCHMARK}
 * @param variants a benchmark's variants, in order (empty for {@code MAIN})
 * @param inputSets {@code MAIN}: the argument lists to run it with (at least one)
 * @param stdin {@code MAIN}: standard input of every run
 * @param heapMb maximum heap of each child JVM
 * @param timeoutSeconds time limit of each child JVM
 */
public record ProgramSpec(long id, long ownerId, ProgramBundle bundle, String kind, List<VariantInfo> variants,
        List<List<String>> inputSets, String stdin, int heapMb, int timeoutSeconds) {

    /**
     * A variant of a benchmark.
     *
     * @param name its name
     * @param kind {@code SEQUENTIAL}, {@code PARALLEL} or {@code DISTRIBUTED}
     */
    public record VariantInfo(String name, String kind) {
    }

    /** Copies the lists. */
    public ProgramSpec {
        Objects.requireNonNull(bundle, "bundle");
        variants = List.copyOf(variants);
        inputSets = inputSets.isEmpty() ? List.of(List.of()) : inputSets.stream().map(List::copyOf).toList();
        stdin = stdin == null ? "" : stdin;
    }
}
