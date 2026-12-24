package org.matheclipse.external.apfloat;

import static org.matheclipse.external.apfloat.ApfloatNumbers.isInteger;

import java.util.function.BinaryOperator;

import org.apfloat.Apcomplex;
import org.apfloat.LossOfPrecisionException;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.InfiniteExpansionException;

/**
 * Bessel functions for {@link Apcomplex} arguments, to the precision of the arguments.<p>
 *
 * <code>ApcomplexMath.besselJ()</code> and <code>ApcomplexMath.besselI()</code> lose digits
 * where the order and the argument are large and of the same size.
 * <code>ApcomplexMath.besselY()</code> and <code>ApcomplexMath.besselK()</code> are a difference
 * of two Bessel functions of the first kind, divided by sin(&nu;&pi;). The difference cancels
 * for a small argument - <i>Y</i><sub>-5/2</sub>(1/100) comes out with 27 of 40 digits - and
 * at an integer order with a large argument the library divides by zero.<p>
 *
 * The methods of this class take the expansion for a large argument where it reaches the
 * precision, and otherwise sum the power series with the digits which its terms cancel: the
 * size of the largest term shows how many these are.
 */

public class ApcomplexBesselMath
{
    // Largest size of an argument for the power series, whose terms cancel up to 0.87 digits per unit
    private static final double MAX_SERIES_ARGUMENT = 3000.0;

    // Digits of a series behind the ones asked for, and how many of them its rounding errors can take
    private static final long SERIES_GUARD_DIGITS = 12,
                              SERIES_ROUNDING_DIGITS = 6;

    // Most digits which the terms of a power series may cancel
    private static final long MAX_SERIES_LOSS = 6000;

    // Largest integer order for the series of the second kind, whose finite sum has as many terms
    private static final long MAX_SERIES_ORDER = 10000;

    // Largest size of an argument, for which that many digits are added
    private static final long MAX_ARGUMENT = 10000;

    // Largest number of digits which are added for an order that is large against the argument: the functions of the
    // first kind take seconds with them, and those of the second kind ten times as long
    private static final double MAX_CANCELLED_DIGITS = 1000.0,
                                MAX_CANCELLED_DIGITS_SECOND_KIND = 300.0;

    private ApcomplexBesselMath()
    {
    }

    /**
     * Bessel function of the first kind <i>J</i><sub>&nu;</sub>(<i>z</i>).<p>
     *
     * The series of the library cancels where the order and the argument are large and of
     * the same size: at 30 digits <i>J</i><sub>201/2</sub>(100) comes out with 16 of them.
     *
     * @param ν The order.
     * @param z The argument.
     *
     * @return <i>J</i><sub>&nu;</sub>(<i>z</i>)
     *
     * @see <a href="https://dlmf.nist.gov/10.2#E2">DLMF 10.2.2</a>
     */

    public static Apcomplex besselJ(Apcomplex ν, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return besselJ(ν, z, precision(ν, z), 0);
    }

    // To a precision which can be lower than the one of the arguments, for a value which is about radix^-loss of the terms it cancels from
    private static Apcomplex besselJ(Apcomplex ν, Apcomplex z, long precision, long loss)
    {
        if (z.real().signum() < 0)
        {
            // J(nu, z) = e^(+-i pi nu) J(nu, -z)
            return reflect(ν, z, besselJ(ν, z.negate(), ApfloatHelperShim.extendPrecision(precision), loss), precision);
        }
        Apcomplex[] expansion = largeArgument(ν, z, precision);
        if (expansion != null)
        {
            return expansion[0];
        }
        Apcomplex series = firstKind(ν, z, precision, loss, false);
        return (series != null ? series : evaluate(ApcomplexMath::besselJ, ν, z, precision, loss, MAX_CANCELLED_DIGITS));
    }

    /**
     * Modified Bessel function of the first kind <i>I</i><sub>&nu;</sub>(<i>z</i>).<p>
     *
     * At 30 digits the library gives -4 10<sup>-25</sup> for <i>I</i><sub>201/2</sub>(100),
     * which is 3 10<sup>21</sup>.
     *
     * @param ν The order.
     * @param z The argument.
     *
     * @return <i>I</i><sub>&nu;</sub>(<i>z</i>)
     *
     * @see <a href="https://dlmf.nist.gov/10.25#E2">DLMF 10.25.2</a>
     */

    public static Apcomplex besselI(Apcomplex ν, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = precision(ν, z);
        if (z.real().signum() < 0)
        {
            // I(nu, z) = e^(+-i pi nu) I(nu, -z)
            return reflect(ν, z, besselIPositive(ν, z.negate(), ApfloatHelperShim.extendPrecision(precision)), precision);
        }
        return besselIPositive(ν, z, precision);
    }

