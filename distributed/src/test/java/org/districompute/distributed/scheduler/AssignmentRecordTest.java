package org.districompute.distributed.scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AssignmentRecordTest {

    @Test
    void rejectionsAreCopied() {
        List<Rejection> rejected = new ArrayList<>(List.of(new Rejection("w2", "busy")));
        AssignmentRecord record = new AssignmentRecord(Instant.EPOCH, "t", "t/p0", "t/p0/a1", PolicyName.DYNAMIC,
                "w1", null, "why", 1, rejected, 5);
        rejected.clear();
        assertEquals(List.of(new Rejection("w2", "busy")), record.rejected());
        assertThrows(UnsupportedOperationException.class, () -> record.rejected().clear());
    }

    @Test
    void requiresARejectionList() {
        assertThrows(NullPointerException.class, () -> new AssignmentRecord(Instant.EPOCH, "t", "p", "a",
                PolicyName.DYNAMIC, "w", null, "", 0, null, 0));
    }
}
