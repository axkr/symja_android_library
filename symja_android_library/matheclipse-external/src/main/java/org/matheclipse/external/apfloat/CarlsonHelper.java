package org.matheclipse.external.apfloat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatArithmeticException;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.InfiniteExpansionException;

/**
 * Helper class for Carlson's symmetric elliptic integrals.<p>
 *
 * The integrals are computed with the duplication algorithms of B. C. Carlson,
 * "Numerical computation of real or complex elliptic integrals", Numerical Algorithms 10
 * (1995), pp. 13-26. Every duplication takes three or four square roots and brings the
 * arguments nearer to each other by a factor of four. It is repeated until a series in the
 * remaining distances, whose terms come from a recurrence and are much cheaper than a
 * duplication, reaches the working precision with a number of terms which grows like the
 * square root of the precision.
 *
 * @implNote
 * This implementation is <i>slow</i>, meaning that it isn't a <i>fast algorithm</i>.
 * It is impractically slow beyond a precision of a few thousand digits.
 */

class CarlsonHelper
{
    private CarlsonHelper()
    {
    }

    // The natural logarithm of four, the factor by which the duplication contracts
    private static final double LOG4 = Math.log(4.0);

    // The number of terms of the final series is the square root of these numbers times the precision
    private static final double RF_TERMS = 10.0;
    private static final double RJ_TERMS = 20.0;

    // Most terms of the power series of the arc tangent, which is faster than the logarithm up to there
    private static final double RC_TERMS = 30.0;

    // Most extra digits for the cancellation of the terms of RG
    private static final long MAX_EXTRA_PRECISION = 1000;

    /**
     * R<sub>F</sub>(x, y, z).
     *
     * @param x The first argument.
     * @param y The second argument.
     * @param z The third argument.
     * @param precision The precision of the result.
     *
     * @return R<sub>F</sub>(x, y, z)
     *
     * @throws InfiniteExpansionException If the precision is infinite.
     * @throws ArithmeticException If more than one of the arguments is zero.
     */

    public static Apcomplex rf(Apcomplex x, Apcomplex y, Apcomplex z, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        checkPrecision(precision);
        if (zeros(x, y, z) >= 2)
        {
            throw new ApfloatArithmeticException("Carlson RF is infinite", "carlson.rf.infinite");
        }
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        x = ApfloatHelperShim.ensurePrecision(x, workingPrecision);
        y = ApfloatHelperShim.ensurePrecision(y, workingPrecision);
        z = ApfloatHelperShim.ensurePrecision(z, workingPrecision);
        return ApfloatHelperShim.limitPrecision(duplication(x, y, z, null, true, workingPrecision)[0], precision);
    }

    /**
     * R<sub>C</sub>(x, y) = R<sub>F</sub>(x, y, y). For a negative real <code>y</code>
     * the Cauchy principal value is returned.
     *
     * @param x The first argument.
     * @param y The second argument.
     * @param precision The precision of the result.
     *
     * @return R<sub>C</sub>(x, y)
     *
     * @throws InfiniteExpansionException If the precision is infinite.
     * @throws ArithmeticException If <code>y</code> is zero.
     */

    public static Apcomplex rc(Apcomplex x, Apcomplex y, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        checkPrecision(precision);
        if (y.isZero())
        {
            throw new ApfloatArithmeticException("Carlson RC is infinite", "carlson.rc.infinite");
        }
        if (y.imag().signum() == 0 && y.real().signum() < 0)
        {
            // The Cauchy principal value is sqrt(x / (x - y)) RC(x - y, -y)
            long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
            x = ApfloatHelperShim.ensurePrecision(x, workingPrecision);
            y = ApfloatHelperShim.ensurePrecision(y, workingPrecision);
            Apcomplex xy = ensure(x.subtract(y), workingPrecision);
            if (x.isZero())
            {
                return ApfloatHelperShim.ZEROS[x.radix()];
            }
            Apcomplex result = sqrt(x.divide(xy), workingPrecision).multiply(rf(xy, y.negate(), y.negate(), workingPrecision));
            return ApfloatHelperShim.limitPrecision(result, precision);
        }
        return rf(x, y, y, precision);
    }

    /**
     * R<sub>D</sub>(x, y, z) = R<sub>J</sub>(x, y, z, z).
     *
     * @param x The first argument.
     * @param y The second argument.
     * @param z The third argument.
     * @param precision The precision of the result.
     *
     * @return R<sub>D</sub>(x, y, z)
     *
     * @throws InfiniteExpansionException If the precision is infinite.
     * @throws ArithmeticException If <code>z</code> is zero or both <code>x</code> and <code>y</code> are zero.
     */

    public static Apcomplex rd(Apcomplex x, Apcomplex y, Apcomplex z, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return rfj(x, y, z, z, false, precision)[1];
    }

