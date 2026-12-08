package org.districompute.core.serialization;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.core.DistriComputeException;
import org.districompute.core.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SchemaVersionTest {

    @Test
    void acceptsTheCurrentVersion() {
        assertEquals(SchemaVersion.CURRENT, SchemaVersion.requireCompatible(SchemaVersion.CURRENT));
    }

    @Test
    void rejectsAMissingVersion() {
        DistriComputeException e = assertThrows(DistriComputeException.class,
                () -> SchemaVersion.requireCompatible(null));
        assertEquals(ErrorCode.UNSUPPORTED_SCHEMA_VERSION, e.code());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "0.1.0", "01.1", "0.01", "v0.1", "", "0.12345"})
    void rejectsMalformedVersions(String version) {
        assertThrows(DistriComputeException.class, () -> SchemaVersion.requireCompatible(version));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.0", "0.2", "1.0", "1.1"})
    void preReleaseMajorZeroNeedsAnExactMinor(String version) {
        assertThrows(DistriComputeException.class, () -> SchemaVersion.requireCompatible(version));
    }
}
