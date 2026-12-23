package org.matheclipse.external.apfloat;

import static org.matheclipse.external.apfloat.ApfloatNumbers.isInteger;
import static org.matheclipse.external.apfloat.ApfloatNumbers.isReal;
import static org.matheclipse.external.apfloat.ApfloatNumbers.isZero;
import static org.matheclipse.external.apfloat.ApfloatNumbers.magnitude;

import java.util.Arrays;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApcomplexHelper;
import org.apfloat.FixedPrecisionApfloatHelper;

/**
 * The Mathieu characteristic values <code>MathieuCharacteristicA(r, q)</code>,
 * <code>MathieuCharacteristicB(r, q)</code> and the characteristic exponent
 * <code>MathieuCharacteristicExponent(a, q)</code>.
 *
 * <p>
 * A characteristic value is an eigenvalue <code>a</code> of the three term recurrence
 * <code>(a - s(k))*x(k) == q*(alpha(k)*x(k-1) + beta(k)*x(k+1))</code> for the Fourier coefficients
 * of the solution. An integer <code>r == n</code> has four such systems, one for each parity and
 * period (DLMF 28.4.5 - 28.4.8):
 *
 * <pre>
 * a(2m)   Cos(2*k*z)       s = (2k)^2,   the first coupling doubled
 * a(2m+1) Cos((2k+1)*z)    s = (2k+1)^2, s(0) = 1 + q
 * b(2m+1) Sin((2k+1)*z)    s = (2k+1)^2, s(0) = 1 - q
 * b(2m+2) Sin((2k+2)*z)    s = (2k+2)^2
 * </pre>
 *
 * and a non-integer <code>r</code> the two-sided system of the Floquet solution
 * <code>Sum(c(k)*Exp(I*(r+2*k)*z), k)</code> with <code>s = (r+2k)^2</code>, for which
 * <code>MathieuCharacteristicA</code> and <code>MathieuCharacteristicB</code> agree.
 *
 * <p>
 * For a real <code>q</code> the systems are symmetric, their eigenvalues are simple and keep their
 * order as <code>q</code> grows from <code>0</code>, where they are the <code>s(k)</code>. So the
 * characteristic value is the eigenvalue whose rank is the rank of <code>r^2</code> among the
 * <code>s(k)</code>: found in <code>double</code> by bisection with the Sturm sequence of the
 * truncated system and polished by Newton's method on its determinant at the working precision.
 * The eigenvector is concentrated at that rank, so that for a large <code>r</code> only the
 * equations around it are kept. A complex <code>q</code> or
 * <code>r</code> is reached by continuation along <code>t*q</code> from <code>t == 0</code>.
 *
 * <p>
 * The characteristic exponent <code>nu</code> comes from the monodromy,
 * <code>Cos(Pi*nu) == 2*y1(Pi/2)*y2'(Pi/2) - 1</code>, which fixes it up to sign and an even
 * integer. For real parameters the branch is the one on which <code>a</code> is increasing in
 * <code>nu</code>: counting the characteristic values below <code>a</code> tells which stability
 * band or gap it lies in, and <code>nu</code> is real in <code>(m, m+1)</code> in the <code>m</code>th
 * band and <code>m + I*mu</code> with <code>mu > 0</code> in the gap above it - continuous in
 * <code>q</code> from <code>Sqrt(a)</code> at <code>q == 0</code>. Complex parameters follow
 * <code>nu</code> by continuation from <code>Sqrt(a)</code>.
 */
final class MathieuCharacteristicHelper
{

    private static final int GUARD_DIGITS = MathieuFunctionHelper.GUARD_DIGITS;

    /** Precision of the continuation steps, which only have to stay on the branch. */
    private static final long STEP_PRECISION = 25L;

    private static final int MAX_NEWTON = 80;

    /** Most digits which are added for a characteristic value next to zero. */
    private static final long MAX_EXTRA_DIGITS = 10000L;

    /** Largest order of a characteristic value: the squares of the frequencies are held in a long. */
    private static final long MAX_ORDER = 1000000000L;

    /** The five recurrences. */
    private enum Kind
    {
        A_EVEN, A_ODD, B_ODD, B_EVEN, FLOQUET
    }

