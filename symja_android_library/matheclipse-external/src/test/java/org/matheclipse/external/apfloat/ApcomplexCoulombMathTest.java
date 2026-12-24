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
 * Tests of {@link ApcomplexCoulombMath}. The expected values were calculated with mpmath.
 */
public class ApcomplexCoulombMathTest
{
    private static final long PRECISION = 30;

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

    private static Apfloat q(long p, long q)
    {
        return new Aprational(new Apint(p), new Apint(q)).precision(PRECISION);
    }

    @Test
    public void testCoulombF()
    {
        assertClose("F(0, 1/3, 7)", new Apfloat("-0.336986201275319163755964283097711004053033812"), ApcomplexCoulombMath.coulombF(q(0, 1).precision(PRECISION), q(1, 3), q(7, 1)), PRECISION - 2);
        assertClose("F(2, -2, 7)", new Apfloat("0.907006881603599837927793522678357740667908027"), ApcomplexCoulombMath.coulombF(q(2, 1), q(-2, 1), q(7, 1)), PRECISION - 2);
        // without a charge
        assertClose("F(1, 0, 2)", new Apfloat("0.870795549959983234695578162456634611117128257"), ApcomplexCoulombMath.coulombF(q(1, 1), Apcomplex.ZERO, q(2, 1)), PRECISION - 2);
    }

    @Test
    @Tag("slow")
    public void testCoulombG()
    {
        assertClose("G(0, 1/3, 7)", new Apfloat("0.968058102171807368337512934044627833299697106"), ApcomplexCoulombMath.coulombG(Apcomplex.ZERO, q(1, 3), q(7, 1)), PRECISION - 2);
        assertClose("G(1/2, -2, 1/2)", new Apfloat("0.234942048659657340825208834042188165609117717"), ApcomplexCoulombMath.coulombG(q(1, 2), q(-2, 1), q(1, 2)), PRECISION - 2);
        assertThrows(ArithmeticException.class, () -> ApcomplexCoulombMath.coulombG(q(1, 1), q(1, 1), q(-2, 1)));
    }

    @Test
    public void testComplexOrderSign()
    {
        // the square root of Gamma(L+1+i eta) Gamma(L+1-i eta) through the logarithms: the principal square root has the other sign here.
        Apcomplex value = ApcomplexCoulombMath.coulombF(new Apcomplex(q(2, 1), q(3, 1)), new Apcomplex(q(-3, 2), q(1, 1)), q(13, 10));
        assertClose("F(2+3i, -3/2+i, 13/10)", new Apcomplex(new Apfloat("4.52596321134571303031988677781"), new Apfloat("3.85424050475954176680062957668")), value, 28);
    }

    @Test
    public void testCoulombGLeftHalfPlane()
    {
        // The continuation from the positive real axis: the confluent functions have their cuts on the imaginary axis
        assertClose("G(1/3, -5/2, -3-2i)", new Apcomplex(new Apfloat("648.2173135923761368309589397654182495909719663"), new Apfloat("-550.8265823331636425531910130380826972540452488")),
                    ApcomplexCoulombMath.coulombG(q(1, 3), q(-5, 2), new Apcomplex(q(-3, 1), q(-2, 1))), PRECISION - 2);
        assertClose("G(2/3, 3/4, -7+i)", new Apcomplex(new Apfloat("-3.022386335486367500575342724640549528226464029"), new Apfloat("1.700636712745703618459191310458147213463491034")),
                    ApcomplexCoulombMath.coulombG(q(2, 3), q(3, 4), new Apcomplex(q(-7, 1), q(1, 1))), PRECISION - 2);
    }

    @Test
    public void testLargeArgument()
    {
        assertClose("F(3, 1/2, 500)", new Apfloat("0.6851596080207142100334120513565886583423274741"), ApcomplexCoulombMath.coulombF(q(3, 1), q(1, 2), q(500, 1)), PRECISION - 2);
        assertClose("G(1/3, 1/2, 500)", new Apfloat("0.9244114785015637315256698246244952268170045917"), ApcomplexCoulombMath.coulombG(q(1, 3), q(1, 2), q(500, 1)), PRECISION - 2);
    }

    @Test
    public void testRealValue()
    {
        assertTrue(ApcomplexCoulombMath.coulombF(q(5, 1), q(1000, 1), q(1, 1)).imag().signum() == 0);
        assertTrue(ApcomplexCoulombMath.coulombF(q(1, 2), q(-3, 1), q(9, 1)).imag().signum() == 0);
    }
}
