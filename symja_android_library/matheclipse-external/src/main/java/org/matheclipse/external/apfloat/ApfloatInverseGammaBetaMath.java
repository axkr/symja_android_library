package org.matheclipse.external.apfloat;

import java.math.RoundingMode;

import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.LossOfPrecisionException;

/**
 * Inverses of the regularized incomplete gamma and beta functions for {@link Apfloat}
 * arguments.<p>
 *
 * Each inverse is a root of <i>F</i>(<i>x</i>) - <i>p</i> for a function <i>F</i> which
 * increases from 0 to 1. The root is found by Newton's method, kept inside of the interval which
 * the signs of the residual leave, in the tail of the function which is the smaller one. The
 * incomplete functions themselves cancel heavily for large parameters, so the working precision
 * is raised until the function reproduces <i>p</i> at the root.
 */

public class ApfloatInverseGammaBetaMath
{
    private ApfloatInverseGammaBetaMath()
    {
    }

    // Extra digits of the working precision which are tried one after the other
    private static final long[] EXTRA_PRECISIONS = { 20, 100, 700, 3000 };

    private static final int MAX_STEPS = 400;

    // The root is found with this precision first, and then with about twice the digits in every step
    private static final long FIRST_PRECISION = 20;

    // An increasing function on an interval, with its derivative
    private interface Distribution
    {
        // Does the value increase with x?
        boolean isIncreasing();

        // { F(x), F'(x) }, or { 1 - F(x), F'(x) } for the upper tail
        Apfloat[] values(Apfloat x, FixedPrecisionApfloatHelper helper);

        // The upper end of the interval, or null if it is infinite
        Apfloat upperEnd(int radix);

        // A first approximation of the root, from the leading term of the function in its small tail
        Apfloat seed(Apfloat target, FixedPrecisionApfloatHelper helper);
    }

    /**
     * Inverse of the regularized incomplete beta function: the <i>x</i> with
     * <i>I<sub>x</sub></i>(<i>a</i>, <i>b</i>) = <i>p</i>.
     *
     * @param p The value of the function, in [0, 1].
     * @param a The first parameter, which is positive.
     * @param b The second parameter, which is positive.
     * @param precision The precision of the result.
     * @param seed An approximation of the result, or <code>NaN</code> if there is none.
     *
     * @return The inverse.
     *
     * @throws ArithmeticException If the arguments are not in their ranges.
     * @throws LossOfPrecisionException If the incomplete beta function loses more digits than are tried.
     *
     * @see <a href="https://dlmf.nist.gov/8.17">DLMF 8.17</a>
     */

    public static Apfloat inverseBetaRegularized(Apfloat p, Apfloat a, Apfloat b, long precision, double seed)
        throws ArithmeticException, ApfloatRuntimeException
    {
        int radix = p.radix();
        Apint one = ApfloatHelperShim.ONES[radix];
        if (a.signum() <= 0 || b.signum() <= 0 || p.signum() < 0 || p.compareTo(one) > 0)
        {
            throw new ArithmeticException("Inverse beta of arguments which are not in their ranges");
        }
        if (p.signum() == 0)
        {
            return p;
        }
        Apfloat complement = one.subtract(p.precision(Math.max(p.precision(), ApfloatHelperShim.extendPrecision(precision))));
        if (complement.signum() == 0)
        {
            return new Apfloat(1, precision, radix);
        }
        Apfloat small = new Apfloat("1e-3", Apfloat.DEFAULT, radix);
        FixedPrecisionApfloatHelper estimate = new FixedPrecisionApfloatHelper(20);
        // A root next to 0 or 1 is looked for from there, also if the tail isn't the smaller one
        boolean nearZero = new Beta(a, b).seed(p, estimate).compareTo(small) < 0,
                nearOne = new Beta(b, a).seed(complement, estimate).compareTo(small) < 0;
        if (nearOne != nearZero ? nearOne : complement.compareTo(p) < 0)
        {
            // I_x(a, b) = 1 - I_(1-x)(b, a): the smaller tail keeps its digits
            Distribution reflected = new Beta(b, a);
            Apfloat y = inverse(reflected, complement, precision, 1.0 - seed),
                    x = one.subtract(y);
            if (x.scale() < 0)
            {
                // The difference has lost digits
                x = one.subtract(inverse(reflected, complement, precision - x.scale(), 1.0 - seed));
            }
            return ApfloatMath.roundToPrecision(x, precision, RoundingMode.HALF_EVEN);
        }
        return inverse(new Beta(a, b), p, precision, seed);
    }

