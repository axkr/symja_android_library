package org.matheclipse.external.apfloat;

import static org.matheclipse.external.apfloat.ApfloatNumbers.isInteger;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.InfiniteExpansionException;

/**
 * Asymptotic expansions of special functions for {@link Apcomplex} arguments, for the
 * arguments where the series which define the functions are impractically slow.<p>
 *
 * Each method sums an asymptotic series to its smallest term, and throws an
 * <code>ArithmeticException</code> if that doesn't reach the precision of the arguments.
 * The caller is expected to use the convergent series of the function then, for example the
 * method of the same name in <code>org.apfloat.ApcomplexMath</code>.<p>
 *
 * The precision of the result is the smallest precision of the arguments.
 */

public class ApcomplexAsymptoticMath
{
    private ApcomplexAsymptoticMath()
    {
    }

    // The asymptotic series are summed to their smallest term, but at most to this many terms
    private static final int MAX_TERMS = 200;

    // The digits which are added next to a zero of a Bessel function are at most this many times the ones asked for
    private static final long MAX_BESSEL_CANCELLATION = 4;

    /**
     * Bessel functions <i>J</i><sub>&nu;</sub>(<i>z</i>) and <i>Y</i><sub>&nu;</sub>(<i>z</i>) for a large argument,
     * by Hankel's expansion
     * <i>J</i> = &radic;(2 / (&pi; <i>z</i>)) (<i>P</i> cos &chi; - <i>Q</i> sin &chi;),
     * <i>Y</i> = &radic;(2 / (&pi; <i>z</i>)) (<i>P</i> sin &chi; + <i>Q</i> cos &chi;)
     * with &chi; = <i>z</i> - (&nu; / 2 + 1/4) &pi;.<p>
     *
     * The digits of the argument in front of its decimal point are no digits of the phase: the
     * argument is taken with as many more, where the series of the library needs twice as many
     * and <i>Y</i> of 10<sup>300</sup> takes a minute.
     *
     * @param ν The order.
     * @param z The argument, with a positive real part.
     *
     * @return <i>J</i><sub>&nu;</sub>(<i>z</i>) and <i>Y</i><sub>&nu;</sub>(<i>z</i>)
     *
     * @throws ArithmeticException If the expansion doesn't reach the precision for these arguments.
     *
     * @see <a href="https://dlmf.nist.gov/10.17">DLMF 10.17</a>
     */

    public static Apcomplex[] besselJY(Apcomplex ν, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return besselJY(ν, z, finitePrecision(ν, z));
    }

    // The two functions to a precision which can be lower than the one of the arguments
    static Apcomplex[] besselJY(Apcomplex ν, Apcomplex z, long precision)
    {
        if (z.real().signum() <= 0)
        {
            throw new ArithmeticException("Bessel expansion needs a positive real part of the argument");
        }
        requireLargeArgument(ν, z, "Bessel");
        // Next to a zero of one of the functions the two terms of its sum cancel: then once more, with the digits which they cancel
        for (long extraPrecision = ApfloatHelperShim.EXTRA_PRECISION; extraPrecision <= MAX_BESSEL_CANCELLATION * (precision + ApfloatHelperShim.EXTRA_PRECISION);)
        {
            long[] loss = new long[1];
            Apcomplex[] result = besselJY(ν, z, precision, precision + extraPrecision + Math.max(0, z.scale()), loss);
            if (loss[0] <= extraPrecision - ApfloatHelperShim.EXTRA_PRECISION / 2)
            {
                return result;
            }
            extraPrecision = loss[0] + ApfloatHelperShim.EXTRA_PRECISION;
        }
        throw new ArithmeticException("Bessel expansion loses the precision to cancellation");
    }

    private static Apcomplex[] besselJY(Apcomplex ν, Apcomplex z, long precision, long workingPrecision, long[] loss)
    {
        int radix = z.radix();
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        Apint one = ApfloatHelperShim.ONES[radix],
              two = new Apint(2, radix),
              four = new Apint(4, radix),
              eight = new Apint(8, radix);
        Apcomplex μ = h.multiply(h.multiply(ν, ν), four),
                  p = one,
                  q = ApfloatHelperShim.ZEROS[radix],
                  term = one;
        Apfloat previous = null,
                error = null;
        for (int k = 1; ; k++)
        {
            term = nextBesselTerm(h, term, μ, z, eight, k);
            Apfloat size = ApcomplexMath.abs(term);
            if (size.signum() == 0)
            {
                // The series terminates at a half-integer order
                error = size;
                break;
            }
            if ((previous != null && size.compareTo(previous) > 0) || k > 4 * workingPrecision)
            {
                // An asymptotic series says nothing past its smallest term
                error = previous;
                break;
            }
            // P has the terms with an even k, Q those with an odd one; the sign changes every two terms
            Apcomplex signed = ((k >> 1 & 1) == 0 ? term : term.negate());
            if ((k & 1) == 0)
            {
                p = h.add(p, signed);
            }
            else
            {
                q = h.add(q, signed);
            }
            previous = size;
            if (size.scale() < -workingPrecision)
            {
                error = size;
                break;
            }
        }
        requireBesselPrecision(error, precision, 0);
        Apfloat π = h.pi(radix),
                quarter = h.divide(one, four);
        Apcomplex χ = h.subtract(z, h.multiply(h.add(h.divide(ν, two), quarter), π)),
                  cos = h.cos(χ),
                  sin = h.sin(χ),
                  j = h.subtract(h.multiply(p, cos), h.multiply(q, sin)),
                  y = h.add(h.multiply(p, sin), h.multiply(q, cos)),
                  factor = h.sqrt(h.divide(two, h.multiply(π, z)));
        long scale = Math.max(cos.scale(), sin.scale());
        loss[0] = (j.isZero() || y.isZero() ? workingPrecision : scale - Math.min(j.scale(), y.scale()));
        requireBesselPrecision(error, precision, loss[0]);
        return new Apcomplex[] { ApfloatHelperShim.limitPrecision(h.multiply(factor, j), precision),
                                 ApfloatHelperShim.limitPrecision(h.multiply(factor, y), precision) };
    }