    /** A truncated recurrence and the rank of the eigenvalue asked for. */
    private static final class Problem
    {
        final Kind kind;
        /** the Floquet exponent, for {@link Kind#FLOQUET} */
        final Apcomplex r;
        /** the index of the first equation which is kept */
        final int first;
        final int size;
        /** the rank among the equations which are kept */
        final int target;

        Problem(Kind kind, Apcomplex r, int first, int size, int target)
        {
            this.kind = kind;
            this.r = r;
            this.first = first;
            this.size = size;
            this.target = target;
        }

        /** <code>s(j)</code> */
        Apcomplex diagonal(int j, Apcomplex q, FixedPrecisionApfloatHelper h)
        {
            long p = h.precision();
            long index = (long) j + first;
            switch (kind)
            {
                case A_EVEN:
                    return square(2L * index, p);
                case A_ODD:
                    return index == 0 ? h.add(new Apcomplex(new Apfloat(1, p)), q) : square(2L * index + 1, p);
                case B_ODD:
                    return index == 0 ? h.subtract(new Apcomplex(new Apfloat(1, p)), q) : square(2L * index + 1, p);
                case B_EVEN:
                    return square(2L * index + 2, p);
                default:
                    Apcomplex frequency = h.add(r, new Apcomplex(new Apfloat(2L * (j - offset()), p)));
                    return h.multiply(frequency, frequency);
            }
        }

        /** <code>q^2*alpha(j)*beta(j-1)</code>, the product of the couplings of <code>j-1</code> and <code>j</code> */
        Apcomplex coupling(int j, Apcomplex qSquared, FixedPrecisionApfloatHelper h)
        {
            if (isDoubledCoupling(j))
            {
                return h.add(qSquared, qSquared);
            }
            return qSquared;
        }

        boolean isDoubledCoupling(int j)
        {
            return kind == Kind.A_EVEN && j + first == 1;
        }

        int offset()
        {
            return kind == Kind.FLOQUET ? size / 2 : 0;
        }
    }

    private MathieuCharacteristicHelper()
    {
    }

    // ---------------------------------------------------------------------------------------------
    // characteristic values
    // ---------------------------------------------------------------------------------------------

    /** <code>MathieuCharacteristicA(r, q)</code>, or <code>null</code> if it could not be found. */
    public static Apcomplex characteristicA(Apcomplex r, Apcomplex q,
            FixedPrecisionApcomplexHelper h)
    {
        return characteristic(r, q, false, h);
    }

    /**
     * <code>MathieuCharacteristicB(r, q)</code>, or <code>null</code> if it could not be found - as
     * for <code>r == 0</code>, which has no odd periodic solution.
     */
    public static Apcomplex characteristicB(Apcomplex r, Apcomplex q,
            FixedPrecisionApcomplexHelper h)
    {
        return characteristic(r, q, true, h);
    }

    private static Apcomplex characteristic(Apcomplex r, Apcomplex q, boolean odd,
            FixedPrecisionApcomplexHelper h)
    {
        final long precision = h.precision();
        // both characteristic values are even in r
        if (r.real().signum() < 0 || (r.real().signum() == 0 && r.imag().signum() < 0))
        {
            r = r.negate();
        }
        final boolean integer = isInteger(r);
        if (odd && integer && r.real().signum() == 0)
        {
            return null;
        }
        if (isZero(q))
        {
            return h.multiply(r, r);
        }
        Problem problem;
        if (integer)
        {
            long n = r.real().longValue();
            if (n > MAX_ORDER)
            {
                return null;
            }
            int m = (int) (n / 2);
            if (!odd)
            {
                problem = n % 2 == 0 ? new Problem(Kind.A_EVEN, null, 0, 0, m)
                        : new Problem(Kind.A_ODD, null, 0, 0, m);
            }
            else
            {
                problem = n % 2 == 1 ? new Problem(Kind.B_ODD, null, 0, 0, m)
                        : new Problem(Kind.B_EVEN, null, 0, 0, m - 1);
            }
        }
        else
        {
            if (magnitude(r) > MAX_ORDER)
            {
                return null;
            }
            problem = new Problem(Kind.FLOQUET, r, 0, 0, 0);
        }
        Apcomplex a;
        try
        {
            a = characteristic(problem, r, q, precision);
            long missing = a == null || isZero(a) ? 0 : -a.scale();
            if (missing > 0)
            {
                // the error is relative to 1 or more: a small value needs more digits
                a = missing > MAX_EXTRA_DIGITS ? null : characteristic(problem, r, q, precision + missing);
            }
        }
        catch (ArithmeticException ex)
        {
            // a pivot vanished exactly
            return null;
        }
        if (a == null)
        {
            return null;
        }
        if (isReal(r) && isReal(q))
        {
            a = new Apcomplex(a.real());
        }
        return h.valueOf(a);
    }

