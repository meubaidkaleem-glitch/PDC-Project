package org.districompute.program;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntToDoubleFunction;
import java.util.function.IntToLongFunction;

/**
 * The threads a {@code parallel} {@link Variant} may use. DistriCompute measures the variant with 1, 2, 4, … threads,
 * so a variant should split its work through these methods rather than start threads of its own.
 */
public interface Parallel {

    /**
     * Threads available to this run.
     *
     * @return at least 1
     */
    int threads();

    /**
     * Runs {@code body} for every index in {@code [from, to)}, split into contiguous chunks over the threads.
     *
     * @param from first index
     * @param to index after the last
     * @param body work per index
     */
    void forRange(int from, int to, IntConsumer body);

    /**
     * Sum of {@code f(i)} over {@code [from, to)}, computed in parallel.
     *
     * @param from first index
     * @param to index after the last
     * @param f value per index
     * @return the sum
     */
    long sum(int from, int to, IntToLongFunction f);

    /**
     * Sum of {@code f(i)} over {@code [from, to)}, computed in parallel; chunk sums are added in chunk order.
     *
     * @param from first index
     * @param to index after the last
     * @param f value per index
     * @return the sum
     */
    double sumDouble(int from, int to, IntToDoubleFunction f);

    /**
     * Runs {@code tasks} independent tasks on the threads.
     *
     * @param tasks number of tasks
     * @param task task {@code i}
     * @param <T> result type
     * @return the results, in task order
     */
    <T> List<T> map(int tasks, IntFunction<T> task);
}
