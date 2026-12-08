package org.districompute.plugins.collatz;

import java.util.List;
import org.districompute.core.algorithm.ComputeAlgorithm;
import org.districompute.core.registry.AlgorithmProvider;

/** Registers this plug-in's algorithms with Core (found through {@code META-INF/services}). */
public final class CollatzProvider implements AlgorithmProvider {

    @Override
    public List<ComputeAlgorithm<?, ?>> algorithms() {
        return List.of(new LongestCollatzChainAlgorithm());
    }
}
