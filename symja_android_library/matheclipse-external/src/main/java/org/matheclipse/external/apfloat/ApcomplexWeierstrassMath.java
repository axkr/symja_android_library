package org.matheclipse.external.apfloat;

import java.math.RoundingMode;

import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.Apint;
import org.apfloat.InfiniteExpansionException;

/**
 * Weierstrass elliptic functions.<p>
 *
 * The functions take the three roots <code>e<sub>1</sub>, e<sub>2</sub>, e<sub>3</sub></code> of
 * <code>4 t<sup>3</sup> - g<sub>2</sub> t - g<sub>3</sub></code> instead of the invariants. The
 * function &weierp; and its derivative do not depend on the order of the roots; the half-periods
 * do, as there are many pairs of them for one lattice.
 *
 * @see <a href="https://dlmf.nist.gov/23.6">DLMF 23.6</a>
 */

public class ApcomplexWeierstrassMath
{
    private ApcomplexWeierstrassMath()
    {
    }

    /**
     * Weierstrass elliptic function &weierp;(z).
     *
     * @param z The argument.
     * @param e1 A root of the cubic.
     * @param e2 Another root of the cubic.
     * @param e3 The third root of the cubic.
     *
     * @return <code>e<sub>3</sub> + (e<sub>1</sub> - e<sub>3</sub>) / sn<sup>2</sup>(z &radic;(e<sub>1</sub> - e<sub>3</sub>), m)</code> with <code>m = (e<sub>2</sub> - e<sub>3</sub>) / (e<sub>1</sub> - e<sub>3</sub>)</code>
     *
     * @exception ArithmeticException If <code>z</code> is a pole, or the first and the third root are equal.
     */

