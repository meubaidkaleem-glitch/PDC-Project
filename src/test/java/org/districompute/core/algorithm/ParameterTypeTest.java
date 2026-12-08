package org.districompute.core.algorithm;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ParameterTypeTest {

    @Test
    void arrays() {
        assertTrue(ParameterType.INTEGER_ARRAY.isArray());
        assertTrue(ParameterType.DECIMAL_ARRAY.isArray());
        assertFalse(ParameterType.INTEGER.isArray());
        assertFalse(ParameterType.ENUM.isArray());
    }

    @Test
    void integralTypes() {
        assertTrue(ParameterType.INTEGER.isIntegral());
        assertTrue(ParameterType.INTEGER_ARRAY.isIntegral());
        assertFalse(ParameterType.DECIMAL.isIntegral());
        assertFalse(ParameterType.BOOLEAN.isIntegral());
    }

    @Test
    void numericTypes() {
        assertTrue(ParameterType.INTEGER.isNumeric());
        assertTrue(ParameterType.DECIMAL.isNumeric());
        assertTrue(ParameterType.DECIMAL_ARRAY.isNumeric());
        assertFalse(ParameterType.BOOLEAN.isNumeric());
        assertFalse(ParameterType.ENUM.isNumeric());
    }
}
