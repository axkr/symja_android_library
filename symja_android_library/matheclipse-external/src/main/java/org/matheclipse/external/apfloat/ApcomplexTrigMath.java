package org.matheclipse.external.apfloat;

import java.util.function.LongFunction;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;
import org.apfloat.InfiniteExpansionException;

/**
 * The reciprocal trigonometric and hyperbolic functions and their inverses for
 * {@link Apcomplex} arguments, which apfloat does not have: cot, sec, csc, coth, sech, csch,
 * acot, asec, acsc, acoth, asech and acsch.<p>
 *
 * An inverse function is the principal value of the inverse of the reciprocal function at
 * 1 / <i>z</i>: acot(<i>z</i>) = atan(1 / <i>z</i>), asec(<i>z</i>) = acos(1 / <i>z</i>),
 * acsc(<i>z</i>) = asin(1 / <i>z</i>), acoth(<i>z</i>) = atanh(1 / <i>z</i>),
 * asech(<i>z</i>) = acosh(1 / <i>z</i>) and acsch(<i>z</i>) = asinh(1 / <i>z</i>). On a
 * branch cut the value is the one which apfloat gives the inner function there.<p>
 *
 * An exact number has infinite precision in apfloat. The methods with a
 * <code>precision</code> argument return the result of such an argument to that precision;
 * the ones without it throw an <code>InfiniteExpansionException</code> where the result has
 * no finite expansion.
 *
 * @see ApfloatTrigMath
 * @see <a href="https://dlmf.nist.gov/4.14">DLMF 4.14</a>
 * @see <a href="https://dlmf.nist.gov/4.23">DLMF 4.23</a>
 * @see <a href="https://dlmf.nist.gov/4.28">DLMF 4.28</a>
 * @see <a href="https://dlmf.nist.gov/4.37">DLMF 4.37</a>
 */

public class ApcomplexTrigMath
{
    private ApcomplexTrigMath()
    {
    }

    /**
     * Hyperbolic sine to the given precision, also for a tiny argument.<p>
     *
     * (exp(<i>z</i>) - exp(-<i>z</i>)) / 2 cancels the leading digits for |<i>z</i>| &lt; 1, as
     * many as the argument has zeros after the decimal point; they are calculated in addition.
     *
     * @param z The argument.
     * @param precision The precision of the result.
     *
     * @return sinh(<i>z</i>)
     */

    public static Apcomplex sinh(Apcomplex z, long precision)
        throws ApfloatRuntimeException
    {
        if (precision == Apfloat.INFINITE)
        {
            return ApcomplexMath.sinh(z);
        }
        if (z.real().signum() == 0 && z.imag().signum() == 0 || -z.scale() >= precision)
        {
            // sinh(z) = z (1 + z^2/6 + ...)
            return z.precision(precision);
        }
        Apcomplex w = z.precision(ApfloatHelperShim.extendPrecision(precision + cancelledDigits(z)));
        return ApcomplexMath.sinh(w).precision(precision);
    }

    /**
     * Hyperbolic tangent to the given precision, also for a tiny argument.<p>
     *
     * The numerator of (exp(2<i>z</i>) - 1) / (exp(2<i>z</i>) + 1) cancels as many leading digits
     * as the argument has zeros after the decimal point; they are calculated in addition.
     *
     * @param z The argument.
     * @param precision The precision of the result.
     *
     * @return tanh(<i>z</i>)
     */

    public static Apcomplex tanh(Apcomplex z, long precision)
        throws ApfloatRuntimeException
    {
        if (precision == Apfloat.INFINITE)
        {
            return ApcomplexMath.tanh(z);
        }
        if (z.real().signum() == 0 && z.imag().signum() == 0 || -z.scale() >= precision)
        {
            // tanh(z) = z (1 - z^2/3 + ...)
            return z.precision(precision);
        }
        Apcomplex w = z.precision(ApfloatHelperShim.extendPrecision(precision + cancelledDigits(z)));
        return (isLarge(z.real()) ? hyperbolic(Hyperbolic.TANH, w) : ApcomplexMath.tanh(w)).precision(precision);
    }

    private static long cancelledDigits(Apcomplex z)
    {
        return Math.abs(z.scale()) + 1L;
    }

    /**
     * Cotangent, cos(<i>z</i>) / sin(<i>z</i>).
     *
     * @param z The argument.
     *
     * @return cot(<i>z</i>)
     *
     * @throws ArithmeticException If <code>z</code> is a pole of the function.
     */

