package org.districompute.core.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.districompute.core.CoreVersion;
import org.junit.jupiter.api.Test;

class EnvironmentInfoTest {

    @Test
    void captureDescribesTheRunningJvm() {
        EnvironmentInfo info = EnvironmentInfo.capture();
        assertEquals(CoreVersion.version(), info.coreVersion());
        assertEquals(System.getProperty("java.version"), info.javaVersion());
        assertEquals(Runtime.getRuntime().availableProcessors(), info.availableProcessors());
        assertNotNull(info.cpuModel());
        assertNotNull(info.capturedAt());
    }

    @Test
    void jvmOptionsLeaveOutPaths() {
        for (String option : EnvironmentInfo.capture().jvmOptions()) {
            assertFalse(option.contains("/") || option.contains("\\"), option);
        }
    }

    @Test
    void jvmOptionsAreCopied() {
        List<String> options = new ArrayList<>(List.of("-Xmx1g"));
        EnvironmentInfo info = new EnvironmentInfo("1", "21", "v", "vm", "1", "os", "1", "x64", 1, 1, 1, "cpu",
                options, Instant.EPOCH);
        options.add("-Xss1m");
        assertEquals(List.of("-Xmx1g"), info.jvmOptions());
    }

    @Test
    void requiresVersionAndTime() {
        assertThrows(NullPointerException.class, () -> new EnvironmentInfo(null, "21", "v", "vm", "1", "os", "1",
                "x64", 1, 1, 1, "cpu", List.of(), Instant.EPOCH));
        assertThrows(NullPointerException.class, () -> new EnvironmentInfo("1", "21", "v", "vm", "1", "os", "1",
                "x64", 1, 1, 1, "cpu", List.of(), null));
    }
}
