package org.districompute.core.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import org.junit.jupiter.api.Test;

class EngineConfigTest {

    @Test
    void defaultsUseEveryProcessor() {
        EngineConfig config = EngineConfig.defaults();
        assertEquals(Runtime.getRuntime().availableProcessors(), config.maxThreads());
        assertEquals(1, config.maxConcurrentTasks());
        assertEquals(0.8, config.memoryHeadroom());
        assertEquals(100, config.progressIntervalMillis());
    }

    @Test
    void withersChangeOneField() {
        EngineConfig base = EngineConfig.defaults();
        EngineConfig changed = base.withMaxThreads(3).withMaxConcurrentTasks(2).withProgressIntervalMillis(0);
        assertEquals(3, changed.maxThreads());
        assertEquals(2, changed.maxConcurrentTasks());
        assertEquals(0, changed.progressIntervalMillis());
        assertEquals(base.memoryHeadroom(), changed.memoryHeadroom());
        assertEquals(base.clock(), changed.clock());
    }

    @Test
    void rejectsInvalidValues() {
        Clock clock = Clock.systemUTC();
        assertThrows(IllegalArgumentException.class, () -> new EngineConfig(0, 1, 0.5, 0, clock));
        assertThrows(IllegalArgumentException.class, () -> new EngineConfig(1, 0, 0.5, 0, clock));
        assertThrows(IllegalArgumentException.class, () -> new EngineConfig(1, 1, 0, 0, clock));
        assertThrows(IllegalArgumentException.class, () -> new EngineConfig(1, 1, 1.01, 0, clock));
        assertThrows(IllegalArgumentException.class, () -> new EngineConfig(1, 1, Double.NaN, 0, clock));
        assertThrows(IllegalArgumentException.class, () -> new EngineConfig(1, 1, 0.5, -1, clock));
        assertThrows(NullPointerException.class, () -> new EngineConfig(1, 1, 0.5, 0, null));
    }

    @Test
    void fullHeadroomIsAllowed() {
        assertEquals(1.0, new EngineConfig(1, 1, 1.0, 0, Clock.systemUTC()).memoryHeadroom());
    }
}
