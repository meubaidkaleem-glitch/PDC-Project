package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class GpuInfoTest {

    @Test
    void nullListsBecomeEmpty() {
        GpuInfo info = new GpuInfo(false, null, null);
        assertTrue(info.backends().isEmpty());
        assertTrue(info.unavailableReasons().isEmpty());
    }

    @Test
    void keepsBackends() {
        assertEquals(List.of("opencl"), new GpuInfo(true, List.of("opencl"), List.of()).backends());
    }

    @Test
    void limitsListSizes() {
        List<String> many = Collections.nCopies(17, "x");
        assertThrows(IllegalArgumentException.class, () -> new GpuInfo(true, many, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new GpuInfo(false, List.of(), many));
    }
}
