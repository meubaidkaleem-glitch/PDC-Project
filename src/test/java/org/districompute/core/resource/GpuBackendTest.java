package org.districompute.core.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class GpuBackendTest {

    @Test
    void unavailableProbeHasNoDevices() {
        GpuBackend.Probe probe = GpuBackend.Probe.unavailable("no OpenCL runtime");
        assertFalse(probe.available());
        assertTrue(probe.devices().isEmpty());
        assertEquals("no OpenCL runtime", probe.reason());
    }

    @Test
    void nullReasonBecomesEmpty() {
        assertEquals("", new GpuBackend.Probe(true, List.of(), null).reason());
    }

    @Test
    void devicesAreCopied() {
        List<GpuDevice> devices = new ArrayList<>(List.of(new GpuDevice("d", "v", "OpenCL", 1, 1, true)));
        GpuBackend.Probe probe = new GpuBackend.Probe(true, devices, "ok");
        devices.clear();
        assertEquals(1, probe.devices().size());
        assertThrows(UnsupportedOperationException.class, () -> probe.devices().clear());
    }
}
