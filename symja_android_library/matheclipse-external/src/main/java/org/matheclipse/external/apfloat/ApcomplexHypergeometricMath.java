package org.matheclipse.external.apfloat;

import org.apfloat.FixedPrecisionApcomplexHelper;
import org.apfloat.Apint;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.function.Function;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.InfiniteExpansionException;
import org.apfloat.LossOfPrecisionException;

/**
 * Generalized hypergeometric functions with parameters, at which the series of the library
 * doesn't serve.
 */

public class ApcomplexHypergeometricMath
{
    /** The most guard digits of a machine-precision Gauss hypergeometric function. */
    private static final long MAX_MACHINE_GUARD_DIGITS = 60;

    /** The largest parameter with which the library loses no more than a few digits. */
    private static final double MAX_TRUSTED_PARAMETER = 8.0;

    /** The most digits which are added for terms that cancel. */
    private static final double MAX_EXTRA_DIGITS = 5000.0;

    private ApcomplexHypergeometricMath()
    {
    }

    /**
     * The Gauss hypergeometric function of real arguments, to be rounded to a machine number. Next to
     * <i>z</i> = 1 the transformations of the series lose about log<sub>10</sub>(1 / |1 - <i>z</i>|) digits,
     * which are added as guard digits.
     *
     * @param a The first parameter.
     * @param b The second parameter.
     * @param c The third parameter.
     * @param z The argument.
     * @param precision The precision of the result.
     *
     * @return The value.
     */

    public static Apfloat hypergeometric2F1Machine(Apfloat a, Apfloat b, Apfloat c, Apfloat z, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return hypergeometric2F1(a, b, c, z, precision + nearOneGuardDigits(z));
    }

    /**
     * The Gauss hypergeometric function of real arguments.
     *
     * @param a The first parameter.
     * @param b The second parameter.
     * @param c The third parameter.
     * @param z The argument.
     * @param precision The precision of the result.
     *
     * @return The value.
     *
     * @throws ArithmeticException If the value is not real or not finite.
     */

    public static Apfloat hypergeometric2F1(Apfloat a, Apfloat b, Apfloat c, Apfloat z, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return checked(h -> h.hypergeometric2F1(a, b, c, z), precision, a, b, c).real();
    }

    /**
     * The Gauss hypergeometric function. The library sums the series at the precision of its result, which has no
     * correct digit where the terms for large parameters cancel. With such parameters two working precisions have to
     * give the same value.
     *
     * @param a The first parameter.
     * @param b The second parameter.
     * @param c The third parameter.
     * @param z The argument.
     * @param precision The precision of the result.
     *
     * @return The value.
     */

    public static Apcomplex hypergeometric2F1(Apcomplex a, Apcomplex b, Apcomplex c, Apcomplex z, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return checked(h -> h.hypergeometric2F1(a, b, c, z), precision, a, b, c);
    }

    /**
     * The regularized Gauss hypergeometric function of real arguments.
     *
     * @param a The first parameter.
     * @param b The second parameter.
     * @param c The third parameter.
     * @param z The argument.
     * @param precision The precision of the result.
     *
     * @return The value.
     *
     * @throws ArithmeticException If the value is not real or not finite.
     */

    public static Apfloat hypergeometric2F1Regularized(Apfloat a, Apfloat b, Apfloat c, Apfloat z, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return checked(h -> h.hypergeometric2F1Regularized(a, b, c, z), precision, a, b, c).real();
    }

    /**
     * The regularized Gauss hypergeometric function.
     *
     * @param a The first parameter.
     * @param b The second parameter.
     * @param c The third parameter.
     * @param z The argument.
     * @param precision The precision of the result.
     *
     * @return The value.
     */

    public static Apcomplex hypergeometric2F1Regularized(Apcomplex a, Apcomplex b, Apcomplex c, Apcomplex z, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return checked(h -> h.hypergeometric2F1Regularized(a, b, c, z), precision, a, b, c);
    }

