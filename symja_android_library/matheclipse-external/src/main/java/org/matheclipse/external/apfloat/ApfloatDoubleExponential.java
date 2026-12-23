package org.matheclipse.external.apfloat;

import java.util.ArrayList;
import java.util.List;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatInterruptedException;
import org.apfloat.ApfloatMath;
import org.apfloat.Apint;

/**
 * Double exponential quadrature in arbitrary precision: tanh-sinh on a finite interval, exp-sinh
 * on a half-infinite one and sinh-sinh on the whole real line.<p>
 *
 * The step is halved until two estimates agree to the requested number of digits. An integrable
 * singularity at a finite end is never sampled: the abscissas next to it are computed from their
 * distance to the end, so that the integrand can be given that distance with all its digits.<p>
 *
 * A quadrature which runs on a thread that is interrupted stops with an
 * {@link ApfloatInterruptedException}.
 */

public final class ApfloatDoubleExponential
{
    /**
     * The integrand.
     */

    @FunctionalInterface
    public interface Sampler
    {
        /**
         * The value of the integrand.
         *
         * @param x The abscissa: next to a finite end with more digits than the working precision, and an exact zero at the center of the whole real line. An exact number has no precision in apfloat, so an integrand which combines it with constants gives those a precision.
         *
         * @return The value at <code>x</code>, or <code>null</code> if there is no numerical value.
         */

        Apcomplex value(Apfloat x);
    }

    /**
     * The integral did not converge or the integrand had no numerical value.
     */

    public static final class Failure
        extends Exception
    {
        private static final long serialVersionUID = 1L;

        Failure(String message)
        {
            super(message, null, false, false);
        }
    }

    // The step is halved at most this many times
    private static final int MAX_LEVELS = 10;

    // A finite end must carry this many digits more than the precision: the estimates are compared three digits past it, and the samples next to the end round at the end's last digit
    private static final long END_GUARD_DIGITS = 5;

    // sinh(t) from the exponential of a t next to zero loses the digits in front of it: the smallest t is 2^-MAX_LEVELS
    private static final long NODE_GUARD_DIGITS = 5;

    // The range of the integration variable t is [-8, 8]
    private static final Apint MAX_T = new Apint(8);

    // The part of an abscissa and its weight which doesn't depend on the interval, the same for t and -t up to signs. With t >= 0 and u = Pi/2 sinh(t)
    private static final class Node
    {
        // Pi/2 cosh(t), the derivative of u
        final Apfloat du;
        // E^(2u) on a finite interval, otherwise E^u
        final Apfloat e;

        Node(Apfloat du, Apfloat e)
        {
            this.du = du;
            this.e = e;
        }
    }

    private final Sampler f;
    private final Apfloat a;
    private final Apfloat b;
    private final long precision;
    private final long workPrecision;
    private final Apfloat halfPi;
    private final Apfloat epsilon;
    // On a finite interval b - a, otherwise null
    private final Apfloat length;
    // The smallest distance of an abscissa to a finite end which is not zero
    private final Apfloat minDistance;

    private ApfloatDoubleExponential(Sampler f, Apfloat a, Apfloat b, long precision)
    {
        this.f = f;
        this.a = a;
        this.b = b;
        this.precision = precision;
        this.workPrecision = precision + 15;
        this.halfPi = ApfloatMath.pi(this.workPrecision + NODE_GUARD_DIGITS).divide(TWO);
        this.epsilon = powerOf10(-(precision + 3));
        this.length = (a != null && b != null ? b.subtract(a) : null);
        this.minDistance = (this.length != null ? this.length.multiply(powerOf10(-2 * this.workPrecision)) :
                            a != null ? ApfloatMath.abs(a).multiply(powerOf10(-this.workPrecision)) :
                            b != null ? ApfloatMath.abs(b).multiply(powerOf10(-this.workPrecision)) : null);
    }

    private static final Apint TWO = new Apint(2);

    private Apfloat powerOf10(long exponent)
    {
        return ApfloatMath.scale(new Apfloat(1, this.workPrecision), exponent);
    }

