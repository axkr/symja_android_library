package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.junit.jupiter.api.Test;

/**
 * Tests of {@link ApfloatSignificance}. The condition numbers |x f'(x) / f(x)| were calculated with mpmath.
 */
public class ApfloatSignificanceTest
{
    private static void assertRelative(String message, double expected, double actual, double tolerance)
    {
        assertTrue(Math.abs(actual - expected) <= tolerance * Math.abs(expected), message + ": expected " + expected + " but was " + actual);
    }

    private static double condition(ApfloatSignificance.Function function, Apfloat x, Apfloat value)
    {
        double[] c = ApfloatSignificance.conditionNumbers(function, new Apfloat[] { x }, value);
        assertNotNull(c, function + "(" + x + ")");
        return c[0];
    }

    @Test
    public void testInverseFunctionsNextToOne()
    {
        // 1 - x^2 within 1e-16 of +-1: from the digits of x, not from a double, which is 0 there
        Apfloat below = new Apfloat("0.99999999999999999999", 30),
                above = new Apfloat("1.00000000000000000001", 30);
        assertRelative("ArcSin", 4.5015815811908150823e9, condition(ApfloatSignificance.Function.ARCSIN, below, ApfloatMath.asin(below)), 1.0e-9);
        assertRelative("ArcCosh", 5.0000000000000000004e19, condition(ApfloatSignificance.Function.ARCCOSH, above, ApfloatMath.acosh(above)), 1.0e-9);
        assertRelative("ArcTanh", 2.1392731403086991808e18, condition(ApfloatSignificance.Function.ARCTANH, below, ApfloatMath.atanh(below)), 1.0e-9);
        Apfloat half = new Apfloat("0.5", 30);
        assertRelative("ArcSin(1/2)", 1.1026577908435840, condition(ApfloatSignificance.Function.ARCSIN, half, ApfloatMath.asin(half)), 1.0e-12);
    }

    @Test
    public void testConditionNumbersOfLargeAndTinyArguments()
    {
        // the squares are beyond the range of a double
        Apfloat large = new Apfloat("1e200", 30),
                tiny = new Apfloat("1e-200", 30);
        assertRelative("ArcCot", 1.0, condition(ApfloatSignificance.Function.ARCCOT, large, tiny), 1.0e-12);
        assertRelative("ArcCsc", 1.0, condition(ApfloatSignificance.Function.ARCCSC, large, tiny), 1.0e-12);
        assertRelative("ArcCoth", 1.0, condition(ApfloatSignificance.Function.ARCCOTH, large, tiny), 1.0e-12);
        assertRelative("ArcCsch", 1.0, condition(ApfloatSignificance.Function.ARCCSCH, large, tiny), 1.0e-12);
        assertRelative("ArcTan", 6.3661977236758134e-201, condition(ApfloatSignificance.Function.ARCTAN, large, ApfloatMath.pi(30).divide(new Apfloat(2))), 1.0e-12);
        // 1 / Log(2*10^200)
        Apfloat logarithm = ApfloatMath.log(new Apfloat("2e200", 30));
        assertRelative("ArcSinh", 0.0021682089298924383, condition(ApfloatSignificance.Function.ARCSINH, large, logarithm), 1.0e-12);
        assertRelative("ArcCosh", 0.0021682089298924383, condition(ApfloatSignificance.Function.ARCCOSH, large, logarithm), 1.0e-12);
        assertRelative("Cot", 1.0, condition(ApfloatSignificance.Function.COT, tiny, large), 1.0e-12);
        assertRelative("Csc", 1.0, condition(ApfloatSignificance.Function.CSC, tiny, large), 1.0e-12);
    }

    @Test
    public void testTanhOfHugeArgument()
    {
        Apfloat[] x = { new Apfloat("1e9", 30) };
        assertEquals(new Apfloat(1), ApfloatSignificance.evaluate(ApfloatSignificance.Function.TANH, x, 30));
        assertEquals(new Apfloat(1), ApfloatSignificance.evaluate(ApfloatSignificance.Function.COTH, x, 30));
        // below 10^9 the distance to 1 is kept: 2 * exp(-2 * 10^5)
        x[0] = new Apfloat("1e5", 30);
        Apfloat distance = new Apfloat(1).subtract(ApfloatSignificance.evaluate(ApfloatSignificance.Function.TANH, x, 30));
        assertRelative("1 - Tanh(10^5)", 1.0, distance.divide(ApfloatMath.exp(new Apfloat("-2e5", 40))).doubleValue() / 2.0, 1.0e-12);
    }
}