    private static void requireBesselPrecision(Apfloat error, long precision, long loss)
    {
        if (error.signum() != 0 && error.scale() > -precision - loss - 2)
        {
            throw new ArithmeticException("Bessel expansion doesn't reach the precision");
        }
    }

    /*
     * K(nu, z) = Sqrt(Pi/(2 z)) e^(-z) Sum((mu - 1^2) (mu - 3^2) ... (mu - (2k-1)^2) / (k! (8 z)^k), k >= 0) with
     * mu = 4 nu^2, DLMF 10.40.2, for a large argument with a positive real part.
     */
    static Apcomplex besselK(Apcomplex ν, Apcomplex z, long precision)
    {
        requireLargeArgument(ν, z, "Bessel");
        int radix = z.radix();
        FixedPrecisionApfloatHelper h = helper(precision);
        Apint one = ApfloatHelperShim.ONES[radix],
              eight = new Apint(8, radix);
        Apcomplex μ = h.multiply(h.multiply(ν, ν), new Apint(4, radix)),
                  sum = one,
                  term = one;
        Apfloat previous = null;
        for (int k = 1; ; k++)
        {
            term = nextBesselTerm(h, term, μ, z, eight, k);
            Apfloat size = ApcomplexMath.abs(term);
            if (previous != null && size.compareTo(previous) > 0)
            {
                throw new ArithmeticException("Bessel expansion doesn't reach the precision");
            }
            sum = h.add(sum, term);
            previous = size;
            if (size.signum() == 0 || size.scale() < -h.precision())
            {
                break;
            }
        }
        if (sum.isZero() || sum.scale() < -ApfloatHelperShim.EXTRA_PRECISION / 2)
        {
            throw new ArithmeticException("Bessel expansion loses the precision to cancellation");
        }
        Apcomplex factor = h.multiply(h.sqrt(h.divide(h.pi(radix), h.multiply(z, new Apint(2, radix)))), h.exp(z.negate()));
        return ApfloatHelperShim.limitPrecision(h.multiply(factor, sum), precision);
    }

    // The term k of Hankel's expansions from the one before it
    private static Apcomplex nextBesselTerm(FixedPrecisionApfloatHelper h, Apcomplex term, Apcomplex μ, Apcomplex z, Apint eight, int k)
    {
        Apint odd = new Apint(2L * k - 1, z.radix());
        return h.divide(h.multiply(term, h.subtract(μ, odd.multiply(odd))), h.multiply(z, eight.multiply(new Apint(k, z.radix()))));
    }

    /**
     * Struve function <b>H</b><sub>&nu;</sub>(<i>z</i>) for a large argument, by
     * <b>H</b><sub>&nu;</sub>(<i>z</i>) = <i>Y</i><sub>&nu;</sub>(<i>z</i>) + 1/&pi; &sum; &Gamma;(<i>k</i> + 1/2) / &Gamma;(&nu; + 1/2 - <i>k</i>) (<i>z</i>/2)<sup>&nu;-2k-1</sup>.
     *
     * @param ν The order.
     * @param z The argument, with a positive real part.
     *
     * @return <b>H</b><sub>&nu;</sub>(<i>z</i>)
     *
     * @throws ArithmeticException If the expansion doesn't reach the precision for these arguments.
     *
     * @see <a href="https://dlmf.nist.gov/11.6#E1">DLMF 11.6.1</a>, the expansion of <b>H</b> - <i>Y</i> which is summed here
     * @see <a href="https://functions.wolfram.com/Bessel-TypeFunctions/StruveH/26/01/02/">The hypergeometric representation</a>, which serves for any argument
     */

