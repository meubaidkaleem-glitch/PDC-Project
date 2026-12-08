package org.districompute.core.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ViolationTest {

    @Test
    void ofParameterPrefixesTheField() {
        Violation v = Violation.ofParameter("size", Violation.Codes.ABOVE_MAXIMUM, "too big");
        assertEquals("parameters.size", v.field());
        assertEquals("ABOVE_MAXIMUM", v.code());
        assertEquals("too big", v.message());
    }

    @Test
    void rejectsNullComponents() {
        assertThrows(NullPointerException.class, () -> new Violation(null, "c", "m"));
        assertThrows(NullPointerException.class, () -> new Violation("f", null, "m"));
        assertThrows(NullPointerException.class, () -> new Violation("f", "c", null));
    }

    @Test
    void codesMatchTheirNames() {
        assertEquals("REQUIRED", Violation.Codes.REQUIRED);
        assertEquals("DIMENSION_MISMATCH", Violation.Codes.DIMENSION_MISMATCH);
        assertEquals("MALFORMED_DOCUMENT", Violation.Codes.MALFORMED_DOCUMENT);
    }
}
