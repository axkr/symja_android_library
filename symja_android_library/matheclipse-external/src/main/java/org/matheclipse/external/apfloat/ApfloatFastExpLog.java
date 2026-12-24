package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;

/**
 * The exponential function and the logarithm, for the precisions at which they are much faster
 * than <code>ApfloatMath.exp()</code> and <code>ApfloatMath.log()</code>: the exponential about
 * 40 times at 45 digits and 15 times at 400 digits. A quadrature which takes them once per sample
 * spends nearly all of its time in them.<p>
 *
 * The exponential is summed as a Taylor series, where the library solves an equation with the
 * logarithm.
 * The argument is reduced by a multiple of the logarithm of the radix (and of 2&pi;
 * <i>i</i>) and halved <i>k</i> times, and <i>e</i><sup><i>r</i></sup> - 1 is doubled
 * back <i>k</i> times with (1 + <i>y</i>)<sup>2</sup> - 1 = <i>y</i> (2 + <i>y</i>), which
 * loses no digits. The logarithm starts from its <code>double</code> value and
 * triples the correct digits with every step <i>w</i> + 2 (<i>z</i> - <i>e<sup>w</sup></i>) / (<i>z</i> + <i>e<sup>w</sup></i>).
 */

class ApfloatFastExpLog
{
    private ApfloatFastExpLog()
    {
    }

    // The library is as fast above these precisions
    private static final long MAX_PRECISION = 2000,
                              MAX_LOG_PRECISION = 500;

    // The multiple of the logarithm of the radix is a long
    private static final long MAX_SCALE = 15;

    /**
     * <i>e<sup>x</sup></i> with <code>precision</code> digits. The digits which <code>x</code> doesn't have are taken for zeros.
     */

    static Apfloat exp(Apfloat x, long precision)
        throws ApfloatRuntimeException
    {
        if (x.signum() == 0)
        {
            return ApfloatHelperShim.ONES[x.radix()];
        }
        return exp((Apcomplex) x, precision).real();
    }

    /**
     * <i>e<sup>z</sup></i> with <code>precision</code> digits. The digits which <code>z</code> doesn't have are taken for zeros.
     */

    static Apcomplex exp(Apcomplex z, long precision)
        throws ApfloatRuntimeException
    {
        int radix = z.radix();
        Apfloat x = z.real(),
                y = z.imag();
        if (x.signum() == 0 && y.signum() == 0)
        {
            return ApfloatHelperShim.ONES[radix];
        }
        // The digits in front of the decimal point are lost by the reduction of the argument
        long integerDigits = Math.max(0, Math.max(x.signum() == 0 ? 0 : x.scale(), y.signum() == 0 ? 0 : y.scale())),
             working = precision + integerDigits + 5;
        if (working > MAX_PRECISION || integerDigits > MAX_SCALE)
        {
            return ApfloatHelperShim.limitPrecision(ApcomplexMath.exp(z.precision(working)), precision);
        }
        Apint one = ApfloatHelperShim.ONES[radix],
              two = new Apint(2, radix);
        if (z.scale() < -working)
        {
            return new Apfloat(1, precision, radix);
        }
        long exponent = 0;
        x = x.precision(working);
        if (x.scale() > 0)
        {
            exponent = Math.round(x.doubleValue() / Math.log(radix));
            x = x.subtract(ApfloatMath.logRadix(working, radix).multiply(new Apint(exponent, radix)));
        }
        y = y.precision(working);
        if (y.scale() > 0)
        {
            Apfloat twoPi = ApfloatMath.pi(working, radix).multiply(two);
            y = y.subtract(twoPi.multiply(new Apint(Math.round(y.doubleValue() / (2.0 * Math.PI)), radix)));
        }
        // An argument next to zero needs fewer halvings and terms
        double bits = working * Math.log(radix) / Math.log(2.0),
               size = Math.hypot(x.doubleValue(), y.doubleValue());
        int halvings = Math.max(0, (int) (Math.sqrt(0.5 * bits) + (size > 0.0 ? Math.log(size) / Math.log(2.0) : -1000.0)));
        Apcomplex r = new Apcomplex(x, y).divide(ApfloatMath.pow(two, halvings)),
                  term = r,
                  sum = r;
        if (r.real().signum() != 0 || r.imag().signum() != 0)
        {
            long last = r.scale() - working - 1;
            for (long n = 2; ; n++)
            {
                term = term.multiply(r).divide(new Apint(n, radix));
                if (term.scale() < last || term.real().signum() == 0 && term.imag().signum() == 0)
                {
                    break;
                }
                sum = sum.add(term);
            }
            for (int i = 0; i < halvings; i++)
            {
                sum = sum.multiply(two.add(sum));
            }
        }
        Apcomplex result = ApfloatHelperShim.limitPrecision(one.add(sum), precision);
        return (exponent == 0 ? result : ApcomplexMath.scale(result, exponent));
    }

    /**
     * The principal value of log(<i>z</i>), with an error of about 10<sup>-<code>precision</code></sup> relative
     * to 1 + |log(<i>z</i>)|, and only with the digits which are correct. The digits which <code>z</code>
     * doesn't have are taken for zeros.
     */

    static Apcomplex log(Apcomplex z, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        if (z.real().signum() == 0 && z.imag().signum() == 0)
        {
            throw new ArithmeticException("Logarithm of zero");
        }
        int radix = z.radix();
        long working = precision + 5,
             scale = z.scale();
        z = z.precision(working);
        Apcomplex scaled = ApcomplexMath.scale(z, -scale);
        double re = scaled.real().doubleValue(),
               im = scaled.imag().doubleValue();
        if (working > MAX_LOG_PRECISION || scaled.real().signum() < 0 && scaled.imag().signum() != 0 && Math.abs(im) < 1.0e-300)
        {
            // The side of the branch cut is lost in a double
            return ApcomplexMath.log(z);
        }
        // -0.0 is on the lower side of the branch cut
        double argument = (z.imag().signum() == 0 ? (re < 0.0 ? Math.PI : 0.0) : Math.atan2(im, re));
        boolean real = (argument == 0.0 && z.imag().signum() == 0);
        Apfloat modulus = new Apfloat(Math.log(Math.hypot(re, im)), Apfloat.INFINITE, radix);
        Apcomplex w = (real ? modulus : new Apcomplex(modulus, new Apfloat(argument, Apfloat.INFINITE, radix)));
        Apint two = new Apint(2, radix);
        double logRadix = Math.log(radix);
        for (long digits = (long) (15.0 * Math.log(10.0) / logRadix); digits < working; )
        {
            digits = Math.min(3 * digits - 2, working);
            // The digits which are not yet correct are zeros, or the sum would only have the digits of the previous step
            w = ApfloatHelperShim.ensurePrecision(w, working);
            Apcomplex e = exp(w, digits + 3),
                      zDigits = scaled.precision(digits + 3);
            w = w.add(two.multiply(zDigits.subtract(e)).divide(zDigits.add(e)));
        }
        if (scale != 0)
        {
            w = w.add(ApfloatMath.logRadix(working, radix).multiply(new Apint(scale, radix)));
        }
        return new Apcomplex(limitScale(w.real(), precision), limitScale(w.imag(), precision));
    }

    // x without the digits below 10^-precision, if it is less than one
    private static Apfloat limitScale(Apfloat x, long precision)
    {
        if (x.signum() == 0)
        {
            return x;
        }
        long digits = precision + Math.min(0, x.scale());
        return (digits <= 0 ? ApfloatHelperShim.ZEROS[x.radix()] : ApfloatHelperShim.limitPrecision(x, digits));
    }
}
