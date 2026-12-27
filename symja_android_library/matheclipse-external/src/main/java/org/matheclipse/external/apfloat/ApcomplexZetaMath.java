package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.LossOfPrecisionException;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatContext;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;
import org.apfloat.ApintMath;
import org.apfloat.InfiniteExpansionException;
import java.math.BigInteger;
import java.util.Arrays;

/**
 * Functions around the Riemann zeta function for {@link Apcomplex} arguments, which
 * <code>org.apfloat.ApcomplexMath</code> doesn't have or has for a part of the arguments only.<p>
 *
 * The precision of the result is the smallest precision of the arguments, less the digits
 * which the argument itself cannot determine.
 */

public class ApcomplexZetaMath
{
    private ApcomplexZetaMath()
    {
    }

    // The largest number of terms by which the second argument is shifted to a positive real part
    private static final long MAX_SHIFT = 1000000;

    /**
     * Polylogarithm Li<sub>&nu;</sub>(<i>z</i>).<p>
     *
     * <code>ApcomplexMath.polylog()</code> fails for a complex order with an integer real part
     * and a positive argument: the bound of its remainder is a power of two exact numbers
     * there. The real part of the order is moved off the integer then, by less than the last
     * digit of the result can see.
     *
     * @param ν The order.
     * @param z The argument.
     *
     * @return Li<sub>&nu;</sub>(<i>z</i>)
     *
     * @throws ArithmeticException If the result is infinite.
     *
     * @see <a href="https://dlmf.nist.gov/25.12#ii">DLMF 25.12(ii)</a>
     */

    public static Apcomplex polylog(Apcomplex ν, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        try
        {
            return ApcomplexMath.polylog(ν, z);
        }
        catch (InfiniteExpansionException iee)
        {
            long precision = Math.min(ν.precision(), z.precision());
            if (!ν.real().isInteger() || ν.imag().signum() == 0 || precision == Apfloat.INFINITE)
            {
                throw iee;
            }
            long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
            Apfloat shift = ApfloatMath.scale(new Apfloat(1, workingPrecision, ν.radix()), -2 * workingPrecision),
                    real = ν.real().precision(Apfloat.INFINITE).add(shift).precision(3 * workingPrecision);
            Apcomplex result = ApcomplexMath.polylog(new Apcomplex(real, ApfloatHelperShim.ensurePrecision(ν.imag(), workingPrecision)),
                                                     ApfloatHelperShim.ensurePrecision(z, workingPrecision));
            return ApfloatHelperShim.limitPrecision(result, precision);
        }
    }

    /**
     * Hurwitz zeta function &zeta;(<i>s</i>, <i>a</i>) = &sum;<sub>k&ge;0</sub> (<i>k</i> + <i>a</i>)<sup>-s</sup>,
     * also for a second argument with a real part which is not positive: there the first terms
     * of the sum are added to the function of the shifted argument, with the principal value of
     * the powers.
     *
     * @param s The first argument.
     * @param a The second argument.
     *
     * @return &zeta;(<i>s</i>, <i>a</i>)
     *
     * @throws ArithmeticException If <i>s</i> is 1 or <i>a</i> is a nonpositive integer.
     *
     * @see <a href="https://dlmf.nist.gov/25.11#E1">DLMF 25.11.1</a>
     * @see <a href="https://dlmf.nist.gov/25.11#E4">DLMF 25.11.4</a>, the shift of the second argument
     */