    /**
     * R<sub>F</sub>(x, y, z) and R<sub>D</sub>(x, y, z), which share their square roots.
     *
     * @param x The first argument.
     * @param y The second argument.
     * @param z The third argument.
     * @param precision The precision of the results.
     *
     * @return The array of R<sub>F</sub>(x, y, z) and R<sub>D</sub>(x, y, z)
     *
     * @throws InfiniteExpansionException If the precision is infinite.
     * @throws ArithmeticException If <code>z</code> is zero or both <code>x</code> and <code>y</code> are zero.
     */

    public static Apcomplex[] rfd(Apcomplex x, Apcomplex y, Apcomplex z, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return rfj(x, y, z, z, true, precision);
    }

    /**
     * R<sub>J</sub>(x, y, z, p).
     *
     * @param x The first argument.
     * @param y The second argument.
     * @param z The third argument.
     * @param p The fourth argument.
     * @param precision The precision of the result.
     *
     * @return R<sub>J</sub>(x, y, z, p); the Cauchy principal value for a negative <code>p</code>
     *
     * @throws InfiniteExpansionException If the precision is infinite.
     * @throws ArithmeticException If <code>p</code> is zero or more than one of <code>x</code>, <code>y</code> and <code>z</code> is zero.
     */

    public static Apcomplex rj(Apcomplex x, Apcomplex y, Apcomplex z, Apcomplex p, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return rfj(x, y, z, p, false, precision)[1];
    }

    /**
     * R<sub>F</sub>(x, y, z) and R<sub>J</sub>(x, y, z, p), which share their square roots.
     *
     * @param x The first argument.
     * @param y The second argument.
     * @param z The third argument.
     * @param p The fourth argument.
     * @param precision The precision of the results.
     *
     * @return The array of R<sub>F</sub>(x, y, z) and R<sub>J</sub>(x, y, z, p)
     *
     * @throws InfiniteExpansionException If the precision is infinite.
     * @throws ArithmeticException If <code>p</code> is zero or more than one of <code>x</code>, <code>y</code> and <code>z</code> is zero.
     */

    public static Apcomplex[] rfj(Apcomplex x, Apcomplex y, Apcomplex z, Apcomplex p, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        return rfj(x, y, z, p, true, precision);
    }

    // The array of RF, or null without withRF, and RJ
    private static Apcomplex[] rfj(Apcomplex x, Apcomplex y, Apcomplex z, Apcomplex p, boolean withRF, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        checkPrecision(precision);
        if (p.isZero() || zeros(x, y, z) >= 2)
        {
            throw new ApfloatArithmeticException("Carlson RJ is infinite", "carlson.rj.infinite");
        }
        int radix = x.radix();
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        x = ApfloatHelperShim.ensurePrecision(x, workingPrecision);
        y = ApfloatHelperShim.ensurePrecision(y, workingPrecision);
        z = ApfloatHelperShim.ensurePrecision(z, workingPrecision);
        p = ApfloatHelperShim.ensurePrecision(p, workingPrecision);

        // The integral, or the value on another sheet of it, and RF, which has no pole and needs no correction
        boolean duplicates = rjDuplicates(x, y, z, p);
        Apcomplex[] duplication = duplication(x, y, z, p, withRF || !duplicates, workingPrecision);
        Apcomplex result = duplication[1];
        // A negative p is a pole on the path of integration, of which the Cauchy principal value is taken;
        // not if one of the roots has its branch point on the path as well
        boolean principalValue = p.imag().signum() == 0 && p.real().signum() < 0 && !negative(x) && !negative(y) && !negative(z);
        if (duplicates)
        {
            if (principalValue)
            {
                // x, y and z are not negative: the residue is real, and passing the pole on either side adds an imaginary number
                result = result.real();
            }
        }
        else
        {
            // The duplication may end on another sheet. Then it differs from the integral by a multiple of the
            // residue at the pole, and a few digits of the integral tell which multiple. For a large p the integral is
            // 3 RF / p and a remainder of the size of the residue, which the few digits have to be of
            Apcomplex remainder = ensure(result.subtract(new Apfloat(3, workingPrecision, radix).multiply(duplication[0]).divide(p)), workingPrecision);
            boolean isRemainder = (logAbs(remainder) < logAbs(result));
            Apcomplex reference = rjPath(x, y, z, p, isRemainder, REFERENCE_PRECISION),
                      root = sqrt(ensure(x.subtract(p), workingPrecision), workingPrecision)
                             .multiply(sqrt(ensure(y.subtract(p), workingPrecision), workingPrecision))
                             .multiply(sqrt(ensure(z.subtract(p), workingPrecision), workingPrecision)),
                      // 2 pi i times the residue 3/2 / (sqrt(x - p) sqrt(y - p) sqrt(z - p))
                      unit = new Apcomplex(Apfloat.ZERO, new Apfloat(3, workingPrecision, radix).multiply(ApfloatMath.pi(workingPrecision, radix))).divide(root),
                      ratio = reference.subtract(isRemainder ? remainder : result).precision(REFERENCE_PRECISION).divide(unit.precision(REFERENCE_PRECISION));
            double multiple = Math.rint(ratio.real().doubleValue());
            if (Math.abs(ratio.real().doubleValue() - multiple) < 1.0e-6 && Math.abs(ratio.imag().doubleValue()) < 1.0e-6 && Math.abs(multiple) < 1.0e6)
            {
                result = (multiple == 0.0 ? result : result.add(unit.multiply(new Apfloat((long) multiple, workingPrecision, radix))));
            }
            else
            {
                result = rjPath(x, y, z, p, false, workingPrecision);
            }
            if (principalValue)
            {
                // The path passes above the pole, a path below it has 2 pi i times the residue more: the mean of the two
                result = result.add(unit.divide(new Apfloat(2, workingPrecision, radix)));
            }
        }
        return new Apcomplex[] { withRF ? ApfloatHelperShim.limitPrecision(duplication[0], precision) : null, ApfloatHelperShim.limitPrecision(result, precision) };
    }