    /**
     * Inverse of the regularized incomplete gamma function: the <i>x</i> with
     * <i>Q</i>(<i>a</i>, <i>x</i>) = <i>q</i> for the upper function, or with
     * <i>P</i>(<i>a</i>, <i>x</i>) = <i>q</i> for the lower one.
     *
     * @param a The parameter, which is positive.
     * @param q The value of the function, in (0, 1) for the upper function and in [0, 1) for the lower one.
     * @param upper Whether the upper function <i>Q</i> is inverted.
     * @param precision The precision of the result.
     * @param seed An approximation of the result, or <code>NaN</code> if there is none.
     *
     * @return The inverse.
     *
     * @throws ArithmeticException If the arguments are not in their ranges, or if the result is infinite.
     * @throws LossOfPrecisionException If the incomplete gamma function loses more digits than are tried.
     *
     * @see <a href="https://dlmf.nist.gov/8.2">DLMF 8.2</a>
     */

    public static Apfloat inverseGammaRegularized(Apfloat a, Apfloat q, boolean upper, long precision, double seed)
        throws ArithmeticException, ApfloatRuntimeException
    {
        int radix = q.radix();
        Apint one = ApfloatHelperShim.ONES[radix];
        if (a.signum() <= 0 || q.signum() < 0 || q.compareTo(one) > 0)
        {
            throw new ArithmeticException("Inverse gamma of arguments which are not in their ranges");
        }
        Apfloat complement = one.subtract(q.precision(Math.max(q.precision(), ApfloatHelperShim.extendPrecision(precision))));
        if ((upper ? complement : q).signum() == 0)
        {
            return ApfloatHelperShim.ZEROS[radix];
        }
        if ((upper ? q : complement).signum() == 0)
        {
            throw new ArithmeticException("Inverse gamma is infinite");
        }
        // The lower function is inverted for a small P, and the upper one for a small Q
        boolean smallUpper = (upper ? q.compareTo(complement) <= 0 : complement.compareTo(q) < 0);
        Apfloat target = (smallUpper == upper ? q : complement);
        return inverse(new Gamma(a, smallUpper), target, precision, seed);
    }

    /**
     * Inverse of the generalized regularized incomplete beta function: the <i>x</i> with
     * <i>I<sub>x</sub></i>(<i>a</i>, <i>b</i>) = <i>I<sub>z1</sub></i>(<i>a</i>, <i>b</i>) + <i>z2</i>.
     *
     * @param z1 The lower limit of the integral.
     * @param z2 The value of the generalized function.
     * @param a The first parameter, which is positive.
     * @param b The second parameter, which is positive.
     * @param precision The precision of the result.
     *
     * @return The inverse.
     */

