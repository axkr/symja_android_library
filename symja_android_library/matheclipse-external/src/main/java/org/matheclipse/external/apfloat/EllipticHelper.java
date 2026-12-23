package org.matheclipse.external.apfloat;

import static org.matheclipse.external.apfloat.ApfloatNumbers.isReal;

import java.math.RoundingMode;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatArithmeticException;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;
import org.apfloat.InfiniteExpansionException;

/**
 * Helper class for the incomplete elliptic integrals of the first, second and third kind, and
 * for the complete elliptic integral of the third kind.<p>
 *
 * The integrals use the parameter <i>m</i> = <i>k</i><sup>2</sup>, like
 * <code>ApcomplexMath.ellipticK(z)</code> and <code>ApcomplexMath.ellipticE(z)</code> do:
 * <i>F(&phi;|m)</i> = &int;<sub>0</sub><sup>&phi;</sup> (1 - <i>m</i> sin<sup>2</sup> <i>t</i>)<sup>-1/2</sup> d<i>t</i>,
 * <i>E(&phi;|m)</i> = &int;<sub>0</sub><sup>&phi;</sup> (1 - <i>m</i> sin<sup>2</sup> <i>t</i>)<sup>1/2</sup> d<i>t</i>,
 * <i>&Pi;(n; &phi;|m)</i> = &int;<sub>0</sub><sup>&phi;</sup> (1 - <i>n</i> sin<sup>2</sup> <i>t</i>)<sup>-1</sup> (1 - <i>m</i> sin<sup>2</sup> <i>t</i>)<sup>-1/2</sup> d<i>t</i>.<p>
 *
 * They are computed from Carlson's symmetric integrals (see {@link CarlsonHelper}), which
 * are valid for an amplitude with -&pi;/2 &le; Re &phi; &le; &pi;/2. An amplitude outside of that
 * strip is first reduced with the quasi-periodicity
 * <i>F(&phi; + k &pi;|m)</i> = <i>F(&phi;|m)</i> + 2 <i>k</i> <i>K(m)</i>, and likewise for the
 * other two kinds.
 *
 * @implNote
 * This implementation is <i>slow</i>, meaning that it isn't a <i>fast algorithm</i>.
 * It is impractically slow beyond a precision of a few thousand digits.
 */

class EllipticHelper
{
    private EllipticHelper()
    {
    }

    /**
     * Incomplete elliptic integral of the first kind.
     *
     * @param φ The amplitude.
     * @param m The parameter.
     * @param precision The precision of the result.
     *
     * @return <i>F(&phi;|m)</i>
     *
     * @throws InfiniteExpansionException If the precision is infinite and the result is not exact.
     * @throws ArithmeticException If the integral is infinite.
     */

    public static Apcomplex ellipticF(Apcomplex φ, Apcomplex m, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        int radix = φ.radix();
        if (φ.isZero())
        {
            return ApfloatHelperShim.ZEROS[radix];
        }
        checkPrecision(precision);
        if (m.isZero())
        {
            return ApfloatHelperShim.limitPrecision(φ, precision);
        }
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        m = ApfloatHelperShim.ensurePrecision(m, workingPrecision);
        Reduction reduction = new Reduction(φ, precision, workingPrecision);
        Apcomplex result = reduction.sin.multiply(CarlsonHelper.rf(reduction.cos2, reduction.Δ2(m), reduction.one, workingPrecision));
        if (reduction.isMirrored())
        {
            result = reduction.mirror(result, isReal(m) ? null : ellipticK(m, workingPrecision));
        }
        if (reduction.k.signum() != 0)
        {
            result = result.add(reduction.twoK().multiply(ellipticK(m, workingPrecision)));
        }
        return ApfloatHelperShim.limitPrecision(result, precision);
    }

    /**
     * Incomplete elliptic integral of the second kind.
     *
     * @param φ The amplitude.
     * @param m The parameter.
     * @param precision The precision of the result.
     *
     * @return <i>E(&phi;|m)</i>
     *
     * @throws InfiniteExpansionException If the precision is infinite and the result is not exact.
     */