    // The digits of the integral which decide the sheet
    private static final long REFERENCE_PRECISION = 12;

    // RJ as the integral from zero to a point N along a path, and the duplication for the rest, whose arguments are
    // in the right half plane. Or that minus 3 RF / p, where 1 / (t + p) in the integral is -t / (p (t + p))
    private static Apcomplex rjPath(Apcomplex x, Apcomplex y, Apcomplex z, Apcomplex p, boolean isRemainder, long workingPrecision)
    {
        x = partsPrecision(x, workingPrecision);
        y = partsPrecision(y, workingPrecision);
        z = partsPrecision(z, workingPrecision);
        p = partsPrecision(p, workingPrecision);
        Apcomplex[] arguments = { x, y, z, p };
        Apcomplex sum = ApfloatHelperShim.ZEROS[x.radix()],
                  start = sum;
        for (Apcomplex end : rjVertices(arguments, isRemainder, workingPrecision))
        {
            Apcomplex part = (workingPrecision == REFERENCE_PRECISION ? rjIntegral(arguments, start, end, isRemainder) : null);
            sum = sum.add(part == null ? rjIntegral(arguments, start, end, isRemainder, workingPrecision) : part);
            start = end;
        }
        Apcomplex[] rest = duplication(ensure(x.add(start), workingPrecision), ensure(y.add(start), workingPrecision), ensure(z.add(start), workingPrecision), ensure(p.add(start), workingPrecision), isRemainder, workingPrecision);
        sum = sum.add(rest[1]);
        return (isRemainder ? sum.subtract(new Apfloat(3, workingPrecision, x.radix()).multiply(rest[0]).divide(p)) : sum);
    }

    // z with each part to the precision: Apcomplex.precision() counts the digits relative to the larger part, so it turns an
    // imaginary part below 10^-precision of the real part into an exact zero, and an argument just off the negative real axis onto it
    private static Apcomplex partsPrecision(Apcomplex z, long precision)
    {
        return new Apcomplex(z.real().precision(precision), z.imag().precision(precision));
    }

