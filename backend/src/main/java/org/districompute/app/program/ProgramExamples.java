package org.districompute.app.program;

import java.util.List;
import org.districompute.app.program.ProgramViews.Example;

/** Ready-to-run example programs shown on the Your programs tab. */
final class ProgramExamples {

    private ProgramExamples() {
    }

    static final String PRIMES_MAIN = """
            import java.util.stream.IntStream;

            /**
             * Counts the primes up to N (the first argument) with a parallel stream, then prints the count.
             * Run serially it gets one core; in parallel, all of them: compare the two.
             */
            public class CountPrimes {
                static boolean isPrime(int n) {
                    if (n < 2) return false;
                    for (int d = 2; (long) d * d <= n; d++) {
                        if (n % d == 0) return false;
                    }
                    return true;
                }

                public static void main(String[] args) {
                    int limit = args.length > 0 ? Integer.parseInt(args[0]) : 3_000_000;
                    long count = IntStream.rangeClosed(2, limit).parallel().filter(CountPrimes::isPrime).count();
                    System.out.println("Primes up to " + limit + ": " + count);
                }
            }
            """;

    static final String PRIMES_BENCHMARK = """
            import org.districompute.program.*;
            import java.util.List;

            /** Four ways to count the primes below n: compare them sequentially, on threads and on workers. */
            public class PrimeAlgorithms implements Benchmark {

                public Object prepare(int n, long seed) {
                    return n;
                }

                static boolean isPrime(long x) {
                    if (x < 2) return false;
                    for (long d = 2; d * d <= x; d++) {
                        if (x % d == 0) return false;
                    }
                    return true;
                }

                @Variant("Trial division")
                public Object trialDivision(Object input) {
                    int n = (Integer) input;
                    long count = 0;
                    for (int i = 0; i < n; i++) if (isPrime(i)) count++;
                    return count;
                }

                @Variant("Sieve of Eratosthenes")
                public Object sieve(Object input) {
                    int n = (Integer) input;
                    boolean[] composite = new boolean[Math.max(n, 2)];
                    long count = 0;
                    for (int i = 2; i < n; i++) {
                        if (!composite[i]) {
                            count++;
                            for (long j = (long) i * i; j < n; j += i) composite[(int) j] = true;
                        }
                    }
                    return count;
                }

                @Variant(value = "Parallel trial division", parallel = true)
                public Object parallelTrialDivision(Object input, Parallel p) {
                    int n = (Integer) input;
                    return p.sum(0, n, i -> isPrime(i) ? 1 : 0);
                }

                @Variant(value = "Map-reduce trial division", distributed = true)
                public Object slice(Object input, long from, long to) {
                    long count = 0;
                    for (long i = from; i < to; i++) if (isPrime(i)) count++;
                    return count;
                }

                @Override
                public Object combine(List<Object> parts) {
                    long total = 0;
                    for (Object part : parts) total += (Long) part;
                    return total;
                }
            }
            """;

    static final String SORT_BENCHMARK = """
            import org.districompute.program.*;
            import java.util.*;

            /** Sorting n random integers: quadratic, n log n, library and parallel merge sort. */
            public class SortingAlgorithms implements Benchmark {

                public Object prepare(int n, long seed) {
                    Random random = new Random(seed);
                    int[] values = new int[n];
                    for (int i = 0; i < n; i++) values[i] = random.nextInt();
                    return values;
                }

                @Variant("Insertion sort")
                public Object insertion(Object input) {
                    int[] a = ((int[]) input).clone();
                    for (int i = 1; i < a.length; i++) {
                        int v = a[i], j = i - 1;
                        while (j >= 0 && a[j] > v) { a[j + 1] = a[j]; j--; }
                        a[j + 1] = v;
                    }
                    return a;
                }

                static void mergeSort(int[] a, int[] tmp, int lo, int hi) {
                    if (hi - lo < 2) return;
                    int mid = (lo + hi) >>> 1;
                    mergeSort(a, tmp, lo, mid);
                    mergeSort(a, tmp, mid, hi);
                    merge(a, tmp, lo, mid, hi);
                }

                static void merge(int[] a, int[] tmp, int lo, int mid, int hi) {
                    int i = lo, j = mid, k = lo;
                    while (i < mid && j < hi) tmp[k++] = a[i] <= a[j] ? a[i++] : a[j++];
                    while (i < mid) tmp[k++] = a[i++];
                    while (j < hi) tmp[k++] = a[j++];
                    System.arraycopy(tmp, lo, a, lo, hi - lo);
                }

                @Variant("Merge sort")
                public Object mergeSort(Object input) {
                    int[] a = ((int[]) input).clone();
                    mergeSort(a, new int[a.length], 0, a.length);
                    return a;
                }

                @Variant("Arrays.sort (dual-pivot quicksort)")
                public Object library(Object input) {
                    int[] a = ((int[]) input).clone();
                    Arrays.sort(a);
                    return a;
                }

                @Variant(value = "Parallel merge sort", parallel = true)
                public Object parallelMergeSort(Object input, Parallel p) {
                    int[] a = ((int[]) input).clone();
                    int parts = p.threads();
                    int[] bounds = new int[parts + 1];
                    for (int i = 0; i <= parts; i++) bounds[i] = (int) ((long) a.length * i / parts);
                    int[] tmp = new int[a.length];
                    p.map(parts, i -> { mergeSort(a, tmp, bounds[i], bounds[i + 1]); return null; });
                    for (int width = 1; width < parts; width *= 2) {
                        for (int i = 0; i + width < parts; i += 2 * width) {
                            int hi = bounds[Math.min(i + 2 * width, parts)];
                            merge(a, tmp, bounds[i], bounds[i + width], hi);
                        }
                    }
                    return a;
                }
            }
            """;

    static List<Example> all() {
        return List.of(
                new Example("primes-main", "Count primes (any program with main)", "MAIN",
                        "An ordinary program: compiled, run, its output shown, and compared serially (one core), "
                                + "on all cores, on a worker and with three garbage collectors.",
                        PRIMES_MAIN, "", "3000000"),
                new Example("primes-benchmark", "Prime counting: four algorithms", "BENCHMARK",
                        "Trial division, a sieve, a parallel version and a map-reduce version that runs on the "
                                + "workers; compared at growing sizes.",
                        PRIMES_BENCHMARK, "", ""),
                new Example("sorting-benchmark", "Sorting: four algorithms", "BENCHMARK",
                        "Insertion sort (n²), merge sort and Arrays.sort (n log n) and a parallel merge sort.",
                        SORT_BENCHMARK, "", ""));
    }
}