    /**
     * The integral of <code>f</code> from <code>a</code> to <code>b</code>.
     *
     * @param f The integrand.
     * @param a The lower end, <code>null</code> for minus infinity.
     * @param b The upper end, <code>null</code> for infinity.
     * @param precision The number of correct digits wanted.
     *
     * @return The integral, with <code>precision</code> digits.
     *
     * @throws IllegalArgumentException If a finite end carries fewer than <code>precision + 5</code> digits: the estimates can't agree to the precision then.
     * @throws Failure If the estimates don't converge or a sample has no numerical value.
     */

    public static Apcomplex integrate(Sampler f, Apfloat a, Apfloat b, long precision)
        throws Failure
    {
        checkEnd(a, precision);
        checkEnd(b, precision);
        if (a != null && b != null && a.compareTo(b) > 0)
        {
            return new ApfloatDoubleExponential(f, b, a, precision).integrate().negate();
        }
        return new ApfloatDoubleExponential(f, a, b, precision).integrate();
    }

    private static void checkEnd(Apfloat end, long precision)
    {
        if (end != null && end.precision() < precision + END_GUARD_DIGITS)
        {
            throw new IllegalArgumentException("An end with " + end.precision() + " digits; the integral to " + precision + " digits needs " + (precision + END_GUARD_DIGITS));
        }
    }

    private Apcomplex integrate()
        throws Failure
    {
        Apcomplex previous = null;
        Apcomplex sum = Apcomplex.ZERO;
        Apfloat h = new Apfloat(1, this.workPrecision);
        for (int level = 0; level <= MAX_LEVELS; level++)
        {
            // The new abscissas are the odd multiples of h; level 0 takes every integer
            int step = (level == 0 ? 1 : 2),
                start = (level == 0 ? 0 : 1);
            List<Node> nodes = new ArrayList<>();
            sum = sum.add(sweep(nodes, h, start, step, 1));
            sum = sum.add(sweep(nodes, h, Math.max(start, 1), step, -1));
            Apcomplex estimate = sum.multiply(h);
            if (previous != null)
            {
                Apfloat difference = ApcomplexMath.abs(estimate.subtract(previous)),
                        scale = ApcomplexMath.abs(estimate);
                if (difference.compareTo(this.epsilon.multiply(scale.signum() == 0 ? Apfloat.ONE : scale)) <= 0 ||
                    difference.signum() == 0)
                {
                    return estimate.precision(this.precision);
                }
            }
            previous = estimate;
            h = h.divide(TWO);
        }
        throw new Failure("no convergence");
    }

    // The weighted samples at t = sign*k*h, k = start, start+step, ..., until they are negligible; nodes[k/step] is the node of k*h, if a sweep of this level has reached it
    private Apcomplex sweep(List<Node> nodes, Apfloat h, int start, int step, int sign)
        throws Failure
    {
        Apcomplex sum = Apcomplex.ZERO;
        // The largest weighted sample so far: a term is negligible relative to it
        Apfloat largest = Apfloat.ZERO;
        // whether the last weighted sample is the largest so far
        boolean growing = false;
        int negligible = 0;
        for (int k = start; ; k += step)
        {
            ApfloatHelperShim.checkInterrupted();
            Apfloat t = h.multiply(new Apint(k));
            if (t.compareTo(MAX_T) > 0)
            {
                if (growing)
                {
                    // The weighted samples still grow at the end of the range: the integral diverges, or its tail is cut off, and finer levels can't change that
                    throw new Failure("the weighted samples grow");
                }
                return sum;
            }
            if (nodes.size() <= k / step)
            {
                // the first sweep of level 0 starts at 0, all the others at the first node which is missing or behind the ones there are
                nodes.add(node(t));
            }
            Apcomplex term = weightedSample(nodes.get(k / step), sign);
            if (term == null)
            {
                // The abscissa merged with an end of the interval
                return sum;
            }
            sum = sum.add(term);
            Apfloat magnitude = ApcomplexMath.abs(term);
            growing = magnitude.signum() != 0 && magnitude.compareTo(largest) >= 0;
            if (magnitude.compareTo(largest) > 0)
            {
                largest = magnitude;
            }
            if (magnitude.compareTo(this.epsilon.multiply(largest)) <= 0)
            {
                if (++negligible >= 3)
                {
                    return sum;
                }
            }
            else
            {
                negligible = 0;
            }
        }
    }

