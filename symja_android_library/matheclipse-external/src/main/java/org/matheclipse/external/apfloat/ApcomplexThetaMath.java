package org.matheclipse.external.apfloat;

import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.InfiniteExpansionException;
import org.apfloat.LossOfPrecisionException;

/**
 * Jacobi theta functions of the nome <i>q</i>, for {@link Apcomplex} arguments.<p>
 *
 * The functions are the sums of their Fourier series, whose terms fall like
 * <i>q</i><sup><i>n</i><sup>2</sup></sup>. For a nome next to the unit circle the terms
 * cancel - &theta;<sub>4</sub>(0, 9/10) is 7 10<sup>-10</sup> - and there are many of them:
 * there the functions of &tau; = log(<i>q</i>) / (&pi; <i>i</i>) are taken to the ones of
 * &tau; - <i>n</i> and -1 / &tau;, until the nome is below 0.07.
 *
 * @see <a href="https://dlmf.nist.gov/20.2#i">DLMF 20.2(i)</a>
 * @see <a href="https://dlmf.nist.gov/20.7#viii">DLMF 20.7(viii)</a>
 */

public class ApcomplexThetaMath
{
    // The largest number of factors of an infinite product
    private static final double MAX_FACTORS = 2.0e6;

    // Most extra digits which are added for a nome near to the unit circle, or a period ratio near to the real axis
    private static final long MAX_EXTRA_PRECISION = 1000;

    // Most extra digits for the periods in the argument or the size of the parameter of the Jacobi elliptic functions
    private static final long MAX_ARGUMENT_SCALE = 10000;

    // The logarithm of the largest nome whose series is summed as it is
    private static final double LOG_DIRECT_NOME = Math.log(0.8);

    // Most extra digits for a parameter of the Jacobi amplitude near one, unless ten times the precision is more
    private static final long MAXIMUM_CLOSENESS = 1000;

    private static final long MAX_TERMS = 100000;

    // The number of digits of the largest exponent of e
    private static final long MAX_EXPONENT_SCALE = 18;

    private ApcomplexThetaMath()
    {
    }

    /**
     * Jacobi theta function &theta;<sub><i>k</i></sub>(<i>z</i>, <i>q</i>):
     * &theta;<sub>1</sub> = 2 <i>q</i><sup>1/4</sup> &sum; (-1)<sup><i>n</i></sup> <i>q</i><sup><i>n</i>(<i>n</i>+1)</sup> sin((2<i>n</i>+1)<i>z</i>),
     * &theta;<sub>2</sub> = 2 <i>q</i><sup>1/4</sup> &sum; <i>q</i><sup><i>n</i>(<i>n</i>+1)</sup> cos((2<i>n</i>+1)<i>z</i>),
     * &theta;<sub>3</sub> = 1 + 2 &sum; <i>q</i><sup><i>n</i><sup>2</sup></sup> cos(2<i>n</i> <i>z</i>) and
     * &theta;<sub>4</sub> = 1 + 2 &sum; (-1)<sup><i>n</i></sup> <i>q</i><sup><i>n</i><sup>2</sup></sup> cos(2<i>n</i> <i>z</i>),
     * with the principal value of <i>q</i><sup>1/4</sup>.
     *
     * @param k The number of the function, from 1 to 4.
     * @param z The argument.
     * @param q The nome, inside the unit circle.
     *
     * @return &theta;<sub><i>k</i></sub>(<i>z</i>, <i>q</i>), to the smaller precision of the argument and the nome.
     *
     * @throws IllegalArgumentException If <i>k</i> is not from 1 to 4.
     * @throws ArithmeticException If the nome is not inside the unit circle to its precision, or so near to it that the series cancels more digits than can be added.
     */

    public static Apcomplex ellipticTheta(int k, Apcomplex z, Apcomplex q)
        throws IllegalArgumentException, ArithmeticException, ApfloatRuntimeException
    {
        long precision = thetaPrecision(k, z, q);
        int radix = q.radix();
        if (q.isZero())
        {
            return (k <= 2 ? Apcomplex.ZERO : new Apfloat(1, precision, radix));
        }
        boolean isDirect = (CarlsonHelper.logAbs(q) <= LOG_DIRECT_NOME);
        long extraPrecision = ApfloatHelperShim.EXTRA_PRECISION / 2;
        while (true)
        {
            FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(ApfloatHelperShim.extendPrecision(precision, extraPrecision));
            long[] loss = { Math.max(0, z.scale()) };
            Apcomplex result = (isDirect ? directTheta(k, z, q, h, loss) : reducedTheta(k, z, q, h, loss));
            if (loss[0] + ApfloatHelperShim.getSmallExtraPrecision(radix) <= extraPrecision)
            {
                if (z.imag().signum() == 0 && q.imag().signum() == 0 && (k >= 3 || q.real().signum() > 0))
                {
                    // Real for a real argument, and a nome with a real fourth root
                    result = result.real();
                }
                return ApfloatHelperShim.limitPrecision(result, precision);
            }
            extraPrecision = loss[0] + ApfloatHelperShim.EXTRA_PRECISION / 2;
            if (extraPrecision > MAX_EXTRA_PRECISION + Math.max(0, z.scale()))
            {
                throw new ArithmeticException("Theta series loses " + loss[0] + " digits");
            }
        }
    }

