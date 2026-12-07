package org.districompute.distributed.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class AuthenticationExceptionTest {

    @Test
    void keepsTheMessageAndHasNoCause() {
        AuthenticationException e = new AuthenticationException("bad proof");
        assertEquals("bad proof", e.getMessage());
        assertNull(e.getCause());
    }
}
