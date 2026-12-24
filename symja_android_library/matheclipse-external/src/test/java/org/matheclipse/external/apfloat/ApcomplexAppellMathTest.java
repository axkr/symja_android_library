package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.Aprational;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Tests of {@link ApcomplexAppellMath}.
 */
public class ApcomplexAppellMathTest
{
    private static final long PRECISION = 40;

    private static void assertClose(String message, Apcomplex expected, Apcomplex actual, long digits)
    {
        Apcomplex difference = expected.subtract(actual);
        if (difference.real().signum() == 0 && difference.imag().signum() == 0)
        {
            return;
        }
        long scale = Math.max(expected.scale(), actual.scale());
        assertTrue(difference.scale() <= scale - digits, message + ": expected " + expected + " but was " + actual);
    }

    // The rational number p/q with the precision of the tests
    private static Apfloat q(long p, long q)
    {
        return new Aprational(new org.apfloat.Apint(p), new org.apfloat.Apint(q)).precision(PRECISION);
    }

    private static Apcomplex f1(Apcomplex a, Apcomplex b1, Apcomplex b2, Apcomplex c, Apcomplex x, Apcomplex y)
    {
        return ApcomplexAppellMath.appellF1(a, b1, b2, c, x, y);
    }

    @Test
    public void testInsideOfTheUnitCircle()
    {
        assertClose("F1(1; 2, 3; 4; 1/10, 1/5)", new Apfloat("1.24826732560011266612992493938925252865294134"),
                    f1(q(1, 1), q(2, 1), q(3, 1), q(4, 1), q(1, 10), q(1, 5)), 38);
        // the series terminates
        assertClose("F1(-2; 13/10, 2/5; 29/10; 1/2, 1/4)", new Apfloat("0.563439434129089301503094606542882404951370469"),
                    f1(q(-2, 1), q(13, 10), q(2, 5), q(29, 10), q(1, 2), q(1, 4)), 38);
    }

    @Test
    public void testTransformed()
    {
        assertClose("F1(1/3; 1/2, 1/2; 4/3; -2, 1/7)", new Apfloat("0.867437951174926371870080714148524793152754954"),
                    f1(q(1, 3), q(1, 2), q(1, 2), q(4, 3), q(-2, 1), q(1, 7)), 37);
        assertClose("F1(7/10; 13/10, 2/5; 29/10; -7/2, -1/2)", new Apfloat("0.54390050649792865339031327368956718307940994"),
                    f1(q(7, 10), q(13, 10), q(2, 5), q(29, 10), q(-7, 2), q(-1, 2)), 37);
        // both arguments next to 1
        assertClose("F1(7/10; 13/10, 2/5; 29/10; 19/20, 97/100)", new Apfloat("2.3056577055598635822526770828022099696652368"),
                    f1(q(7, 10), q(13, 10), q(2, 5), q(29, 10), q(19, 20), q(97, 100)), 36);
    }

    @Test
    public void testComplex()
    {
        Apcomplex expected = new Apcomplex(new Apfloat("1.05285042317427156861046374801316593134511693"),
                                           new Apfloat("0.070649692147503777252044001665247453857302619"));
        assertClose("F1(7/10; 13/10, 2/5; 29/10; 1/5 + 3/10 i, -2/5 i)", expected,
                    f1(q(7, 10), q(13, 10), q(2, 5), q(29, 10), new Apcomplex(q(1, 5), q(3, 10)), new Apcomplex(Apfloat.ZERO, q(-2, 5))), 37);
    }

    @Test
    public void testSymmetry()
    {
        Apcomplex x = q(1, 5),
                  y = q(-3, 1);
        assertClose("F1(a; b1, b2; c; x, y) = F1(a; b2, b1; c; y, x)",
                    f1(q(1, 3), q(1, 2), q(3, 4), q(4, 3), x, y),
                    f1(q(1, 3), q(3, 4), q(1, 2), q(4, 3), y, x), 37);
    }

