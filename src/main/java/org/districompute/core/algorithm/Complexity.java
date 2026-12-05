package org.districompute.core.algorithm;

import java.util.List;
import java.util.Objects;

/**
 * Declared asymptotic cost of an algorithm in terms of one problem size {@code n}, so that it can be compared with
 * measurements taken at several sizes.
 *
 * <p>A size study sets every parameter in {@link #sizeParameters()} to {@code n} and leaves the other parameters at
 * their defaults. Time is the computation's running time; space is the memory the computation itself allocates
 * (its output and working memory), not counting the input, which is prepared before the computation starts.
 *
 * @param sizeDescription what {@code n} is, in plain words, for example {@code "number of elements"}
 * @param sizeParameters the parameters that are set to {@code n}; each must be an integer parameter of the
 *        algorithm, and at least one is required
 * @param time growth of the running time
 * @param space growth of the memory allocated by the computation
 * @param note assumptions behind the classes, for example what is held fixed; may be empty
 * @param suggestedSizes increasing sizes that a study uses by default: large enough to be measured, small enough
 *        to run in seconds on one core
 */
public record Complexity(
        String sizeDescription,
        List<String> sizeParameters,
        ComplexityClass time,
        ComplexityClass space,
        String note,
        List<Long> suggestedSizes) {

    /** Validates the components. */
    public Complexity {
        if (sizeDescription == null || sizeDescription.isBlank()) {
            throw new IllegalArgumentException("sizeDescription must not be blank");
        }
        sizeParameters = List.copyOf(sizeParameters);
        if (sizeParameters.isEmpty()) {
            throw new IllegalArgumentException("At least one size parameter is required");
        }
        Objects.requireNonNull(time, "time");
        Objects.requireNonNull(space, "space");
        note = note == null ? "" : note;
        suggestedSizes = List.copyOf(suggestedSizes);
        if (suggestedSizes.size() < 3) {
            throw new IllegalArgumentException("At least three suggested sizes are required");
        }
        for (int i = 0; i < suggestedSizes.size(); i++) {
            if (suggestedSizes.get(i) < 1 || i > 0 && suggestedSizes.get(i) <= suggestedSizes.get(i - 1)) {
                throw new IllegalArgumentException("Suggested sizes must be positive and increasing");
            }
        }
    }

    /**
     * Complexity whose size is one parameter.
     *
     * @param sizeDescription what {@code n} is
     * @param sizeParameter the parameter set to {@code n}
     * @param time growth of the running time
     * @param space growth of the allocated memory
     * @param note assumptions, may be empty
     * @param suggestedSizes default sizes of a study
     * @return the complexity
     */
    public static Complexity of(String sizeDescription, String sizeParameter, ComplexityClass time,
            ComplexityClass space, String note, Long... suggestedSizes) {
        return new Complexity(sizeDescription, List.of(sizeParameter), time, space, note, List.of(suggestedSizes));
    }
}
