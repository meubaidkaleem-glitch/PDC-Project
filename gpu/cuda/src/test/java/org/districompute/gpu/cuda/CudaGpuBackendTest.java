package org.districompute.gpu.cuda;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.districompute.core.algorithm.AlgorithmId;
import org.districompute.core.registry.AlgorithmRegistry;
import org.districompute.core.resource.GpuBackend;
import org.districompute.core.resource.GpuStatus;
import org.junit.jupiter.api.Test;

/**
 * What holds on every machine, with or without an NVIDIA GPU: the backend is found by ServiceLoader, probing never
 * throws, an unavailable backend says why, and the algorithms it claims exist in Core. On a GPU machine the probe
 * also compiles and loads the kernels, so an available backend here means CUDA really works.
 */
class CudaGpuBackendTest {

    @Test
    void isDiscoveredByCore() {
        GpuStatus status = GpuStatus.detect(getClass().getClassLoader());
        boolean listed = status.available().stream().anyMatch(b -> b.name().equals(CudaGpuBackend.NAME))
                || status.unavailableReasons().stream().anyMatch(r -> r.startsWith(CudaGpuBackend.NAME + ": "));
        assertTrue(listed, status.summary());
    }

    @Test
    void probingNeverThrowsAndExplainsUnavailability() {
        CudaGpuBackend backend = new CudaGpuBackend();
        GpuBackend.Probe probe = backend.probe();
        assertSame(probe, backend.probe(), "probed once");
        if (probe.available()) {
            assertFalse(probe.devices().isEmpty());
            assertTrue(probe.devices().get(0).supportsDoublePrecision());
        } else {
            assertFalse(probe.reason().isBlank());
            assertThrows(IllegalStateException.class, () -> backend.execute(null, null, null));
        }
    }

    @Test
    void supportsExactlyItsAlgorithmsAndTheyAreCores() {
        CudaGpuBackend backend = new CudaGpuBackend();
        AlgorithmRegistry registry = AlgorithmRegistry.loadDefault();
        for (String id : CudaGpuBackend.ALGORITHMS) {
            assertTrue(registry.info(AlgorithmId.of(id)).isPresent(), id + " is a Core algorithm");
            assertTrue(backend.supports(AlgorithmId.of(id)));
        }
        assertFalse(backend.supports(AlgorithmId.of("sort.merge")));
        assertEquals(4, CudaGpuBackend.ALGORITHMS.size());
        // With a GPU, Core advertises GPU for exactly these algorithms.
        if (!registry.gpuStatus().available().isEmpty()) {
            List<String> gpu = registry.catalog().stream().filter(i -> i.capabilities().gpu())
                    .map(i -> i.descriptor().id().value()).sorted().toList();
            assertEquals(CudaGpuBackend.ALGORITHMS.stream().sorted().toList(), gpu);
        }
    }
}
