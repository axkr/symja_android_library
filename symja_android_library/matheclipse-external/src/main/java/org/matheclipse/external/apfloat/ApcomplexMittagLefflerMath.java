package org.matheclipse.external.apfloat;

import static org.matheclipse.external.apfloat.ApfloatNumbers.isNonPositiveInteger;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;
import org.apfloat.InfiniteExpansionException;
import org.apfloat.LossOfPrecisionException;
import org.apfloat.OverflowException;

/**
 * The Mittag-Leffler function for {@link Apcomplex} arguments.<p>
 *
 * The method is written as it would appear in <code>org.apfloat.ApcomplexMath</code>:
 * static, and the precision of the result is the smallest precision of the arguments.
 *
 * @see <a href="https://dlmf.nist.gov/10.46#E3">DLMF 10.46.3</a>
 */

public class ApcomplexMittagLefflerMath
{
    private ApcomplexMittagLefflerMath()
    {
    }

    // The largest number of extra digits which the cancelling series is summed with
    private static final long MAX_EXTRA_PRECISION = 2000;

    // The sum is repeated with twice the extra digits at most this many times
    private static final int MAX_ATTEMPTS = 4;

    // The largest number of terms of the series
    private static final long MAX_TERMS = 200000;

    // The largest number of terms which is about |z|^(1/alpha)/alpha before the series is declined
    private static final double MAX_PEAK_TERMS = 20000.0;

    // The largest denominator q of a rational first parameter p/q whose Gamma values are found by recurrence
    private static final int MAX_DENOMINATOR = 64;

    // The largest numerator p of such a parameter: each recurrence step multiplies p factors
    private static final long MAX_NUMERATOR = 64;

    /**
     * Generalized Mittag-Leffler function.<p>
     *
     * <i>E<sub>&alpha;,&beta;</sub>(z)</i> = &sum;<sub>k</sub> <i>z<sup>k</sup></i> / &Gamma;(&alpha; <i>k</i> + &beta;).<p>
     *
     * The power series is summed, with as many extra digits as its largest term has more than its
     * sum may have.
     *
     * @implNote
     * This implementation is <i>slow</i>, meaning that it isn't a <i>fast algorithm</i>.
     * The number of terms and of extra digits grows like |<i>z</i>|<sup>1/Re(&alpha;)</sup>.
     *
     * @param α The first parameter. Its real part must be positive.
     * @param β The second parameter.
     * @param z The argument.
     *
     * @return <i>E<sub>&alpha;,&beta;</sub>(z)</i>
     *
     * @throws InfiniteExpansionException If all arguments have infinite precision.
     * @throws LossOfPrecisionException If the sums at increasing working precisions don't agree.
     * @throws ArithmeticException If the real part of &alpha; isn't positive, or the series cancels beyond the largest working precision.
     */

