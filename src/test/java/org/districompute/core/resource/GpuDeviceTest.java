package org.districompute.core.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GpuDeviceTest {

    @Test
    void holdsDeviceProperties() {
        GpuDevice device = new GpuDevice("RTX", "NVIDIA", "OpenCL", 8L << 30, 46, true);
        assertEquals("RTX", device.name());
        assertEquals(8L << 30, device.globalMemoryBytes());
        assertEquals(46, device.computeUnits());
        assertTrue(device.supportsDoublePrecision());
    }

    @Test
    void requiresNameVendorAndApi() {
        assertThrows(NullPointerException.class, () -> new GpuDevice(null, "v", "a", 0, 0, false));
        assertThrows(NullPointerException.class, () -> new GpuDevice("n", null, "a", 0, 0, false));
        assertThrows(NullPointerException.class, () -> new GpuDevice("n", "v", null, 0, 0, false));
    }
}