    // The precision of an abscissa end +- distance which keeps the working precision of the distance: an end of zero needs no extra digits
    private long guardedDigits(Apfloat end, Apfloat distance)
    {
        if (end.signum() == 0)
        {
            return this.workPrecision;
        }
        return this.workPrecision + Math.max(0L, end.scale() - distance.scale());
    }

    private Node node(Apfloat t)
    {
        long digits = this.workPrecision + NODE_GUARD_DIGITS;
        // The exponential of 0 is an exact one, and a quotient of exact numbers may have infinitely many digits
        Apfloat e = ApfloatFastExpLog.exp(t, digits).precision(digits),
                inverse = Apfloat.ONE.divide(e),
                u = this.halfPi.multiply(e.subtract(inverse)).divide(TWO),
                du = this.halfPi.multiply(e.add(inverse)).divide(TWO);
        return new Node(du, ApfloatFastExpLog.exp(this.length != null ? u.multiply(TWO) : u, digits).precision(digits));
    }

    // w(t)*f(x(t)) for the node of |t| and the sign of t, or null if x(t) can't be told apart from a finite end
    private Apcomplex weightedSample(Node node, int sign)
        throws Failure
    {
        Apfloat a = this.a,
                b = this.b,
                x,
                weight;
        long digits = this.workPrecision;
        if (this.length != null)
        {
            // x = (a+b)/2 + (b-a)/2*tanh(u), the distance to the nearer end is (b-a)/(1+E^(2|u|)), the weight is (b-a)/2*u'/cosh(u)^2
            Apfloat onePlusE = Apfloat.ONE.add(node.e),
                    distance = this.length.divide(onePlusE);
            Apfloat end = (sign > 0 ? b : a);
            if (distance.signum() == 0 || end.signum() != 0 && distance.compareTo(this.minDistance) < 0)
            {
                // Next to zero an abscissa has all its digits at any distance, and a strong singularity needs those which are very close
                return null;
            }
            digits = guardedDigits(end, distance);
            x = (sign > 0 ? end.precision(digits).subtract(distance) : end.precision(digits).add(distance));
            if (x.compareTo(a) <= 0 || x.compareTo(b) >= 0)
            {
                // The abscissa rounded onto an end, where the integrand may be singular
                return null;
            }
            weight = distance.multiply(TWO).multiply(node.du).multiply(node.e).divide(onePlusE);
        }
        else if (a != null || b != null)
        {
            // x = a + E^u or x = b - E^u
            Apfloat e = (sign > 0 ? node.e : Apfloat.ONE.divide(node.e)),
                    end = (a != null ? a : b);
            if (e.compareTo(this.minDistance) < 0)
            {
                // The abscissa merged with the finite end
                return null;
            }
            digits = guardedDigits(end, e);
            x = (a != null ? a.precision(digits).add(e) : b.precision(digits).subtract(e));
            if (x.compareTo(end) == 0)
            {
                return null;
            }
            weight = node.du.multiply(e);
        }
        else
        {
            // x = Sinh(u)
            Apfloat inverse = Apfloat.ONE.divide(node.e);
            x = node.e.subtract(inverse).divide(TWO);
            x = (sign > 0 ? x : x.negate());
            weight = node.du.multiply(node.e.add(inverse)).divide(TWO);
        }
        if (weight.signum() == 0)
        {
            return Apcomplex.ZERO;
        }
        // An abscissa of exact operands, a + 1 on a half-infinite interval, is exact: the integrand can't be evaluated to infinite precision (a zero has no precision to cap)
        if (x.precision() > digits)
        {
            x = x.precision(digits);
        }
        Apcomplex value = this.f.value(x);
        if (value == null)
        {
            throw new Failure("not numerical");
        }
        return value.multiply(weight);
    }
}