    @Test
    public void testTerminating()
    {
        // a polynomial in both arguments has no branch cut
        assertClose("F1(-2; 13/10, 2/5; 29/10; 5, 7)", new Apfloat("6.83996463306808134394341290893015030946065429"),
                    f1(q(-2, 1), q(13, 10), q(2, 5), q(29, 10), q(5, 1), q(7, 1)), 37);
        // a polynomial in the first argument
        assertClose("F1(7/10; -3, 2/5; 29/10; 6, 1/4)", new Apfloat("-4.87760499075771127189555387261565236353612779"),
                    f1(q(7, 10), q(-3, 1), q(2, 5), q(29, 10), q(6, 1), q(1, 4)), 36);
        // the same with the arguments exchanged
        assertClose("F1(7/10; 2/5, -3; 29/10; 1/4, 6)", new Apfloat("-4.87760499075771127189555387261565236353612779"),
                    f1(q(7, 10), q(2, 5), q(-3, 1), q(29, 10), q(1, 4), q(6, 1)), 36);
        // a polynomial in each argument
        assertClose("F1(7/10; -3, -2; 29/10; 6, 9)", new Apfloat("-137.351569326158302856394488544515226089693093"),
                    f1(q(7, 10), q(-3, 1), q(-2, 1), q(29, 10), q(6, 1), q(9, 1)), 36);
    }

    @Test
    public void testEqualArguments()
    {
        // F1(a; b1, b2; c; x, x) = 2F1(a, b1 + b2; c; x), also where the terms of the series are large
        Apfloat a = q(30, 1),
                b = q(41, 2),
                c = q(3, 2);
        for (Apfloat x : new Apfloat[] { q(-9, 10), q(-1, 3), q(2, 5), q(-4, 1) })
        {
            assertClose("F1(30; 41/2, 41/2; 3/2; x, x) at " + x,
                        org.apfloat.ApcomplexMath.hypergeometric2F1(a, b.add(b), c, x.precision(60)).precision(PRECISION),
                        f1(a, b, b, c, x, x), 34);
        }
    }

    @Tag("slow")
    @Test
    public void testSeriesOfHypergeometricFunctions()
    {
        // no transformation brings both arguments into the unit circle
        Apcomplex expected = new Apcomplex(new Apfloat("1.19652904329832053515824128370666851865368663"),
                                           new Apfloat("0.918892640333220114619031034699321368593495456"));
        assertClose("F1(7/10; 13/10, 2/5; 29/10; 3/2 + i/2, 1/5)", expected,
                    f1(q(7, 10), q(13, 10), q(2, 5), q(29, 10), new Apcomplex(q(3, 2), q(1, 2)), q(1, 5)), 36);
    }

    @Test
    public void testNotCovered()
    {
        // on the branch cut
        assertThrows(ArithmeticException.class, () -> f1(q(7, 10), q(13, 10), q(2, 5), q(29, 10), q(3, 2), q(1, 5)));
        assertThrows(ArithmeticException.class, () -> f1(q(7, 10), q(13, 10), q(2, 5), q(29, 10), q(1, 5), q(3, 1)));
        // a polynomial in the first argument only, with the second one on the branch cut
        assertThrows(ArithmeticException.class, () -> f1(q(7, 10), q(-3, 1), q(2, 5), q(29, 10), q(6, 1), q(3, 1)));
        // a pole before the series terminates
        assertThrows(ArithmeticException.class, () -> f1(q(-5, 1), q(13, 10), q(2, 5), q(-2, 1), q(1, 5), q(1, 4)));
        // both arguments outside of the unit circle in every transformation
        assertThrows(ArithmeticException.class, () -> f1(q(7, 10), q(13, 10), q(2, 5), q(29, 10),
                                                         new Apcomplex(q(3, 2), q(2, 1)), new Apcomplex(q(3, 2), q(-2, 1))));
    }

    private static Apcomplex euler(Apcomplex a, Apcomplex b1, Apcomplex b2, Apcomplex c, Apcomplex x, Apcomplex y, boolean machine)
    {
        return ApcomplexAppellMath.appellF1EulerIntegral(a, b1, b2, c, x, y, 30, machine);
    }

    @Test
    @Tag("slow")
    public void testEulerIntegralAgainstTheSeries()
    {
        // inside of the unit circle, where the series is summed
        Apcomplex series = f1(q(1, 1), q(2, 1), q(3, 1), q(4, 1), q(1, 10), q(1, 5));
        assertClose("Euler integral F1(1; 2, 3; 4; 1/10, 1/5)", series, euler(q(1, 1), q(2, 1), q(3, 1), q(4, 1), q(1, 10), q(1, 5), false), 28);
        // the double sum reaches machine precision
        assertClose("machine Euler integral F1(1; 2, 3; 4; 1/10, 1/5)", series, euler(q(1, 1), q(2, 1), q(3, 1), q(4, 1), q(1, 10), q(1, 5), true), 12);
        // a transformed argument, with complex parameters
        Apcomplex a = new Apcomplex(q(1, 3), q(1, 4));
        series = f1(a, q(1, 2), q(1, 2), q(4, 3), q(-2, 1), q(1, 7));
        assertClose("Euler integral F1(1/3+I/4; 1/2, 1/2; 4/3; -2, 1/7)", series, euler(a, q(1, 2), q(1, 2), q(4, 3), q(-2, 1), q(1, 7), false), 28);
    }