    public static Apcomplex struveH(Apcomplex ν, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = finitePrecision(ν, z);
        if (z.real().signum() <= 0)
        {
            throw new ArithmeticException("Struve H expansion needs a positive real part of the argument");
        }
        requireLargeArgument(ν, z, "Struve H");
        FixedPrecisionApfloatHelper h = helper(precision);
        Apfloat[] error = new Apfloat[1];
        Apcomplex correction = struveCorrection(ν, z, false, h, error);
        if (ν.imag().signum() == 0 && z.imag().signum() == 0 && correction.scale() > precision + 3)
        {
            // |Y| < 1 for a real order and a larger real argument, which is below the last digit of the sum
            return accept(correction, error[0], precision, "Struve H");
        }
        // The digits which the size of the argument takes from the phase are added there
        Apcomplex bessel = ApcomplexBesselMath.besselY(ν, z),
                  result = h.add(bessel, correction);
        requireNoCancellation(result, bessel, correction, "Struve H");
        return accept(result, error[0], precision, "Struve H");
    }

    /**
     * Modified Struve function <b>L</b><sub>&nu;</sub>(<i>z</i>) for a large argument, by
     * <b>L</b><sub>&nu;</sub>(<i>z</i>) = <i>I</i><sub>-&nu;</sub>(<i>z</i>) - 1/&pi; &sum; (-1)<sup>k</sup> &Gamma;(<i>k</i> + 1/2) / &Gamma;(&nu; + 1/2 - <i>k</i>) (<i>z</i>/2)<sup>&nu;-2k-1</sup>.<p>
     *
     * The expansion leaves out a multiple of <i>K</i><sub>&nu;</sub>(<i>z</i>), which is of the relative
     * size <i>e</i><sup>-2 Re z</sup>. The real part of the argument has to be large enough for that to
     * be below the precision.
     *
     * @param ν The order.
     * @param z The argument, with a positive real part.
     *
     * @return <b>L</b><sub>&nu;</sub>(<i>z</i>)
     *
     * @throws ArithmeticException If the expansion doesn't reach the precision for these arguments.
     *
     * @see <a href="https://dlmf.nist.gov/11.6#E2">DLMF 11.6.2</a>, the expansion of <b>L</b> - <i>I</i> which is summed here
     * @see <a href="https://functions.wolfram.com/Bessel-TypeFunctions/StruveL/26/01/02/">The hypergeometric representation</a>, which serves for any argument
     */

    public static Apcomplex struveL(Apcomplex ν, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = finitePrecision(ν, z);
        // e^(-2 Re z) < radix^-(precision + 2)
        if (z.real().signum() <= 0 ||
            2.0 * z.real().doubleValue() < (precision + 2) * Math.log(z.radix()))
        {
            throw new ArithmeticException("Struve L expansion needs a larger real part of the argument");
        }
        requireLargeArgument(ν, z, "Struve L");
        FixedPrecisionApfloatHelper h = helper(precision);
        Apfloat[] error = new Apfloat[1];
        Apcomplex correction = struveCorrection(ν, z, true, h, error),
                  bessel = h.besselI(ν.negate(), z),
                  result = h.subtract(bessel, correction);
        requireNoCancellation(result, bessel, correction, "Struve L");
        return accept(result, error[0], precision, "Struve L");
    }

    // 1/pi sum s_k Gamma(k + 1/2) / Gamma(nu + 1/2 - k) (z/2)^(nu-2k-1) with s_k = 1, or (-1)^k when alternating
    private static Apcomplex struveCorrection(Apcomplex ν, Apcomplex z, boolean alternating, FixedPrecisionApfloatHelper h, Apfloat[] error)
    {
        int radix = z.radix();
        Apint one = ApfloatHelperShim.ONES[radix],
              two = new Apint(2, radix);
        Apfloat half = h.divide(one, two);
        Apcomplex νPlusHalf = h.add(ν, half);
        if (isInteger(νPlusHalf) && νPlusHalf.real().signum() <= 0)
        {
            // Gamma(nu + 1/2 - k) has a pole for every k and all the terms vanish
            error[0] = ApfloatHelperShim.ZEROS[radix];
            return ApfloatHelperShim.ZEROS[radix];
        }
        Apcomplex halfZ = h.multiply(z, half),
                  step = h.divide(one, h.multiply(halfZ, halfZ));
        if (alternating)
        {
            step = step.negate();
        }
        // k = 0: Gamma(1/2) / Gamma(nu + 1/2) (z/2)^(nu-1)
        Apcomplex term = h.multiply(h.divide(h.sqrt(h.pi(z.radix())), h.gamma(νPlusHalf)),
                                    h.exp(h.multiply(h.subtract(ν, one), h.log(halfZ)))),
                  sum = ApfloatHelperShim.ZEROS[radix];
        Apfloat previous = null,
                smallest = null;
        for (int k = 0; k < MAX_TERMS; k++)
        {
            Apfloat size = ApcomplexMath.abs(term);
            if (previous != null && size.compareTo(previous) > 0)
            {
                // An asymptotic series says nothing past its smallest term
                break;
            }
            sum = h.add(sum, term);
            previous = smallest = size;
            if (size.signum() == 0)
            {
                // The series terminates at a half-integer order
                break;
            }
            // term(k+1) / term(k) = (k + 1/2) (nu - 1/2 - k) (z/2)^-2
            Apint kInt = new Apint(k, radix);
            term = h.multiply(h.multiply(h.multiply(term, h.add(kInt, half)), h.subtract(h.subtract(ν, half), kInt)), step);
        }
        error[0] = h.divide(smallest, h.pi(z.radix()));
        return h.divide(sum, h.pi(z.radix()));
    }

