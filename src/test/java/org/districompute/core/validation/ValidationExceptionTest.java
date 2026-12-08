package org.districompute.core.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.districompute.core.ErrorCode;
import org.junit.jupiter.api.Test;

class ValidationExceptionTest {

    @Test
    void summarisesEveryViolationInTheMessage() {
        ValidationException e = new ValidationException(List.of(
                new Violation("a", Violation.Codes.REQUIRED, "is required"),
                new Violation("b", Violation.Codes.TOO_LONG, "is too long")));
        assertEquals("Validation failed: a: is required; b: is too long", e.getMessage());
        assertEquals(ErrorCode.VALIDATION_FAILED, e.code());
        assertEquals(2, e.violations().size());
    }

    @Test
    void acceptsASingleViolation() {
        Violation v = Violation.ofParameter("n", Violation.Codes.BELOW_MINIMUM, "must be at least 1");
        ValidationException e = new ValidationException(v);
        assertEquals(List.of(v), e.violations());
        assertEquals("Validation failed: parameters.n: must be at least 1", e.getMessage());
    }

    @Test
    void needsAtLeastOneViolation() {
        assertThrows(IllegalArgumentException.class, () -> new ValidationException(List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ValidationException((List<Violation>) null));
    }
}