    // For an argument with a real part which is not negative
    private static Apcomplex besselIPositive(Apcomplex ν, Apcomplex z, long precision)
    {
        Apcomplex series = firstKind(ν, z, precision, 0, true);
        return (series != null ? series : evaluate(ApcomplexMath::besselI, ν, z, precision, 0, MAX_CANCELLED_DIGITS));
    }

    /**
     * Bessel function of the second kind <i>Y</i><sub>&nu;</sub>(<i>z</i>).
     *
     * @param ν The order.
     * @param z The argument.
     *
     * @return <i>Y</i><sub>&nu;</sub>(<i>z</i>)
     *
     * @throws ArithmeticException If <i>z</i> is zero.
     *
     * @see <a href="https://dlmf.nist.gov/10.2#E3">DLMF 10.2.3</a>
     */

    public static Apcomplex besselY(Apcomplex ν, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return besselY(ν, z, precision(ν, z), 0);
    }

    // To a precision which can be lower than the one of the arguments, for a value which is about radix^-loss of the terms it cancels from
    private static Apcomplex besselY(Apcomplex ν, Apcomplex z, long precision, long loss)
    {
        if (z.real().signum() < 0)
        {
            return reflectSecondKind(ν, z, precision, loss, false);
        }
        Apcomplex[] expansion = largeArgument(ν, z, precision);
        if (expansion != null)
        {
            return expansion[1];
        }
        Apcomplex recurrence = upwardRecurrence(ν, z, precision, loss, false);
        if (recurrence != null)
        {
            return recurrence;
        }
        Apcomplex series = secondKind(ν, z, precision, loss, false);
        return (series != null ? series : evaluate(ApcomplexMath::besselY, ν, z, precision, loss, MAX_CANCELLED_DIGITS_SECOND_KIND));
    }

    /**
     * Modified Bessel function of the second kind <i>K</i><sub>&nu;</sub>(<i>z</i>).
     *
     * @param ν The order.
     * @param z The argument.
     *
     * @return <i>K</i><sub>&nu;</sub>(<i>z</i>)
     *
     * @throws ArithmeticException If <i>z</i> is zero.
     *
     * @see <a href="https://dlmf.nist.gov/10.27#E4">DLMF 10.27.4</a>
     */

    public static Apcomplex besselK(Apcomplex ν, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return besselK(ν, z, precision(ν, z));
    }

    private static Apcomplex besselK(Apcomplex ν, Apcomplex z, long precision)
    {
        if (z.real().signum() < 0)
        {
            return reflectSecondKind(ν, z, precision, 0, true);
        }
        if (isLargeArgument(z, precision))
        {
            try
            {
                return ApcomplexAsymptoticMath.besselK(ν, z, precision);
            }
            catch (ArithmeticException ae)
            {
                // The expansion doesn't reach the precision
            }
        }
        Apcomplex recurrence = upwardRecurrence(ν, z, precision, 0, true);
        if (recurrence != null)
        {
            return recurrence;
        }
        Apcomplex series = secondKind(ν, z, precision, 0, true);
        return (series != null ? series : evaluate(ApcomplexMath::besselK, ν, z, precision, 0, MAX_CANCELLED_DIGITS_SECOND_KIND));
    }

    /**
     * Hankel function <i>H</i><sub>&nu;</sub><sup>(1)</sup>(<i>z</i>) or <i>H</i><sub>&nu;</sub><sup>(2)</sup>(<i>z</i>),
     * the sum or the difference of <i>J</i><sub>&nu;</sub>(<i>z</i>) and <i>i Y</i><sub>&nu;</sub>(<i>z</i>).<p>
     *
     * The two can cancel to a tiny value for a complex order or argument:
     * <i>J</i><sub>-57-20<i>i</i></sub>(153) is about 3 10<sup>15</sup> and the Hankel function 8 10<sup>-19</sup>. They
     * are calculated with the digits which cancel.
     *
     * @param ν The order.
     * @param z The argument.
     * @param second If the function is the one of the second kind.
     *
     * @return The Hankel function.
     *
     * @see <a href="https://dlmf.nist.gov/10.4#E3">DLMF 10.4.3</a>
     */