    /** The characteristic value with an error of <code>10^-digits</code> relative to the larger one of its size and 1. */
    private static Apcomplex characteristic(Problem problem, Apcomplex r, Apcomplex q, long digits)
    {
        final Problem kept = truncated(problem, magnitude(r), magnitude(q), digits);
        final FixedPrecisionApfloatHelper wh = new FixedPrecisionApfloatHelper(digits + GUARD_DIGITS);
        final boolean real = isReal(r) && isReal(q);
        Apcomplex a = real ? fromSymmetricEigenvalues(kept, q) : continuation(kept, r, q);
        if (a != null)
        {
            a = newton(kept, q, wh.valueOf(a), digits, wh);
        }
        if (a != null && real && kept.kind == Kind.FLOQUET)
        {
            a = ofRank(kept, q, floquetRank(kept), a, digits, wh);
        }
        return a;
    }

    /**
     * The equations kept: the eigenvector is concentrated around the rank asked for, and
     * <code>Sqrt(|q|)</code> indices away from it its coefficients fall like
     * <code>q^k/(4^k*k!^2)</code> - faster still towards the lower indices of a large rank, where
     * the diagonal is farther apart.
     */
    private static Problem truncated(Problem problem, double r, double q, long precision)
    {
        double qSize = Math.max(1.0, q);
        int tail = (int) Math.ceil(Math.sqrt(qSize)) + MathieuFunctionHelper.decayLength(qSize, precision, 0) + 5;
        if (problem.kind == Kind.FLOQUET)
        {
            // the frequencies r + 2*k for k from -reach to reach: with the opposite frequency -r
            // while it is near enough to couple
            int center = (int) Math.ceil(r / 2.0);
            int reach = center > tail ? tail : center + tail;
            return new Problem(problem.kind, problem.r, 0, 2 * reach + 1, 0);
        }
        if (problem.target > tail)
        {
            return new Problem(problem.kind, null, problem.target - tail, 2 * tail + 1, tail);
        }
        return new Problem(problem.kind, null, 0, problem.target + tail + 1, problem.target);
    }

    /** The eigenvalue of rank <code>target</code> of the real symmetric truncated system. */
    private static Apcomplex fromSymmetricEigenvalues(Problem problem, Apcomplex q)
    {
        final int n = problem.size;
        final double qd = q.real().doubleValue();
        final FixedPrecisionApfloatHelper dh = new FixedPrecisionApfloatHelper(20);
        double[] main = new double[n];
        double[] secondarySquared = new double[n - 1];
        for (int j = 0; j < n; j++)
        {
            main[j] = problem.diagonal(j, new Apcomplex(new Apfloat(qd, 20)), dh).real().doubleValue();
        }
        for (int j = 1; j < n; j++)
        {
            secondarySquared[j - 1] = problem.isDoubledCoupling(j) ? 2.0 * qd * qd : qd * qd;
        }
        int target = problem.target;
        if (problem.kind == Kind.FLOQUET)
        {
            target = floquetRank(problem);
        }
        if (target >= n)
        {
            return null;
        }
        return new Apcomplex(new Apfloat(eigenvalue(main, secondarySquared, target)));
    }

    /**
     * The rank of <code>r^2</code> among the <code>(r+2*k)^2</code> which are kept, for a real order
     * <code>r</code> which is not an integer: the smaller ones are those with <code>-r < k < 0</code>.
     */
    private static int floquetRank(Problem problem)
    {
        return (int) Math.min(problem.offset(), problem.r.real().truncate().longValue());
    }

