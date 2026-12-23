package org.matheclipse.external.apfloat;

import static org.matheclipse.external.apfloat.ApfloatNumbers.isZero;

import java.util.function.LongFunction;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;
import org.apfloat.Aprational;
import org.apfloat.LossOfPrecisionException;

/**
 * Orthogonal polynomials of an integer degree with {@link Apcomplex} arguments, evaluated with the
 * three term recurrence relation in the degree.<p>
 *
 * The explicit sums and the hypergeometric series of these polynomials have alternating terms
 * which are much larger than the result for a large degree: <i>P<sub>1000</sub>(3/10)</i> is about
 * 0.03 while its terms reach 10<sup>450</sup>. The recurrence relation takes <i>n</i> steps
 * without such a cancellation and loses only a few digits, which the guard digits cover. Next to
 * a zero of the polynomial the last value is much smaller than the one before, and for parameters
 * at which the recurrence relation is not known to be stable two evaluations must agree: the
 * recurrence is run again with the digits which are missing.
 */

public class ApcomplexOrthogonalPolynomialMath
{
    // digits more than asked for, in addition to the digits of the degree
    private static final long GUARD_DIGITS = 10;

    // The most digits which are added for a value next to a zero or an unstable recurrence
    private static final long MAX_EXTRA_DIGITS = 5000;

    // A value which is exactly zero with this many extra digits is taken for zero
    private static final long ZERO_EXTRA_DIGITS = 500;

    private ApcomplexOrthogonalPolynomialMath()
    {
    }

    // A value which is calculated with a recurrence relation, and the digits which its last step has cancelled
    private static final class Value
    {
        final Apcomplex value;
        final long lostDigits;

        // The last two values of the recurrence
        Value(Apcomplex previous, Apcomplex current)
        {
            this(current, isZero(previous) || isZero(current) ? 0 : previous.scale() - current.scale());
        }

        private Value(Apcomplex value, long lostDigits)
        {
            this.value = value;
            this.lostDigits = lostDigits;
        }

        // The factor has the working precision
        Value multiply(Apcomplex factor)
        {
            return new Value(this.value.multiply(factor), this.lostDigits);
        }
    }

    // The value of the function of the working precision, which is increased until the value has the precision. For a recurrence which is not stable two values must agree
    private static Apcomplex evaluate(long degree, long precision, boolean stable, LongFunction<Value> function)
        throws ApfloatRuntimeException
    {
        long guardDigits = GUARD_DIGITS + Long.toString(degree).length(),
             extraDigits = guardDigits;
        Apcomplex previous = null;
        while (extraDigits <= MAX_EXTRA_DIGITS)
        {
            Value value = function.apply(precision + extraDigits);
            if (isZero(value.value))
            {
                // All the digits have cancelled, or the value is zero
                if (extraDigits > ZERO_EXTRA_DIGITS)
                {
                    return value.value;
                }
                previous = null;
                extraDigits *= 2;
            }
            else if (!stable)
            {
                if (previous != null && GuardDigitsHelper.agree(previous, value.value, precision))
                {
                    return value.value.precision(precision);
                }
                previous = value.value;
                extraDigits *= 2;
            }
            else if (value.lostDigits <= extraDigits - guardDigits + GUARD_DIGITS / 3)
            {
                return value.value.precision(precision);
            }
            else
            {
                extraDigits = guardDigits + value.lostDigits;
            }
        }
        throw new LossOfPrecisionException("Complete loss of accurate digits");
    }

    /**
     * Gegenbauer polynomial <i>C<sub>n</sub><sup>(λ)</sup>(z)</i> of a non-negative integer degree.
     *
     * @param n The degree.
     * @param λ The parameter.
     * @param z The argument.
     * @param precision The precision of the result.
     *
     * @return <i>C<sub>n</sub><sup>(λ)</sup>(z)</i>
     *
     * @throws ArithmeticException If <code>n</code> is negative.
     */

    public static Apcomplex gegenbauerC(long n, Apcomplex λ, Apcomplex z, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        if (n < 0)
        {
            throw new ArithmeticException("Negative degree");
        }
        if (n == 0)
        {
            return one();
        }
        if (isZero(λ) || isZero(z) && (n & 1) == 1)
        {
            return Apcomplex.ZERO;
        }
        return evaluate(n, precision, λ.imag().signum() == 0 && λ.real().signum() > 0, work -> gegenbauerRecurrence(n, λ, z, work));
    }

