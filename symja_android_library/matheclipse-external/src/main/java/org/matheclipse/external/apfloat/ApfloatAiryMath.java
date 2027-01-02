package org.matheclipse.external.apfloat;

import org.apfloat.Apfloat;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;
import org.apfloat.FixedPrecisionApfloatHelper;

/**
 * The Airy functions Ai(<i>x</i>) and Bi(<i>x</i>) of a positive argument, and their zeros, which
 * lie on the negative real axis.<p>
 *
 * The functions of a moderate positive argument are the sum of the Maclaurin series, whose terms
 * have a quotient of two small integers and the third power of <i>x</i>.<p>
 *
 * A zero is started from its asymptotic approximation and refined with Newton's method.
 * The second derivative of the functions, <i>x</i> times the function, is zero there as well: a step
 * triples the number of correct digits, and the working precision is raised with it.
 *
 * @see <a href="https://dlmf.nist.gov/9.4">DLMF 9.4</a>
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

    /**
     * Whether {@link #airy(Apfloat, boolean, boolean, long)} is the fast way to a value with the given precision. The
     * terms of the asymptotic expansion get small enough for a larger argument.
     *
     * @param x The argument.
     * @param precision The precision of the result.
     *
     * @return If the argument is positive and of moderate size.
     */

    public static boolean isSeriesArgument(Apfloat x, long precision)
    {
        return x.signum() > 0 && x.scale() < 10 && phase(x) <= 3.0 * precision && precision <= 1000;
    }

    /**
     * An Airy function or its derivative of a positive argument from the Maclaurin series.
     *
     * @param x The argument.
     * @param bi If it is the function Bi(<i>x</i>) and not Ai(<i>x</i>).
     * @param derivative If it is the derivative.
     * @param precision The precision of the result.
     *
     * @return The value.
     *
     * @throws IllegalArgumentException If <i>x</i> isn't positive.
     *
     * @see <a href="https://dlmf.nist.gov/9.4#E1">DLMF 9.4.1</a>
     */

    public static Apfloat airy(Apfloat x, boolean bi, boolean derivative, long precision)
        throws IllegalArgumentException, ApfloatRuntimeException
    {
        if (x.signum() <= 0)
        {
            throw new IllegalArgumentException("Positive argument expected");
        }
        // Ai is the difference of two sums of the size exp(ζ) and has the size exp(-ζ)
        long workingPrecision = precision + 15 + (bi ? 0 : (long) Math.ceil(2.0 * phase(x) / Math.log(10.0)));
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        x = x.precision(workingPrecision);
        Apfloat cube = h.multiply(h.multiply(x, x), x),
                termF = new Apfloat(1, workingPrecision),
                // the terms of the derivatives are divided by x at the end
                termG = x,
                f = (derivative ? Apfloat.ZERO : termF),
                g = termG;
        for (long k = 3; ; k += 3)
        {
            ApfloatHelperShim.checkInterrupted();
            termF = h.divide(h.multiply(termF, cube), new Apint((k - 1) * k));
            termG = h.divide(h.multiply(termG, cube), new Apint(k * (k + 1)));
            f = h.add(f, derivative ? h.multiply(termF, new Apint(k)) : termF);
            g = h.add(g, derivative ? h.multiply(termG, new Apint(k + 1)) : termG);
            if (termF.scale() < f.scale() - workingPrecision - 5 && termG.scale() < g.scale() - workingPrecision - 5)
            {
                break;
            }
        }
        Apfloat[] atZero = airyAtZero(workingPrecision);
        f = h.multiply(atZero[0], f);
        g = h.multiply(atZero[1], g);
        Apfloat value = (bi ? h.multiply(h.sqrt(new Apint(3)), h.add(f, g)) : h.subtract(f, g));
        return (derivative ? h.divide(value, x) : value).precision(precision);
    }

    // ζ = 2/3 x^(3/2)
    private static double phase(Apfloat x)
    {
        return 2.0 / 3.0 * Math.pow(x.doubleValue(), 1.5);
    }

    // Ai(0) and -Ai'(0) with the largest precision so far
    private static volatile Apfloat[] atZero;

    private static Apfloat[] airyAtZero(long precision)
    {
        Apfloat[] values = atZero;
        if (values == null || values[0].precision() < precision)
        {
            FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(precision + 10);
            Apint three = new Apint(3);
            Apfloat root = h.cbrt(three),
                    gamma = h.gamma(h.divide(new Apint(1), three)),
                    // 3^(-2/3) / Γ(2/3), where Γ(1/3) Γ(2/3) = 2π / sqrt(3)
                    first = h.divide(h.multiply(gamma, h.sqrt(three)), h.multiply(h.multiply(root, root), h.multiply(new Apint(2), h.pi()))),
                    // 3^(-1/3) / Γ(1/3)
                    second = h.divide(new Apint(1), h.multiply(root, gamma));
            values = new Apfloat[] {first.precision(precision), second.precision(precision)};
            atZero = values;
        }
        return values;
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