    public static Apfloat inverseBetaRegularized(Apfloat z1, Apfloat z2, Apfloat a, Apfloat b, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        if (z2.signum() == 0)
        {
            return z1;
        }
        if (z1.signum() == 0)
        {
            return inverseBetaRegularized(z2, a, b, precision, Double.NaN);
        }
        int radix = z1.radix();
        Apint one = ApfloatHelperShim.ONES[radix];
        long workingPrecision = ApfloatHelperShim.extendPrecision(precision);
        FixedPrecisionApfloatHelper helper = new FixedPrecisionApfloatHelper(workingPrecision);
        if (z1.compareTo(one) == 0)
        {
            // I_z1 is 1 and the target 1 + z2 with a negative z2: by I_x(a, b) = 1 - I_(1-x)(b, a) the small -z2 keeps its digits
            Apfloat reflected = inverseBetaRegularized(z2.negate(), b, a, workingPrecision, Double.NaN);
            return ApfloatMath.roundToPrecision(one.subtract(reflected), precision, RoundingMode.HALF_EVEN);
        }
        // The smaller tail keeps the digits: I_x(a, b) or I_(1-x)(b, a) = 1 - I_x(a, b)
        Apfloat target = helper.add(new Beta(a, b).values(z1, helper)[0], z2);
        if (target.compareTo(helper.divide(one, new Apint(2, radix))) <= 0)
        {
            return inverseBetaRegularized(target, a, b, precision, Double.NaN);
        }
        Apfloat complement = helper.subtract(new Beta(b, a).values(helper.subtract(one, z1), helper)[0], z2),
                y = inverseBetaRegularized(complement, b, a, workingPrecision, Double.NaN);
        return ApfloatMath.roundToPrecision(one.subtract(y), precision, RoundingMode.HALF_EVEN);
    }

    /**
     * Inverse of the generalized regularized incomplete gamma function: the <i>x</i> with
     * <i>Q</i>(<i>a</i>, <i>z1</i>) - <i>Q</i>(<i>a</i>, <i>x</i>) = <i>z2</i>.
     *
     * @param a The parameter, which is positive.
     * @param z1 The lower limit of the integral.
     * @param z2 The value of the generalized function.
     * @param precision The precision of the result.
     *
     * @return The inverse.
     */

    public static Apfloat inverseGammaRegularized(Apfloat a, Apfloat z1, Apfloat z2, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        if (z1.signum() == 0)
        {
            // Q(a, 0) is 1, so this is the inverse of the lower function, which keeps the digits of a small z2
            return inverseGammaRegularized(a, z2, false, precision, Double.NaN);
        }
        FixedPrecisionApfloatHelper helper = new FixedPrecisionApfloatHelper(ApfloatHelperShim.extendPrecision(precision));
        // The smaller tail keeps the digits: P(a, x) = P(a, z1) + z2 or Q(a, x) = Q(a, z1) - z2
        Apint one = ApfloatHelperShim.ONES[z1.radix()];
        Apfloat p = helper.add(new Gamma(a, false).values(z1, helper)[0], z2);
        if (p.compareTo(helper.divide(one, new Apint(2, z1.radix()))) <= 0)
        {
            return inverseGammaRegularized(a, p, false, precision, Double.NaN);
        }
        return inverseGammaRegularized(a, helper.subtract(new Gamma(a, true).values(z1, helper)[0], z2), true, precision, Double.NaN);
    }

    // The root of F(x) = target for the lower, or 1 - F(x) = target for the upper function
    private static Apfloat inverse(Distribution distribution, Apfloat target, long precision, double seed)
    {
        // Newton's method doubles the digits with every step: only the last ones need all of them
        long first = precision;
        while (first > 2 * FIRST_PRECISION)
        {
            first = first / 2 + 5;
        }
        Apfloat x = (seed > 0.0 && !Double.isInfinite(seed) ? new Apfloat(seed, 17, target.radix()) : null);
        while (first < precision)
        {
            try
            {
                x = solve(distribution, target, first, x, new FixedPrecisionApfloatHelper(ApfloatHelperShim.extendPrecision(first)));
            }
            catch (LossOfPrecisionException lope)
            {
                // The next precision starts from the value there is
            }
            first = Math.min(precision, 2 * first - 10);
        }
        ApfloatRuntimeException failure = null;
        for (long extraPrecision : EXTRA_PRECISIONS)
        {
            long workingPrecision = ApfloatHelperShim.extendPrecision(precision, extraPrecision);
            FixedPrecisionApfloatHelper helper = new FixedPrecisionApfloatHelper(workingPrecision);
            try
            {
                x = solve(distribution, target, precision, x, helper);
                if (isVerified(distribution, x, target, precision, helper))
                {
                    return ApfloatMath.roundToPrecision(x, precision, RoundingMode.HALF_EVEN);
                }
            }
            catch (LossOfPrecisionException lope)
            {
                // The function is not computable at this working precision
                failure = lope;
            }
        }
        throw (failure != null ? failure : new LossOfPrecisionException("Complete loss of accurate digits"));
    }

