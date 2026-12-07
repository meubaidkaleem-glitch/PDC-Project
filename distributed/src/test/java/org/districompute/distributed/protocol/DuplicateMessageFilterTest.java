package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DuplicateMessageFilterTest {

    @Test
    void reportsRepeats() {
        DuplicateMessageFilter filter = new DuplicateMessageFilter(10);
        assertTrue(filter.firstSeen("a"));
        assertTrue(filter.firstSeen("b"));
        assertFalse(filter.firstSeen("a"));
    }

    @Test
    void forgetsTheOldestIdsBeyondCapacity() {
        DuplicateMessageFilter filter = new DuplicateMessageFilter(2);
        filter.firstSeen("a");
        filter.firstSeen("b");
        filter.firstSeen("c");
        assertTrue(filter.firstSeen("a"));
        assertFalse(filter.firstSeen("c"));
    }

    @Test
    void needsAPositiveCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new DuplicateMessageFilter(0));
    }
}
