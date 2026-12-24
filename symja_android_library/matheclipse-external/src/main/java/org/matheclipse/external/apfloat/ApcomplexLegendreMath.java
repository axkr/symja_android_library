package org.matheclipse.external.apfloat;

import static org.matheclipse.external.apfloat.ApcomplexHypergeometricMath.checked;
import static org.matheclipse.external.apfloat.ApfloatNumbers.isReal;

import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.LossOfPrecisionException;

/**
 * Associated Legendre functions <i>P</i><sub>&nu;</sub><sup>&mu;</sup>(<i>z</i>) and
 * <i>Q</i><sub>&nu;</sub><sup>&mu;</sup>(<i>z</i>) of any degree and order.<p>
 *
 * The types 1 and 2 are the functions of the library with the factor
 * ((1 + <i>z</i>) / (1 - <i>z</i>))<sup>&mu;/2</sup>, which are real on (-1, 1). The type 3 has the
 * factor ((<i>z</i> + 1) / (<i>z</i> - 1))<sup>&mu;/2</sup> and is real on (1, &infin;).<p>
 *
 * The library returns 0 or no value where the terms for a large complex degree cancel all the
 * digits: these values are calculated with more digits, until two of them are the same.
 */

public class ApcomplexLegendreMath
{
    private ApcomplexLegendreMath()
    {
    }

    /**
     * Associated Legendre function of the first kind.
     *
     * @param ν The degree.
     * @param μ The order.
     * @param type The type 1, 2 or 3.
     * @param z The argument, not 1 or -1.
     * @param precision The precision of the result.
     *
     * @return <i>P</i><sub>&nu;</sub><sup>&mu;</sup>(<i>z</i>)
     */

    public static Apcomplex legendreP(Apcomplex ν, Apcomplex μ, int type, Apcomplex z, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        boolean real = isReal(ν) && isReal(μ) && isReal(z);
        if (type != 3)
        {
            return checked(h -> firstKind(h, ν, μ, z, real), precision, ν, μ);
        }
        // ((1-z)/(z-1))^(μ/2)
        Apcomplex phase = halfTurn(μ, isBelow(z), precision + ApfloatHelperShim.EXTRA_PRECISION);
        Apcomplex result = checked(h -> firstKind(h, ν, μ, z, real), precision, ν, μ).multiply(phase);
        return real(result, real && z.real().compareTo(Apfloat.ONE) > 0);
    }

    /**
     * Associated Legendre function of the second kind.
     *
     * @param ν The degree.
     * @param μ The order.
     * @param type The type 1, 2 or 3.
     * @param z The argument, not 1 or -1.
     * @param precision The precision of the result.
     *
     * @return <i>Q</i><sub>&nu;</sub><sup>&mu;</sup>(<i>z</i>)
     */

    public static Apcomplex legendreQ(Apcomplex ν, Apcomplex μ, int type, Apcomplex z, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        boolean real = isReal(ν) && isReal(μ) && isReal(z);
        if (type != 3)
        {
            return checked(h -> secondKind(h, ν, μ, z, real), precision, ν, μ);
        }
        // With c = ((1-z)/(z-1))^(μ/2) = e^(±i π μ/2) the definition of the type 3 by P^μ and P^(-μ),
        // e^(i π μ) π/2 csc(π μ) (P3^μ - Γ(ν+μ+1)/Γ(ν-μ+1) P3^(-μ)), is e^(i π μ)/c (Q2^μ ± i π/2 P2^μ),
        // which has no singularity at an integer μ. For a large |z| the two terms cancel.
        boolean below = isBelow(z);
        Apcomplex value = GuardDigitsHelper.evaluate(workingPrecision ->
        {
            FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
            Apcomplex p = firstKind(h, ν, μ, z, real).multiply(ApfloatMath.pi(workingPrecision)).divide(new Apint(2)),
                      iP = new Apcomplex(p.imag().negate(), p.real()),
                      q = secondKind(h, ν, μ, z, real);
            return halfTurn(μ, !below, workingPrecision).multiply(below ? q.add(iP) : q.subtract(iP));
        }, precision, ApfloatHelperShim.EXTRA_PRECISION, maxExtraPrecision(ν, μ, z));
        value = real(value, real && z.real().compareTo(Apfloat.ONE) > 0);
        Apcomplex turn = ApcomplexBesselMath.expPi(μ, true, precision + ApfloatHelperShim.EXTRA_PRECISION);
        return real(value.multiply(turn), turn.imag().signum() == 0 && isReal(value));
    }

    // The library's function: the method for real numbers throws an exception where the value is complex
    private static Apcomplex firstKind(FixedPrecisionApfloatHelper h, Apcomplex ν, Apcomplex μ, Apcomplex z, boolean real)
    {
        if (real)
        {
            try
            {
                return ApfloatNumbers.isZero(μ) ? h.legendreP(ν.real(), z.real()) : h.legendreP(ν.real(), μ.real(), z.real());
            }
            catch (LossOfPrecisionException lope)
            {
                throw lope;
            }
            catch (ArithmeticException ae)
            {
                // Not real
            }
        }
        return ApfloatNumbers.isZero(μ) ? h.legendreP(ν, z) : h.legendreP(ν, μ, z);
    }

    private static Apcomplex secondKind(FixedPrecisionApfloatHelper h, Apcomplex ν, Apcomplex μ, Apcomplex z, boolean real)
    {
        if (real)
        {
            try
            {
                return ApfloatNumbers.isZero(μ) ? h.legendreQ(ν.real(), z.real()) : h.legendreQ(ν.real(), μ.real(), z.real());
            }
            catch (LossOfPrecisionException lope)
            {
                throw lope;
            }
            catch (ArithmeticException ae)
            {
                // Not real
            }
        }
        return ApfloatNumbers.isZero(μ) ? h.legendreQ(ν, z) : h.legendreQ(ν, μ, z);
    }

    // Is the argument of 1-z greater than the one of z-1: z below the real axis, or on it right of 1?
    private static boolean isBelow(Apcomplex z)
    {
        int signum = z.imag().signum();
        return signum < 0 || signum == 0 && z.real().compareTo(Apfloat.ONE) > 0;
    }

    // e^(i π μ/2), or e^(-i π μ/2), exact for an integer μ
    private static Apcomplex halfTurn(Apcomplex μ, boolean positive, long precision)
    {
        return ApcomplexBesselMath.expPi(ApfloatHelperShim.ensurePrecision(μ, precision).divide(new Apint(2)), positive, precision);
    }

    // The digits which Q loses as a small difference of the growing functions: about |z + Sqrt(z^2-1)|^(2 ν)
    private static long maxExtraPrecision(Apcomplex ν, Apcomplex μ, Apcomplex z)
    {
        double size = 1.0 + ApfloatNumbers.magnitude(ν) + ApfloatNumbers.magnitude(μ),
               digits = Math.log10(2.0 + 2.0 * ApfloatNumbers.magnitude(z));
        return (long) Math.min(20000.0, 8.0 * (ApfloatHelperShim.EXTRA_PRECISION + 2.0 * size * digits));
    }

    // The value without the rounding error of an imaginary part which is zero
    private static Apcomplex real(Apcomplex z, boolean isReal)
    {
        return isReal ? z.real() : z;
    }
}
