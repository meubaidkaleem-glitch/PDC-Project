package org.districompute.distributed.security;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SharedSecretTest {

    private static final String TEXT = "0123456789abcdef";

    @Test
    void requiresAtLeastSixteenBytes() {
        assertThrows(IllegalArgumentException.class, () -> SharedSecret.of("short"));
        assertEquals(TEXT.length(), SharedSecret.MIN_BYTES);
        SharedSecret.of(TEXT);
    }

    @Test
    void rejectsNull() {
        assertThrows(NullPointerException.class, () -> SharedSecret.of(null));
    }

    @Test
    void equalityFollowsTheKeyBytes() {
        assertEquals(SharedSecret.of(TEXT), SharedSecret.of(TEXT));
        assertEquals(SharedSecret.of(TEXT).hashCode(), SharedSecret.of(TEXT).hashCode());
        assertNotEquals(SharedSecret.of(TEXT), SharedSecret.of(TEXT + "!"));
    }

    @Test
    void toStringNeverShowsTheKey() {
        String text = SharedSecret.of(TEXT).toString();
        assertEquals("SharedSecret[redacted]", text);
        assertFalse(text.contains(TEXT));
    }

    @Test
    void hmacIsDeterministicAndKeyed() {
        byte[] a = SharedSecret.of(TEXT).hmac("hello");
        assertEquals(32, a.length);
        assertArrayEquals(a, SharedSecret.of(TEXT).hmac("hello"));
        assertFalse(java.util.Arrays.equals(a, SharedSecret.of(TEXT + "x").hmac("hello")));
        assertFalse(java.util.Arrays.equals(a, SharedSecret.of(TEXT).hmac("hellO")));
    }

    @Test
    void readsAndStripsAFile(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("secret.txt");
        Files.writeString(file, "  " + TEXT + "\n", StandardCharsets.UTF_8);
        assertEquals(SharedSecret.of(TEXT), SharedSecret.fromFile(file));
    }
}
