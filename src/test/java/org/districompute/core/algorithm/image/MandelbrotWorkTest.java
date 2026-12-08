package org.districompute.core.algorithm.image;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class MandelbrotWorkTest {

    private static final MandelbrotView VIEW = new MandelbrotView(64, 48, -0.743643887037151, 0.131825904205330,
            0.0001, 1000);

    @Test
    void codecPreservesTheViewExactly() {
        MandelbrotWork work = new MandelbrotWork(VIEW, 10, 20);
        assertEquals(work, MandelbrotWork.CODEC.decode(MandelbrotWork.CODEC.encode(work)));
    }

    @Test
    void rowsMustLieInsideTheView() {
        assertEquals(0, new MandelbrotWork(VIEW, 0, 0).rowEnd());
        assertThrows(IllegalArgumentException.class, () -> new MandelbrotWork(VIEW, -1, 2));
        assertThrows(IllegalArgumentException.class, () -> new MandelbrotWork(VIEW, 5, 4));
        assertThrows(IllegalArgumentException.class, () -> new MandelbrotWork(VIEW, 0, 49));
        assertThrows(NullPointerException.class, () -> new MandelbrotWork(null, 0, 0));
    }
}