    public static Apcomplex hurwitzZeta(Apcomplex s, Apcomplex a)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return zeta(s, a, false);
    }

    /**
     * The generalized zeta function &sum;<sub>k&ge;0</sub> ((<i>k</i> + <i>a</i>)<sup>2</sup>)<sup>-s/2</sup>,
     * where a term with <i>k</i> + <i>a</i> = 0 is left out.<p>
     *
     * For a second argument with a positive real part this is the Hurwitz zeta function. For
     * the other ones the two differ, as the base of a power here is never negative.
     *
     * @param s The first argument.
     * @param a The second argument.
     *
     * @return The generalized zeta function.
     *
     * @throws ArithmeticException If <i>s</i> is 1.
     */

    public static Apcomplex generalizedZeta(Apcomplex s, Apcomplex a)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return zeta(s, a, true);
    }

    private static Apcomplex zeta(Apcomplex s, Apcomplex a, boolean evenPowers)
    {
        long precision = Math.min(s.precision(), a.precision());
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate zeta to infinite precision", "zeta.infinitePrecision");
        }
        if (a.real().signum() > 0)
        {
            return ApcomplexMath.zeta(s, a);
        }
        Apfloat shift = a.real().negate().floor().add(ApfloatHelperShim.ONES[a.radix()]);
        if (shift.compareTo(new Apint(MAX_SHIFT, a.radix())) > 0)
        {
            throw new ArithmeticException("Zeta of a too negative second argument");
        }
        long m = shift.longValue();
        // The powers have any phase, so the terms can cancel
        return GuardDigitsHelper.evaluate((x, y) -> shiftedZeta(x, y, m, evenPowers), s, a, precision,
                                          ApfloatHelperShim.EXTRA_PRECISION, 16 * ApfloatHelperShim.EXTRA_PRECISION);
    }

    // zeta(s, a + m) and the first m terms of the sum
    private static Apcomplex shiftedZeta(Apcomplex s, Apcomplex a, long m, boolean evenPowers)
    {
        int radix = a.radix();
        long precision = Math.min(s.precision(), a.precision());
        Apcomplex exponent = s.negate(),
                  sum = ApcomplexMath.zeta(s, a.add(new Apint(m, radix)));
        for (long k = 0; k < m; k++)
        {
            ApfloatHelperShim.checkInterrupted();
            Apcomplex base = a.add(new Apint(k, radix));
            if (base.isZero())
            {
                if (evenPowers)
                {
                    continue;
                }
                throw new ArithmeticException("Zeta of a nonpositive integer second argument");
            }
            sum = sum.add(pow(evenPowers ? rootOfSquare(base) : base, exponent, precision));
        }
        return sum;
    }

    // The principal value of the square root of z^2: z or -z, with an angle in (-pi/2, pi/2]
    private static Apcomplex rootOfSquare(Apcomplex z)
    {
        int sign = z.real().signum();
        return (sign < 0 || sign == 0 && z.imag().signum() < 0 ? z.negate() : z);
    }

    // The principal value of z^w for z != 0. An integer power of a negative number is a real number, which the
    // exponential only approximates
    private static Apcomplex pow(Apcomplex z, Apcomplex w, long precision)
    {
        if (w.imag().signum() == 0 && w.real().isInteger() && w.real().scale() <= 9)
        {
            return ApcomplexMath.pow(ApfloatHelperShim.ensurePrecision(z, precision), w.real().longValue());
        }
        long workingPrecision = precision + Math.max(0, w.scale()) + 5;
        return ApfloatFastExpLog.exp(ApfloatFastExpLog.log(z, workingPrecision).multiply(ApfloatHelperShim.ensurePrecision(w, workingPrecision)), precision);
    }

    /**
     * Riemann-Siegel theta function &theta;(<i>t</i>) = Im log&Gamma;(1/4 + <i>i t</i>/2) - <i>t</i>/2 log &pi;
     * for a real argument.<p>
     *
     * The two terms cancel next to a zero of the function. The digits which they cancel are
     * digits which the argument doesn't determine, and the precision of the result is less by
     * that many.
     *
     * @param t The argument.
     *
     * @return &theta;(<i>t</i>)
     *
     * @see <a href="https://dlmf.nist.gov/25.10#E2">DLMF 25.10.2</a>
     */

    public static Apfloat riemannSiegelTheta(Apfloat t)
        throws ApfloatRuntimeException
    {
        long precision = t.precision();
        if (t.signum() == 0)
        {
            return t;
        }
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate Riemann-Siegel theta to infinite precision", "theta.infinitePrecision");
        }
        if (t.signum() < 0)
        {
            return riemannSiegelTheta(t.negate()).negate();
        }
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        int radix = t.radix();
        Apint two = new Apint(2, radix);
        Apfloat phase,
                logPi;
        if (2 * t.scale() < -workingPrecision)
        {
            // The term of the first order: psi(1/4) = -gamma - pi/2 - 3 log(2)
            t = ApfloatHelperShim.ensurePrecision(t, workingPrecision);
            Apfloat pi = ApfloatMath.pi(workingPrecision, radix);
            logPi = ApfloatMath.log(pi);
            phase = ApfloatMath.euler(workingPrecision, radix).add(pi.divide(two))
                               .add(ApfloatMath.log(new Apfloat(8, workingPrecision, radix))).multiply(t).divide(two).negate();
        }
        else
        {
            // The function is of the size of a small t
            workingPrecision += Math.max(0, -t.scale());
            t = ApfloatHelperShim.ensurePrecision(t, workingPrecision);
            logPi = ApfloatMath.log(ApfloatMath.pi(workingPrecision, radix));
            phase = phaseOfGamma(t, workingPrecision);
        }
        Apfloat term = t.divide(two).multiply(logPi);
        return limit(phase.subtract(term), Math.max(phase.scale(), term.scale()), precision);
    }

    // log Gamma(z) - log(2 pi) / 2 = (z - 1/2) log(z) - z + sum B(2j) / (2j (2j - 1) z^(2j - 1)) for a z with a real part above 0, whose
    // absolute value is at least STIRLING_RADIUS times the digits as a natural logarithm; the absolute error is below 10^-precision
    static Apcomplex stirlingSeries(Apcomplex z, long precision)
        throws ApfloatRuntimeException
    {
        int radix = z.radix();
        long workingPrecision = precision + 2 + Math.max(0, z.scale());
        z = ApfloatHelperShim.ensurePrecision(z, workingPrecision);
        Apint one = ApfloatHelperShim.ONES[radix];
        Apfloat half = new Apfloat(1, workingPrecision, radix).divide(new Apint(2, radix));
        Apcomplex sum = z.subtract(half).multiply(ApfloatFastExpLog.log(z, workingPrecision)).subtract(z),
                  inverse = one.divide(z),
                  square = inverse.multiply(inverse),
                  power = inverse;
        Apfloat[] b = bernoulliOverFactorial((int) (0.5 * precision * Math.log(radix)) + 10, workingPrecision, radix);
        for (int j = 1; j < b.length; j++)
        {
            // power is (2j - 2)! / z^(2j - 1)
            Apcomplex term = power.multiply(b[j]);
            sum = sum.add(term);
            if (term.scale() < -workingPrecision)
            {
                break;
            }
            power = power.multiply(square).multiply(new Apint((2L * j - 1) * (2L * j), radix));
        }
        return sum;
    }

    // The smallest term of the series of Stirling is about e^(-2 pi |z|)
    static final double STIRLING_RADIUS = 0.2;

    // Im log Gamma(1/4 + i t/2) for t > 0 with an error below 10^-precision relative to 1 and to the result, from the
    // series of Stirling for a shifted argument
    private static Apfloat phaseOfGamma(Apfloat t, long precision)
    {
        int radix = t.radix();
        double y = 0.5 * t.doubleValue(),
               radius = STIRLING_RADIUS * precision * Math.log(radix) + 5.0;
        long shift = (y >= radius ? 0 : (long) Math.ceil(Math.sqrt(radius * radius - y * y)));
        long workingPrecision = precision + 5 + Math.max(0, t.scale());
        Apint one = ApfloatHelperShim.ONES[radix],
              two = new Apint(2, radix);
        Apfloat half = new Apfloat(1, workingPrecision, radix).divide(two);
        Apcomplex first = new Apcomplex(half.divide(two), t.precision(workingPrecision).divide(two)),
                  z = first,
                  product = one;
        double angle = 0.0;
        for (long k = 0; k < shift; k++)
        {
            ApfloatHelperShim.checkInterrupted();
            product = product.multiply(z);
            angle += Math.atan2(y, 0.25 + k);
            z = first.add(new Apint(k + 1, radix));
        }
        Apfloat sum = stirlingSeries(z, workingPrecision).imag();
        if (shift > 0)
        {
            // The angle of the product, on the sheet which the sum of the angles gives
            Apfloat principal = ApfloatFastExpLog.log(product, workingPrecision).imag();
            long turns = Math.round((angle - principal.doubleValue()) / (2.0 * Math.PI));
            sum = sum.subtract(principal).subtract(ApfloatMath.pi(workingPrecision, radix).multiply(new Apint(2 * turns, radix)));
        }
        return sum;
    }

    /**
     * Riemann-Siegel theta function for a complex argument, the analytic continuation
     * &theta;(<i>t</i>) = <i>i</i>/2 (log&Gamma;(1/4 - <i>i t</i>/2) - log&Gamma;(1/4 + <i>i t</i>/2)) - <i>t</i>/2 log &pi;.
     *
     * @param t The argument.
     *
     * @return &theta;(<i>t</i>)
     *
     * @throws ArithmeticException If one of the two gamma functions has a pole.
     */

    public static Apcomplex riemannSiegelTheta(Apcomplex t)
        throws ArithmeticException, ApfloatRuntimeException
    {
        if (t.imag().signum() == 0)
        {
            return riemannSiegelTheta(t.real());
        }
        long precision = t.precision();
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate Riemann-Siegel theta to infinite precision", "theta.infinitePrecision");
        }
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        int radix = t.radix();
        Apint two = new Apint(2, radix);
        t = ApfloatHelperShim.ensurePrecision(t, workingPrecision);
        Apfloat quarter = new Apfloat(1, workingPrecision, radix).divide(new Apint(4, radix));
        Apcomplex halfI = new Apcomplex(ApfloatHelperShim.ZEROS[radix], new Apfloat(1, workingPrecision, radix).divide(two)),
                  halfIT = t.multiply(halfI),
                  gammas = halfI.multiply(ApcomplexMath.logGamma(quarter.subtract(halfIT)).subtract(ApcomplexMath.logGamma(quarter.add(halfIT)))),
                  term = t.divide(two).multiply(ApfloatMath.log(ApfloatMath.pi(workingPrecision, radix))),
                  result = gammas.subtract(term);
        long scale = Math.max(gammas.scale(), term.scale());
        return new Apcomplex(limit(result.real(), scale, precision), limit(result.imag(), scale, precision));
    }

    // The difference with the precision less the digits which were cancelled from terms of the scale
    private static Apfloat limit(Apfloat difference, long scale, long precision)
    {
        if (difference.signum() == 0)
        {
            return difference;
        }
        long cancelled = Math.max(0, scale - difference.scale());
        return ApfloatHelperShim.limitPrecision(difference, Math.max(1, precision - cancelled));
    }

    /**
     * Stieltjes constant &gamma;<sub><i>n</i></sub>(<i>a</i>): the coefficients of the Laurent
     * series &zeta;(<i>s</i>, <i>a</i>) = 1 / (<i>s</i> - 1) + &sum; (-1)<sup><i>n</i></sup>
     * &gamma;<sub><i>n</i></sub>(<i>a</i>) (<i>s</i> - 1)<sup><i>n</i></sup> / <i>n</i>!.<p>
     *
     * With <i>f</i>(<i>x</i>) = log(<i>x</i>)<sup><i>n</i></sup> / <i>x</i> it is the limit of the sum of
     * <i>f</i>(<i>k</i> + <i>a</i>) without its integral log(<i>x</i>)<sup><i>n</i>+1</sup> / (<i>n</i> + 1),
     * which is calculated by the summation formula of Euler and Maclaurin.
     *
     * @param n The index, which must not be negative.
     * @param a The second argument of the zeta function, which must be positive.
     *
     * @return &gamma;<sub><i>n</i></sub>(<i>a</i>), to the precision of <i>a</i>.
     *
     * @throws IllegalArgumentException If <i>n</i> is negative.
     * @throws ArithmeticException If <i>a</i> is not positive.
     *
     * @see <a href="https://dlmf.nist.gov/25.2#E4">DLMF 25.2.4</a>, the series for <i>a</i> = 1
     */

    public static Apfloat stieltjesGamma(long n, Apfloat a)
        throws IllegalArgumentException, ArithmeticException, ApfloatRuntimeException
    {
        if (n < 0)
        {
            throw new IllegalArgumentException("Negative index of a Stieltjes constant");
        }
        if (a.signum() <= 0)
        {
            throw new ArithmeticException("Stieltjes constant of a non-positive argument");
        }
        long precision = a.precision();
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate Stieltjes constant to infinite precision", "stieltjes.infinitePrecision");
        }
        if (n == 0)
        {
            return ApfloatMath.digamma(a).negate();
        }
        // The terms are larger than their sum: the digits which are lost show in it
        long guard = ApfloatHelperShim.EXTRA_PRECISION + (long) Math.ceil(Math.log10(n) + 0.1 * Math.min(n, 100000));
        while (true)
        {
            long[] lost = new long[1];
            Apfloat result = stieltjesSum(n, a, precision + guard, lost);
            if (lost[0] + 5 <= guard)
            {
                return result.precision(precision);
            }
            if (lost[0] > 100 * (precision + n) + 1000)
            {
                throw new LossOfPrecisionException("Complete loss of accurate digits");
            }
            guard = lost[0] + ApfloatHelperShim.EXTRA_PRECISION;
        }
    }

    // sum_{k<N} f(k+a) + f(A)/2 - log(A)^(n+1)/(n+1) - sum_j B(2j)/(2j)! f^(2j-1)(A) with A = N + a and f(x) = log(x)^n/x
    private static Apfloat stieltjesSum(long n, Apfloat a, long workingPrecision, long[] lost)
    {
        int radix = a.radix();
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        double digits = workingPrecision * Math.log(radix);
        // The derivatives of the order m grow by about (m + n / log(A)) / A, and have to stay below (2 pi)^m
        double shift = 0.25 * digits + 10.0;
        shift += n / (Math.PI * Math.log(shift));
        long terms = Math.max(0, (long) Math.ceil(shift - a.doubleValue()));
        Apfloat aw = a.precision(workingPrecision),
                sum = Apfloat.ZERO;
        long largest = Long.MIN_VALUE;
        for (long k = 0; k < terms; k++)
        {
            ApfloatHelperShim.checkInterrupted();
            Apfloat x = h.add(aw, new Apint(k, radix)),
                    term = h.divide(h.pow(log(x, workingPrecision), n), x);
            if (term.signum() != 0)
            {
                largest = Math.max(largest, term.scale());
                sum = h.add(sum, term);
            }
        }
        Apfloat x = h.add(aw, new Apint(terms, radix)),
                log = log(x, workingPrecision),
                f = h.divide(h.pow(log, n), x),
                integral = h.divide(h.multiply(h.multiply(f, x), log), new Apint(n, radix).add(ApfloatHelperShim.ONES[radix])),
                inverse = h.divide(ApfloatHelperShim.ONES[radix], x),
                inverseLog = h.divide(ApfloatHelperShim.ONES[radix], log);
        largest = Math.max(largest, Math.max(f.scale(), integral.scale()));
        sum = h.subtract(h.add(sum, h.divide(f, new Apint(2, radix))), integral);
        // f^(m)(x) = f(x) x^(-m) sum_i c(i) where c(i) is the coefficient of D^i in (D - 1) (D - 2) ... (D - m), times
        // n (n - 1) ... (n - i + 1) / log(x)^i, for D = d / d log(x)
        int max = (int) Math.min(100000, (long) digits + 20);
        Apfloat[] c = new Apfloat[max + 2],
                  falling = new Apfloat[max + 2],
                  b = bernoulliOverFactorial(40, workingPrecision, radix);
        c[0] = f;
        Apfloat previous = null;
        for (int m = 1; ; m++)
        {
            ApfloatHelperShim.checkInterrupted();
            if (m > max)
            {
                throw new LossOfPrecisionException("Euler-Maclaurin series does not end");
            }
            // The factor x^(-m) is a part of the c(i)
            falling[m] = (m > n ? Apfloat.ZERO : h.multiply(h.multiply(new Apint(n - m + 1, radix), inverseLog), inverse));
            Apfloat factor = h.multiply(new Apint(-m, radix), inverse),
                    derivative = Apfloat.ZERO;
            c[m] = Apfloat.ZERO;
            for (int i = (int) Math.min(m, n); i >= 0; i--)
            {
                c[i] = h.multiply(c[i], factor);
                if (i > 0)
                {
                    c[i] = h.add(c[i], h.multiply(c[i - 1], falling[i]));
                }
                derivative = h.add(derivative, c[i]);
            }
            if ((m & 1) == 1)
            {
                int j = (m + 1) / 2;
                if (j >= b.length)
                {
                    b = bernoulliOverFactorial(2 * j, workingPrecision, radix);
                }
                Apfloat term = h.multiply(derivative, b[j]);
                sum = h.subtract(sum, term);
                // One derivative may be zero by chance, two of them are not
                if (small(term, largest - workingPrecision) && previous != null && small(previous, largest - workingPrecision))
                {
                    break;
                }
                previous = term;
            }
        }
        lost[0] = (sum.signum() == 0 ? 2 * workingPrecision : Math.max(0, largest - sum.scale()));
        return sum;
    }

    private static boolean small(Apcomplex z, long scale)
    {
        return z.isZero() || z.scale() < scale;
    }

    private static Apfloat log(Apfloat x, long precision)
    {
        Apfloat difference = x.subtract(ApfloatHelperShim.ONES[x.radix()]);
        if (difference.signum() == 0)
        {
            return difference;
        }
        // Next to 1 the logarithm has the size of x - 1
        return ApfloatFastExpLog.log(x, precision + Math.max(0, -difference.scale())).real();
    }

    /**
     * Lerch transcendent &Phi;(<i>z</i>, <i>s</i>, <i>a</i>) = &sum; <i>z</i><sup><i>k</i></sup> /
     * (<i>k</i> + <i>a</i>)<sup><i>s</i></sup> with the principal value of the powers, as the
     * sum of the series for |<i>z</i>| at most 19/20 and as its continuation for the other arguments.
     *
     * @param z The argument, other than 1. On the cut from 1 to infinity the value is the limit from below.
     * @param s The exponent.
     * @param a The shift, which must not be a non-positive integer.
     *
     * @return &Phi;(<i>z</i>, <i>s</i>, <i>a</i>), to the smallest precision of the arguments.
     *
     * @throws ArithmeticException If the argument is 1, or if it needs too many terms, or <i>a</i> is a non-positive integer.
     *
     * @see <a href="https://dlmf.nist.gov/25.14#E1">DLMF 25.14.1</a>
     */

    public static Apcomplex lerchPhi(Apcomplex z, Apcomplex s, Apcomplex a)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = Math.min(z.precision(), Math.min(s.precision(), a.precision()));
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate Lerch transcendent to infinite precision", "lerchPhi.infinitePrecision");
        }
        if (a.imag().signum() == 0 && a.real().signum() <= 0 && a.real().isInteger())
        {
            throw new ArithmeticException("Lerch transcendent of a non-positive integer shift");
        }
        double size = ApcomplexMath.abs(z).doubleValue();
        if (!(size <= 0.95))
        {
            return lerchContinuation(z, s, a, precision);
        }
        long guard = ApfloatHelperShim.EXTRA_PRECISION;
        for (int attempt = 0; attempt < MAX_LERCH_ATTEMPTS; attempt++)
        {
            long[] lost = new long[1];
            Apcomplex sum = lerchSeries(z, s, a, size, precision + guard, lost);
            if (lost[0] + 5 <= guard)
            {
                return ApfloatHelperShim.limitPrecision(sum, precision);
            }
            guard = lost[0] + ApfloatHelperShim.EXTRA_PRECISION;
        }
        throw new LossOfPrecisionException("Lerch series loses its digits");
    }

    // The sums of the Lerch transcendent are repeated with the digits which they lost at most this many times
    private static final int MAX_LERCH_ATTEMPTS = 4;

    // sum z^k (k+a)^(-s); lost[0] receives the number of digits which the largest term has in front of the sum
    private static Apcomplex lerchSeries(Apcomplex z, Apcomplex s, Apcomplex a, double size, long workingPrecision, long[] lost)
    {
        int radix = a.radix();
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        Apcomplex zw = ApfloatHelperShim.ensurePrecision(z, workingPrecision),
                  sw = ApfloatHelperShim.ensurePrecision(s, workingPrecision).negate(),
                  aw = ApfloatHelperShim.ensurePrecision(a, workingPrecision),
                  power = new Apfloat(1, workingPrecision, radix),
                  sum = Apcomplex.ZERO;
        long largest = Long.MIN_VALUE;
        // From here on the factors (k + a)^(-s) change slowly against the powers of z
        double settled = 8.0 + 2.0 * ApcomplexMath.abs(a).doubleValue() + 4.0 * ApcomplexMath.abs(s).doubleValue() / (1.0 - size);
        for (long k = 0; ; k++)
        {
            ApfloatHelperShim.checkInterrupted();
            if (k > 1000000)
            {
                throw new ArithmeticException("Lerch series does not converge");
            }
            Apcomplex term = h.multiply(power, pow(h.add(aw, new Apint(k, radix)), sw, workingPrecision));
            sum = h.add(sum, term);
            if (!term.isZero())
            {
                largest = Math.max(largest, term.scale());
            }
            // The rest after a term is at most the term times 1 / (1 - |z|)
            if (zw.isZero() || (k > settled && small(term, largest - workingPrecision - 2)))
            {
                break;
            }
            power = h.multiply(power, zw);
        }
        lost[0] = (sum.isZero() ? 2 * workingPrecision : Math.max(0, largest - sum.scale()));
        return sum;
    }

    /**
     * Riemann zeta function &zeta;(<i>s</i>) for a large real part of the argument, as the sum of
     * the Dirichlet series &sum; <i>n</i><sup>-<i>s</i></sup>.<p>
     *
     * <code>ApcomplexMath.zeta()</code> takes a number of terms which grows with the argument:
     * &zeta;(10<sup>10</sup>) doesn't return at the precision of a double, and from
     * 10<sup>20</sup> on the result is 0. With a real part of at least 0.7 times the precision the
     * series has no more than 31 terms above the last digit.
     *
     * @param s The argument.
     *
     * @return &zeta;(<i>s</i>), or <code>null</code> if the real part of the argument is too small for the series.
     */

    public static Apcomplex zetaOfLargeRealPart(Apcomplex s)
        throws ApfloatRuntimeException
    {
        long precision = s.precision();
        if (precision == Apfloat.INFINITE || s.real().signum() <= 0 || s.real().scale() < 2)
        {
            return null;
        }
        int radix = s.radix();
        double σ = s.real().doubleValue(),
               digits = (precision + 3) * Math.log(radix);
        // (N + 1)^-σ is below the last digit for N + 1 = 32
        if (!(σ * Math.log(32.0) >= digits))
        {
            return null;
        }
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        // From the largest base on the powers are below the last digit: at most 32 for every precision above 20
        int terms = (int) Math.exp((digits + ApfloatHelperShim.EXTRA_PRECISION * Math.log(radix)) / σ);
        Apcomplex[] power = (terms >= 2 ? powers(terms, s, workingPrecision) : null);
        Apcomplex sum = new Apfloat(1, workingPrecision, radix);
        for (int n = 2; n <= terms; n++)
        {
            sum = sum.add(power[n]);
        }
        return ApfloatHelperShim.limitPrecision(sum, precision);
    }

    /**
     * Riemann zeta function &zeta;(<i>s</i>) for an integer <i>s</i> &ge; 2, from the
     * alternating series of Borwein, whose powers <i>k</i><sup>-s</sup> are integer powers
     * here.<p>
     *
     * <code>ApcomplexMath.zeta()</code> takes a logarithm and an exponential for every term,
     * which makes &zeta;(3) to 140 digits take 0.2 seconds; this sum takes about a millisecond.
     *
     * @param s The argument, at least 2.
     * @param precision The precision.
     * @param radix The radix.
     *
     * @return &zeta;(<i>s</i>)
     *
     * @throws IllegalArgumentException If <i>s</i> is less than 2 or the precision is not positive.
     * @throws InfiniteExpansionException If the precision is infinite.
     *
     * @see <a href="https://dlmf.nist.gov/25.2#E3">DLMF 25.2.3</a>, the alternating series
     */

    public static Apfloat zetaOfInteger(long s, long precision, int radix)
        throws IllegalArgumentException, ApfloatRuntimeException
    {
        if (s < 2)
        {
            throw new IllegalArgumentException("Argument " + s + " is less than 2");
        }
        if (precision <= 0)
        {
            throw new IllegalArgumentException("Precision " + precision + " is not positive");
        }
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate zeta to infinite precision");
        }
        return ZetaWorkaround.zeta(new Apfloat(s, precision, radix)).real();
    }

    // The largest number of terms of a sum whose primes are kept: the next sums are often of the same length
    private static final int MAX_CACHED_PRIMES = 1000000;

    // The primes with the largest precision or number so far
    private static volatile Primes cachedPrimes;

    // The logarithms of the primes up to a number, and the smallest prime factors of all numbers up to there
    static class Primes
    {
        final long precision;
        final int radix;
        final int[] smallestFactor;
        // At the index of a prime, otherwise null
        final Apfloat[] log;

        private Primes(int n, long precision, int radix)
        {
            this.precision = precision;
            this.radix = radix;
            this.smallestFactor = new int[n + 1];
            this.log = new Apfloat[n + 1];
            long workingPrecision = precision + 5;
            // Without a precision only the factors
            for (int p = 2; p <= n; p++)
            {
                if (this.smallestFactor[p] != 0)
                {
                    continue;
                }
                ApfloatHelperShim.checkInterrupted();
                this.smallestFactor[p] = p;
                for (long m = (long) p * p; m <= n; m += p)
                {
                    if (this.smallestFactor[(int) m] == 0)
                    {
                        this.smallestFactor[(int) m] = p;
                    }
                }
                this.log[p] = (precision <= 0 ? null : p <= 3 ? ApfloatMath.log(new Apfloat(p, workingPrecision, radix)) : logOfPrime(p, workingPrecision));
            }
        }

        // log(p) = (log(p - 1) + log(p + 1)) / 2 + artanh(1 / (2 p^2 - 1)), where p - 1 and p + 1 have smaller prime factors
        private Apfloat logOfPrime(long p, long workingPrecision)
        {
            Apint x = new Apint(2 * p * p - 1, this.radix);
            Apfloat two = this.log[2],
                    power = new Apfloat(1, workingPrecision, this.radix).divide(x),
                    sum = power;
            for (long k = 3; power.scale() >= -workingPrecision; k += 2)
            {
                power = power.divide(x).divide(x);
                sum = sum.add(power.divide(new Apint(k, this.radix)));
            }
            Apfloat neighbours = two.add(log((int) ((p - 1) / 2))).add(two).add(log((int) ((p + 1) / 2)));
            return neighbours.divide(new Apint(2, this.radix)).add(sum);
        }

        // log(k) for 1 <= k <= n
        Apfloat log(int k)
        {
            Apfloat sum = Apfloat.ZERO;
            while (k > 1)
            {
                int p = this.smallestFactor[k];
                sum = sum.add(this.log[p]);
                k /= p;
            }
            return sum;
        }
    }

    // The primes up to n or some more, with logarithms of at least the precision, or without logarithms for the precision 0
    static Primes primes(int n, long precision, int radix)
        throws ApfloatRuntimeException
    {
        Primes primes = cachedPrimes;
        if (primes != null && primes.smallestFactor.length > n && primes.precision >= precision && primes.radix == radix)
        {
            return primes;
        }
        boolean cached = (precision > 0 && n <= MAX_CACHED_PRIMES);
        primes = new Primes(cached ? n + 16 + n / 4 : n, precision, radix);
        if (cached)
        {
            cachedPrimes = primes;
        }
        return primes;
    }

    // { null, 1, 2^(-s), ..., n^(-s) }, with an exponential for each prime only
    static Apcomplex[] powers(int n, Apcomplex s, long precision)
        throws ApfloatRuntimeException
    {
        int radix = s.radix();
        long workingPrecision = precision + 3,
             // the digits of s in front of the decimal point are no digits of the phase
             logPrecision = workingPrecision + Math.max(0, s.scale());
        boolean integer = (s.imag().signum() == 0 && s.real().isInteger() && s.real().scale() <= 9);
        Primes primes = primes(n, integer ? 0 : logPrecision, radix);
        Apcomplex exponent = ApfloatHelperShim.ensurePrecision(s, logPrecision).negate();
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        Apcomplex[] power = new Apcomplex[n + 1];
        for (int k = 1; k <= n; k++)
        {
            ApfloatHelperShim.checkInterrupted();
            int p = primes.smallestFactor[k];
            power[k] = (k == 1 ? new Apfloat(1, workingPrecision, radix) :
                        p < k ? h.multiply(power[p], power[k / p]) :
                        integer ? ApfloatMath.pow(new Apfloat(k, workingPrecision, radix), exponent.real().longValue()) :
                        exponential(exponent, primes.log[k], h));
        }
        return power;
    }

    // e^(z x), as the product for the real and for the imaginary part: a series with alternating real and imaginary terms is cheaper
    private static Apcomplex exponential(Apcomplex z, Apfloat x, FixedPrecisionApfloatHelper h)
    {
        Apfloat real = ApfloatFastExpLog.exp(z.real().multiply(x), h.precision());
        if (z.imag().signum() == 0)
        {
            return real;
        }
        Apcomplex phase = ApfloatFastExpLog.exp(new Apcomplex(Apfloat.ZERO, z.imag().multiply(x)), h.precision());
        return h.multiply(phase, real);
    }

    // The number of terms for which the alternating series of Borwein has an error below e^-digits: 3 (3 + sqrt(8))^-n
    static double borweinTerms(double digits)
    {
        return digits / Math.log(3.0 + Math.sqrt(8.0));
    }

    /**
     * The coefficients of the alternating sum of Borwein with <i>n</i> terms: the partial sums
     * <i>d</i><sub>k</sub> = &sum;<sub>i&ge;k</sub> <i>t</i><sub>i</sub> of <i>t</i><sub>i</sub> =
     * <i>n</i> (<i>n</i> + <i>i</i> - 1)! 4<sup>i</sup> / ((<i>n</i> - <i>i</i>)! (2<i>i</i>)!). Then
     * &sum;<sub>k&ge;1</sub> (-1)<sup>k-1</sup> <i>d</i><sub>k</sub> <i>k</i><sup>-s</sup> /
     * <i>d</i><sub>0</sub> is (1 - 2<sup>1-s</sup>) &zeta;(<i>s</i>).
     *
     * @param n The number of terms.
     * @param precision The precision of the coefficients.
     * @param radix The radix.
     *
     * @return { <i>d</i><sub>0</sub>, ..., <i>d</i><sub>n</sub> }
     */

    static Apfloat[] borweinCoefficients(int n, long precision, int radix)
        throws ApfloatRuntimeException
    {
        // t(n) = 4^n / 2
        Apfloat t = ApfloatMath.pow(new Apfloat(4, precision + 3, radix), n).divide(new Apint(2, radix));
        Apfloat[] d = new Apfloat[n + 1];
        d[n] = t;
        for (long k = n - 1; k >= 0; k--)
        {
            t = t.multiply(new Apint((2 * k + 1) * (k + 1), radix)).divide(new Apint(2 * (n + k) * (n - k), radix));
            d[(int) k] = d[(int) k + 1].add(t);
        }
        return d;
    }

    // The alternating sum of Borwein with the powers k^(-s)
    static Apcomplex borweinSum(Apfloat[] d, Apcomplex[] power)
        throws ApfloatRuntimeException
    {
        Apcomplex sum = Apcomplex.ZERO;
        for (int k = d.length - 1; k > 0; k--)
        {
            ApfloatHelperShim.checkInterrupted();
            Apcomplex term = power[k].multiply(d[k]);
            sum = ((k & 1) == 0 ? sum.subtract(term) : sum.add(term));
        }
        return sum.divide(d[0]);
    }

    /**
     * Polylogarithm Li<sub>n</sub>(<i>z</i>) = &sum;<sub>k&ge;1</sub> <i>z</i><sup>k</sup> / <i>k</i><sup>n</sup>
     * for an integer order <i>n</i> &ge; 1 and |<i>z</i>| &le; 3/4, where the terms decrease at
     * least by a factor of 4/3, about eight terms for a decimal digit.<p>
     *
     * <code>ApcomplexMath.polylog()</code> takes a second for Li<sub>2</sub>(1/3) to 140 digits;
     * this sum takes a third of a millisecond.
     *
     * @param n The order.
     * @param z The argument, whose precision is the precision of the result.
     *
     * @return Li<sub>n</sub>(<i>z</i>), which is <i>z</i> for a zero <i>z</i>, or <code>null</code> if the order is less than 1,
     *         |<i>z</i>| &gt; 3/4 or the precision is infinite.
     */

    public static Apcomplex polylogOfSmallArgument(long n, Apcomplex z)
        throws ApfloatRuntimeException
    {
        if (n < 1)
        {
            return null;
        }
        if (z.real().signum() == 0 && z.imag().signum() == 0)
        {
            return z;
        }
        long precision = z.precision();
        if (precision == Apfloat.INFINITE)
        {
            return null;
        }
        int radix = z.radix();
        double abs = ApcomplexMath.abs(z).doubleValue();
        if (!(abs <= 0.75))
        {
            return null;
        }
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        z = ApfloatHelperShim.ensurePrecision(z, workingPrecision);
        double digits = workingPrecision * Math.log(radix),
               logAbs = -Math.log(abs);
        Apcomplex power = z,
                  sum = z;
        // the term z^k / k^n is below the last digit of the first term z
        for (long k = 2; (k - 1) * logAbs + n * Math.log(k) < digits; k++)
        {
            ApfloatHelperShim.checkInterrupted();
            power = power.multiply(z);
            sum = sum.add(power.divide(ApfloatMath.pow(new Apfloat(k, workingPrecision, radix), n)));
        }
        return ApfloatHelperShim.limitPrecision(sum, precision);
    }

    // The largest order for which the inversion formula is used
    private static final long MAX_INVERSION_ORDER = 100;

    /**
     * Polylogarithm Li<sub>n</sub>(<i>z</i>) for an integer order <i>n</i> &ge; 2 and |<i>z</i>| &ge; 4/3,
     * by the inversion formula<p>
     *
     * Li<sub>n</sub>(<i>z</i>) = -(-1)<sup><i>n</i></sup> Li<sub>n</sub>(1/<i>z</i>)
     * - (2&pi;<i>i</i>)<sup><i>n</i></sup> / <i>n</i>! <i>B</i><sub><i>n</i></sub>(1/2 + ln(-<i>z</i>) / (2&pi;<i>i</i>))<p>
     *
     * with the principal logarithm and the Bernoulli polynomial <i>B</i><sub><i>n</i></sub>, and the
     * power series of {@link #polylogOfSmallArgument(long, Apcomplex)} for 1/<i>z</i>. On the cut
     * <i>z</i> &gt; 1 the logarithm of -<i>z</i> is ln <i>z</i> + &pi;<i>i</i>, which gives the
     * value below the cut, with the imaginary part -&pi; ln(<i>z</i>)<sup><i>n</i>-1</sup> / (<i>n</i>-1)!.<p>
     *
     * <code>ApcomplexMath.polylog()</code> takes two seconds for Li<sub>2</sub>(3) to 200 digits.
     *
     * @param n The order.
     * @param z The argument, whose precision is the precision of the result.
     *
     * @return Li<sub>n</sub>(<i>z</i>), or <code>null</code> if the order is less than 2 or above 100,
     *         |<i>z</i>| &lt; 4/3 or the precision is infinite.
     *
     * @see <a href="https://dlmf.nist.gov/25.12#E12">DLMF 25.12.12</a>
     */

    public static Apcomplex polylogOfLargeArgument(long n, Apcomplex z)
        throws ApfloatRuntimeException
    {
        if (n < 2 || n > MAX_INVERSION_ORDER)
        {
            return null;
        }
        long precision = z.precision();
        if (precision == Apfloat.INFINITE)
        {
            return null;
        }
        Apfloat abs = ApcomplexMath.abs(z);
        if (abs.compareTo(new Apfloat(4, Apfloat.INFINITE, z.radix()).divide(new Apfloat(3, precision, z.radix()))) < 0)
        {
            return null;
        }
        int radix = z.radix();
        double log2Pi = Math.log(2 * Math.PI),
               logFactor = n * log2Pi - logFactorial(n);
        BigInteger[] tangent = tangentNumbers((int) n / 2 + 1);
        long guard = 0;
        for (int attempt = 0; attempt < 2; attempt++)
        {
            long workingPrecision = ApfloatHelperShim.extendPrecision(precision) + guard;
            Apcomplex x = ApfloatHelperShim.ensurePrecision(z, workingPrecision);
            Apfloat one = new Apfloat(1, workingPrecision, radix),
                    two = new Apfloat(2, workingPrecision, radix);
            Apcomplex series = polylogOfSmallArgument(n, one.divide(x));
            if (series == null)
            {
                return null;
            }
            Apcomplex twoPiI = new Apcomplex(Apfloat.ZERO, ApfloatMath.pi(workingPrecision, radix).multiply(two)),
                      w = one.divide(two).add(ApcomplexMath.log(x.negate()).divide(twoPiI));
            double logW = Math.log(ApcomplexMath.abs(w).doubleValue());
            // the Bernoulli polynomial sum of binomial(n, k) B_k w^(n-k), from k = n down to 0
            Apcomplex polynomial = Apfloat.ZERO,
                      wPower = one;
            Apint binomial = new Apint(1, radix);
            double largestTerm = Double.NEGATIVE_INFINITY;
            for (long k = n; k >= 0; k--)
            {
                ApfloatHelperShim.checkInterrupted();
                if (k == 1 || (k & 1) == 0)
                {
                    Apfloat b = bernoulli((int) k, tangent, workingPrecision, radix);
                    polynomial = polynomial.add(wPower.multiply(b.multiply(binomial)));
                    double logTerm = Math.log(Math.abs(b.doubleValue())) + Math.log(binomial.doubleValue()) + (n - k) * logW;
                    largestTerm = Math.max(largestTerm, logTerm);
                }
                wPower = wPower.multiply(w);
                if (k > 0)
                {
                    binomial = binomial.multiply(new Apint(k, radix)).divide(new Apint(n - k + 1, radix));
                }
            }
            Apcomplex inversion = ApcomplexMath.pow(twoPiI, n).multiply(polynomial).divide(new Apfloat(1, workingPrecision, radix).multiply(ApintMath.factorial(n, radix))),
                      result = ((n & 1) == 0 ? series.negate() : series).subtract(inversion);
            double logResult = Math.log(ApcomplexMath.abs(result).doubleValue()),
                   lostDigits = (largestTerm + logFactor - logResult) / Math.log(radix);
            if (Double.isNaN(lostDigits) || lostDigits > precision)
            {
                // a result which cancels to nothing at this precision
                return null;
            }
            if (!(lostDigits > guard) || attempt == 1)
            {
                return ApfloatHelperShim.limitPrecision(result, precision);
            }
            guard = (long) Math.ceil(lostDigits) + 1;
        }
        return null;
    }

    private static double logFactorial(long n)
    {
        double sum = 0;
        for (long k = 2; k <= n; k++)
        {
            sum += Math.log(k);
        }
        return sum;
    }

    // Up to this index the Bernoulli number is calculated from the integer tangent numbers
    private static final long MAX_TANGENT_BERNOULLI = 60;

    /**
     * Bernoulli number <i>B</i><sub><i>n</i></sub> as a number of the precision, from
     * |<i>B</i><sub><i>n</i></sub>| = 2 <i>n</i>! &zeta;(<i>n</i>) / (2 &pi;)<sup><i>n</i></sup>.<p>
     *
     * <code>AprationalMath.bernoulli()</code> calculates the rational number, which takes 12
     * seconds for <i>n</i> = 1000.
     *
     * @param n The index, which is not negative.
     * @param precision The precision.
     *
     * @return <i>B</i><sub><i>n</i></sub>
     *
     * @see <a href="https://dlmf.nist.gov/24.4#E12">DLMF 25.6.2</a>
     */

    public static Apfloat bernoulli(long n, long precision)
        throws IllegalArgumentException, ApfloatRuntimeException
    {
        if (n < 0)
        {
            throw new IllegalArgumentException("Bernoulli number of a negative index");
        }
        if (n <= MAX_TANGENT_BERNOULLI)
        {
            return bernoulli((int) n, tangentNumbers((int) n / 2 + 1), precision, ApfloatContext.getContext().getDefaultRadix());
        }
        if ((n & 1) == 1)
        {
            return Apfloat.ZERO;
        }
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        Apfloat index = new Apfloat(n, workingPrecision);
        Apcomplex zeta = zetaOfLargeRealPart(index);
        if (zeta == null)
        {
            zeta = zetaOfInteger(n, workingPrecision, index.radix());
        }
        Apfloat twoPi = ApfloatMath.pi(workingPrecision).multiply(new Apfloat(2, workingPrecision)),
                value = ApfloatMath.gamma(new Apfloat(n + 1, workingPrecision)).multiply(new Apfloat(2, workingPrecision)).multiply(zeta.real()).divide(ApfloatMath.pow(twoPi, n));
        if ((n & 3) == 0)
        {
            value = value.negate();
        }
        return value.precision(precision);
    }

    // B(n) for 0 <= n < 2 tangent.length: B(2j) = (-1)^(j-1) 2j T(j) / (4^j (4^j - 1))
    private static Apfloat bernoulli(int n, BigInteger[] tangent, long precision, int radix)
    {
        if (n < 2)
        {
            return (n == 0 ? new Apfloat(1, precision, radix) : new Apfloat(-1, precision, radix).divide(new Apint(2, radix)));
        }
        if ((n & 1) == 1)
        {
            return Apfloat.ZERO;
        }
        BigInteger four = BigInteger.ONE.shiftLeft(n),
                   numerator = tangent[n / 2].multiply(BigInteger.valueOf(n)),
                   denominator = four.multiply(four.subtract(BigInteger.ONE));
        return new Apfloat((n & 2) == 0 ? numerator.negate() : numerator, precision, radix).divide(new Apfloat(denominator, precision, radix));
    }

    // Largest number of terms with a negative real part of k + a, which are summed one by one
    private static final long MAX_REFLECTED_TERMS = 100000;

    /**
     * Lerch transcendent as the sum of <i>z</i><sup><i>k</i></sup> /
     * ((<i>k</i> + <i>a</i>)<sup>2</sup>)<sup><i>s</i>/2</sup>, which leaves out a term with
     * <i>k</i> + <i>a</i> = 0.<p>
     *
     * The square takes the sign of <i>k</i> + <i>a</i> away. The terms with a positive real part of
     * <i>k</i> + <i>a</i> are those of {@link #lerchPhi(Apcomplex, Apcomplex, Apcomplex)}; the
     * finitely many others have -(<i>k</i> + <i>a</i>) as the base of the power, and are real for
     * real arguments where the terms of that sum are not.
     *
     * @param z The argument.
     * @param s The exponent.
     * @param a The shift.
     *
     * @return The sum, to the smallest precision of the arguments.
     *
     * @throws ArithmeticException If the sum of the rest of the terms cannot be calculated, or the real part of the shift is below -100000.
     */

    public static Apcomplex lerchPhiOfSquares(Apcomplex z, Apcomplex s, Apcomplex a)
        throws ArithmeticException, ApfloatRuntimeException
    {
        // The principal value of the square root of (k + a)^2 is k + a for an angle in (-pi/2, pi/2]
        if (a.real().signum() > 0 || (a.real().signum() == 0 && a.imag().signum() > 0))
        {
            return lerchPhi(z, s, a);
        }
        long precision = Math.min(z.precision(), Math.min(s.precision(), a.precision()));
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate Lerch transcendent to infinite precision", "lerchPhi.infinitePrecision");
        }
        Apfloat size = a.real().negate();
        if (size.compareTo(new Apfloat(MAX_REFLECTED_TERMS, Apfloat.INFINITE, size.radix())) > 0)
        {
            throw new ArithmeticException("Lerch transcendent with too many terms of a negative shift");
        }
        // The first k with an angle of k + a in (-pi/2, pi/2]
        long terms = ApfloatMath.ceil(size).longValue();
        if (size.isInteger() && a.imag().signum() <= 0)
        {
            terms++;
        }
        // Outside of the unit circle and for a negative exponent the first terms and the rest are larger than their sum
        long guard = ApfloatHelperShim.EXTRA_PRECISION;
        for (int attempt = 0; attempt < MAX_LERCH_ATTEMPTS; attempt++)
        {
            long[] lost = new long[1];
            Apcomplex sum = lerchSumOfSquares(z, s, a, terms, precision + guard, lost);
            if (lost[0] + 5 <= guard)
            {
                return ApfloatHelperShim.limitPrecision(sum, precision);
            }
            guard = lost[0] + ApfloatHelperShim.EXTRA_PRECISION;
        }
        throw new LossOfPrecisionException("Lerch series loses its digits");
    }

    // The given number of terms with the base -(k+a), and the rest; lost[0] receives the number of digits which the
    // largest of the partial sums has in front of the result
    private static Apcomplex lerchSumOfSquares(Apcomplex z, Apcomplex s, Apcomplex a, long terms, long workingPrecision, long[] lost)
    {
        int radix = a.radix();
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        Apcomplex zw = ApfloatHelperShim.ensurePrecision(z, workingPrecision),
                  sw = ApfloatHelperShim.ensurePrecision(s, workingPrecision),
                  aw = ApfloatHelperShim.ensurePrecision(a, workingPrecision),
                  power = new Apfloat(1, workingPrecision, radix),
                  sum = Apcomplex.ZERO;
        long largest = Long.MIN_VALUE;
        for (long k = 0; k < terms && !power.isZero(); k++)
        {
            ApfloatHelperShim.checkInterrupted();
            Apcomplex base = h.add(aw, new Apint(k, radix)).negate();
            if (!base.isZero())
            {
                Apcomplex term = h.multiply(power, pow(base, sw.negate(), workingPrecision));
                largest = Math.max(largest, term.scale());
                sum = h.add(sum, term);
            }
            power = h.multiply(power, zw);
        }
        if (!power.isZero())
        {
            Apcomplex rest = h.multiply(power, lerchPhi(zw, sw, h.add(aw, new Apint(terms, radix))));
            largest = Math.max(largest, rest.scale());
            sum = h.add(sum, rest);
        }
        lost[0] = (sum.isZero() ? 2 * workingPrecision : Math.max(0, largest - sum.scale()));
        return sum;
    }

    // The largest |log z| / (2 pi) for which the Bernoulli series of the Euler-Maclaurin formula is used, and its largest order
    private static final double MAX_EULER_MACLAURIN_RATIO = 0.9;
    private static final double MAX_EULER_MACLAURIN_ORDER = 5000.0;

    // The Lerch transcendent next to and outside of the unit circle: the first terms of the series, and the rest from the
    // Euler-Maclaurin formula or - where its Bernoulli series does not converge - from the Abel-Plana formula
    private static Apcomplex lerchContinuation(Apcomplex z, Apcomplex s, Apcomplex a, long precision)
    {
        int radix = z.radix();
        if (z.imag().signum() == 0 && z.real().equals(new Apfloat(1, z.precision(), radix)))
        {
            throw new ArithmeticException("Lerch transcendent of the argument 1");
        }
        Apcomplex log = ApcomplexMath.log(z.precision(ApfloatHelperShim.EXTRA_PRECISION));
        // The Bernoulli series has the ratio (|log z| / (2 pi))^2
        double ratio = Math.max(Math.hypot(log.real().doubleValue(), log.imag().doubleValue()) / (2.0 * Math.PI), 1.0e-3),
               growth = Math.max(0.0, log.real().doubleValue()),
               size = ApcomplexMath.abs(s).doubleValue();
        if (ratio < MAX_EULER_MACLAURIN_RATIO)
        {
            Apcomplex previous = null;
            long guard = ApfloatHelperShim.EXTRA_PRECISION + 5;
            for (int attempt = 0; attempt < MAX_LERCH_ATTEMPTS; attempt++)
            {
                double digits = (precision + guard) * Math.log(radix),
                       total = digits,
                       order = 0.0,
                       shift = 10.0;
                // Outside of the unit circle the first terms and the rest are larger than their sum by z^n, which takes more digits,
                // a higher derivative and with that a larger n. The shifted argument keeps the expansion in 1 / A decreasing up to there
                for (int i = 0; i < 100 && order <= MAX_EULER_MACLAURIN_ORDER; i++)
                {
                    total = digits + growth * Math.max(0.0, shift - a.real().doubleValue());
                    order = Math.max(total / -Math.log(ratio), 8.0);
                    double next = (Math.max(order, total) + size) / (2.0 * Math.PI) * 1.3 + 10.0;
                    if (next <= shift + 0.5)
                    {
                        break;
                    }
                    shift = next;
                }
                long start = Math.max(0, (long) Math.ceil(shift - a.real().doubleValue())) + 3L * attempt,
                     loss = (long) Math.ceil(start * growth / Math.log(radix));
                if (order > MAX_EULER_MACLAURIN_ORDER || loss > precision + 100)
                {
                    break;
                }
                Apcomplex result;
                try
                {
                    result = lerchEulerMaclaurin(z, s, a, start, precision + guard + loss, (int) (Math.max(order, 0.5 * total) + size) + 50);
                }
                catch (ArithmeticException | LossOfPrecisionException ex)
                {
                    break;
                }
                if (previous != null && GuardDigitsHelper.agree(previous, result, precision))
                {
                    return ApfloatHelperShim.limitPrecision(result, precision);
                }
                previous = result;
                guard = (attempt == 0 ? guard + 10 : 2 * guard);
            }
        }
        return lerchAbelPlana(z, s, a, precision);
    }

    // sum_{k<n} z^k (k+a)^(-s) + z^n (int_0^oo g + g(0)/2 - sum_j B(2j)/(2j)! g^(2j-1)(0)) with g(x) = z^x (x+A)^(-s) and A = a + n
    private static Apcomplex lerchEulerMaclaurin(Apcomplex z, Apcomplex s, Apcomplex a, long n, long workingPrecision, int max)
    {
        int radix = z.radix();
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        Apfloat one = new Apfloat(1, workingPrecision, radix);
        Apcomplex zw = ApfloatHelperShim.ensurePrecision(z, workingPrecision),
                  sw = ApfloatHelperShim.ensurePrecision(s, workingPrecision),
                  aw = ApfloatHelperShim.ensurePrecision(a, workingPrecision),
                  ns = sw.negate(),
                  log = h.log(zw);
        Apcomplex[] head = lerchHead(h, zw, ns, aw, n);
        Apcomplex shifted = h.add(aw, new Apint(n, radix)),
                  base = pow(shifted, ns, workingPrecision),
                  tail = h.add(lerchIntegral(h, shifted, sw, log, one), h.divide(base, new Apint(2, radix)));
        // From (x + A) g'(x) = (L (x + A) - s) g(x) with L = log(z): A g^(m+1)(0) = (L A - s - m) g^(m)(0) + L m g^(m-1)(0)
        Apfloat[] b = bernoulliOverFactorial(max / 2 + 1, workingPrecision, radix);
        Apcomplex factor = h.add(h.multiply(log, shifted), ns),
                  before = Apcomplex.ZERO,
                  derivative = base;
        long smallest = Long.MAX_VALUE;
        for (int m = 1; m <= max; m++)
        {
            ApfloatHelperShim.checkInterrupted();
            Apcomplex next = h.divide(h.add(h.multiply(h.subtract(factor, new Apint(m - 1, radix)), derivative),
                                            h.multiply(h.multiply(log, new Apint(m - 1, radix)), before)), shifted);
            before = derivative;
            derivative = next;
            if ((m & 1) == 0)
            {
                continue;
            }
            Apcomplex term = h.multiply(derivative, b[(m + 1) / 2]);
            if (!term.isZero())
            {
                if (smallest != Long.MAX_VALUE && term.scale() > smallest + 3)
                {
                    throw new ArithmeticException("Euler-Maclaurin terms grow");
                }
                smallest = Math.min(smallest, term.scale());
            }
            tail = h.subtract(tail, term);
            if (small(term, Math.max(tail.isZero() ? base.scale() : tail.scale(), base.scale()) - workingPrecision))
            {
                return h.add(head[0], h.multiply(head[1], tail));
            }
        }
        throw new ArithmeticException("Euler-Maclaurin series does not end");
    }

    // { sum_{k<n} z^k (k+a)^w, z^n }
    private static Apcomplex[] lerchHead(FixedPrecisionApfloatHelper h, Apcomplex z, Apcomplex w, Apcomplex a, long n)
    {
        int radix = z.radix();
        Apcomplex sum = Apcomplex.ZERO,
                  power = new Apfloat(1, h.precision(), radix);
        for (long k = 0; k < n; k++)
        {
            ApfloatHelperShim.checkInterrupted();
            sum = h.add(sum, h.multiply(power, pow(h.add(a, new Apint(k, radix)), w, h.precision())));
            power = h.multiply(power, z);
        }
        return new Apcomplex[] { sum, power };
    }

    // int_0^oo z^x (x+a)^(-s) dx = z^(-a) (-L)^(s-1) gamma(1-s, -a L) with L = log(z), and its continuation beyond the unit circle
    private static Apcomplex lerchIntegral(FixedPrecisionApfloatHelper h, Apcomplex a, Apcomplex s, Apcomplex log, Apfloat one)
    {
        Apcomplex minusLog = log.negate(),
                  w = h.multiply(a, minusLog),
                  gamma = h.gamma(h.subtract(one, s), w);
        // The angle of -a L is the sum of the two angles, which may be on the next sheet of the incomplete gamma function:
        // gamma(1-s, w e^(+-2 pi i)) = e^(-+2 pi i s) gamma(1-s, w) +- 2 pi i e^(-+pi i s) / gamma(s), DLMF 8.2.9
        long sheet = Math.round((angle(a) + angle(minusLog) - angle(w)) / (2.0 * Math.PI));
        if (sheet != 0)
        {
            Apcomplex i = new Apcomplex(Apfloat.ZERO, sheet > 0 ? one : one.negate()),
                      half = h.exp(h.multiply(h.multiply(i, h.pi()), s).negate());
            gamma = h.multiply(half, h.add(h.multiply(half, gamma),
                                           h.multiply(h.multiply(h.multiply(i, h.pi()), new Apint(2, a.radix())), ApcomplexHypercombMath.reciprocalGamma(h, s))));
        }
        return h.multiply(h.multiply(h.exp(h.multiply(a, log).negate()), h.exp(h.multiply(h.subtract(s, one), h.log(minusLog)))), gamma);
    }

    // The angle in (-pi, pi]
    private static double angle(Apcomplex z)
    {
        // The digits of a number, without its exponent, are in the range of a double
        long scale = z.scale();
        double x = ApfloatMath.scale(z.real(), -scale).doubleValue(),
               y = ApfloatMath.scale(z.imag(), -scale).doubleValue();
        return (z.imag().signum() == 0 ? (x < 0.0 ? Math.PI : 0.0) : Math.atan2(y, x));
    }

    // The tangent numbers T(1), ..., T(n): Brent and Harvey, Fast computation of Bernoulli, tangent and secant numbers
    static BigInteger[] tangentNumbers(int n)
    {
        BigInteger[] t = new BigInteger[n + 1];
        t[1] = BigInteger.ONE;
        for (int k = 2; k <= n; k++)
        {
            t[k] = t[k - 1].multiply(BigInteger.valueOf(k - 1));
        }
        for (int k = 2; k <= n; k++)
        {
            ApfloatHelperShim.checkInterrupted();
            for (int j = k; j <= n; j++)
            {
                t[j] = t[j - 1].multiply(BigInteger.valueOf(j - k)).add(t[j].multiply(BigInteger.valueOf(j - k + 2)));
            }
        }
        return t;
    }

    // The table of bernoulliOverFactorial() as last calculated
    private static volatile BernoulliTable bernoulliTable;

    private record BernoulliTable(long precision, int radix, Apfloat[] values)
    {
    }

    /**
     * The coefficients <i>B</i><sub>2j</sub> / (2<i>j</i>)! of the Euler-Maclaurin formula.
     *
     * @param n The number of coefficients.
     * @param precision The precision.
     * @param radix The radix.
     *
     * @return An array with at least <i>n</i> + 1 elements, whose element at 0 is <code>null</code>. It must not be changed.
     */

    static Apfloat[] bernoulliOverFactorial(int n, long precision, int radix)
        throws ApfloatRuntimeException
    {
        BernoulliTable table = bernoulliTable;
        if (table != null && table.values.length > n && table.precision >= precision && table.radix == radix)
        {
            return table.values;
        }
        // Some more than asked for: the next sums are often a little longer
        int size = n + n / 8 + 8;
        long tablePrecision = precision + precision / 8 + 8;
        BigInteger[] tangent = tangentNumbers(size);
        Apfloat[] values = new Apfloat[size + 1];
        Apfloat factorial = new Apfloat(1, tablePrecision, radix);
        for (int j = 1; j <= size; j++)
        {
            ApfloatHelperShim.checkInterrupted();
            factorial = factorial.multiply(new Apint((2L * j - 1) * (2L * j), radix));
            values[j] = bernoulli(2 * j, tangent, tablePrecision, radix).divide(factorial);
        }
        bernoulliTable = new BernoulliTable(tablePrecision, radix, values);
        return values;
    }

    // Abel-Plana: sum f(k) = f(0)/2 + int_0^oo f + i int_0^oo (f(it) - f(-it)) / (e^(2 pi t) - 1) dt for f(x) = z^x (x+a)^(-s)
    // and a positive real part of a, with a double exponential quadrature. Slow: hundreds of logarithms
    private static Apcomplex lerchAbelPlana(Apcomplex z, Apcomplex s, Apcomplex a, long precision)
    {
        int radix = z.radix();
        // the first terms, until the real part of the shifted a is at least 1
        long first = Math.max(0, (long) Math.ceil(1.0 - a.real().doubleValue())),
             guard = 2 * ApfloatHelperShim.EXTRA_PRECISION + (long) Math.ceil(first * Math.max(0.0, Math.log(ApcomplexMath.abs(z).doubleValue()) / Math.log(radix)));
        for (int attempt = 0; attempt < MAX_LERCH_ATTEMPTS; attempt++)
        {
            long workingPrecision = precision + guard,
                 largest = Long.MIN_VALUE;
            FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
            Apfloat one = new Apfloat(1, workingPrecision, radix),
                    pi = h.pi();
            Apcomplex zw = ApfloatHelperShim.ensurePrecision(z, workingPrecision),
                      sw = ApfloatHelperShim.ensurePrecision(s, workingPrecision),
                      aw = ApfloatHelperShim.ensurePrecision(a, workingPrecision),
                      ns = sw.negate(),
                      log = h.log(zw);
            Apcomplex[] head = lerchHead(h, zw, ns, aw, first);
            Apcomplex shifted = h.add(aw, new Apint(first, radix)),
                      middle = h.add(h.divide(pow(shifted, ns, workingPrecision), new Apint(2, radix)), lerchIntegral(h, shifted, sw, log, one)),
                      sum = Apcomplex.ZERO,
                      previous = null;
            // z^(it) grows as e^(|arg z| t) against the e^(2 pi t) of the denominator
            double decay = 2.0 * Math.PI - Math.abs(log.imag().doubleValue()),
                   digits = workingPrecision * Math.log(radix);
            // Every level has the nodes in the middle of those of the levels before it
            for (int level = 3; level <= 11; level++)
            {
                Apfloat step = h.divide(one, new Apint(1L << level, radix));
                int stride = (level == 3 ? 1 : 2);
                for (int direction = -1; direction <= 1; direction += 2)
                {
                    int small = 0;
                    for (long k = (stride == 2 || direction < 0 ? 1 : 0); small < 3; k += stride)
                    {
                        ApfloatHelperShim.checkInterrupted();
                        // t = e^(pi/2 sinh(u)), with the weight t pi/2 cosh(u)
                        Apfloat e = ApfloatFastExpLog.exp(h.multiply(step, new Apint(direction * k, radix)), workingPrecision),
                                inverse = h.divide(one, e),
                                quarterPi = h.divide(pi, new Apint(4, radix)),
                                t = ApfloatFastExpLog.exp(h.multiply(quarterPi, h.subtract(e, inverse)), workingPrecision),
                                weight = h.multiply(h.multiply(t, quarterPi), h.add(e, inverse));
                        Apcomplex term = Apcomplex.ZERO;
                        // otherwise e^(2 pi t) is beyond all digits
                        if (t.scale() <= 9 && decay * t.doubleValue() <= 1.05 * digits + 50.0)
                        {
                            Apcomplex it = new Apcomplex(Apfloat.ZERO, t),
                                      phase = ApfloatFastExpLog.exp(h.multiply(it, log), workingPrecision),
                                      numerator = h.subtract(h.multiply(phase, pow(h.add(shifted, it), ns, workingPrecision)),
                                                             h.divide(pow(h.subtract(shifted, it), ns, workingPrecision), phase));
                            Apfloat denominator = h.subtract(ApfloatFastExpLog.exp(h.multiply(h.multiply(pi, new Apint(2, radix)), t), workingPrecision), one);
                            // at a t below all digits the integrand is finite, and the weight is nothing
                            if (denominator.signum() != 0 && !numerator.isZero())
                            {
                                term = h.multiply(h.divide(numerator, denominator), weight);
                            }
                        }
                        if (!term.isZero())
                        {
                            largest = Math.max(largest, term.scale());
                        }
                        sum = h.add(sum, term);
                        small = (small(term, largest - workingPrecision) ? small + 1 : 0);
                    }
                }
                // i times the integral
                Apcomplex tail = h.add(middle, h.multiply(new Apcomplex(sum.imag().negate(), sum.real()), step)),
                          result = h.add(head[0], h.multiply(head[1], tail));
                if (previous != null && GuardDigitsHelper.agree(previous, result, precision))
                {
                    return ApfloatHelperShim.limitPrecision(result, precision);
                }
                previous = result;
            }
            guard *= 2;
        }
        throw new LossOfPrecisionException("Complete loss of accurate digits");
    }

    // The primes whose terms are summed directly, and taken out of the zeta functions
    private static final long[] SMALL_PRIMES = { 2, 3, 5, 7, 11, 13, 17, 19 };

    // Left of this real part the alternating series loses too many digits, and the reflection formula is used
    private static final double MIN_ALTERNATING_DERIVATIVE = -200.0;

    /**
     * The derivative &zeta;'(<i>s</i>) of the Riemann zeta function: the derivative of the
     * alternating series, with the reflection formula for a real part below -1.
     *
     * @param s The argument.
     *
     * @return &zeta;'(<i>s</i>)
     *
     * @throws ArithmeticException If <i>s</i> is 1.
     *
     * @see <a href="https://dlmf.nist.gov/25.2#E3">DLMF 25.2.3</a>
     * @see <a href="https://dlmf.nist.gov/25.4">DLMF 25.4</a>
     */

    public static Apcomplex zetaDerivative(Apcomplex s)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return zetaDerivative(1, s);
    }

    /**
     * The derivative &zeta;<sup>(<i>n</i>)</sup>(<i>s</i>) of order <i>n</i> &ge; 1, from the
     * derivatives of the alternating series, or by Cauchy's integral formula with the
     * trapezoidal rule on a circle around an <i>s</i> with a large negative real part.
     *
     * @param n The order.
     * @param s The argument.
     *
     * @return &zeta;<sup>(<i>n</i>)</sup>(<i>s</i>)
     *
     * @throws ArithmeticException If <i>s</i> is 1 or <i>n</i> is not positive.
     */

    public static Apcomplex zetaDerivative(long n, Apcomplex s)
        throws ArithmeticException, ApfloatRuntimeException
    {
        if (n < 1 || n > Integer.MAX_VALUE)
        {
            throw new ArithmeticException("Zeta derivative of order " + n);
        }
        long precision = s.precision();
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate zeta derivative to infinite precision", "zeta.infinitePrecision");
        }
        double real = s.real().doubleValue();
        if (real >= (n == 1 ? -1.0 : MIN_ALTERNATING_DERIVATIVE))
        {
            return ZetaWorkaround.alternatingDerivatives(s, (int) n)[(int) n];
        }
        if (n == 1)
        {
            return reflectedDerivative(s);
        }
        try
        {
            return zetaDerivative(n, s, 0.5, precision);
        }
        catch (LossOfPrecisionException lope)
        {
            // a node of the rule at a trivial zero, where the reflection formula has no digits
            return zetaDerivative(n, s, 0.415, precision);
        }
    }

    // zeta'(s) from zeta(s) = chi(s) zeta(1 - s) with chi(s) = 2^s pi^(s - 1) sin(pi s / 2) gamma(1 - s): DLMF 25.4
    private static Apcomplex reflectedDerivative(Apcomplex s)
    {
        long precision = s.precision(),
             // the digits in front of the decimal point are lost by the sine
             workingPrecision = ApfloatHelperShim.extendPrecision(precision) + Math.max(0, s.scale());
        int radix = s.radix();
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        Apfloat one = new Apfloat(1, workingPrecision, radix),
                two = new Apfloat(2, workingPrecision, radix),
                pi = h.pi(),
                halfPi = h.divide(pi, two);
        Apcomplex z = ApfloatHelperShim.ensurePrecision(s, workingPrecision),
                  w = h.subtract(one, z);
        Apcomplex[] zeta = ZetaWorkaround.alternatingDerivatives(w, 1);
        Apcomplex angle = h.multiply(halfPi, z),
                  sine = h.sin(angle),
                  cosine = h.cos(angle),
                  factor = h.multiply(h.multiply(h.pow(two, z), h.pow(pi, h.subtract(z, one))), h.gamma(w)),
                  logarithmic = h.subtract(h.log(h.multiply(two, pi)), h.digamma(w)),
                  // chi'(s) without the common factor
                  dchi = h.add(h.multiply(sine, logarithmic), h.multiply(halfPi, cosine)),
                  result = h.multiply(factor, h.subtract(h.multiply(dchi, zeta[0]), h.multiply(sine, zeta[1])));
        if (s.imag().signum() == 0)
        {
            result = result.real();
        }
        return ApfloatHelperShim.limitPrecision(result, precision);
    }

    private static Apcomplex zetaDerivative(long n, Apcomplex s, double radius, long precision)
    {
        int radix = s.radix();
        // the values on the circle are larger than the derivative times radius^n / n!
        long extra = ApfloatHelperShim.EXTRA_PRECISION + (long) Math.ceil(-(n + 1) * Math.log10(radius)) + n;
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision, extra);
        // The pole is the only singularity: with a radius of at most a quarter of its distance the rule gains log10(4) digits with a node
        int nodes = (int) Math.ceil((workingPrecision * Math.log10(radix) + 2.0) / Math.log10(4.0)) + (int) n;
        nodes += nodes % 2;
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        Apfloat r = new Apfloat(radius, workingPrecision, radix),
                angle = h.divide(h.pi(), new Apfloat(nodes, workingPrecision, radix));
        // the nodes are at the odd multiples of pi / nodes: none of them on the real axis for a real argument
        Apcomplex center = ApfloatHelperShim.ensurePrecision(s, workingPrecision),
                  direction = h.exp(new Apcomplex(Apfloat.ZERO, angle)),
                  step = h.multiply(direction, direction),
                  sum = Apcomplex.ZERO;
        boolean real = (s.imag().signum() == 0);
        // for a real argument the nodes of the lower half are the conjugates of the upper ones
        int count = (real ? nodes / 2 : nodes);
        for (int k = 0; k < count; k++)
        {
            ApfloatHelperShim.checkInterrupted();
            Apcomplex value = h.divide(ZetaWorkaround.zeta(h.add(center, h.multiply(r, direction))), h.pow(direction, n));
            if (real)
            {
                value = h.multiply(new Apfloat(2, workingPrecision, radix), value.real());
            }
            sum = h.add(sum, value);
            direction = h.multiply(direction, step);
        }
        Apfloat factorial = ApintMath.factorial(n, radix);
        Apcomplex result = h.divide(h.multiply(factorial, sum), h.multiply(h.pow(r, n), new Apfloat(nodes, workingPrecision, radix)));
        return ApfloatHelperShim.limitPrecision(result, precision);
    }

    // The largest number of the bases for which the factor of a zeta function over the primes above 20 is summed as it is
    private static final double MAX_ROUGH_BASE = 1000.0;

    /**
     * Prime zeta function <i>P</i>(<i>s</i>) = &sum; <i>p</i><sup>-<i>s</i></sup> over the
     * primes, for Re(<i>s</i>) &gt; 1.<p>
     *
     * It is the sum of &mu;(<i>k</i>) log(&zeta;(<i>k s</i>)) / <i>k</i>. The primes below 20
     * are summed as they are, and their factors are taken out of the zeta functions: what is
     * left of a zeta function is 1 and a number of the size of 23<sup>-<i>k s</i></sup>,
     * and the sum over <i>k</i> ends early.
     *
     * @param s The argument.
     *
     * @return <i>P</i>(<i>s</i>), to the precision of the argument.
     *
     * @throws ArithmeticException If the real part of the argument is not above 1.
     *
     * @see <a href="https://dlmf.nist.gov/25.2#E11">DLMF 25.2.11</a>, the product over the primes
     */

    public static Apcomplex primeZeta(Apcomplex s)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = s.precision();
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate prime zeta function to infinite precision", "primeZeta.infinitePrecision");
        }
        int radix = s.radix();
        if (s.real().compareTo(ApfloatHelperShim.ONES[radix]) <= 0)
        {
            throw new ArithmeticException("Prime zeta series needs a real part above 1");
        }
        double real = s.real().doubleValue(),
               logRadix = Math.log(radix);
        // The primes from 23 on are nothing against the power of 2 for a large real part
        boolean small = (real * Math.log(23.0 / 2.0) <= ApfloatHelperShim.extendPrecision(precision) * logRadix);
        // The result is of the size of 2^(-s), and every term is accurate to the last digit of 1
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision) + (small ? (long) Math.ceil(real * Math.log(2.0) / logRadix) : 0);
        double digits = workingPrecision * logRadix;
        // The bases of the direct sums, with the small primes among them
        int bases = (small ? (int) Math.min(MAX_ROUGH_BASE, Math.exp(Math.min(digits / real, 100.0))) + 1 : 0);
        bases = Math.max(bases, 19);
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        Apfloat one = new Apfloat(1, workingPrecision, radix);
        Apcomplex sw = ApfloatHelperShim.ensurePrecision(s, workingPrecision),
                  sum = Apcomplex.ZERO;
        Apcomplex[] base = powers(bases, sw, workingPrecision);
        for (long p : SMALL_PRIMES)
        {
            sum = h.add(sum, base[(int) p]);
        }
        // Terms until 23^(-k Re(s)) is below the last digit
        long terms = (small ? (long) Math.ceil(digits / (real * Math.log(23.0))) + 1 : 0);
        for (long k = 1; k <= terms; k++)
        {
            int mu = moebius(k);
            if (mu == 0)
            {
                continue;
            }
            ApfloatHelperShim.checkInterrupted();
            // m^(-k s) is below the last digit from here on
            double last = Math.exp(Math.min(digits / (k * real), 100.0));
            Apcomplex rest;
            if (last < bases)
            {
                rest = one;
                for (int m = 23; m <= last; m += 2)
                {
                    if (isRough(m, SMALL_PRIMES))
                    {
                        rest = h.add(rest, h.pow(base[m], k));
                    }
                }
            }
            else
            {
                rest = ZetaWorkaround.zeta(h.multiply(sw, new Apint(k, radix)));
                for (long p : SMALL_PRIMES)
                {
                    rest = h.multiply(rest, h.subtract(one, h.pow(base[(int) p], k)));
                }
            }
            Apcomplex term = h.divide(ApfloatFastExpLog.log(rest, workingPrecision), new Apint(k, radix));
            sum = (mu > 0 ? h.add(sum, term) : h.subtract(sum, term));
        }
        return ApfloatHelperShim.limitPrecision(sum, precision);
    }

    /**
     * The derivative <i>P</i><sup>(<i>n</i>)</sup>(<i>s</i>) of the prime zeta function, the sum
     * of (-log <i>p</i>)<sup><i>n</i></sup> <i>p</i><sup>-<i>s</i></sup> over the primes
     * <i>p</i>, for Re(<i>s</i>) &gt; 1.<p>
     *
     * The terms of the series for <i>P</i>(<i>s</i>) are expanded as power series in <i>h</i> at
     * <i>s</i> + <i>h</i>. As there, the primes below 20 are summed as they are.
     *
     * @param n The order.
     * @param s The argument.
     *
     * @return <i>P</i><sup>(<i>n</i>)</sup>(<i>s</i>), to the precision of the argument.
     *
     * @throws ArithmeticException If the real part of the argument is not above 1 or <i>n</i> is not positive.
     */

    public static Apcomplex primeZetaDerivative(int n, Apcomplex s)
        throws ArithmeticException, ApfloatRuntimeException
    {
        if (n < 1)
        {
            throw new ArithmeticException("Prime zeta derivative of order " + n);
        }
        long precision = s.precision();
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate prime zeta derivative to infinite precision", "primeZeta.infinitePrecision");
        }
        int radix = s.radix();
        if (s.real().compareTo(ApfloatHelperShim.ONES[radix]) <= 0)
        {
            throw new ArithmeticException("Prime zeta series needs a real part above 1");
        }
        double real = s.real().doubleValue(),
               logRadix = Math.log(radix);
        // The primes from 23 on, with their logarithms, are nothing against the power of 2 for a large real part
        double resultDigits = ApfloatHelperShim.extendPrecision(precision) * logRadix;
        boolean small = (real * Math.log(23.0 / 2.0) - n * Math.log(Math.log(23.0) / Math.log(2.0)) <= resultDigits + 10.0);
        // The terms with k are derivatives in k s, with a factor k^n
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision)
                + (small ? (long) Math.ceil((real * Math.log(2.0) + n * Math.log(resultDigits + real + n)) / logRadix) : 0);
        double digits = workingPrecision * logRadix;
        int bases = (small ? (int) Math.min(MAX_ROUGH_BASE, Math.exp(Math.min(digits / real, 100.0))) + 1 : 0);
        bases = Math.max(bases, 19);
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        Apfloat one = new Apfloat(1, workingPrecision, radix);
        Apcomplex sw = ApfloatHelperShim.ensurePrecision(s, workingPrecision),
                  sum = Apcomplex.ZERO;
        Apcomplex[] base = powers(bases, sw, workingPrecision);
        Apfloat[] log = new Apfloat[bases + 1];
        for (long p : SMALL_PRIMES)
        {
            log[(int) p] = h.log(new Apfloat(p, workingPrecision, radix));
            sum = h.add(sum, h.multiply(base[(int) p], ApfloatMath.pow(log[(int) p].negate(), n)));
        }
        Apfloat factorial = one;
        for (int j = 2; j <= n; j++)
        {
            factorial = h.multiply(factorial, new Apint(j, radix));
        }
        // m^(-k s) falls below the last digit later with its factor (k log(m))^n
        long terms = (small ? (long) Math.ceil((digits + n * Math.log(digits + n)) / (real * Math.log(23.0))) + 1 : 0);
        for (long k = 1; k <= terms; k++)
        {
            int mu = moebius(k);
            if (mu == 0)
            {
                continue;
            }
            ApfloatHelperShim.checkInterrupted();
            Apint factor = new Apint(k, radix);
            double last = Math.exp(Math.min((digits + n * Math.log(digits + n)) / (k * real), 100.0));
            // The coefficients of h^0, ..., h^n of the rough part of zeta(k (s + h))
            Apcomplex[] rest = new Apcomplex[n + 1];
            if (last < bases)
            {
                Arrays.fill(rest, Apcomplex.ZERO);
                rest[0] = one;
                for (int m = 23; m <= last; m += 2)
                {
                    if (isRough(m, SMALL_PRIMES))
                    {
                        if (log[m] == null)
                        {
                            log[m] = h.log(new Apfloat(m, workingPrecision, radix));
                        }
                        Apcomplex term = h.pow(base[m], k);
                        Apfloat x = h.multiply(log[m], factor).negate();
                        for (int j = 0; j <= n; j++)
                        {
                            rest[j] = h.add(rest[j], term);
                            term = h.divide(h.multiply(term, x), new Apint(j + 1, radix));
                        }
                    }
                }
            }
            else
            {
                rest = ZetaWorkaround.alternatingDerivatives(h.multiply(sw, factor), n);
                Apfloat scale = one;
                for (int j = 1; j <= n; j++)
                {
                    scale = h.divide(h.multiply(scale, factor), new Apint(j, radix));
                    rest[j] = h.multiply(rest[j], scale);
                }
                for (long p : SMALL_PRIMES)
                {
                    // times 1 - p^(-k (s + h))
                    Apcomplex[] power = new Apcomplex[n + 1];
                    power[0] = h.pow(base[(int) p], k);
                    Apfloat x = h.multiply(log[(int) p], factor).negate();
                    for (int j = 1; j <= n; j++)
                    {
                        power[j] = h.divide(h.multiply(power[j - 1], x), new Apint(j, radix));
                    }
                    for (int j = n; j >= 0; j--)
                    {
                        Apcomplex product = Apcomplex.ZERO;
                        for (int i = 0; i <= j; i++)
                        {
                            product = h.add(product, h.multiply(rest[j - i], power[i]));
                        }
                        rest[j] = h.subtract(rest[j], product);
                    }
                }
            }
            // j l(j) r(0) = j r(j) - sum(i l(i) r(j - i)) for the logarithm l of r
            Apcomplex[] derivative = new Apcomplex[n + 1];
            for (int j = 1; j <= n; j++)
            {
                Apcomplex value = h.multiply(rest[j], new Apint(j, radix));
                for (int i = 1; i < j; i++)
                {
                    value = h.subtract(value, h.multiply(derivative[i], rest[j - i]));
                }
                derivative[j] = h.divide(value, rest[0]);
            }
            Apcomplex term = h.divide(h.multiply(derivative[n], factorial), new Apint(k * n, radix));
            sum = (mu > 0 ? h.add(sum, term) : h.subtract(sum, term));
        }
        return ApfloatHelperShim.limitPrecision(sum, precision);
    }

    /**
     * The sum &sum; <i>e</i><sub><i>n</i></sub> log &zeta;<sub><i>P</i></sub>(<i>n</i>) over
     * <i>n</i> &ge; 2, where &zeta;<sub><i>P</i></sub>(<i>n</i>) =
     * &zeta;(<i>n</i>) &prod;<sub><i>p</i></sub> (1 - <i>p</i><sup>-<i>n</i></sup>) is the
     * zeta function without the factors of the removed primes <i>p</i>. Its exponential is the
     * Euler product &prod; (1 - <i>q</i><sup>-<i>n</i></sup>)<sup>-<i>e</i><sub><i>n</i></sub></sup>
     * over the other primes <i>q</i>, and with the weights
     * &sum;<sub><i>k</i>|<i>n</i></sub> &mu;(<i>k</i>) <i>c</i><sub><i>n</i>/<i>k</i></sub> / <i>k</i>
     * it is the sum &sum; <i>c</i><sub><i>n</i></sub> <i>q</i><sup>-<i>n</i></sup> over these
     * primes.<p>
     *
     * When the removed primes are all the primes below <i>P</i>,
     * &zeta;<sub><i>P</i></sub>(<i>n</i>) - 1 is the sum of <i>m</i><sup>-<i>n</i></sup> over the
     * integers <i>m</i> &gt; 1 without a prime factor below <i>P</i>, which is summed as it is when
     * its terms fall below the last digit after a few thousand <i>m</i>.<p>
     *
     * @param e The weights, <i>e</i><sub><i>n</i></sub> at the index <i>n</i>; the entries at 0
     *          and 1 and <code>null</code> entries are ignored.
     * @param removedPrimes All the primes below <i>P</i>, in increasing order.
     * @param precision The working precision; the result is accurate to the last digit of 1.
     * @param radix The radix.
     *
     * @return The sum.
     */

    public static Apfloat zetaLogSum(Apfloat[] e, long[] removedPrimes, long precision, int radix)
        throws ApfloatRuntimeException
    {
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        Apfloat one = new Apfloat(1, workingPrecision, radix),
                logSum = Apfloat.ZERO;
        double digits = workingPrecision * Math.log(radix);
        for (int n = 2; n < e.length; n++)
        {
            if (e[n] == null || e[n].signum() == 0)
            {
                continue;
            }
            ApfloatHelperShim.checkInterrupted();
            Apfloat zeta;
            // m^-n is below the last digit from m = exp(digits / n) on
            double last = Math.exp(digits / n);
            if (last <= 4000.0)
            {
                zeta = one;
                long end = (long) Math.ceil(last);
                for (long m = (removedPrimes.length == 0 ? 2 : removedPrimes[removedPrimes.length - 1] + 1); m <= end; m++)
                {
                    if (isRough(m, removedPrimes))
                    {
                        zeta = zeta.add(ApfloatMath.pow(new Apfloat(m, workingPrecision, radix), -n));
                    }
                }
            }
            else
            {
                zeta = zetaOfInteger(n, workingPrecision, radix);
                for (long p : removedPrimes)
                {
                    zeta = zeta.multiply(one.subtract(ApfloatMath.pow(new Apfloat(p, workingPrecision, radix), -n)));
                }
            }
            logSum = logSum.add(e[n].precision(workingPrecision).multiply(ApfloatFastExpLog.log(zeta, workingPrecision).real()));
        }
        return logSum;
    }

    // m has no factor among the primes, which are all the primes below a bound
    private static boolean isRough(long m, long[] primes)
    {
        for (long p : primes)
        {
            if (p * p > m)
            {
                // the smallest prime factor of a composite m is at most sqrt(m)
                return true;
            }
            if (m % p == 0)
            {
                return false;
            }
        }
        return true;
    }

    private static int moebius(long k)
    {
        int result = 1;
        for (long p = 2; p * p <= k; p++)
        {
            if (k % p == 0)
            {
                k /= p;
                if (k % p == 0)
                {
                    return 0;
                }
                result = -result;
            }
        }
        return (k > 1 ? -result : result);
    }

    /**
     * Riemann zeta function next to its pole at 1. The value is
     * 1 / (<i>s</i> - 1) + &gamma; + ..., so it has only as many digits as <i>s</i> - 1 has, which
     * are fewer than those of <i>s</i> by the number of zeros after the 1. The argument is taken as
     * the decimal number it shows, and the digits which are lost are added to it first.
     *
     * @param s The argument.
     * @param precision The precision of the result.
     * @param maxLostDigits The most digits which are added.
     *
     * @return &zeta;(<i>s</i>), or <code>null</code> if <i>s</i> is 1, not next to 1, or nearer to it than <code>maxLostDigits</code> digits.
     */

    public static Apcomplex zetaNearPole(Apcomplex s, long precision, long maxLostDigits)
        throws ApfloatRuntimeException
    {
        Apcomplex distance = s.subtract(Apcomplex.ONE);
        if (distance.isZero())
        {
            return null;
        }
        long lostDigits = 1 - distance.scale();
        if (lostDigits <= 1 || lostDigits > maxLostDigits)
        {
            return null;
        }
        long workingPrecision = precision + lostDigits + 5;
        return ZetaWorkaround.zeta(new Apcomplex(s.real().precision(workingPrecision), s.imag().precision(workingPrecision)));
    }

    /**
     * The sum &sum; <i>e</i><sub><i>n</i></sub> log &zeta;<sub><i>P</i></sub>(<i>n</i>/<i>m</i>) over
     * <i>n</i> &gt; <i>m</i>, the counterpart of {@link #zetaLogSum(Apfloat[], long[], long, int)} for the
     * roots <i>q</i><sup>-1/<i>m</i></sup> of the primes. The zeta functions come from the
     * Euler-Maclaurin formula with the same number of terms for all arguments, so the powers
     * <i>j</i><sup>-<i>n</i>/<i>m</i></sup> of an argument follow from those of the argument before.
     *
     * @param e The weights, <i>e</i><sub><i>n</i></sub> at the index <i>n</i>; <code>null</code> entries and the entries up to <i>m</i> are ignored.
     * @param m The root.
     * @param removedPrimes All the primes below <i>P</i>.
     * @param precision The working precision; the result is accurate to the last digit of 1.
     * @param checkpoint Called regularly; it may throw to stop the calculation.
     *
     * @return The sum, or <code>null</code> if a zeta function does not converge.
     */

    public static Apfloat zetaRootLogSum(Apfloat[] e, int m, long[] removedPrimes, long precision, Runnable checkpoint)
        throws ApfloatRuntimeException
    {
        long digits = precision + 5;
        Apfloat one = new Apfloat(1, digits);
        double largestArgument = (double) e.length / m;
        // The corrections decrease at least like (1 / pi)^(2 i) for 2 i <= N
        int bigN = (int) Math.max(10, digits + (long) Math.ceil(largestArgument));
        Apfloat n = new Apfloat(bigN, digits);
        // j^(-1/m) and j^(-i/m) for the integers j <= N and for the removed primes
        Apfloat[] steps = new Apfloat[bigN + 1],
                  powers = new Apfloat[bigN + 1];
        for (int j = 1; j <= bigN; j++)
        {
            steps[j] = ApfloatMath.inverseRoot(new Apfloat(j, digits), m);
            powers[j] = one;
        }
        Apfloat[] primeSteps = new Apfloat[removedPrimes.length],
                  primePowers = new Apfloat[removedPrimes.length];
        for (int j = 0; j < primeSteps.length; j++)
        {
            long p = removedPrimes[j];
            primeSteps[j] = (p <= bigN ? steps[(int) p] : ApfloatMath.inverseRoot(new Apfloat(p, digits), m));
            primePowers[j] = one;
        }
        // B(2 i) / ((2 i)! N^(2 i - 1))
        Apfloat[] corrections = new Apfloat[bigN / 2];
        Apfloat scale = n,
                n2 = n.multiply(n);
        for (int i = 1; 2 * i <= bigN; i++)
        {
            scale = scale.divide(n2).divide(new Apfloat((2L * i - 1L) * (2L * i), digits));
            corrections[i - 1] = bernoulli(2L * i, digits).multiply(scale);
        }
        Apfloat epsilon = ApfloatMath.scale(one, -digits),
                logSum = Apfloat.ZERO;
        for (int i = 1; i < e.length; i++)
        {
            checkpoint.run();
            for (int j = 2; j <= bigN; j++)
            {
                powers[j] = powers[j].multiply(steps[j]);
            }
            for (int j = 0; j < primePowers.length; j++)
            {
                primePowers[j] = primePowers[j].multiply(primeSteps[j]);
            }
            if (i <= m || e[i] == null)
            {
                continue;
            }
            Apfloat s = new Apfloat(i, digits).divide(new Apfloat(m, digits)),
                    zeta = one;
            for (int j = 2; j < bigN; j++)
            {
                zeta = zeta.add(powers[j]);
            }
            Apfloat last = powers[bigN];
            zeta = zeta.add(last.multiply(n).divide(s.subtract(one))).add(last.divide(new Apfloat(2, digits)));
            Apfloat rising = s.multiply(last);
            boolean converged = false;
            for (int c = 0; c < corrections.length && !converged; c++)
            {
                Apfloat term = corrections[c].multiply(rising);
                zeta = zeta.add(term);
                converged = (ApfloatMath.abs(term).compareTo(epsilon) < 0);
                rising = rising.multiply(s.add(new Apfloat(2L * c + 1L, digits))).multiply(s.add(new Apfloat(2L * c + 2L, digits)));
            }
            if (!converged)
            {
                return null;
            }
            for (Apfloat power : primePowers)
            {
                zeta = zeta.multiply(one.subtract(power));
            }
            logSum = logSum.add(e[i].precision(digits).multiply(ApfloatMath.log(zeta)));
        }
        return logSum;
    }
}