    // The smaller precision of the argument and the nome, after a check of the number of the function and the nome
    private static long thetaPrecision(int k, Apcomplex z, Apcomplex q)
        throws IllegalArgumentException, ArithmeticException, ApfloatRuntimeException
    {
        if (k < 1 || k > 4)
        {
            throw new IllegalArgumentException("Theta function " + k);
        }
        long precision = Math.min(z.precision(), q.precision());
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate theta function to infinite precision", "theta.infinitePrecision");
        }
        Apfloat one = new Apfloat(1, precision, q.radix()),
                distance = one.subtract(ApcomplexMath.abs(q));
        // The rounded parts of a nome on the unit circle, as of exp(pi i / 3), can be the ones of a point just inside of it.
        // A real nome has no such error
        if (distance.signum() <= 0 || q.imag().signum() != 0 && distance.scale() <= 2 - precision)
        {
            throw new ArithmeticException("Nome of the theta function not inside of the unit circle");
        }
        return precision;
    }

    /**
     * Derivative &part;&theta;<sub><i>k</i></sub>(<i>z</i>, <i>q</i>) / &part;<i>z</i> of a Jacobi theta function,
     * the termwise derivative of the series of {@link #ellipticTheta(int, Apcomplex, Apcomplex)}.
     *
     * @param k The number of the function, from 1 to 4.
     * @param z The argument.
     * @param q The nome, inside the unit circle.
     *
     * @return The derivative, to the smaller precision of the argument and the nome.
     *
     * @throws IllegalArgumentException If <i>k</i> is not from 1 to 4.
     * @throws ArithmeticException If the nome is not inside the unit circle to its precision, or so near to it that the series cancels more digits than can be added.
     */

    public static Apcomplex ellipticThetaPrime(int k, Apcomplex z, Apcomplex q)
        throws IllegalArgumentException, ArithmeticException, ApfloatRuntimeException
    {
        long precision = thetaPrecision(k, z, q);
        if (q.isZero() || z.isZero() && k > 1)
        {
            // The last three functions are even
            return Apcomplex.ZERO;
        }
        long argumentScale = Math.max(0, z.scale()),
             extraPrecision = ApfloatHelperShim.EXTRA_PRECISION / 2;
        while (extraPrecision <= MAX_EXTRA_PRECISION + argumentScale)
        {
            FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(ApfloatHelperShim.extendPrecision(precision, extraPrecision));
            long[] loss = { argumentScale };
            Apcomplex result = primeSeries(k, h.valueOf(z), h.valueOf(q), h, loss);
            if (loss[0] + ApfloatHelperShim.getSmallExtraPrecision(q.radix()) <= extraPrecision)
            {
                if (z.imag().signum() == 0 && q.imag().signum() == 0 && (k >= 3 || q.real().signum() > 0))
                {
                    result = result.real();
                }
                return ApfloatHelperShim.limitPrecision(result, precision);
            }
            extraPrecision = loss[0] + ApfloatHelperShim.EXTRA_PRECISION / 2;
        }
        throw new ArithmeticException("Series of the derivative of a theta function loses too many digits");
    }

    // The sum of m q^(m^2 / 4) times cos(m z) for the first function, otherwise -sin(m z), times 2, over the odd m
    // for the first two functions and the even m for the others, with alternating signs for the first and the last one
    private static Apcomplex primeSeries(int k, Apcomplex z, Apcomplex q, FixedPrecisionApfloatHelper h, long[] loss)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long workingPrecision = h.precision();
        int radix = q.radix(),
            first = (k <= 2 ? 1 : 2);
        boolean alternating = (k == 1 || k == 4);
        Apfloat two = new Apfloat(2, workingPrecision, radix);
        // cos(m z) or sin(m z) by the recurrence with 2 cos(2 z), which keeps the digits of a small sine
        Apcomplex sine = sin(z, workingPrecision),
                  c = h.subtract(two, h.multiply(h.multiply(two, two), h.multiply(sine, sine))),
                  wave = (k == 1 ? h.cos(z) : k == 2 ? sine : sin(h.multiply(two, z), workingPrecision)),
                  previous = (k == 1 ? wave : k == 2 ? sine.negate() : ApfloatHelperShim.ZEROS[radix]),
                  q2 = h.multiply(q, q),
                  step = (first == 1 ? q2 : h.multiply(q2, q)),          // the ratio of the next power to this one
                  power = (first == 1 ? h.root(q, 4) : q),
                  sum = ApfloatHelperShim.ZEROS[radix];
        long largest = Long.MIN_VALUE;
        // The logarithms of bounds of the terms, which fall after the largest one
        double decay = CarlsonHelper.logAbs(q),
               growth = Math.abs(z.imag().doubleValue()),
               limit = -(workingPrecision + 2) * Math.log(radix),
               largestBound = Double.NEGATIVE_INFINITY;
        for (long n = 0; ; n++)
        {
            ApfloatHelperShim.checkInterrupted();
            if (n > MAX_TERMS)
            {
                throw new ArithmeticException("Theta series does not converge");
            }
            long m = 2 * n + first;
            double bound = Math.log(m) + 0.25 * m * m * decay + m * growth;
            largestBound = Math.max(largestBound, bound);
            if (bound < largestBound + limit)
            {
                break;
            }
            Apcomplex term = h.multiply(h.multiply(power, wave), new Apfloat(m, workingPrecision, radix));
            largest = Math.max(largest, scale(term));
            sum = (alternating && (n & 1) != 0 ? h.subtract(sum, term) : h.add(sum, term));
            power = h.multiply(power, step);
            step = h.multiply(step, q2);
            Apcomplex next = h.subtract(h.multiply(c, wave), previous);
            previous = wave;
            wave = next;
        }
        // Terms which cancel completely say nothing about the sum
        loss[0] += (sum.isZero() ? workingPrecision : lost(largest, sum));
        // The even m start with n = 1, whose sign is the negative one of the last function
        return h.multiply(sum, k == 2 || k == 3 ? two.negate() : two);
    }

    private static Apcomplex directTheta(int k, Apcomplex z, Apcomplex q, FixedPrecisionApfloatHelper h, long[] loss)
        throws ApfloatRuntimeException
    {
        Apcomplex sum = series(1 << k, h.valueOf(z), h.valueOf(q), h, loss)[k];
        // 2 q^(1/4) for the first two functions
        return (k <= 2 ? h.multiply(sum, h.multiply(h.root(q, 4), new Apfloat(2, h.precision(), q.radix()))) : sum);
    }

    // The theta function through the one of a nome below 0.07. The period ratio T = log(q) / (pi i) has the principal value of q^(1/4) = exp(pi i T / 4)
    private static Apcomplex reducedTheta(int k, Apcomplex z, Apcomplex q, FixedPrecisionApfloatHelper h, long[] loss)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long workingPrecision = h.precision();
        int radix = q.radix();
        Apfloat one = new Apfloat(1, workingPrecision, radix);
        Apcomplex i = new Apcomplex(Apfloat.ZERO, one),
                  πi = h.multiply(i, h.pi(radix)),
                  factor = one,
                  exponent = ApfloatHelperShim.ZEROS[radix];
        z = h.valueOf(z);
        // The functions do not change with pi, but for the sign of the first two
        Apint periods = ApfloatMath.roundToInteger(h.divide(z.real(), h.pi(radix)), RoundingMode.HALF_EVEN);
        if (periods.signum() != 0)
        {
            z = h.subtract(z, h.multiply(periods, h.pi(radix)));
            factor = (k <= 2 && isOdd(periods) ? one.negate() : one);
        }
        Apcomplex ratio = h.divide(h.log(h.valueOf(q)), πi);
        PeriodRatio reduced = new PeriodRatio(ratio, h);
        // The digits which the ratio loses with its distance from the real axis, and the exponents with their size
        loss[0] += 2 * Math.max(0, -ratio.imag().scale()) + 2 * Math.max(0, z.scale());
        long exponentScale = 0;
        int eighths = 0;        // the factor exp(pi i / 4) of the first two functions for T + 1
        for (int j = 0; j < reduced.shifts.size(); j++)
        {
            if (j > 0)
            {
                // theta(z | T) = (-i T)^(-1/2) exp(z^2 / (pi i T)) theta(z / T | -1 / T), with another i for the first function, DLMF 20.7.30 to 20.7.33
                Apcomplex t = reduced.inverted.get(j - 1);
                factor = h.divide(factor, h.sqrt(h.multiply(i.negate(), t)));
                if (!z.isZero())
                {
                    Apcomplex term = h.divide(h.multiply(z, z), h.multiply(πi, t));
                    exponentScale = Math.max(exponentScale, term.scale());
                    exponent = h.add(exponent, term);
                    z = h.divide(z, t);
                }
                if (k == 1)
                {
                    eighths += 2;
                }
                else
                {
                    k = 6 - k;
                }
            }
            int shift = reduced.shifts.get(j);
            if (k <= 2)
            {
                eighths += shift;
            }
            else if ((shift & 1) != 0)
            {
                k = 7 - k;
            }
        }
        loss[0] += exponentScale;
        if (exponentScale > MAX_EXTRA_PRECISION)
        {
            return exponent;        // to be repeated with more digits, which are too many
        }
        Apcomplex fourthRoot = h.exp(h.divide(h.multiply(πi, reduced.ratio), new Apfloat(4, workingPrecision, radix))),
                  nome = h.pow(fourthRoot, 4),
                  result = h.multiply(factor, series(1 << k, z, nome, h, loss)[k]);
        if (k <= 2)
        {
            result = h.multiply(result, h.multiply(fourthRoot, new Apfloat(2, workingPrecision, radix)));
        }
        if (eighths % 8 != 0)
        {
            result = h.multiply(result, h.exp(h.divide(h.multiply(πi, new Apfloat(eighths % 8, workingPrecision, radix)), new Apfloat(4, workingPrecision, radix))));
        }
        if (!exponent.isZero())
        {
            Apcomplex power = (exponentScale > MAX_EXPONENT_SCALE ? ApfloatHelperShim.ZEROS[radix] : h.exp(exponent));
            if (power.isZero())
            {
                throw new ArithmeticException("Theta function beyond the range of the exponents");
            }
            result = h.multiply(result, power);
        }
        return result;
    }

    static boolean isOdd(Apint n)
    {
        return n.mod(new Apint(2, n.radix())).signum() != 0;
    }

    // A period ratio T in the upper half plane, taken into the fundamental domain |Re T| <= 1/2, |T| >= 1 of the modular
    // group: the nome exp(pi i T) is below 0.07 there. T - shift, and then for every inverted point its -1 / T and the
    // next shift
    private static class PeriodRatio
    {
        public PeriodRatio(Apcomplex t, FixedPrecisionApfloatHelper h)
            throws ArithmeticException, ApfloatRuntimeException
        {
            int radix = t.radix();
            Apfloat minusOne = new Apfloat(-1, h.precision(), radix);
            Apint modulus = new Apint(24, radix);
            while (true)
            {
                ApfloatHelperShim.checkInterrupted();
                Apint shift = ApfloatMath.roundToInteger(t.real(), RoundingMode.HALF_EVEN);
                if (shift.signum() != 0)
                {
                    t = new Apcomplex(h.subtract(t.real(), shift), t.imag());
                }
                this.shifts.add(shift.mod(modulus).intValue());
                // A point just inside of the unit circle is as good, and stays there under the rounding
                if (Math.hypot(t.real().doubleValue(), t.imag().doubleValue()) >= 0.999)
                {
                    break;
                }
                this.inverted.add(t);
                t = h.divide(minusOne, t);
                if (t.imag().signum() <= 0)
                {
                    throw new ArithmeticException("Period ratio too near to the real axis");
                }
            }
            this.ratio = t;
        }

        // The digits which are lost by the reduction
        public static long loss(Apcomplex t)
        {
            return Math.max(0, t.scale()) + 2 * Math.max(0, -t.imag().scale());
        }

        public final Apcomplex ratio;
        public final List<Integer> shifts = new ArrayList<>();
        public final List<Apcomplex> inverted = new ArrayList<>();
    }

    /**
     * Jacobi elliptic functions sn(<i>u</i> | <i>m</i>), cn(<i>u</i> | <i>m</i>) and
     * dn(<i>u</i> | <i>m</i>) of the parameter <i>m</i>, as quotients of theta functions of the
     * nome <i>q</i> = <i>e</i><sup>-&pi; <i>K</i>(1 - <i>m</i>) / <i>K</i>(<i>m</i>)</sup>.
     *
     * @param u The argument.
     * @param m The parameter.
     *
     * @return sn, cn and dn, to the smaller precision of the argument and the parameter.
     *
     * @throws ArithmeticException At a pole, or for a parameter so near to 1 that the theta series cancel more digits than can be added.
     *
     * @see <a href="https://dlmf.nist.gov/22.2">DLMF 22.2</a>
     */

    public static Apcomplex[] jacobi(Apcomplex u, Apcomplex m)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = Math.min(u.precision(), m.precision());
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate Jacobi elliptic function to infinite precision", "jacobi.infinitePrecision");
        }
        int radix = (u.isZero() ? m.radix() : u.radix());
        // The periods in the argument cost the digits of the size of u sqrt(m)
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision, ApfloatHelperShim.EXTRA_PRECISION + argumentDigits(u, m));
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        Apfloat one = new Apfloat(1, workingPrecision, radix);
        u = h.valueOf(u);
        m = h.valueOf(m);
        Apcomplex sn,
                  cn,
                  dn;
        if (m.isZero())
        {
            sn = h.sin(u);
            cn = h.cos(u);
            dn = one;
        }
        else if (m.equals(one))
        {
            sn = h.tanh(u);
            cn = h.divide(one, h.cosh(u));
            dn = cn;
        }
        else
        {
            Apcomplex[] functions = jacobiByThetas(u, m, h);
            sn = functions[0];
            cn = functions[1];
            dn = functions[2];
            if (m.imag().signum() == 0 && (u.real().signum() == 0 || u.imag().signum() == 0))
            {
                // Real, but for an imaginary sn on the imaginary axis
                sn = (u.imag().signum() == 0 ? sn.real() : new Apcomplex(Apfloat.ZERO, sn.imag()));
                cn = cn.real();
                dn = dn.real();
            }
        }
        return new Apcomplex[] { ApfloatHelperShim.limitPrecision(sn, precision), ApfloatHelperShim.limitPrecision(cn, precision), ApfloatHelperShim.limitPrecision(dn, precision) };
    }

    // The digits of z sqrt(e) before the radix point, where e is the largest of the numbers and one
    static long argumentDigits(Apcomplex z, Apcomplex... numbers)
        throws LossOfPrecisionException
    {
        long scale = 0;
        for (Apcomplex number : numbers)
        {
            scale = Math.max(scale, number.scale());
        }
        long digits = Math.max(0, z.scale() + (scale + 1) / 2);
        if (digits > MAX_ARGUMENT_SCALE)
        {
            throw new LossOfPrecisionException("Complete loss of accurate digits", "lossOfPrecision");
        }
        return digits;
    }

    // sn = theta3 theta1(v) / (theta2 theta4(v)), cn = theta4 theta2(v) / (theta2 theta4(v)) and dn = theta4 theta3(v) / (theta3 theta4(v))
    // with v = pi u / (2 K(m)). The thetas are the ones of the reduced period ratio, whose factors cancel in the quotients
    private static Apcomplex[] jacobiByThetas(Apcomplex u, Apcomplex m, FixedPrecisionApfloatHelper h)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long workingPrecision = h.precision();
        int radix = u.radix();
        Apfloat one = new Apfloat(1, workingPrecision, radix),
                two = new Apfloat(2, workingPrecision, radix),
                pi = h.pi(radix);
        Apcomplex i = new Apcomplex(Apfloat.ZERO, one),
                  k = ApcomplexEllipticMath.ellipticK(m),
                  v = h.divide(h.multiply(pi, u), h.multiply(two, k));
        PeriodRatio reduced = new PeriodRatio(h.divide(h.multiply(i, ApcomplexEllipticMath.ellipticKComplement(m)), k), h);
        // The functions which take the places of theta2, theta3 and theta4, and the power of i of sn
        int i2 = 2,
            i3 = 3,
            i4 = 4,
            quarters = 0;
        for (int j = 0; j < reduced.shifts.size(); j++)
        {
            if (j > 0)
            {
                v = h.divide(v, reduced.inverted.get(j - 1));
                quarters++;
                i2 = 6 - i2;
                i3 = 6 - i3;
                i4 = 6 - i4;
            }
            int shift = reduced.shifts.get(j);
            if (i3 == 2)
            {
                quarters += shift;
            }
            if ((shift & 1) != 0)
            {
                i2 = (i2 == 2 ? 2 : 7 - i2);
                i3 = (i3 == 2 ? 2 : 7 - i3);
                i4 = (i4 == 2 ? 2 : 7 - i4);
            }
        }
        // v without the periods next to it, pi and pi T, which change some signs only
        Apfloat πImag = h.multiply(pi, reduced.ratio.imag());
        Apint n = ApfloatMath.roundToInteger(h.divide(v.imag(), πImag), RoundingMode.HALF_EVEN);
        if (n.signum() != 0)
        {
            v = h.subtract(v, h.multiply(h.multiply(pi, n), reduced.ratio));
        }
        Apint l = ApfloatMath.roundToInteger(h.divide(v.real(), pi), RoundingMode.HALF_EVEN);
        if (l.signum() != 0)
        {
            v = h.subtract(v, h.multiply(pi, l));
        }
        boolean[] negated = new boolean[5];
        for (int j = 1; j <= 4; j++)
        {
            negated[j] = (isOdd(l) && j <= 2) ^ (isOdd(n) && (j == 1 || j == 4));
        }
        Apcomplex fourthRoot = null,
                  nome;
        if (i3 == 2)
        {
            // sn has the factor q^(1/4) of theta2 and theta1 in the numerator
            fourthRoot = h.exp(h.divide(h.multiply(h.multiply(i, pi), reduced.ratio), new Apfloat(4, workingPrecision, radix)));
            nome = h.pow(fourthRoot, 4);
        }
        else
        {
            nome = h.exp(h.multiply(h.multiply(i, pi), reduced.ratio));
        }
        Apcomplex[] constants = series(7 << 2, ApfloatHelperShim.ZEROS[radix], nome, h, new long[1]),
                    values = series(15 << 1, v, nome, h, new long[1]);
        Apcomplex denominator = values[i4],
                  sn = h.divide(h.multiply(constants[i3], values[1]), h.multiply(constants[i2], denominator)),
                  cn = h.divide(h.multiply(constants[i4], values[i2]), h.multiply(constants[i2], denominator)),
                  dn = h.divide(h.multiply(constants[i4], values[i3]), h.multiply(constants[i3], denominator));
        if (i3 == 2)
        {
            sn = h.multiply(sn, h.multiply(new Apfloat(4, workingPrecision, radix), h.multiply(fourthRoot, fourthRoot)));
        }
        if ((quarters & 1) != 0)
        {
            sn = h.multiply(sn, i);
        }
        return new Apcomplex[] { negated[1] ^ negated[i4] ^ ((quarters & 2) != 0) ? sn.negate() : sn,
                                 negated[i2] ^ negated[i4] ? cn.negate() : cn,
                                 negated[i3] ^ negated[i4] ? dn.negate() : dn };
    }

    /**
     * Inverse of the Jacobi elliptic function <code>pq(u, m)</code>, where <code>p</code> and <code>q</code>
     * are two different letters of <code>s, c, d, n</code>: a value <code>u</code> with
     * <code>pq(u, m) = x</code>, which is given by the symmetric integral of the first kind.<p>
     *
     * The inverses of <code>sn, sc, sd</code> are odd functions of <code>x</code>. For
     * <code>cn, cd</code> the integral is the value in the right half plane, and
     * <code>2 K(m)</code> minus the value at <code>-x</code> is the one in the left half plane;
     * for <code>dn</code> it is the value at <code>-x</code> shifted by <code>2 i K(1 - m)</code>,
     * with an imaginary part in <code>(-2 K(1 - m), 2 K(1 - m)]</code> for a real
     * <code>0 &lt; m &lt; 1</code>. The inverse of one of the reciprocal functions
     * <code>ns, cs, ds, nc, dc, nd</code> is the inverse of the function at <code>1 / x</code>.<p>
     *
     * On the branch cuts the value is the limit from one side:
     * on the real axis above 1 the functions are continuous from above. That is not the side of
     * the inverse sine, which the inverse of <code>sn</code> is for <code>m = 0</code>.
     *
     * @param p The numerator letter of the function.
     * @param q The denominator letter of the function.
     * @param x The value of the function.
     * @param m The parameter.
     *
     * @return The argument <code>u</code> of the function.
     *
     * @exception ArithmeticException If the integral diverges, or <code>x</code> is zero for a reciprocal function.
     *
     * @see <a href="https://dlmf.nist.gov/19.25#v">DLMF 19.25(v)</a>
     */

    public static Apcomplex inverseJacobi(char p, char q, Apcomplex x, Apcomplex m)
        throws ArithmeticException, ApfloatRuntimeException
    {
        if (p == q || "scdn".indexOf(p) < 0 || "scdn".indexOf(q) < 0)
        {
            throw new IllegalArgumentException("No Jacobi elliptic function " + p + q);
        }
        long precision = Math.min(x.precision(), m.precision());
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate inverse Jacobi elliptic function to infinite precision", "jacobi.infinitePrecision");
        }
        int radix = (x.isZero() ? m.radix() : x.radix());
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        Apfloat one = new Apfloat(1, workingPrecision, radix);
        x = ApfloatHelperShim.ensurePrecision(x, workingPrecision);
        m = ApfloatHelperShim.ensurePrecision(m, workingPrecision);
        Apcomplex result;
        if (p == 's' || (p == 'c' && q != 's') || (p == 'd' && q == 'n'))
        {
            result = inverseJacobi(p, q, x, m, h, one);
        }
        else
        {
            if (x.isZero())
            {
                throw new ArithmeticException("Inverse of a reciprocal Jacobi elliptic function of zero");
            }
            result = inverseJacobi(q, p, h.divide(one, x), m, h, one);
        }
        return ApfloatHelperShim.limitPrecision(result, precision);
    }

    // The inverse of one of sn, sc, sd, cn, cd, dn
    private static Apcomplex inverseJacobi(char p, char q, Apcomplex x, Apcomplex m, FixedPrecisionApfloatHelper h, Apfloat one)
    {
        boolean real = (x.imag().signum() == 0);
        if (p == 's')
        {
            // odd; beyond 1 on the real axis the limit from above for a positive x
            return (real && ApfloatMath.abs(x.real()).compareTo(one) > 0 ? mirror(p, q, x, m, h, one) : integral(p, q, x, m, h, one));
        }
        Apfloat two = h.add(one, one);
        if (x.real().signum() < 0)
        {
            if (p == 'd')
            {
                // dn(u + 2 i K') = -dn(u), with the sign which the inverse hyperbolic secant has: that is the function for m = 1.
                // As that function, this one is continuous from below on the negative real axis: below -1 that is the value at -x from above
                boolean above = (real && x.real().negate().compareTo(one) > 0);
                // the value at -x is the integral, the limit from below on (0, Sqrt(1 - m)), not the upper value which dn takes there
                Apcomplex positive = (above ? mirror(p, q, x.negate(), m, h, one) : real ? integral(p, q, x.negate(), m, h, one) : inverseJacobi(p, q, x.negate(), m, h, one)),
                          shift = h.multiply(new Apcomplex(Apfloat.ZERO, two), ApcomplexEllipticMath.ellipticKComplement(m));
                return (x.imag().signum() > 0 ? h.subtract(positive, shift) : h.add(positive, shift));
            }
            // cn(2 K - u) = -cn(u) and cd(2 K - u) = -cd(u); on the real axis this is the limit from above with the value at -x from below
            Apcomplex positive = (real ? integral(p, q, x.negate(), m, h, one) : inverseJacobi(p, q, x.negate(), m, h, one));
            return h.subtract(h.multiply(two, ApcomplexEllipticMath.ellipticK(m)), positive);
        }
        if (x.real().signum() == 0 && x.imag().signum() < 0)
        {
            // x^2 is on the cut of the integral, where its value is the limit from the right half plane for the upper imaginary axis only: with the mirror image it is that limit here too
            return inverseJacobi(p, q, x.conj(), m.conj(), h, one).conj();
        }
        if (real && x.real().compareTo(one) > 0)
        {
            return mirror(p, q, x, m, h, one);
        }
        Apcomplex value = integral(p, q, x, m, h, one);
        if (p == 'd' && real && m.imag().signum() == 0 && m.real().signum() > 0 && m.real().compareTo(one) < 0 && value.imag().signum() < 0)
        {
            // dn between 0 and Sqrt(1 - m): both K(m) +- i y are inverses, the value is the one in the upper half plane
            return value.conj();
        }
        return value;
    }

    // The integral gives the limit from below on the real axis above 1: its mirror image is the limit from above
    private static Apcomplex mirror(char p, char q, Apcomplex x, Apcomplex m, FixedPrecisionApfloatHelper h, Apfloat one)
    {
        return integral(p, q, x, m.conj(), h, one).conj();
    }

    private static Apcomplex integral(char p, char q, Apcomplex x, Apcomplex m, FixedPrecisionApfloatHelper h, Apfloat one)
    {
        Apcomplex x2 = h.multiply(x, x);
        if (p == 's')
        {
            // DLMF 19.25.33
            char[] others = others(q, 's');
            return h.multiply(x, ApcomplexEllipticMath.carlsonRF(one, sum(h, one, h.multiply(delta(h, others[0], q, m, one), x2)), sum(h, one, h.multiply(delta(h, others[1], q, m, one), x2))));
        }
        // DLMF 19.25.34
        Apcomplex numerator = h.subtract(one, x2);
        if (numerator.isZero())
        {
            return Apcomplex.ZERO;
        }
        char[] others = others(p, q);
        char r = (others[0] == 's' ? others[1] : others[0]);
        Apcomplex w = h.divide(numerator, delta(h, q, p, m, one));
        return h.multiply(h.sqrt(w), ApcomplexEllipticMath.carlsonRF(x2, one, sum(h, one, h.multiply(delta(h, r, q, m, one), w))));
    }

    // The two letters of c, d, n, s, in this order, which are neither a nor b
    private static char[] others(char a, char b)
    {
        char[] result = new char[2];
        int i = 0;
        for (char letter : new char[] { 'c', 'd', 'n', 's' })
        {
            if (letter != a && letter != b && i < 2)
            {
                result[i++] = letter;
            }
        }
        return result;
    }

    // ps^2 - qs^2, which does not depend on the argument: DLMF 19.25.28 and 19.25.29
    private static Apcomplex delta(FixedPrecisionApfloatHelper h, char p, char q, Apcomplex m, Apfloat one)
    {
        return h.subtract(level(p, m, one), level(q, m, one));
    }

    private static Apcomplex level(char letter, Apcomplex m, Apfloat one)
    {
        switch (letter)
        {
            case 'c':
                return one.negate();
            case 'd':
                return m.negate();
            default:
                return Apcomplex.ZERO;
        }
    }

    // A sum which may have an exact zero as a term
    private static Apcomplex sum(FixedPrecisionApfloatHelper h, Apcomplex a, Apcomplex b)
    {
        return (a.isZero() ? b : b.isZero() ? a : h.add(a, b));
    }

    /**
     * Jacobi amplitude <code>am(u, m)</code> for real <code>u</code> and real <code>m &ne; 1</code>.
     * For <code>m &lt; 1</code> it is the continuous function of <code>u</code> with
     * <code>sin(am(u, m)) = sn(u, m)</code> and <code>am(0, m) = 0</code>. For <code>m &gt; 1</code>,
     * where <code>sn(u, m)</code> stays between <code>&plusmn;1/&radic;m</code>, it is the angle
     * <code>arcsin(sn(|u|, m))</code> taken in <code>[0, 2&pi;)</code> plus <code>2&pi;</code> for
     * every full real period <code>4 K(1/m)/&radic;m</code> of <code>sn</code> in <code>|u|</code>,
     * odd in <code>u</code>.
     *
     * @param u The argument.
     * @param m The parameter.
     *
     * @return The amplitude.
     *
     * @exception ArithmeticException If <code>m</code> is one.
     *
     * @see <a href="https://dlmf.nist.gov/22.16#i">DLMF 22.16(i)</a>
     */

    public static Apfloat jacobiAmplitude(Apfloat u, Apfloat m)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = Math.min(u.precision(), m.precision());
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate Jacobi amplitude to infinite precision", "jacobi.infinitePrecision");
        }
        int compareToOne = m.compareTo(Apfloat.ONE);
        if (compareToOne == 0)
        {
            throw new ArithmeticException("Jacobi amplitude of the parameter one");
        }
        if (compareToOne > 0)
        {
            return jacobiAmplitudeAboveOne(u, m, precision);
        }
        // the multiple of pi costs the digits of the size of the result
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision, Math.max(0, u.scale()) + ApfloatHelperShim.EXTRA_PRECISION);
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        u = ApfloatHelperShim.ensurePrecision(u, workingPrecision);
        m = ApfloatHelperShim.ensurePrecision(m, workingPrecision);
        Apfloat period = h.multiply(new Apfloat(2, workingPrecision, u.radix()), ApcomplexEllipticMath.ellipticK(m).real()),
                half = new Apfloat("0.5", workingPrecision, u.radix()),
                n = h.floor(h.add(h.divide(u, period), half)),
                rest = h.subtract(u, h.multiply(period, n));
        Apfloat amplitude = Apfloat.ZERO;
        if (rest.signum() != 0)
        {
            // the angle from sn and cn keeps its digits where sn is near +-1
            Apcomplex[] functions = jacobi(rest, m);
            amplitude = h.atan2(functions[0].real(), functions[1].real());
        }
        if (n.signum() != 0)
        {
            amplitude = h.add(amplitude, h.multiply(n, h.pi()));
        }
        return ApfloatHelperShim.limitPrecision(amplitude, precision);
    }

    // The amplitude for m > 1 through sn(u, m) = sn(sqrt(m) u, 1/m) / sqrt(m)
    private static Apfloat jacobiAmplitudeAboveOne(Apfloat u, Apfloat m, long precision)
        throws ApfloatRuntimeException
    {
        if (u.signum() == 0)
        {
            return Apfloat.ZERO;
        }
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision, Math.max(0, u.scale()) + ApfloatHelperShim.EXTRA_PRECISION);
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        Apfloat t = ApfloatHelperShim.ensurePrecision(ApfloatMath.abs(u), workingPrecision);
        m = ApfloatHelperShim.ensurePrecision(m, workingPrecision);
        Apfloat k = h.sqrt(m),
                reciprocal = h.divide(new Apfloat(1, workingPrecision, u.radix()), m),
                w = h.multiply(k, t),
                period = h.multiply(new Apfloat(4, workingPrecision, u.radix()), ApcomplexEllipticMath.ellipticK(reciprocal).real()),
                n = h.floor(h.divide(w, period)),
                rest = h.subtract(w, h.multiply(period, n));
        Apfloat sn = (rest.signum() == 0 ? Apfloat.ZERO : h.divide(jacobi(rest, reciprocal)[0].real(), k));
        Apfloat twoPi = h.multiply(new Apfloat(2, workingPrecision, u.radix()), h.pi());
        Apfloat amplitude = (sn.signum() == 0 ? Apfloat.ZERO : h.asin(sn));
        if (amplitude.signum() < 0)
        {
            amplitude = h.add(amplitude, twoPi);
        }
        if (n.signum() != 0)
        {
            amplitude = h.add(amplitude, h.multiply(n, twoPi));
        }
        amplitude = ApfloatHelperShim.limitPrecision(amplitude, precision);
        return (u.signum() < 0 ? amplitude.negate() : amplitude);
    }

    /**
     * Jacobi amplitude <code>am(u, m)</code> for a complex argument or parameter, <code>m &ne; 1</code>.
     * The value has <code>sin(am) = sn(u, m)</code> and <code>cos(am) = cn(u, m)</code> and keeps the
     * branch of the nearby real parameter:
     * <ul>
     * <li>for <code>Re(m) &gt; 1</code>, with <code>&phi; = am(&radic;m u, 1/m)</code>, the angle with
     * the sine <code>sin(&phi;)/&radic;m</code> plus <code>2&pi;</code> times the nearest integer of
     * <code>Re(&phi;)/(2&pi;)</code>, odd in <code>u</code>;</li>
     * <li>for any other <code>m</code>, the angle whose real part is nearest to <code>&pi; &alpha;</code>,
     * where <code>u = &alpha; 2K + &beta; 2iK'</code> with real <code>&alpha;</code>, <code>&beta;</code>
     * in the period lattice, <code>K = K(m)</code>, <code>iK' = i K(1 - m)</code>, and
     * <code>iK' = K + i K(1/(1 - m))/&radic;(1 - m)</code> for a real <code>m &lt; 0</code>.</li>
     * </ul>
     *
     * @param u The argument.
     * @param m The parameter.
     *
     * @return The amplitude.
     *
     * @exception ArithmeticException If <code>m</code> is one, or closer to one than
     *            <code>10<sup>-k</sup></code> with <code>k</code> the larger of 1000 and ten times
     *            the precision.
     */

    public static Apcomplex jacobiAmplitude(Apcomplex u, Apcomplex m)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = Math.min(u.precision(), m.precision());
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate Jacobi amplitude to infinite precision", "jacobi.infinitePrecision");
        }
        if (m.imag().signum() == 0 && m.real().compareTo(Apfloat.ONE) == 0)
        {
            throw new ArithmeticException("Jacobi amplitude of the parameter one");
        }
        if (u.isZero())
        {
            return Apfloat.ZERO;
        }
        long size = Math.max(0, Math.max(u.scale(), m.scale()));
        // a parameter near one needs the digits that tell m and 1/m from one
        Apcomplex fromOne = m.subtract(Apcomplex.ONE);
        long distance = Math.max(fromOne.real().signum() == 0 ? Long.MIN_VALUE : fromOne.real().scale(),
                                 fromOne.imag().signum() == 0 ? Long.MIN_VALUE : fromOne.imag().scale());
        long closeness = Math.max(0, -distance);
        if (closeness > Math.max(MAXIMUM_CLOSENESS, 10 * precision))
        {
            throw new ArithmeticException("Jacobi amplitude of a parameter too close to one");
        }
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision, size + closeness + ApfloatHelperShim.EXTRA_PRECISION);
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        u = ApfloatHelperShim.ensurePrecision(u, workingPrecision);
        m = ApfloatHelperShim.ensurePrecision(m, workingPrecision);
        return ApfloatHelperShim.limitPrecision(complexAmplitude(u, m, h), precision);
    }

    private static Apcomplex complexAmplitude(Apcomplex u, Apcomplex m, FixedPrecisionApfloatHelper h)
        throws ApfloatRuntimeException
    {
        long workingPrecision = h.precision();
        int radix = u.radix();
        Apfloat one = new Apfloat(1, workingPrecision, radix),
                two = new Apfloat(2, workingPrecision, radix),
                half = new Apfloat("0.5", workingPrecision, radix);
        if (m.real().compareTo(Apfloat.ONE) > 0)
        {
            int sign = u.real().signum();
            if (sign < 0 || (sign == 0 && u.imag().signum() < 0))
            {
                return complexAmplitude(u.negate(), m, h).negate();
            }
            Apcomplex reciprocal = h.divide(one, m);
            if (reciprocal.imag().signum() == 0 && reciprocal.real().compareTo(one) == 0)
            {
                throw new ArithmeticException("Jacobi amplitude of a parameter which is one to the working precision");
            }
            Apcomplex k = h.sqrt(m),
                      outer = complexAmplitude(h.multiply(u, k), reciprocal, h);
            Apfloat twoPi = h.multiply(two, h.pi()),
                    turns = h.floor(h.add(h.divide(outer.real(), twoPi), half));
            // cn(u, m) = dn(sqrt(m) u, 1/m)
            Apcomplex cn = jacobi(h.multiply(u, k), reciprocal)[2];
            Apcomplex amplitude = amplitudeOf(h.divide(h.sin(outer), k), cn, h);
            return (turns.signum() == 0 ? amplitude : h.add(amplitude, h.multiply(turns, twoPi)));
        }
        int realSign = u.real().signum();
        if (realSign < 0 || (realSign == 0 && u.imag().signum() < 0))
        {
            // odd in u, which also settles the ties between pi and -pi on the imaginary axis
            return complexAmplitude(u.negate(), m, h).negate();
        }
        Apcomplex twoK = h.multiply(two, ApcomplexEllipticMath.ellipticK(m));
        Apfloat n = h.floor(h.add(h.divide(u, twoK).real(), half));
        Apcomplex rest = h.subtract(u, h.multiply(twoK, n));
        // the amplitude is the angle whose sine and cosine are sn and cn: a shift by an imaginary
        // period may flip both
        Apcomplex amplitude;
        if (rest.isZero())
        {
            amplitude = Apfloat.ZERO;
        }
        else
        {
            Apcomplex[] snCn = jacobi(rest, m);
            amplitude = amplitudeOf(snCn[0], snCn[1], h);
        }
        if (n.signum() != 0)
        {
            amplitude = h.add(amplitude, h.multiply(n, h.pi()));
        }
        // the branch whose real part is nearest to pi times the coordinate of u along 2 K
        Apfloat twoPi = h.multiply(two, h.pi()),
                alpha = latticeCoordinate(u, m, twoK, h),
                turns = h.floor(h.add(h.divide(h.subtract(h.multiply(h.pi(), alpha), amplitude.real()), twoPi), half));
        return (turns.signum() == 0 ? amplitude : h.add(amplitude, h.multiply(turns, twoPi)));
    }

    // The real coordinate alpha of u = alpha 2K + beta 2iK' in the period lattice, K = K(m), iK' = i K(1 - m).
    // For a real m < 0 the period is iK' = K + i P with P = K(1/(1 - m))/sqrt(1 - m), the limit from Im(m) > 0
    // (K(1 - m) has its cut there, below it the period is -K + i P); for a real m >= 0 it is imaginary and
    // alpha = Re(u)/(2K).
    private static Apfloat latticeCoordinate(Apcomplex u, Apcomplex m, Apcomplex twoK, FixedPrecisionApfloatHelper h)
        throws ApfloatRuntimeException
    {
        long workingPrecision = h.precision();
        int radix = u.radix();
        Apfloat one = new Apfloat(1, workingPrecision, radix),
                two = new Apfloat(2, workingPrecision, radix);
        if (m.imag().signum() == 0)
        {
            Apfloat alpha = h.divide(u.real(), twoK.real());
            if (m.real().signum() >= 0 || u.imag().signum() == 0)
            {
                return alpha;
            }
            Apfloat complement = h.subtract(one, m.real()),
                    twoP = h.divide(h.multiply(two, h.ellipticK(h.divide(one, complement)).real()), h.sqrt(complement));
            return h.subtract(alpha, h.divide(u.imag(), twoP));
        }
        Apcomplex twoIKp = h.multiply(new Apcomplex(Apfloat.ZERO, two), ApcomplexEllipticMath.ellipticKComplement(m));
        Apfloat det = h.subtract(h.multiply(twoK.real(), twoIKp.imag()), h.multiply(twoK.imag(), twoIKp.real()));
        return h.divide(h.subtract(h.multiply(u.real(), twoIKp.imag()), h.multiply(u.imag(), twoIKp.real())), det);
    }

    // The angle with the sine sn and the cosine cn whose real part is in (-pi, pi]: -i log(cn + i sn),
    // which unlike the arcsin of sn keeps its digits where sn is near +-1
    private static Apcomplex amplitudeOf(Apcomplex sn, Apcomplex cn, FixedPrecisionApfloatHelper h)
        throws ApfloatRuntimeException
    {
        Apcomplex i = new Apcomplex(Apfloat.ZERO, new Apfloat(1, h.precision(), cn.radix()));
        return h.multiply(i.negate(), h.log(h.add(cn, h.multiply(i, sn))));
    }

    /**
     * The q-Pochhammer symbol <code>(a; q)<sub>&infin;</sub></code>, the infinite product of
     * <code>1 - a q<sup>k</sup></code> for <code>k = 0, 1, ...</code>.
     *
     * @param a The argument.
     * @param q The base, with <code>|q| &lt; 1</code>.
     *
     * @return The product.
     *
     * @exception ArithmeticException If <code>|q| &ge; 1</code>, or so close to one that the product needs too many factors.
     *
     * @see <a href="https://dlmf.nist.gov/17.2#E4">DLMF 17.2.4</a>
     */

    public static Apcomplex qPochhammer(Apcomplex a, Apcomplex q)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = Math.min(a.precision(), q.precision());
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate q-Pochhammer symbol to infinite precision", "qPochhammer.infinitePrecision");
        }
        int radix = (a.isZero() ? q.radix() : a.radix());
        if (a.isZero())
        {
            return new Apfloat(1, precision, radix);
        }
        double size = Math.hypot(q.real().doubleValue(), q.imag().doubleValue());
        if (!(size < 1.0))
        {
            throw new ArithmeticException("q-Pochhammer symbol of a base outside of the unit disk");
        }
        // the factors are 1 - a q^k until a q^k is below the precision
        double digits = precision * Math.log(radix) + Math.max(0, a.scale()) * Math.log(radix);
        double factors = (size == 0.0 ? 1.0 : digits / -Math.log(size)) + 2.0;
        if (factors > MAX_FACTORS)
        {
            throw new ArithmeticException("q-Pochhammer symbol of a base too close to the unit circle");
        }
        // each factor may lose a part of a digit
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision, ApfloatHelperShim.EXTRA_PRECISION + (long) Math.ceil(Math.log10(factors)) + Math.max(0, a.scale()));
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        Apfloat one = new Apfloat(1, workingPrecision, radix);
        a = ApfloatHelperShim.ensurePrecision(a, workingPrecision);
        q = ApfloatHelperShim.ensurePrecision(q, workingPrecision);
        Apcomplex product = one,
                  term = a;
        for (long k = 0; k < (long) factors; k++)
        {
            ApfloatHelperShim.checkInterrupted();
            if (term.isZero() || term.scale() < -workingPrecision)
            {
                break;
            }
            Apcomplex factor = h.subtract(one, term);
            if (factor.isZero())
            {
                return Apcomplex.ZERO;
            }
            product = h.multiply(product, factor);
            term = h.multiply(term, q);
        }
        return ApfloatHelperShim.limitPrecision(product, precision);
    }

    /**
     * The nome <code>q(m) = exp(-&pi; K(1 - m) / K(m))</code> of the parameter <code>m</code>.
     *
     * @param m The parameter.
     *
     * @return The nome.
     *
     * @exception ArithmeticException If <code>m</code> is zero or one.
     *
     * @see <a href="https://dlmf.nist.gov/22.2#E1">DLMF 22.2.1</a>
     */

    public static Apcomplex ellipticNomeQ(Apcomplex m)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = m.precision();
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate nome to infinite precision", "nome.infinitePrecision");
        }
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        m = ApfloatHelperShim.ensurePrecision(m, workingPrecision);
        Apcomplex result = h.exp(h.divide(h.multiply(h.pi(m.radix()), ApcomplexEllipticMath.ellipticKComplement(m)), ApcomplexEllipticMath.ellipticK(m)).negate());
        // Real up to the branch cut from 1 to infinity
        boolean isReal = (m.imag().signum() == 0 && m.real().compareTo(Apfloat.ONE) < 0);
        return ApfloatHelperShim.limitPrecision(isReal ? result.real() : result, precision);
    }

    /**
     * The modular lambda function <code>&lambda;(&tau;) = &theta;<sub>2</sub><sup>4</sup>(0, q) / &theta;<sub>3</sub><sup>4</sup>(0, q)</code>
     * with <code>q = exp(i &pi; &tau;)</code>.
     *
     * @param τ The argument, in the upper half plane.
     *
     * @return <code>&lambda;(&tau;)</code>
     *
     * @exception ArithmeticException If the argument is not in the upper half plane, or too near to the real axis.
     *
     * @see <a href="https://dlmf.nist.gov/23.15#E6">DLMF 23.15.6</a>
     */

    public static Apcomplex modularLambda(Apcomplex τ)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = τ.precision();
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate modular lambda to infinite precision", "lambda.infinitePrecision");
        }
        if (τ.imag().signum() <= 0)
        {
            throw new ArithmeticException("Modular lambda outside of the upper half plane");
        }
        FixedPrecisionApfloatHelper h = arithmetic(τ, precision);
        PeriodRatio reduced = new PeriodRatio(h.valueOf(τ), h);
        // The fourth powers of theta2, theta3 and theta4 change places, up to a sign and a factor of all of them.
        // The place of theta2 is the one with the factor 16 q of the fourth power of its series
        int i2 = 2,
            i3 = 3;
        boolean negated = false;
        for (int j = 0; j < reduced.shifts.size(); j++)
        {
            if (j > 0)
            {
                i2 = 6 - i2;
                i3 = 6 - i3;
            }
            if ((reduced.shifts.get(j) & 1) != 0)
            {
                negated ^= (i2 == 2 || i3 == 2);
                i2 = (i2 == 2 ? 2 : 7 - i2);
                i3 = (i3 == 2 ? 2 : 7 - i3);
            }
        }
        Apcomplex nome = nome(reduced.ratio, h);
        Apcomplex[] thetas = series(1 << i2 | 1 << i3, ApfloatHelperShim.ZEROS[τ.radix()], nome, h, new long[1]);
        Apcomplex result = h.pow(h.divide(thetas[i2], thetas[i3]), 4),
                  factor = h.multiply(nome, new Apfloat(16, h.precision(), τ.radix()));
        result = (i2 == 2 ? h.multiply(result, factor) : i3 == 2 ? h.divide(result, factor) : result);
        return ApfloatHelperShim.limitPrecision(negated ? result.negate() : result, precision);
    }

    // The arithmetic with the digits which the reduction of the period ratio T loses
    static FixedPrecisionApfloatHelper arithmetic(Apcomplex t, long precision)
        throws ArithmeticException
    {
        long loss = PeriodRatio.loss(t);
        if (loss > MAX_EXTRA_PRECISION + Math.max(0, t.scale()))
        {
            throw new ArithmeticException("Period ratio too near to the real axis");
        }
        return new FixedPrecisionApfloatHelper(ApfloatHelperShim.extendPrecision(precision, ApfloatHelperShim.EXTRA_PRECISION + loss));
    }

    // exp(pi i T)
    private static Apcomplex nome(Apcomplex t, FixedPrecisionApfloatHelper h)
        throws ApfloatRuntimeException
    {
        return h.exp(h.multiply(new Apcomplex(Apfloat.ZERO, h.pi(t.radix())), t));
    }

    /**
     * The Dedekind eta function <code>&eta;(&tau;) = exp(i &pi; &tau; / 12) (q; q)<sub>&infin;</sub></code>
     * with <code>q = exp(2 i &pi; &tau;)</code>, from its value in the fundamental domain of the modular group.
     *
     * @param τ The argument, in the upper half plane.
     *
     * @return <code>&eta;(&tau;)</code>
     *
     * @exception ArithmeticException If the argument is not in the upper half plane, or too near to the real axis.
     *
     * @see <a href="https://dlmf.nist.gov/23.15#E9">DLMF 23.15.9</a>
     */

    public static Apcomplex dedekindEta(Apcomplex τ)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = τ.precision();
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate Dedekind eta to infinite precision", "eta.infinitePrecision");
        }
        if (τ.imag().signum() <= 0)
        {
            throw new ArithmeticException("Dedekind eta outside of the upper half plane");
        }
        FixedPrecisionApfloatHelper h = arithmetic(τ, precision);
        PeriodRatio reduced = new PeriodRatio(h.valueOf(τ), h);
        int radix = τ.radix(),
            shift = 0;
        for (int n : reduced.shifts)
        {
            shift += n;
        }
        Apfloat one = new Apfloat(1, h.precision(), radix);
        Apcomplex i = new Apcomplex(Apfloat.ZERO, one),
                  root = one;
        // eta(T) = eta(T - n) exp(i pi n / 12) and eta(T) = eta(-1 / T) / sqrt(-i T)
        for (Apcomplex t : reduced.inverted)
        {
            root = h.multiply(root, h.sqrt(h.multiply(i.negate(), t)));
        }
        Apcomplex angle = h.multiply(h.multiply(i, h.pi(radix)), h.add(reduced.ratio, new Apfloat(shift % 24, h.precision(), radix))),
                  q = nome(h.multiply(reduced.ratio, new Apfloat(2, h.precision(), radix)), h),
                  result = h.multiply(h.exp(h.divide(angle, new Apfloat(12, h.precision(), radix))), qPochhammer(q, q));
        return ApfloatHelperShim.limitPrecision(h.divide(result, root), precision);
    }

    /**
     * Klein's absolute invariant <i>J</i>(&tau;) = (1 + 256 <i>f</i>)<sup>3</sup> / (1728 <i>f</i>) with
     * <i>f</i> = (&eta;(2 &tau;) / &eta;(&tau;))<sup>24</sup>, which is <i>q</i> times the 24th power of the product
     * of 1 + <i>q</i><sup><i>n</i></sup> for <i>n</i> = 1, 2, ..., where
     * <i>q</i> = <i>e</i><sup>2 <i>i</i>&pi;&tau;</sup>.<p>
     *
     * The invariant does not change with &tau; + 1 and -1 / &tau;, by which &tau; is moved into the
     * fundamental domain: <i>q</i> is below 0.005 there, whatever it was.
     *
     * @param τ The argument, in the upper half plane.
     *
     * @return <i>J</i>(&tau;), to the precision of the argument.
     *
     * @throws ArithmeticException If the argument is not in the upper half plane.
     *
     * @see <a href="https://dlmf.nist.gov/23.15#E7">DLMF 23.15.7</a>, the invariant
     * @see <a href="https://dlmf.nist.gov/23.15#E9">DLMF 23.15.9</a>, the function &eta;
     */

    public static Apcomplex kleinInvariantJ(Apcomplex τ)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = τ.precision();
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate Klein invariant to infinite precision", "kleinJ.infinitePrecision");
        }
        if (τ.imag().signum() <= 0)
        {
            throw new ArithmeticException("Klein invariant outside of the upper half plane");
        }
        int radix = τ.radix();
        Apcomplex previous = null;
        // Next to its zeros and to the point where it is 1 the invariant is a difference: with more digits until it settles
        for (long extraPrecision = ApfloatHelperShim.EXTRA_PRECISION; extraPrecision <= 16 * ApfloatHelperShim.EXTRA_PRECISION; extraPrecision *= 2)
        {
            long workingPrecision = precision + extraPrecision;
            FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
            Apfloat one = new Apfloat(1, workingPrecision, radix);
            Apcomplex q = nome(h.multiply(new PeriodRatio(h.valueOf(τ), h).ratio, new Apfloat(2, workingPrecision, radix)), h),
                      f = h.multiply(q, h.pow(qPochhammer(q.negate(), q), 24)),
                      cube = h.pow(h.add(one, h.multiply(f, new Apfloat(256, workingPrecision, radix))), 3),
                      result = h.divide(cube, h.multiply(f, new Apfloat(1728, workingPrecision, radix)));
            if (previous != null && GuardDigitsHelper.agree(previous, result, precision))
            {
                // Real over 0 and 1/2, where q is real
                boolean isReal = τ.real().multiply(new Apfloat(2, Apfloat.INFINITE, radix)).isInteger();
                return ApfloatHelperShim.limitPrecision(isReal ? result.real() : result, precision);
            }
            previous = result;
        }
        throw new LossOfPrecisionException("Complete loss of accurate digits");
    }

    // The sums of the theta functions, at their numbers in the array, whose bits are set in the mask:
    // sin((2n+1) z) (-1)^n q^(n(n+1)) and cos((2n+1) z) q^(n(n+1)) without the factor 2 q^(1/4), and all of theta3 and theta4.
    // The largest number of digits which one of them loses is added to the loss
    private static Apcomplex[] series(int mask, Apcomplex z, Apcomplex q, FixedPrecisionApfloatHelper h, long[] loss)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long workingPrecision = h.precision();
        int radix = q.radix();
        Apfloat one = new Apfloat(1, workingPrecision, radix),
                two = new Apfloat(2, workingPrecision, radix);
        Apcomplex zero = ApfloatHelperShim.ZEROS[radix];
        boolean isConstant = z.isZero(),
                withSine = ((mask & 1 << 1) != 0 && !isConstant),
                withCosine = ((mask & 1 << 2) != 0),
                withEven = ((mask & (1 << 3 | 1 << 4)) != 0);
        // The sines and cosines of the multiples of z by their recurrence with 2 cos(2 z), which keeps the digits of small sines and cosines
        Apcomplex sine = (withSine ? sin(z, workingPrecision) : zero),
                  cosine = (!withCosine || isConstant ? one : h.cos(z)),
                  c = (isConstant ? two : withSine ? h.subtract(two, h.multiply(h.multiply(two, two), h.multiply(sine, sine)))
                                                   : withCosine ? h.subtract(h.multiply(h.multiply(two, two), h.multiply(cosine, cosine)), two)
                                                                : h.multiply(two, h.cos(h.multiply(two, z)))),
                  even = one,
                  previousSine = sine.negate(),
                  previousCosine = cosine,
                  previousEven = h.divide(c, two),
                  square = one,                     // q^(n^2)
                  power = one;                      // q^n
        // The sums over the even and the odd indices n
        Apcomplex[] sines = { zero, zero },
                    cosines = { zero, zero },
                    evens = { withEven ? h.divide(one, two) : zero, zero };
        long largestSine = Long.MIN_VALUE,
             largestCosine = Long.MIN_VALUE,
             largestEven = 1;
        // The logarithms of |q| and of the growth of the cosines
        double decay = CarlsonHelper.logAbs(q),
               growth = Math.abs(z.imag().doubleValue()),
               limit = -(workingPrecision + 2) * Math.log(radix),
               largest = growth;
        for (long n = 0; ; n++)
        {
            ApfloatHelperShim.checkInterrupted();
            if (n > MAX_TERMS)
            {
                throw new ArithmeticException("Theta series does not converge");
            }
            int parity = (int) (n & 1);
            if (n > 0)
            {
                power = h.multiply(power, q);
                square = h.multiply(square, power);             // q^(n^2 - n + n)
                // a bound of the terms from here on, which fall after their largest one
                double bound = n * n * decay + (2 * n + 1) * growth;
                largest = Math.max(largest, bound);
                if (bound < largest + limit || square.isZero())
                {
                    break;
                }
                if (withEven)
                {
                    if (!isConstant)
                    {
                        Apcomplex next = h.subtract(h.multiply(c, even), previousEven);
                        previousEven = even;
                        even = next;
                    }
                    Apcomplex term = h.multiply(square, even);
                    largestEven = Math.max(largestEven, scale(term));
                    evens[parity] = h.add(evens[parity], term);
                }
                if (!isConstant)
                {
                    if (withSine)
                    {
                        Apcomplex next = h.subtract(h.multiply(c, sine), previousSine);
                        previousSine = sine;
                        sine = next;
                    }
                    if (withCosine)
                    {
                        Apcomplex next = h.subtract(h.multiply(c, cosine), previousCosine);
                        previousCosine = cosine;
                        cosine = next;
                    }
                }
            }
            Apcomplex product = (withSine || withCosine ? h.multiply(square, power) : null);        // q^(n^2 + n)
            if (withSine)
            {
                Apcomplex term = h.multiply(product, sine);
                largestSine = Math.max(largestSine, scale(term));
                sines[parity] = h.add(sines[parity], term);
            }
            if (withCosine)
            {
                Apcomplex term = h.multiply(product, cosine);
                largestCosine = Math.max(largestCosine, scale(term));
                cosines[parity] = h.add(cosines[parity], term);
            }
            square = (product == null ? h.multiply(square, power) : product);
        }
        Apcomplex[] result = new Apcomplex[5];
        long lost = 0;
        if ((mask & 1 << 1) != 0)
        {
            result[1] = (withSine ? h.subtract(sines[0], sines[1]) : zero);
            lost = lost(largestSine, result[1]);
        }
        if (withCosine)
        {
            result[2] = h.add(cosines[0], cosines[1]);
            lost = Math.max(lost, lost(largestCosine, result[2]));
        }
        if ((mask & 1 << 3) != 0)
        {
            result[3] = h.multiply(two, h.add(evens[0], evens[1]));
            lost = Math.max(lost, lost(largestEven, result[3]));
        }
        if ((mask & 1 << 4) != 0)
        {
            result[4] = h.multiply(two, h.subtract(evens[0], evens[1]));
            lost = Math.max(lost, lost(largestEven, result[4]));
        }
        loss[0] += lost;
        return result;
    }

    // The sine with all digits also of a small argument, whose exponential function is a number next to one
    static Apcomplex sin(Apcomplex z, long precision)
        throws ApfloatRuntimeException
    {
        long small = Math.max(0, -z.scale());
        if (2 * small > precision)
        {
            return ApfloatHelperShim.limitPrecision(z, precision);
        }
        return ApfloatHelperShim.limitPrecision(ApcomplexMath.sin(ApfloatHelperShim.ensurePrecision(z, precision + small)), precision);
    }

    private static long scale(Apcomplex term)
    {
        return (term.isZero() ? Long.MIN_VALUE : term.scale());
    }

    private static long lost(long largest, Apcomplex sum)
    {
        return (sum.isZero() || largest == Long.MIN_VALUE ? 0 : Math.max(0, largest - sum.scale()));
    }
}
