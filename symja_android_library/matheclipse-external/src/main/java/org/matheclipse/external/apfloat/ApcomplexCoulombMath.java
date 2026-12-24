package org.matheclipse.external.apfloat;

import static org.matheclipse.external.apfloat.ApfloatNumbers.magnitude;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.InfiniteExpansionException;

/**
 * Coulomb wave functions.
 *
 * @see <a href="https://dlmf.nist.gov/33.2">DLMF 33.2</a>
 */

public class ApcomplexCoulombMath
{
    // The largest number of extra digits which a cancelling series is summed with
    private static final long MAX_EXTRA_PRECISION = 2000;

    // Largest size of an argument for the series, whose terms are of the size exp(|rho|)
    private static final double MAX_SERIES_ARGUMENT = 2300.0;

    private ApcomplexCoulombMath()
    {
    }

    /**
     * Regular Coulomb wave function <code>F<sub>L</sub>(&eta;, &rho;)</code>.
     *
     * @param l The order.
     * @param η The parameter.
     * @param ρ The argument.
     *
     * @return <code>F<sub>L</sub>(&eta;, &rho;)</code>
     *
     * @exception ArithmeticException If the terms cancel beyond the largest working precision.
     *
     * @see <a href="https://dlmf.nist.gov/33.2#E3">DLMF 33.2.3</a>
     */

