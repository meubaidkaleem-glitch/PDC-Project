package org.districompute.core.algorithm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ParameterSpecTest {

    @Test
    void builderProducesANormalisedSpec() {
        ParameterSpec spec = ParameterSpec.integer("size", "Problem size").range(1, 1000).defaultValue(10)
                .unit("elements").build();
        assertEquals(ParameterType.INTEGER, spec.type());
        assertEquals(1L, spec.minimum());
        assertEquals(1000L, spec.maximum());
        assertEquals(10L, spec.defaultValue());
        assertEquals("elements", spec.unit());
    }

    @Test
    void decimalBoundsBecomeDoubles() {
        ParameterSpec spec = ParameterSpec.decimal("tolerance", "Tolerance").minimum(0).build();
        assertEquals(0.0, spec.minimum());
        assertNull(spec.maximum());
    }

    @Test
    void namesMustBeLowerCamelCase() {
        assertThrows(IllegalArgumentException.class, () -> ParameterSpec.integer("Size", "d").build());
        assertThrows(IllegalArgumentException.class, () -> ParameterSpec.integer("block_size", "d").build());
    }

    @Test
    void needsADescription() {
        assertThrows(IllegalArgumentException.class, () -> ParameterSpec.integer("n", " ").build());
    }

    @Test
    void requiredParametersHaveNoDefault() {
        assertThrows(IllegalArgumentException.class,
                () -> ParameterSpec.integer("n", "d").required().defaultValue(1).build());
        assertTrue(ParameterSpec.integer("n", "d").required().build().required());
    }

    @Test
    void enumsNeedDistinctValues() {
        assertEquals(List.of("a", "b"), ParameterSpec.choice("mode", "d", List.of("a", "b")).build().allowedValues());
        assertThrows(IllegalArgumentException.class, () -> ParameterSpec.choice("mode", "d", List.of()).build());
        assertThrows(IllegalArgumentException.class,
                () -> ParameterSpec.choice("mode", "d", List.of("a", "a")).build());
    }

    @Test
    void boundsAreValidated() {
        assertThrows(IllegalArgumentException.class, () -> ParameterSpec.integer("n", "d").range(5, 1).build());
        assertThrows(IllegalArgumentException.class, () -> ParameterSpec.integer("n", "d").minimum(1.5).build());
        assertThrows(IllegalArgumentException.class,
                () -> ParameterSpec.decimal("x", "d").minimum(Double.NEGATIVE_INFINITY).build());
        assertThrows(IllegalArgumentException.class, () -> ParameterSpec.bool("b", "d").minimum(0).build());
    }

    @Test
    void lengthsOnlyForArrays() {
        assertEquals(2, ParameterSpec.integerArray("values", "d").length(2, 5).build().minLength());
        assertThrows(IllegalArgumentException.class, () -> ParameterSpec.integer("n", "d").length(1, 2).build());
        assertThrows(IllegalArgumentException.class,
                () -> ParameterSpec.decimalArray("v", "d").length(5, 2).build());
        assertThrows(IllegalArgumentException.class,
                () -> ParameterSpec.decimalArray("v", "d").length(-1, 2).build());
    }
}
