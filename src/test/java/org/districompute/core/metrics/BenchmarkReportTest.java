package org.districompute.core.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.districompute.core.DistriComputeException;
import org.districompute.core.algorithm.AlgorithmRef;
import org.districompute.core.execution.ExecutionMode;
import org.districompute.core.partition.PartitioningOptions;
import org.districompute.core.serialization.SchemaVersion;
import org.junit.jupiter.api.Test;

class BenchmarkReportTest {

    static BenchmarkReport.CaseResult caseResult(List<Long> samples, double throughput) {
        return new BenchmarkReport.CaseResult("seq", 0, AlgorithmRef.of("primes.count", "1.0.0"), Map.of("n", 10),
                ExecutionMode.SEQUENTIAL_CPU, 1, PartitioningOptions.defaults(), 1, 100, "op", samples,
                null, null, null, null, null, null, null, 0, throughput, null, null, null, List.of());
    }

    @Test
    void caseResultNormalisesAndCopies() {
        List<Long> samples = new ArrayList<>(List.of(5L, 6L));
        BenchmarkReport.CaseResult c = caseResult(samples, 1.0);
        samples.add(7L);
        assertEquals(List.of(5L, 6L), c.executionNanosSamples());
        assertEquals(10L, c.parameters().get("n"));
    }

    @Test
    void reportCopiesCases() {
        List<BenchmarkReport.CaseResult> cases = new ArrayList<>(List.of(caseResult(List.of(1L), 1)));
        BenchmarkReport report = new BenchmarkReport(SchemaVersion.CURRENT, "suite", "", Instant.EPOCH,
                Instant.EPOCH, EnvironmentInfo.capture(), 2, 0, 1, cases);
        cases.clear();
        assertEquals(1, report.cases().size());
    }

    @Test
    void reportNeedsEnvironmentAndSchema() {
        assertThrows(NullPointerException.class, () -> new BenchmarkReport(SchemaVersion.CURRENT, "s", "",
                Instant.EPOCH, Instant.EPOCH, null, 1, 0, 1, List.of()));
        assertThrows(DistriComputeException.class, () -> new BenchmarkReport("3.0", "s", "", Instant.EPOCH,
                Instant.EPOCH, EnvironmentInfo.capture(), 1, 0, 1, List.of()));
    }
}
