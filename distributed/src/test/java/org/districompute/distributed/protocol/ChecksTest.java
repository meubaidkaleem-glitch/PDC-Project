package org.districompute.distributed.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChecksTest {

    @Test
    void requireTextChecksBlankAndLength() {
        assertEquals("abc", Checks.requireText("abc", "f", 3));
        assertThrows(IllegalArgumentException.class, () -> Checks.requireText(" ", "f", 3));
        assertThrows(IllegalArgumentException.class, () -> Checks.requireText("abcd", "f", 3));
        assertThrows(NullPointerException.class, () -> Checks.requireText(null, "f", 3));
    }

    @Test
    void optionalTextAllowsNull() {
        assertNull(Checks.optionalText(null, "f", 3));
        assertEquals("", Checks.optionalText("", "f", 3));
        assertThrows(IllegalArgumentException.class, () -> Checks.optionalText("abcd", "f", 3));
    }

    @Test
    void truncateAddsAnEllipsis() {
        assertNull(Checks.truncate(null, 5));
        assertEquals("abcde", Checks.truncate("abcde", 5));
        assertEquals("abcd…", Checks.truncate("abcdef", 5));
    }

    @Test
    void boundedCopyLimitsAndCopies() {
        assertTrue(Checks.boundedCopy(null, "l", 2).isEmpty());
        List<String> source = new ArrayList<>(List.of("a", "b"));
        List<String> copy = Checks.boundedCopy(source, "l", 2);
        source.add("c");
        assertEquals(List.of("a", "b"), copy);
        assertThrows(IllegalArgumentException.class, () -> Checks.boundedCopy(source, "l", 2));
    }

    @Test
    void nonNegative() {
        assertEquals(0, Checks.nonNegative(0, "n"));
        assertThrows(IllegalArgumentException.class, () -> Checks.nonNegative(-1, "n"));
    }
}