    private static Value gegenbauerRecurrence(long n, Apcomplex λ, Apcomplex z, long work)
    {
        Apcomplex previous = one();
        if (n == 0)
        {
            return new Value(previous, previous);
        }
        Apcomplex l = λ.precision(work);
        Apcomplex x = z.precision(work);
        Apcomplex current = l.multiply(x).multiply(new Apint(2));
        for (long k = 2; k <= n; k++)
        {
            checkInterrupted(k);
            // k*C(k) == 2*(k+λ-1)*z*C(k-1) - (k+2*λ-2)*C(k-2)
            Apcomplex a = l.add(new Apint(k - 1)).multiply(x).multiply(new Apint(2));
            Apcomplex b = l.multiply(new Apint(2)).add(new Apint(k - 2));
            Apcomplex next = a.multiply(current).subtract(b.multiply(previous)).divide(new Apint(k));
            previous = current;
            // apfloat counts the digits cancelled in the subtraction as lost, though the
            // recurrence is stable: keep the working precision
            current = next.precision(work);
        }
        return new Value(previous, current);
    }

    /**
     * Chebyshev polynomial of the first kind <i>T<sub>n</sub>(z)</i> of an integer degree,
     * <i>T<sub>-n</sub> == T<sub>n</sub></i>.
     *
     * @param n The degree.
     * @param z The argument.
     * @param precision The precision of the result.
     *
     * @return <i>T<sub>n</sub>(z)</i>
     */

    public static Apcomplex chebyshevT(long n, Apcomplex z, long precision)
        throws ApfloatRuntimeException
    {
        long degree = Math.abs(n);
        if (degree == 0)
        {
            return one();
        }
        if (isZero(z) && (degree & 1) == 1)
        {
            return Apcomplex.ZERO;
        }
        return evaluate(degree, precision, true, work -> chebyshevDoubling(degree, z, work + Long.toString(degree).length()));
    }

    // T(2k) == 2*T(k)^2 - 1 and T(2k+1) == 2*T(k)*T(k+1) - z take a step for each bit of the degree. An error grows with the square of the degree
    private static Value chebyshevDoubling(long degree, Apcomplex z, long work)
    {
        Apint one = one();
        Apint two = new Apint(2);
        Apcomplex x = z.precision(work);
        // T(k) and T(k+1) for the leading bits k of the degree
        Apcomplex t0 = one;
        Apcomplex t1 = x;
        for (int bit = 63 - Long.numberOfLeadingZeros(degree); bit >= 0; bit--)
        {
            // apfloat counts the digits cancelled in the subtraction as lost, though they are not more than the ones the error bound allows for
            Apcomplex odd = two.multiply(t0).multiply(t1).subtract(x).precision(work);
            if (((degree >>> bit) & 1) == 0)
            {
                t0 = two.multiply(t0).multiply(t0).subtract(one).precision(work);
                t1 = odd;
            }
            else
            {
                t1 = two.multiply(t1).multiply(t1).subtract(one).precision(work);
                t0 = odd;
            }
        }
        // The error is relative to 1, as T(n)^2 + (1-z^2)*U(n-1)^2 == 1
        return new Value(one, t0);
    }

    /**
     * Jacobi polynomial <i>P<sub>n</sub><sup>(a,b)</sup>(z)</i> of a non-negative integer degree.
     *
     * @param n The degree.
     * @param a The first parameter.
     * @param b The second parameter.
     * @param z The argument.
     * @param precision The precision of the result.
     *
     * @return <i>P<sub>n</sub><sup>(a,b)</sup>(z)</i>
     *
     * @throws ArithmeticException If <code>n</code> is negative or a coefficient of the recurrence relation is zero, as for <code>a+b</code> a negative integer.
     */

    public static Apcomplex jacobiP(long n, Apcomplex a, Apcomplex b, Apcomplex z, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        if (n < 0)
        {
            throw new ArithmeticException("Negative degree");
        }
        if (n == 0)
        {
            return one();
        }
        return evaluate(n, precision, isAboveMinusOne(a) && isAboveMinusOne(b), work -> jacobiRecurrence(n, a, b, z, work));
    }

    // Is a real and greater than -1? The polynomials are orthogonal then, and the recurrence relation is stable
    private static boolean isAboveMinusOne(Apcomplex a)
    {
        return a.imag().signum() == 0 && a.real().compareTo(new Apint(-1)) > 0;
    }

