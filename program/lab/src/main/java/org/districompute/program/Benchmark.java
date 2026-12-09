package org.districompute.program;

import java.util.List;

/**
 * A program that compares several algorithms for the same job (Program Lab, docs/program-lab.md).
 *
 * <p>Implement {@link #prepare} to build the input for problem size {@code n}, and mark each candidate algorithm
 * with {@link Variant}. DistriCompute runs every variant on the same input, checks that they agree, and compares them
 * at growing sizes, sequentially, on threads and on workers.
 *
 * <p>A variant method has one of three shapes:
 * <ul>
 *   <li>{@code @Variant("…") public Object name(Object input)} — sequential;</li>
 *   <li>{@code @Variant(value = "…", parallel = true) public Object name(Object input, Parallel p)} — uses the
 *       threads {@code p} gives it;</li>
 *   <li>{@code @Variant(value = "…", distributed = true) public Object name(Object input, long from, long to)} —
 *       computes one slice {@code [from, to)} of {@code [0, n)}; {@link #combine} merges the slices. Such a variant
 *       runs sequentially, on threads and on the workers.</li>
 * </ul>
 *
 * <p>Results are compared by value: numbers, strings, arrays, lists and maps, or objects with a meaningful
 * {@code toString()}.
 */
public interface Benchmark {

    /**
     * Builds the input for size {@code n}. Must be deterministic: every machine rebuilds the same input from
     * {@code (n, seed)}.
     *
     * @param n problem size
     * @param seed random seed
     * @return the input passed to every variant
     */
    Object prepare(int n, long seed);

    /**
     * Merges the slices of a {@code distributed} variant, in slice order.
     *
     * @param parts each slice's result
     * @return the full result
     */
    default Object combine(List<Object> parts) {
        throw new UnsupportedOperationException("Implement combine(List) to use distributed variants");
    }
}
