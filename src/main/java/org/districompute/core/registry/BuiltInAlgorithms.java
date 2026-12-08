package org.districompute.core.registry;

import java.util.List;
import org.districompute.core.algorithm.ComputeAlgorithm;
import org.districompute.core.algorithm.data.DescriptiveStatisticsAlgorithm;
import org.districompute.core.algorithm.data.FilterAlgorithm;
import org.districompute.core.algorithm.image.FilterImageAlgorithm;
import org.districompute.core.algorithm.image.MandelbrotAlgorithm;
import org.districompute.core.algorithm.matrix.MatrixAddAlgorithm;
import org.districompute.core.algorithm.matrix.MatrixMultiplyAlgorithm;
import org.districompute.core.algorithm.numeric.MonteCarloPiAlgorithm;
import org.districompute.core.algorithm.numeric.NumericIntegrationAlgorithm;
import org.districompute.core.algorithm.numeric.PolynomialEvaluationAlgorithm;
import org.districompute.core.algorithm.numeric.RootFindingAlgorithm;
import org.districompute.core.algorithm.primes.PrimeCountingAlgorithm;
import org.districompute.core.algorithm.simulation.HeatDiffusionAlgorithm;
import org.districompute.core.algorithm.simulation.NBodyAlgorithm;
import org.districompute.core.algorithm.sort.InsertionSortAlgorithm;
import org.districompute.core.algorithm.sort.MergeSortAlgorithm;

/**
 * Provider of the algorithms that ship with DistriCompute-Core. It is registered in
 * {@code META-INF/services/org.districompute.core.registry.AlgorithmProvider}.
 */
public final class BuiltInAlgorithms implements AlgorithmProvider {

    @Override
    public List<ComputeAlgorithm<?, ?>> algorithms() {
        return List.of(new PrimeCountingAlgorithm(), new MergeSortAlgorithm(), new MatrixAddAlgorithm(),
                new MatrixMultiplyAlgorithm(), new NumericIntegrationAlgorithm(), new PolynomialEvaluationAlgorithm(),
                new RootFindingAlgorithm(), new MonteCarloPiAlgorithm(), new DescriptiveStatisticsAlgorithm(),
                new FilterAlgorithm(), new MandelbrotAlgorithm(), new FilterImageAlgorithm(),
                new InsertionSortAlgorithm(), new HeatDiffusionAlgorithm(), new NBodyAlgorithm());
    }
}
