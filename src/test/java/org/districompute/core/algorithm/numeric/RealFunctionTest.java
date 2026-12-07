package org.districompute.core.algorithm.numeric;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.districompute.core.algorithm.Parameters;
import org.districompute.core.validation.ParameterValidator;
import org.junit.jupiter.api.Test;

class RealFunctionTest {

    private static final RealFunction QUADRATIC = new RealFunction(RealFunction.Kind.POLYNOMIAL,
            new double[] {1, -3, 2});

    @Test
    void hornerEvaluatesPolynomials() {
        assertEquals(1, RealFunction.horner(new double[] {1, -3, 2}, 0));
        assertEquals(0, RealFunction.horner(new double[] {1, -3, 2}, 1));
        assertEquals(3, RealFunction.horner(new double[] {1, -3, 2}, 2));
        assertEquals(0, RealFunction.horner(new double[0], 5));
    }

    @Test
    void valueCoversEveryKind() {
        assertEquals(3, QUADRATIC.value(2));
        assertEquals(Math.sin(1), new RealFunction(RealFunction.Kind.SIN, null).value(1));
        assertEquals(Math.cos(1), new RealFunction(RealFunction.Kind.COS, null).value(1));
        assertEquals(Math.E, new RealFunction(RealFunction.Kind.EXP, null).value(1), 1e-15);
    }

    @Test
    void antiderivativeIntegratesExactly() {
        double integral = QUADRATIC.antiderivative(3) - QUADRATIC.antiderivative(0);
        assertEquals(3 - 13.5 + 18, integral, 1e-12);
        RealFunction sin = new RealFunction(RealFunction.Kind.SIN, null);
        assertEquals(2, sin.antiderivative(Math.PI) - sin.antiderivative(0), 1e-12);
    }

    @Test
    void boundsAreConservative() {
        assertEquals(1 + 3 * 2 + 2 * 4, QUADRATIC.maxAbs(-2, 1));
        assertEquals(1.0, new RealFunction(RealFunction.Kind.COS, null).maxAbs(-100, 100));
        assertEquals(0, QUADRATIC.maxAbsFourthDerivative(-5, 5));
        RealFunction quartic = new RealFunction(RealFunction.Kind.POLYNOMIAL, new double[] {0, 0, 0, 0, 2});
        assertEquals(48, quartic.maxAbsFourthDerivative(-1, 1));
        assertEquals(Math.exp(2), new RealFunction(RealFunction.Kind.EXP, null).maxAbsFourthDerivative(0, 2));
    }

    @Test
    void polynomialsNeedCoefficientsAndAreCopied() {
        assertThrows(IllegalArgumentException.class, () -> new RealFunction(RealFunction.Kind.POLYNOMIAL, null));
        double[] coefficients = {1, 2};
        RealFunction f = new RealFunction(RealFunction.Kind.POLYNOMIAL, coefficients);
        coefficients[0] = 99;
        assertEquals(1, f.value(0));
    }

    @Test
    void equalityAndToString() {
        assertEquals(QUADRATIC, new RealFunction(RealFunction.Kind.POLYNOMIAL, new double[] {1, -3, 2}));
        assertEquals(QUADRATIC.hashCode(),
                new RealFunction(RealFunction.Kind.POLYNOMIAL, new double[] {1, -3, 2}).hashCode());
        assertNotEquals(QUADRATIC, new RealFunction(RealFunction.Kind.SIN, null));
        assertEquals("POLYNOMIAL[1.0, -3.0, 2.0]", QUADRATIC.toString());
        assertEquals("EXP", new RealFunction(RealFunction.Kind.EXP, null).toString());
    }

    @Test
    void fromParametersUsesTheDefaults() {
        Parameters defaults = ParameterValidator.validate(RealFunction.parameters(), Map.of());
        assertEquals(new RealFunction(RealFunction.Kind.POLYNOMIAL, new double[] {0, 0, 1}),
                RealFunction.from(defaults));
        Parameters sin = ParameterValidator.validate(RealFunction.parameters(), Map.of("function", "SIN"));
        assertEquals(RealFunction.Kind.SIN, RealFunction.from(sin).kind());
    }
}