    public static Apcomplex weierstrassP(Apcomplex z, Apcomplex e1, Apcomplex e2, Apcomplex e3)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return evaluate(z, e1, e2, e3, false);
    }

    /**
     * Derivative &weierp;'(z) of the Weierstrass elliptic function.
     *
     * @param z The argument.
     * @param e1 A root of the cubic.
     * @param e2 Another root of the cubic.
     * @param e3 The third root of the cubic.
     *
     * @return <code>-2 (e<sub>1</sub> - e<sub>3</sub>)<sup>3/2</sup> cn dn / sn<sup>3</sup></code> at the argument and parameter of {@link #weierstrassP(Apcomplex,Apcomplex,Apcomplex,Apcomplex)}
     *
     * @exception ArithmeticException If <code>z</code> is a pole, or the first and the third root are equal.
     */

    public static Apcomplex weierstrassPPrime(Apcomplex z, Apcomplex e1, Apcomplex e2, Apcomplex e3)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return evaluate(z, e1, e2, e3, true);
    }

    private static Apcomplex evaluate(Apcomplex z, Apcomplex e1, Apcomplex e2, Apcomplex e3, boolean derivative)
    {
        long precision = precision(z, e1, e2, e3);
        // The periods in the argument cost its digits before the radix point
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision, ApfloatHelperShim.EXTRA_PRECISION + ApcomplexThetaMath.argumentDigits(z, e1, e2, e3));
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        z = ApfloatHelperShim.ensurePrecision(z, workingPrecision);
        e1 = ApfloatHelperShim.ensurePrecision(e1, workingPrecision);
        e2 = ApfloatHelperShim.ensurePrecision(e2, workingPrecision);
        e3 = ApfloatHelperShim.ensurePrecision(e3, workingPrecision);
        Apcomplex difference = h.subtract(e1, e3);
        if (difference.isZero())
        {
            throw new ArithmeticException("Equal roots");
        }
        Apcomplex scale = h.sqrt(difference),
                  m = h.divide(h.subtract(e2, e3), difference);
        Apcomplex[] functions = ApcomplexThetaMath.jacobi(h.multiply(z, scale), m);
        Apcomplex sn = functions[0];
        if (sn.isZero())
        {
            throw new ArithmeticException("Pole of the Weierstrass function");
        }
        Apcomplex result;
        if (derivative)
        {
            result = h.divide(h.multiply(h.multiply(new Apfloat(-2, workingPrecision, z.radix()), h.multiply(difference, scale)), h.multiply(functions[1], functions[2])), h.multiply(sn, h.multiply(sn, sn)));
        }
        else
        {
            Apcomplex quotient = h.divide(difference, h.multiply(sn, sn));
            result = (e3.isZero() ? quotient : h.add(e3, quotient));
        }
        return ApfloatHelperShim.limitPrecision(result, precision);
    }

    /**
     * A pair of half-periods of the lattice with the given roots.
     *
     * @param e1 A root of the cubic.
     * @param e2 Another root of the cubic.
     * @param e3 The third root of the cubic.
     *
     * @return <code>K(m) / &radic;(e<sub>1</sub> - e<sub>3</sub>)</code> and <code>i K(1 - m) / &radic;(e<sub>1</sub> - e<sub>3</sub>)</code> with <code>m = (e<sub>2</sub> - e<sub>3</sub>) / (e<sub>1</sub> - e<sub>3</sub>)</code>
     *
     * @exception ArithmeticException If two of the roots are equal.
     *
     * @see <a href="https://dlmf.nist.gov/23.6#E17">DLMF 23.6.17</a>
     */

    public static Apcomplex[] weierstrassHalfPeriods(Apcomplex e1, Apcomplex e2, Apcomplex e3)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = precision(e1, e2, e3);
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        e1 = ApfloatHelperShim.ensurePrecision(e1, workingPrecision);
        e2 = ApfloatHelperShim.ensurePrecision(e2, workingPrecision);
        e3 = ApfloatHelperShim.ensurePrecision(e3, workingPrecision);
        Apfloat one = new Apfloat(1, workingPrecision, e1.radix());
        Apcomplex difference = h.subtract(e1, e3),
                  numerator = h.subtract(e2, e3);
        if (difference.isZero() || numerator.isZero() || h.subtract(e1, e2).isZero())
        {
            throw new ArithmeticException("Equal roots");
        }
        Apcomplex scale = h.sqrt(difference),
                  m = h.divide(numerator, difference),
                  w1 = h.divide(ApcomplexEllipticMath.ellipticK(m), scale),
                  w3 = h.divide(h.multiply(new Apcomplex(Apfloat.ZERO, one), ApcomplexEllipticMath.ellipticKComplement(m)), scale);
        return new Apcomplex[] { ApfloatHelperShim.limitPrecision(w1, precision), ApfloatHelperShim.limitPrecision(w3, precision) };
    }

    /**
     * The pair of half-periods of the lattice of <code>&omega;<sub>1</sub></code> and <code>&omega;<sub>3</sub></code>
     * with &tau; = &omega;<sub>3</sub> / &omega;<sub>1</sub>
     * in the fundamental domain |Re &tau;| &le; 1/2, |&tau;| &ge; 1, Im &tau; &gt; 0; the sign with
     * Re &omega;<sub>1</sub> &gt; 0, or Im &omega;<sub>1</sub> &lt; 0 if Re &omega;<sub>1</sub> = 0; and on the edge
     * |Re &tau;| = 1/2, where &omega;<sub>3</sub> and &omega;<sub>3</sub> &plusmn; &omega;<sub>1</sub> both qualify, the one with
     * the smaller imaginary part, and of two with the same imaginary part the one with the larger real part.
     *
     * @param w1 A half-period.
     * @param w3 Another half-period, not a real multiple of <code>w1</code>.
     *
     * @return The half-periods <code>&omega;<sub>1</sub></code> and <code>&omega;<sub>3</sub></code> of the same lattice.
     *
     * @exception ArithmeticException If the quotient of the half-periods is real.
     */

    public static Apcomplex[] normalizedHalfPeriods(Apcomplex w1, Apcomplex w3)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = precision(w1, w3);
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        w1 = ApfloatHelperShim.ensurePrecision(w1, workingPrecision);
        w3 = ApfloatHelperShim.ensurePrecision(w3, workingPrecision);
        // An edge of the fundamental domain is recognized within the precision of the half-periods, which may come from double values
        int radix = w1.radix();
        Apfloat tolerance = ApfloatMath.scale(new Apfloat(1, workingPrecision, radix), -Math.max(1L, precision - 5)),
                half = new Apfloat("0.5", workingPrecision, radix);
        Apcomplex[] pair = fundamentalPair(w1, w3, tolerance, h);
        w1 = pair[0];
        w3 = pair[1];
        // The sign of the pair
        Apfloat margin = h.multiply(tolerance, h.abs(w1));
        if (w1.real().compareTo(margin.negate()) < 0 || w1.real().compareTo(margin) <= 0 && w1.imag().signum() > 0)
        {
            w1 = w1.negate();
            w3 = w3.negate();
        }
        // On the edge |Re τ| = 1/2 the other choice is ω3 -+ ω1
        Apfloat re = h.divide(w3, w1).real();
        if (h.abs(h.subtract(h.abs(re), half)).compareTo(tolerance) <= 0)
        {
            Apcomplex other = (re.signum() > 0 ? h.subtract(w3, w1) : h.add(w3, w1));
            Apfloat difference = h.subtract(other.imag(), w3.imag());
            margin = h.multiply(tolerance, h.abs(w3));
            if (difference.compareTo(margin.negate()) < 0 || difference.compareTo(margin) <= 0 && other.real().compareTo(w3.real()) > 0)
            {
                w3 = other;
            }
        }
        return new Apcomplex[] { ApfloatHelperShim.limitPrecision(w1, precision), ApfloatHelperShim.limitPrecision(w3, precision) };
    }

    // The half-periods of the same lattice with |Re τ| <= 1/2, |τ| >= 1 and Im τ > 0, by τ -> τ - n and τ -> -1/τ. A |τ|^2 above 1 - tolerance is taken as one
    private static Apcomplex[] fundamentalPair(Apcomplex w1, Apcomplex w3, Apfloat tolerance, FixedPrecisionApfloatHelper h)
        throws ArithmeticException, ApfloatRuntimeException
    {
        Apfloat bound = h.subtract(new Apfloat(1, h.precision(), w1.radix()), tolerance);
        if (h.divide(w3, w1).imag().signum() < 0)
        {
            w3 = w3.negate();
        }
        while (true)
        {
            ApfloatHelperShim.checkInterrupted();
            Apcomplex τ = h.divide(w3, w1);
            if (τ.imag().signum() <= 0)
            {
                throw new ArithmeticException("The half-periods are real multiples of each other");
            }
            Apint n = ApfloatMath.roundToInteger(τ.real(), RoundingMode.HALF_EVEN);
            if (n.signum() != 0)
            {
                w3 = h.subtract(w3, h.multiply(n, w1));
                τ = h.divide(w3, w1);
            }
            if (h.norm(τ).compareTo(bound) >= 0)
            {
                return new Apcomplex[] { w1, w3 };
            }
            Apcomplex t = w1;
            w1 = w3;
            w3 = t.negate();
        }
    }

    /**
     * The invariants <code>g<sub>2</sub></code> and <code>g<sub>3</sub></code> of the lattice with the
     * half-periods <code>&omega;<sub>1</sub></code> and <code>&omega;<sub>3</sub></code>.
     *
     * @param w1 A half-period.
     * @param w3 Another half-period, not a real multiple of <code>w1</code>.
     *
     * @return The invariants <code>g<sub>2</sub></code> and <code>g<sub>3</sub></code>.
     *
     * @exception ArithmeticException If the quotient of the half-periods is real.
     *
     * @see <a href="https://dlmf.nist.gov/23.6#i">DLMF 23.6(i)</a>
     */

    public static Apcomplex[] weierstrassInvariants(Apcomplex w1, Apcomplex w3)
        throws ArithmeticException, ApfloatRuntimeException
    {
        long precision = precision(w1, w3);
        if (w1.isZero() || w3.isZero())
        {
            throw new ArithmeticException("Half-period zero");
        }
        int radix = w1.radix();
        Apcomplex ratio = ApfloatHelperShim.ensurePrecision(w3, precision).divide(ApfloatHelperShim.ensurePrecision(w1, precision));
        if (ratio.imag().signum() == 0)
        {
            throw new ArithmeticException("Half-periods with a real quotient");
        }
        // The invariants are the ones of the lattice: with the pair of half-periods with the smallest nome
        FixedPrecisionApfloatHelper h = ApcomplexThetaMath.arithmetic(ratio, precision);
        long workingPrecision = h.precision();
        Apcomplex[] pair = fundamentalPair(h.valueOf(w1), h.valueOf(w3), new Apfloat("0.001", workingPrecision, radix), h);
        w1 = pair[0];
        ratio = h.divide(pair[1], w1);
        Apcomplex nome = h.exp(h.multiply(new Apcomplex(Apfloat.ZERO, h.pi()), ratio)),
                  a = h.pow(ApcomplexThetaMath.ellipticTheta(2, Apcomplex.ZERO, nome), 4),
                  b = h.pow(ApcomplexThetaMath.ellipticTheta(3, Apcomplex.ZERO, nome), 4),
                  a2 = h.multiply(a, a),
                  b2 = h.multiply(b, b),
                  ab = h.multiply(a, b),
                  // pi / (2 w1), squared
                  factor = h.pow(h.divide(h.pi(), h.multiply(new Apfloat(2, workingPrecision, radix), w1)), 2),
                  factor2 = h.multiply(factor, factor),
                  g2 = h.multiply(h.multiply(h.divide(new Apfloat(4, workingPrecision, radix), new Apfloat(3, workingPrecision, radix)), factor2), h.add(h.subtract(a2, ab), b2)),
                  half = h.multiply(new Apfloat("1.5", workingPrecision, radix), h.add(h.multiply(a2, b), h.multiply(a, b2))),
                  g3 = h.multiply(h.multiply(h.divide(new Apfloat(8, workingPrecision, radix), new Apfloat(27, workingPrecision, radix)), h.multiply(factor2, factor)), h.subtract(h.add(h.multiply(a2, a), h.multiply(b2, b)), half));
        return new Apcomplex[] { ApfloatHelperShim.limitPrecision(g2, precision), ApfloatHelperShim.limitPrecision(g3, precision) };
    }

    /**
     * Weierstrass zeta function &zeta;(z), whose derivative is -&weierp;(z).
     *
     * @param z The argument.
     * @param e1 A root of the cubic.
     * @param e2 Another root of the cubic.
     * @param e3 The third root of the cubic.
     *
     * @return <code>&eta;<sub>1</sub> z / &omega;<sub>1</sub> + &pi; / (2 &omega;<sub>1</sub>) &theta;<sub>1</sub>'(v) / &theta;<sub>1</sub>(v)</code> with <code>v = &pi; z / (2 &omega;<sub>1</sub>)</code>
     *
     * @exception ArithmeticException If <code>z</code> is a pole, or two of the roots are equal.
     *
     * @see <a href="https://dlmf.nist.gov/23.6#E13">DLMF 23.6.13</a>
     */

    public static Apcomplex weierstrassZeta(Apcomplex z, Apcomplex e1, Apcomplex e2, Apcomplex e3)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return quasiPeriodic(z, e1, e2, e3, false);
    }

    /**
     * Weierstrass sigma function &sigma;(z), whose logarithmic derivative is &zeta;(z).
     *
     * @param z The argument.
     * @param e1 A root of the cubic.
     * @param e2 Another root of the cubic.
     * @param e3 The third root of the cubic.
     *
     * @return <code>2 &omega;<sub>1</sub> / &pi; exp(&eta;<sub>1</sub> z<sup>2</sup> / (2 &omega;<sub>1</sub>)) &theta;<sub>1</sub>(v) / &theta;<sub>1</sub>'(0)</code> with <code>v = &pi; z / (2 &omega;<sub>1</sub>)</code>
     *
     * @exception ArithmeticException If two of the roots are equal.
     *
     * @see <a href="https://dlmf.nist.gov/23.6#E9">DLMF 23.6.9</a>
     */

    public static Apcomplex weierstrassSigma(Apcomplex z, Apcomplex e1, Apcomplex e2, Apcomplex e3)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return quasiPeriodic(z, e1, e2, e3, true);
    }

    // Both functions belong to the lattice and not to a pair of half-periods. The pair is changed until the nome is
    // small, and the argument is moved by periods into the middle of the lattice, where the theta series have no
    // large terms to cancel; the quasi-periodicity gives the value at the argument itself
    private static Apcomplex quasiPeriodic(Apcomplex z, Apcomplex e1, Apcomplex e2, Apcomplex e3, boolean sigma)
    {
        long precision = precision(z, e1, e2, e3);
        int radix = z.radix();
        if (z.isZero())
        {
            if (sigma)
            {
                return z;
            }
            throw new ArithmeticException("Pole of the Weierstrass zeta function");
        }
        // The periods in the argument cost its digits before the radix point, and the exponent of the sigma function has the size of the square
        long argumentDigits = ApcomplexThetaMath.argumentDigits(z, e1, e2, e3),
             workingPrecision = ApfloatHelperShim.extendPrecision(precision, ApfloatHelperShim.EXTRA_PRECISION + (sigma ? 2 : 1) * argumentDigits);
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        z = ApfloatHelperShim.ensurePrecision(z, workingPrecision);
        Apcomplex[] halfPeriods = weierstrassHalfPeriods(ApfloatHelperShim.ensurePrecision(e1, workingPrecision), ApfloatHelperShim.ensurePrecision(e2, workingPrecision), ApfloatHelperShim.ensurePrecision(e3, workingPrecision));
        // The quotient into the fundamental domain: |Re τ| <= 1/2 and |τ| >= 1, where the nome is below 0.07
        halfPeriods = fundamentalPair(halfPeriods[0], halfPeriods[1], new Apfloat("0.001", workingPrecision, radix), h);
        Apcomplex w1 = halfPeriods[0],
                  w3 = halfPeriods[1],
                  τ = h.divide(w3, w1);
        Apfloat one = new Apfloat(1, workingPrecision, radix),
                two = new Apfloat(2, workingPrecision, radix),
                pi = h.pi(radix);
        Apcomplex i = new Apcomplex(Apfloat.ZERO, one),
                  q = h.exp(h.multiply(h.multiply(i, pi), τ)),
                  q2 = h.multiply(q, q);
        // Up to the factor 2 q^(1/4): the first derivative of θ1 at zero and minus its third derivative, the sums
        // of (-1)^n (2n + 1) q^(n (n + 1)) and of (-1)^n (2n + 1)^3 q^(n (n + 1))
        Apcomplex s1 = one,
                  s3 = one,
                  power = one,          // q^(n (n + 1))
                  step = one;           // q^(2 n)
        long limit = -workingPrecision - 5;
        for (long n = 1; ; n++)
        {
            step = h.multiply(step, q2);
            power = h.multiply(power, step);
            if (power.isZero() || power.scale() + 3 * (long) Math.ceil(Math.log10(2.0 * n + 1.0)) < limit)
            {
                break;
            }
            Apfloat odd = new Apfloat(2 * n + 1, workingPrecision, radix);
            Apcomplex term = h.multiply(power, odd);
            s1 = (n % 2 == 0 ? h.add(s1, term) : h.subtract(s1, term));
            term = h.multiply(term, h.multiply(odd, odd));
            s3 = (n % 2 == 0 ? h.add(s3, term) : h.subtract(s3, term));
        }
        // η1 = ζ(ω1) is π^2 / (12 ω1) times the quotient of the sums, and η3 comes from the relation of Legendre,
        // η1 ω3 - η3 ω1 = π i / 2
        Apcomplex η1 = h.divide(h.multiply(h.multiply(pi, pi), s3), h.multiply(h.multiply(new Apfloat(12, workingPrecision, radix), w1), s1)),
                  η3 = h.divide(h.subtract(h.multiply(η1, w3), h.divide(h.multiply(i, pi), two)), w1);
        // The argument without the periods 2 m ω1 + 2 n ω3 next to it
        Apcomplex halfPi = h.divide(pi, two),
                  v = h.divide(h.multiply(halfPi, z), w1);
        Apint n = ApfloatMath.roundToInteger(h.divide(v.imag(), h.multiply(pi, τ.imag())), RoundingMode.HALF_EVEN);
        Apcomplex reduced = z;
        if (n.signum() != 0)
        {
            reduced = h.subtract(reduced, h.multiply(h.multiply(two, w3), n));
            v = h.divide(h.multiply(halfPi, reduced), w1);
        }
        Apint m = ApfloatMath.roundToInteger(h.divide(v.real(), pi), RoundingMode.HALF_EVEN);
        if (m.signum() != 0)
        {
            reduced = h.subtract(reduced, h.multiply(h.multiply(two, w1), m));
            v = h.divide(h.multiply(halfPi, reduced), w1);
        }
        // Up to the same factor: θ1(v) and its derivative, the sums of (-1)^k q^(k (k + 1)) sin((2k + 1) v) and
        // of (-1)^k (2k + 1) q^(k (k + 1)) cos((2k + 1) v)
        Apcomplex t0 = ApfloatHelperShim.ZEROS[radix],
                  t1 = ApfloatHelperShim.ZEROS[radix];
        // with the recurrence f((2k + 3) v) = 2 cos(2 v) f((2k + 1) v) - f((2k - 1) v)
        Apcomplex sine = ApcomplexThetaMath.sin(v, workingPrecision),
                  cosine = h.cos(v),
                  previousSine = sine.negate(),
                  previousCosine = cosine,
                  c = h.multiply(two, h.subtract(h.multiply(two, h.multiply(cosine, cosine)), one));
        power = one;
        step = one;
        double growth = Math.abs(v.imag().doubleValue()) / Math.log(10.0);
        for (long k = 0; ; k++)
        {
            if (k > 0)
            {
                step = h.multiply(step, q2);
                power = h.multiply(power, step);
                if (power.isZero() || power.scale() + (2 * k + 1) * growth + 2 < limit)
                {
                    break;
                }
                Apcomplex next = h.subtract(h.multiply(c, sine), previousSine);
                previousSine = sine;
                sine = next;
                next = h.subtract(h.multiply(c, cosine), previousCosine);
                previousCosine = cosine;
                cosine = next;
            }
            Apcomplex term0 = h.multiply(power, sine),
                      term1 = h.multiply(h.multiply(power, new Apfloat(2 * k + 1, workingPrecision, radix)), cosine);
            t0 = (k % 2 == 0 ? h.add(t0, term0) : h.subtract(t0, term0));
            t1 = (k % 2 == 0 ? h.add(t1, term1) : h.subtract(t1, term1));
        }
        Apcomplex shift = h.multiply(two, h.add(h.multiply(η1, m), h.multiply(η3, n))),
                  result;
        if (sigma)
        {
            // 2 ω1 / π exp(η1 z^2 / (2 ω1)) θ1(v) / θ1'(0)
            result = h.multiply(h.multiply(h.divide(w1, halfPi), h.exp(h.divide(h.multiply(η1, h.multiply(reduced, reduced)), h.multiply(two, w1)))), h.divide(t0, s1));
            if (m.signum() != 0 || n.signum() != 0)
            {
                // σ(z + 2 m ω1 + 2 n ω3) = (-1)^(m + n + m n) exp((2 m η1 + 2 n η3) (z + m ω1 + n ω3)) σ(z)
                Apcomplex middle = h.add(reduced, h.add(h.multiply(w1, m), h.multiply(w3, n)));
                result = h.multiply(result, h.exp(h.multiply(shift, middle)));
                if (ApcomplexThetaMath.isOdd(m) || ApcomplexThetaMath.isOdd(n))
                {
                    result = result.negate();
                }
            }
        }
        else
        {
            if (t0.isZero())
            {
                throw new ArithmeticException("Pole of the Weierstrass zeta function");
            }
            // η1 z / ω1 + π / (2 ω1) θ1'(v) / θ1(v), and ζ(z + 2 m ω1 + 2 n ω3) = ζ(z) + 2 m η1 + 2 n η3
            result = h.add(h.divide(h.multiply(η1, reduced), w1), h.divide(h.multiply(halfPi, t1), h.multiply(w1, t0)));
            result = h.add(result, shift);
        }
        return ApfloatHelperShim.limitPrecision(result, precision);
    }

    private static long precision(Apcomplex... values)
    {
        long precision = Apfloat.INFINITE;
        for (Apcomplex value : values)
        {
            precision = Math.min(precision, value.precision());
        }
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate Weierstrass function to infinite precision", "weierstrass.infinitePrecision");
        }
        return precision;
    }
}
