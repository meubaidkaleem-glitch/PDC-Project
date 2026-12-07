package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.task.TaskPriority;
import org.junit.jupiter.api.Test;

class TaskPayloadTest {

    @Test
    void priorityDefaultsToNormal() {
        assertEquals(TaskPriority.NORMAL, new TaskPayload(ProtocolFixtures.workUnit("t1", 0, 1), 10, null).priority());
    }

    @Test
    void timeoutMustBePositive() {
        assertThrows(IllegalArgumentException.class,
                () -> new TaskPayload(ProtocolFixtures.workUnit("t1", 0, 1), 0, null));
        assertThrows(NullPointerException.class, () -> new TaskPayload(null, 10, null));
    }

    @Test
    void mustMatchTheEnvelope() {
        assertDoesNotThrow(() -> ProtocolFixtures.envelope(MessageType.TASK,
                new TaskPayload(ProtocolFixtures.workUnit("t1", 0, 1), 10, TaskPriority.HIGH)));
        assertThrows(ProtocolException.class, () -> ProtocolFixtures.envelope(MessageType.TASK,
                new TaskPayload(ProtocolFixtures.workUnit("t2", 0, 1), 10, null)));
        assertThrows(ProtocolException.class, () -> ProtocolFixtures.envelope(MessageType.TASK,
                new TaskPayload(ProtocolFixtures.workUnit("t1", 0, 2), 10, null)));
    }
}