    private static Value jacobiRecurrence(long n, Apcomplex a, Apcomplex b, Apcomplex z, long work)
    {
        long ℓ = negativeInteger(a);
        if (0 < ℓ && ℓ <= n)
        {
            // P(n,-l,b,z) == Binomial(n+b,l)/Binomial(n,l)*((z-1)/2)^l*P(n-l,l,b,z): the recurrence
            // relation meets a zero coefficient for a+b a negative integer
            Apcomplex factor = ApcomplexMath.pow(z.subtract(one()).precision(work).divide(new Apint(2)), ℓ);
            for (long i = 0; i < ℓ; i++)
            {
                factor = factor.multiply(b.precision(work).add(new Apint(n - i))).divide(new Apint(n - i));
            }
            return jacobiRecurrence(n - ℓ, new Apint(ℓ), b, z, work).multiply(factor);
        }
        long m = negativeInteger(b);
        if (0 < m && m <= n)
        {
            // P(n,a,b,z) == (-1)^n*P(n,b,a,-z)
            return jacobiRecurrence(n, b, a, z.negate(), work).multiply(new Apint((n & 1) == 1 ? -1 : 1));
        }
        Apcomplex previous = one();
        if (n == 0)
        {
            return new Value(previous, previous);
        }
        Apcomplex x = z.precision(work);
        Apcomplex α = a.precision(work);
        Apcomplex β = b.precision(work);
        Apcomplex αβ = α.add(β);
        Apint two = new Apint(2);
        // P(1) == (a+1) + (a+b+2)*(z-1)/2
        Apcomplex current = α.add(one()).add(αβ.add(two).multiply(x.subtract(one())).divide(two));
        Apcomplex differenceOfSquares = α.multiply(α).subtract(β.multiply(β));
        for (long k = 2; k <= n; k++)
        {
            // 2k(k+a+b)(2k+a+b-2)*P(k) ==
            // (2k+a+b-1)*((2k+a+b)(2k+a+b-2)*z + a^2-b^2)*P(k-1) - 2(k+a-1)(k+b-1)(2k+a+b)*P(k-2)
            checkInterrupted(k);
            Apcomplex c = αβ.add(new Apint(2 * k));
            Apcomplex cMinus2 = c.subtract(two);
            Apcomplex denominator = new Apint(2 * k).multiply(αβ.add(new Apint(k))).multiply(cMinus2);
            if (denominator.real().signum() == 0 && denominator.imag().signum() == 0)
            {
                throw new ArithmeticException("Degenerate recurrence relation");
            }
            Apcomplex first = c.subtract(one()).multiply(c.multiply(cMinus2).multiply(x).add(differenceOfSquares));
            Apcomplex second = two.multiply(α.add(new Apint(k - 1))).multiply(β.add(new Apint(k - 1))).multiply(c);
            Apcomplex next = first.multiply(current).subtract(second.multiply(previous)).divide(denominator);
            previous = current;
            // apfloat counts the digits cancelled in the subtraction as lost, though the
            // recurrence is stable: keep the working precision
            current = next.precision(work);
        }
        return new Value(previous, current);
    }

    /**
     * Legendre polynomial <i>P<sub>n</sub>(z)</i> of an integer degree. A negative degree is the one of
     * <i>P<sub>-n-1</sub>(z) == P<sub>n</sub>(z)</i>.
     *
     * @param n The degree.
     * @param z The argument.
     * @param precision The precision of the result.
     *
     * @return <i>P<sub>n</sub>(z)</i>
     */

    public static Apcomplex legendreP(long n, Apcomplex z, long precision)
        throws ApfloatRuntimeException
    {
        long degree = (n < 0 ? -n - 1 : n);
        if (degree == 0)
        {
            return one();
        }
        if (isZero(z) && (degree & 1) == 1)
        {
            return Apcomplex.ZERO;
        }
        return evaluate(degree, precision, true, work -> legendreRecurrence(degree, z.precision(work), one(), z.precision(work), work));
    }

    /**
     * The Legendre function of degree <code>n &gt;= 1</code> with the recurrence relation
     * <code>(k+1)*F(k+1) == (2k+1)*z*F(k) - k*F(k-1)</code> from <code>F(0)</code> and <code>F(1)</code>,
     * which <i>P<sub>n</sub></i> and <i>Q<sub>n</sub></i> share.
     */

