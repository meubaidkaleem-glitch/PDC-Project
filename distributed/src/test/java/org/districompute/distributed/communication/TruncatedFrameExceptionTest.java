package org.districompute.distributed.communication;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import org.junit.jupiter.api.Test;

class TruncatedFrameExceptionTest {

    @Test
    void reportsTheDanglingByteCount() {
        TruncatedFrameException e = new TruncatedFrameException(17);
        assertTrue(e.getMessage().contains("17 bytes without a line feed"));
        assertInstanceOf(IOException.class, e);
    }
}
