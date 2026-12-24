package org.matheclipse.external.apfloat;

import org.junit.jupiter.api.Tag;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.Apint;
import org.apfloat.Aprational;
import org.junit.jupiter.api.Test;

/**
 * Tests of {@link ApcomplexBesselMath}. The expected values were calculated with mpmath.
 */
public class ApcomplexBesselMathTest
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

    @Test
    @Tag("slow")
    public void testBesselY()
    {
        assertClose("Y(0, 5)", new Apfloat("-0.308517625249033780073648984212046611386347062"),
                    ApcomplexBesselMath.besselY(q(0, 1), q(5, 1)), PRECISION - 1);
        // an integer order with a large argument
        assertClose("Y(3, 100)", new Apfloat("0.0234457866877609115602292983749693789144530001"),
                    ApcomplexBesselMath.besselY(q(3, 1), q(100, 1)), PRECISION - 1);
        // the two Bessel functions of the first kind cancel
        assertClose("Y(-5/2, 1/100)", new Apfloat("0.000000531919241095508045723630590451015402313026206"),
                    ApcomplexBesselMath.besselY(q(-5, 2), q(1, 100)), PRECISION - 1);
        assertThrows(ArithmeticException.class, () -> ApcomplexBesselMath.besselY(q(1, 1), q(0, 1)));
    }

    @Test
    public void testLargeArgument()
    {
        // the phase takes twice the digits in front of the decimal point
        assertClose("J(0, 10^100)", new Apfloat("-7.33704873653861571243692861417547889358875997e-51"),
                    ApcomplexBesselMath.besselJ(q(0, 1), new Apfloat("1e100", PRECISION)), PRECISION - 1);
        assertClose("Y(1/3, 10^100)", new Apfloat("6.38371677504482546122359215350099660259871349e-51"),
                    ApcomplexBesselMath.besselY(q(1, 3), new Apfloat("1e100", PRECISION)), PRECISION - 1);
        assertClose("J(5/2, 10^30)", new Apfloat("7.1902884703081171615311395126562876309600011e-17"),
                    ApcomplexBesselMath.besselJ(q(5, 2), new Apfloat("1e30", PRECISION)), PRECISION - 1);
        // Hankel's expansion
        assertClose("J(0, 10^300)", new Apfloat("-6.51054959171479341636564806480688593600489043e-151"),
                    ApcomplexBesselMath.besselJ(q(0, 1), new Apfloat("1e300", PRECISION)), PRECISION - 1);
        assertClose("Y(7, 10^300)", new Apfloat("-6.51054959171479341636564806480688593600489043e-151"),
                    ApcomplexBesselMath.besselY(q(7, 1), new Apfloat("1e300", PRECISION)), PRECISION - 1);
        // which has no digit for an argument of the size of the order
        assertThrows(ArithmeticException.class, () -> ApcomplexAsymptoticMath.besselJY(q(1, 3), q(7, 2)));
        // at a half-integer order the series ends, and the expansion is the function
        assertClose("J(5/2, 7/2)", ApcomplexBesselMath.besselJ(q(5, 2), q(7, 2)), ApcomplexAsymptoticMath.besselJY(q(5, 2), q(7, 2))[0], PRECISION - 2);
        assertThrows(ArithmeticException.class, () -> ApcomplexAsymptoticMath.besselJY(q(10000000000L, 1), new Apfloat("1e16", PRECISION)));
    }

    @Test
    @Tag("slow")
    public void testLargeOrder()
    {
        // the expansion of the library for a large argument cancels about nu^2 / z digits
        assertClose("I(3001/2, 1200)", new Apfloat("3.45349350008928163081519183936231397071671943e149"),
                    ApcomplexBesselMath.besselI(q(3001, 2), q(1200, 1)), PRECISION - 1);
        // the functions of the second kind come from the forward recurrence in the order
        assertClose("K(3001/2, 1200)", new Apfloat("7.535462250520532812124269887825364449936233892e-154"),
                    ApcomplexBesselMath.besselK(q(3001, 2), q(1200, 1)), PRECISION - 1);
    }

    @Test
    @Tag("slow")
    public void testBesselK()
    {
        // an integer order with a large argument
        assertClose("K(2, 60)", new Apfloat("1.46141890810967795320279258525600845013346421e-27"),
                    ApcomplexBesselMath.besselK(q(2, 1), q(60, 1)), PRECISION - 1);
        assertClose("K(1, 40+40i)",
                    new Apcomplex(new Apfloat("-6.42487667971333679293111405641338907580768724e-19"),
                                  new Apfloat("-3.05124579288040251823838207377774884661873657e-19")),
                    ApcomplexBesselMath.besselK(q(1, 1), new Apcomplex(q(40, 1), q(40, 1))), PRECISION - 1);
        assertThrows(ArithmeticException.class, () -> ApcomplexBesselMath.besselK(q(1, 1), q(0, 1)));
    }

    @Test
    public void testSphericalBessel()
    {
        assertClose("j(3, 1/2)", new Apfloat("0.0011740354438675573089672593115209"),
                    ApcomplexBesselMath.sphericalBesselJ(q(3, 1).precision(30), q(1, 2).precision(30)), 28);
        assertClose("y(0, 60)", new Apfloat("0.015873549673585938211563609933216"),
                    ApcomplexBesselMath.sphericalBesselY(q(0, 1), q(60, 1).precision(30)), 28);
    }

    @Test
    public void testIntegerOrderKSeries()
    {
        // the series of an integer order with a medium argument; the values agree with the library
        assertClose("K(2, 7/3+i/5)",
                    new Apcomplex(new Apfloat("0.1469297557115395567094353019210386030278"),
                                  new Apfloat("-0.04372967178818516942729895859146274074594")),
                    ApcomplexBesselMath.besselK(q(2, 1), new Apcomplex(q(7, 3), q(1, 5))), PRECISION - 1);
        assertClose("K(0, 1/1000)", new Apfloat("7.02368880056238134361208006301405511479"),
                    ApcomplexBesselMath.besselK(q(0, 1), q(1, 1000)), PRECISION - 2);
        assertClose("K(-5, 30)", new Apfloat("3.21033351058902624791213491988e-14"),
                    ApcomplexBesselMath.besselK(q(-5, 1), q(30, 1)), 29);
        // 240 digits took seconds with the limit of the library
        Apfloat x = new Aprational(new Apint(7), new Apint(3)).precision(240);
        Apcomplex k = ApcomplexBesselMath.besselK(new Apfloat(1, 240), x);
        assertClose("K(1, 7/3)", new Apfloat("0.091058181224959730298514940143238212584010236177108"), k, 50);
        assertTrue(k.precision() >= 240, "precision " + k.precision());
    }

    @Test
    public void testNextToAZero()
    {
        // The two terms of the expansion for a large argument cancel 27 digits here
        assertClose("J(0, 3 10^17)", new Apfloat("-1.206257010196753704930361159031845537791956298e-36"),
                    ApcomplexBesselMath.besselJ(q(0, 1), new Apfloat("314159265358979323.060866174930501979201943451", 45)), PRECISION - 1);
    }

    @Test
    public void testIntegerOrderSecondKind()
    {
        // The limit of the library took seconds
        assertClose("Y(1, 151)", new Apfloat("-0.05433542651266795000161659610815311387783184887"),
                    ApcomplexBesselMath.besselY(q(1, 1), q(151, 1)), PRECISION - 1);
        assertClose("Y(-3, 41/2)", new Apfloat("-0.0837182006581837403984501612610699426237676009"),
                    ApcomplexBesselMath.besselY(q(-3, 1), q(41, 2)), PRECISION - 1);
    }

    @Test
    public void testLeftHalfPlane()
    {
        // On the cut the real part has its digits as well, although it is 10^78 times smaller than the imaginary one
        Apcomplex k = ApcomplexBesselMath.besselK(q(7, 1), q(-90, 1));
        assertClose("Re K(7, -90)", new Apfloat("-1.416946452768838605184390114084111340196272604e-40"), k.real(), PRECISION - 1);
        assertClose("Im K(7, -90)", new Apfloat("-122806316059385488929711815121723949412.5718342"), k.imag(), PRECISION - 1);
        assertClose("Y(1/3, -70)", new Apcomplex(new Apfloat("-0.01966162318727636284854162152125559706644916508"), new Apfloat("0.1209348567821185401987552093196912554493091399")),
                    ApcomplexBesselMath.besselY(q(1, 3), q(-70, 1)), PRECISION - 1);
        // below the cut, by less than the precision
        assertClose("K(2, -3-0i)", new Apcomplex(new Apfloat("0.06151045847174203765682007145287870829967528154"), new Apfloat("7.053542910173942151592962165440371045767920362")),
                    ApcomplexBesselMath.besselK(q(2, 1), new Apcomplex(q(-3, 1), new Apfloat("-1e-45", PRECISION))), PRECISION - 1);
    }

    @Test
    public void testSeriesWithLargeOrder()
    {
        assertClose("I(1201/4, 312)", new Apfloat("8.159813061663949979834709313000557046866278817e74"),
                    ApcomplexBesselMath.besselI(q(1201, 4), q(312, 1)), PRECISION - 1);
        // An order whose square is large against the argument had no value
        assertClose("J(24691/2, 77)", new Apfloat("4.682957257892760497126068242519061130217259349e-25580"),
                    ApcomplexBesselMath.besselJ(q(24691, 2), q(77, 1)), PRECISION - 1);
    }

    @Test
    public void testBesselZero()
    {
        // The function of the library loses all of its digits at this order
        assertClose("zero of J(100)", new Apfloat("108.8361658984097743630979919904978168862918292"),
                    ApcomplexBesselMath.besselZero(q(100, 1), new Apfloat(108.836), false, PRECISION), PRECISION - 1);
        assertClose("zero of Y(90)", new Apfloat("94.23299816028936122867973886225742086261767575"),
                    ApcomplexBesselMath.besselZero(q(90, 1), new Apfloat(94.2), true, PRECISION), PRECISION - 1);
        Apfloat x = ApcomplexBesselMath.besselZero(new Apfloat(0, 420), new Apfloat(2.404825557695773), false, 400);
        assertTrue(x.precision() == 400);
        assertTrue(ApcomplexBesselMath.besselJ(new Apfloat(0, 400), x).scale() <= -398);
    }

    @Test
    public void testRadix()
    {
        // K(25, 3.5) and K(2, 3.5) in another radix
        for (int order : new int[] { 25, 2 })
        {
            Apcomplex decimal = ApcomplexBesselMath.besselK(new Apfloat(order, 40), new Apfloat("3.5", 40)),
                      hexadecimal = ApcomplexBesselMath.besselK(new Apfloat(order, 40, 16), new Apfloat("3.8", 40, 16));
            assertClose("K(" + order + ", 3.5)", decimal, hexadecimal.real().toRadix(10), 38);
        }
    }
}
