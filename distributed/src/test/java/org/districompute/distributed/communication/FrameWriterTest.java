package org.districompute.distributed.communication;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class FrameWriterTest {

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void appendsALineFeedAndCountsBytes() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FrameWriter writer = new FrameWriter(out, 16);
        writer.write(bytes("hello"));
        writer.write(bytes("hi"));
        assertEquals("hello\nhi\n", out.toString(StandardCharsets.UTF_8));
        assertEquals(9, writer.bytesWritten());
    }

    @Test
    void rejectsEmptyOversizedAndMultiLineFrames() {
        assertThrows(IllegalArgumentException.class, () -> FrameWriter.check(new byte[0], 4));
        assertThrows(IllegalArgumentException.class, () -> FrameWriter.check(bytes("abcde"), 4));
        assertThrows(IllegalArgumentException.class, () -> FrameWriter.check(bytes("a\nb"), 4));
        FrameWriter.check(bytes("abcd"), 4);
    }

    @Test
    void writesNothingForARejectedFrame() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FrameWriter writer = new FrameWriter(out, 4);
        assertThrows(IllegalArgumentException.class, () -> writer.write(bytes("too long")));
        assertEquals(0, out.size());
        assertEquals(0, writer.bytesWritten());
    }

    @Test
    void roundTripsThroughTheReader() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FrameWriter writer = new FrameWriter(out, 64);
        writer.write(bytes("{\"a\":1}"));
        writer.write(bytes("{\"b\":2}"));
        FrameReader reader = new FrameReader(new ByteArrayInputStream(out.toByteArray()), 64);
        assertEquals("{\"a\":1}", new String(reader.readFrame(), StandardCharsets.UTF_8));
        assertEquals("{\"b\":2}", new String(reader.readFrame(), StandardCharsets.UTF_8));
        assertEquals(writer.bytesWritten(), reader.bytesRead());
    }

    @Test
    void validatesArguments() {
        assertThrows(NullPointerException.class, () -> new FrameWriter(null, 10));
        assertThrows(IllegalArgumentException.class, () -> new FrameWriter(new ByteArrayOutputStream(), 0));
    }
}