    public static Apcomplex cot(Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return reciprocal(Reciprocal.COT, z);
    }

    /**
     * Secant, 1 / cos(<i>z</i>).
     *
     * @param z The argument.
     *
     * @return sec(<i>z</i>)
     *
     * @throws ArithmeticException If <code>z</code> is a zero of the denominator.
     */

    public static Apcomplex sec(Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return reciprocal(Reciprocal.SEC, z);
    }

    /**
     * Cosecant, 1 / sin(<i>z</i>).
     *
     * @param z The argument.
     *
     * @return csc(<i>z</i>)
     *
     * @throws ArithmeticException If <code>z</code> is a pole of the function.
     */

    public static Apcomplex csc(Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return reciprocal(Reciprocal.CSC, z);
    }

    /**
     * Hyperbolic cotangent, cosh(<i>z</i>) / sinh(<i>z</i>).
     *
     * @param z The argument.
     *
     * @return coth(<i>z</i>)
     *
     * @throws ArithmeticException If <code>z</code> is a pole of the function.
     */

    public static Apcomplex coth(Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return reciprocal(Reciprocal.COTH, z);
    }

    /**
     * Hyperbolic secant, 1 / cosh(<i>z</i>).
     *
     * @param z The argument.
     *
     * @return sech(<i>z</i>)
     *
     * @throws ArithmeticException If <code>z</code> is a zero of the denominator.
     */

    public static Apcomplex sech(Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return reciprocal(Reciprocal.SECH, z);
    }

    /**
     * Hyperbolic cosecant, 1 / sinh(<i>z</i>).
     *
     * @param z The argument.
     *
     * @return csch(<i>z</i>)
     *
     * @throws ArithmeticException If <code>z</code> is a pole of the function.
     */

