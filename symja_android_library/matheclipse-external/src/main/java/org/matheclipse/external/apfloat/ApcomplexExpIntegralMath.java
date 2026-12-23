package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.LossOfPrecisionException;

/**
 * The power series of the sine, cosine and exponential integrals for {@link Apcomplex} arguments
 * of moderate size, to a given precision.<p>
 *
 * The general algorithms of <code>ApcomplexMath.sinIntegral()</code> and its relatives take
 * seconds at a few hundred digits even for a small argument. For |<i>z</i>| up to
 * 40 the series are summed instead, with the extra digits which the
 * cancellation of their terms costs: the terms grow to <i>e</i><sup>|z|</sup> before they fall,
 * and a value next to a zero of the function loses digits to the cancellation of the sum against
 * its logarithmic part. The digits lost show in the result, so the sum is repeated with them.
 */

public class ApcomplexExpIntegralMath
{
    private ApcomplexExpIntegralMath()
    {
    }

    // The largest |z| for which the series are used
    private static final double SERIES_MAX_ABS = 40.0;

    // The largest number of digits, beyond those of the growth of the terms, which a value next to a zero may lose
    private static final long MAX_LOST_DIGITS = 2000;

    /**
     * Whether the series of this class are used for <code>z</code>: not at zero, where the
     * logarithmic ones have their pole, and not for a large |<i>z</i>|, where the terms grow to
     * <i>e</i><sup>|z|</sup> before they fall.
     *
     * @param z The argument.
     *
     * @return If the series of this class apply to <code>z</code>.
     */

    public static boolean isSeriesArgument(Apcomplex z)
    {
        if (z.real().signum() == 0 && z.imag().signum() == 0)
        {
            return false;
        }
        return abs(z) <= SERIES_MAX_ABS;
    }

    // |z| as a double: the full precision absolute value is a square root at the precision of z, and only the size is needed
    private static double abs(Apcomplex z)
    {
        return Math.hypot(z.real().doubleValue(), z.imag().doubleValue());
    }

    // The largest |n| for which the imaginary part on the cut is calculated from the gamma function
    private static final double CUT_MAX_ORDER = 10000.0;

    /**
     * Exponential integral E<sub><i>n</i></sub>(<i>z</i>) by the apfloat routine of the helper, with
     * the side of the cut along the negative real axis kept.<p>
     *
     * The precision of the helper is the one of the whole complex number, so that it rounds away an
     * imaginary part which is small against the real part. Two things are lost with that:<p>
     *
     * For an argument next to the cut the side of it: the value on the cut is the one from above.
     * Below the cut E<sub><i>n</i></sub>(<i>z</i>) is the conjugate of the function at the conjugates
     * of <i>n</i> and <i>z</i>.<p>
     *
     * On the cut, for a real <i>n</i>, an imaginary part of the value which is small against its real
     * part. It is -&pi; (-<i>z</i>)<sup><i>n</i>-1</sup> / &Gamma;(<i>n</i>), and zero for a
     * non-positive integer <i>n</i>, where the function has no cut.
     *
     * @param h The helper, which gives the precision.
     * @param n The order.
     * @param z The argument.
     *
     * @return E<sub><i>n</i></sub>(<i>z</i>).
     *
     * @throws ArithmeticException If the apfloat routine has no value.
     */