    public static Apcomplex ellipticE(Apcomplex φ, Apcomplex m, long precision)
        throws ApfloatRuntimeException
    {
        int radix = φ.radix();
        if (φ.isZero())
        {
            return ApfloatHelperShim.ZEROS[radix];
        }
        checkPrecision(precision);
        if (m.isZero())
        {
            return ApfloatHelperShim.limitPrecision(φ, precision);
        }
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        m = ApfloatHelperShim.ensurePrecision(m, workingPrecision);
        Reduction reduction = new Reduction(φ, precision, workingPrecision);
        Apcomplex result;
        if (isOne(m))
        {
            // E(φ|1) is sin(φ) on the principal strip, and the complete integral E(1) is one
            result = reduction.sin;
            if (reduction.isMirrored())
            {
                result = reduction.mirror(result, null);
            }
            result = result.add(reduction.twoK());
        }
        else
        {
            Apcomplex Δ2 = reduction.Δ2(m),
                      sin3 = reduction.sin.multiply(reduction.sin2);
            Apcomplex[] carlson = CarlsonHelper.rfd(reduction.cos2, Δ2, reduction.one, workingPrecision);
            result = reduction.sin.multiply(carlson[0]).subtract(m.multiply(sin3).multiply(carlson[1]).divide(reduction.three));
            if (reduction.isMirrored())
            {
                result = reduction.mirror(result, isReal(m) ? null : ellipticE(m, workingPrecision));
            }
            if (reduction.k.signum() != 0)
            {
                result = result.add(reduction.twoK().multiply(ellipticE(m, workingPrecision)));
            }
        }
        return ApfloatHelperShim.limitPrecision(result, precision);
    }

    /**
     * Incomplete elliptic integral of the third kind.
     *
     * @param n The characteristic.
     * @param φ The amplitude.
     * @param m The parameter.
     * @param precision The precision of the result.
     *
     * @return <i>&Pi;(n; &phi;|m)</i>
     *
     * @throws InfiniteExpansionException If the precision is infinite and the result is not exact.
     * @throws ArithmeticException If the integral is infinite.
     */