    /**
     * The eigenvalue of rank <code>target</code>, from the eigenvalue <code>a</code> which Newton's
     * method has found. For an order next to an integer two eigenvalues are closer to each other
     * than double values can tell, and <code>a</code> may be the wrong one of them.
     */
    private static Apcomplex ofRank(Problem problem, Apcomplex q, int target, Apcomplex a, long digits,
            FixedPrecisionApfloatHelper h)
    {
        Apfloat scale = h.abs(a);
        if (scale.compareTo(Apfloat.ONE) < 0)
        {
            scale = Apfloat.ONE;
        }
        final Apfloat error = h.multiply(new Apfloat("1e-" + digits, h.precision()), scale);
        Apfloat low = h.subtract(a.real(), error);
        Apfloat high = h.add(a.real(), error);
        boolean tooHigh = eigenvaluesBelow(problem, q, low, h) > target;
        boolean tooLow = !tooHigh && eigenvaluesBelow(problem, q, high, h) <= target;
        if (!tooHigh && !tooLow)
        {
            return a;
        }
        // enclose the eigenvalue
        Apfloat width = error;
        do
        {
            width = h.multiply(width, new Apfloat(16, h.precision()));
            if (tooHigh)
            {
                high = low;
                low = h.subtract(low, width);
            }
            else
            {
                low = high;
                high = h.add(high, width);
            }
        }
        while (tooHigh ? eigenvaluesBelow(problem, q, low, h) > target : eigenvaluesBelow(problem, q, high, h) <= target);
        final Apfloat half = new Apfloat("0.5", h.precision());
        while (h.subtract(high, low).compareTo(error) > 0)
        {
            Apfloat middle = h.multiply(half, h.add(low, high));
            if (eigenvaluesBelow(problem, q, middle, h) > target)
            {
                high = middle;
            }
            else
            {
                low = middle;
            }
        }
        return new Apcomplex(h.multiply(half, h.add(low, high)));
    }

    /** {@link #eigenvaluesBelow(double[], double[], double)} with the precision of the helper. */
    private static int eigenvaluesBelow(Problem problem, Apcomplex q, Apfloat x, FixedPrecisionApfloatHelper h)
    {
        final Apcomplex qSquared = h.multiply(q, q);
        int count = 0;
        Apfloat pivot = null;
        for (int j = 0; j < problem.size; j++)
        {
            if ((j & 255) == 0)
            {
                ApfloatHelperShim.checkInterrupted();
            }
            Apfloat next = h.subtract(problem.diagonal(j, q, h).real(), x);
            if (j > 0)
            {
                next = h.subtract(next, h.divide(problem.coupling(j, qSquared, h).real(), pivot));
            }
            if (next.signum() == 0)
            {
                // on an eigenvalue of the leading block: step off it
                next = new Apfloat("1e-" + h.precision(), h.precision());
            }
            if (next.signum() < 0)
            {
                count++;
            }
            pivot = next;
        }
        return count;
    }

    /**
     * The number of eigenvalues below <code>x</code> of the symmetric tridiagonal matrix with the
     * diagonal <code>main</code> and the squares <code>secondarySquared</code> of the entries next
     * to it: the number of negative pivots of the matrix shifted by <code>x</code> (the Sturm
     * sequence).
     */
    static int eigenvaluesBelow(double[] main, double[] secondarySquared, double x)
    {
        int count = 0;
        double pivot = 1.0;
        for (int j = 0; j < main.length; j++)
        {
            pivot = main[j] - x - (j == 0 ? 0.0 : secondarySquared[j - 1] / pivot);
            if (pivot == 0.0)
            {
                // on an eigenvalue of the leading block: step off it
                pivot = Math.ulp(Math.abs(main[j]) + Math.abs(x) + 1.0);
            }
            if (pivot < 0.0)
            {
                count++;
            }
        }
        return count;
    }