    public static Apcomplex expIntegralE(FixedPrecisionApfloatHelper h, Apcomplex n, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        if (z.imag().signum() == 0 && z.real().signum() > 0 && n.imag().signum() == 0
            && n.real().compareTo(new Apfloat(LARGE_ORDER, Apfloat.INFINITE, n.radix())) >= 0)
        {
            Apfloat value = largeOrder(h, n.real(), z.real());
            if (value != null)
            {
                return value;
            }
        }
        if (z.real().signum() >= 0)
        {
            return h.expIntegralE(n, z);
        }
        if (z.imag().signum() == 0)
        {
            Apcomplex value = h.expIntegralE(n, z);
            if (n.imag().signum() == 0 && Math.abs(n.real().doubleValue()) <= CUT_MAX_ORDER)
            {
                Apfloat one = new Apfloat(1, Apfloat.INFINITE, z.radix());
                Apfloat reciprocalGamma = ApcomplexHypercombMath.reciprocalGamma(h, n.real()).real();
                Apfloat power = h.pow(z.real().negate(), h.subtract(n.real(), one));
                return new Apcomplex(value.real(), h.multiply(h.multiply(h.pi(), power), reciprocalGamma).negate());
            }
            return value;
        }
        if (z.imag().scale() <= z.real().scale() - h.precision())
        {
            Apcomplex x = z.real();
            if (z.imag().signum() > 0)
            {
                return expIntegralE(h, n, x);
            }
            return expIntegralE(h, n.conj(), x).conj();
        }
        return h.expIntegralE(n, z);
    }

    /**
     * Exponential integral E<sub><i>n</i></sub>(<i>x</i>) for a real order and a real positive
     * argument by the real apfloat routine of the helper, or by a continued fraction for a large
     * order, where that routine sums about <i>n</i> terms.
     *
     * @param h The helper, which gives the precision.
     * @param n The order.
     * @param x The argument, positive.
     *
     * @return E<sub><i>n</i></sub>(<i>x</i>).
     *
     * @throws ArithmeticException If the apfloat routine has no value.
     */

    public static Apfloat expIntegralE(FixedPrecisionApfloatHelper h, Apfloat n, Apfloat x)
        throws ArithmeticException, ApfloatRuntimeException
    {
        if (x.signum() > 0 && n.compareTo(new Apfloat(LARGE_ORDER, Apfloat.INFINITE, n.radix())) >= 0)
        {
            Apfloat value = largeOrder(h, n, x);
            if (value != null)
            {
                return value;
            }
        }
        return h.expIntegralE(n, x);
    }

    // The smallest real order for which a real positive argument goes through the continued fraction of largeOrder()
    private static final long LARGE_ORDER = 1000;

    /**
     * E<sub><i>n</i></sub>(<i>x</i>) for a large real order <i>n</i> and a real <i>x</i> &gt; 0, by the
     * continued fraction<p>
     *
     * E<sub><i>n</i></sub>(<i>x</i>) = <i>e</i><sup>-<i>x</i></sup> / (<i>x</i> + <i>n</i> - 1 <i>n</i> /
     * (<i>x</i> + <i>n</i> + 2 - 2 (<i>n</i> + 1) / (<i>x</i> + <i>n</i> + 4 - ...))),<p>
     *
     * which holds for every <i>n</i> and <i>x</i> &gt; 0. Its <i>k</i>-th quotient is about
     * <i>k</i> / <i>n</i>, so a large order needs only a few terms, where the general routine sums a
     * series of about <i>n</i> terms. The terms are all of one sign, so nothing cancels.
     *
     * @param h The helper, which gives the precision.
     * @param n The order, at least {@link #LARGE_ORDER}.
     * @param x The argument, positive.
     *
     * @return E<sub><i>n</i></sub>(<i>x</i>), or <code>null</code> if the fraction did not converge.
     */

    private static Apfloat largeOrder(FixedPrecisionApfloatHelper h, Apfloat n, Apfloat x)
    {
        long precision = h.precision();
        long working = precision + 10;
        FixedPrecisionApfloatHelper w = new FixedPrecisionApfloatHelper(working);
        Apfloat one = new Apfloat(1, Apfloat.INFINITE, x.radix());
        Apfloat two = new Apfloat(2, Apfloat.INFINITE, x.radix());
        Apfloat tolerance = ApfloatMath.scale(one, -working);
        Apfloat b = w.add(x, n);
        // modified Lentz algorithm
        Apfloat f = b;
        Apfloat c = b;
        Apfloat d = Apfloat.ZERO;
        long maxTerms = 10 * working + 1000;
        for (long k = 1; k <= maxTerms; k++)
        {
            ApfloatHelperShim.checkInterrupted();
            Apfloat kk = new Apfloat(k, Apfloat.INFINITE, x.radix());
            Apfloat a = w.multiply(kk, w.add(n, w.subtract(kk, one))).negate();
            b = w.add(b, two);
            d = w.add(b, w.multiply(a, d));
            c = w.add(b, w.divide(a, c));
            if (d.signum() == 0 || c.signum() == 0)
            {
                return null;
            }
            d = w.divide(one, d);
            Apfloat delta = w.multiply(c, d);
            f = w.multiply(f, delta);
            if (ApfloatMath.abs(w.subtract(delta, one)).compareTo(tolerance) <= 0)
            {
                return h.divide(w.exp(x.negate()), f);
            }
        }
        return null;
    }