    // The array of RF(x, y, z), if withRF is set, and RJ(x, y, z, p), if p is not null
    private static Apcomplex[] duplication(Apcomplex x, Apcomplex y, Apcomplex z, Apcomplex p, boolean withRF, long workingPrecision)
        throws ApfloatRuntimeException
    {
        int radix = x.radix();
        boolean withRJ = (p != null),
                isRD = (withRJ && p.equals(z));
        Apfloat one = new Apfloat(1, workingPrecision, radix),
                two = new Apfloat(2, workingPrecision, radix),
                quarter = one.divide(new Apfloat(4, workingPrecision, radix)),
                sixtyFourth = quarter.multiply(quarter).multiply(quarter);
        Apcomplex xyz = ensure(x.add(y).add(z), workingPrecision),
                  a0 = null,        // the mean of the arguments of RF
                  b0 = null,        // the mean of the arguments of RJ, with p counted twice
                  δ = null,
                  xm = x,
                  ym = y,
                  zm = z,
                  pm = p,
                  sum = ApfloatHelperShim.ZEROS[radix];
        double distanceA = Double.NEGATIVE_INFINITY,
               distanceB = Double.NEGATIVE_INFINITY;
        if (withRF)
        {
            a0 = xyz.divide(new Apfloat(3, workingPrecision, radix));
            distanceA = logDistance(a0, x, y, z);
        }
        if (withRJ)
        {
            b0 = ensure(xyz.add(two.multiply(p)), workingPrecision).divide(new Apfloat(5, workingPrecision, radix));
            distanceB = logDistance(b0, x, y, z, p);
            δ = (isRD ? ApfloatHelperShim.ZEROS[radix] : ensure(p.subtract(x), workingPrecision).multiply(ensure(p.subtract(y), workingPrecision)).multiply(ensure(p.subtract(z), workingPrecision)));
        }
        Apcomplex am = a0,
                  bm = b0;
        Apfloat power = one,        // 4^(-m)
                power3 = one;       // 4^(-3 m)
        // The terms of the series fall like the powers of the relative distance of the arguments from their mean. The
        // number of terms balances their cost and that of the duplications
        double digits = workingPrecision * Math.log(radix) + 2.0,
               target = -Math.max(1.0, Math.sqrt(digits / (withRJ && !isRD ? RJ_TERMS : RF_TERMS))),
               distance;
        for (long m = 0; ; m++)
        {
            ApfloatHelperShim.checkInterrupted();
            distance = Math.max(withRF ? distanceA - logAbs(am) : Double.NEGATIVE_INFINITY, withRJ ? distanceB - logAbs(bm) : Double.NEGATIVE_INFINITY) - m * LOG4;
            if (distance <= target && (distance <= -digits / 6.0 || isOffCut(am, bm, xm, ym, zm, pm)))
            {
                break;
            }
            Apcomplex sx = sqrt(xm, workingPrecision),
                      sy = sqrt(ym, workingPrecision),
                      sz = sqrt(zm, workingPrecision),
                      // sqrt(x) sqrt(y) + sqrt(x) sqrt(z) + sqrt(y) sqrt(z)
                      λ = sx.multiply(sy).add(sx.add(sy).multiply(sz));
            if (withRJ)
            {
                // e(m) = δ 4^(-3 m) / d(m)^2 and the term 4^(-m) RC(1, 1 + e(m)) / d(m)
                Apcomplex sp = (isRD ? sz : sqrt(pm, workingPrecision)),
                          dm = ensure(sp.add(sx), workingPrecision).multiply(ensure(sp.add(sy), workingPrecision)).multiply(ensure(sp.add(sz), workingPrecision)),
                          term = power.divide(dm);
                if (!δ.isZero())
                {
                    term = term.multiply(rc1(δ.multiply(power3).divide(dm.multiply(dm)), workingPrecision));
                }
                sum = sum.add(term);
                pm = ensure(pm.add(λ), workingPrecision).multiply(quarter);
                bm = ensure(bm.add(λ), workingPrecision).multiply(quarter);
                power3 = power3.multiply(sixtyFourth);
            }
            if (withRF)
            {
                am = ensure(am.add(λ), workingPrecision).multiply(quarter);
            }
            xm = ensure(xm.add(λ), workingPrecision).multiply(quarter);
            ym = ensure(ym.add(λ), workingPrecision).multiply(quarter);
            zm = ensure(zm.add(λ), workingPrecision).multiply(quarter);
            power = power.multiply(quarter);
        }

        long terms = (distance == Double.NEGATIVE_INFINITY ? 0 : (long) Math.ceil(digits / -distance));
        Apcomplex rf = null,
                  rj = null;
        if (withRF)
        {
            // X = (A0 - x) / (4^m Am), and the elementary symmetric polynomials of X, Y and Z, whose sum is zero
            Apcomplex t = power.divide(am),
                      X = ensure(a0.subtract(x), workingPrecision).multiply(t),
                      Y = ensure(a0.subtract(y), workingPrecision).multiply(t),
                      Z = X.add(Y).negate(),
                      XY = X.multiply(Y);
            Apcomplex[] e = { XY.subtract(Z.multiply(Z)), XY.multiply(Z) };
            rf = series(e, 1, terms, workingPrecision, radix).divide(sqrt(am, workingPrecision));
        }
        if (withRJ)
        {
            // The same for X, Y, Z and twice P
            Apfloat three = new Apfloat(3, workingPrecision, radix);
            Apcomplex t = power.divide(bm),
                      X = ensure(b0.subtract(x), workingPrecision).multiply(t),
                      Y = ensure(b0.subtract(y), workingPrecision).multiply(t),
                      Z = ensure(b0.subtract(z), workingPrecision).multiply(t),
                      P = X.add(Y).add(Z).divide(two).negate(),
                      XY = X.multiply(Y),
                      XYZ = XY.multiply(Z),
                      P2 = P.multiply(P),
                      P3 = P2.multiply(P),
                      E2 = XY.add(X.add(Y).multiply(Z)).subtract(three.multiply(P2)),
                      E2P = E2.multiply(P);
            Apcomplex[] e = { E2, XYZ.add(two.multiply(E2P)).add(new Apfloat(4, workingPrecision, radix).multiply(P3)),
                              two.multiply(XYZ).add(E2P).add(three.multiply(P3)).multiply(P), XYZ.multiply(P2) };
            // 4^(-m) Am^(-3/2) series + 6 sum
            rj = power.multiply(series(e, 3, terms, workingPrecision, radix)).divide(bm.multiply(sqrt(bm, workingPrecision))).add(new Apfloat(6, workingPrecision, radix).multiply(sum));
        }
        return new Apcomplex[] { rf, rj };
    }

