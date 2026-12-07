package org.districompute.core.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DigestBuilderTest {

    @Test
    void producesAWellFormedDigest() {
        String digest = new DigestBuilder("t").putLong(1).finish();
        assertTrue(digest.matches("sha256:[0-9a-f]{64}"));
    }

    @Test
    void isDeterministic() {
        assertEquals(new DigestBuilder("t").putDouble(1.5).putString("x").finish(),
                new DigestBuilder("t").putDouble(1.5).putString("x").finish());
    }

    @Test
    void typeIsPartOfTheDigest() {
        assertNotEquals(new DigestBuilder("a").putLong(1).finish(), new DigestBuilder("b").putLong(1).finish());
    }

    @Test
    void stringsAreLengthPrefixed() {
        assertNotEquals(new DigestBuilder("t").putString("ab").putString("c").finish(),
                new DigestBuilder("t").putString("a").putString("bc").finish());
    }

    @Test
    void bulkWritesMatchSingleWrites() {
        long[] longs = new long[20_000];
        for (int i = 0; i < longs.length; i++) {
            longs[i] = i * 31L;
        }
        DigestBuilder one = new DigestBuilder("t");
        for (long v : longs) {
            one.putLong(v);
        }
        assertEquals(one.finish(), new DigestBuilder("t").putLongs(longs, 0, longs.length).finish());
    }

    @Test
    void doublesHashByTheirBits() {
        double[] values = {0.0, -0.0, 1.0};
        DigestBuilder one = new DigestBuilder("t");
        for (double v : values) {
            one.putDouble(v);
        }
        assertEquals(one.finish(), new DigestBuilder("t").putDoubles(values, 0, values.length).finish());
        assertNotEquals(new DigestBuilder("t").putDouble(0.0).finish(),
                new DigestBuilder("t").putDouble(-0.0).finish());
    }

    @Test
    void intRangesRespectBounds() {
        int[] values = {1, 2, 3, 4};
        assertEquals(new DigestBuilder("t").putInts(new int[] {2, 3}, 0, 2).finish(),
                new DigestBuilder("t").putInts(values, 1, 3).finish());
    }

    @Test
    void bytesAreLengthPrefixed() {
        assertNotEquals(new DigestBuilder("t").putBytes(new byte[] {1}).putBytes(new byte[0]).finish(),
                new DigestBuilder("t").putBytes(new byte[0]).putBytes(new byte[] {1}).finish());
    }
}
