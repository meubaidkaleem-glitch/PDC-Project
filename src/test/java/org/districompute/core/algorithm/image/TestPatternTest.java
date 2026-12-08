package org.districompute.core.algorithm.image;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.districompute.core.execution.CancellationToken;
import org.junit.jupiter.api.Test;

class TestPatternTest {

    @Test
    void hasTheRequestedSize() {
        RgbImage image = TestPattern.generate(64, 48, 1, CancellationToken.NONE);
        assertEquals(64, image.width());
        assertEquals(48, image.height());
    }

    @Test
    void isDeterministicPerSeed() {
        assertEquals(TestPattern.generate(32, 32, 5, CancellationToken.NONE),
                TestPattern.generate(32, 32, 5, CancellationToken.NONE));
        assertNotEquals(TestPattern.generate(32, 32, 5, CancellationToken.NONE),
                TestPattern.generate(32, 32, 6, CancellationToken.NONE));
    }

    @Test
    void redGrowsLeftToRight() {
        RgbImage image = TestPattern.generate(200, 4, 1, CancellationToken.NONE);
        assertEquals(true, RgbImage.red(image.pixel(199, 0)) > RgbImage.red(image.pixel(0, 0)) + 100);
    }

    @Test
    void handlesSinglePixelImages() {
        assertEquals(1, TestPattern.generate(1, 1, 1, CancellationToken.NONE).pixels().length);
    }
}
