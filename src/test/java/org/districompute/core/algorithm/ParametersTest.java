package org.districompute.core.algorithm;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ParametersTest {

    private enum Mode { FAST, SLOW }

    private static Parameters sample() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("n", 10L);
        values.put("x", 1.5d);
        values.put("flag", true);
        values.put("mode", "FAST");
        values.put("ids", new long[] {1, 2});
        values.put("weights", new double[] {0.5});
        return Parameters.ofValidated(values);
    }

    @Test
    void readsTypedValues() {
        Parameters p = sample();
        assertEquals(10L, p.getLong("n"));
        assertEquals(10, p.getInt("n"));
        assertEquals(1.5, p.getDouble("x"));
        assertTrue(p.getBoolean("flag"));
        assertEquals(Mode.FAST, p.getEnum("mode", Mode.class));
        assertArrayEquals(new long[] {1, 2}, p.getLongArray("ids"));
        assertArrayEquals(new double[] {0.5}, p.getDoubleArray("weights"));
        assertEquals(List.of("n", "x", "flag", "mode", "ids", "weights"), p.names());
    }

    @Test
    void arraysAreDefensivelyCopied() {
        long[] source = {1, 2};
        Parameters p = Parameters.ofValidated(Map.of("ids", source));
        source[0] = 99;
        p.getLongArray("ids")[1] = 99;
        assertArrayEquals(new long[] {1, 2}, p.getLongArray("ids"));
    }

    @Test
    void reportsMissingAndMistypedValues() {
        Parameters p = sample();
        assertFalse(p.has("missing"));
        assertThrows(IllegalArgumentException.class, () -> p.getLong("missing"));
        assertThrows(IllegalArgumentException.class, () -> p.getLong("x"));
    }

    @Test
    void getIntRejectsValuesOutsideIntRange() {
        Parameters p = Parameters.ofValidated(Map.of("big", (long) Integer.MAX_VALUE + 1));
        assertThrows(IllegalStateException.class, () -> p.getInt("big"));
    }

    @Test
    void toStringSummarisesArrays() {
        assertEquals("Parameters{n=10, x=1.5, flag=true, mode=FAST, ids=long[2], weights=double[1]}",
                sample().toString());
        assertEquals("Parameters{}", Parameters.ofValidated(Map.of()).toString());
    }
}
