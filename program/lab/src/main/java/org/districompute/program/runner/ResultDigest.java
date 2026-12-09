package org.districompute.program.runner;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * A digest of a result by value, the same in every JVM: numbers, strings, primitive arrays, arrays, collections and
 * maps (sorted by key text) are hashed by content; other objects by their {@code toString()}. Two variants that
 * compute the same answer get the same digest, so results can be compared across processes and machines.
 */
public final class ResultDigest {

    private ResultDigest() {
    }

    /**
     * The digest of a value.
     *
     * @param value the result
     * @return {@code sha256:} and 64 hex digits
     */
    public static String of(Object value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            feed(digest, value, 0);
            return "sha256:" + HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * The digest of a text (a program's output).
     *
     * @param text the text
     * @return {@code sha256:} and 64 hex digits
     */
    public static String ofText(String text) {
        return of((Object) text);
    }

    private static void text(MessageDigest d, String tag, String s) {
        d.update(tag.getBytes(StandardCharsets.UTF_8));
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        d.update(Integer.toString(bytes.length).getBytes(StandardCharsets.UTF_8));
        d.update((byte) ':');
        d.update(bytes);
    }

    private static void feed(MessageDigest d, Object v, int depth) {
        if (depth > 64) {
            text(d, "deep", "");
            return;
        }
        switch (v) {
            case null -> text(d, "null", "");
            case String s -> text(d, "str", s);
            case Double x -> text(d, "f64", Long.toHexString(Double.doubleToLongBits(x)));
            case Float x -> text(d, "f32", Integer.toHexString(Float.floatToIntBits(x)));
            case Number n -> text(d, "num", n.toString());
            case Boolean b -> text(d, "bool", b.toString());
            case Character c -> text(d, "char", c.toString());
            case int[] a -> {
                text(d, "int[]", Integer.toString(a.length));
                for (int x : a) {
                    d.update(new byte[] {(byte) (x >>> 24), (byte) (x >>> 16), (byte) (x >>> 8), (byte) x});
                }
            }
            case long[] a -> {
                text(d, "long[]", Integer.toString(a.length));
                for (long x : a) {
                    for (int s = 56; s >= 0; s -= 8) {
                        d.update((byte) (x >>> s));
                    }
                }
            }
            case double[] a -> {
                text(d, "double[]", Integer.toString(a.length));
                for (double x : a) {
                    long bits = Double.doubleToLongBits(x);
                    for (int s = 56; s >= 0; s -= 8) {
                        d.update((byte) (bits >>> s));
                    }
                }
            }
            case byte[] a -> {
                text(d, "byte[]", Integer.toString(a.length));
                d.update(a);
            }
            case Object[] a -> {
                text(d, "array", Integer.toString(a.length));
                for (Object x : a) {
                    feed(d, x, depth + 1);
                }
            }
            case Collection<?> c -> {
                text(d, "list", Integer.toString(c.size()));
                for (Object x : c) {
                    feed(d, x, depth + 1);
                }
            }
            case Map<?, ?> m -> {
                List<Map.Entry<?, ?>> entries = new ArrayList<>(m.entrySet());
                entries.sort((a, b) -> String.valueOf(a.getKey()).compareTo(String.valueOf(b.getKey())));
                text(d, "map", Integer.toString(entries.size()));
                for (Map.Entry<?, ?> e : entries) {
                    feed(d, e.getKey(), depth + 1);
                    feed(d, e.getValue(), depth + 1);
                }
            }
            default -> {
                if (v.getClass().isArray()) {
                    text(d, "other[]", v.toString());
                } else {
                    text(d, "obj", v.toString());
                }
            }
        }
    }

    /**
     * A short, readable rendering of a result for the comparison page.
     *
     * @param value the result
     * @return at most about 300 characters
     */
    public static String preview(Object value) {
        String text;
        if (value instanceof int[] a) {
            text = render(Arrays.toString(Arrays.copyOf(a, Math.min(a.length, 12))), a.length);
        } else if (value instanceof long[] a) {
            text = render(Arrays.toString(Arrays.copyOf(a, Math.min(a.length, 12))), a.length);
        } else if (value instanceof double[] a) {
            text = render(Arrays.toString(Arrays.copyOf(a, Math.min(a.length, 12))), a.length);
        } else if (value instanceof Object[] a) {
            text = render(Arrays.deepToString(Arrays.copyOf(a, Math.min(a.length, 12))), a.length);
        } else if (value instanceof Collection<?> c && c.size() > 12) {
            text = render(new ArrayList<>(c).subList(0, 12).toString(), c.size());
        } else {
            text = String.valueOf(value);
        }
        return text.length() > 300 ? text.substring(0, 300) + "…" : text;
    }

    private static String render(String head, int length) {
        return length > 12 ? head.substring(0, head.length() - 1) + ", …] (" + length + " elements)" : head;
    }
}