    @Test
    @Tag("slow")
    public void testEulerIntegralOnTheCut()
    {
        // F1(a; b1, b2; c; x, x) = 2F1(a, b1 + b2; c; x): for x > 1 both take the limit from below the cut
        Apcomplex x = q(2, 1);
        Apcomplex hypergeometric = ApcomplexMath.hypergeometric2F1(q(1, 2), q(5, 6), q(3, 2), x);
        assertClose("Euler integral F1(1/2; 1/2, 1/3; 3/2; 2, 2)", hypergeometric, euler(q(1, 2), q(1, 2), q(1, 3), q(3, 2), x, x, false), 27);
        assertClose("machine Euler integral F1(1/2; 1/2, 1/3; 3/2; 2, 2)", hypergeometric, euler(q(1, 2), q(1, 2), q(1, 3), q(3, 2), x, x, true), 12);
        // Re(c) > Re(a) > 0 doesn't hold
        assertThrows(ArithmeticException.class, () -> euler(q(3, 2), q(1, 2), q(1, 3), q(1, 2), x, x, false));
        // the integral diverges at t = 1/x: the exponent of 1 - x t is -b1 - b2 <= -1
        assertThrows(ArithmeticException.class, () -> euler(q(1, 2), q(1, 2), q(1, 2), q(3, 2), x, x, false));
    }

    @Test
    @Tag("slow")
    public void testMachineEulerIntegralOfAnOscillatingIntegrand()
    {
        // t^(4i) oscillates: the double sum loses more digits than it has, and the integral is computed in apfloat with the digits which cancel
        Apcomplex value = ApcomplexAppellMath.appellF1EulerIntegral(new Apcomplex(q(1, 1), q(4, 1)), q(1, 2), q(1, 4), q(2, 1), new Apcomplex(q(7, 10), q(6, 10)), new Apcomplex(q(-2, 1), q(-11, 2)), 17, true);
        assertClose("machine F1(1+4i; 1/2, 1/4; 2; 0.7+0.6i, -2-5.5i)", new Apcomplex(new Apfloat("0.4999039117913350249201972"), new Apfloat("0.09724314141531394438269001")), value, 15);
    }

    @Test
    @Tag("slow")
    public void testCancellationToZero()
    {
        // the terminating sum cancels completely at the first working precisions: an exact zero is not taken for the value
        assertClose("F1(17/10; -20, -5; 7/10; 999/1000, -3)", new Apfloat("-2.9221376e-53"), f1(q(17, 10), q(-20, 1), q(-5, 1), q(7, 10), q(999, 1000), q(-3, 1)), 25);
        assertClose("F1(17/10; 3/10, -20; 7/10; -3, 999/1000)", new Apfloat("-1.88308152078462929839423976673e-56"), f1(q(17, 10), q(3, 10), q(-20, 1), q(7, 10), q(-3, 1), q(999, 1000)), 25);
        // a sum which is zero: 1 - x - y
        assertTrue(f1(q(-1, 1), q(1, 1), q(1, 1), q(1, 1), q(1, 2), q(1, 2)).isZero(), "F1(-1; 1, 1; 1; 1/2, 1/2)");
    }

    @Test
    public void testF2DoubleSeries()
    {
        // F2(a; b1, b2; b1, c2; x, y) = (1 - x)^(-a) 2F1(a, b2; c2; y/(1 - x))
        Apfloat a = q(1, 3), b1 = q(3, 4), b2 = q(2, 5), c2 = q(7, 4), x = q(1, 5), y = q(1, 3);
        Apfloat oneMinusX = q(1, 1).subtract(x);
        Apcomplex expected = ApcomplexMath.pow(oneMinusX, a.negate()).multiply(
            ApcomplexMath.hypergeometric2F1(a, b2, c2, y.divide(oneMinusX)));
        assertClose("F2 with c1 = b1", expected, ApcomplexAppellMath.appellF2(a, b1, b2, b1, c2, x, y), 36);
    }