    /** The eigenvalue of rank <code>k</code>, counted from 0, by bisection. */
    static double eigenvalue(double[] main, double[] secondarySquared, int k)
    {
        // Gershgorin
        double low = Double.POSITIVE_INFINITY;
        double high = Double.NEGATIVE_INFINITY;
        for (int j = 0; j < main.length; j++)
        {
            double radius = (j == 0 ? 0.0 : Math.sqrt(secondarySquared[j - 1]))
                    + (j == main.length - 1 ? 0.0 : Math.sqrt(secondarySquared[j]));
            low = Math.min(low, main[j] - radius);
            high = Math.max(high, main[j] + radius);
        }
        for (int i = 0; i < 2000; i++)
        {
            double middle = 0.5 * (low + high);
            if (middle <= low || middle >= high)
            {
                break;
            }
            if (eigenvaluesBelow(main, secondarySquared, middle) > k)
            {
                high = middle;
            }
            else
            {
                low = middle;
            }
        }
        return 0.5 * (low + high);
    }

    /**
     * Follows the characteristic value from <code>s(target)</code> at <code>q == 0</code> along
     * <code>t*q</code>.
     */
    private static Apcomplex continuation(Problem problem, Apcomplex r, Apcomplex q)
    {
        final FixedPrecisionApfloatHelper sh = new FixedPrecisionApfloatHelper(STEP_PRECISION);
        final int steps = (int) Math.min(4000.0, 16.0 + Math.ceil(8.0 * magnitude(q)));
        Apcomplex previous = null;
        Apcomplex a = problem.kind == Kind.FLOQUET ? sh.multiply(r, r)
                : problem.diagonal(problem.target, Apcomplex.ZERO, sh);
        for (int i = 1; i <= steps; i++)
        {
            ApfloatHelperShim.checkInterrupted();
            Apcomplex t = new Apcomplex(sh.divide(new Apfloat(i, STEP_PRECISION),
                    new Apfloat(steps, STEP_PRECISION)));
            Apcomplex qt = sh.multiply(t, q);
            Apcomplex predicted = previous == null ? a : sh.subtract(sh.add(a, a), previous);
            Apcomplex next = newton(problem, qt, predicted, STEP_PRECISION - 5, sh);
            if (next == null)
            {
                return null;
            }
            previous = a;
            a = next;
        }
        return a;
    }

