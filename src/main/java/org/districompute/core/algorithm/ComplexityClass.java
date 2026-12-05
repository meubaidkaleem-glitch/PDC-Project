package org.districompute.core.algorithm;

/**
 * Asymptotic growth classes used to declare an algorithm's time and space complexity in a form that can be
 * compared with measurements. Each class has a growth function {@link #growth(double)} of the problem size
 * {@code n}; a measured series {@code y(n)} follows the class when {@code y(n) ≈ c · growth(n)} for one constant
 * {@code c}.
 *
 * <p>The classes are ordered from slowest to fastest growth.
 */
public enum ComplexityClass {
    /** {@code O(1)}: independent of the problem size. */
    CONSTANT("O(1)") {
        @Override
        public double growth(double n) {
            return 1;
        }
    },
    /** {@code O(log n)}. */
    LOGARITHMIC("O(log n)") {
        @Override
        public double growth(double n) {
            return log2(n);
        }
    },
    /** {@code O(√n)}. */
    SQUARE_ROOT("O(√n)") {
        @Override
        public double growth(double n) {
            return Math.sqrt(n);
        }
    },
    /** {@code O(n)}. */
    LINEAR("O(n)") {
        @Override
        public double growth(double n) {
            return n;
        }
    },
    /** {@code O(n log log n)}, for example the sieve of Eratosthenes. */
    N_LOG_LOG_N("O(n log log n)") {
        @Override
        public double growth(double n) {
            return n * log2(log2(n));
        }
    },
    /** {@code O(n log n)}. */
    N_LOG_N("O(n log n)") {
        @Override
        public double growth(double n) {
            return n * log2(n);
        }
    },
    /** {@code O(n√n)}. */
    N_SQRT_N("O(n√n)") {
        @Override
        public double growth(double n) {
            return n * Math.sqrt(n);
        }
    },
    /** {@code O(n²)}. */
    QUADRATIC("O(n²)") {
        @Override
        public double growth(double n) {
            return n * n;
        }
    },
    /** {@code O(n³)}. */
    CUBIC("O(n³)") {
        @Override
        public double growth(double n) {
            return n * n * n;
        }
    };

    private final String notation;

    ComplexityClass(String notation) {
        this.notation = notation;
    }

    /**
     * Big-O notation of the class, in terms of {@code n}.
     *
     * @return for example {@code "O(n log n)"}
     */
    public String notation() {
        return notation;
    }

    /**
     * The growth function. Logarithms are clamped so that the function is positive for every {@code n ≥ 1}.
     *
     * @param n problem size, at least 1
     * @return the value of the growth function at {@code n}
     */
    public abstract double growth(double n);

    private static double log2(double n) {
        return Math.max(1.0, Math.log(n) / Math.log(2));
    }
}