    @Test
    public void testF2F3F4InOneVariable()
    {
        Apfloat a = q(1, 2), b = q(2, 3), c = q(9, 4), d = q(5, 3), x = q(2, 5), zero = q(0, 1);
        Apcomplex hypergeometric = ApcomplexMath.hypergeometric2F1(a, b, c, x);
        assertClose("F2(a; b, d; c, d; x, 0)", hypergeometric, ApcomplexAppellMath.appellF2(a, b, d, c, d, x, zero), 37);
        assertClose("F2(a; d, b; d, c; 0, x)", hypergeometric, ApcomplexAppellMath.appellF2(a, d, b, d, c, zero, x), 37);
        assertClose("F3(a, d; b, d; c; x, 0)", hypergeometric, ApcomplexAppellMath.appellF3(a, d, b, d, c, x, zero), 37);
        assertClose("F3(d, a; d, b; c; 0, x)", hypergeometric, ApcomplexAppellMath.appellF3(d, a, d, b, c, zero, x), 37);
        assertClose("F4(a, b; c, d; x, 0)", hypergeometric, ApcomplexAppellMath.appellF4(a, b, c, d, x, zero), 37);
        assertClose("F4(a, b; d, c; 0, x)", hypergeometric, ApcomplexAppellMath.appellF4(a, b, d, c, zero, x), 37);
    }

    @Test
    public void testF2F3F4OutsideOfTheRegion()
    {
        Apfloat one = q(1, 1), two = q(2, 1);
        assertThrows(ArithmeticException.class, () -> ApcomplexAppellMath.appellF2(one, one, one, two, two, q(7, 10), q(3, 5)));
        assertThrows(ArithmeticException.class, () -> ApcomplexAppellMath.appellF3(one, one, one, one, two, q(11, 10), q(1, 5)));
        assertThrows(ArithmeticException.class, () -> ApcomplexAppellMath.appellF4(one, one, two, two, q(1, 2), q(1, 4)));
    }

    @Test
    public void testSumWhichIsNotZero()
    {
        // F2(a; -20, 1; c, 1; x, 0) == 2F1(a, -20; c; x): the terms cancel to 10^-56 of their size
        Apfloat x = new Apfloat("0.999", 17), zero = Apfloat.ZERO;
        assertClose("F2 next to zero", new Apfloat("-2.85418571428571428571428571429e-56"),
                    ApcomplexAppellMath.appellF2(new Apfloat("1.7", 17), new Apfloat(-20, 17), new Apfloat(1, 17), new Apfloat("0.7", 17), new Apfloat(1, 17), x, zero), 11);
    }

    @Test
    public void testEulerIntegralOfExactParameters()
    {
        // F1(1/2; 1, 1; 3/2; x, y) == (x*g(x)-y*g(y))/(x-y) with g(z) == ArcTanh(Sqrt(z))/Sqrt(z)
        Apfloat x = new Apfloat("0.25", Apfloat.INFINITE), y = x.negate(), one = new Apfloat(1, Apfloat.INFINITE);
        Apcomplex expected = ApfloatMath.log(new Apfloat(3, 45)).divide(new Apfloat(2, 45)).add(ApfloatMath.atan(new Apfloat("0.5", 45)));
        assertClose("F1(1/2; 1, 1; 3/2; 1/4, -1/4)", expected,
                    ApcomplexAppellMath.appellF1EulerIntegral(new Apfloat("0.5", Apfloat.INFINITE), one, one, new Apfloat("1.5", Apfloat.INFINITE), x, y, 30, false), 28);
    }

    @Test
    public void testEulerIntegralNextToTheInterval()
    {
        // 1/x == 1/2-I/4000 is next to the path of the integral. F1(1; 1, 1; 2; x, y) as above
        Apcomplex x = new Apcomplex(q(2, 1), q(1, 1000)), y = q(-1, 4), one = q(1, 1);
        Apcomplex expected = ApcomplexMath.log(one.subtract(y)).subtract(ApcomplexMath.log(one.subtract(x))).divide(x.subtract(y));
        assertClose("F1(1; 1, 1; 2; 2+I/1000, -1/4)", expected, euler(one, one, one, q(2, 1), x, y, false), 27);
    }
}