    /**
     * Newton's method on the determinant of <code>a - M</code>, whose logarithmic derivative is
     * <code>Sum(u'(j)/u(j))</code> over the pivots <code>u(j) = a - s(j) - p(j)/u(j-1)</code>.
     *
     * @return the root to <code>digits</code> digits, or <code>null</code> if Newton's method did not
     *         settle
     */
    private static Apcomplex newton(Problem problem, Apcomplex q, Apcomplex a, long digits,
            FixedPrecisionApfloatHelper h)
    {
        final long precision = h.precision();
        final int n = problem.size;
        final Apcomplex one = new Apcomplex(new Apfloat(1, precision));
        final Apcomplex qSquared = h.multiply(q, q);
        Apcomplex[] diagonal = new Apcomplex[n];
        Apcomplex[] coupling = new Apcomplex[n];
        for (int j = 0; j < n; j++)
        {
            diagonal[j] = problem.diagonal(j, q, h);
            coupling[j] = j == 0 ? Apcomplex.ZERO : problem.coupling(j, qSquared, h);
        }
        final Apfloat tolerance = new Apfloat("1e-" + (digits + 2), precision);
        for (int iteration = 0; iteration < MAX_NEWTON; iteration++)
        {
            ApfloatHelperShim.checkInterrupted();
            Apcomplex u = h.subtract(a, diagonal[0]);
            if (isZero(u))
            {
                // the first step from q == 0 of the lowest value: the logarithmic derivative has a pole there
                a = h.add(a, new Apcomplex(new Apfloat("1e-" + Math.max(1L, precision / 4), precision)));
                continue;
            }
            Apcomplex du = one;
            Apcomplex logDerivative = h.divide(du, u);
            for (int j = 1; j < n; j++)
            {
                Apcomplex ratio = h.divide(coupling[j], u);
                du = h.add(one, h.multiply(h.divide(ratio, u), du));
                u = h.subtract(h.subtract(a, diagonal[j]), ratio);
                logDerivative = h.add(logDerivative, h.divide(du, u));
            }
            Apcomplex delta = h.divide(one, logDerivative);
            a = h.subtract(a, delta);
            Apfloat scale = h.abs(a);
            if (scale.compareTo(Apfloat.ONE) < 0)
            {
                scale = Apfloat.ONE;
            }
            if (h.abs(delta).compareTo(h.multiply(tolerance, scale)) <= 0)
            {
                return a;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------------------------------
    // characteristic exponent
    // ---------------------------------------------------------------------------------------------

    /**
     * <code>MathieuCharacteristicExponent(a, q)</code>, or <code>null</code> if it could not be
     * determined.
     */
    public static Apcomplex characteristicExponent(Apcomplex a, Apcomplex q,
            FixedPrecisionApcomplexHelper h)
    {
        final long precision = h.precision();
        final FixedPrecisionApfloatHelper wh =
                new FixedPrecisionApfloatHelper(2 * precision + GUARD_DIGITS);
        Apcomplex nu;
        try
        {
            // far above q the exponent is found next to Sqrt(a), which is the branch of the two
            // other cases
            nu = isZero(q) ? wh.sqrt(a) : MathieuFunctionHelper.exponentNearSqrt(a, q, precision);
            if (nu == null)
            {
                nu = isReal(a) && isReal(q) ? realExponent(a, q, wh) : complexExponent(a, q, wh);
            }
        }
        catch (ArithmeticException ex)
        {
            return null;
        }
        if (nu == null)
        {
            return null;
        }
        return h.valueOf(nu);
    }

    /**
     * The exponent from the band or gap that <code>a</code> lies in, counted by the characteristic
     * values below it: <code>a(0) < b(1), a(1) < b(2), a(2) < ...</code> in increasing order are the
     * band edges <code>e(0) < e(1) < ...</code>, band <code>m</code> is
     * <code>(e(2m), e(2m+1))</code> with <code>nu</code> in <code>(m, m+1)</code>.
     */
    private static Apcomplex realExponent(Apcomplex a, Apcomplex q, FixedPrecisionApfloatHelper h)
    {
        Apcomplex cosine = MathieuFunctionHelper.cosPiNu(a, q, h);
        if (cosine == null)
        {
            return null;
        }
        Apcomplex reduced = h.divide(h.acos(cosine), new Apcomplex(h.pi()));
        int below = countCharacteristicValuesBelow(a.real(), q, h);
        if (below < 0)
        {
            return null;
        }
        Apfloat c = cosine.real();
        boolean stable = c.compareTo(Apfloat.ONE) <= 0 && c.compareTo(Apfloat.ONE.negate()) >= 0;
        if (stable)
        {
            Apfloat fraction = reduced.real();
            long m = below >= 1 ? (below - 1) / 2 : 0;
            Apfloat mm = new Apfloat(m, h.precision());
            return new Apcomplex(m % 2 == 0 ? h.add(mm, fraction)
                    : h.subtract(h.add(mm, new Apfloat(1, h.precision())), fraction));
        }
        // a gap: Cos(Pi*(p+I*mu)) == (-1)^p*Cosh(Pi*mu)
        long parity = c.signum() > 0 ? 0 : 1;
        long p;
        if (below % 2 == 0)
        {
            p = below / 2;
        }
        else
        {
            p = ((below - 1) / 2) % 2 == parity ? (below - 1) / 2 : (below + 1) / 2;
        }
        Apfloat mu = h.abs(reduced.imag());
        return new Apcomplex(new Apfloat(p, h.precision()), mu);
    }

    /**
     * How many of <code>a(0), b(1), a(1), b(2), ...</code> are smaller than <code>a</code>, or
     * <code>-1</code> if the systems would be too large.
     */
    private static int countCharacteristicValuesBelow(Apfloat a, Apcomplex q, FixedPrecisionApfloatHelper h)
    {
        final double ad = a.doubleValue();
        final double qd = q.real().doubleValue();
        // double values do not tell on which side of a characteristic value next to it a is
        final double error = 1e-13 * (Math.abs(ad) + 2.0 * Math.abs(qd) + 1.0);
        final int below = countCharacteristicValuesBelow(ad - error, qd);
        if (below < 0 || below == countCharacteristicValuesBelow(ad + error, qd))
        {
            return below;
        }
        final double qSize = Math.max(1.0, Math.abs(qd));
        final int size = (int) (Math.ceil(0.5 * Math.sqrt(Math.max(ad, 0.0) + 2.0 * qSize)) + Math.ceil(Math.sqrt(qSize)))
                + MathieuFunctionHelper.decayLength(qSize, h.precision(), 0) + 5;
        int count = 0;
        for (Kind kind : new Kind[] {Kind.A_EVEN, Kind.A_ODD, Kind.B_ODD, Kind.B_EVEN})
        {
            count += eigenvaluesBelow(new Problem(kind, null, 0, size, 0), q, a, h);
        }
        return count;
    }

    private static int countCharacteristicValuesBelow(double a, double q)
    {
        double reach = Math.sqrt(Math.max(a, 0.0) + 2.0 * Math.abs(q));
        double sizeD = Math.ceil(reach / 2.0) + Math.ceil(Math.sqrt(Math.abs(q))) + 20.0;
        if (sizeD > 200000.0)
        {
            return -1;
        }
        int size = (int) sizeD;
        int count = 0;
        for (Kind kind : new Kind[] {Kind.A_EVEN, Kind.A_ODD, Kind.B_ODD, Kind.B_EVEN})
        {
            double[] main = new double[size];
            double[] secondary = new double[size - 1];
            for (int j = 0; j < size; j++)
            {
                double k;
                switch (kind)
                {
                    case A_EVEN:
                        k = 2.0 * j;
                        break;
                    case B_EVEN:
                        k = 2.0 * j + 2.0;
                        break;
                    default:
                        k = 2.0 * j + 1.0;
                }
                main[j] = k * k;
            }
            if (kind == Kind.A_ODD)
            {
                main[0] += q;
            }
            else if (kind == Kind.B_ODD)
            {
                main[0] -= q;
            }
            Arrays.fill(secondary, q * q);
            if (kind == Kind.A_EVEN && size > 1)
            {
                secondary[0] = 2.0 * q * q;
            }
            count += eigenvaluesBelow(main, secondary, a);
        }
        return count;
    }

    /** Follows <code>nu</code> from <code>Sqrt(a)</code> at <code>q == 0</code> along <code>t*q</code>. */
    private static Apcomplex complexExponent(Apcomplex a, Apcomplex q,
            FixedPrecisionApfloatHelper h)
    {
        final FixedPrecisionApfloatHelper sh = new FixedPrecisionApfloatHelper(2 * STEP_PRECISION);
        final int steps = (int) Math.min(2000.0, 8.0 + Math.ceil(4.0 * magnitude(q)));
        Apcomplex nu = sh.sqrt(a);
        for (int i = 1; i < steps; i++)
        {
            Apcomplex t = new Apcomplex(
                    sh.divide(new Apfloat(i, sh.precision()), new Apfloat(steps, sh.precision())));
            Apcomplex cosine = MathieuFunctionHelper.cosPiNu(a, sh.multiply(t, q), sh);
            if (cosine == null)
            {
                return null;
            }
            nu = nearest(sh.divide(sh.acos(cosine), new Apcomplex(sh.pi())), nu, sh);
        }
        Apcomplex cosine = MathieuFunctionHelper.cosPiNu(a, q, h);
        if (cosine == null)
        {
            return null;
        }
        return nearest(h.divide(h.acos(cosine), new Apcomplex(h.pi())), h.valueOf(nu), h);
    }

    /** The one of <code>+-reduced + 2*k</code> nearest to <code>previous</code>. */
    private static Apcomplex nearest(Apcomplex reduced, Apcomplex previous,
            FixedPrecisionApfloatHelper h)
    {
        Apcomplex best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Apcomplex base : new Apcomplex[] {reduced, reduced.negate()})
        {
            double shift = Math.rint(h.subtract(previous, base).real().doubleValue() / 2.0);
            Apcomplex candidate = h.add(base, new Apcomplex(new Apfloat(2.0 * shift, h.precision())));
            double distance = magnitude(h.subtract(candidate, previous));
            if (distance < bestDistance)
            {
                bestDistance = distance;
                best = candidate;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------------------------------------

    private static Apcomplex square(long k, long precision)
    {
        return new Apcomplex(new Apfloat(k * k, precision));
    }
}