    // Newton's method, with a bisection step whenever it would leave the interval which the signs of the residual leave. It starts from x, or from the seed of the distribution if x is null
    private static Apfloat solve(Distribution distribution, Apfloat target, long precision, Apfloat x, FixedPrecisionApfloatHelper helper)
    {
        int radix = target.radix();
        Apint two = new Apint(2, radix);
        Apfloat lower = ApfloatHelperShim.ZEROS[radix],
                upper = distribution.upperEnd(radix);
        if (x == null || upper != null && x.compareTo(upper) >= 0)
        {
            x = distribution.seed(target, helper);
        }
        // Two numbers are only compared to the digits which both of them have
        x = helper.valueOf(x);
        // A Newton step of this relative size leaves an error of about its square; isVerified() checks the last one
        long lastStep = Math.min(precision + 2, precision / 2 + 10);
        int shrinkings = 0;
        for (int step = 0; step < MAX_STEPS; step++)
        {
            ApfloatHelperShim.checkInterrupted();
            Apfloat[] values = distribution.values(x, helper);
            Apfloat residual = (distribution.isIncreasing() ? helper.subtract(values[0], target) : helper.subtract(target, values[0])),
                    density = values[1];
            if (residual.signum() == 0)
            {
                return x;
            }
            Apfloat change = (density.signum() == 0 ? null : helper.divide(residual, density));
            if (change != null && change.scale() < x.scale() - precision - 2)
            {
                // At the root the sign of the residual is a rounding error, which says nothing about the interval
                return helper.subtract(x, change);
            }
            if (residual.signum() > 0)
            {
                upper = x;
            }
            else
            {
                lower = x;
            }
            Apfloat next = (change == null ? null : helper.subtract(x, change));
            boolean newton = (next != null && next.compareTo(lower) > 0 && (upper == null || next.compareTo(upper) < 0));
            if (upper == null)
            {
                // No upper end yet: at most twice as far, a step from the flat part of the function goes anywhere
                Apfloat twice = helper.multiply(x, two);
                if (!newton || next.compareTo(twice) > 0)
                {
                    newton = false;
                    next = twice;
                }
            }
            else if (!newton)
            {
                if (lower.signum() == 0 && upper.compareTo(ApfloatHelperShim.ONES[radix]) <= 0)
                {
                    // Towards zero with factors 1/2, 1/4, 1/16, ...: the root may have any exponent
                    next = helper.divide(upper, ApfloatMath.pow(new Apfloat(2, helper.precision(), radix), 1L << Math.min(shrinkings++, 40)));
                }
                else
                {
                    // Outside of the interval: its middle, in the geometric sense if the ends are far apart
                    next = (lower.signum() > 0 && upper.compareTo(helper.multiply(lower, new Apint(4, radix))) > 0 ?
                            helper.sqrt(helper.multiply(lower, upper)) :
                            helper.divide(helper.add(lower, upper), two));
                }
            }
            x = next;
            if (newton && change.scale() < x.scale() - lastStep)
            {
                return x;
            }
        }
        throw new LossOfPrecisionException("Inverse doesn't converge");
    }

    // Does the function reproduce the target at the root?
    private static boolean isVerified(Distribution distribution, Apfloat x, Apfloat target, long precision, FixedPrecisionApfloatHelper helper)
    {
        Apfloat difference = helper.subtract(distribution.values(x, helper)[0], target);
        return difference.signum() == 0 || difference.scale() <= target.scale() - precision;
    }

