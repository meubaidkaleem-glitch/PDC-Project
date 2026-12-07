package org.districompute.app.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.districompute.app.api.ApiException.FieldViolation;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ApiExceptionTest {

    @Test
    void notFoundNamesTheMissingThing() {
        ApiException e = ApiException.notFound("Experiment", 42);
        assertEquals(HttpStatus.NOT_FOUND, e.status());
        assertEquals("NOT_FOUND", e.code());
        assertEquals("Experiment 42 does not exist", e.getMessage());
        assertTrue(e.violations().isEmpty());
    }

    @Test
    void factoriesMapToTheirStatusAndCode() {
        assertEquals(HttpStatus.BAD_REQUEST, ApiException.badRequest("BAD", "m").status());
        assertEquals("BAD", ApiException.badRequest("BAD", "m").code());
        assertEquals(HttpStatus.CONFLICT, ApiException.conflict("DUP", "m").status());
        assertEquals("FORBIDDEN", ApiException.forbidden("m").code());
        assertEquals(HttpStatus.FORBIDDEN, ApiException.forbidden("m").status());
        assertEquals("RATE_LIMITED", ApiException.tooManyRequests("m").code());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ApiException.tooManyRequests("m").status());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ApiException.unavailable("DOWN", "m").status());
    }

    @Test
    void invalidCarriesACopyOfTheViolations() {
        List<FieldViolation> violations = new ArrayList<>(List.of(new FieldViolation("name", "NotBlank", "empty")));
        ApiException e = ApiException.invalid("Invalid input", violations);
        violations.clear();
        assertEquals("VALIDATION_FAILED", e.code());
        assertEquals(HttpStatus.BAD_REQUEST, e.status());
        assertEquals(List.of(new FieldViolation("name", "NotBlank", "empty")), e.violations());
        assertThrows(UnsupportedOperationException.class, () -> e.violations().add(null));
    }
}