    /**
     * The value of a function of the library, which is trusted for small parameters. For larger ones the working
     * precision is raised until two of them give the same value.
     */
    static Apcomplex checked(Function<FixedPrecisionApfloatHelper, Apcomplex> function, long precision, Apcomplex... parameters)
        throws ArithmeticException, ApfloatRuntimeException
    {
        double size = 0.0;
        for (Apcomplex parameter : parameters)
        {
            size = Math.max(size, ApcomplexMath.abs(parameter).doubleValue());
        }
        if (size <= MAX_TRUSTED_PARAMETER)
        {
            try
            {
                return function.apply(new FixedPrecisionApfloatHelper(precision));
            }
            catch (LossOfPrecisionException lope)
            {
                // Take more digits
            }
        }
        long maxExtraPrecision = (long) Math.min(MAX_EXTRA_DIGITS, 16.0 * (ApfloatHelperShim.EXTRA_PRECISION + size));
        return GuardDigitsHelper.evaluate(workingPrecision -> function.apply(new FixedPrecisionApfloatHelper(workingPrecision)),
                                          precision, ApfloatHelperShim.EXTRA_PRECISION, maxExtraPrecision);
    }

    /**
     * The Gauss hypergeometric function of complex arguments, to be rounded to a machine number. Next to
     * <i>z</i> = 1 guard digits are added as for real arguments. A real or imaginary part much smaller than the
     * other one has fewer correct digits, so then the value is computed once more with as many digits more as
     * the parts differ in size.
     *
     * @param a The first parameter.
     * @param b The second parameter.
     * @param c The third parameter.
     * @param z The argument.
     * @param precision The precision of the larger part of the result.
     *
     * @return The value.
     */

    public static Apcomplex hypergeometric2F1Machine(Apcomplex a, Apcomplex b, Apcomplex c, Apcomplex z, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long workingPrecision = precision + nearOneGuardDigits(z);
        Apcomplex result = hypergeometric2F1(a, b, c, z, workingPrecision);
        if (result.real().signum() != 0 && result.imag().signum() != 0)
        {
            double difference = Math.abs(ApfloatNumbers.log10Abs(result.real()) - ApfloatNumbers.log10Abs(result.imag()));
            if (difference > 3)
            {
                long partDigits = Math.min(MAX_MACHINE_GUARD_DIGITS, (long) Math.ceil(difference));
                result = hypergeometric2F1(a, b, c, z, workingPrecision + partDigits);
            }
        }
        return result;
    }

    private static long nearOneGuardDigits(Apcomplex z)
    {
        double log10Distance = ApfloatNumbers.log10Abs(z.subtract(Apcomplex.ONE));
        if (log10Distance == Double.NEGATIVE_INFINITY || !(log10Distance < -0.3))
        {
            return 0;
        }
        return Math.min(MAX_MACHINE_GUARD_DIGITS, 3 + (long) Math.ceil(-log10Distance));
    }

    /**
     * The generalized hypergeometric function
     * <sub><i>p</i></sub><i>F</i><sub><i>p</i></sub>(1, &hellip;, 1; 2, &hellip;, 2; <i>z</i>)
     * with <i>p</i> ones and <i>p</i> twos, which is the entire function
     * &sum; <i>z</i><sup><i>k</i></sup> / ((<i>k</i> + 1)<sup><i>p</i></sup> <i>k</i>!).<p>
     *
     * For <i>z</i> far to the left the terms grow to about <i>e</i><sup>|<i>z</i>|</sup>
     * before they cancel, so the sum is accumulated with |<i>z</i>| / log(radix) extra digits:
     * the time and the memory grow with |<i>z</i>|.
     *
     * @param p The number of ones, and of twos.
     * @param z The argument.
     *
     * @return The value, to the precision of the argument.
     *
     * @throws ArithmeticException If the terms don't decrease within the number of terms which the size of the argument asks for.
     */

