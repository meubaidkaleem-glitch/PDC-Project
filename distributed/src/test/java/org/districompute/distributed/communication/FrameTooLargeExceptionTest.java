package org.districompute.distributed.communication;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.io.IOException;
import org.junit.jupiter.api.Test;

class FrameTooLargeExceptionTest {

    @Test
    void namesTheLimit() {
        FrameTooLargeException e = new FrameTooLargeException(1024);
        assertEquals("Frame exceeds the limit of 1024 bytes", e.getMessage());
        assertInstanceOf(IOException.class, e);
    }
}