    public static Apcomplex csch(Apcomplex z)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return reciprocal(Reciprocal.CSCH, z);
    }

    /**
     * Inverse cotangent, atan(1 / <i>z</i>).
     *
     * @param z The argument.
     *
     * @return acot(<i>z</i>)
     *
     * @throws ArithmeticException If the function is infinite at <code>z</code>.
     * @throws InfiniteExpansionException If <code>z</code> has infinite precision and the result has no finite expansion.
     */

    public static Apcomplex acot(Apcomplex z)
        throws ArithmeticException, InfiniteExpansionException, ApfloatRuntimeException
    {
        return acot(z, z.precision());
    }

    /**
     * Inverse cotangent, atan(1 / <i>z</i>), which is &pi; / 2 at zero.
     *
     * @param z The argument.
     * @param precision The precision of the result, if <code>z</code> has infinite precision.
     *
     * @return acot(<i>z</i>)
     *
     * @throws ArithmeticException If the function is infinite at <code>z</code>.
     * @throws InfiniteExpansionException If <code>z</code> and <code>precision</code> are infinite and the result has no finite expansion.
     */

    public static Apcomplex acot(Apcomplex z, long precision)
        throws ArithmeticException, InfiniteExpansionException, ApfloatRuntimeException
    {
        if (z.isZero())
        {
            return halfPi(precision, z.radix());
        }
        return ofInverse(Function.ATAN, z, precision);
    }

    /**
     * Inverse secant, acos(1 / <i>z</i>).
     *
     * @param z The argument.
     *
     * @return asec(<i>z</i>)
     *
     * @throws ArithmeticException If the function is infinite at <code>z</code>.
     * @throws InfiniteExpansionException If <code>z</code> has infinite precision and the result has no finite expansion.
     */

    public static Apcomplex asec(Apcomplex z)
        throws ArithmeticException, InfiniteExpansionException, ApfloatRuntimeException
    {
        return asec(z, z.precision());
    }

    /**
     * Inverse secant, acos(1 / <i>z</i>), which is infinite at zero.
     *
     * @param z The argument.
     * @param precision The precision of the result, if <code>z</code> has infinite precision.
     *
     * @return asec(<i>z</i>)
     *
     * @throws ArithmeticException If the function is infinite at <code>z</code>.
     * @throws InfiniteExpansionException If <code>z</code> and <code>precision</code> are infinite and the result has no finite expansion.
     */

    public static Apcomplex asec(Apcomplex z, long precision)
        throws ArithmeticException, InfiniteExpansionException, ApfloatRuntimeException
    {
        if (z.isZero())
        {
            throw new ArithmeticException("asec of zero");
        }
        return ofInverse(Function.ACOS, z, precision);
    }

    /**
     * Inverse cosecant, asin(1 / <i>z</i>).
     *
     * @param z The argument.
     *
     * @return acsc(<i>z</i>)
     *
     * @throws ArithmeticException If the function is infinite at <code>z</code>.
     * @throws InfiniteExpansionException If <code>z</code> has infinite precision and the result has no finite expansion.
     */

    public static Apcomplex acsc(Apcomplex z)
        throws ArithmeticException, InfiniteExpansionException, ApfloatRuntimeException
    {
        return acsc(z, z.precision());
    }

    /**
     * Inverse cosecant, asin(1 / <i>z</i>), which is infinite at zero.
     *
     * @param z The argument.
     * @param precision The precision of the result, if <code>z</code> has infinite precision.
     *
     * @return acsc(<i>z</i>)
     *
     * @throws ArithmeticException If the function is infinite at <code>z</code>.
     * @throws InfiniteExpansionException If <code>z</code> and <code>precision</code> are infinite and the result has no finite expansion.
     */

    public static Apcomplex acsc(Apcomplex z, long precision)
        throws ArithmeticException, InfiniteExpansionException, ApfloatRuntimeException
    {
        if (z.isZero())
        {
            throw new ArithmeticException("acsc of zero");
        }
        return ofInverse(Function.ASIN, z, precision);
    }

    /**
     * Inverse hyperbolic cotangent, atanh(1 / <i>z</i>).
     *
     * @param z The argument.
     *
     * @return acoth(<i>z</i>)
     *
     * @throws ArithmeticException If the function is infinite at <code>z</code>.
     * @throws InfiniteExpansionException If <code>z</code> has infinite precision and the result has no finite expansion.
     */

    public static Apcomplex acoth(Apcomplex z)
        throws ArithmeticException, InfiniteExpansionException, ApfloatRuntimeException
    {
        return acoth(z, z.precision());
    }

    /**
     * Inverse hyperbolic cotangent, atanh(1 / <i>z</i>), which is <i>i</i> &pi; / 2 at zero.
     *
     * @param z The argument.
     * @param precision The precision of the result, if <code>z</code> has infinite precision.
     *
     * @return acoth(<i>z</i>)
     *
     * @throws ArithmeticException If the function is infinite at <code>z</code>.
     * @throws InfiniteExpansionException If <code>z</code> and <code>precision</code> are infinite and the result has no finite expansion.
     */

    public static Apcomplex acoth(Apcomplex z, long precision)
        throws ArithmeticException, InfiniteExpansionException, ApfloatRuntimeException
    {
        if (z.isZero())
        {
            return new Apcomplex(ApfloatHelperShim.ZEROS[z.radix()], halfPi(precision, z.radix()));
        }
        return ofInverse(Function.ATANH, z, precision);
    }

    /**
     * Inverse hyperbolic secant, acosh(1 / <i>z</i>).
     *
     * @param z The argument.
     *
     * @return asech(<i>z</i>)
     *
     * @throws ArithmeticException If the function is infinite at <code>z</code>.
     * @throws InfiniteExpansionException If <code>z</code> has infinite precision and the result has no finite expansion.
     */

    public static Apcomplex asech(Apcomplex z)
        throws ArithmeticException, InfiniteExpansionException, ApfloatRuntimeException
    {
        return asech(z, z.precision());
    }

    /**
     * Inverse hyperbolic secant, acosh(1 / <i>z</i>), which is infinite at zero.
     *
     * @param z The argument.
     * @param precision The precision of the result, if <code>z</code> has infinite precision.
     *
     * @return asech(<i>z</i>)
     *
     * @throws ArithmeticException If the function is infinite at <code>z</code>.
     * @throws InfiniteExpansionException If <code>z</code> and <code>precision</code> are infinite and the result has no finite expansion.
     */

    public static Apcomplex asech(Apcomplex z, long precision)
        throws ArithmeticException, InfiniteExpansionException, ApfloatRuntimeException
    {
        if (z.isZero())
        {
            throw new ArithmeticException("asech of zero");
        }
        return ofInverse(Function.ACOSH, z, precision);
    }

    /**
     * Inverse hyperbolic cosecant, asinh(1 / <i>z</i>).
     *
     * @param z The argument.
     *
     * @return acsch(<i>z</i>)
     *
     * @throws ArithmeticException If the function is infinite at <code>z</code>.
     * @throws InfiniteExpansionException If <code>z</code> has infinite precision and the result has no finite expansion.
     */

    public static Apcomplex acsch(Apcomplex z)
        throws ArithmeticException, InfiniteExpansionException, ApfloatRuntimeException
    {
        return acsch(z, z.precision());
    }

    /**
     * Inverse hyperbolic cosecant, asinh(1 / <i>z</i>), which is infinite at zero.
     *
     * @param z The argument.
     * @param precision The precision of the result, if <code>z</code> has infinite precision.
     *
     * @return acsch(<i>z</i>)
     *
     * @throws ArithmeticException If the function is infinite at <code>z</code>.
     * @throws InfiniteExpansionException If <code>z</code> and <code>precision</code> are infinite and the result has no finite expansion.
     */

    public static Apcomplex acsch(Apcomplex z, long precision)
        throws ArithmeticException, InfiniteExpansionException, ApfloatRuntimeException
    {
        if (z.isZero())
        {
            throw new ArithmeticException("acsch of zero");
        }
        return ofInverse(Function.ASINH, z, precision);
    }

    enum Reciprocal
    {
        COT, SEC, CSC, COTH, SECH, CSCH
    }

    // The reciprocal function with the precision of the argument, whose digits are taken as the exact number they read
    static Apcomplex reciprocal(Reciprocal function, Apcomplex z)
    {
        long precision = z.precision(),
             workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        if (z.scale() > 0 && z.scale() < workingPrecision)
        {
            // The digits in front of the decimal point are none of the phase; an argument with still more of them has no phase
            workingPrecision = ApfloatHelperShim.extendPrecision(workingPrecision, z.scale());
        }
        return withLostDigits(p -> quotient(function, ApfloatHelperShim.ensurePrecision(z, p)), precision, workingPrecision);
    }

    // The function value to the precision: next to a zero, a pole or a branch point it has fewer digits than
    // the calculation, which is repeated with the ones which are missing
    static Apcomplex withLostDigits(LongFunction<Apcomplex> function, long precision, long workingPrecision)
    {
        Apcomplex value = function.apply(workingPrecision);
        if (value.precision() < precision)
        {
            value = function.apply(workingPrecision + precision - value.precision());
        }
        return ApfloatHelperShim.limitPrecision(value, precision);
    }

    private static Apcomplex quotient(Reciprocal function, Apcomplex z)
    {
        boolean real = (z.imag().signum() == 0);
        switch (function)
        {
            case COT:
                if (real)
                {
                    Apcomplex w = ApcomplexMath.exp(new Apcomplex(z.imag(), z.real()));
                    return w.real().divide(w.imag());
                }
                // cot(z) = i coth(i z), sec(z) = sech(i z), csc(z) = i csch(i z)
                return (isLarge(z.imag()) ? timesI(hyperbolic(Hyperbolic.COTH, timesI(z))) : ApcomplexMath.cos(z).divide(ApcomplexMath.sin(z)));
            case SEC:
                return (isLarge(z.imag()) ? hyperbolic(Hyperbolic.SECH, timesI(z)) : one(z).divide(ApcomplexMath.cos(z)));
            case CSC:
                return (isLarge(z.imag()) ? timesI(hyperbolic(Hyperbolic.CSCH, timesI(z))) : one(z).divide(ApcomplexMath.sin(z)));
            case COTH:
                return (isLarge(z.real()) ? hyperbolic(Hyperbolic.COTH, z) : ApcomplexMath.cosh(z).divide(ApcomplexMath.sinh(z)));
            case SECH:
                return (isLarge(z.real()) ? hyperbolic(Hyperbolic.SECH, z) : one(z).divide(ApcomplexMath.cosh(z)));
            default:
                return (isLarge(z.real()) ? hyperbolic(Hyperbolic.CSCH, z) : one(z).divide(ApcomplexMath.sinh(z)));
        }
    }

    private static Apcomplex timesI(Apcomplex z)
    {
        return new Apcomplex(z.imag().negate(), z.real());
    }

    private enum Hyperbolic
    {
        TANH, COTH, SECH, CSCH
    }

    // Away from the imaginary axis cosh and sinh are of the same size, and overflow before their quotient does
    private static boolean isLarge(Apfloat x)
    {
        return x.scale() > 0;
    }

    // With w = e^(-z) right of the imaginary axis: tanh = 1 - 2 w^2 / (1 + w^2), coth = 1 + 2 w^2 / (1 - w^2),
    // sech = 2 w / (1 + w^2), csch = 2 w / (1 - w^2)
    private static Apcomplex hyperbolic(Hyperbolic function, Apcomplex z)
    {
        boolean left = (z.real().signum() < 0);
        // Not an exact 1: the sum of that and w^2 = 10^-n would have more than n digits
        Apfloat one = new Apfloat(1, z.precision(), z.radix());
        Apcomplex w = ApcomplexMath.exp(left ? z : z.negate()),
                  w2 = w.multiply(w),
                  result;
        switch (function)
        {
            case TANH:
                result = one.subtract(w2.add(w2).divide(one.add(w2)));
                break;
            case COTH:
                result = one.add(w2.add(w2).divide(one.subtract(w2)));
                break;
            case SECH:
                // An even function
                return w.add(w).divide(one.add(w2));
            default:
                result = w.add(w).divide(one.subtract(w2));
        }
        return (left ? result.negate() : result);
    }

    enum Function
    {
        ATAN, ACOS, ASIN, ATANH, ACOSH, ASINH
    }

    // The inverse function at 1 / z, with the digits which the function loses next to its branch points
    static Apcomplex ofInverse(Function function, Apcomplex z, long precision)
    {
        long targetPrecision = z.precision();
        if (targetPrecision == Apfloat.INFINITE)
        {
            if (precision == Apfloat.INFINITE)
            {
                throw new InfiniteExpansionException("Cannot calculate inverse function to infinite precision");
            }
            targetPrecision = precision;
        }
        long resultPrecision = Math.min(targetPrecision, precision);
        return withLostDigits(p -> ofInverse(function, z, resultPrecision, p), resultPrecision, ApfloatHelperShim.extendPrecision(resultPrecision));
    }

    private static Apcomplex ofInverse(Function function, Apcomplex z, long precision, long workingPrecision)
    {
        // A part which is zero stays exact
        Apfloat x = (z.real().signum() == 0 ? z.real() : z.real().precision(workingPrecision)),
                y = (z.imag().signum() == 0 ? z.imag() : z.imag().precision(workingPrecision));
        Apcomplex w;
        if (y.signum() == 0)
        {
            // On the real axis, where the cuts are: the convention of the library for a real argument
            w = one(z).divide(x);
        }
        else
        {
            // 1 / z as conj(z) / |z|^2, part by part: a division of the complex numbers rounds a part
            // much smaller than the other one to zero, which puts a point next to a cut onto it
            Apfloat norm = x.multiply(x).add(y.multiply(y));
            w = new Apcomplex(x.signum() == 0 ? x : x.divide(norm), y.negate().divide(norm));
        }
        if (-2 * w.scale() > precision)
        {
            return ofTiny(function, w, workingPrecision);
        }
        switch (function)
        {
            case ATAN:
                return ApcomplexMath.atan(w);
            case ACOS:
                return ApcomplexMath.acos(w);
            case ASIN:
                return ApcomplexMath.asin(w);
            case ATANH:
                return ApcomplexMath.atanh(w);
            case ACOSH:
                if (y.signum() == 0 && ApfloatMath.abs(w.real()).compareTo(one(z)) < 0)
                {
                    // Between -1 and 1 the principal value is i acos(w); the library has the other sign of it left of zero
                    return new Apcomplex(ApfloatHelperShim.ZEROS[z.radix()], ApfloatMath.acos(w.real()));
                }
                return ApcomplexMath.acosh(w);
            default:
                return ApcomplexMath.asinh(w);
        }
    }

    // The first terms of the series at zero, the next one has the relative size w^2: the logarithms of
    // the library need twice the digits which a tiny w has zeros after the decimal point
    private static Apcomplex ofTiny(Function function, Apcomplex w, long precision)
    {
        if (function != Function.ACOS && function != Function.ACOSH)
        {
            return w;
        }
        // acos(w) = pi / 2 - w, and acosh(w) = +-i acos(w) with the sign of the imaginary part of w
        Apcomplex acos = halfPi(precision, w.radix()).subtract(w);
        if (function == Function.ACOS)
        {
            return acos;
        }
        return (w.imag().signum() < 0 ? timesI(acos).negate() : timesI(acos));
    }

    private static Apint one(Apcomplex z)
    {
        return ApfloatHelperShim.ONES[z.radix()];
    }

    static Apfloat halfPi(long precision, int radix)
    {
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate pi / 2 to infinite precision");
        }
        return ApfloatMath.pi(precision, radix).divide(new Apint(2, radix));
    }
}
