package org.districompute.distributed.monitoring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class EventIdsTest {

    @Test
    void noneHasNoIds() {
        assertEquals(new EventIds(null, null, null, null, null), EventIds.NONE);
    }

    @Test
    void workerSetsOnlyTheWorkerId() {
        EventIds ids = EventIds.worker("w1");
        assertEquals("w1", ids.workerId());
        assertNull(ids.experimentId());
        assertNull(ids.taskId());
        assertNull(ids.partitionId());
        assertNull(ids.attemptId());
    }
}
