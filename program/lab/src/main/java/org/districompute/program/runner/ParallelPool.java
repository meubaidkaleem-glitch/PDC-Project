package org.districompute.program.runner;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntToDoubleFunction;
import java.util.function.IntToLongFunction;
import org.districompute.program.Parallel;

/** The {@link Parallel} a variant receives: a fixed pool of exactly {@code threads} threads. */
final class ParallelPool implements Parallel, AutoCloseable {

    private final int threads;
    private final ExecutorService pool;

    ParallelPool(int threads) {
        this.threads = Math.max(1, threads);
        this.pool = Executors.newFixedThreadPool(this.threads, r -> {
            Thread t = new Thread(r, "program-parallel");
            t.setDaemon(true);
            return t;
        });
    }

    @Override
    public int threads() {
        return threads;
    }

    private List<int[]> chunks(int from, int to) {
        List<int[]> out = new ArrayList<>();
        long length = Math.max(0, (long) to - from);
        int parts = (int) Math.max(1, Math.min(length, threads));
        for (int i = 0; i < parts; i++) {
            out.add(new int[] {(int) (from + length * i / parts), (int) (from + length * (i + 1) / parts)});
        }
        return out;
    }

    @Override
    public void forRange(int from, int to, IntConsumer body) {
        List<int[]> chunks = chunks(from, to);
        map(chunks.size(), c -> {
            int[] r = chunks.get(c);
            for (int i = r[0]; i < r[1]; i++) {
                body.accept(i);
            }
            return null;
        });
    }

    @Override
    public long sum(int from, int to, IntToLongFunction f) {
        List<int[]> chunks = chunks(from, to);
        long total = 0;
        for (Long part : map(chunks.size(), c -> {
            long s = 0;
            for (int i = chunks.get(c)[0]; i < chunks.get(c)[1]; i++) {
                s += f.applyAsLong(i);
            }
            return s;
        })) {
            total += part;
        }
        return total;
    }

    @Override
    public double sumDouble(int from, int to, IntToDoubleFunction f) {
        List<int[]> chunks = chunks(from, to);
        double total = 0;
        for (Double part : map(chunks.size(), c -> {
            double s = 0;
            for (int i = chunks.get(c)[0]; i < chunks.get(c)[1]; i++) {
                s += f.applyAsDouble(i);
            }
            return s;
        })) {
            total += part;
        }
        return total;
    }

    @Override
    public <T> List<T> map(int tasks, IntFunction<T> task) {
        List<Future<T>> futures = new ArrayList<>(tasks);
        for (int i = 0; i < tasks; i++) {
            int index = i;
            futures.add(pool.submit(() -> task.apply(index)));
        }
        List<T> results = new ArrayList<>(tasks);
        for (Future<T> f : futures) {
            try {
                results.add(f.get());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("interrupted", e);
            } catch (ExecutionException e) {
                Throwable cause = e.getCause();
                if (cause instanceof RuntimeException r) {
                    throw r;
                }
                if (cause instanceof Error err) {
                    throw err;
                }
                throw new IllegalStateException(cause);
            }
        }
        return results;
    }

    @Override
    public void close() {
        pool.shutdownNow();
    }
}