    public static Apcomplex hankel(Apcomplex ν, Apcomplex z, boolean second)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = precision(ν, z);
        for (long extraPrecision = ApfloatHelperShim.EXTRA_PRECISION; extraPrecision <= MAX_SERIES_LOSS;)
        {
            ApfloatHelperShim.checkInterrupted();
            long workingPrecision = precision + extraPrecision;
            Apcomplex order = ApfloatHelperShim.ensurePrecision(ν, workingPrecision),
                      argument = ApfloatHelperShim.ensurePrecision(z, workingPrecision),
                      first = besselJ(order, argument),
                      y = besselY(order, argument),
                      secondTimesI = new Apcomplex(y.imag().negate(), y.real()),
                      result = (second ? first.subtract(secondTimesI) : first.add(secondTimesI));
            long cancelled = (result.isZero() ? 2 * workingPrecision : Math.max(first.scale(), secondTimesI.scale()) - result.scale());
            if (cancelled <= extraPrecision - ApfloatHelperShim.EXTRA_PRECISION / 2)
            {
                return ApfloatHelperShim.limitPrecision(result, precision);
            }
            extraPrecision = cancelled + ApfloatHelperShim.EXTRA_PRECISION;
        }
        throw new LossOfPrecisionException("Complete loss of accurate digits", "lossOfPrecision");
    }

    // The function of the first kind at z, whose real part is negative, from its value at -z
    private static Apcomplex reflect(Apcomplex ν, Apcomplex z, Apcomplex value, long precision)
    {
        return ApfloatHelperShim.limitPrecision(expPi(ν, z.imag().signum() >= 0, ApfloatHelperShim.extendPrecision(precision)).multiply(value), precision);
    }

    // The function of the second kind at z, whose real part is negative, from the functions at w = -z. With the upper signs above the cut and on it:
    // Y(nu, z) = e^(-+i pi nu) Y(nu, w) +- 2 i cos(pi nu) J(nu, w), K(nu, z) = e^(-+i pi nu) K(nu, w) -+ i pi I(nu, w)
    private static Apcomplex reflectSecondKind(Apcomplex ν, Apcomplex z, long precision, long loss, boolean modified)
    {
        int radix = z.radix();
        boolean above = z.imag().signum() >= 0;
        Apcomplex w = z.negate();
        for (long extraPrecision = ApfloatHelperShim.EXTRA_PRECISION; extraPrecision <= MAX_SERIES_LOSS + precision;)
        {
            long workingPrecision = precision + extraPrecision;
            Apcomplex phase = expPi(ν, !above, workingPrecision),
                      first,
                      second,
                      factor;
            if (modified)
            {
                first = besselIPositive(ν, w, workingPrecision);
                second = besselK(ν, w, workingPrecision);
                factor = ApfloatMath.pi(workingPrecision, radix).negate();
            }
            else
            {
                first = besselJ(ν, w, workingPrecision, loss);
                second = besselY(ν, w, workingPrecision, loss);
                // 2 cos(pi nu)
                factor = phase.add(expPi(ν, above, workingPrecision));
            }
            first = first.multiply(factor);
            first = new Apcomplex(first.imag().negate(), first.real());
            second = second.multiply(phase);
            Apcomplex result = (above ? second.add(first) : second.subtract(first));
            long cancelled = (result.isZero() ? workingPrecision : Math.max(first.scale(), second.scale()) - result.scale());
            if (cancelled <= extraPrecision - ApfloatHelperShim.EXTRA_PRECISION / 2)
            {
                return ApfloatHelperShim.limitPrecision(result, precision);
            }
            extraPrecision = cancelled + ApfloatHelperShim.EXTRA_PRECISION;
        }
        throw new LossOfPrecisionException("Complete loss of accurate digits", "lossOfPrecision");
    }

    // e^(i pi nu), or e^(-i pi nu)
    static Apcomplex expPi(Apcomplex ν, boolean positive, long precision)
    {
        Apfloat[] cosSin = cosSinPi(ν.real(), precision);
        Apcomplex phase = new Apcomplex(cosSin[0], positive ? cosSin[1] : cosSin[1].negate());
        if (ν.imag().signum() != 0)
        {
            Apfloat exponent = ApfloatMath.pi(precision, ν.radix()).multiply(ApfloatHelperShim.ensurePrecision(ν.imag(), precision));
            phase = phase.multiply(ApfloatMath.exp(positive ? exponent.negate() : exponent));
        }
        return phase;
    }

    // cos(pi x) and sin(pi x), which are exact where 2 x is an integer
    private static Apfloat[] cosSinPi(Apfloat x, long precision)
    {
        int radix = x.radix();
        Apint nearest = roundToInteger(x),
              one = new Apint(1, radix);
        Apfloat distance = x.subtract(nearest),
                cos,
                sin;
        if (distance.signum() == 0)
        {
            cos = one;
            sin = Apfloat.ZERO;
        }
        else if (distance.multiply(new Apint(-2, radix)).equals(one))
        {
            cos = Apfloat.ZERO;
            sin = one.negate();
        }
        else
        {
            // The distance has all the digits of the order
            Apfloat phase = ApfloatMath.pi(precision, radix).multiply(ApfloatHelperShim.ensurePrecision(distance, precision));
            cos = ApfloatMath.cos(phase);
            sin = ApfloatMath.sin(phase);
        }
        return (isOdd(nearest) ? new Apfloat[] { cos.negate(), sin.negate() } : new Apfloat[] { cos, sin });
    }

    // A sum at a working precision, which stores the scale of the largest one of its terms
    private interface Series
    {
        Apcomplex sum(FixedPrecisionApfloatHelper h, long[] largest);
    }

    // The value to the precision, with as many digits more as the terms cancel
    private static Apcomplex evaluate(Series series, long precision, long loss)
    {
        while (loss <= MAX_SERIES_LOSS + precision)
        {
            ApfloatHelperShim.checkInterrupted();
            long workingPrecision = precision + loss + SERIES_GUARD_DIGITS;
            long[] largest = new long[1];
            Apcomplex result = series.sum(new FixedPrecisionApfloatHelper(workingPrecision), largest);
            long cancelled = (result.isZero() ? 2 * workingPrecision : largest[0] - result.scale());
            if (workingPrecision - cancelled >= precision + SERIES_ROUNDING_DIGITS)
            {
                return ApfloatHelperShim.limitPrecision(result, precision);
            }
            loss = cancelled;
        }
        throw new LossOfPrecisionException("Complete loss of accurate digits", "lossOfPrecision");
    }

    // The digits which the terms of the power series, of the size e^|z|, are expected to have in front of the function of the size e^exponent
    private static long expectedLoss(Apcomplex z, double exponent)
    {
        return (long) Math.max(0.0, (ApcomplexMath.abs(z).doubleValue() - exponent) / Math.log(z.radix()));
    }

    // The number of zeros behind the decimal point of the distance of the order to the nearest integer
    private static long integerDigits(Apcomplex ν)
    {
        Apcomplex distance = ν.subtract(roundToInteger(ν));
        return (distance.isZero() ? 0 : Math.max(0, -distance.scale()));
    }

    // J or I by the power series, or null where that has too many terms
    private static Apcomplex firstKind(Apcomplex ν, Apcomplex z, long precision, long loss, boolean modified)
    {
        double size = ApcomplexMath.abs(z).doubleValue();
        if (z.isZero() || !(size <= MAX_SERIES_ARGUMENT))
        {
            return null;
        }
        long cancelled = expectedLoss(z, Math.abs((modified ? z.real() : z.imag()).doubleValue()));
        double order = ν.real().doubleValue();
        if (order > 1.0)
        {
            // The terms are not larger than the ones of e^(|z|^2 / (4 nu)) either
            cancelled = Math.min(cancelled, (long) (size * size / (4.0 * order * Math.log(z.radix()))));
        }
        return evaluate((h, largest) -> firstKindSeries(h, ν, z, modified, largest), precision, loss + cancelled + integerDigits(ν));
    }

    // (z/2)^nu / Gamma(nu+1) Sum((-+z^2/4)^k / (k! (nu+1)_k), k >= 0), DLMF 10.2.2 and 10.25.2
    private static Apcomplex firstKindSeries(FixedPrecisionApfloatHelper h, Apcomplex ν, Apcomplex z, boolean modified, long[] largest)
    {
        long precision = h.precision();
        int radix = z.radix();
        boolean integer = isInteger(ν),
                negate = false;
        if (integer && ν.real().signum() < 0)
        {
            // J(-n, z) = (-1)^n J(n, z) and I(-n, z) = I(n, z)
            ν = ν.negate();
            negate = !modified && isOdd(ν);
        }
        Apint one = new Apint(1, radix);
        Apcomplex order = ApfloatHelperShim.ensurePrecision(ν, precision),
                  half = h.divide(z, new Apint(2, radix)),
                  factor = h.multiply(half, half),
                  term = new Apfloat(1, precision, radix),
                  sum = term;
        if (!modified)
        {
            factor = factor.negate();
        }
        double size = ApcomplexMath.abs(factor).doubleValue(),
               realOrder = ν.real().doubleValue();
        long largestTerm = term.scale();
        for (long k = 1; ; k++)
        {
            if ((k & 63) == 0)
            {
                ApfloatHelperShim.checkInterrupted();
            }
            Apint index = new Apint(k, radix);
            term = h.divide(h.multiply(term, factor), h.multiply(h.add(order, index), index));
            sum = h.add(sum, term);
            if (term.isZero())
            {
                break;
            }
            largestTerm = Math.max(largestTerm, term.scale());
            if (k + realOrder > 0.0 && k * (k + realOrder) > size && term.scale() < largestTerm - precision - 2)
            {
                break;
            }
        }
        Apcomplex power = (integer && ν.real().scale() <= 9 ? ApcomplexMath.pow(ApfloatHelperShim.ensurePrecision(half, precision), ν.real().longValue()) : h.pow(half, order)),
                  scale = h.divide(power, h.gamma(h.add(order, one))),
                  result = h.multiply(sum, scale);
        largest[0] = largestTerm + scale.scale();
        return (negate ? result.negate() : result);
    }

    // Y or K by the power series, or null where they have too many terms
    private static Apcomplex secondKind(Apcomplex ν, Apcomplex z, long precision, long loss, boolean modified)
    {
        if (z.isZero() || !(ApcomplexMath.abs(z).doubleValue() <= MAX_SERIES_ARGUMENT))
        {
            return null;
        }
        long cancelled = loss + expectedLoss(z, modified ? -z.real().doubleValue() : Math.abs(z.imag().doubleValue()));
        if (!isInteger(ν))
        {
            // The denominator takes the digits by which the order is next to an integer, and so does the difference
            return evaluate((h, largest) -> secondKindDifference(h, ν, z, modified, largest), precision, cancelled + 2 * integerDigits(ν));
        }
        Apfloat order = ApfloatMath.abs(ν.real());
        if (order.compareTo(new Apfloat(MAX_SERIES_ORDER, Apfloat.INFINITE, ν.radix())) > 0)
        {
            return null;
        }
        int n = order.intValue();
        Apcomplex result = evaluate((h, largest) -> integerOrderSeries(h, n, z, modified, largest), precision, cancelled);
        // Y(-n, z) = (-1)^n Y(n, z) and K(-n, z) = K(n, z)
        return (!modified && ν.real().signum() < 0 && isOdd(ν) ? result.negate() : result);
    }

    // Y(nu, z) = (J(nu, z) cos(pi nu) - J(-nu, z)) / sin(pi nu) and K(nu, z) = pi/2 (I(-nu, z) - I(nu, z)) / sin(pi nu)
    private static Apcomplex secondKindDifference(FixedPrecisionApfloatHelper h, Apcomplex ν, Apcomplex z, boolean modified, long[] largest)
    {
        int radix = z.radix();
        long[] largestPlus = new long[1],
               largestMinus = new long[1];
        Apint nearest = roundToInteger(ν);
        Apfloat π = h.pi(radix);
        // The sine and cosine from the distance to the integer, which has all of its digits
        Apcomplex plus = firstKindSeries(h, ν, z, modified, largestPlus),
                  minus = firstKindSeries(h, ν.negate(), z, modified, largestMinus),
                  phase = h.multiply(π, ν.subtract(nearest)),
                  sin = h.sin(phase),
                  numerator;
        if (modified)
        {
            numerator = h.multiply(h.divide(π, new Apint(2, radix)), h.subtract(minus, plus));
        }
        else
        {
            Apcomplex cos = h.cos(phase);
            largestPlus[0] += Math.max(0, cos.scale());
            numerator = h.multiply(plus, cos);
            // (-1)^n of the cosine and of the sine
            numerator = h.subtract(numerator, isOdd(nearest) ? minus.negate() : minus);
        }
        largest[0] = Math.max(largestPlus[0], largestMinus[0]) - sin.scale() + 1;
        Apcomplex result = h.divide(numerator, sin);
        return (modified && isOdd(nearest) ? result.negate() : result);
    }

    /*
     * K(n, z) = (z/2)^(-n)/2 Sum((n-k-1)!/k! (-z^2/4)^k, k = 0..n-1)
     *         + (-1)^n (z/2)^n Sum((z^2/4)^k/(k! (n+k)!) ((H(k)+H(n+k))/2 - EulerGamma - Log(z/2)), k >= 0)
     * and -Pi/2 Y(n, z), which has the terms without the factors (-1)^k and (-1)^n of the first line and of the
     * second one, and with (-1)^k in the second one: DLMF 10.31.1 and 10.8.1. The library takes the limit of the
     * difference of two functions at an integer order, which needs seconds for K(1, 7/3) with 240 digits.
     */
    private static Apcomplex integerOrderSeries(FixedPrecisionApfloatHelper h, int n, Apcomplex z, boolean modified, long[] largest)
    {
        long precision = h.precision();
        int radix = z.radix();
        Apint one = new Apint(1, radix),
              two = new Apint(2, radix);
        Apcomplex half = ApfloatHelperShim.ensurePrecision(h.divide(z, two), precision),
                  quarterSquare = h.multiply(half, half),
                  finiteFactor = (modified ? quarterSquare.negate() : quarterSquare),
                  seriesFactor = finiteFactor.negate(),
                  power = ApcomplexMath.pow(half, n),
                  constant = h.add(h.log(half), ApfloatMath.euler(precision, radix)).negate(),
                  finite = Apcomplex.ZERO;
        largest[0] = Long.MIN_VALUE;
        if (n > 0)
        {
            // (n-1)!, then each term from the one before
            Apcomplex term = h.factorial(n - 1, radix);
            for (int k = 0; k < n; k++)
            {
                if (k > 0)
                {
                    if ((k & 63) == 0)
                    {
                        ApfloatHelperShim.checkInterrupted();
                    }
                    term = h.divide(h.multiply(term, finiteFactor), new Apint((long) k * (n - k), radix));
                }
                finite = h.add(finite, term);
                largest[0] = Math.max(largest[0], term.scale());
            }
            Apcomplex denominator = h.multiply(two, power);
            finite = h.divide(finite, denominator);
            largest[0] -= denominator.scale() - 1;
        }
        Apcomplex term = h.divide(one, h.factorial(n, radix)),
                  sum = Apcomplex.ZERO;
        // H(k) + H(n+k)
        Apfloat harmonic = Apfloat.ZERO;
        for (int k = 1; k <= n; k++)
        {
            harmonic = h.add(harmonic, h.divide(one, new Apint(k, radix)));
        }
        long largestTerm = Long.MIN_VALUE;
        double size = ApcomplexMath.abs(quarterSquare).doubleValue();
        for (long k = 0; ; k++)
        {
            if (k > 0)
            {
                if ((k & 63) == 0)
                {
                    ApfloatHelperShim.checkInterrupted();
                }
                Apint denominator = new Apint(k * (n + k), radix);
                term = h.divide(h.multiply(term, seriesFactor), denominator);
                // 1/k + 1/(n+k)
                harmonic = h.add(harmonic, h.divide(new Apint(n + 2 * k, radix), denominator));
            }
            if (term.isZero())
            {
                break;
            }
            Apcomplex weight = h.add(h.divide(harmonic, two), constant);
            sum = h.add(sum, h.multiply(term, weight));
            largestTerm = Math.max(largestTerm, term.scale() + Math.max(harmonic.scale(), constant.scale()));
            // The terms decrease from k (n + k) = |z|^2/4 on
            if ((double) k * (n + k) > size && term.scale() < largestTerm - precision - 2)
            {
                break;
            }
        }
        Apcomplex logarithmic = h.multiply(sum, power);
        largest[0] = Math.max(largest[0], largestTerm + power.scale());
        if (modified)
        {
            return ((n & 1) == 1 ? h.subtract(finite, logarithmic) : h.add(finite, logarithmic));
        }
        return h.divide(h.multiply(h.add(finite, logarithmic), two), h.pi(radix)).negate();
    }

    private static boolean isOdd(Apcomplex integer)
    {
        return integer.real().truncate().mod(new Apint(2, integer.radix())).signum() != 0;
    }

    private static Apint roundToInteger(Apcomplex ν)
    {
        Apint floor = ν.real().floor(),
              one = new Apint(1, ν.radix());
        return (ν.real().subtract(floor).multiply(new Apint(2, ν.radix())).compareTo(one) < 0 ? floor : floor.add(one));
    }

    // Order from which the functions of the second kind come from their recurrence in the order
    private static final long RECURRENCE_ORDER = 20;

    // Largest order for the recurrence, which takes one step per unit of the order
    private static final long MAX_RECURRENCE_ORDER = 100000;

    /*
     * Y or K of a large real order by the recurrence Y(ν+1) = 2ν/z Y(ν) - Y(ν-1), and
     * K(ν+1) = K(ν-1) + 2ν/z K(ν), from the orders ν0-1 and ν0 in [0, 2). Both functions are the
     * growing solution of their recurrence, so that it doesn't lose digits, while the series of
     * the library cancels about ν^2/z digits: K(1500, 1000) has more than the library adds.
     * Returns null where it doesn't apply.
     */
    private static Apcomplex upwardRecurrence(Apcomplex ν, Apcomplex z, long precision, long loss, boolean modified)
    {
        if (ν.imag().signum() != 0 || z.real().signum() <= 0)
        {
            return null;
        }
        Apfloat order = ν.real();
        if (modified && order.signum() < 0)
        {
            // K(-ν) = K(ν)
            order = order.negate();
        }
        int radix = z.radix();
        if (order.compareTo(new Apfloat(RECURRENCE_ORDER, Apfloat.INFINITE, radix)) < 0 ||
            order.compareTo(new Apfloat(MAX_RECURRENCE_ORDER, Apfloat.INFINITE, radix)) > 0)
        {
            return null;
        }
        final long steps = order.truncate().longValue() - 1;
        long extraPrecision = ApfloatHelperShim.EXTRA_PRECISION + 10 + loss + (long) Math.log10(steps);
        final Apfloat startOrder = order.subtract(new Apfloat(steps, Apfloat.INFINITE, radix));
        BinaryOperator<Apcomplex> recurrence = (n, x) ->
        {
            long workingPrecision = x.precision();
            Apfloat one = new Apfloat(1, workingPrecision, radix);
            Apcomplex μ = ApfloatHelperShim.ensurePrecision(startOrder, workingPrecision),
                      twoOverX = new Apfloat(2, workingPrecision, radix).divide(x),
                      previous = (modified ? besselK(μ.subtract(one), x) : besselY(μ.subtract(one), x)),
                      current = (modified ? besselK(μ, x) : besselY(μ, x));
            for (long k = 0; k < steps; k++)
            {
                if ((k & 63) == 0)
                {
                    ApfloatHelperShim.checkInterrupted();
                }
                Apcomplex ratio = twoOverX.multiply(μ),
                          next = modified ? previous.add(ratio.multiply(current)) : ratio.multiply(current).subtract(previous);
                previous = current;
                current = next;
                μ = μ.add(one);
            }
            return current;
        };
        return GuardDigitsHelper.evaluate(recurrence, ν, z, precision, extraPrecision, 16 * extraPrecision);
    }

    /**
     * Spherical Bessel function of the first kind
     * <i>j</i><sub><i>n</i></sub>(<i>z</i>) = &radic;(&pi; / 2) <i>J</i><sub><i>n</i>+1/2</sub>(<i>z</i>) / &radic;<i>z</i>.
     *
     * @param n The order.
     * @param z The argument.
     *
     * @return <i>j</i><sub><i>n</i></sub>(<i>z</i>)
     *
     * @throws ArithmeticException If <i>z</i> is zero.
     *
     * @see <a href="https://dlmf.nist.gov/10.47#E3">DLMF 10.47.3</a>
     */

    public static Apcomplex sphericalBesselJ(Apcomplex n, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return spherical(n, z, false);
    }

    /**
     * Spherical Bessel function of the second kind
     * <i>y</i><sub><i>n</i></sub>(<i>z</i>) = &radic;(&pi; / 2) <i>Y</i><sub><i>n</i>+1/2</sub>(<i>z</i>) / &radic;<i>z</i>.
     *
     * @param n The order.
     * @param z The argument.
     *
     * @return <i>y</i><sub><i>n</i></sub>(<i>z</i>)
     *
     * @throws ArithmeticException If <i>z</i> is zero.
     *
     * @see <a href="https://dlmf.nist.gov/10.47#E4">DLMF 10.47.4</a>
     */

    public static Apcomplex sphericalBesselY(Apcomplex n, Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return spherical(n, z, true);
    }

    private static Apcomplex spherical(Apcomplex n, Apcomplex z, boolean secondKind)
    {
        long precision = precision(n, z),
             workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        int radix = z.radix();
        n = ApfloatHelperShim.ensurePrecision(n, workingPrecision);
        z = ApfloatHelperShim.ensurePrecision(z, workingPrecision);
        Apfloat two = new Apfloat(2, workingPrecision, radix);
        Apcomplex order = n.add(new Apfloat(1, workingPrecision, radix).divide(two)),
                  bessel = (secondKind ? besselY(order, z) : besselJ(order, z)),
                  // Sqrt(Pi/2) / Sqrt(z), which is not Sqrt(Pi / (2 z)) on the negative real axis
                  factor = ApfloatMath.sqrt(ApfloatMath.pi(workingPrecision, radix).divide(two)).divide(ApcomplexMath.sqrt(z));
        return ApfloatHelperShim.limitPrecision(factor.multiply(bessel), precision);
    }

    /**
     * Refines an approximation of a zero of the Bessel function <i>J</i><sub>&nu;</sub>(<i>x</i>),
     * or of <i>Y</i><sub>&nu;</sub>(<i>x</i>), with Newton's method.
     *
     * @param ν The order.
     * @param approximation The approximation of the zero, which must be good enough for Newton's method to stay at it: a machine precision value is.
     * @param secondKind Whether the zero is one of <i>Y</i>, and not of <i>J</i>.
     * @param precision The precision of the result.
     *
     * @return The zero.
     *
     * @throws ArithmeticException If the iteration does not converge.
     *
     * @see <a href="https://dlmf.nist.gov/10.21">DLMF 10.21</a>
     */

    public static Apfloat besselZero(Apfloat ν, Apfloat approximation, boolean secondKind, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        int radix = approximation.radix();
        long finalPrecision = precision + ApfloatHelperShim.EXTRA_PRECISION / 2,
             workingPrecision = Math.min(ZERO_START_PRECISION, finalPrecision),
             // digits of x which are known to be correct
             correct = 0;
        Apfloat order = ApfloatHelperShim.ensurePrecision(ν, ApfloatHelperShim.extendPrecision(precision)),
                orderBelow = order.subtract(new Apfloat(1, order.precision(), radix)),
                x = approximation.precision(workingPrecision);
        for (int i = 0; i < 100; i++)
        {
            ApfloatHelperShim.checkInterrupted();
            // The function is of the size of the error of x, so that the step needs only the digits behind the correct ones
            long stepPrecision = workingPrecision - correct + ApfloatHelperShim.EXTRA_PRECISION / 2;
            Apcomplex f = (secondKind ? besselY(order, x, stepPrecision, correct) : besselJ(order, x, stepPrecision, correct)),
                      // The derivative is the function of the order below, less nu / x times the function
                      below = (secondKind ? besselY(orderBelow, x, stepPrecision, 0) : besselJ(orderBelow, x, stepPrecision, 0));
            Apfloat value = f.real(),
                    derivative = below.real().subtract(order.multiply(value).divide(x));
            if (derivative.signum() == 0)
            {
                break;
            }
            Apfloat step = value.divide(derivative);
            x = x.subtract(step).precision(workingPrecision);
            // A step doubles the number of correct digits
            correct = (step.signum() == 0 ? workingPrecision : Math.min(workingPrecision, Math.max(0, 2 * (x.scale() - step.scale()) - 2)));
            if (workingPrecision == finalPrecision && correct >= Math.min(finalPrecision, precision + 2))
            {
                return x.precision(precision);
            }
            workingPrecision = Math.min(finalPrecision, Math.max(ZERO_START_PRECISION, 2 * correct + ApfloatHelperShim.EXTRA_PRECISION / 2));
            x = x.precision(workingPrecision);
        }
        throw new ArithmeticException("Newton's method does not converge to the zero of the Bessel function");
    }

    // Precision of the first steps to a zero
    private static final long ZERO_START_PRECISION = 30;

    // Is the argument so large that the terms of the expansion for a large one, the smallest of which is about e^(-2 |z|), can reach the precision?
    private static boolean isLargeArgument(Apcomplex z, long precision)
    {
        return z.real().signum() > 0 && ApcomplexMath.abs(z).doubleValue() >= 0.5 * (precision + 5) * Math.log(z.radix());
    }

    // The two functions by Hankel's expansion, or null where it doesn't apply or doesn't reach the precision
    private static Apcomplex[] largeArgument(Apcomplex ν, Apcomplex z, long precision)
    {
        if (!isLargeArgument(z, precision))
        {
            return null;
        }
        try
        {
            return ApcomplexAsymptoticMath.besselJY(ν, z, precision);
        }
        catch (ArithmeticException ae)
        {
            return null;
        }
    }

    private static Apcomplex evaluate(BinaryOperator<Apcomplex> function, Apcomplex ν, Apcomplex z, long precision, long loss, double maxCancelledDigits)
    {
        long extraPrecision = ApfloatHelperShim.EXTRA_PRECISION + loss;
        if (z.scale() > 0)
        {
            // The library takes twice the digits in front of the decimal point from the phase of a large argument
            extraPrecision += 2 * z.scale();
            // and its expansion for a large argument cancels about nu^2 / (2 z) nepers twice, where the order is large as well
            double order = ApcomplexMath.abs(ν).doubleValue(),
                   argument = ApcomplexMath.abs(z).doubleValue(),
                   cancelled = order * order / (argument * Math.log(z.radix()));
            if (argument > 10.0 && cancelled > 1.0)
            {
                if (!(cancelled <= maxCancelledDigits))
                {
                    throw new LossOfPrecisionException("Complete loss of accurate digits", "lossOfPrecision");
                }
                extraPrecision += (long) cancelled;
            }
        }
        try
        {
            return GuardDigitsHelper.evaluate(function, ν, z, precision, extraPrecision, 16 * extraPrecision);
        }
        catch (ArithmeticException ae)
        {
            if (z.real().signum() == 0 && z.imag().signum() == 0)
            {
                throw ae;
            }
            // The library divides by zero at an integer order, when the series of the argument
            // has more increasing terms than there are digits
            extraPrecision += Math.min(ApcomplexMath.abs(z).longValue(), MAX_ARGUMENT);
            return GuardDigitsHelper.evaluate(function, ν, z, precision, extraPrecision, 4 * extraPrecision);
        }
    }

    private static long precision(Apcomplex ν, Apcomplex z)
    {
        long precision = Math.min(ν.precision(), z.precision());
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate Bessel function to infinite precision", "bessel.infinitePrecision");
        }
        return precision;
    }
}
