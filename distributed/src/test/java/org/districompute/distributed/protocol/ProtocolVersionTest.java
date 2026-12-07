package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ProtocolVersionTest {

    @Test
    void supportsTheCurrentVersion() {
        assertTrue(ProtocolVersion.isSupported(ProtocolVersion.CURRENT));
    }

    @Test
    void rejectsNull() {
        assertFalse(ProtocolVersion.isSupported(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.0", "0.2", "1.0", "1.1", "01.1", "0.1.0", "v0.1", "", "0.10000"})
    void rejectsOtherVersions(String version) {
        assertFalse(ProtocolVersion.isSupported(version));
    }
}
