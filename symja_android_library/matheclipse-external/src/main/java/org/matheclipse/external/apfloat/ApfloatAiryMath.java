package org.matheclipse.external.apfloat;

import org.apfloat.Apfloat;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;
import org.apfloat.FixedPrecisionApfloatHelper;

/**
 * The zeros of the Airy functions Ai(<i>x</i>) and Bi(<i>x</i>), which lie on the negative
 * real axis.<p>
 *
 * A zero is started from its asymptotic approximation and refined with Newton's method.
 * The second derivative of the functions, <i>x</i> times the function, is zero there as well: a step
 * triples the number of correct digits, and the working precision is raised with it.
 *
 * @see <a href="https://dlmf.nist.gov/9.9">DLMF 9.9</a>
 */

public class ApfloatAiryMath
{
    private ApfloatAiryMath()
    {
    }

    /**
     * The <i>k</i>-th zero of the Airy function Ai(<i>x</i>).
     *
     * @param k The index of the zero, starting from 1.
     * @param precision The precision of the result.
     *
     * @return The zero <i>a</i><sub><i>k</i></sub>.
     *
     * @throws IllegalArgumentException If <i>k</i> is less than 1.
     *
     * @see <a href="https://dlmf.nist.gov/9.9#E6">DLMF 9.9.6</a>
     */

    public static Apfloat airyAiZero(long k, long precision)
        throws IllegalArgumentException, ApfloatRuntimeException
    {
        checkIndex(k);
        // a(k) = -T(3/8 pi (4k - 1))
        return newton(false, k, 1, precision);
    }

    /**
     * The <i>k</i>-th zero of the Airy function Bi(<i>x</i>).
     *
     * @param k The index of the zero, starting from 1.
     * @param precision The precision of the result.
     *
     * @return The zero <i>b</i><sub><i>k</i></sub>.
     *
     * @throws IllegalArgumentException If <i>k</i> is less than 1.
     *
     * @see <a href="https://dlmf.nist.gov/9.9#E10">DLMF 9.9.10</a>
     */

    public static Apfloat airyBiZero(long k, long precision)
        throws IllegalArgumentException, ApfloatRuntimeException
    {
        checkIndex(k);
        // b(k) = -T(3/8 pi (4k - 3))
        return newton(true, k, 3, precision);
    }

    private static void checkIndex(long k)
    {
        if (k < 1)
        {
            throw new IllegalArgumentException("Positive index of the zero expected instead of " + k);
        }
    }

    // The asymptotic approximation T(t) of -x, see https://dlmf.nist.gov/9.9#E18
    private static Apfloat asymptoticT(FixedPrecisionApfloatHelper h, Apfloat t)
    {
        double value = t.doubleValue(),
               t2 = 1.0 / (value * value),
               // The coefficients grow: the first zero of Bi has only the first one
               correction = t2 * (5.0 / 48.0 + (value < 2.0 ? 0.0 : t2 * (-5.0 / 36.0 + t2 * (77125.0 / 82944.0 + t2 * (-108056875.0 / 6967296.0)))));
        Apfloat root = h.cbrt(t);
        return h.multiply(h.multiply(root, root), h.add(new Apint(1), new Apfloat(correction, h.precision())));
    }

    private static Apfloat newton(boolean bi, long k, int offset, long precision)
    {
        // The digits in front of the decimal point of the phase 2/3 |x|^(3/2), which is about pi k, are no digits of the function
        long phaseDigits = Long.toString(k).length() + 1,
             finalPrecision = precision + phaseDigits + 5,
             workingPrecision = Math.min(finalPrecision, phaseDigits + 20);
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        // 3/8 pi (4k - offset)
        Apint index = new Apint(k).multiply(new Apint(4)).subtract(new Apint(offset));
        Apfloat x = asymptoticT(h, h.divide(h.multiply(h.multiply(h.pi(), new Apint(3)), index), new Apint(8))).negate();
        for (int i = 0; i < 100; i++)
        {
            ApfloatHelperShim.checkInterrupted();
            Apfloat delta = step(h, bi, x);
            x = h.subtract(x, delta);
            // The error of x is about x/3 times the third power of the step
            long correct = workingPrecision - phaseDigits;
            if (delta.signum() != 0)
            {
                correct = Math.min(correct, Math.max(0, -3 * delta.scale() - 1));
            }
            if (workingPrecision == finalPrecision && correct > precision)
            {
                return x.precision(precision);
            }
            workingPrecision = Math.min(finalPrecision, Math.max(workingPrecision, 3 * correct + phaseDigits));
            h = new FixedPrecisionApfloatHelper(workingPrecision);
            x = x.precision(workingPrecision);
        }
        throw new ArithmeticException("Newton's method does not converge to the zero of the Airy function");
    }

    /*
     * The quotient of the function and its derivative at the negative x, by the Bessel functions of the orders 1/3 and 2/3 of ζ = 2/3 |x|^(3/2):
     * Ai / Ai' = (J(1/3) + J(-1/3)) / (sqrt|x| (J(2/3) - J(-2/3))) and Bi / Bi' = (J(-1/3) - J(1/3)) / (sqrt|x| (J(2/3) + J(-2/3))),
     * see https://dlmf.nist.gov/9.6#i. The expansion for a large argument makes them cheap for all but the first zeros.
     */
    private static Apfloat step(FixedPrecisionApfloatHelper h, boolean bi, Apfloat x)
    {
        Apint three = new Apint(3);
        Apfloat third = h.divide(new Apint(1), three),
                twoThirds = h.divide(new Apint(2), three),
                root = h.sqrt(x.negate()),
                ζ = h.multiply(h.multiply(twoThirds, x.negate()), root),
                j1 = besselJ(third, ζ),
                j1Minus = besselJ(third.negate(), ζ),
                j2 = besselJ(twoThirds, ζ),
                j2Minus = besselJ(twoThirds.negate(), ζ),
                f = (bi ? h.subtract(j1Minus, j1) : h.add(j1Minus, j1)),
                derivative = (bi ? h.add(j2, j2Minus) : h.subtract(j2, j2Minus));
        return h.divide(f, h.multiply(root, derivative));
    }

    private static Apfloat besselJ(Apfloat ν, Apfloat ζ)
    {
        return ApcomplexBesselMath.besselJ(ν, ζ).real();
    }
}
