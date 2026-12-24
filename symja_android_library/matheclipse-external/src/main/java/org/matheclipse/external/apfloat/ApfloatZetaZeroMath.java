package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.FixedPrecisionApfloatHelper;

/**
 * The zeros of the Riemann zeta function on the critical line, as the zeros of the real function
 * <code>Z(t) = e<sup>i &theta;(t)</sup> &zeta;(1/2 + i t)</code>.<p>
 *
 * The methods refine a zero which is known to lie between two numbers; counting the zeros, which
 * says which one it is, is not done here.
 *
 * @see <a href="https://dlmf.nist.gov/25.10#i">DLMF 25.10(i)</a>
 */

public class ApfloatZetaZeroMath
{
    // Below this height the Riemann-Siegel formula is not asked
    private static final double RIEMANN_SIEGEL_LIMIT = 5000.0;

    // The digits with which the first iterates of a zero are calculated
    private static final long FIRST_PRECISION = 25;

    private ApfloatZetaZeroMath()
    {
    }

    /**
     * The function <code>Z(t)</code> from the zeta function and the Riemann-Siegel theta function,
     * with an absolute error of about 10<sup>-precision</sup>.
     *
     * @param t The argument, not negative.
     * @param precision The working precision.
     *
     * @return <code>Z(t)</code>
     */

    public static Apfloat z(Apfloat t, long precision)
        throws ApfloatRuntimeException
    {
        double height = t.doubleValue();
        // the digits which the phases t log(k) have in front of the decimal point
        long workingPrecision = precision + (long) Math.ceil(Math.log10(height * Math.log(height + 10.0) + 10.0)) + 6;
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        t = t.precision(workingPrecision);
        Apcomplex zeta = ZetaWorkaround.zeta(new Apcomplex(new Apfloat("0.5", workingPrecision, t.radix()), t));
        Apfloat theta = ApcomplexZetaMath.riemannSiegelTheta(t);
        return h.multiply(ApfloatFastExpLog.exp(new Apcomplex(Apfloat.ZERO, theta), workingPrecision), zeta).real().precision(precision);
    }

    // Z(t), from the Riemann-Siegel formula with its sum of sqrt(t / (2 pi)) terms where that reaches the precision
    private static Apfloat fastZ(Apfloat t, long precision)
    {
        if (t.doubleValue() >= RIEMANN_SIEGEL_LIMIT)
        {
            try
            {
                return ApfloatRiemannSiegelMath.riemannSiegelZ(t.precision(precision));
            }
            catch (ArithmeticException ae)
            {
                // the precision it can reach grows with the height
            }
        }
        return z(t, precision);
    }

    /**
     * The zero of <code>Z(t)</code> between two numbers, with the secant method and a bisection
     * as safeguard: the iterates converge superlinearly, so that a handful of evaluations of
     * <code>Z</code> are needed instead of the 3.3 for every digit of a bisection. An iterate is
     * calculated with the digits which the next one can have.
     *
     * @param lower A number below the zero.
     * @param upper A number above the zero.
     * @param precision The precision of the result.
     *
     * @return The zero.
     *
     * @exception ArithmeticException If <code>Z</code> has the same sign at both numbers.
     */

    public static Apfloat zero(double lower, double upper, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        // The last step is as long as the last digits of the result, or shorter
        long finalPrecision = precision + 5,
             integerDigits = Math.max(1, new Apfloat(upper, FIRST_PRECISION).scale()),
             workingPrecision = Math.min(finalPrecision, FIRST_PRECISION + integerDigits);
        Apfloat a = new Apfloat(lower, Apfloat.INFINITE),
                b = new Apfloat(upper, Apfloat.INFINITE),
                two = new Apfloat(2, Apfloat.INFINITE),
                fa = fastZ(a, workingPrecision),
                fb = fastZ(b, workingPrecision);
        if (fa.signum() * fb.signum() >= 0)
        {
            // An endpoint next to the zero, up to the digits of the result, is the zero
            Apfloat small = ApfloatMath.abs(fa).compareTo(ApfloatMath.abs(fb)) < 0 ? fa : fb;
            if (small.signum() != 0 && small.scale() > integerDigits - precision)
            {
                throw new ArithmeticException("No change of sign between the numbers");
            }
            return (small == fa ? a : b).precision(precision);
        }
        // The two most recent iterates of the secant method; the numbers a and b keep the zero between them
        Apfloat x0 = a,
                fx0 = fa,
                x1 = b,
                fx1 = fb;
        // The number of correct digits which x1 is expected to have after the decimal point
        long expected = 0,
             maxIterations = Math.min(100000L, precision * 4 + 80);
        for (long i = 0; i < maxIterations; i++)
        {
            ApfloatHelperShim.checkInterrupted();
            Apfloat denominator = fx1.subtract(fx0),
                    distance = x1.subtract(x0),
                    step = (denominator.signum() == 0 ? denominator : fx1.precision(finalPrecision).multiply(distance.precision(finalPrecision)).divide(denominator)),
                    x2 = x1.subtract(step).precision(finalPrecision);
            boolean secant = (denominator.signum() != 0 && x2.compareTo(a) >= 0 && x2.compareTo(b) <= 0);
            if (secant)
            {
                if (step.signum() == 0)
                {
                    return x2.precision(precision);
                }
                // The error of x2 is about the product of the lengths of the last two steps and the ratio of the second to twice
                // the first derivative: that is large next to another zero, and shows in the error of x1
                long digits = -step.scale() - distance.scale() - Math.max(0, step.scale() + expected);
                if (step.scale() < 0 && distance.scale() < 0 && digits > finalPrecision - integerDigits)
                {
                    return x2.precision(precision);
                }
                expected = digits;
                // The next step is as accurate as the function at x2
                workingPrecision = Math.max(workingPrecision, Math.min(finalPrecision, digits - step.scale() + integerDigits + 10));
            }
            else
            {
                x2 = a.add(b).divide(two).precision(finalPrecision);
                expected = 0;
            }
            Apfloat fx2 = fastZ(x2, workingPrecision);
            if (fx2.signum() == 0)
            {
                return x2.precision(precision);
            }
            if (fx2.signum() == fa.signum())
            {
                a = x2;
                fa = fx2;
            }
            else
            {
                b = x2;
            }
            x0 = x1;
            fx0 = fx1;
            x1 = x2;
            fx1 = fx2;
        }
        return x1.precision(precision);
    }

    /**
     * The zero of <code>Z(t)</code> between two numbers at which it has different signs, by
     * bisection with {@link #z(Apfloat,long)}.
     *
     * @param a A number below the zero.
     * @param b A number above the zero.
     * @param tolerance The length of the interval at which the bisection ends.
     * @param precision The working precision.
     *
     * @return The middle of the last interval.
     */

    public static Apfloat bisect(Apfloat a, Apfloat b, Apfloat tolerance, long precision)
        throws ApfloatRuntimeException
    {
        Apfloat two = new Apfloat(2, precision),
                fa = z(a, precision),
                middle = a.add(b).divide(two);
        long maxIterations = Math.min(100000L, precision * 4 + 80);
        for (long i = 0; i < maxIterations; i++)
        {
            middle = a.add(b).divide(two);
            Apfloat fm = z(middle, precision);
            if (fm.signum() == 0 || ApfloatMath.abs(b.subtract(a)).compareTo(tolerance) < 0)
            {
                return middle;
            }
            if (fm.signum() == fa.signum())
            {
                a = middle;
                fa = fm;
            }
            else
            {
                b = middle;
            }
        }
        return middle;
    }
}