    private static Value legendreRecurrence(long n, Apcomplex x, Apcomplex f0, Apcomplex f1, long work)
    {
        Apcomplex previous = f0;
        Apcomplex current = f1;
        for (long k = 1; k < n; k++)
        {
            checkInterrupted(k);
            Apcomplex next = new Apint(2 * k + 1).multiply(x).multiply(current).subtract(new Apint(k).multiply(previous)).divide(new Apint(k + 1));
            previous = current;
            // apfloat counts the digits cancelled in the subtraction as lost, though the
            // recurrence is stable: keep the working precision
            current = next.precision(work);
        }
        return new Value(previous, current);
    }

    /**
     * Associated Legendre function <i>P<sub>n</sub><sup>m</sup>(z)</i> of integer degree and order,
     * <code>(-1)^m*w(z)*D(LegendreP(n,z),{z,m})</code> with the factor <code>w(z)</code> of the type:
     * <code>(1-z^2)^(m/2)</code> for type 1, <code>(1+z)^(m/2)*(1-z)^(m/2)</code> for type 2,
     * <code>(1-z)^m*(1+z)^(m/2)/(z-1)^(m/2)</code> for type 3. The <i>m</i>-th derivative of
     * <i>P<sub>n</sub></i> is <code>(2m-1)!!*GegenbauerC(n-m,m+1/2,z)</code>. A negative order
     * takes the factor <code>(-1)^m*(n-m)!/(n+m)!</code> of the positive one.
     *
     * @param n The degree.
     * @param m The order.
     * @param type The type 1, 2 or 3.
     * @param z The argument.
     * @param precision The precision of the result.
     *
     * @return <i>P<sub>n</sub><sup>m</sup>(z)</i>
     *
     * @throws ArithmeticException If the type factor is not defined, as at <code>z == 1</code> for type 3.
     */

    public static Apcomplex legendreP(long n, long m, int type, Apcomplex z, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long degree = (n < 0 ? -n - 1 : n);
        long order = Math.abs(m);
        if (order > degree)
        {
            return Apcomplex.ZERO;
        }
        // P^-m = (-1)^m (n-m)!/(n+m)! P^m for the types 1 and 2, and without the (-1)^m for type 3, whose factor already changes its sign with m
        boolean negate = (order & 1) == 1 && !(m < 0 && type != 3);
        Aprational λ = new Aprational(new Apint(2 * order + 1), new Apint(2));
        return evaluate(degree, precision, true, work ->
        {
            Apcomplex factor = typeFactor(type, order, z, work).multiply(doubleFactorial(2 * order - 1, work));
            if (m < 0)
            {
                factor = factor.multiply(factorialRatio(degree - order, degree + order, work));
            }
            return gegenbauerRecurrence(degree - order, λ, z, work).multiply(negate ? factor.negate() : factor);
        });
    }

    /**
     * Legendre function of the second kind <i>Q<sub>n</sub>(z)</i> of a non-negative integer degree,
     * with the recurrence relation of <i>P<sub>n</sub></i> from <code>Q(0) == L/2</code> and
     * <code>Q(1) == z*Q(0)-1</code>, where <code>L</code> is <code>Log(1+z)-Log(1-z)</code> for type 2
     * and <code>Log(1+z)-Log(z-1)</code> for type 3.<p>
     *
     * The forward recurrence is stable for <i>z</i> on the cut <i>(-1, 1)</i>; away from it <i>Q<sub>n</sub></i>
     * is the minimal solution, smaller than <i>P<sub>n</sub></i> by about |<i>z</i> + &radic;(<i>z</i><sup>2</sup> - 1)|<sup>2<i>n</i></sup>,
     * and the recurrence is run with that many more digits, and the ones which the difference of the two logarithms cancels.
     *
     * @param n The degree.
     * @param type The type 2 or 3.
     * @param z The argument.
     * @param precision The precision of the result.
     *
     * @return <i>Q<sub>n</sub>(z)</i>
     *
     * @throws ArithmeticException If <code>n</code> is negative or <code>z</code> is 1 or -1.
     */

    public static Apcomplex legendreQ(long n, int type, Apcomplex z, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        if (n < 0)
        {
            throw new ArithmeticException("Negative degree");
        }
        long minimalSolutionDigits = minimalSolutionDigits(n, z);
        return evaluate(n, precision, true, digits -> legendreQRecurrence(n, type, z, digits + minimalSolutionDigits));
    }

