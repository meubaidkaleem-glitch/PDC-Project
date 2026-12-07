package org.districompute.distributed.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.districompute.core.execution.ExecutionMode;
import org.districompute.distributed.scheduler.Rejection;
import org.junit.jupiter.api.Test;

class RuntimeContextTest {

    @Test
    void copiesEveryList() {
        List<String> eligible = new ArrayList<>(List.of("w1"));
        List<Rejection> rejected = new ArrayList<>(List.of(new Rejection("w2", "busy")));
        List<ExecutionMode> modes = new ArrayList<>(List.of(ExecutionMode.values()[0]));
        List<String> notes = new ArrayList<>(List.of("n"));
        RuntimeContext ctx = new RuntimeContext(eligible, rejected, 8, 2, 5, null, null, 0, modes, notes);
        eligible.clear();
        rejected.clear();
        modes.clear();
        notes.clear();
        assertEquals(List.of("w1"), ctx.eligibleWorkers());
        assertEquals(1, ctx.ineligibleWorkers().size());
        assertEquals(1, ctx.executableModes().size());
        assertEquals(List.of("n"), ctx.notes());
        assertThrows(UnsupportedOperationException.class, () -> ctx.notes().add("x"));
    }

    @Test
    void allowsUnknownNetworkFigures() {
        RuntimeContext ctx = new RuntimeContext(List.of(), List.of(), 0, 0, 0, null, null, 0, List.of(), List.of());
        assertNull(ctx.transferBytesPerSecond());
        assertNull(ctx.latencyMillis());
    }

    @Test
    void rejectsNullLists() {
        assertThrows(NullPointerException.class,
                () -> new RuntimeContext(null, List.of(), 0, 0, 0, null, null, 0, List.of(), List.of()));
    }
}