    // The sum of a / (a + 2 N) T(N), DLMF 19.19.7 for RF with a = 1 and for RJ with a = 3, where T(N) are the
    // coefficients of the power series of (1 + e2 t^2 - e3 t^3 + e4 t^4 - e5 t^5)^(-1/2). The e are the elementary
    // symmetric polynomials of the relative distances from the mean. The derivative of the power series gives
    // 2 N T(N) = - sum of (2 N - j) (-1)^j e(j) T(N - j)
    private static Apcomplex series(Apcomplex[] e, int a, long terms, long workingPrecision, int radix)
        throws ApfloatRuntimeException
    {
        Apcomplex zero = ApfloatHelperShim.ZEROS[radix],
                  sum = new Apfloat(1, workingPrecision, radix);
        Apcomplex[] t = new Apcomplex[e.length + 2];        // t[j] is T(N - j)
        Arrays.fill(t, zero);
        t[1] = sum;
        for (long n = 1; n <= terms; n++)
        {
            Apcomplex next = zero;
            for (int j = 2; j < t.length; j++)
            {
                if (!t[j].isZero() && !e[j - 2].isZero())
                {
                    Apcomplex term = e[j - 2].multiply(t[j]).multiply(new Apfloat(2 * n - j, workingPrecision, radix));
                    next = ((j & 1) == 0 ? next.subtract(term) : next.add(term));
                }
            }
            if (!next.isZero())
            {
                next = ensure(next, workingPrecision).divide(new Apfloat(2 * n, workingPrecision, radix));
                sum = sum.add(next.multiply(new Apfloat(a, workingPrecision, radix)).divide(new Apfloat(a + 2 * n, workingPrecision, radix)));
            }
            System.arraycopy(t, 1, t, 2, t.length - 2);
            t[1] = next;
        }
        return ensure(sum, workingPrecision);
    }

    // Whether the arguments and their means are on one side of the negative real axis, the branch cut of the integrals:
    // the series about the means is the integral itself then. The means are near to the arguments, with an angle below
    // 30 degrees between them. The cut belongs to the upper side
    private static boolean isOffCut(Apcomplex am, Apcomplex bm, Apcomplex... arguments)
    {
        if ((am == null || am.real().signum() > 0) && (bm == null || bm.real().signum() > 0))
        {
            return true;
        }
        boolean upper = true,
                lower = true;
        for (Apcomplex t : arguments)
        {
            if (t != null)
            {
                upper = upper && t.imag().signum() >= 0;
                lower = lower && (t.imag().signum() < 0 || nonnegative(t));
            }
        }
        return upper || lower;
    }

    // Whether the duplication of RJ gives the integral over the positive real axis for these arguments
    private static boolean rjDuplicates(Apcomplex x, Apcomplex y, Apcomplex z, Apcomplex p)
    {
        if (x.real().signum() >= 0 && y.real().signum() >= 0 && z.real().signum() >= 0 && p.real().signum() > 0)
        {
            return true;
        }
        if (x.equals(p) || y.equals(p) || z.equals(p))
        {
            return true;
        }
        if (p.imag().signum() == 0 && nonnegative(x) && nonnegative(y) && nonnegative(z))
        {
            // the pole is on the path: the real part of the result is the principal value
            return true;
        }
        if (p.imag().signum() != 0 || p.real().signum() >= 0)
        {
            return nonnegative(x) && y.conj().equals(z)
                || nonnegative(y) && x.conj().equals(z)
                || nonnegative(z) && x.conj().equals(y);
        }
        return false;
    }

    private static boolean nonnegative(Apcomplex x)
    {
        return x.imag().signum() == 0 && x.real().signum() >= 0;
    }

    private static boolean negative(Apcomplex x)
    {
        return x.imag().signum() == 0 && x.real().signum() < 0;
    }

    // The vertices after zero of the path for the integral, which ends to the right of the negatives -a of all arguments.
    // The integrand has a branch point or the pole at -a, and a cut to the left of it. The path leaves zero into the
    // upper half plane, as a negative real argument is on its branch cut or a pole on the real axis. Below the cut of an
    // argument with a negative real and imaginary part it takes half of the distance from the real axis. It has a vertex
    // next to every -a: a singularity near the end of a line does no harm to the quadrature, one beside its middle does.
    // The remainder for a large p is a difference beyond the end, which is of the size of p therefore
    private static List<Apcomplex> rjVertices(Apcomplex[] arguments, boolean isRemainder, long workingPrecision)
    {
        int radix = arguments[0].radix();
        Apfloat zero = ApfloatHelperShim.ZEROS[radix],
                two = new Apfloat(2, workingPrecision, radix),
                re = zero,
                im = zero;
        List<Apcomplex> vertices = new ArrayList<>(),
                        left = new ArrayList<>();
        for (Apcomplex a : arguments)
        {
            if (a.real().signum() < 0)
            {
                left.add(a);
            }
        }
        left.sort((a, b) -> b.real().compareTo(a.real()));
        for (int i = 0; i < left.size(); i++)
        {
            Apfloat next = left.get(i).real().negate(),
                    height = null;
            for (Apcomplex a : left.subList(i, left.size()))
            {
                if (a.imag().signum() < 0)
                {
                    Apfloat half = a.imag().negate().divide(two);
                    height = (height == null || half.compareTo(height) < 0 ? half : height);
                }
            }
            Apfloat width = ensure(next.subtract(re), workingPrecision).real();
            if (width.signum() > 0)
            {
                // At an angle of 45 degrees up to the height, and then parallel to the real axis
                Apfloat top = ensure(im.add(width), workingPrecision).real();
                if (height != null && height.compareTo(top) < 0)
                {
                    if (height.compareTo(im) > 0)
                    {
                        vertices.add(new Apcomplex(ensure(re.add(height).subtract(im), workingPrecision).real(), height));
                    }
                    top = height;
                }
                re = next;
                im = top;
                vertices.add(new Apcomplex(re, im));
            }
        }
        Apfloat modulus = ApfloatHelperShim.ensurePrecision(ApcomplexMath.abs(arguments[3]), workingPrecision),
                length = (re.signum() == 0 || isRemainder && modulus.compareTo(re) > 0 ? modulus : re);
        vertices.add(new Apcomplex(ensure(re.add(length), workingPrecision).real(), ensure(im.add(length), workingPrecision).real()));
        return vertices;
    }