    // I_x(a, b) on (0, 1)
    private static class Beta
        implements Distribution
    {
        Beta(Apfloat a, Apfloat b)
        {
            this.a = a;
            this.b = b;
        }

        public boolean isIncreasing()
        {
            return true;
        }

        public Apfloat[] values(Apfloat x, FixedPrecisionApfloatHelper helper)
        {
            Apfloat oneMinusX = helper.subtract(ApfloatHelperShim.ONES[x.radix()], x);
            Apfloat[] values = ApcomplexBetaMath.betaRegularized(x, this.a, this.b, helper.precision(), this::logBeta);
            if (values == null)
            {
                Apfloat factor = helper.multiply(helper.pow(x, this.a), helper.pow(oneMinusX, this.b)),
                        constant = helper.exp(logBeta(helper.precision()));
                values = new Apfloat[] { helper.divide(helper.beta(x, this.a, this.b), constant), helper.divide(factor, constant) };
            }
            return new Apfloat[] { values[0], helper.divide(values[1], helper.multiply(x, oneMinusX)) };
        }

        public Apfloat upperEnd(int radix)
        {
            return ApfloatHelperShim.ONES[radix];
        }

        public Apfloat seed(Apfloat target, FixedPrecisionApfloatHelper helper)
        {
            // I_x(a, b) ~ x^a / (a B(a, b))
            int radix = target.radix();
            Apfloat half = helper.divide(ApfloatHelperShim.ONES[radix], new Apint(2, radix)),
                    x = helper.exp(helper.divide(helper.add(helper.log(helper.multiply(target, this.a)), logBeta(helper.precision())), this.a));
            return (x.compareTo(half) < 0 ? x : half);
        }

        // log(B(a, b)) with at least the precision
        private Apfloat logBeta(long precision)
        {
            if (this.logBeta == null || this.logBetaPrecision < precision)
            {
                // The precision depends on the digits of x a little: some more save the next calculation
                this.logBetaPrecision = precision + 10;
                this.logBeta = ApcomplexBetaMath.logBeta(this.a, this.b, this.logBetaPrecision);
            }
            return this.logBeta;
        }

        private final Apfloat a,
                              b;
        private Apfloat logBeta;
        private long logBetaPrecision;
    }

