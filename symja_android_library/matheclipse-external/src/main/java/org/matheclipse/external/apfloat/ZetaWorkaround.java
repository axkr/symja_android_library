package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.LossOfPrecisionException;

/**
 * Riemann zeta function and its derivatives from the alternating series, and for a larger
 * imaginary part from the Euler-Maclaurin summation.<p>
 *
 * <code>org.apfloat.ZetaHelper.alternatingSum()</code> estimates the number of terms from
 * |1 - 2<sup>1 - <i>s</i></sup>|, which it computes with <i>s</i> rounded to the precision of a
 * <code>double</code>. For |<i>s</i> - 1| below that precision the estimate is zero, its
 * logarithm is infinite, and the method fails with an <code>OverflowException</code>, e.g. for
 * <code>new Apfloat("1.00000000000000001", 40)</code>. Next to the other zeros of the
 * denominator, 1 + 2&pi;<i>ik</i> / log(2), its result has lost digits.<p>
 *
 * The alternating sum of this class takes the digits which the denominator loses into account.
 * The sums have an exponential for the prime numbers among their terms only, where the method
 * of apfloat has a logarithm and an exponential for every term, and are about 50 times as fast.
 */

public class ZetaWorkaround
{
    private ZetaWorkaround()
    {
    }

    // Above this imaginary part the Euler-Maclaurin summation has fewer terms than the alternating series
    private static final double MAX_ALTERNATING_IMAGINARY_PART = 50.0;

    // Above this imaginary part the terms of the summation, about a third of it, take too much memory
    private static final double MAX_IMAGINARY_PART = 1.0e7;

    /**
     * Riemann zeta function. The same as <code>ApcomplexMath.zeta(s)</code>, except that
     * it also works for an argument which is very close to 1.
     *
     * @param s The argument.
     *
     * @return <i>&zeta;(s)</i>
     *
     * @throws ArithmeticException If <code>s</code> is <code>1</code>.
     */

    public static Apcomplex zeta(Apcomplex s)
        throws ArithmeticException, ApfloatRuntimeException
    {
        double real = s.real().doubleValue();
        if (s.precision() == Apfloat.INFINITE || s.isInteger() && s.real().signum() <= 0 || Math.abs(s.imag().doubleValue()) > MAX_IMAGINARY_PART)
        {
            return ApcomplexMath.zeta(s);
        }
        if (real >= -1.0)
        {
            return rightZeta(s);
        }
        // zeta(s) = 2^s pi^(s - 1) sin(pi s / 2) gamma(1 - s) zeta(1 - s): DLMF 25.4
        int radix = s.radix();
        long precision = s.precision(),
             workingPrecision = ApfloatHelperShim.extendPrecision(precision, 5 + Math.max(0, s.scale()));
        s = ApfloatHelperShim.ensurePrecision(s, workingPrecision);
        Apint one = ApfloatHelperShim.ONES[radix],
              two = new Apint(2, radix);
        Apfloat pi = ApfloatMath.pi(workingPrecision, radix);
        Apcomplex w = one.subtract(s),
                  chi = ApcomplexMath.pow(two, s).multiply(ApcomplexMath.pow(pi, w.negate())).multiply(ApcomplexMath.sin(pi.multiply(s).divide(two))).multiply(ApcomplexMath.gamma(w));
        return ApfloatHelperShim.limitPrecision(chi.multiply(rightZeta(w)), precision);
    }

    // zeta(s) for a real part which is not below -1
    private static Apcomplex rightZeta(Apcomplex s)
    {
        if (s.imag().signum() < 0)
        {
            return rightZeta(s.conj()).conj();
        }
        double t = s.imag().doubleValue();
        if (t <= MAX_ALTERNATING_IMAGINARY_PART)
        {
            return alternatingDerivatives(s, 0)[0];
        }
        long precision = s.precision(),
             workingPrecision = ApfloatHelperShim.extendPrecision(precision, 5 + Math.max(0, s.scale()));
        s = ApfloatHelperShim.ensurePrecision(s, workingPrecision);
        // |s| / (2 pi N) is about 1 / 2: every Bernoulli term is less than about a quarter of the one before
        double terms = (t + Math.abs(s.real().doubleValue())) / Math.PI + 0.3 * workingPrecision + 10.0;
        while (true)
        {
            if (terms > Integer.MAX_VALUE - 10)
            {
                throw new ArithmeticException("The sum of zeta has too many terms");
            }
            Apcomplex result = eulerMaclaurin(s, (int) terms, workingPrecision);
            if (result != null)
            {
                return ApfloatHelperShim.limitPrecision(result, precision);
            }
            terms *= 1.5;
        }
    }