    private static Value legendreQRecurrence(long n, int type, Apcomplex z, long work)
    {
        Apcomplex x = z.precision(work);
        Apcomplex logTerm = ApcomplexMath.log(one().add(z).precision(work)).subtract(ApcomplexMath.log((type == 3 ? z.subtract(one()) : one().subtract(z)).precision(work)));
        Apcomplex previous = logTerm.divide(new Apint(2));
        if (n == 0)
        {
            return new Value(previous, previous);
        }
        return legendreRecurrence(n, x, previous, x.multiply(previous).subtract(one()).precision(work), work);
    }

    /**
     * Spherical harmonic <i>Y<sub>l</sub><sup>m</sup>(θ, φ)</i> of integer degree and order,
     * <code>Sqrt((2l+1)/(4Pi)*(l-m)!/(l+m)!)*LegendreP(l,m,Cos(θ))*Exp(I*m*φ)</code>.
     * A negative degree is the one of <i>Y<sub>-l-1</sub><sup>m</sup> == Y<sub>l</sub><sup>m</sup></i>.
     *
     * @param l The degree.
     * @param m The order.
     * @param θ The polar angle.
     * @param φ The azimuthal angle.
     * @param precision The precision of the result.
     *
     * @return <i>Y<sub>l</sub><sup>m</sup>(θ, φ)</i>
     */

    public static Apcomplex sphericalHarmonicY(long l, long m, Apcomplex θ, Apcomplex φ, long precision)
        throws ApfloatRuntimeException
    {
        long degree = (l < 0 ? -l - 1 : l);
        if (Math.abs(m) > degree)
        {
            return Apcomplex.ZERO;
        }
        // P_l^m(cos θ) with the factor sin(θ)^m, the analytic function of θ; the type 1 factor (1 - cos^2 θ)^(m/2) is |sin θ|^m for a real θ
        // and changes the sign for θ outside of [0, π].
        // The factors (-1)^m (l-m)!/(l+m)! of P_l^-m and Sqrt((l+m)!/(l-m)!) of the norm leave the value of the order |m| without its (-1)^m
        long order = Math.abs(m);
        Aprational λ = new Aprational(new Apint(2 * order + 1), new Apint(2));
        return evaluate(degree, precision, true, work ->
        {
            Apcomplex t = θ.precision(work);
            Apfloat norm = factorialRatio(degree - order, degree + order, work).multiply(new Apint(2 * degree + 1)).divide(ApfloatMath.pi(work).multiply(new Apint(4)));
            Apcomplex phase = ApcomplexMath.exp(Apcomplex.I.multiply(new Apint(m)).multiply(φ.precision(work))),
                      factor = ApfloatMath.sqrt(norm).multiply(doubleFactorial(2 * order - 1, work)).multiply(phase);
            if (order > 0)
            {
                factor = factor.multiply(ApcomplexMath.pow(sin(θ, work), order));
            }
            return gegenbauerRecurrence(degree - order, λ, ApcomplexMath.cos(t), work).multiply(m > 0 && (order & 1) == 1 ? factor.negate() : factor);
        });
    }

    // sin(z) with the precision, also next to a multiple of π
    private static Apcomplex sin(Apcomplex z, long precision)
    {
        Apcomplex result = ApcomplexMath.sin(z.precision(precision));
        if (!isZero(z) && result.precision() < precision)
        {
            result = ApcomplexMath.sin(z.precision(2 * precision - result.precision() + 5));
        }
        return result;
    }

    /**
     * Zernike radial polynomial <i>R<sub>n</sub><sup>m</sup>(r)</i> for <code>0 &lt;= m &lt;= n</code>,
     * <code>(-1)^k*r^m*JacobiP(k,m,0,1-2r^2)</code> with <code>k == (n-m)/2</code>, and 0 for an odd
     * <code>n-m</code>.
     *
     * @param n The degree.
     * @param m The order.
     * @param r The argument.
     * @param precision The precision of the result.
     *
     * @return <i>R<sub>n</sub><sup>m</sup>(r)</i>
     *
     * @throws ArithmeticException If not <code>0 &lt;= m &lt;= n</code>.
     */