    public static Apcomplex mittagLefflerE(Apcomplex α, Apcomplex β, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = Math.min(α.precision(), Math.min(β.precision(), z.precision()));
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate Mittag-Leffler function to infinite precision", "mittagLeffler.infinitePrecision");
        }
        double alpha = α.real().doubleValue();
        if (!(alpha > 0.0))
        {
            throw new ArithmeticException("Mittag-Leffler function with a nonpositive first parameter");
        }
        int radix = z.radix();
        // The largest term is about exp(|z|^(1/alpha)); its digits above the sum are lost in the cancellation
        double peak = Math.pow(ApcomplexMath.abs(z).doubleValue(), 1.0 / alpha);
        // With a positive real z and real α, β > 0 every term is positive: nothing cancels
        boolean positiveTerms = z.imag().signum() == 0 && z.real().signum() > 0
                                && α.imag().signum() == 0 && β.imag().signum() == 0 && β.real().signum() > 0;
        if (positiveTerms && Double.isInfinite(peak))
        {
            // exp(z^(1/α)) for z > 1 and a tiny α is beyond every exponent
            throw new OverflowException("Overflow");
        }
        if (positiveTerms && asymptoticGap(alpha, β.real().doubleValue(), ApcomplexMath.abs(z).doubleValue(), peak) > (precision + 20.0) * Math.log(radix))
        {
            // the exponential exceeds the rest by more digits than the precision has
            if (!(peak / Math.log(radix) < 9.0e18))
            {
                // exp(z^(1/α)) has more digits before the point than the exponent of an apfloat holds
                throw new OverflowException("Overflow");
            }
            long workingPrecision = ApfloatHelperShim.extendPrecision(precision, ApfloatHelperShim.EXTRA_PRECISION + 20);
            Apcomplex a = ApfloatHelperShim.ensurePrecision(α, workingPrecision),
                      b = ApfloatHelperShim.ensurePrecision(β, workingPrecision),
                      x = ApfloatHelperShim.ensurePrecision(z, workingPrecision);
            Apcomplex one = new Apfloat(1, workingPrecision, radix);
            Apcomplex result = ApcomplexMath.pow(x, one.subtract(b).divide(a))
                               .multiply(ApcomplexMath.exp(ApcomplexMath.pow(x, one.divide(a))))
                               .divide(a);
            return ApfloatHelperShim.limitPrecision(result, precision);
        }
        if (peak / alpha > MAX_PEAK_TERMS)
        {
            throw new ArithmeticException("The series of the Mittag-Leffler function needs too many terms");
        }
        double lostDigits = positiveTerms ? 0.0 : peak / Math.log(radix);
        long[] fraction = rationalParameter(α, precision);
        if (lostDigits > MAX_EXTRA_PRECISION)
        {
            throw new ArithmeticException("The series of the Mittag-Leffler function cancels beyond the largest working precision");
        }
        long extraPrecision = ApfloatHelperShim.EXTRA_PRECISION + (long) Math.ceil(lostDigits);
        Apcomplex previous = null;
        for (int attempt = 0; attempt <= MAX_ATTEMPTS; attempt++)
        {
            long workingPrecision = ApfloatHelperShim.extendPrecision(precision, extraPrecision);
            Apcomplex result = series(ApfloatHelperShim.ensurePrecision(α, workingPrecision),
                                      ApfloatHelperShim.ensurePrecision(β, workingPrecision),
                                      ApfloatHelperShim.ensurePrecision(z, workingPrecision),
                                      workingPrecision, peak, fraction);
            if (previous != null && GuardDigitsHelper.agree(previous, result, precision))
            {
                return ApfloatHelperShim.limitPrecision(result, precision);
            }
            previous = result;
            extraPrecision *= 2;
        }
        throw new LossOfPrecisionException("Complete loss of accurate digits");
    }

    // The sum of z^k / Gamma(alpha k + beta) at the working precision
    private static Apcomplex series(Apcomplex α, Apcomplex β, Apcomplex z, long workingPrecision, double peak, long[] fraction)
    {
        int radix = z.radix();
        // For α = p/q the Gamma value of the term k follows from the term k-q:
        // Γ(α k + β) = Γ(α (k-q) + β) (α (k-q) + β) (α (k-q) + β + 1) ... (α (k-q) + β + p - 1)
        Apcomplex[] gammas = null;
        if (fraction != null)
        {
            α = new Apfloat(fraction[0], workingPrecision, radix).divide(new Apfloat(fraction[1], workingPrecision, radix));
            gammas = new Apcomplex[(int) fraction[1]];
        }
        Apcomplex sum = ApfloatHelperShim.ZEROS[radix],
                  power = ApfloatHelperShim.ONES[radix];
        long maxScale = Long.MIN_VALUE;
        int smallTerms = 0;
        for (long k = 0; k < MAX_TERMS; k++)
        {
            ApfloatHelperShim.checkInterrupted();
            Apcomplex argument = α.multiply(new Apint(k, radix)).add(β);
            if (isNonPositiveInteger(argument))
            {
                if (gammas != null)
                {
                    // the recurrence starts again after a pole
                    gammas[(int) (k % gammas.length)] = null;
                }
            }
            else
            {
                // 1/Gamma is zero at the poles of Gamma
                Apcomplex gamma;
                int residue = gammas == null ? 0 : (int) (k % gammas.length);
                if (gammas != null && gammas[residue] != null)
                {
                    gamma = gammas[residue];
                    Apcomplex factor = argument.subtract(new Apint(fraction[0], radix));
                    for (long j = 0; j < fraction[0]; j++)
                    {
                        gamma = gamma.multiply(factor);
                        factor = factor.add(ApfloatHelperShim.ONES[radix]);
                    }
                }
                else
                {
                    gamma = gamma(argument, workingPrecision);
                }
                if (gammas != null)
                {
                    gammas[residue] = gamma;
                }
                Apcomplex term = power.divide(gamma);
                if (term.real().signum() != 0 || term.imag().signum() != 0)
                {
                    maxScale = Math.max(maxScale, term.scale());
                    sum = sum.add(term);
                    if (k > peak && term.scale() < maxScale - workingPrecision)
                    {
                        if (++smallTerms >= 3)
                        {
                            return sum;
                        }
                    }
                    else
                    {
                        smallTerms = 0;
                    }
                }
            }
            if (power.real().signum() == 0 && power.imag().signum() == 0)
            {
                return sum;
            }
            power = power.multiply(z);
        }
        throw new ArithmeticException("The series of the Mittag-Leffler function doesn't converge within the largest number of terms");
    }

    // Gamma(z) from the series of Stirling for z + m, divided by z (z + 1) ... (z + m - 1)
    private static Apcomplex gamma(Apcomplex z, long precision)
    {
        int radix = z.radix();
        double x = z.real().doubleValue(),
               y = z.imag().doubleValue(),
               radius = ApcomplexZetaMath.STIRLING_RADIUS * precision * Math.log(radix) + 5.0,
               steps = Math.max(x < 1.0 ? Math.ceil(1.0 - x) : 0.0,
                                Math.abs(y) >= radius ? 0.0 : Math.ceil(Math.sqrt(radius * radius - y * y) - x));
        if (!(steps <= 10000.0) || !(Math.abs(x) + Math.abs(y) <= 1.0e9))
        {
            return ApcomplexMath.gamma(z);
        }
        Apcomplex product = ApfloatHelperShim.ONES[radix];
        for (long k = 0; k < (long) steps; k++)
        {
            product = product.multiply(z);
            z = z.add(ApfloatHelperShim.ONES[radix]);
        }
        Apfloat twoPi = ApfloatMath.pi(precision, radix).multiply(new Apint(2, radix));
        return ApfloatFastExpLog.exp(ApcomplexZetaMath.stirlingSeries(z, precision), precision).multiply(ApfloatMath.sqrt(twoPi)).divide(product);
    }

    // The natural logarithm of the ratio of the exponential z^((1-β)/α) exp(z^(1/α)) / α of z > 0 to the rest of
    // E(α, β, z), or a negative number if the rest isn't small. For every α the rest contains the algebraic terms
    // -Σ z^(-k)/Γ(β-α k); while β < z^(1/α) they decrease from the first one, and |1/Γ(β-α)| <= Γ(α+2)/π.
    // For α >= 2 the other exponentials, the largest one about exp(z^(1/α) cos(2π/α)), are part of the rest too.
    private static double asymptoticGap(double alpha, double beta, double absZ, double peak)
    {
        if (!(beta < peak))
        {
            return -1.0;
        }
        double logZ = Math.log(absZ),
               logExponential = peak + (1.0 - beta) / alpha * logZ - Math.log(alpha),
               logRest = -logZ + Math.max(0.2, ApfloatRiemannSiegelMath.logGamma(alpha + 2.0) - Math.log(Math.PI)),
               gap = logExponential - logRest;
        if (alpha >= 2.0)
        {
            gap = Math.min(gap, peak * (1.0 - Math.cos(2.0 * Math.PI / alpha)));
        }
        return Double.isNaN(gap) ? -1.0 : gap;
    }

    // {p, q} if the real α is p/q within the last digit of its precision for a small q, otherwise null
    private static long[] rationalParameter(Apcomplex α, long precision)
    {
        if (α.imag().signum() != 0)
        {
            return null;
        }
        int radix = α.radix();
        for (int q = 1; q <= MAX_DENOMINATOR; q++)
        {
            Apfloat multiple = α.real().multiply(new Apint(q, radix));
            Apfloat rounded = multiple.floor();
            if (multiple.subtract(rounded).compareTo(rounded.add(ApfloatHelperShim.ONES[radix].real()).subtract(multiple)) > 0)
            {
                rounded = multiple.ceil();
            }
            if (rounded.signum() > 0 && rounded.compareTo(new Apint(MAX_NUMERATOR, radix)) <= 0
                && isWithinLastDigit(multiple.subtract(rounded), multiple, precision))
            {
                return new long[] { rounded.longValue(), q };
            }
        }
        return null;
    }

    // Whether the difference is at most one unit of the last digit of x: a machine 0.2 is 1/5, but 0.2000000000000001 is not
    private static boolean isWithinLastDigit(Apfloat difference, Apfloat x, long precision)
    {
        return difference.signum() == 0 ||
               ApfloatMath.abs(difference).compareTo(ApfloatMath.scale(x, -Math.max(1, precision - 1))) <= 0;
    }
}
