package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class AttemptRefTest {

    @Test
    void parsesTheAttemptNumber() {
        assertEquals(3, new AttemptRef("e1", "t1", "t1/p0", "t1/p0/a3").attempt());
    }

    @Test
    void mismatchedIdsGiveMinusOne() {
        assertEquals(-1, new AttemptRef(null, "t1", "t1/p0", "t1/p1/a1").attempt());
        assertEquals(-1, new AttemptRef(null, "t1", "t1/p0", "t1/p0/a0").attempt());
    }

    @Test
    void experimentIdIsOptional() {
        assertNull(new AttemptRef(null, "t", "t/p0", "t/p0/a1").experimentId());
    }

    @Test
    void requiresTaskPartitionAndAttempt() {
        assertThrows(NullPointerException.class, () -> new AttemptRef("e", null, "p", "a"));
        assertThrows(NullPointerException.class, () -> new AttemptRef("e", "t", null, "a"));
        assertThrows(NullPointerException.class, () -> new AttemptRef("e", "t", "p", null));
    }
}
