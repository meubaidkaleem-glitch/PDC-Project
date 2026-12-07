package org.districompute.core.scheduling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.districompute.core.algorithm.AlgorithmId;
import org.districompute.core.algorithm.AlgorithmRef;
import org.districompute.core.execution.ExecutionMode;
import org.districompute.core.metrics.BenchmarkReport;
import org.districompute.core.metrics.EnvironmentInfo;
import org.districompute.core.partition.PartitioningOptions;
import org.districompute.core.serialization.SchemaVersion;
import org.junit.jupiter.api.Test;

class CalibrationTest {

    private static BenchmarkReport.CaseResult caseResult(ExecutionMode mode, int threads, double throughput) {
        return new BenchmarkReport.CaseResult("c", 0, AlgorithmRef.of("primes.count", "1.0.0"), Map.of(), mode,
                threads, PartitioningOptions.defaults(), 1, 5000, "op", List.of(1L), null, null, null, null, null,
                null, null, 0, throughput, null, null, null, List.of());
    }

    @Test
    void fromReportKeepsCasesWithThroughput() {
        BenchmarkReport report = new BenchmarkReport(SchemaVersion.CURRENT, "s", "", Instant.EPOCH, Instant.EPOCH,
                EnvironmentInfo.capture(), 4, 0, 1, List.of(
                        caseResult(ExecutionMode.SEQUENTIAL_CPU, 1, 1e6),
                        caseResult(ExecutionMode.MULTITHREADED_CPU, 4, 0),
                        caseResult(ExecutionMode.MULTITHREADED_CPU, 4, 3e6)));
        List<Calibration> calibrations = Calibration.fromReport(report);
        assertEquals(2, calibrations.size());
        Calibration mt = calibrations.get(1);
        assertEquals(AlgorithmId.of("primes.count"), mt.algorithm());
        assertEquals(ExecutionMode.MULTITHREADED_CPU, mt.mode());
        assertEquals(4, mt.threads());
        assertEquals(3e6, mt.operationsPerSecond());
        assertEquals(5000, mt.problemOperations());
    }

    @Test
    void validatesThreadsAndThroughput() {
        AlgorithmId id = AlgorithmId.of("primes.count");
        assertThrows(IllegalArgumentException.class,
                () -> new Calibration(id, ExecutionMode.SEQUENTIAL_CPU, 0, 1, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new Calibration(id, ExecutionMode.SEQUENTIAL_CPU, 1, 0, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new Calibration(id, ExecutionMode.SEQUENTIAL_CPU, 1, Double.NaN, 1));
        assertThrows(NullPointerException.class, () -> new Calibration(null, ExecutionMode.SEQUENTIAL_CPU, 1, 1, 1));
    }
}
