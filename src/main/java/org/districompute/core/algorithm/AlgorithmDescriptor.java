package org.districompute.core.algorithm;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Static description of an algorithm, published in the catalog for discovery.
 *
 * @param id permanent identifier
 * @param version contract version
 * @param displayName human-readable name
 * @param description what the algorithm computes
 * @param category workload family
 * @param parameters parameter schema, in display order
 * @param resultType short name of the result type, for example {@code "matrix"} or {@code "count"}
 * @param verificationMethod how results are verified, in plain words
 * @param limitations known limitations and constraints, in plain words
 * @param complexity declared time and space complexity in terms of one problem size, or {@code null} when the
 *        algorithm declares none (it then cannot take part in a size study)
 */
public record AlgorithmDescriptor(
        AlgorithmId id,
        AlgorithmVersion version,
        String displayName,
        String description,
        AlgorithmCategory category,
        List<ParameterSpec> parameters,
        String resultType,
        String verificationMethod,
        List<String> limitations,
        Complexity complexity) {

    /** Validates the components. */
    public AlgorithmDescriptor {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(version, "version");
        requireText("displayName", displayName);
        requireText("description", description);
        Objects.requireNonNull(category, "category");
        parameters = List.copyOf(parameters);
        Set<String> names = new HashSet<>();
        for (ParameterSpec parameter : parameters) {
            if (!names.add(parameter.name())) {
                throw new IllegalArgumentException("Duplicate parameter '" + parameter.name() + "' in " + id);
            }
        }
        requireText("resultType", resultType);
        requireText("verificationMethod", verificationMethod);
        limitations = limitations == null ? List.of() : List.copyOf(limitations);
        if (complexity != null) {
            for (String name : complexity.sizeParameters()) {
                ParameterSpec spec = parameters.stream().filter(p -> p.name().equals(name)).findFirst()
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Size parameter '" + name + "' is not a parameter of " + id));
                if (spec.type() != ParameterType.INTEGER) {
                    throw new IllegalArgumentException("Size parameter '" + name + "' of " + id + " is not an integer");
                }
            }
        }
    }

    /**
     * A descriptor without a declared complexity.
     *
     * @param id permanent identifier
     * @param version contract version
     * @param displayName human-readable name
     * @param description what the algorithm computes
     * @param category workload family
     * @param parameters parameter schema, in display order
     * @param resultType short name of the result type
     * @param verificationMethod how results are verified
     * @param limitations known limitations
     */
    public AlgorithmDescriptor(AlgorithmId id, AlgorithmVersion version, String displayName, String description,
            AlgorithmCategory category, List<ParameterSpec> parameters, String resultType, String verificationMethod,
            List<String> limitations) {
        this(id, version, displayName, description, category, parameters, resultType, verificationMethod,
                limitations, null);
    }

    /**
     * This descriptor with a declared complexity.
     *
     * @param declared the complexity
     * @return a copy with {@code complexity} set
     */
    public AlgorithmDescriptor withComplexity(Complexity declared) {
        return new AlgorithmDescriptor(id, version, displayName, description, category, parameters, resultType,
                verificationMethod, limitations, declared);
    }

    /**
     * Returns a reference to exactly this algorithm version.
     *
     * @return the reference
     */
    public AlgorithmRef ref() {
        return new AlgorithmRef(id, version);
    }

    private static void requireText(String field, String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }
}
