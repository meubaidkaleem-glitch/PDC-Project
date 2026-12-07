package org.districompute.core.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.districompute.core.DistriComputeException;
import org.districompute.core.serialization.SchemaVersion;
import org.junit.jupiter.api.Test;

class ResourceSnapshotTest {

    @Test
    void localOnlyDescribesThisJvm() {
        ResourceSnapshot snapshot = ResourceSnapshot.localOnly();
        assertEquals(SchemaVersion.CURRENT, snapshot.schemaVersion());
        assertEquals("local", snapshot.local().nodeId());
        assertEquals(Runtime.getRuntime().availableProcessors(), snapshot.local().cpuCores());
        assertTrue(snapshot.workers().isEmpty());
        assertTrue(snapshot.gpuDevices().isEmpty());
        assertNull(snapshot.network());
    }

    @Test
    void nullListsBecomeEmpty() {
        ResourceSnapshot snapshot = new ResourceSnapshot(SchemaVersion.CURRENT, Instant.EPOCH,
                new ResourceSnapshot.Node("n", 1, 0), null, null, null);
        assertTrue(snapshot.workers().isEmpty());
        assertTrue(snapshot.gpuDevices().isEmpty());
    }

    @Test
    void rejectsIncompatibleSchema() {
        assertThrows(DistriComputeException.class, () -> new ResourceSnapshot("9.9", Instant.EPOCH,
                new ResourceSnapshot.Node("n", 1, 0), null, null, null));
    }

    @Test
    void validatesNodesAndNetwork() {
        assertThrows(IllegalArgumentException.class, () -> new ResourceSnapshot.Node("n", 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new ResourceSnapshot.Node("n", 1, -1));
        assertThrows(IllegalArgumentException.class, () -> new ResourceSnapshot.Network(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new ResourceSnapshot.Network(1, -1));
        assertEquals(0.0, new ResourceSnapshot.Network(1e9, 0).latencyMillis());
    }
}