    // The integral over the line in machine numbers, which are enough to decide the sheet; null if the rule does not converge
    private static Apcomplex rjIntegral(Apcomplex[] arguments, Apcomplex start, Apcomplex end, boolean isRemainder)
    {
        int radix = start.radix(),
            size = arguments.length;
        // RJ is homogeneous of the degree -3/2: with a line of the length one the powers of the arguments are doubles
        Apcomplex line = end.subtract(start);
        Apfloat length = ApcomplexMath.abs(line);
        // the arguments moved to both ends of the line, and the ends, which a node near to an end needs without cancellation
        double[][][] shifted = new double[2][size + 1][];
        for (int i = 0; i <= size; i++)
        {
            Apcomplex a = (i < size ? arguments[i] : ApfloatHelperShim.ZEROS[radix]);
            shifted[0][i] = toDoubles(a.add(start).divide(length));
            shifted[1][i] = toDoubles(a.add(end).divide(length));
        }
        double[] p = toDoubles(arguments[size - 1].divide(length)),
                 direction = toDoubles(line.divide(length)),
                 sum = { 0, 0 },
                 previous = { 0, 0 };
        double step = 1;
        for (int level = 0; level <= 12; level++)
        {
            ApfloatHelperShim.checkInterrupted();
            for (int side = 0; side <= 1; side++)
            {
                // The terms rise before they fall if some arguments are much smaller than the line is long
                int small = 0;
                double last = 0;
                for (long k = (level == 0 && side == 1 ? 0 : 1); small < 3; k += (level == 0 ? 1 : 2))
                {
                    // the node is the part q / (1 + q) of the line from its nearer end
                    double u = step * k,
                           q = Math.exp(-Math.PI * Math.sinh(u)),
                           part = (side == 0 ? 1 : -1) * q / (1 + q),
                           re = direction[0] * part,
                           im = direction[1] * part;
                    if (q == 0)
                    {
                        break;
                    }
                    // the weight over sqrt(t + x) sqrt(t + y) sqrt(t + z) (t + p), one factor after the other: their product may underflow
                    double[] term = { Math.PI * Math.cosh(u) * q / ((1 + q) * (1 + q)), 0 };
                    for (int i = 0; i < size; i++)
                    {
                        double[] a = shifted[side][i];
                        divide(term, re + a[0], im + a[1], i < size - 1);
                    }
                    if (isRemainder)
                    {
                        double tr = re + shifted[side][size][0],
                               ti = im + shifted[side][size][1],
                               swap = term[1] * ti - term[0] * tr;
                        term[1] = -term[0] * ti - term[1] * tr;
                        term[0] = swap;
                        divide(term, p[0], p[1], false);
                    }
                    double modulus = Math.hypot(term[0], term[1]);
                    if (!Double.isFinite(modulus))
                    {
                        return null;
                    }
                    sum[0] += term[0];
                    sum[1] += term[1];
                    small = (modulus <= last && modulus < 1.0e-18 * Math.hypot(sum[0], sum[1]) ? small + 1 : 0);
                    last = modulus;
                }
            }
            // 3/2 times the sum, the step and the line
            double[] value = { 1.5 * step * (sum[0] * direction[0] - sum[1] * direction[1]), 1.5 * step * (sum[0] * direction[1] + sum[1] * direction[0]) };
            if (level > 0 && Math.hypot(value[0] - previous[0], value[1] - previous[1]) <= 1.0e-10 * Math.hypot(value[0], value[1]))
            {
                return new Apcomplex(new Apfloat(value[0], REFERENCE_PRECISION, radix), new Apfloat(value[1], REFERENCE_PRECISION, radix)).divide(length.multiply(ApfloatMath.sqrt(length)));
            }
            previous = value;
            step *= 0.5;
        }
        return null;
    }

    private static double[] toDoubles(Apcomplex z)
    {
        return new double[] { z.real().doubleValue(), z.imag().doubleValue() };
    }

