package org.districompute.core.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.districompute.core.algorithm.AlgorithmRef;
import org.districompute.core.execution.ExecutionMode;
import org.districompute.core.partition.PartitioningOptions;
import org.districompute.core.serialization.SchemaVersion;
import org.junit.jupiter.api.Test;

class BenchmarkReportsTest {

    private static BenchmarkReport.CaseResult result(String label, ExecutionMode mode, int threads, Double speedup) {
        SampleStatistics stats = SampleStatistics.of(new long[] {2_000_000, 4_000_000, 3_000_000});
        return new BenchmarkReport.CaseResult(label, 0, AlgorithmRef.of("primes.count", "1.0.0"), Map.of("n", 10),
                mode, threads, PartitioningOptions.defaults(), threads, 100, "op", List.of(1L), stats, stats, stats,
                stats, stats, null, null, 0, 12345.678, speedup, speedup == null ? null : speedup / threads, null,
                List.of("sha256:x"));
    }

    private static BenchmarkReport report() {
        return new BenchmarkReport(SchemaVersion.CURRENT, "demo", "A demo suite", Instant.EPOCH, Instant.EPOCH,
                EnvironmentInfo.capture(), 4, 1, 3, List.of(
                        result("seq \"base\"", ExecutionMode.SEQUENTIAL_CPU, 1, null),
                        result("mt4", ExecutionMode.MULTITHREADED_CPU, 4, 3.2)));
    }

    @Test
    void csvHasAHeaderAndOneLinePerCase() {
        String[] lines = BenchmarkReports.toCsv(report()).split("\n");
        assertEquals(3, lines.length);
        assertTrue(lines[0].startsWith("label,parameterSet,algorithm"));
        assertTrue(lines[1].startsWith("\"seq \"\"base\"\"\",0,primes.count,1.0.0,SEQUENTIAL_CPU,1,1,3,3.000,"),
                lines[1]);
        assertTrue(lines[2].contains(",3.200,0.8000,1"), lines[2]);
    }

    @Test
    void csvLeavesOptionalColumnsEmpty() {
        String seqLine = BenchmarkReports.toCsv(report()).split("\n")[1];
        assertTrue(seqLine.endsWith(",0,1.235e+04,,,1"), seqLine);
    }

    @Test
    void markdownDescribesEnvironmentAndCases() {
        String md = BenchmarkReports.toMarkdown(report());
        assertTrue(md.startsWith("# Benchmark report: demo\n\nA demo suite"));
        assertTrue(md.contains("| Runs per case | 1 warm-up + 3 measured |"));
        assertTrue(md.contains("| baseline |"));
        assertTrue(md.contains("| 3.200 | 0.8000 |"));
        assertTrue(md.contains("* set 0: `primes.count@1.0.0` {n=10}"));
    }
}
