package org.districompute.program.runner;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;

/**
 * A compiled user program: its entry class and every class file, keyed by internal name ({@code a/b/C}). This is
 * what travels to workers; its {@link #digest()} identifies it.
 *
 * @param entryClass binary name of the class to run ({@code a.b.C})
 * @param classes class files by internal name
 */
public record ProgramBundle(String entryClass, Map<String, byte[]> classes) {

    /** Largest encoded bundle. */
    public static final int MAX_BYTES = 8 << 20;
    private static final int MAGIC = 0x44435047;

    /** Copies and orders the classes. */
    public ProgramBundle {
        classes = new TreeMap<>(classes);
        if (!classes.containsKey(entryClass.replace('.', '/'))) {
            throw new IllegalArgumentException("The bundle does not contain its entry class " + entryClass);
        }
    }

    /**
     * Binary form: magic, entry class, then each class's name and bytes.
     *
     * @return the bytes
     */
    public byte[] encode() {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(MAGIC);
            out.writeUTF(entryClass);
            out.writeInt(classes.size());
            for (Map.Entry<String, byte[]> e : classes.entrySet()) {
                out.writeUTF(e.getKey());
                out.writeInt(e.getValue().length);
                out.write(e.getValue());
            }
            out.flush();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Reads the binary form.
     *
     * @param bytes encoded bundle
     * @return the bundle
     */
    public static ProgramBundle decode(byte[] bytes) {
        if (bytes.length > MAX_BYTES) {
            throw new IllegalArgumentException("Program bundle too large");
        }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt() != MAGIC) {
                throw new IllegalArgumentException("Not a program bundle");
            }
            String entry = in.readUTF();
            int count = in.readInt();
            if (count < 1 || count > 10_000) {
                throw new IllegalArgumentException("Invalid class count " + count);
            }
            Map<String, byte[]> classes = new TreeMap<>();
            for (int i = 0; i < count; i++) {
                String name = in.readUTF();
                int length = in.readInt();
                if (length < 0 || length > MAX_BYTES) {
                    throw new IllegalArgumentException("Invalid class size");
                }
                classes.put(name, in.readNBytes(length));
            }
            return new ProgramBundle(entry, classes);
        } catch (IOException e) {
            throw new IllegalArgumentException("Corrupt program bundle", e);
        }
    }

    /**
     * SHA-256 of the encoded bundle.
     *
     * @return {@code sha256:…}
     */
    public String digest() {
        try {
            return "sha256:" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(encode()));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Writes the class files under a directory, for the child JVM's class path.
     *
     * @param dir target directory
     * @throws IOException if writing fails
     */
    public void writeTo(Path dir) throws IOException {
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            if (e.getKey().contains("..") || e.getKey().startsWith("/")) {
                throw new IllegalArgumentException("Invalid class name " + e.getKey());
            }
            Path file = dir.resolve(e.getKey() + ".class").normalize();
            if (!file.startsWith(dir.normalize())) {
                throw new IllegalArgumentException("Invalid class name " + e.getKey());
            }
            Files.createDirectories(file.getParent());
            Files.write(file, e.getValue());
        }
    }
}