    // zeta(s) by Euler-Maclaurin summation with N terms, or null if the terms of the tail grow before they are small enough
    private static Apcomplex eulerMaclaurin(Apcomplex s, int n, long precision)
    {
        int radix = s.radix();
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(precision);
        Apcomplex sum = Apcomplex.ZERO;
        Apcomplex[] power = ApcomplexZetaMath.powers(n, s, precision);
        for (int k = 1; k < n; k++)
        {
            sum = h.add(sum, power[k]);
        }
        Apint one = ApfloatHelperShim.ONES[radix],
              two = new Apint(2, radix),
              bigN = new Apint(n, radix);
        // N^(1-s) / (s-1) + N^(-s) / 2
        sum = h.add(sum, h.divide(h.multiply(power[n], bigN), h.subtract(s, one)));
        sum = h.add(sum, h.divide(power[n], two));
        // The Bernoulli tail: B(2j) / (2j)! s (s+1) ... (s+2j-2) N^(-s-2j+1)
        Apcomplex factor = h.divide(h.multiply(s, power[n]), bigN);
        Apfloat[] b = ApcomplexZetaMath.bernoulliOverFactorial((int) precision + 10, precision, radix);
        long previous = Long.MAX_VALUE;
        for (int j = 1; j < b.length; j++)
        {
            ApfloatHelperShim.checkInterrupted();
            Apcomplex term = h.multiply(factor, b[j]);
            sum = h.add(sum, term);
            if (term.scale() < -precision)
            {
                return sum;
            }
            if (term.scale() > previous)
            {
                return null;
            }
            previous = term.scale();
            factor = h.divide(h.multiply(h.multiply(factor, h.add(s, new Apint(2 * j - 1, radix))), h.add(s, new Apint(2 * j, radix))),
                              h.multiply(bigN, bigN));
        }
        return null;
    }

