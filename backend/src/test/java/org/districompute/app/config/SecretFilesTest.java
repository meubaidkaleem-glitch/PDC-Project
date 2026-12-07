package org.districompute.app.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SecretFilesTest {

    @Test
    void readStripsWhitespace(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("s.txt");
        Files.writeString(file, "  secret \n", StandardCharsets.UTF_8);
        assertEquals("secret", SecretFiles.read(file));
    }

    @Test
    void createsAUrlSafeSecretInMissingDirectories(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("nested/deeper/s.txt");
        String secret = SecretFiles.readOrCreate(file, 32);
        assertTrue(Files.exists(file));
        assertEquals(43, secret.length());
        assertTrue(secret.matches("[A-Za-z0-9_-]+"));
        assertEquals(secret + "\n", Files.readString(file, StandardCharsets.UTF_8));
    }

    @Test
    void keepsAnExistingSecret(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("s.txt");
        String first = SecretFiles.readOrCreate(file, 16);
        assertEquals(first, SecretFiles.readOrCreate(file, 16));
    }

    @Test
    void generatesDifferentSecrets(@TempDir Path dir) throws IOException {
        assertNotEquals(SecretFiles.readOrCreate(dir.resolve("a"), 16), SecretFiles.readOrCreate(dir.resolve("b"), 16));
    }
}