    /**
     * Sine integral Si(<i>z</i>) = &sum;<sub>k&ge;0</sub> (-1)<sup>k</sup> <i>z</i><sup>2k+1</sup> / ((2k+1) (2k+1)!).
     *
     * @param z The argument, with {@link #isSeriesArgument(Apcomplex)}, or zero.
     * @param precision The precision of the result.
     *
     * @return Si(<i>z</i>)
     */

    public static Apcomplex sinIntegralSeries(Apcomplex z, long precision)
        throws ApfloatRuntimeException
    {
        return withLogarithm(z, precision, 1, 2, true, false, 0);
    }

    /**
     * Hyperbolic sine integral Shi(<i>z</i>) = &sum;<sub>k&ge;0</sub> <i>z</i><sup>2k+1</sup> / ((2k+1) (2k+1)!).
     *
     * @param z The argument, with {@link #isSeriesArgument(Apcomplex)}, or zero.
     * @param precision The precision of the result.
     *
     * @return Shi(<i>z</i>)
     */

    public static Apcomplex sinhIntegralSeries(Apcomplex z, long precision)
        throws ApfloatRuntimeException
    {
        return withLogarithm(z, precision, 1, 2, false, false, 0);
    }

    /**
     * Cosine integral Ci(<i>z</i>) = &gamma; + log(<i>z</i>) + &sum;<sub>k&ge;1</sub> (-1)<sup>k</sup> <i>z</i><sup>2k</sup> / (2k (2k)!).
     *
     * @param z The argument, with {@link #isSeriesArgument(Apcomplex)}.
     * @param precision The precision of the result.
     *
     * @return Ci(<i>z</i>)
     */

    public static Apcomplex cosIntegralSeries(Apcomplex z, long precision)
        throws ApfloatRuntimeException
    {
        // The first term, k = 1, is negative
        return withLogarithm(z, precision, 2, 2, true, true, 1);
    }

    /**
     * Hyperbolic cosine integral Chi(<i>z</i>) = &gamma; + log(<i>z</i>) + &sum;<sub>k&ge;1</sub> <i>z</i><sup>2k</sup> / (2k (2k)!).
     *
     * @param z The argument, with {@link #isSeriesArgument(Apcomplex)}.
     * @param precision The precision of the result.
     *
     * @return Chi(<i>z</i>)
     */

    public static Apcomplex coshIntegralSeries(Apcomplex z, long precision)
        throws ApfloatRuntimeException
    {
        return withLogarithm(z, precision, 2, 2, false, false, 1);
    }

    /**
     * Exponential integral Ei(<i>z</i>) = &gamma; + (log(<i>z</i>) - log(1/<i>z</i>)) / 2 + &sum;<sub>k&ge;1</sub> <i>z</i><sup>k</sup> / (k k!).<p>
     *
     * The mean of the logarithms is log(<i>z</i>) off the negative real axis and log(-<i>z</i>)
     * on it, where the value is real.
     *
     * @param z The argument, with {@link #isSeriesArgument(Apcomplex)}.
     * @param precision The precision of the result.
     *
     * @return Ei(<i>z</i>)
     */

    public static Apcomplex expIntegralEiSeries(Apcomplex z, long precision)
        throws ApfloatRuntimeException
    {
        return withLogarithm(z, precision, 1, 1, false, false, 2);
    }

