package org.matheclipse.external.apfloat;

import java.math.RoundingMode;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;

/**
 * Rounding of a number to its precision with the digits stored beyond the precision.<p>
 *
 * An apfloat keeps the digits an operation computed beyond its precision: the precision is a
 * mark, and {@link Apfloat#precision(long)} with a smaller precision does not remove digits. The
 * <code>FixedPrecisionApfloatHelper</code> limits every result that way, so a product of two
 * numbers with 30 digits carries a few correct digits beyond the 30th, and the next operation
 * uses them like guard digits. {@link Apfloat#toString()} and {@link Apfloat#writeTo} print the
 * digits up to the precision and drop the rest: the last printed digit is cut off, not rounded.
 * For example the product of pi and e, each rounded to 30 digits, is
 * 8.53973422267356706546355086953956..., and prints as <code>8.53973422267356706546355086953</code>.<p>
 *
 * {@link #roundToPrecision(Apfloat)} rounds a number to its precision with these stored digits,
 * for printing. The number itself is left as it is: rounding the result of every operation to its
 * precision would drop the stored digits, and an evaluation of many steps would lose accuracy.
 */

public class ApfloatRounding
{
    /**
     * The count of the digits beyond the precision used for the rounding.
     */

    public static final long GUARD_DIGITS = 3;

    private ApfloatRounding()
    {
    }

    /**
     * The number rounded half to even to its precision, with up to {@link #GUARD_DIGITS} digits
     * stored beyond the precision.
     *
     * @param x The number.
     *
     * @return <code>x</code> rounded to <code>x.precision()</code> digits; <code>x</code> itself
     *         if it is zero, if its precision is infinite, or if it has no digits beyond the
     *         precision.
     *
     * @throws ApfloatRuntimeException
     */

    public static Apfloat roundToPrecision(Apfloat x)
        throws ApfloatRuntimeException
    {
        long precision = x.precision();
        if (x.signum() == 0 || precision == Apfloat.INFINITE)
        {
            return x;
        }
        // size() counts the digits up to the precision only
        Apfloat extended = x.precision(precision + GUARD_DIGITS);
        if (extended.size() <= precision)
        {
            return x;
        }
        // Nonzero digits stored beyond the guard digits put the value above a tie of the guard digits: rounding the
        // guard digits alone half to even rounded 0.1234500001 to 0.1234
        boolean sticky = (x.precision(Apfloat.INFINITE).size() > precision + GUARD_DIGITS);
        return ApfloatMath.roundToPrecision(extended, precision, sticky ? RoundingMode.HALF_UP : RoundingMode.HALF_EVEN);
    }

    /**
     * The real and imaginary part of the number rounded half to even to their precisions, with
     * {@link #roundToPrecision(Apfloat)}.
     *
     * @param z The number.
     *
     * @return <code>z</code> with both parts rounded.
     *
     * @throws ApfloatRuntimeException
     */

    public static Apcomplex roundToPrecision(Apcomplex z)
        throws ApfloatRuntimeException
    {
        if (z instanceof Apfloat)
        {
            return roundToPrecision((Apfloat) z);
        }
        Apfloat real = roundToPrecision(z.real()),
                imag = roundToPrecision(z.imag());
        return (real == z.real() && imag == z.imag() ? z : new Apcomplex(real, imag));
    }

    /**
     * The value whose decimal digits are cut off after its precision <code>p</code>: the number
     * rounded to the binary digits which hold <code>p</code> decimal digits, plus a quarter of the
     * last decimal place, so that a rounding down of the binary digits doesn't change the last
     * decimal digit of a value next to it.
     *
     * @param x The number, not negative.
     *
     * @return <code>x</code> itself if it is zero, if its precision is infinite, or if its decimal
     *         digits end before the precision.
     */

    public static Apfloat binaryDigits(Apfloat x)
    {
        final long precision = x.precision();
        if (x.signum() == 0 || precision == Apfloat.INFINITE || x.size() < precision || x.radix() != 10)
        {
            return x;
        }
        final long bits = (long) Math.ceil(precision * LOG2_10) + 1;
        final long working = precision + 15;
        final Apfloat exact = x.precision(working),
                two = new Apfloat(2, working);
        // 2^(exponent-1) <= x < 2^exponent
        long exponent = (long) Math.floor((exact.scale() - 1) * LOG2_10);
        Apfloat power = ApfloatMath.pow(two, exponent);
        while (power.compareTo(exact) <= 0)
        {
            power = power.multiply(two);
            exponent++;
        }
        final Apfloat unit = ApfloatMath.pow(two, exponent - bits),
                rounded = ApfloatMath.roundToInteger(exact.divide(unit), RoundingMode.HALF_EVEN).multiply(unit),
                quarter = ApfloatMath.scale(new Apfloat("0.25", working), exact.scale() - precision);
        return rounded.add(quarter).precision(precision);
    }

    private static final double LOG2_10 = Math.log(10.0) / Math.log(2.0);

    /** The largest relative error of a number rounded to 53 bits. */
    private static final double HALF_MACHINE_EPSILON = 0x1.0p-53;

    /**
     * A value of machine precision with the fewest digits which determine its 53 bits: 16 decimal
     * digits are not enough for every number, 18 are.
     *
     * @param value the number
     * @param machinePrecision the decimal precision of a machine number
     * @return the value itself for any other precision
     */
    public static Apfloat withMachineDigits(Apfloat value, long machinePrecision)
    {
        if (value.precision() != machinePrecision || value.signum() == 0)
        {
            return value;
        }
        final Apfloat exact = value.precision(machinePrecision + 5);
        for (int extra = 0; extra < 2; extra++)
        {
            final Apfloat rounded = roundToPrecision(value.precision(machinePrecision + extra));
            final Apfloat error = new Apfloat(rounded.toString(), machinePrecision + 5).subtract(exact);
            if (error.signum() == 0 || Math.abs(error.divide(exact).doubleValue()) <= HALF_MACHINE_EPSILON)
            {
                return rounded;
            }
        }
        return value.precision(machinePrecision + 2);
    }

    /**
     * The nearest integer.
     *
     * @param x The number.
     * @param mode The rounding of a number halfway between two integers. A number of the size up to 1/2 is rounded to zero.
     *
     * @return <code>x</code> rounded to an integer.
     *
     * @throws ApfloatRuntimeException
     */

    public static Apfloat roundToInteger(Apfloat x, RoundingMode mode)
        throws ApfloatRuntimeException
    {
        if (x.scale() > 0)
        {
            return ApfloatMath.roundToPrecision(x, x.scale(), mode);
        }
        if (ApfloatMath.abs(x).compareTo(new Apfloat("0.5")) <= 0)
        {
            return Apfloat.ZERO;
        }
        return ApfloatMath.copySign(Apfloat.ONE, x);
    }

  /** <code>z</code> with 0 for a real or imaginary part of at most the size <code>noise</code>. */
  public static Apcomplex chop(Apcomplex z, Apfloat noise) {
    final Apfloat re = z.real();
    final Apfloat im = z.imag();
    return new Apcomplex(ApfloatMath.abs(re).compareTo(noise) <= 0 ? Apfloat.ZERO : re,
        ApfloatMath.abs(im).compareTo(noise) <= 0 ? Apfloat.ZERO : im);
  }
}
