package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.Apint;
import org.apfloat.Aprational;
import org.junit.jupiter.api.Test;

/**
 * Tests of {@link ApcomplexOrthogonalPolynomialMath} for large degrees, where the explicit sums
 * cancel. The expected values were calculated with mpmath at 60 digits.
 */
public class ApcomplexOrthogonalPolynomialMathTest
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
        return new Aprational(new Apint(p), new Apint(q)).precision(PRECISION);
    }

    private static Apcomplex c(String real, String imag)
    {
        return new Apcomplex(new Apfloat(real), new Apfloat(imag));
    }

    @Test
    public void testLegendreP()
    {
        assertClose("P(1000, 3/10)", new Apfloat("-0.0256691675079361898775335961185268642956367501"),
                    ApcomplexOrthogonalPolynomialMath.legendreP(1000, q(3, 10), PRECISION), 37);
        // P(-n-1) == P(n)
        assertClose("P(-1001, 3/10)", new Apfloat("-0.0256691675079361898775335961185268642956367501"),
                    ApcomplexOrthogonalPolynomialMath.legendreP(-1001, q(3, 10), PRECISION), 37);
        assertClose("P(40, 3/10+2/5*I)", c("254093.26907495984816280304408976870934733522", "778419.146872720269861505651183854245609698638"),
                    ApcomplexOrthogonalPolynomialMath.legendreP(40, new Apcomplex(q(3, 10), q(2, 5)), PRECISION), 37);
        assertClose("P(0, z)", new Apint(1), ApcomplexOrthogonalPolynomialMath.legendreP(0, q(3, 10), PRECISION), 37);
    }

    @Test
    public void testAssociatedLegendreP()
    {
        assertClose("P(300, 3, 3/10)", new Apfloat("555489.173232984150749770604721070451731371453"),
                    ApcomplexOrthogonalPolynomialMath.legendreP(300, 3, 1, q(3, 10), PRECISION), 36);
        // type 2 is type 1 on (-1, 1)
        assertClose("P(300, 3, 2, 3/10)", new Apfloat("555489.173232984150749770604721070451731371453"),
                    ApcomplexOrthogonalPolynomialMath.legendreP(300, 3, 2, q(3, 10), PRECISION), 36);
        assertClose("P(7, -3, 3/10)", new Apfloat("-0.00040277772458327098370225404964427090660474295"),
                    ApcomplexOrthogonalPolynomialMath.legendreP(7, -3, 1, q(3, 10), PRECISION), 37);
        assertClose("P(5, 2, 3, 2)", new Apint(3465),
                    ApcomplexOrthogonalPolynomialMath.legendreP(5, 2, 3, q(2, 1), PRECISION), 37);
        assertClose("P(5, 6, 3/10)", Apcomplex.ZERO,
                    ApcomplexOrthogonalPolynomialMath.legendreP(5, 6, 1, q(3, 10), PRECISION), 37);
    }

    @Test
    public void testLegendreQ()
    {
        assertClose("Q(300, 3/10)", new Apfloat("-0.0324703308837395788534334504373277248427062657"),
                    ApcomplexOrthogonalPolynomialMath.legendreQ(300, 2, q(3, 10), PRECISION), 37);
        assertThrows(ArithmeticException.class, () -> ApcomplexOrthogonalPolynomialMath.legendreQ(-1, 2, q(3, 10), PRECISION));
    }

    @Test
    public void testGegenbauerC()
    {
        assertClose("C(300, 2, 3/10)", new Apfloat("-101.847511688347993366495145233930787584306848"),
                    ApcomplexOrthogonalPolynomialMath.gegenbauerC(300, new Apint(2), q(3, 10), PRECISION), 37);
        // C(n, 1/2, z) == P(n, z)
        assertClose("C(1000, 1/2, 3/10)", new Apfloat("-0.0256691675079361898775335961185268642956367501"),
                    ApcomplexOrthogonalPolynomialMath.gegenbauerC(1000, q(1, 2), q(3, 10), PRECISION), 37);
    }

    @Test
    public void testJacobiP()
    {
        assertClose("P(300, 1, 2, 3/10)", new Apfloat("-0.120859212882760636587271596278278746513167882"),
                    ApcomplexOrthogonalPolynomialMath.jacobiP(300, new Apint(1), new Apint(2), q(3, 10), PRECISION), 37);
        // a negative integer parameter: the reduction to a positive one
        assertClose("P(300, -1, -1, 3/10)", new Apfloat("-0.0222288840531175298314315035905"),
                    ApcomplexOrthogonalPolynomialMath.jacobiP(300, new Apint(-1), new Apint(-1), q(3, 10), PRECISION), 29);
        // P(4, -1, -1, z) == 3/16-9/8*z^2+15/16*z^4
        assertClose("P(4, -1, -1, 3/10)", q(1, 1).multiply(new Aprational(new Apint(3), new Apint(16)))
                        .subtract(new Aprational(new Apint(9), new Apint(8)).multiply(q(9, 100)))
                        .add(new Aprational(new Apint(15), new Apint(16)).multiply(q(81, 10000))),
                    ApcomplexOrthogonalPolynomialMath.jacobiP(4, new Apint(-1), new Apint(-1), q(3, 10), PRECISION), 37);
        // a+b == -2 without an integer parameter meets a zero coefficient
        assertThrows(ArithmeticException.class, () -> ApcomplexOrthogonalPolynomialMath.jacobiP(5, q(-1, 2), q(-3, 2), q(3, 10), PRECISION));
    }

    @Test
    public void testSphericalHarmonicY()
    {
        assertClose("Y(300, 3, 3/10, 1/5)", c("0.479706125700756673362823175567653026946922866", "0.328184617778874331302948626800878541950832363"),
                    ApcomplexOrthogonalPolynomialMath.sphericalHarmonicY(300, 3, q(3, 10), q(1, 5), PRECISION), 36);
        assertClose("Y(3, 4, 3/10, 1/5)", Apcomplex.ZERO,
                    ApcomplexOrthogonalPolynomialMath.sphericalHarmonicY(3, 4, q(3, 10), q(1, 5), PRECISION), 37);
    }

    @Test
    public void testZernikeR()
    {
        assertClose("R(150, 2, 3/10)", new Apfloat("-0.0347418253888635605500513591495994900265310445"),
                    ApcomplexOrthogonalPolynomialMath.zernikeR(150, 2, q(3, 10), PRECISION), 37);
        assertClose("R(151, 2, 3/10)", Apcomplex.ZERO,
                    ApcomplexOrthogonalPolynomialMath.zernikeR(151, 2, q(3, 10), PRECISION), 37);
        assertThrows(ArithmeticException.class, () -> ApcomplexOrthogonalPolynomialMath.zernikeR(3, 4, q(3, 10), PRECISION));
    }

    @Test
    public void testLegendreQOffTheCut()
    {
        // Q_n is the minimal solution away from (-1, 1): the forward recurrence needs the digits P_n grows by
        assertClose("Q(60, type 3, 10)", new Apfloat("1.15077844864114620512976470537e-80"), ApcomplexOrthogonalPolynomialMath.legendreQ(60, 3, q(10, 1), 30), 28);
        assertClose("Q(200, type 3, 3/2)", new Apfloat("1.3133146368921335852656274385e-85"), ApcomplexOrthogonalPolynomialMath.legendreQ(200, 3, q(3, 2), 30), 28);
    }

    @Test
    public void testLegendrePTypeThreeNegativeOrder()
    {
        // type 3: P^-m = (n-m)!/(n+m)! P^m without the factor (-1)^m of types 1 and 2
        assertClose("P(2, -1, type 3, 5/2)", new Apfloat("2.864109809347400004117529496080005305615"), ApcomplexOrthogonalPolynomialMath.legendreP(2, -1, 3, q(5, 2), 30), 28);
        assertClose("P(2, -1, type 2, 1/2)", new Apfloat("0.216506350946109661690930792688"), ApcomplexOrthogonalPolynomialMath.legendreP(2, -1, 2, q(1, 2), 30), 28);
    }

    @Test
    public void testSphericalHarmonicYOutsideOfZeroToPi()
    {
        // the analytic function of theta, -1/2 Sqrt(15/(2 Pi)) E^(I phi) Cos(theta) Sin(theta)
        assertClose("Y(2, 1, 4, 1/2)", new Apcomplex(new Apfloat("-0.335380082390436014961113992565"), new Apfloat("-0.183218974053910796624288193967")),
                    ApcomplexOrthogonalPolynomialMath.sphericalHarmonicY(2, 1, q(4, 1), q(1, 2), 30), 28);
    }

    @Test
    public void testNextToAZero()
    {
        // the last step of the recurrence cancels more digits than the guard digits
        assertClose("T(5, z)", new Apfloat("5.60727936541192590484675461815e-29"), ApcomplexOrthogonalPolynomialMath.chebyshevT(5, new Apfloat("0.58778525229247312916870595463", 60), 17), 16);
        assertClose("P(3, z)", new Apfloat("6.02335002469768250455040474557e-32"), ApcomplexOrthogonalPolynomialMath.legendreP(3, new Apfloat("0.7745966692414833770358530799565", 60), 17), 16);
        assertClose("P(5, 0)", Apcomplex.ZERO, ApcomplexOrthogonalPolynomialMath.legendreP(5, Apfloat.ZERO, 17), 16);
        assertClose("P(2, 1, z) next to 1", new Apfloat("-1.34164078649987381784550403353e-12"), ApcomplexOrthogonalPolynomialMath.legendreP(2, 1, 2, new Apfloat("0.9999999999999999999999999", 60), 17), 16);
    }

    @Test
    public void testUnstableRecurrence()
    {
        // a negative parameter: the forward recurrence loses all of the digits
        assertClose("C(60, -81/2, 3/10)", new Apfloat("8800319953104.1488229071027976199847"), ApcomplexOrthogonalPolynomialMath.gegenbauerC(60, new Apfloat("-40.5", 60), new Apfloat("0.3", 60), 17), 16);
        // a+b next to an integer at which a coefficient is zero
        assertClose("P(10, -7/2, b, 3/10)", new Apfloat("0.00533248385097662802169773277538"),
                    ApcomplexOrthogonalPolynomialMath.jacobiP(10, new Apfloat("-3.5", 60), new Apfloat("-4.4999999999999", 60), new Apfloat("0.3", 60), 17), 16);
    }

    @Test
    public void testChebyshevTOfLargeDegree()
    {
        assertClose("T(10^12+1, 7/10)", new Apfloat("-0.93890979422561420593866390144829282"), ApcomplexOrthogonalPolynomialMath.chebyshevT(1000000000001L, q(7, 10), 30), 28);
        // T(n, z) == P(n, -1/2, -1/2, z)/P(n, -1/2, -1/2, 1)
        for (int n = 0; n < 12; n++)
        {
            Apcomplex z = new Apcomplex(q(6, 5), q(-1, 3));
            assertClose("T(" + n + ", z)", ApcomplexOrthogonalPolynomialMath.jacobiP(n, q(-1, 2), q(-1, 2), z, 30).divide(ApcomplexOrthogonalPolynomialMath.jacobiP(n, q(-1, 2), q(-1, 2), new Apint(1), 30)),
                        ApcomplexOrthogonalPolynomialMath.chebyshevT(-n, z, 30), 28);
        }
    }

    @Test
    public void testLegendreQOfALargeArgument()
    {
        // the two logarithms cancel
        assertClose("Q(1, type 3, 10^20)", new Apfloat("3.33333333333333333333333333333e-41"), ApcomplexOrthogonalPolynomialMath.legendreQ(1, 3, new Apfloat("1e20", 60), 17), 16);
    }
}