    // P(a, x) on (0, infinity), or Q(a, x)
    private static class Gamma
        implements Distribution
    {
        // The most terms of the series
        private static final int MAX_TERMS = 200000;

        Gamma(Apfloat a, boolean upper)
        {
            this.a = a;
            this.upper = upper;
        }

        public boolean isIncreasing()
        {
            return !this.upper;
        }

        public Apfloat[] values(Apfloat x, FixedPrecisionApfloatHelper helper)
        {
            Apfloat factor = factor(x, helper);
            return new Apfloat[] { value(x, factor, helper), helper.divide(helper.multiply(factor, this.a), x) };
        }

        private Apfloat value(Apfloat x, Apfloat factor, FixedPrecisionApfloatHelper helper)
        {
            Apint one = ApfloatHelperShim.ONES[x.radix()];
            // More than 7 standard deviations above the mean the upper tail is tiny
            FixedPrecisionApfloatHelper estimate = new FixedPrecisionApfloatHelper(20);
            boolean tail = estimate.subtract(x, this.a).compareTo(estimate.multiply(new Apint(10, x.radix()), estimate.sqrt(estimate.add(this.a, one)))) > 0;
            Apfloat value = (this.upper && tail ? upper(x, factor, helper) : lower(x, factor, helper));
            if (value != null)
            {
                return (this.upper && !tail ? helper.subtract(one, value) : value);
            }
            Apfloat incomplete = (this.upper ? helper.gamma(this.a, x) : helper.gamma(this.a, ApfloatHelperShim.ZEROS[x.radix()], x));
            return helper.divide(incomplete, helper.gamma(this.a));
        }

        // P(a, x) = x^a e^(-x) / Gamma(a + 1) (1 + x/(a + 1) + x^2/((a + 1)(a + 2)) + ...), whose terms are positive, or null
        // if there are too many of them. See https://dlmf.nist.gov/8.11#E4
        private Apfloat lower(Apfloat x, Apfloat factor, FixedPrecisionApfloatHelper helper)
        {
            Apfloat limit = helper.add(helper.multiply(this.a, new Apint(2, x.radix())), new Apint(1000, x.radix()));
            if (this.a.scale() > 9 || x.compareTo(limit) > 0)
            {
                return null;
            }
            Apint one = ApfloatHelperShim.ONES[x.radix()];
            Apfloat term = one,
                    sum = one,
                    shifted = this.a;
            for (int n = 0; n < MAX_TERMS; n++)
            {
                shifted = helper.add(shifted, one);
                term = helper.divide(helper.multiply(term, x), shifted);
                sum = helper.add(sum, term);
                if (x.compareTo(shifted) < 0 && term.scale() < sum.scale() - helper.precision() - Math.max(0, this.a.scale()))
                {
                    return helper.multiply(factor, sum);
                }
            }
            return null;
        }

        // The continued fraction of Q(a, x) by the modified Lentz algorithm, or null if it doesn't converge.
        // See https://dlmf.nist.gov/8.9#E2
        private Apfloat upper(Apfloat x, Apfloat factor, FixedPrecisionApfloatHelper helper)
        {
            int radix = x.radix();
            Apint one = ApfloatHelperShim.ONES[radix],
                  two = new Apint(2, radix);
            Apfloat tolerance = ApfloatMath.scale(one, 3 - helper.precision()),
                    tiny = ApfloatMath.scale(one, -2 * helper.precision()),
                    b = helper.subtract(helper.add(x, one), this.a),
                    c = helper.divide(one, tiny),
                    d = helper.divide(one, b),
                    fraction = d;
            for (int n = 1; n < MAX_TERMS; n++)
            {
                Apint nn = new Apint(n, radix);
                Apfloat numerator = helper.multiply(nn, helper.subtract(this.a, nn));
                b = helper.add(b, two);
                d = helper.add(helper.multiply(numerator, d), b);
                d = helper.divide(one, (d.signum() == 0 ? tiny : d));
                c = helper.add(b, helper.divide(numerator, c));
                c = (c.signum() == 0 ? tiny : c);
                Apfloat delta = helper.multiply(d, c);
                fraction = helper.multiply(fraction, delta);
                if (ApfloatMath.abs(helper.subtract(delta, one)).compareTo(tolerance) <= 0)
                {
                    return helper.multiply(helper.multiply(factor, this.a), fraction);
                }
            }
            return null;
        }

        // x^a e^(-x) / Gamma(a + 1)
        private Apfloat factor(Apfloat x, FixedPrecisionApfloatHelper helper)
        {
            // The logarithms cancel in front of the decimal point
            FixedPrecisionApfloatHelper w = new FixedPrecisionApfloatHelper(helper.precision() + 5 + Math.max(0, Math.max(this.a.scale(), x.scale())));
            if (this.logConstant == null || this.constantPrecision != helper.precision())
            {
                this.logConstant = new FixedPrecisionApfloatHelper(w.precision() + 5).logGamma(w.add(this.a, ApfloatHelperShim.ONES[x.radix()]));
                this.constantPrecision = helper.precision();
            }
            return w.exp(w.subtract(w.subtract(w.multiply(this.a, w.log(x)), x), this.logConstant));
        }

        public Apfloat upperEnd(int radix)
        {
            return null;
        }

        public Apfloat seed(Apfloat target, FixedPrecisionApfloatHelper helper)
        {
            // P(a, x) ~ x^a / Gamma(a + 1), and x is above the root of that
            Apint one = ApfloatHelperShim.ONES[target.radix()];
            Apfloat p = (this.upper ? helper.subtract(one, target) : target),
                    x = helper.exp(helper.divide(helper.add(helper.log(p), helper.logGamma(helper.add(this.a, one))), this.a));
            if (!this.upper || x.compareTo(new Apfloat("0.1", Apfloat.DEFAULT, target.radix())) < 0)
            {
                return x;
            }
            // Q(a, x) ~ x^(a-1) e^(-x) / Gamma(a)
            Apfloat tail = helper.add(helper.log(target), helper.logGamma(this.a)).negate();
            return (tail.compareTo(x) > 0 ? tail : x);
        }

        private final Apfloat a;
        private final boolean upper;
        private Apfloat logConstant;
        private long constantPrecision;
    }
}
