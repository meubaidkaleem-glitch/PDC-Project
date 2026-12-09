package org.districompute.program.core;

import java.util.List;
import org.districompute.core.algorithm.ComputeAlgorithm;
import org.districompute.core.registry.AlgorithmProvider;

/**
 * Registers {@code program.main} and {@code program.variant} with Core, but only in a process that allows user
 * programs: the application sets {@code districompute.programs.enabled=true} at start-up, and a remote worker opts
 * in with the environment variable {@code DISTRICOMPUTE_ALLOW_USER_PROGRAMS=1} (or the same system property). A
 * worker that does not allow them does not offer the algorithms, so the coordinator never sends it a program.
 */
public final class ProgramProvider implements AlgorithmProvider {

    /** System property that enables the algorithms in this process. */
    public static final String PROPERTY = "districompute.programs.enabled";
    /** Environment variable that enables them on a worker. */
    public static final String ENVIRONMENT = "DISTRICOMPUTE_ALLOW_USER_PROGRAMS";

    /**
     * Whether this process runs user programs.
     *
     * @return {@code true} if enabled by the property or the environment
     */
    public static boolean allowed() {
        return Boolean.getBoolean(PROPERTY) || "1".equals(System.getenv(ENVIRONMENT))
                || "true".equalsIgnoreCase(System.getenv(ENVIRONMENT));
    }

    /** Refuses to run a program in a process that does not allow it. */
    static void requireAllowed() {
        if (!allowed()) {
            throw new IllegalStateException("This node does not run user programs (start it with "
                    + ENVIRONMENT + "=1)");
        }
    }

    @Override
    public List<ComputeAlgorithm<?, ?>> algorithms() {
        return allowed() ? List.of(new ProgramMainAlgorithm(), new ProgramVariantAlgorithm()) : List.of();
    }
}