    // Divides the complex number z by a = re + i im, or by the principal square root of a
    private static void divide(double[] z, double re, double im, boolean isRoot)
    {
        if (isRoot)
        {
            double larger = Math.sqrt(0.5 * (Math.hypot(re, im) + Math.abs(re))),
                   smaller = (larger == 0 ? 0 : 0.5 * Math.abs(im) / larger);
            boolean negative = (im < 0);
            im = (re < 0 ? larger : smaller);
            re = (re < 0 ? smaller : larger);
            im = (negative ? -im : im);
        }
        double modulus = Math.hypot(re, im),
               cos = re / modulus,
               sin = im / modulus,
               real = (z[0] * cos + z[1] * sin) / modulus;
        z[1] = (z[1] * cos - z[0] * sin) / modulus;
        z[0] = real;
    }

    // 3/2 times the integral of 1 / (sqrt(t + x) sqrt(t + y) sqrt(t + z) (t + p)) over the line from the start to the end,
    // by the tanh-sinh rule: x may be zero, which makes the integrand infinite at the start
    private static Apcomplex rjIntegral(Apcomplex[] arguments, Apcomplex start, Apcomplex end, boolean isRemainder, long workingPrecision)
    {
        int radix = start.radix(),
            size = arguments.length;
        long precision = ApfloatHelperShim.extendPrecision(workingPrecision, 10);
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(precision);
        Apfloat one = new Apfloat(1, precision, radix),
                two = new Apfloat(2, precision, radix),
                pi = h.pi(radix),
                step = one;
        double epsilon = -(precision + 5) * Math.log(radix);
        Apcomplex line = h.subtract(end, start),
                  sum = ApfloatHelperShim.ZEROS[radix],
                  previous = null;
        Apcomplex[][] shifted = new Apcomplex[2][size];
        for (int i = 0; i < size; i++)
        {
            shifted[0][i] = h.add(arguments[i], start);
            shifted[1][i] = h.add(arguments[i], end);
        }
        for (int level = 0; level <= 14; level++)
        {
            // every level halves the step and adds the nodes between the old ones
            for (int side = 0; side <= 1; side++)
            {
                int small = 0;
                double last = Double.NEGATIVE_INFINITY;
                for (long k = (level == 0 && side == 1 ? 0 : 1); small < 3; k += (level == 0 ? 1 : 2))
                {
                    ApfloatHelperShim.checkInterrupted();
                    Apfloat u = h.multiply(step, new Apfloat(k, precision, radix)),
                            // q = e^(-pi sinh(u)); the node is the part q / (1 + q) of the line from its nearer end
                            q = h.exp(h.multiply(pi, h.sinh(u)).negate()),
                            onePlusQ = h.add(one, q),
                            weight = h.divide(h.multiply(h.multiply(pi, h.cosh(u)), q), h.multiply(onePlusQ, onePlusQ));
                    Apcomplex t = h.multiply(line, h.divide(side == 0 ? q : q.negate(), onePlusQ)),
                              denominator = one;
                    for (int i = 0; i < size; i++)
                    {
                        Apcomplex a = h.add(t, shifted[side][i]);
                        denominator = h.multiply(denominator, i < size - 1 ? h.sqrt(a) : a);
                    }
                    if (isRemainder)
                    {
                        denominator = h.multiply(denominator, h.divide(arguments[size - 1], h.add(t, side == 0 ? start : end)).negate());
                    }
                    Apcomplex term = h.divide(weight, denominator);
                    sum = h.add(sum, term);
                    double modulus = logAbs(term);
                    small = (modulus <= last && modulus < logAbs(sum) + epsilon ? small + 1 : 0);
                    last = modulus;
                }
            }
            Apcomplex value = h.multiply(h.multiply(sum, step), h.multiply(line, new Apfloat("1.5", precision, radix)));
            if (previous != null && GuardDigitsHelper.agree(previous, value, workingPrecision))
            {
                return value;
            }
            previous = value;
            step = h.divide(step, two);
        }
        throw new ArithmeticException("Carlson RJ: the integral does not converge");
    }

    /**
     * R<sub>G</sub>(x, y, z).
     *
     * @param x The first argument.
     * @param y The second argument.
     * @param z The third argument.
     * @param precision The precision of the result.
     *
     * @return R<sub>G</sub>(x, y, z)
     *
     * @throws InfiniteExpansionException If the precision is infinite.
     */

