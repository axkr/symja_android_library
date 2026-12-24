package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.junit.jupiter.api.Test;

/**
 * Tests of {@link ApfloatFastExpLog} against the functions of the library with more digits.
 */
public class ApfloatFastExpLogTest
{
    private static void assertClose(String message, Apcomplex expected, Apcomplex actual, long digits)
    {
        Apcomplex difference = expected.subtract(actual);
        if (difference.real().signum() == 0 && difference.imag().signum() == 0)
        {
            return;
        }
        assertTrue(difference.scale() <= expected.scale() - digits, message + ": expected " + expected + " but was " + actual);
    }

    @Test
    public void testExp()
    {
        assertClose("exp(-12.3456789)", new Apfloat("0.000004348503043588362307752690837253126638207"), ApfloatFastExpLog.exp(new Apfloat("-12.3456789", 60), 40), 39);
        assertClose("exp(1.25-7.5*I)", new Apcomplex(new Apfloat("1.209876140413029359442382402914786100458"), new Apfloat("-3.273941613035080548438709695835203108094")),
                    ApfloatFastExpLog.exp(new Apcomplex(new Apfloat("1.25", 60), new Apfloat("-7.5", 60)), 38), 37);
        assertClose("exp(0)", new Apfloat(1), ApfloatFastExpLog.exp(Apfloat.ZERO, 40), 39);
    }

    @Test
    public void testLog()
    {
        assertClose("log(-3.5+I/1000)", new Apcomplex(new Apfloat("1.252763009311692860327944731548311013603"), new Apfloat("3.141306939311853490754347259036299786585")),
                    ApfloatFastExpLog.log(new Apcomplex(new Apfloat("-3.5", 60), new Apfloat("0.001", 60)), 38), 37);
        assertThrows(ArithmeticException.class, () -> ApfloatFastExpLog.log(Apcomplex.ZERO, 40));
    }

    @Test
    public void testRandomValues()
    {
        Random random = new Random(4711);
        for (int i = 0; i < 40; i++)
        {
            long precision = 15 + random.nextInt(120);
            Apfloat re = new Apfloat((random.nextDouble() - 0.5) * Math.pow(10, random.nextInt(7) - 4), precision + 30),
                    im = new Apfloat((random.nextDouble() - 0.5) * Math.pow(10, random.nextInt(7) - 4), precision + 30);
            Apcomplex z = new Apcomplex(re, im);
            assertClose("exp(" + re + ")", ApfloatMath.exp(re), ApfloatFastExpLog.exp(re, precision), precision - 1);
            assertClose("exp(" + z + ")", ApcomplexMath.exp(z), ApfloatFastExpLog.exp(z, precision), precision - 1);
            assertClose("log(" + z + ")", ApcomplexMath.log(z), ApfloatFastExpLog.log(z, precision), precision - 1);
        }
    }
}