    // EulerGamma + logarithm + Sum(+-z^n/(n*n!)) over n = first, first+step, ...
    // The digits lost are those of the largest part (the largest term of the sum, or the logarithm) in front of the value: the terms grow
    // to about e^|z| before they cancel, and a value next to a zero is small against all its parts. The value is accepted when the guard
    // digits cover the loss, otherwise it is computed again with the digits which were lost.
    // negative: whether the first term of the sum is negative; logarithm: 0 for none, 1 for Log(z), 2 for (Log(z)-Log(1/z))/2
    private static Apcomplex withLogarithm(Apcomplex z, long precision, int first, int step, boolean alternating, boolean negative, int logarithm)
    {
        if (z.real().signum() == 0 && z.imag().signum() == 0)
        {
            if (logarithm != 0)
            {
                // Ci, Chi and Ei have a logarithmic singularity at zero
                throw new ArithmeticException("Logarithmic singularity at zero");
            }
            return z;
        }
        double absZ = abs(z);
        long guard = (long) Math.ceil(absZ / Math.log(10.0)) + 10L,
             maxGuard = guard + MAX_LOST_DIGITS;
        double[] largest = new double[1];
        while (true)
        {
            ApfloatHelperShim.checkInterrupted();
            long working = precision + guard;
            Apcomplex w = z.precision(working),
                      sum = powerSeries(w, working, first, step, alternating, largest);
            if (negative)
            {
                sum = sum.negate();
            }
            double scale = largest[0];
            if (logarithm != 0)
            {
                Apcomplex log = ApcomplexMath.log(w);
                if (logarithm == 2)
                {
                    log = log.subtract(ApcomplexMath.log(Apcomplex.ONE.precision(working).divide(w))).divide(new Apfloat(2, working));
                }
                Apfloat euler = ApfloatMath.euler(working);
                scale = Math.max(scale, Math.max(abs(log), euler.doubleValue()));
                sum = sum.add(log).add(euler);
            }
            double magnitude = abs(sum);
            if (magnitude > 0.0)
            {
                long lost = (long) Math.ceil(Math.log10(scale / magnitude));
                if (lost + 5L <= guard)
                {
                    return sum.precision(precision);
                }
                guard = Math.max(guard + 10L, lost + 10L);
            }
            else
            {
                // All digits cancelled: the value is below the working precision
                guard = 2L * guard + precision;
            }
            if (guard > maxGuard)
            {
                throw new LossOfPrecisionException("Complete loss of accurate digits next to a zero", "lossOfPrecision");
            }
        }
    }

    // Sum(+-z^n/(n*n!)) over n = first, first+step, ...; largest[0] receives the absolute value of the largest term
    private static Apcomplex powerSeries(Apcomplex w, long working, int first, int step, boolean alternating, double[] largest)
    {
        // p is z^n/n!
        Apcomplex p = w;
        for (int n = 2; n <= first; n++)
        {
            p = p.multiply(w).divide(new Apfloat(n, working));
        }
        Apcomplex factor = (step == 1 ? w : w.multiply(w));
        if (alternating)
        {
            factor = factor.negate();
        }
        Apcomplex sum = p.divide(new Apfloat(first, working));
        largest[0] = abs(sum);
        double absZ = abs(w);
        for (long n = first; ; n += step)
        {
            long next = n + step;
            Apfloat denominator = (step == 1 ? new Apfloat(next, working) : new Apfloat((n + 1) * next, working));
            p = p.multiply(factor).divide(denominator);
            Apcomplex term = p.divide(new Apfloat(next, working));
            sum = sum.add(term);
            largest[0] = Math.max(largest[0], abs(term));
            // The term is below 10^-working of the sum (or of 1, next to a zero): compared by the scales, which cost nothing
            if (next > absZ && term.scale() <= Math.max(sum.scale(), 1) - working - 1)
            {
                return sum;
            }
        }
    }
}