    public static Apcomplex hypergeometricOnesTwos(int p, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = z.precision();
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate hypergeometric function to infinite precision", "hypergeometric.infinitePrecision");
        }
        int radix = z.radix();
        double absZ = ApcomplexMath.abs(z).doubleValue();
        long guardDigits = (long) (absZ / Math.log(radix)) + 10,
             workingPrecision = ApfloatHelperShim.extendPrecision(precision, guardDigits),
             // The terms grow until k is about |z| and decrease at least geometrically from 2 |z| on
             maxIterations = 2 * (long) absZ + 4 * workingPrecision + 100;
        z = ApfloatHelperShim.ensurePrecision(z, workingPrecision);
        Apcomplex term = new Apfloat(1, workingPrecision, radix),
                  sum = term;
        Apfloat maxAbs = ApfloatHelperShim.ONES[radix],
                // Relative to the largest term, not to the result: the guard digits are for the difference
                epsilon = ApfloatMath.scale(new Apfloat(1, workingPrecision, radix), -workingPrecision);
        for (long k = 1; ; k++)
        {
            if ((k & 63) == 0)
            {
                ApfloatHelperShim.checkInterrupted();
            }
            if (k > maxIterations)
            {
                throw new ArithmeticException("Hypergeometric series does not converge");
            }
            // z^k / k!
            term = term.multiply(z).divide(new Apfloat(k, workingPrecision, radix));
            Apcomplex summand = term.divide(ApfloatMath.pow(new Apfloat(k + 1, workingPrecision, radix), p));
            sum = sum.add(summand);
            Apfloat absSummand = ApcomplexMath.abs(summand);
            if (absSummand.compareTo(maxAbs) > 0)
            {
                maxAbs = absSummand;
            }
            else if (k > absZ && absSummand.compareTo(maxAbs.multiply(epsilon)) < 0)
            {
                break;
            }
        }
        return ApfloatHelperShim.limitPrecision(sum, precision);
    }

    // Most extra digits which are added for the cancellation of a series
    private static final long MAX_EXTRA_PRECISION = 1000;

    // Most terms of a series
    private static final long MAX_TERMS = 200000;

    // Most terms of the series next to the unit circle, where its Levin transform doesn't converge
    private static final double MAX_SLOW_TERMS = 50000.0;

    // The transformation of 1F1 from the left half plane is taken from this distance of the imaginary axis on
    private static final double MIN_KUMMER_ARGUMENT = 5.0;

    // The series in z is summed up to this size of z, and the series in 1/z from the inverse of it
    private static final double SERIES_RADIUS = 0.99;

    /**
     * Generalized hypergeometric function
     * <sub><i>p</i></sub><i>F</i><sub><i>q</i></sub>(<i>a</i><sub>1</sub>, &hellip;, <i>a</i><sub><i>p</i></sub>;
     * <i>b</i><sub>1</sub>, &hellip;, <i>b</i><sub><i>q</i></sub>; <i>z</i>).<p>
     *
     * The series is summed with the digits which its terms cancel. For <i>p</i> = <i>q</i> + 1
     * and |<i>z</i>| &gt; 1 the function is continued with the expansion in 1 / <i>z</i>; on the
     * cut along the real axis from 1 it has the value from below. Next to the unit circle,
     * and for <i>p</i> &gt; <i>q</i> + 1 unless the series terminates, there is no result.
     *
     * @param a The upper parameters.
     * @param b The lower parameters.
     * @param z The argument.
     *
     * @return The value, to the smallest precision of the parameters and the argument.
     *
     * @throws ArithmeticException If the function is infinite, or cannot be calculated at the argument.
     *
     * @see <a href="https://dlmf.nist.gov/16.2">DLMF 16.2</a>
     * @see <a href="https://dlmf.nist.gov/16.8#E8">DLMF 16.8.8</a>, the expansion in 1 / <i>z</i>
     */

    public static Apcomplex hypergeometricPFQ(Apcomplex[] a, Apcomplex[] b, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = z.precision();
        for (Apcomplex x : a)
        {
            precision = Math.min(precision, x.precision());
        }
        for (Apcomplex x : b)
        {
            precision = Math.min(precision, x.precision());
        }
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate hypergeometric function to infinite precision", "hypergeometric.infinitePrecision");
        }
        int radix = z.radix();
        Apcomplex one = new Apfloat(1, precision, radix);
        if (z.isZero())
        {
            return one;
        }
        // Parameters which are both above and below cancel, except a non-positive integer -n: then the series ends
        // with the term of z^n, before the term 0/0: 1F1(-2; -2; z) = 1 + z + z^2/2
        List<Apcomplex> upper = new ArrayList<Apcomplex>(Arrays.asList(a)),
                        lower = new ArrayList<Apcomplex>(Arrays.asList(b));
        for (Iterator<Apcomplex> i = upper.iterator(); i.hasNext();)
        {
            Apcomplex x = i.next();
            if (!ApfloatNumbers.isNonPositiveInteger(x) && lower.remove(x))
            {
                i.remove();
            }
        }
        a = upper.toArray(new Apcomplex[0]);
        b = lower.toArray(new Apcomplex[0]);

        // A non-positive integer above ends the series, one below is a pole unless the series ends before it
        long last = -1;
        for (Apcomplex x : a)
        {
            if (x.isZero())
            {
                return one;
            }
            if (ApfloatNumbers.isNonPositiveInteger(x))
            {
                long n = x.real().negate().longValue();
                last = (last < 0 ? n : Math.min(last, n));
            }
        }
        for (Apcomplex x : b)
        {
            if (ApfloatNumbers.isNonPositiveInteger(x) && (last < 0 || x.real().negate().longValue() < last))
            {
                throw new ArithmeticException("Hypergeometric function is infinite");
            }
        }
        double size = ApcomplexMath.abs(z).doubleValue();
        if (last < 0)
        {
            if (a.length == 1 && b.length == 0)
            {
                // 1F0(a; ; z) = (1 - z)^(-a)
                long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
                Apcomplex difference = ApfloatHelperShim.ONES[radix].subtract(z),
                          exponent = ApfloatHelperShim.ensurePrecision(a[0], workingPrecision).negate();
                if (!difference.isZero())
                {
                    return ApfloatHelperShim.limitPrecision(ApcomplexMath.pow(ApfloatHelperShim.ensurePrecision(difference, workingPrecision), exponent), precision);
                }
                if (exponent.real().signum() > 0)
                {
                    return Apcomplex.ZERO;
                }
                throw new ArithmeticException("Hypergeometric function is infinite");
            }
            if (a.length > b.length + 1)
            {
                throw new ArithmeticException("Hypergeometric series diverges");
            }
            if (a.length == b.length + 1 && size > SERIES_RADIUS)
            {
                if (size < 1.0 / SERIES_RADIUS)
                {
                    Apcomplex result = unitCircle(a, b, z, precision);
                    if (result != null)
                    {
                        return result;
                    }
                    if (!(ApfloatHelperShim.extendPrecision(precision) * Math.log(radix) <= MAX_SLOW_TERMS * Math.abs(Math.log(size))))
                    {
                        throw new ArithmeticException("Hypergeometric series next to the unit circle");
                    }
                }
                if (size > 1.0)
                {
                    return inverseArgument(a, b, z, precision);
                }
            }
            if (a.length == 1 && b.length == 1 && z.real().doubleValue() < -MIN_KUMMER_ARGUMENT)
            {
                // 1F1(a; b; z) = e^z 1F1(b-a; b; -z), whose terms don't cancel
                long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
                Apcomplex difference = b[0].subtract(a[0]),
                          x = ApfloatHelperShim.ensurePrecision(z, workingPrecision);
                a = ensurePrecision(new Apcomplex[] { difference }, workingPrecision);
                b = ensurePrecision(b, workingPrecision);
                return ApfloatHelperShim.limitPrecision(ApcomplexMath.exp(x).multiply(hypergeometricPFQ(a, b, x.negate())), precision);
            }
        }
        if (last < 0 && a.length <= b.length)
        {
            // The largest term has about this many digits, which is what the terms cancel on the left
            double digits = (b.length + 1 - a.length) * Math.pow(size, 1.0 / (b.length + 1 - a.length)) / Math.log(radix);
            if (digits > (z.real().signum() < 0 ? 1 : 3) * (double) MAX_EXTRA_PRECISION)
            {
                throw new ArithmeticException("Hypergeometric series needs too many digits at this argument");
            }
        }
        long extraPrecision = ApfloatHelperShim.EXTRA_PRECISION / 2;
        while (true)
        {
            long workingPrecision = ApfloatHelperShim.extendPrecision(precision, extraPrecision);
            long[] loss = new long[1];
            Apcomplex result = series(a, b, z, workingPrecision, loss);
            if (loss[0] + ApfloatHelperShim.getSmallExtraPrecision(radix) <= extraPrecision)
            {
                return ApfloatHelperShim.limitPrecision(result, precision);
            }
            extraPrecision = loss[0] + ApfloatHelperShim.EXTRA_PRECISION / 2;
            if (extraPrecision > MAX_EXTRA_PRECISION)
            {
                throw new ArithmeticException("Hypergeometric series loses " + loss[0] + " digits");
            }
        }
    }

    // Next to the unit circle the series converges slowly, or diverges: its Levin u transform converges there, and it gives
    // the continuation of the function beyond the circle. At 1 the series has a sum for a positive real part of sum(b) - sum(a).
    // Returns null where the transform doesn't converge, as next to 1
    private static Apcomplex unitCircle(Apcomplex[] a, Apcomplex[] b, Apcomplex z, long precision)
    {
        int radix = z.radix();
        if (z.imag().signum() == 0 && z.real().equals(new Apfloat(1, z.precision(), radix)))
        {
            Apfloat excess = Apfloat.ZERO;
            for (Apcomplex x : b)
            {
                excess = excess.add(x.real());
            }
            for (Apcomplex x : a)
            {
                excess = excess.subtract(x.real());
            }
            if (excess.signum() <= 0)
            {
                throw new ArithmeticException("Hypergeometric function is infinite");
            }
        }
        Apcomplex previous = null;
        for (int terms = (int) (1.2 * precision) + 20; terms <= 12 * precision + 200; terms = terms * 3 / 2)
        {
            // the differences of the transform cancel about two digits with every term
            Apcomplex result = levin(a, b, z, terms, precision + 2L * terms + ApfloatHelperShim.EXTRA_PRECISION);
            if (previous != null && GuardDigitsHelper.agree(previous, result, precision))
            {
                return ApfloatHelperShim.limitPrecision(result, precision);
            }
            previous = result;
        }
        return null;
    }

    // The Levin u transform of the first n+1 partial sums S(j) with the terms t(j): the quotient of the n-th differences of
    // (j+1)^(n-2) S(j) / t(j) and of (j+1)^(n-2) / t(j)
    private static Apcomplex levin(Apcomplex[] a, Apcomplex[] b, Apcomplex z, int n, long workingPrecision)
    {
        int radix = z.radix();
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        Apfloat one = new Apfloat(1, workingPrecision, radix);
        Apcomplex term = one,
                  sum = Apcomplex.ZERO,
                  zw = ApfloatHelperShim.ensurePrecision(z, workingPrecision);
        Apcomplex[] numerator = new Apcomplex[n + 1],
                    denominator = new Apcomplex[n + 1];
        for (int j = 0; j <= n; j++)
        {
            sum = h.add(sum, term);
            Apfloat index = new Apfloat(j, workingPrecision, radix),
                    next = new Apfloat(j + 1, workingPrecision, radix);
            Apcomplex weight = h.divide(h.pow(next, n - 2), term);
            numerator[j] = h.multiply(sum, weight);
            denominator[j] = weight;
            Apcomplex ratio = zw;
            for (Apcomplex x : a)
            {
                ratio = h.multiply(ratio, h.add(ApfloatHelperShim.ensurePrecision(x, workingPrecision), index));
            }
            for (Apcomplex x : b)
            {
                ratio = h.divide(ratio, h.add(ApfloatHelperShim.ensurePrecision(x, workingPrecision), index));
            }
            term = h.divide(h.multiply(term, ratio), next);
            if (term.isZero())
            {
                throw new ArithmeticException("Hypergeometric series next to the unit circle");
            }
        }
        for (int k = 1; k <= n; k++)
        {
            for (int j = 0; j <= n - k; j++)
            {
                numerator[j] = h.subtract(numerator[j + 1], numerator[j]);
                denominator[j] = h.subtract(denominator[j + 1], denominator[j]);
            }
        }
        return h.divide(numerator[0], denominator[0]);
    }

    // The sum of the series, and the number of digits which the largest term has in front of the sum
    private static Apcomplex series(Apcomplex[] a, Apcomplex[] b, Apcomplex z, long workingPrecision, long[] loss)
    {
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        int radix = z.radix();
        a = ensurePrecision(a, workingPrecision);
        b = ensurePrecision(b, workingPrecision);
        z = ApfloatHelperShim.ensurePrecision(z, workingPrecision);
        Apcomplex term = new Apfloat(1, workingPrecision, radix),
                  sum = term;
        long largest = 1;
        // From here on the terms decrease: the factors of a term are within a factor of 2 of their limits
        double decreasing = 0.0;
        for (Apcomplex x : a)
        {
            decreasing = Math.max(decreasing, 4.0 * ApcomplexMath.abs(x).doubleValue());
        }
        for (Apcomplex x : b)
        {
            decreasing = Math.max(decreasing, 4.0 * ApcomplexMath.abs(x).doubleValue());
        }
        double size = ApcomplexMath.abs(z).doubleValue();
        if (a.length <= b.length)
        {
            decreasing = Math.max(decreasing, Math.pow(4.0 * size, 1.0 / (b.length + 1 - a.length)));
        }
        for (long k = 0; ; k++)
        {
            if ((k & 63) == 0)
            {
                ApfloatHelperShim.checkInterrupted();
            }
            if (k > MAX_TERMS)
            {
                throw new ArithmeticException("Hypergeometric series does not converge");
            }
            Apfloat index = new Apfloat(k, workingPrecision, radix);
            Apcomplex numerator = z,
                      denominator = new Apfloat(k + 1, workingPrecision, radix);
            for (Apcomplex x : a)
            {
                numerator = h.multiply(numerator, h.add(x, index));
            }
            if (numerator.isZero())
            {
                // A non-positive integer above ends the series, also where the same one below would make the next term 0/0
                break;
            }
            for (Apcomplex x : b)
            {
                denominator = h.multiply(denominator, h.add(x, index));
            }
            term = h.divide(h.multiply(term, numerator), denominator);
            if (term.isZero())
            {
                break;
            }
            sum = h.add(sum, term);
            largest = Math.max(largest, term.scale());
            if (k > decreasing && !sum.isZero())
            {
                // The rest is at most a geometric series of the ratio |z| for p = q + 1, and smaller otherwise
                long rest = (a.length == b.length + 1 ? (long) Math.ceil(-Math.log(1.0 - Math.min(size, 0.999999)) / Math.log(radix)) : 1);
                if (term.scale() + rest < sum.scale() - workingPrecision)
                {
                    break;
                }
            }
        }
        loss[0] = (sum.isZero() ? workingPrecision : Math.max(0, largest - sum.scale()));
        return sum;
    }

    private static Apcomplex[] ensurePrecision(Apcomplex[] x, long precision)
    {
        Apcomplex[] result = new Apcomplex[x.length];
        for (int i = 0; i < x.length; i++)
        {
            result[i] = ApfloatHelperShim.ensurePrecision(x[i], precision);
        }
        return result;
    }

    // The expansion in 1 / z for p = q + 1. Upper parameters which differ by an integer are moved
    // apart: the expansion is their limit, and it is taken with as many digits more as the terms
    // cancel then.
    private static Apcomplex inverseArgument(Apcomplex[] a, Apcomplex[] b, Apcomplex z, long precision)
    {
        int radix = z.radix(),
            p = a.length,
            multiplicity = 1;
        boolean[] moved = new boolean[p];
        for (int i = 0; i < p; i++)
        {
            int same = 1;
            for (int j = 0; j < i; j++)
            {
                Apcomplex difference = a[i].subtract(a[j]);
                if (difference.imag().signum() == 0 && difference.real().isInteger())
                {
                    moved[i] = true;
                    same++;
                }
            }
            multiplicity = Math.max(multiplicity, same);
        }
        Apcomplex previous = null;
        for (long extraPrecision = ApfloatHelperShim.EXTRA_PRECISION; extraPrecision <= MAX_EXTRA_PRECISION; extraPrecision *= 2)
        {
            // The distance h of the moved parameters gives an error of the order h, and terms of the order h^(1 - multiplicity)
            long distance = precision + extraPrecision / 2,
                 workingPrecision = precision + extraPrecision + (multiplicity - 1) * distance;
            FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
            Apcomplex[] aw = ensurePrecision(a, workingPrecision),
                        bw = ensurePrecision(b, workingPrecision);
            for (int i = 0, n = 1; i < p; i++)
            {
                if (moved[i])
                {
                    aw[i] = aw[i].add(ApfloatMath.scale(new Apfloat(n++, workingPrecision, radix), -distance));
                }
            }
            Apcomplex zw = ApfloatHelperShim.ensurePrecision(z, workingPrecision),
                      inverse = h.divide(new Apfloat(1, workingPrecision, radix), zw),
                      minusZ = zw.negate(),
                      one = new Apfloat(1, workingPrecision, radix),
                      sum = Apcomplex.ZERO;
            Apcomplex[] gammas = new Apcomplex[p];
            for (int j = 0; j < p; j++)
            {
                gammas[j] = h.gamma(aw[j]);
            }
            for (int j = 0; j < p; j++)
            {
                // Gamma(a_j) prod Gamma(a_k - a_j) / prod Gamma(b_k - a_j) (-z)^(-a_j)
                Apcomplex factor = gammas[j];
                boolean zero = false;
                Apcomplex[] upper = new Apcomplex[p],
                            lower = new Apcomplex[p - 1];
                upper[0] = aw[j];
                for (int k = 0, n = 0; k < p; k++)
                {
                    if (k != j)
                    {
                        Apcomplex difference = h.subtract(aw[k], aw[j]);
                        factor = h.multiply(factor, h.gamma(difference));
                        lower[n++] = h.subtract(one, difference);
                    }
                }
                for (int k = 0; k < bw.length; k++)
                {
                    Apcomplex difference = h.subtract(bw[k], aw[j]);
                    if (ApfloatNumbers.isNonPositiveInteger(difference))
                    {
                        zero = true;
                        break;
                    }
                    factor = h.divide(factor, h.gamma(difference));
                    upper[k + 1] = h.subtract(one, difference);
                }
                if (zero)
                {
                    continue;
                }
                factor = h.multiply(factor, h.pow(minusZ, aw[j].negate()));
                long[] loss = new long[1];
                sum = h.add(sum, h.multiply(factor, series(upper, lower, inverse, workingPrecision, loss)));
            }
            // Gamma(b) / Gamma(a)
            for (Apcomplex x : bw)
            {
                sum = h.multiply(sum, h.gamma(x));
            }
            for (Apcomplex gamma : gammas)
            {
                sum = h.divide(sum, gamma);
            }
            if (previous != null && GuardDigitsHelper.agree(previous, sum, precision))
            {
                return ApfloatHelperShim.limitPrecision(sum, precision);
            }
            previous = sum;
        }
        throw new LossOfPrecisionException("Complete loss of accurate digits");
    }

    // The most digits beyond the target precision spent on the cancellation of a terminating series
    private static final long MAX_TERMINATING_GUARD_DIGITS = 20000L;

    /**
     * Terminating series <sub>2</sub><i>F</i><sub>1</sub>(<i>a</i>, <i>b</i>; <i>c</i>; <i>z</i>) of a
     * degree <i>m</i>, for exact Gaussian rational parameters. Its terms are summed with Horner's
     * scheme in floating point: exact fractions with denominators of 10<sup>precision</sup> grow by that
     * many digits with every term. The working precision is the target precision, plus the digits of the
     * largest term which the sum cancels, plus guard digits; the size of the sum is not known before it
     * is summed, so a sum smaller than assumed is summed once more.
     *
     * @param re The real parts of the numerators of <i>a</i>, <i>b</i>, <i>c</i> and <i>z</i>.
     * @param im The imaginary parts of the numerators.
     * @param den The denominators.
     * @param m The degree of the series.
     * @param precision The target precision.
     * @param checkpoint Called regularly; it may throw to stop the calculation.
     *
     * @return The sum, or <code>null</code> if a pole of the terms comes before the end or the cancellation needs too many digits.
     */

    public static Apcomplex terminating2F1(BigInteger[] re, BigInteger[] im, BigInteger[] den, int m, long precision, Runnable checkpoint)
    {
        // A pole of c + k before the end
        if (im[2].signum() == 0)
        {
            BigInteger[] qr = re[2].negate().divideAndRemainder(den[2]);
            if (qr[1].signum() == 0 && qr[0].signum() >= 0 && qr[0].compareTo(BigInteger.valueOf(m)) < 0)
            {
                return null;
            }
        }
        // log10 of the largest term, at low precision
        Apcomplex[] low = ApfloatNumbers.gaussianRationals(re, im, den, 20L);
        double logTerm = 0.0,
               logMax = 0.0;
        for (int k = 0; k < m; k++)
        {
            if ((k & 63) == 0)
            {
                checkpoint.run();
            }
            Apint kk = new Apint(k);
            logTerm += ApfloatNumbers.log10Abs(low[0].add(kk)) + ApfloatNumbers.log10Abs(low[1].add(kk)) + ApfloatNumbers.log10Abs(low[3])
                     - ApfloatNumbers.log10Abs(low[2].add(kk)) - Math.log10(k + 1.0);
            if (Double.isNaN(logTerm) || logTerm == Double.NEGATIVE_INFINITY)
            {
                break;
            }
            logMax = Math.max(logMax, logTerm);
        }
        // First assume a sum of size 1
        double logSum = 0.0;
        long working = 0;
        Apcomplex sum = null;
        for (int pass = 0; pass < 3; pass++)
        {
            double cancelled = Math.max(0.0, logMax - logSum);
            if (cancelled > MAX_TERMINATING_GUARD_DIGITS)
            {
                return null;
            }
            long needed = precision + (long) Math.ceil(cancelled) + 10L;
            if (sum != null && needed <= working)
            {
                break;
            }
            working = needed;
            sum = horner2F1(ApfloatNumbers.gaussianRationals(re, im, den, working), m, working, checkpoint);
            logSum = (sum.isZero() ? Double.NEGATIVE_INFINITY : ApfloatNumbers.log10Abs(sum));
        }
        if (logSum == Double.NEGATIVE_INFINITY)
        {
            // Cancelled to the last digit of the largest working precision
            return null;
        }
        return new Apcomplex(sum.real().precision(precision), sum.imag().precision(precision));
    }

    // 2F1(x[0], x[1]; x[2]; x[3]) of the degree m by Horner's scheme
    private static Apcomplex horner2F1(Apcomplex[] x, int m, long precision, Runnable checkpoint)
    {
        FixedPrecisionApcomplexHelper h = new FixedPrecisionApcomplexHelper(precision);
        Apcomplex one = new Apfloat(1L, precision),
                  v = one;
        for (int k = m - 1; k >= 0; k--)
        {
            if ((k & 63) == 0)
            {
                checkpoint.run();
            }
            Apint kk = new Apint(k);
            Apcomplex numerator = h.multiply(h.multiply(h.add(x[0], kk), h.add(x[1], kk)), x[3]),
                      denominator = h.multiply(h.add(x[2], kk), new Apint(k + 1L));
            v = h.add(one, h.multiply(h.divide(numerator, denominator), v));
        }
        return v;
    }
}
