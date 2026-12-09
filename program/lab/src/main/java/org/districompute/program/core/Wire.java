package org.districompute.program.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import org.districompute.core.serialization.PayloadCodec;

/** Binary codecs for the programs' work and partial results, which travel between coordinator and workers. */
final class Wire {

    private Wire() {
    }

    /** Writes a value. */
    interface Writer<T> {
        void write(T value, DataOutputStream out) throws IOException;
    }

    /** Reads a value. */
    interface Reader<T> {
        T read(DataInputStream in) throws IOException;
    }

    static <T> PayloadCodec<T> codec(String format, Writer<T> writer, Reader<T> reader) {
        return new PayloadCodec<>() {
            @Override
            public String format() {
                return format;
            }

            @Override
            public byte[] encode(T value) {
                try {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    DataOutputStream out = new DataOutputStream(bytes);
                    out.writeUTF(format);
                    writer.write(value, out);
                    out.flush();
                    return bytes.toByteArray();
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }

            @Override
            public T decode(byte[] bytes) {
                try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
                    if (!format.equals(in.readUTF())) {
                        throw new IllegalArgumentException("Expected a " + format + " payload");
                    }
                    return reader.read(in);
                } catch (IOException e) {
                    throw new IllegalArgumentException("Corrupt " + format + " payload", e);
                }
            }
        };
    }

    static void bytes(DataOutputStream out, byte[] value) throws IOException {
        out.writeInt(value == null ? -1 : value.length);
        if (value != null) {
            out.write(value);
        }
    }

    static byte[] bytes(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length < 0) {
            return null;
        }
        if (length > 64 << 20) {
            throw new IOException("payload too large");
        }
        return in.readNBytes(length);
    }

    static void text(DataOutputStream out, String value) throws IOException {
        bytes(out, value == null ? null : value.getBytes(StandardCharsets.UTF_8));
    }

    static String text(DataInputStream in) throws IOException {
        byte[] b = bytes(in);
        return b == null ? null : new String(b, StandardCharsets.UTF_8);
    }
}