    /**
     * Anger function <b>J</b><sub>&nu;</sub>(<i>z</i>) for a real order which is large against the
     * argument, by the expansion of 1/&pi; &int;<sub>0</sub><sup>&pi;</sup> cos(&nu; <i>t</i> - <i>z</i> sin <i>t</i>) d<i>t</i>
     * at the two ends of the interval, in powers of 1/&nu;.<p>
     *
     * The order is reduced modulo 2 for <i>e</i><sup>i &pi; &nu;</sup>, which takes the digits in front of
     * the decimal point away from its precision: the precision of the result is the smaller
     * one of the precision of the argument and the number of digits of the order after the
     * decimal point.
     *
     * @param ν The order, which is not an integer.
     * @param z The argument, with |<i>z</i>| &lt; |&nu;|.
     *
     * @return <b>J</b><sub>&nu;</sub>(<i>z</i>)
     *
     * @throws ArithmeticException If the expansion doesn't reach the precision for these arguments.
     *
     * @see <a href="https://dlmf.nist.gov/11.10#E1">DLMF 11.10.1</a>, the integral which is expanded here
     * @see <a href="https://dlmf.nist.gov/11.11#ii">DLMF 11.11(ii)</a>, the expansion for a large order
     */

    public static Apcomplex angerJ(Apfloat ν, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long fractionPrecision = (ν.precision() == Apfloat.INFINITE ? Apfloat.INFINITE : ν.precision() - Math.max(ν.scale(), 0)),
             precision = Math.min(fractionPrecision, z.precision());
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate Anger function to infinite precision", "angerJ.infinitePrecision");
        }
        if (precision <= 0)
        {
            throw new ArithmeticException("Anger expansion has no digits of the order left");
        }
        if (ν.isInteger())
        {
            // The expansion vanishes identically: what is left is the Bessel function, which it doesn't see
            throw new ArithmeticException("Anger expansion at an integer order");
        }
        if (ApcomplexMath.abs(z).compareTo(ApfloatMath.abs(ν)) >= 0)
        {
            throw new ArithmeticException("Anger expansion needs an order larger than the argument");
        }
        FixedPrecisionApfloatHelper h = helper(precision);
        Apfloat νModTwo = ν.mod(new Apint(2, ν.radix()));
        // cos(nu t - z sin t) is the half sum of the two exponentials, and the second one is the first one
        // with both arguments negated
        Apfloat[] error = new Apfloat[2];
        Apcomplex forward = angerEndpointSum(ν, νModTwo, z, h, error, 0),
                  backward = angerEndpointSum(ν.negate(), νModTwo.negate(), z.negate(), h, error, 1);
        Apfloat twoPi = h.multiply(h.pi(z.radix()), new Apint(2, z.radix()));
        Apcomplex result = h.divide(h.add(forward, backward), twoPi);
        return accept(result, h.divide(h.add(error[0], error[1]), twoPi), precision, "Anger");
    }

    // sum c_m (e^(i pi nu) - (-1)^m) / (i nu)^(m+1), summed to its smallest term, whose size goes to error[slot]
    private static Apcomplex angerEndpointSum(Apfloat ν, Apfloat νModTwo, Apcomplex z, FixedPrecisionApfloatHelper h, Apfloat[] error, int slot)
    {
        int radix = z.radix(),
            maxTerms = 24;
        Apint one = ApfloatHelperShim.ONES[radix];
        Apcomplex i = new Apcomplex(ApfloatHelperShim.ZEROS[radix], one),
                  expIPiν = h.exp(h.multiply(h.multiply(i, h.pi(z.radix())), νModTwo)),
                  iν = h.multiply(i, ν),
                  sum = ApfloatHelperShim.ZEROS[radix],
                  power = one;
        Apcomplex[] taylor = expOfMinusISin(z, maxTerms, h);
        Apfloat factorial = one,
                previous = null,
                smallest = ApfloatHelperShim.ZEROS[radix];
        for (int m = 0; m <= maxTerms; m++)
        {
            if (m > 0)
            {
                factorial = h.multiply(factorial, new Apint(m, radix));
            }
            // c_m = m! [t^m] e^(-i z sin t)
            Apcomplex term = h.multiply(h.multiply(taylor[m], factorial),
                                        (m & 1) == 0 ? h.subtract(expIPiν, one) : h.add(expIPiν, one));
            power = h.multiply(power, iν);
            term = h.divide(term, power);
            Apfloat size = ApcomplexMath.abs(term);
            if (previous != null && size.compareTo(previous) > 0)
            {
                // An asymptotic series says nothing past its smallest term
                break;
            }
            sum = h.add(sum, term);
            previous = smallest = size;
        }
        error[slot] = smallest;
        return sum;
    }

    // The Taylor coefficients of E = e^S with S = -i z sin t at t = 0, by E_n = 1/n sum k S_k E_(n-k)
    private static Apcomplex[] expOfMinusISin(Apcomplex z, int maxTerms, FixedPrecisionApfloatHelper h)
    {
        int radix = z.radix();
        Apint one = ApfloatHelperShim.ONES[radix];
        Apcomplex w = h.multiply(new Apcomplex(ApfloatHelperShim.ZEROS[radix], one).negate(), z);
        Apcomplex[] sine = new Apcomplex[maxTerms + 1];
        java.util.Arrays.fill(sine, ApfloatHelperShim.ZEROS[radix]);
        Apfloat factorial = one;
        for (int k = 1, sign = 1; k <= maxTerms; k += 2, sign = -sign)
        {
            for (int j = (k == 1 ? 1 : k - 1); j <= k; j++)
            {
                factorial = h.multiply(factorial, new Apint(j, radix));
            }
            Apcomplex coefficient = h.divide(w, factorial);
            sine[k] = (sign > 0 ? coefficient : coefficient.negate());
        }
        Apcomplex[] result = new Apcomplex[maxTerms + 1];
        result[0] = one;
        for (int n = 1; n <= maxTerms; n++)
        {
            Apcomplex sum = ApfloatHelperShim.ZEROS[radix];
            for (int k = 1; k <= n; k++)
            {
                sum = h.add(sum, h.multiply(h.multiply(sine[k], new Apint(k, radix)), result[n - k]));
            }
            result[n] = h.divide(sum, new Apint(n, radix));
        }
        return result;
    }

    /**
     * Hermite function <i>H</i><sub>&nu;</sub>(<i>z</i>) of any order for a large argument, by
     * <i>H</i><sub>&nu;</sub>(<i>z</i>) = (2 <i>z</i>)<sup>&nu;</sup> &sum; (-&nu;/2)<sub>k</sub> ((1 - &nu;)/2)<sub>k</sub> / <i>k</i>! (-1/<i>z</i><sup>2</sup>)<sup>k</sup>,
     * which terminates at a nonnegative integer order.
     *
     * @param ν The order.
     * @param z The argument, with a positive real part.
     *
     * @return <i>H</i><sub>&nu;</sub>(<i>z</i>)
     *
     * @throws ArithmeticException If the expansion doesn't reach the precision for these arguments.
     *
     * @see <a href="https://functions.wolfram.com/HypergeometricFunctions/HermiteHGeneral/06/02/">The expansions of the Hermite function at infinity</a>
     */

    public static Apcomplex hermiteH(Apcomplex ν, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = finitePrecision(ν, z);
        if (z.real().signum() <= 0)
        {
            throw new ArithmeticException("Hermite expansion needs a positive real part of the argument");
        }
        FixedPrecisionApfloatHelper h = helper(precision);
        Apfloat[] smallest = new Apfloat[1];
        Apcomplex sum = hermiteSum(ν, h.divide(ApfloatHelperShim.ONES[z.radix()], h.multiply(z, z)).negate(), h, smallest),
                  power = h.exp(h.multiply(ν, h.log(h.multiply(new Apint(2, z.radix()), z))));
        return accept(h.multiply(power, sum), h.multiply(ApcomplexMath.abs(power), smallest[0]), precision, "Hermite");
    }

    // Sum((-nu/2)_k ((1-nu)/2)_k / k! x^k), summed to its smallest term, whose size goes to error[0]
    private static Apcomplex hermiteSum(Apcomplex ν, Apcomplex argument, FixedPrecisionApfloatHelper h, Apfloat[] error)
    {
        int radix = argument.radix();
        Apint one = ApfloatHelperShim.ONES[radix],
              two = new Apint(2, radix);
        Apcomplex a = h.divide(ν, two).negate(),
                  b = h.divide(h.subtract(one, ν), two),
                  sum = one,
                  term = one;
        Apfloat previous = null,
                smallest = ApfloatHelperShim.ZEROS[radix];
        for (int k = 0; k < MAX_TERMS; k++)
        {
            Apint kInt = new Apint(k, radix);
            term = h.multiply(h.divide(h.multiply(h.multiply(term, h.add(a, kInt)), h.add(b, kInt)), new Apint(k + 1L, radix)), argument);
            Apfloat size = ApcomplexMath.abs(term);
            if (previous != null && size.compareTo(previous) > 0)
            {
                // An asymptotic series says nothing past its smallest term
                break;
            }
            sum = h.add(sum, term);
            previous = smallest = size;
            if (size.signum() == 0)
            {
                // A nonnegative integer order terminates the series
                break;
            }
        }
        error[0] = smallest;
        return sum;
    }

    /**
     * Parabolic cylinder function <i>D</i><sub>&nu;</sub>(<i>z</i>) for a large argument, by
     * <i>D</i><sub>&nu;</sub>(<i>z</i>) = <i>z</i><sup>&nu;</sup> <i>e</i><sup>-z<sup>2</sup>/4</sup> &sum; (-&nu;/2)<sub>k</sub> ((1 - &nu;)/2)<sub>k</sub> / <i>k</i>! (-2/<i>z</i><sup>2</sup>)<sup>k</sup>
     * in the right half plane, and by the connection formula in the left one.
     *
     * @param ν The order.
     * @param z The argument.
     *
     * @return <i>D</i><sub>&nu;</sub>(<i>z</i>)
     *
     * @throws ArithmeticException If the expansion doesn't reach the precision for these arguments.
     *
     * @see <a href="https://dlmf.nist.gov/12.9#E1">DLMF 12.9.1</a>
     * @see <a href="https://dlmf.nist.gov/12.2#E17">DLMF 12.2.17</a>, the connection formula
     */

    static Apcomplex parabolicCylinderD(Apcomplex ν, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = finitePrecision(ν, z);
        requireParabolicCylinder(ν, z, precision);
        if (z.real().signum() >= 0)
        {
            return parabolicCylinderDRight(ν, z, precision);
        }
        // D(nu, z) = e^(+-i pi nu) D(nu, -z) + sqrt(2 pi) / Gamma(-nu) e^(+-i pi (nu+1) / 2) D(-nu-1, -+i z), with the upper signs for Im(z) >= 0
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision, ApfloatHelperShim.EXTRA_PRECISION / 2);
        FixedPrecisionApfloatHelper h = helper(workingPrecision);
        int radix = z.radix();
        boolean upper = z.imag().signum() >= 0;
        Apint one = ApfloatHelperShim.ONES[radix],
              two = new Apint(2, radix);
        Apcomplex order = ApfloatHelperShim.ensurePrecision(ν, h.precision()),
                  x = ApfloatHelperShim.ensurePrecision(z, h.precision()),
                  minusOrder = order.negate(),
                  iπ = new Apcomplex(ApfloatHelperShim.ZEROS[radix], upper ? h.pi(radix) : h.pi(radix).negate()),
                  first = h.multiply(h.exp(h.multiply(iπ, order)), parabolicCylinderDRight(order, x.negate(), workingPrecision)),
                  gamma = ApcomplexHypercombMath.reciprocalGamma(h, minusOrder),
                  result = first;
        if (!gamma.isZero())
        {
            Apcomplex second = h.multiply(h.multiply(h.multiply(h.sqrt(h.multiply(two, h.pi(radix))), gamma), h.exp(h.divide(h.multiply(iπ, h.add(order, one)), two))),
                                          parabolicCylinderDRight(h.subtract(minusOrder, one), upper ? new Apcomplex(x.imag(), x.real().negate()) : new Apcomplex(x.imag().negate(), x.real()), workingPrecision));
            result = h.add(first, second);
            requireNoCancellation(result, first, second, "Parabolic cylinder");
        }
        // Real on the real axis: the imaginary parts of the two terms cancel
        return ApfloatHelperShim.limitPrecision(ν.imag().signum() == 0 && z.imag().signum() == 0 ? result.real() : result, precision);
    }

    // The expansion for a real part of the argument which is not negative
    private static Apcomplex parabolicCylinderDRight(Apcomplex ν, Apcomplex z, long precision)
    {
        FixedPrecisionApfloatHelper h = helper(precision + Math.max(0, 2 * z.scale()));
        int radix = z.radix();
        Apfloat[] smallest = new Apfloat[1];
        Apcomplex z2 = h.multiply(z, z),
                  sum = hermiteSum(ν, h.divide(new Apint(-2, radix), z2), h, smallest),
                  factor = h.exp(h.subtract(h.multiply(ν, h.log(z)), h.divide(z2, new Apint(4, radix))));
        return accept(h.multiply(factor, sum), h.multiply(ApcomplexMath.abs(factor), smallest[0]), precision, "Parabolic cylinder");
    }

    // The smallest term of the expansion is about e^(-|z|^2 / 2), and the bound of its error in terms of it needs an order which isn't large against the argument
    private static void requireParabolicCylinder(Apcomplex ν, Apcomplex z, long precision)
    {
        double size = ApcomplexMath.abs(z).doubleValue(),
               order = ApcomplexMath.abs(ν).doubleValue();
        if (!(size * size / 2.0 >= (precision + 3) * Math.log(z.radix()) && order + 1.0 <= 2.0 * size))
        {
            throw new ArithmeticException("Parabolic cylinder expansion needs a larger argument");
        }
    }

    /**
     * Scorer functions Gi(<i>z</i>) or Hi(<i>z</i>) for a large argument, by Gi(<i>z</i>) = <i>s</i>(<i>z</i>)
     * next to the positive real axis and Hi(<i>z</i>) = -<i>s</i>(<i>z</i>) in the rest of the plane with <i>s</i>(<i>z</i>) = 1 / (&pi; <i>z</i>) &sum; (3<i>k</i>)! / (<i>k</i>! (3 <i>z</i><sup>3</sup>)<sup>k</sup>),
     * and by Gi(<i>z</i>) + Hi(<i>z</i>) = Bi(<i>z</i>).
     *
     * @param z The argument.
     * @param gi Whether the function is Gi, and not Hi.
     *
     * @return The value.
     *
     * @throws ArithmeticException If the expansion doesn't reach the precision for this argument.
     *
     * @see <a href="https://dlmf.nist.gov/9.12#E25">DLMF 9.12.25</a>
     * @see <a href="https://dlmf.nist.gov/9.12#E27">DLMF 9.12.27</a>
     */

    static Apcomplex scorer(Apcomplex z, boolean gi)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = finitePrecision(z, z);
        double x = z.real().doubleValue(),
               y = z.imag().doubleValue(),
               angle = Math.abs(Math.atan2(y, x)),
               exponent = 2.0 / 3.0 * Math.pow(Math.hypot(x, y), 1.5),
               digits = (precision + 5) * Math.log(z.radix());
        // The one of the two functions which the expansion is for: it leaves out a term of the size exp(-2/3 z^(3/2)) next to the positive real axis,
        // and one of the size exp(2/3 z^(3/2)) in the rest of the plane
        double recessive = exponent * (angle < 2.0 * Math.PI / 3.0 ? Math.abs(Math.cos(1.5 * angle)) : 1.0);
        boolean right = angle < Math.PI / 3.0;
        if (!(recessive >= digits) || Double.isInfinite(exponent))
        {
            throw new ArithmeticException("Scorer expansion needs a larger argument");
        }
        FixedPrecisionApfloatHelper h = helper(precision);
        int radix = z.radix();
        Apcomplex z3 = h.multiply(z, h.multiply(z, z)),
                  sum = new Apfloat(1, h.precision(), radix),
                  term = sum;
        for (long k = 0; term.scale() >= -h.precision(); k++)
        {
            Apcomplex next = h.divide(h.multiply(term, new Apint((3 * k + 1) * (3 * k + 2), radix)), z3);
            if (k > 0 && next.scale() > term.scale())
            {
                // An asymptotic series says nothing past its smallest term
                break;
            }
            term = next;
            sum = h.add(sum, term);
        }
        if (term.scale() > -precision - 2)
        {
            throw new ArithmeticException("Scorer expansion doesn't reach the precision");
        }
        Apcomplex value = h.divide(sum, h.multiply(h.pi(radix), z));
        if (!right)
        {
            value = value.negate();
        }
        if (gi != right)
        {
            Apcomplex bi = ApcomplexMath.airyBi(ApfloatHelperShim.ensurePrecision(z, h.precision())),
                      result = h.subtract(bi, value);
            requireNoCancellation(result, bi, value, "Scorer");
            value = result;
        }
        return ApfloatHelperShim.limitPrecision(value, precision);
    }

    /**
     * Anger function <b>J</b><sub>&nu;</sub>(<i>z</i>) for an argument with a positive real part
     * which is large against the order, from its difference to the Bessel function
     * <i>J</i><sub>&nu;</sub>(<i>z</i>).
     *
     * @param ν The order.
     * @param z The argument.
     *
     * @return <b>J</b><sub>&nu;</sub>(<i>z</i>)
     *
     * @throws ArithmeticException If the expansion doesn't reach the precision of the arguments.
     *
     * @see <a href="https://dlmf.nist.gov/11.11#E2">DLMF 11.11.2</a>, the expansion which is summed here
     */

    public static Apcomplex angerJLargeArgument(Apcomplex ν, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return angerWeberLargeArgument(ν, z, false);
    }

    /**
     * Weber function <b>E</b><sub>&nu;</sub>(<i>z</i>) for an argument with a positive real part
     * which is large against the order, from its difference to the Bessel function
     * -<i>Y</i><sub>&nu;</sub>(<i>z</i>).
     *
     * @param ν The order.
     * @param z The argument.
     *
     * @return <b>E</b><sub>&nu;</sub>(<i>z</i>)
     *
     * @throws ArithmeticException If the expansion doesn't reach the precision of the arguments.
     *
     * @see <a href="https://dlmf.nist.gov/11.11#E3">DLMF 11.11.3</a>, the expansion which is summed here
     */

    public static Apcomplex weberELargeArgument(Apcomplex ν, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return angerWeberLargeArgument(ν, z, true);
    }

    private static Apcomplex angerWeberLargeArgument(Apcomplex ν, Apcomplex z, boolean weber)
    {
        String name = (weber ? "Weber E" : "Anger J");
        long precision = finitePrecision(ν, z);
        if (z.real().signum() <= 0)
        {
            throw new ArithmeticException(name + " expansion needs a positive real part of the argument");
        }
        requireLargeArgument(ν, z, name);
        FixedPrecisionApfloatHelper h = helper(precision);
        long workingPrecision = h.precision();
        ν = h.valueOf(ν);
        z = h.valueOf(z);
        Apfloat one = new Apfloat(1, workingPrecision, z.radix()),
                pi = h.pi(z.radix());
        // The sums of F(k) / z^(2k) and G(k) / z^(2k) with F(k) = (nu^2 - 1^2)(nu^2 - 3^2)...(nu^2 - (2k-1)^2)
        // and G(k) = (nu^2 - 2^2)(nu^2 - 4^2)...(nu^2 - (2k)^2)
        Apcomplex ν2 = h.multiply(ν, ν),
                  z2 = h.multiply(z, z),
                  f = one,
                  g = one,
                  sumF = Apcomplex.ZERO,
                  sumG = Apcomplex.ZERO;
        Apfloat smallest = null,
                epsilon = ApfloatMath.scale(one, -workingPrecision);
        boolean converged = false;
        for (int k = 0; k < MAX_TERMS; k++)
        {
            Apfloat size = h.add(h.abs(f), h.abs(g));
            if (smallest != null && size.compareTo(smallest) > 0)
            {
                // The terms of the asymptotic series grow again
                break;
            }
            smallest = size;
            sumF = h.add(sumF, f);
            sumG = h.add(sumG, g);
            if (size.compareTo(epsilon) < 0)
            {
                converged = true;
                break;
            }
            long odd = 2L * k + 1,
                 even = 2L * k + 2;
            f = h.divide(h.multiply(f, h.subtract(ν2, new Apfloat(odd * odd, workingPrecision, z.radix()))), z2);
            g = h.divide(h.multiply(g, h.subtract(ν2, new Apfloat(even * even, workingPrecision, z.radix()))), z2);
        }
        if (!converged && smallest.scale() > -precision)
        {
            // Before the Bessel function is paid for
            throw new ArithmeticException(name + " expansion doesn't reach the precision");
        }
        Apcomplex πν = h.multiply(ν, pi),
                  πz = h.multiply(z, pi),
                  bessel,
                  correction;
        if (weber)
        {
            // -Y - (1 + cos(pi nu)) / (pi z) sumF - nu (1 - cos(pi nu)) / (pi z^2) sumG
            Apcomplex cos = h.cos(πν);
            bessel = ApcomplexBesselMath.besselY(ν, z).negate();
            correction = h.add(h.divide(h.multiply(h.add(one, cos), sumF), πz),
                               h.divide(h.multiply(h.multiply(ν, h.subtract(one, cos)), sumG), h.multiply(πz, z))).negate();
        }
        else
        {
            // J + sin(pi nu) / (pi z) (sumF - nu / z sumG)
            // with the digits which the size of the argument takes from the phase
            bessel = ApcomplexBesselMath.besselJ(ν, z);
            correction = h.divide(h.multiply(h.sin(πν), h.subtract(sumF, h.divide(h.multiply(ν, sumG), z))), πz);
        }
        Apcomplex result = h.add(bessel, correction);
        requireNoCancellation(result, bessel, correction, name);
        Apfloat error = (converged ? Apfloat.ZERO : h.divide(smallest, h.abs(πz)));
        return accept(result, error, precision, name);
    }

    // The expansions in 1/z are not uniform in the order: up to it, and a little above it, the smallest term of the
    // series says nothing about the error
    private static void requireLargeArgument(Apcomplex ν, Apcomplex z, String name)
    {
        int radix = z.radix();
        if (ApcomplexMath.abs(z).multiply(new Apint(4, radix)).compareTo(ApcomplexMath.abs(ν).multiply(new Apint(5, radix))) <= 0)
        {
            throw new ArithmeticException(name + " expansion needs an argument larger than the order");
        }
    }

    // The helper pads the digits which a sum cancels, so a sum far below its terms has none
    private static void requireNoCancellation(Apcomplex sum, Apcomplex x, Apcomplex y, String name)
    {
        if ((sum.real().signum() == 0 && sum.imag().signum() == 0) ||
            sum.scale() < Math.max(x.scale(), y.scale()) - ApfloatHelperShim.EXTRA_PRECISION / 2)
        {
            throw new ArithmeticException(name + " expansion loses the precision to cancellation");
        }
    }

    private static long finitePrecision(Apcomplex ν, Apcomplex z)
    {
        long precision = Math.min(ν.precision(), z.precision());
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate asymptotic expansion to infinite precision", "asymptotic.infinitePrecision");
        }
        return precision;
    }

    private static FixedPrecisionApfloatHelper helper(long precision)
    {
        return new FixedPrecisionApfloatHelper(ApfloatHelperShim.extendPrecision(precision));
    }

    // The result with the precision, if the smallest term of the series is below its last digit
    private static Apcomplex accept(Apcomplex result, Apfloat error, long precision, String name)
    {
        if (error.signum() != 0 &&
            (result.real().signum() == 0 && result.imag().signum() == 0 || error.scale() > result.scale() - precision - 1))
        {
            throw new ArithmeticException(name + " expansion doesn't reach the precision");
        }
        return ApfloatHelperShim.limitPrecision(result, precision);
    }
}
