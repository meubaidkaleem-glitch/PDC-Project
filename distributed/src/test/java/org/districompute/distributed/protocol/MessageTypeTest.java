package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MessageTypeTest {

    @Test
    void directionsDecideWhoMaySend() {
        assertTrue(MessageType.REGISTER.canBeSentBy(MessageType.Role.WORKER));
        assertFalse(MessageType.REGISTER.canBeSentBy(MessageType.Role.COORDINATOR));
        assertTrue(MessageType.TASK.canBeSentBy(MessageType.Role.COORDINATOR));
        assertFalse(MessageType.TASK.canBeSentBy(MessageType.Role.WORKER));
        assertTrue(MessageType.ERROR.canBeSentBy(MessageType.Role.WORKER));
        assertTrue(MessageType.SHUTDOWN.canBeSentBy(MessageType.Role.COORDINATOR));
    }

    @Test
    void payloadClassesMatch() {
        assertEquals(RegisterPayload.class, MessageType.REGISTER.payloadClass());
        assertEquals(ResultPayload.class, MessageType.RESULT.payloadClass());
        assertEquals(HeartbeatPayload.class, MessageType.HEARTBEAT.payloadClass());
    }

    @Test
    void scopes() {
        assertEquals(MessageType.Scope.CONNECTION, MessageType.HEARTBEAT.scope());
        assertEquals(MessageType.Scope.ATTEMPT, MessageType.RESULT.scope());
        assertEquals(MessageType.Scope.OPTIONAL_ATTEMPT, MessageType.ERROR.scope());
    }

    @Test
    void everyTypeHasADistinctPayload() {
        assertEquals(MessageType.values().length, java.util.Arrays.stream(MessageType.values())
                .map(MessageType::payloadClass).distinct().count());
    }
}