    public static Apcomplex ellipticPi(Apcomplex n, Apcomplex φ, Apcomplex m, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        int radix = φ.radix();
        if (φ.isZero())
        {
            return ApfloatHelperShim.ZEROS[radix];
        }
        if (n.isZero())
        {
            return ellipticF(φ, m, precision);
        }
        checkPrecision(precision);
        // For a characteristic n of a large modulus the terms sin RF and n/3 sin^3 RJ cancel, down to the order of 1 / sqrt(n)
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision, 20 + (isReal(φ) ? 0 : Math.max(0, n.scale())));
        n = ApfloatHelperShim.ensurePrecision(n, workingPrecision);
        m = (m.isZero() ? m : ApfloatHelperShim.ensurePrecision(m, workingPrecision));
        Reduction reduction = new Reduction(φ, precision, workingPrecision);
        if (isOne(n) && !isOne(m) && !isReal(φ) && reduction.k.signum() != 0)
        {
            // The complete integral is infinite, the one for a complex amplitude is finite:
            // F(φ|m) - (E(φ|m) - sqrt(1 - m sin^2 φ) tan φ) / (1 - m)
            Apcomplex Δtan = CarlsonHelper.sqrt(reduction.Δ2(m), workingPrecision).multiply(ApcomplexMath.tan(ApfloatHelperShim.ensurePrecision(φ, workingPrecision)));
            return ApfloatHelperShim.limitPrecision(ellipticF(φ, m, workingPrecision).subtract(ellipticE(φ, m, workingPrecision).subtract(Δtan).divide(reduction.one.subtract(m))), precision);
        }
        Apcomplex result = (isArcSineBeyondOne(n, m, reduction) ? ellipticPiBeyondOne(n, m, reduction, workingPrecision) : ellipticPi(n, m, reduction, workingPrecision)),
                  complete = null;
        if (reduction.k.signum() != 0 || reduction.isMirrored() && !(isReal(n) && isReal(m)))
        {
            complete = ellipticPi(n, m, new Reduction(radix, workingPrecision), workingPrecision);
        }
        if (reduction.isMirrored())
        {
            result = reduction.mirror(result, isReal(n) && isReal(m) ? null : complete);
        }
        if (reduction.k.signum() != 0)
        {
            result = result.add(reduction.twoK().multiply(complete));
        }
        return ApfloatHelperShim.limitPrecision(result, precision);
    }

    /**
     * Complete elliptic integral of the third kind.
     *
     * @param n The characteristic.
     * @param m The parameter.
     * @param precision The precision of the result.
     *
     * @return <i>&Pi;(n|m)</i>
     *
     * @throws InfiniteExpansionException If the precision is infinite.
     * @throws ArithmeticException If the integral is infinite.
     */

    public static Apcomplex ellipticPi(Apcomplex n, Apcomplex m, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        checkPrecision(precision);
        int radix = (n.isZero() ? m.radix() : n.radix());
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        n = (n.isZero() ? n : ApfloatHelperShim.ensurePrecision(n, workingPrecision));
        m = (m.isZero() ? m : ApfloatHelperShim.ensurePrecision(m, workingPrecision));
        Apcomplex result = ellipticPi(n, m, new Reduction(radix, workingPrecision), workingPrecision);
        return ApfloatHelperShim.limitPrecision(result, precision);
    }

    // The integral of the third kind for an amplitude on the principal strip
    private static Apcomplex ellipticPi(Apcomplex n, Apcomplex m, Reduction reduction, long workingPrecision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        int radix = reduction.one.radix();
        Apcomplex Δ2 = reduction.Δ2(m),
                  sin3 = reduction.sin.multiply(reduction.sin2);
        if (n.isZero())
        {
            return reduction.sin.multiply(CarlsonHelper.rf(reduction.cos2, Δ2, reduction.one, workingPrecision));
        }
        Apcomplex p = ensure(reduction.one.subtract(n.multiply(reduction.sin2)), workingPrecision);
        if (p.isZero())
        {
            throw new ApfloatArithmeticException("Elliptic Pi is infinite", "ellipticPi.infinite");
        }
        // A real characteristic whose pole 1 / sin^2 = n is on the path of integration. The change of parameter has
        // the pole in the logarithm RC alone. For a real parameter that is its principal value. For a complex one it
        // is one of the two integrals which pass the pole on a side - conjugate parameters have conjugate values
        boolean onAxis = isReal(reduction.sin2) && reduction.sin2.real().compareTo(reduction.one) <= 0,
                pole = onAxis && n.imag().signum() == 0 && p.imag().signum() == 0 && p.real().signum() < 0
                       && !(Δ2.imag().signum() == 0 && Δ2.real().signum() < 0)
                       && !ensure(reduction.one.subtract(m.divide(n).multiply(reduction.sin2)), workingPrecision).isZero();
        // With ω = m / n next to 1 the integral Π(ω; φ|m) of the change of parameter is itself next to its pole: infinite for the complete integral
        // For a complex amplitude the logarithm RC is on another branch, and the direct form has the digits for its cancellation
        if (pole || onAxis && n.imag().signum() == 0 && n.real().compareTo(new Apint(-1, radix)) < 0 && !nearOne(m.divide(n)))
        {
            // For a large negative characteristic the terms sin RF and n/3 sin^3 RJ cancel,
            // down to the order of 1 / sqrt(-n). The change of parameter ω = m / n,
            // Π(n; φ|m) + Π(ω; φ|m) = F(φ|m) + sqrt(c) RC((c - 1)(c - m), (c - n)(c - ω)) with c = 1 / sin^2 φ,
            // leaves Π(ω; φ|m) - F(φ|m) = ω/3 sin^3 RJ, which is small and is computed without cancellation
            Apcomplex ω = m.divide(n),
                      q = ensure(reduction.one.subtract(ω.multiply(reduction.sin2)), workingPrecision),
                      // the complete integral with the pole is the principal value for every parameter: no logarithm
                      result = (pole && reduction.cos2.isZero() ? ApfloatHelperShim.ZEROS[radix] : reduction.sin.multiply(CarlsonHelper.rc(reduction.cos2.multiply(Δ2), p.multiply(q), workingPrecision)));
            if (pole && !reduction.cos2.isZero() && m.imag().signum() != 0 && Δ2.real().compareTo(reduction.one) > 0)
            {
                // The side of the pole is the one which the transformation of RJ(cos^2, Δ^2, 1, p) to a positive
                // fourth argument takes, when it singles out the argument with the largest real part. That is
                // the principal branch of RC above, unless Δ^2 is larger than 1: then it is the other side, which
                // differs by 2 pi i times the residue, pi i / sqrt((n - 1) (1 - ω))
                Apcomplex root = ApcomplexMath.sqrt(ensure(n.subtract(reduction.one).multiply(reduction.one.subtract(ω)), workingPrecision)),
                          jump = new Apcomplex(Apfloat.ZERO, ApfloatMath.pi(workingPrecision, radix)).divide(root);
                result = (m.imag().signum() * reduction.sin.real().signum() > 0 ? result.add(jump) : result.subtract(jump));
            }
            if (!ω.isZero())
            {
                result = result.subtract(ω.multiply(sin3).multiply(CarlsonHelper.rj(reduction.cos2, Δ2, reduction.one, q, workingPrecision)).divide(reduction.three));
            }
            return result;
        }
        // sin RF + n/3 sin^3 RJ
        Apcomplex[] carlson = CarlsonHelper.rfj(reduction.cos2, Δ2, reduction.one, p, workingPrecision);
        return reduction.sin.multiply(carlson[0]).add(n.multiply(sin3).multiply(carlson[1]).divide(reduction.three));
    }

    // The amplitude π/2 - i b with b > 0, the arc sine of s = cosh b > 1, with real parameters m < 1 and n != 1
    private static boolean isArcSineBeyondOne(Apcomplex n, Apcomplex m, Reduction reduction)
    {
        return isReal(reduction.sin2) && reduction.sin2.real().compareTo(reduction.one) > 0 && isReal(n) && !isOne(n)
               && isReal(m) && m.real().compareTo(reduction.one) < 0;
    }

    // The integral in x = sin t from 0 to s takes x - i 0 past the branch points 1 and 1 / sqrt(m), as the arc sine does,
    // and the principal value at a pole x^2 = 1 / n, as for a real amplitude. It is the complete integral and -i J,
    // with J the integral from 1 to s. The substitution x^2 = 1 / (1 - (1 - m) u^2) takes J to
    // F(θ|1 - m) + n / (1 - n) Π((1 - m) / (1 - n); θ|1 - m) with sin θ = u = tanh b / sqrt(1 - m),
    // an arc sine beyond 1 again for u > 1, which one more substitution ends
    private static Apcomplex ellipticPiBeyondOne(Apcomplex n, Apcomplex m, Reduction reduction, long workingPrecision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        int radix = reduction.one.radix();
        Apfloat m1 = ApfloatHelperShim.ensurePrecision(reduction.one.subtract(m.real()), workingPrecision),
                u2 = reduction.cos2.real().negate().divide(reduction.sin2.real().multiply(m1)),
                u = ApfloatMath.sqrt(u2);
        Apcomplex θ;
        if (u.compareTo(reduction.one) <= 0)
        {
            θ = ApfloatMath.asin(u);
        }
        else
        {
            long precision = ApfloatHelperShim.extendPrecision(workingPrecision);
            Apfloat halfPi = ApfloatMath.pi(precision, radix).divide(new Apfloat(2, precision, radix));
            θ = new Apcomplex(halfPi, ApfloatMath.acosh(u).negate());
        }
        Apcomplex one = reduction.one,
                  n1 = ensure(one.subtract(n), workingPrecision),
                  j = ellipticF(θ, m1, workingPrecision).add(n.divide(n1).multiply(ellipticPi(m1.divide(n1), θ, m1, workingPrecision))),
                  complete = ellipticPi(n, m, new Reduction(radix, workingPrecision), workingPrecision);
        return complete.add(new Apcomplex(j.imag(), j.real().negate()));
    }

    private static boolean nearOne(Apcomplex ω)
    {
        return Math.hypot(ω.real().doubleValue() - 1.0, ω.imag().doubleValue()) < 0.5;
    }

    // The complete integral of the first kind, also for an exact zero or a real argument
    private static Apcomplex ellipticK(Apcomplex m, long workingPrecision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return ApcomplexEllipticMath.ellipticK(m.precision(workingPrecision));
    }

    // The complete integral of the second kind, also for an exact zero or a real argument
    private static Apcomplex ellipticE(Apcomplex m, long workingPrecision)
        throws ApfloatRuntimeException
    {
        return ApcomplexMath.ellipticE(m.precision(workingPrecision));
    }

    private static boolean isOne(Apcomplex m)
    {
        return m.imag().signum() == 0 && m.real().compareTo(ApfloatHelperShim.ONES[m.radix()]) == 0;
    }

    private static Apcomplex ensure(Apcomplex z, long workingPrecision)
        throws ApfloatRuntimeException
    {
        return (z.isZero() ? z : ApfloatHelperShim.ensurePrecision(z, workingPrecision));
    }

    private static void checkPrecision(long precision)
        throws InfiniteExpansionException
    {
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate elliptic integral to infinite precision", "elliptic.infinitePrecision");
        }
    }

    // The amplitude φ = r + k π with -π/2 <= Re r <= π/2, and the functions of r which the Carlson forms need
    private static class Reduction
    {
        // The amplitude π/2 of the complete integrals
        public Reduction(int radix, long workingPrecision)
            throws ApfloatRuntimeException
        {
            this.workingPrecision = workingPrecision;
            this.one = new Apfloat(1, workingPrecision, radix);
            this.three = new Apfloat(3, workingPrecision, radix);
            this.k = ApfloatHelperShim.ZEROS[radix];
            this.negated = false;
            this.conjugated = false;
            this.sin = this.one;
            this.sin2 = this.one;
            this.cos2 = ApfloatHelperShim.ZEROS[radix];
        }

        public Reduction(Apcomplex φ, long precision, long workingPrecision)
            throws ApfloatRuntimeException
        {
            int radix = φ.radix();
            this.workingPrecision = workingPrecision;
            this.one = new Apfloat(1, workingPrecision, radix);
            this.three = new Apfloat(3, workingPrecision, radix);
            // The digits of φ before the radix point are lost in the reduction, which is inherent in the problem
            long reductionPrecision = ApfloatHelperShim.extendPrecision(workingPrecision, Math.max(0, φ.scale()));
            Apfloat pi = ApfloatMath.pi(reductionPrecision, radix),
                    halfPi = pi.divide(new Apfloat(2, reductionPrecision, radix)),
                    real = φ.real();
            Apcomplex r = ApfloatHelperShim.ensurePrecision(φ, reductionPrecision);
            if (φ.imag().signum() != 0)
            {
                // The amplitude (j + 1/2) π + i b, like an arc sine of a real number beyond 1: cos^2 is negative, on the
                // branch cut of the Carlson integrals, and the rounding error of Re φ would choose the side of it.
                // The side is the one next to the origin
                Apfloat modulus = ApfloatMath.abs(ApfloatHelperShim.ensurePrecision(real, reductionPrecision));
                Apint j = ApfloatMath.floor(modulus.divide(pi));
                Apfloat distance = ApfloatMath.abs(modulus.subtract(j.multiply(pi)).subtract(halfPi));
                if (distance.signum() == 0 || distance.scale() <= Math.max(0, real.scale()) - precision + 1)
                {
                    this.negated = real.signum() < 0;
                    this.k = (this.negated ? j.negate() : j);
                    Apfloat b = ApfloatHelperShim.ensurePrecision(this.negated ? φ.imag().negate() : φ.imag(), workingPrecision),
                            cosh = ApfloatMath.cosh(b),
                            sinh = ApfloatMath.sinh(b);
                    this.conjugated = b.signum() > 0;
                    this.sin = cosh;
                    this.sin2 = cosh.multiply(cosh);
                    this.cos2 = sinh.multiply(sinh).negate();
                    return;
                }
            }
            this.negated = false;
            this.conjugated = false;
            if (ApfloatMath.abs(real).compareTo(halfPi) > 0)
            {
                // The quotient with all digits of φ: next to (k + 1/2) π a shorter one rounds as a tie, and HALF_EVEN then leaves Re r outside of the strip
                Apfloat quotient = ApfloatHelperShim.ensurePrecision(real, reductionPrecision).divide(pi);
                Apint k = ApfloatMath.roundToInteger(quotient, RoundingMode.HALF_EVEN);
                Apfloat reduced = ApfloatHelperShim.ensurePrecision(real, reductionPrecision).subtract(k.multiply(pi));
                if (reduced.compareTo(halfPi) > 0)
                {
                    k = k.add(ApfloatHelperShim.ONES[radix]);
                }
                else if (reduced.compareTo(halfPi.negate()) < 0)
                {
                    k = k.subtract(ApfloatHelperShim.ONES[radix]);
                }
                this.k = k;
                r = r.subtract(this.k.multiply(pi));
            }
            else
            {
                this.k = ApfloatHelperShim.ZEROS[radix];
            }
            r = (r.isZero() ? r : ApfloatHelperShim.ensurePrecision(r, workingPrecision));
            this.sin = (r.isZero() ? r : ApcomplexMath.sin(r));
            this.sin2 = this.sin.multiply(this.sin);
            Apcomplex difference = ensure(this.one.subtract(this.sin2), workingPrecision);
            if (difference.scale() < 0)
            {
                // 1 - sin^2 loses digits near ±π/2
                Apcomplex cos = ApcomplexMath.cos(r);
                difference = cos.multiply(cos);
            }
            this.cos2 = difference;
        }

        // 1 - m sin^2
        public Apcomplex Δ2(Apcomplex m)
            throws ApfloatRuntimeException
        {
            return ensure(this.one.subtract(m.multiply(this.sin2)), this.workingPrecision);
        }

        // Whether the functions are those of another amplitude, whose integral mirror() takes back to the one of r
        public boolean isMirrored()
        {
            return this.negated || this.conjugated;
        }

        // The Carlson forms take the limit from the side where cos^2 has a positive imaginary part, which is the
        // integral I(π/2 - i b) with b > 0. The one for π/2 + i b is its conjugate for real parameters, where
        // complete is null, and I(π/2 + i b) = 2 I(π/2) - I(π/2 - i b) for the other ones. I is an odd function
        public Apcomplex mirror(Apcomplex result, Apcomplex complete)
            throws ApfloatRuntimeException
        {
            if (this.conjugated)
            {
                result = (complete == null ? result.conj() : complete.multiply(new Apfloat(2, this.workingPrecision, this.one.radix())).subtract(result));
            }
            return (this.negated ? result.negate() : result);
        }

        public Apfloat twoK()
            throws ApfloatRuntimeException
        {
            return new Apfloat(2, this.workingPrecision, this.one.radix()).multiply(this.k);
        }

        public final long workingPrecision;
        public final Apfloat one;
        public final Apfloat three;
        public final Apint k;
        private final boolean negated;
        private final boolean conjugated;
        public final Apcomplex sin;
        public final Apcomplex sin2;
        public final Apcomplex cos2;
    }
}
