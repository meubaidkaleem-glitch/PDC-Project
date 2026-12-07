package org.districompute.distributed.registry;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WorkerStatusTest {

    @Test
    void onlyDisconnectedWorkersAreNotConnected() {
        for (WorkerStatus status : WorkerStatus.values()) {
            if (status == WorkerStatus.DISCONNECTED) {
                assertFalse(status.isConnected());
            } else {
                assertTrue(status.isConnected(), status.name());
            }
        }
    }
}