    public static Apcomplex coulombF(Apcomplex l, Apcomplex η, Apcomplex ρ)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return evaluate(l, η, ρ, true);
    }

    /**
     * Irregular Coulomb wave function <code>G<sub>L</sub>(&eta;, &rho;)</code>.
     *
     * @param l The order.
     * @param η The parameter.
     * @param ρ The argument.
     *
     * @return <code>G<sub>L</sub>(&eta;, &rho;)</code>
     *
     * @exception ArithmeticException If the argument is a nonpositive real number, or the terms cancel beyond the largest working precision.
     *
     * @see <a href="https://dlmf.nist.gov/33.2#E7">DLMF 33.2.7</a>
     * @see <a href="https://dlmf.nist.gov/33.2#E11">DLMF 33.2.11</a>
     */

    public static Apcomplex coulombG(Apcomplex l, Apcomplex η, Apcomplex ρ)
        throws ArithmeticException, ApfloatRuntimeException
    {
        if (ρ.imag().signum() == 0 && ρ.real().signum() <= 0)
        {
            // on the branch cut of the logarithm of the argument
            throw new ArithmeticException("Irregular Coulomb wave function of a nonpositive argument");
        }
        return evaluate(l, η, ρ, false);
    }

    private static Apcomplex evaluate(Apcomplex l, Apcomplex η, Apcomplex ρ, boolean regular)
    {
        long precision = Math.min(l.precision(), Math.min(η.precision(), ρ.precision()));
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate Coulomb wave function to infinite precision", "coulomb.infinitePrecision");
        }
        if (isLargeArgument(l, η, ρ, precision))
        {
            try
            {
                return largeArgument(l, η, ρ, precision, regular);
            }
            catch (ArithmeticException ae)
            {
                // The expansion doesn't reach the precision
            }
        }
        if (magnitude(ρ) > MAX_SERIES_ARGUMENT)
        {
            throw new ArithmeticException("Coulomb wave function of a too large argument");
        }
        if (regular)
        {
            return f(l, η, ρ, precision);
        }
        Apcomplex previous = null;
        for (long extraPrecision = ApfloatHelperShim.EXTRA_PRECISION; extraPrecision <= MAX_EXTRA_PRECISION; extraPrecision *= 2)
        {
            ApfloatHelperShim.checkInterrupted();
            Apcomplex result = g(l, η, ρ, precision + extraPrecision);
            if (previous != null && GuardDigitsHelper.agree(previous, result, precision))
            {
                return ApfloatHelperShim.limitPrecision(result, precision);
            }
            previous = result;
        }
        throw new ArithmeticException("Coulomb wave function does not reach the precision");
    }

    // Real parameters and a positive argument, for which the functions are real, and H+ and H- are conjugates
    private static boolean isReal(Apcomplex l, Apcomplex η, Apcomplex ρ)
    {
        return l.imag().signum() == 0 && η.imag().signum() == 0 && ρ.imag().signum() == 0 && ρ.real().signum() > 0;
    }

    /*
     * F = C_L(eta) rho^(L+1) Sum(t(j), j >= 0) with t(0) = 1 and j (j + 2 L + 1) t(j) = 2 eta rho t(j-1) - rho^2 t(j-2), DLMF 33.6.1.
     * The terms are of the size exp(|rho|): the sum is taken with as many digits more as they cancel.
     */
    private static Apcomplex f(Apcomplex l, Apcomplex η, Apcomplex ρ, long precision)
    {
        int radix = ρ.radix();
        long loss = (long) Math.ceil((magnitude(ρ) - Math.abs(ρ.imag().doubleValue())) / Math.log(radix));
        while (loss <= MAX_EXTRA_PRECISION)
        {
            ApfloatHelperShim.checkInterrupted();
            long workingPrecision = precision + loss + ApfloatHelperShim.EXTRA_PRECISION;
            FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
            Apcomplex lw = ApfloatHelperShim.ensurePrecision(l, workingPrecision),
                      ηw = ApfloatHelperShim.ensurePrecision(η, workingPrecision),
                      ρw = ApfloatHelperShim.ensurePrecision(ρ, workingPrecision);
            long[] scales = new long[2];
            Apcomplex series = fSeries(h, lw, ηw, ρw, scales),
                      factor = h.multiply(normalization(h, lw, ηw, scales), power(h, ρw, h.add(lw, new Apint(1, radix)), scales));
            long cancelled = (series.isZero() ? 2 * workingPrecision : scales[0] - series.scale()) + scales[1];
            if (workingPrecision - cancelled >= precision + ApfloatHelperShim.EXTRA_PRECISION / 2)
            {
                return ApfloatHelperShim.limitPrecision(h.multiply(factor, series), precision);
            }
            loss = cancelled;
        }
        throw new ArithmeticException("Coulomb wave function does not reach the precision");
    }

    // The sum of the series, and the scale of its largest term in scales[0]
    private static Apcomplex fSeries(FixedPrecisionApfloatHelper h, Apcomplex l, Apcomplex η, Apcomplex ρ, long[] scales)
    {
        int radix = ρ.radix();
        long workingPrecision = h.precision(),
             largest = 1;
        Apcomplex ηρ2 = h.multiply(new Apint(2, radix), h.multiply(η, ρ)),
                  ρ2 = h.multiply(ρ, ρ),
                  l21 = h.add(h.multiply(new Apint(2, radix), l), new Apint(1, radix)),
                  previous = Apcomplex.ZERO,
                  term = new Apfloat(1, workingPrecision, radix),
                  sum = term;
        double decreasing = 2.0 * (magnitude(ηρ2) + magnitude(ρ2)),
               shift = 2.0 * l.real().doubleValue() + 1.0;
        for (long j = 1; ; j++)
        {
            if ((j & 63) == 0)
            {
                ApfloatHelperShim.checkInterrupted();
            }
            Apint index = new Apint(j, radix);
            Apcomplex next = h.divide(h.subtract(h.multiply(ηρ2, term), h.multiply(ρ2, previous)), h.multiply(index, h.add(l21, index)));
            previous = term;
            term = next;
            sum = h.add(sum, term);
            long scale = Math.max(term.isZero() ? Long.MIN_VALUE : term.scale(), previous.isZero() ? Long.MIN_VALUE : previous.scale());
            largest = Math.max(largest, scale);
            if (j + shift > 0.0 && j * (j + shift) > decreasing && scale < largest - workingPrecision - 2)
            {
                break;
            }
        }
        scales[0] = largest;
        return sum;
    }

    // C_L(eta) = 2^L exp(-pi eta / 2) exp((log gamma(L + 1 + i eta) + log gamma(L + 1 - i eta)) / 2) / gamma(2 L + 2).
    // The square root of the product of the gamma functions is taken through their logarithms: the principal square root changes its sign
    // for a complex L or eta, and the phase sigma of coulombG is taken from the same logarithms, so F and G have the Wronskian 1
    private static Apcomplex normalization(FixedPrecisionApfloatHelper h, Apcomplex l, Apcomplex η, long[] scales)
    {
        Apint one = new Apint(1, l.radix()),
              two = new Apint(2, l.radix());
        Apcomplex l1 = h.add(l, one),
                  exponent = h.subtract(h.multiply(l, h.log(new Apfloat(2, h.precision(), l.radix()))), h.divide(h.multiply(h.pi(l.radix()), η), two));
        if (η.isZero())
        {
            // The square root of a square
            exponent = h.add(exponent, h.logGamma(l1));
        }
        else
        {
            exponent = h.add(exponent, h.divide(logGammaCombination(h, l1, η, true), two));
        }
        scales[1] = Math.max(scales[1], exponent.scale());
        return h.divide(h.exp(exponent), h.gamma(h.multiply(two, l1)));
    }

    // log gamma(L + 1 + i eta) + log gamma(L + 1 - i eta), or their difference
    private static Apcomplex logGammaCombination(FixedPrecisionApfloatHelper h, Apcomplex l1, Apcomplex η, boolean sum)
    {
        Apcomplex iη = new Apcomplex(η.imag().negate(), η.real()),
                  plus = h.logGamma(h.add(l1, iη)),
                  // of a conjugate argument for real parameters
                  minus = (l1.imag().signum() == 0 && η.imag().signum() == 0 ? plus.conj() : h.logGamma(h.subtract(l1, iη)));
        return (sum ? h.add(plus, minus) : h.subtract(plus, minus));
    }

    // z^c, and the digits in front of the decimal point of its exponent, which the exponential function loses, in scales[1]
    private static Apcomplex power(FixedPrecisionApfloatHelper h, Apcomplex z, Apcomplex c, long[] scales)
    {
        Apcomplex exponent = h.multiply(c, h.log(z));
        scales[1] = Math.max(scales[1], exponent.scale());
        return h.exp(exponent);
    }

    // theta = rho - eta log(2 rho) - pi L / 2 + sigma with sigma = (log gamma(L + 1 + i eta) - log gamma(L + 1 - i eta)) / (2 i)
    private static Apcomplex phase(FixedPrecisionApfloatHelper h, Apcomplex l, Apcomplex η, Apcomplex ρ)
    {
        int radix = ρ.radix();
        Apint two = new Apint(2, radix);
        Apcomplex θ = h.subtract(ρ, h.divide(h.multiply(l, h.pi(radix)), two));
        if (!η.isZero())
        {
            Apcomplex difference = logGammaCombination(h, h.add(l, new Apint(1, radix)), η, false),
                      σ = h.divide(new Apcomplex(difference.imag(), difference.real().negate()), two);
            θ = h.add(h.subtract(θ, h.multiply(η, h.log(h.multiply(two, ρ)))), σ);
        }
        return θ;
    }

    // Does the smallest term of the expansion for a large argument, about exp(-2 |rho|), reach the precision, and is its error bound of the size of that term?
    private static boolean isLargeArgument(Apcomplex l, Apcomplex η, Apcomplex ρ, long precision)
    {
        double size = magnitude(ρ),
               l1 = magnitude(l) + 1.0,
               charge = magnitude(η);
        return ρ.real().signum() > 0 && 2.0 * size >= (precision + 10) * Math.log(ρ.radix()) && charge <= size / 2.0 && l1 * l1 + charge * charge <= 4.0 * size;
    }

    // F = (H+ - H-) / (2 i) and G = (H+ + H-) / 2 with H+- = exp(+-i theta) Sum((L+1+-i eta)_k (-L+-i eta)_k / (k! (+-2 i rho)^k), k >= 0),
    // DLMF 33.11.1
    private static Apcomplex largeArgument(Apcomplex l, Apcomplex η, Apcomplex ρ, long precision, boolean regular)
    {
        for (long extraPrecision = ApfloatHelperShim.EXTRA_PRECISION; extraPrecision <= 4 * precision + 4 * ApfloatHelperShim.EXTRA_PRECISION;)
        {
            ApfloatHelperShim.checkInterrupted();
            // The digits in front of the decimal point of the argument are no digits of the phase
            long workingPrecision = precision + extraPrecision + Math.max(0, ρ.scale());
            FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
            Apcomplex lw = ApfloatHelperShim.ensurePrecision(l, workingPrecision),
                      ηw = ApfloatHelperShim.ensurePrecision(η, workingPrecision),
                      ρw = ApfloatHelperShim.ensurePrecision(ρ, workingPrecision),
                      θ = phase(h, lw, ηw, ρw),
                      iθ = new Apcomplex(θ.imag().negate(), θ.real()),
                      plus = h.multiply(h.exp(iθ), largeArgumentSum(h, lw, ηw, ρw, true, precision)),
                      result;
            long scale;
            if (isReal(l, η, ρ))
            {
                result = (regular ? plus.imag() : plus.real());
                scale = plus.scale();
            }
            else
            {
                Apcomplex minus = h.multiply(h.exp(iθ.negate()), largeArgumentSum(h, lw, ηw, ρw, false, precision));
                Apint two = new Apint(2, ρ.radix());
                scale = Math.max(plus.scale(), minus.scale());
                result = h.divide(regular ? h.subtract(plus, minus) : h.add(plus, minus), two);
                if (regular)
                {
                    result = new Apcomplex(result.imag(), result.real().negate());
                }
            }
            long cancelled = (result.isZero() ? workingPrecision : scale - result.scale());
            if (cancelled <= ApfloatHelperShim.EXTRA_PRECISION / 2 || (cancelled <= extraPrecision - ApfloatHelperShim.EXTRA_PRECISION / 2 && isLargeArgument(l, η, ρ, precision + cancelled)))
            {
                return ApfloatHelperShim.limitPrecision(result, precision);
            }
            extraPrecision = cancelled + ApfloatHelperShim.EXTRA_PRECISION;
        }
        throw new ArithmeticException("Coulomb expansion loses the precision to cancellation");
    }

    private static Apcomplex largeArgumentSum(FixedPrecisionApfloatHelper h, Apcomplex l, Apcomplex η, Apcomplex ρ, boolean plus, long precision)
    {
        int radix = ρ.radix();
        Apint one = new Apint(1, radix),
              two = new Apint(2, radix);
        Apcomplex iη = new Apcomplex(η.imag().negate(), η.real()),
                  // -+2 i rho
                  x = h.multiply(two, plus ? new Apcomplex(ρ.imag(), ρ.real().negate()) : new Apcomplex(ρ.imag().negate(), ρ.real())),
                  a = h.add(h.add(l, one), plus ? iη : iη.negate()),
                  b = h.add(l.negate(), plus ? iη : iη.negate()),
                  term = one,
                  sum = one;
        double previous = Double.POSITIVE_INFINITY;
        x = x.negate();
        for (long k = 0; ; k++)
        {
            Apint index = new Apint(k, radix);
            term = h.divide(h.multiply(h.multiply(term, h.add(a, index)), h.add(b, index)), h.multiply(x, new Apint(k + 1, radix)));
            sum = h.add(sum, term);
            if (term.isZero() || term.scale() < -h.precision())
            {
                return sum;
            }
            // The number of digits of the term is all that the comparison needs
            double size = ApfloatNumbers.log10Abs(ApcomplexMath.abs(term));
            if (k > 0 && size > previous)
            {
                if (term.scale() > -precision - 2)
                {
                    throw new ArithmeticException("Coulomb expansion doesn't reach the precision");
                }
                return sum;
            }
            previous = size;
        }
    }

    // With the signs of the lower half plane in brackets, G = H+ - i F (H- + i F). The function H+- = exp(+-i theta) (-+2 i rho)^a U(a, 2 L + 2, -+2 i rho),
    // a = L + 1 +- i eta, has a cut where its argument is negative: that is in the other half plane
    private static Apcomplex g(Apcomplex l, Apcomplex η, Apcomplex ρ, long workingPrecision)
    {
        int radix = ρ.radix();
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        l = ApfloatHelperShim.ensurePrecision(l, workingPrecision);
        η = ApfloatHelperShim.ensurePrecision(η, workingPrecision);
        ρ = ApfloatHelperShim.ensurePrecision(ρ, workingPrecision);
        Apcomplex θ = phase(h, l, η, ρ);
        boolean upper = ρ.imag().signum() >= 0;
        Apcomplex outgoing = hankel(h, l, η, ρ, θ, upper);
        if (isReal(l, η, ρ))
        {
            // H+ = G + i F
            return outgoing.real();
        }
        Apcomplex l2 = h.multiply(new Apint(2, radix), h.add(l, new Apint(1, radix)));
        if (ApfloatNumbers.isNonPositiveInteger(l2))
        {
            // F has a factor 0 times infinity
            if (ρ.real().signum() < 0)
            {
                throw new ArithmeticException("Irregular Coulomb wave function of a negative order");
            }
            return h.divide(h.add(outgoing, hankel(h, l, η, ρ, θ, !upper)), new Apint(2, radix));
        }
        Apcomplex f = f(l, η, ρ, workingPrecision),
                  iF = new Apcomplex(f.imag().negate(), f.real());
        return (upper ? h.subtract(outgoing, iF) : h.add(outgoing, iF));
    }

    // H+ or H-
    private static Apcomplex hankel(FixedPrecisionApfloatHelper h, Apcomplex l, Apcomplex η, Apcomplex ρ, Apcomplex θ, boolean plus)
    {
        int radix = ρ.radix();
        Apint two = new Apint(2, radix);
        Apcomplex l1 = h.add(l, new Apint(1, radix)),
                  iη = new Apcomplex(η.imag().negate(), η.real()),
                  iθ = new Apcomplex(θ.imag().negate(), θ.real()),
                  a = (plus ? h.add(l1, iη) : h.subtract(l1, iη)),
                  x = h.multiply(two, plus ? new Apcomplex(ρ.imag(), ρ.real().negate()) : new Apcomplex(ρ.imag().negate(), ρ.real()));
        return h.multiply(h.exp(h.add(plus ? iθ : iθ.negate(), h.multiply(a, h.log(x)))), HypergeometricUWorkaround.hypergeometricU(h, a, h.multiply(two, l1), x));
    }
}