    public static Apcomplex zernikeR(long n, long m, Apcomplex r, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        if (m < 0 || m > n)
        {
            throw new ArithmeticException("Order not in [0, degree]");
        }
        if (((n - m) & 1) == 1)
        {
            return Apcomplex.ZERO;
        }
        long k = (n - m) / 2;
        if (isZero(r))
        {
            // The constant term, (-1)^k for m = 0
            return (m > 0 ? Apcomplex.ZERO : new Apint((k & 1) == 1 ? -1 : 1));
        }
        return evaluate(n, precision, true, work ->
        {
            Apcomplex x = r.precision(work);
            Apcomplex argument = one().subtract(x.multiply(x).multiply(new Apint(2)));
            Apcomplex factor = (m == 0 ? one() : ApcomplexMath.pow(x, m));
            return jacobiRecurrence(k, new Apint(m), Apcomplex.ZERO, argument, work).multiply((k & 1) == 1 ? factor.negate() : factor);
        });
    }

    // l for a parameter -l which is a negative integer, otherwise 0
    private static long negativeInteger(Apcomplex a)
    {
        if (a.imag().signum() != 0 || a.real().signum() >= 0 || a.real().frac().signum() != 0)
        {
            return 0;
        }
        return -a.real().longValue();
    }

    // An interrupted recurrence stops at the next check
    private static void checkInterrupted(long k)
    {
        if ((k & 0xFF) == 0)
        {
            ApfloatHelperShim.checkInterrupted();
        }
    }

    // The digits which the forward recurrence loses to the minimal solution Q_n: the dominant solution P_n grows like |ζ|^n
    // and Q_n falls like |ζ|^-(n+1), from the difference of two logarithms which is Q_0, with ζ = z + sqrt(z^2 - 1) taken outside of the unit circle; 0 on the cut (-1, 1), where |ζ| = 1
    private static long minimalSolutionDigits(long n, Apcomplex z)
    {
        double re = z.real().doubleValue(),
               im = z.imag().doubleValue(),
               // z^2 - 1
               wr = re * re - im * im - 1.0,
               wi = 2.0 * re * im,
               // the principal square root of z^2 - 1
               modulus = Math.hypot(wr, wi),
               sr = Math.sqrt((modulus + wr) / 2.0),
               si = Math.copySign(Math.sqrt((modulus - wr) / 2.0), wi),
               size = Math.max(Math.hypot(re + sr, im + si), Math.hypot(re - sr, im - si));
        if (!(size > 1.0) || !Double.isFinite(size))
        {
            return (Double.isFinite(size) ? 0 : (long) Math.ceil((2.0 * n + 2.0) * Math.log10(Math.max(Math.abs(re), Math.abs(im)) * 2.0)));
        }
        return (long) Math.ceil((2.0 * n + 2.0) * Math.log10(size));
    }

    private static Apint one()
    {
        return new Apint(1);
    }

    /**
     * The factor <code>w(z)</code> of the associated Legendre function of the type.
     */

    private static Apcomplex typeFactor(int type, long m, Apcomplex z, long precision)
    {
        if (m == 0)
        {
            return one();
        }
        // 1 - z and 1 + z have all their digits next to z = 1 and z = -1
        Apcomplex onePlusZ = one().add(z).precision(precision),
                  oneMinusZ = one().subtract(z).precision(precision);
        switch (type)
        {
            case 2:
                return ApcomplexMath.pow(ApcomplexMath.sqrt(onePlusZ).multiply(ApcomplexMath.sqrt(oneMinusZ)), m);
            case 3:
                return ApcomplexMath.pow(oneMinusZ, m).multiply(ApcomplexMath.pow(ApcomplexMath.sqrt(onePlusZ).divide(ApcomplexMath.sqrt(oneMinusZ.negate())), m));
            default:
                return ApcomplexMath.pow(ApcomplexMath.sqrt(onePlusZ.multiply(oneMinusZ)), m);
        }
    }

    // (2m-1)!! == 1*3*5*...*(2m-1) for n == 2m-1, 1 for m == 0, with the precision
    private static Apfloat doubleFactorial(long n, long precision)
    {
        Apfloat result = new Apfloat(1, precision);
        for (long k = 3; k <= n; k += 2)
        {
            checkInterrupted(k / 2);
            result = result.multiply(new Apint(k));
        }
        return result;
    }

    // a!/b! for 0 <= a <= b, with the precision
    private static Apfloat factorialRatio(long a, long b, long precision)
    {
        Apfloat denominator = new Apfloat(1, precision);
        for (long k = a + 1; k <= b; k++)
        {
            checkInterrupted(k);
            denominator = denominator.multiply(new Apint(k));
        }
        return new Apint(1).divide(denominator);
    }
}