    /**
     * The derivatives of zeta of the orders 0 to <code>order</code> from the alternating series of
     * the eta function: the terms of the derivative of order j carry (-log k)^j, and with
     * zeta = eta / g, g = 1 - 2^(1 - s), the derivatives follow from Leibniz' rule for eta = zeta g,
     * one order after the other.<p>
     *
     * The series has a value for every s, but the more negative the real part is, the more digits
     * and terms it takes.
     */
    static Apcomplex[] alternatingDerivatives(Apcomplex s, int order)
    {
        if (s.imag().signum() < 0)
        {
            Apcomplex[] result = alternatingDerivatives(s.conj(), order);
            for (int j = 0; j <= order; j++)
            {
                result[j] = result[j].conj();
            }
            return result;
        }
        int radix = s.radix();
        long precision = s.precision();
        Apint one = ApfloatHelperShim.ONES[radix],
              two = new Apint(2, radix);
        double logRadix = Math.log(radix),
               t = s.imag().doubleValue(),
               left = Math.max(0.0, -s.real().doubleValue()),
               // The error of the derivatives is the one of the function on a circle of radius 1 around s, times the factorial
               radius = (order > 0 ? 1.0 : 0.0),
               leftOnCircle = Math.max(0.0, radius - s.real().doubleValue());
        // The bound of the error relative to (3 + sqrt(8))^-n: 1 / |gamma(s)|, and 4^-s left of 0
        double bound = (t + radius) * Math.PI / 2.0 + Math.log(1.0 + 2.0 * (t + radius)) + leftOnCircle * Math.log(4.0) + 5.0;
        if (leftOnCircle > 0.0)
        {
            bound += (leftOnCircle + 0.5) * Math.log(1.0 + leftOnCircle + t + radius);
        }
        for (int j = 2; j <= order; j++)
        {
            bound += Math.log(j);
        }
        // A division by g for every order
        long extraPrecision = 5 + (order + 1) * lostDigits(s);
        // The terms with the logarithms to the power of the order, and with a positive power of k left of 0
        double estimate = ApcomplexZetaMath.borweinTerms((precision + extraPrecision) * logRadix + bound) + 10.0;
        for (int i = 0; i < 3; i++)
        {
            estimate = ApcomplexZetaMath.borweinTerms((precision + extraPrecision) * logRadix + largestTerm(estimate, left, order) + bound) + 10.0;
        }
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision, extraPrecision + (long) Math.ceil(largestTerm(estimate, left, order) / logRadix));
        if (estimate + left > Integer.MAX_VALUE - 10)
        {
            throw new ArithmeticException("The alternating series of zeta has too many terms");
        }
        int n = (int) Math.ceil(Math.max(estimate, left + 2.0));
        s = ApfloatHelperShim.ensurePrecision(s, workingPrecision);
        Apfloat[] d = ApcomplexZetaMath.borweinCoefficients(n, workingPrecision, radix);
        Apcomplex[] term = ApcomplexZetaMath.powers(n, s, workingPrecision),
                    eta = new Apcomplex[order + 1];
        eta[0] = ApcomplexZetaMath.borweinSum(d, term);
        // The digits of 1 - s in front of the decimal point are no digits of 2^(1 - s)
        long logPrecision = workingPrecision + Math.max(0, s.scale());
        ApcomplexZetaMath.Primes primes = ApcomplexZetaMath.primes(order > 0 ? n : 2, logPrecision, radix);
        for (int j = 1; j <= order; j++)
        {
            for (int k = 1; k <= n; k++)
            {
                term[k] = term[k].multiply(primes.log(k).negate().precision(workingPrecision));
            }
            eta[j] = ApcomplexZetaMath.borweinSum(d, term);
        }
        // g = 1 - 2^(1 - s), g^(i) = -(-log 2)^i 2^(1 - s) for i >= 1
        Apfloat minusLog2 = primes.log(2).negate();
        Apcomplex derivativeOfPower = ApfloatFastExpLog.exp(s.precision(logPrecision).subtract(one).multiply(minusLog2), workingPrecision);
        Apcomplex[] g = new Apcomplex[order + 1];
        g[0] = one.subtract(derivativeOfPower);
        for (int i = 1; i <= order; i++)
        {
            derivativeOfPower = derivativeOfPower.multiply(minusLog2);
            g[i] = derivativeOfPower.negate();
        }
        Apcomplex[] zeta = new Apcomplex[order + 1];
        for (int m = 0; m <= order; m++)
        {
            Apcomplex sum = eta[m];
            // C(m, j) as an exact integer: the integer division is exact
            Apint binomial = one;
            for (int j = 0; j < m; j++)
            {
                sum = sum.subtract(binomial.multiply(zeta[j]).multiply(g[m - j]));
                binomial = binomial.multiply(new Apint(m - j, radix)).divide(new Apint(j + 1, radix));
            }
            zeta[m] = sum.divide(g[0]);
        }
        if (s.imag().signum() == 0 && s.real().compareTo(one) > 0 && zeta[0].real().compareTo(one) < 0)
        {
            // For a large s the rounding errors make it just less than 1
            zeta[0] = new Apfloat(1, workingPrecision, radix);
        }
        for (int m = 0; m <= order; m++)
        {
            zeta[m] = ApfloatHelperShim.limitPrecision(zeta[m], precision);
        }
        return zeta;
    }

    // The logarithm of a bound of log(k)^order k^left for k <= n
    private static double largestTerm(double n, double left, int order)
    {
        return left * Math.log(n) + order * Math.log(1.0 + Math.log(n));
    }

    // The number of digits which 1 - 2^(1 - s) loses next to one of its zeros 1 + 2 pi i k / log(2)
    private static long lostDigits(Apcomplex s)
    {
        int radix = s.radix();
        Apint one = ApfloatHelperShim.ONES[radix],
              two = new Apint(2, radix);
        Apcomplex difference = s.subtract(one);
        if (difference.isZero())
        {
            throw new ArithmeticException("Zeta of one");
        }
        double real = difference.real().doubleValue();
        if (Math.abs(real) > 0.1)
        {
            return 0;
        }
        long precision = s.precision(),
             scale = Math.max(0, s.scale());
        for (long digits = 20; ; digits = Math.min(2 * digits, precision + 10))
        {
            Apfloat log2 = ApfloatMath.log(new Apfloat(2, digits + scale, radix));
            Apcomplex g = one.subtract(ApfloatFastExpLog.exp(ApfloatHelperShim.ensurePrecision(difference, digits + scale).multiply(log2).negate(), digits));
            if (!g.isZero() && g.scale() > 5 - digits)
            {
                return Math.max(0, 1 - g.scale());
            }
            if (digits >= precision + 10)
            {
                throw new LossOfPrecisionException("Complete loss of accurate digits");
            }
        }
    }
}
