package org.districompute.distributed.communication;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class FrameReaderTest {

    private static FrameReader reader(String text, int max) {
        return new FrameReader(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), max);
    }

    private static String next(FrameReader reader) throws IOException {
        byte[] frame = reader.readFrame();
        return frame == null ? null : new String(frame, StandardCharsets.UTF_8);
    }

    @Test
    void splitsOnLineFeeds() throws IOException {
        FrameReader r = reader("one\ntwo\n", 100);
        assertEquals("one", next(r));
        assertEquals("two", next(r));
        assertNull(next(r));
        assertEquals(8, r.bytesRead());
    }

    @Test
    void stripsCarriageReturnsAndSkipsBlankLines() throws IOException {
        FrameReader r = reader("\n\r\nalpha\r\n\n", 100);
        assertEquals("alpha", next(r));
        assertNull(next(r));
    }

    @Test
    void reportsATruncatedFinalFrame() throws IOException {
        FrameReader r = reader("ok\npartial", 100);
        assertEquals("ok", next(r));
        assertThrows(TruncatedFrameException.class, r::readFrame);
        assertNull(r.readFrame());
    }

    @Test
    void acceptsFramesAtTheLimit() throws IOException {
        assertEquals("abcd", next(reader("abcd\n", 4)));
    }

    @Test
    void rejectsFramesOverTheLimit() {
        assertThrows(FrameTooLargeException.class, () -> reader("abcde\n", 4).readFrame());
        assertThrows(FrameTooLargeException.class, () -> reader("abcdefghij", 4).readFrame());
    }

    @Test
    void readsFramesLargerThanTheInitialBuffer() throws IOException {
        String big = "x".repeat(200_000);
        byte[] frame = reader(big + "\n", 300_000).readFrame();
        assertArrayEquals(big.getBytes(StandardCharsets.UTF_8), frame);
    }

    @Test
    void validatesArguments() {
        assertThrows(NullPointerException.class, () -> new FrameReader(null, 10));
        assertThrows(IllegalArgumentException.class, () -> reader("", 0));
    }
}