    public static Apcomplex rg(Apcomplex x, Apcomplex y, Apcomplex z, long precision)
        throws ApfloatRuntimeException
    {
        checkPrecision(precision);
        int radix = x.radix();
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        Apfloat two = new Apfloat(2, workingPrecision, radix);
        if (zeros(x, y, z) >= 2)
        {
            // RG(0, 0, z) = sqrt(z) / 2
            Apcomplex result = sqrt(ApfloatHelperShim.ensurePrecision(x.add(y).add(z), workingPrecision), workingPrecision).divide(two);
            return ApfloatHelperShim.limitPrecision(result, precision);
        }
        // RG is symmetric. The formula below needs a nonzero z, and for arguments which are not negative its terms have
        // one sign if z is between the other two
        Apcomplex[] sorted = { x, y, z };
        Arrays.sort(sorted, (a, b) -> a.real().compareTo(b.real()));
        int middle = (sorted[1].isZero() ? 2 : 1);
        x = sorted[0];
        y = sorted[3 - middle];
        z = sorted[middle];
        for (long extraPrecision = ApfloatHelperShim.EXTRA_PRECISION; ; extraPrecision *= 2)
        {
            workingPrecision = ApfloatHelperShim.extendPrecision(precision, extraPrecision);
            x = ApfloatHelperShim.ensurePrecision(x, workingPrecision);
            y = ApfloatHelperShim.ensurePrecision(y, workingPrecision);
            z = ApfloatHelperShim.ensurePrecision(z, workingPrecision);
            // (z RF - (x - z) (y - z) RD / 3 + sqrt(x) sqrt(y) / sqrt(z)) / 2, DLMF 19.21.10: the root of the quotient x y / z is another branch for complex arguments
            Apcomplex[] carlson = rfd(x, y, z, workingPrecision);
            Apcomplex first = z.multiply(carlson[0]),
                      second = ensure(x.subtract(z), workingPrecision).multiply(ensure(y.subtract(z), workingPrecision)).multiply(carlson[1]).divide(new Apfloat(3, workingPrecision, radix)),
                      third = sqrt(x, workingPrecision).multiply(sqrt(y, workingPrecision)).divide(sqrt(z, workingPrecision)),
                      sum = first.subtract(second).add(third);
            // The digits which the sum of complex terms loses
            long loss = Math.max(first.scale(), third.isZero() ? first.scale() : third.scale()) - (sum.isZero() ? -workingPrecision : sum.scale());
            if (loss <= extraPrecision / 2 || extraPrecision > MAX_EXTRA_PRECISION)
            {
                return ApfloatHelperShim.limitPrecision(ensure(sum, workingPrecision).divide(two), precision);
            }
        }
    }

    // RC(1, 1 + e) = atan(sqrt(e)) / sqrt(e), which tends to 1 for e -> 0
    private static Apcomplex rc1(Apcomplex e, long workingPrecision)
        throws ApfloatRuntimeException
    {
        double terms = workingPrecision * Math.log(e.radix()) / -logAbs(e);
        if (terms >= 0.0 && terms <= RC_TERMS)
        {
            // 1 - e / 3 + e^2 / 5 - ..., where the arc tangent would lose the digits of a small complex e
            int radix = e.radix();
            Apfloat one = new Apfloat(1, workingPrecision, radix);
            Apcomplex sum = ApfloatHelperShim.ZEROS[radix];
            for (long k = (long) terms + 1; k >= 0; k--)
            {
                sum = one.divide(new Apfloat(2 * k + 1, workingPrecision, radix)).subtract(sum.multiply(e));
            }
            return sum;
        }
        Apcomplex s = sqrt(e, workingPrecision);
        return ApcomplexMath.atan(s).divide(s);
    }

    // The natural logarithm of the largest distance from the mean
    private static double logDistance(Apcomplex mean, Apcomplex... arguments)
        throws ApfloatRuntimeException
    {
        double distance = Double.NEGATIVE_INFINITY;
        for (Apcomplex t : arguments)
        {
            distance = Math.max(distance, logAbs(mean.subtract(t)));
        }
        return distance;
    }

    // The natural logarithm of the modulus, also where that is not a double
    static double logAbs(Apcomplex z)
        throws ApfloatRuntimeException
    {
        if (z.isZero())
        {
            return Double.NEGATIVE_INFINITY;
        }
        long scale = z.scale();
        return scale * Math.log(z.radix()) + Math.log(Math.hypot(ApfloatMath.scale(z.real(), -scale).doubleValue(), ApfloatMath.scale(z.imag(), -scale).doubleValue()));
    }

    static Apcomplex sqrt(Apcomplex z, long workingPrecision)
        throws ApfloatRuntimeException
    {
        if (z.isZero())
        {
            return z;
        }
        return ApcomplexMath.sqrt(ApfloatHelperShim.ensurePrecision(z, workingPrecision));
    }

    // The sums and differences are of numbers which are exact to the working precision
    private static Apcomplex ensure(Apcomplex z, long workingPrecision)
        throws ApfloatRuntimeException
    {
        return (z.isZero() ? z : ApfloatHelperShim.ensurePrecision(z, workingPrecision));
    }

    private static int zeros(Apcomplex x, Apcomplex y, Apcomplex z)
    {
        return (x.isZero() ? 1 : 0) + (y.isZero() ? 1 : 0) + (z.isZero() ? 1 : 0);
    }

    private static void checkPrecision(long precision)
        throws InfiniteExpansionException
    {
        if (precision == Apfloat.INFINITE)
        {
            throw new InfiniteExpansionException("Cannot calculate Carlson integral to infinite precision", "carlson.infinitePrecision");
        }
    }
}
