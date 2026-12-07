package org.districompute.app.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.districompute.core.algorithm.AlgorithmCategory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ApplicationCategoryTest {

    @Test
    void mapsBuiltInCoreCategories() {
        assertEquals(ApplicationCategory.MATRIX, ApplicationCategory.of(AlgorithmCategory.LINEAR_ALGEBRA, true));
        assertEquals(ApplicationCategory.NUMERICAL, ApplicationCategory.of(AlgorithmCategory.NUMERICAL, true));
        assertEquals(ApplicationCategory.NUMERICAL, ApplicationCategory.of(AlgorithmCategory.NUMBER_THEORY, true));
        assertEquals(ApplicationCategory.DATA, ApplicationCategory.of(AlgorithmCategory.SORTING, true));
        assertEquals(ApplicationCategory.DATA, ApplicationCategory.of(AlgorithmCategory.DATA_PROCESSING, true));
        assertEquals(ApplicationCategory.IMAGE_SIGNAL,
                ApplicationCategory.of(AlgorithmCategory.IMAGE_PROCESSING, true));
    }

    @ParameterizedTest
    @EnumSource(AlgorithmCategory.class)
    void nonBuiltInAlgorithmsAreAlwaysCustom(AlgorithmCategory category) {
        assertEquals(ApplicationCategory.CUSTOM, ApplicationCategory.of(category, false));
    }

    @ParameterizedTest
    @EnumSource(ApplicationCategory.class)
    void everyCategoryIsDescribed(ApplicationCategory category) {
        assertFalse(category.displayName().isBlank());
        assertFalse(category.description().isBlank());
    }
}
