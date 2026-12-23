package org.matheclipse.external.apfloat;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;

/**
 * The real roots of a sparse polynomial <code>c[0]*x^e[0] + c[1]*x^e[1] + ...</code> with integer
 * coefficients which aren't zero and increasing exponents: a few terms of a high degree. Between
 * two real roots of its derivative a polynomial is monotone and has at most one root there; the
 * derivative of <code>x^-e[0]*p(x)</code> has one term less, so that the recursion over the terms
 * brackets every positive root, whatever the degree. The negative roots are the positive ones of
 * <code>p(-x)</code>.
 */
public final class ApfloatSparsePolynomialRoots {

  /** The working precision has this many digits more than the roots. */
  private static final long GUARD_DIGITS = 20;

  private ApfloatSparsePolynomialRoots() {}

  /**
   * The distinct nonzero real roots in ascending order.
   *
   * @param e the exponents in ascending order
   * @param c the coefficients
   * @param digits the number of digits to which the roots are located
   * @param checkpoint called before every search of a root; it may throw to stop the computation
   * @return <code>null</code> if a root seems to be multiple, which the signs can't tell
   */
  public static List<Apfloat> nonzeroRoots(long[] e, BigInteger[] c, long digits,
      Runnable checkpoint) {
    final long precision = digits + GUARD_DIGITS;
    final BigInteger[] reflected = c.clone();
    for (int i = 0; i < c.length; i++) {
      if ((e[i] & 1L) == 1L) {
        reflected[i] = c[i].negate();
      }
    }
    final List<Apfloat> negative = positiveRoots(e, reflected, precision, checkpoint);
    final List<Apfloat> positive =
        negative == null ? null : positiveRoots(e, c, precision, checkpoint);
    if (positive == null) {
      return null;
    }
    final List<Apfloat> roots = new ArrayList<>(negative.size() + positive.size());
    for (int i = negative.size() - 1; i >= 0; i--) {
      roots.add(negative.get(i).negate());
    }
    roots.addAll(positive);
    return roots;
  }

  /** The distinct positive roots in ascending order, or <code>null</code>. */
  private static List<Apfloat> positiveRoots(long[] exponents, BigInteger[] c, long precision,
      Runnable checkpoint) {
    final int m = exponents.length;
    final List<Apfloat> roots = new ArrayList<>();
    if (m == 1) {
      return roots;
    }
    // without the factor x^e0, which is positive for x > 0
    final long[] e = new long[m];
    for (int i = 0; i < m; i++) {
      e[i] = exponents[i] - exponents[0];
    }
    if (m == 2) {
      // c0 + c1*x^e1 == 0
      if (c[0].signum() != c[1].signum()) {
        Apfloat ratio =
            new Apfloat(c[0].abs(), precision).divide(new Apfloat(c[1].abs(), precision));
        roots.add(ApfloatMath.pow(ratio, new Apfloat(1, precision).divide(new Apfloat(e[1]))));
      }
      return roots;
    }
    // the critical points: the roots of x^(1-e1)*p'(x), which has one term less
    final BigInteger[] derivative = new BigInteger[m];
    for (int i = 0; i < m; i++) {
      derivative[i] = c[i].multiply(BigInteger.valueOf(e[i]));
    }
    final List<Apfloat> critical = positiveRoots(java.util.Arrays.copyOfRange(e, 1, m),
        java.util.Arrays.copyOfRange(derivative, 1, m), precision, checkpoint);
    if (critical == null) {
      return null;
    }
    final Apfloat bound = bound(e, c, true, precision);
    Apfloat a = bound(e, c, false, precision);
    int signA = c[0].signum();
    for (int i = 0; i <= critical.size(); i++) {
      checkpoint.run();
      if (i < critical.size() && critical.get(i).compareTo(a) <= 0) {
        // no root below it
        continue;
      }
      final boolean last = i == critical.size() || critical.get(i).compareTo(bound) >= 0;
      final Apfloat b = last ? bound : critical.get(i);
      final int signB = sign(e, c, b, !last, precision);
      if (signB == 2) {
        // a value at a critical point which is zero within the working precision: a multiple root
        return null;
      }
      if (signA * signB < 0) {
        roots.add(root(e, c, derivative, a, b, signA, precision));
      }
      if (last) {
        break;
      }
      a = b;
      signA = signB;
    }
    return roots;
  }

  /**
   * The root of the polynomial between <code>a</code> and <code>b</code> by Newton steps; a step
   * out of the bracket, or one which isn't much shorter than the step before, is replaced by a
   * bisection.
   *
   * @param xDerivative the coefficients of <code>x*p'(x)</code>
   * @param signA the sign of the polynomial at <code>a</code>, the one at <code>b</code> is the
   *        opposite
   */
  private static Apfloat root(long[] e, BigInteger[] c, BigInteger[] xDerivative, Apfloat a,
      Apfloat b, int signA, long precision) {
    final Apfloat two = new Apfloat(2, precision);
    final Apfloat tolerance = ApfloatMath.scale(new Apfloat(1, precision), GUARD_DIGITS - precision);
    Apfloat x = a.add(b).divide(two);
    Apfloat previousStep = b.subtract(a);
    for (int i = 0; i < 8 * precision; i++) {
      Apfloat value = Apfloat.ZERO;
      Apfloat slope = Apfloat.ZERO;
      for (int j = 0; j < e.length; j++) {
        Apfloat power = ApfloatMath.pow(x, e[j]);
        value = value.add(power.multiply(new Apfloat(c[j], precision)));
        slope = slope.add(power.multiply(new Apfloat(xDerivative[j], precision)));
      }
      if (value.signum() == 0) {
        return x;
      }
      if (value.signum() == signA) {
        a = x;
      } else {
        b = x;
      }
      final Apfloat width = b.subtract(a);
      final Apfloat size = x.multiply(tolerance);
      if (width.compareTo(size) <= 0) {
        return a.add(b).divide(two);
      }
      Apfloat next = null;
      if (slope.signum() != 0) {
        final Apfloat step = value.multiply(x).divide(slope);
        final Apfloat length = ApfloatMath.abs(step);
        if (length.compareTo(size) <= 0) {
          return x;
        }
        if (length.multiply(two).compareTo(previousStep) <= 0) {
          // the step has only the digits which the cancellation in the value left
          next = x.subtract(step.precision(precision));
          previousStep = length;
          if (next.compareTo(a) <= 0 || next.compareTo(b) >= 0) {
            next = null;
          }
        }
      }
      if (next == null) {
        next = a.add(b).divide(two);
        previousStep = width;
      }
      x = next;
    }
    return a.add(b).divide(two);
  }

  /**
   * A bound of the positive roots: beyond <code>max(((m-1)*|c_i/c_m|)^(1/(e_m-e_i)))</code> the
   * last term is larger than the sum of the others. For the first term <code>c_1</code> in place of
   * the last one it is a lower bound.
   */
  private static Apfloat bound(long[] e, BigInteger[] c, boolean upper, long precision) {
    final int k = upper ? c.length - 1 : 0;
    double bound = upper ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
    for (int i = 0; i < c.length; i++) {
      if (i != k) {
        final double log = (Math.log(c.length - 1.0) + log(c[i]) - log(c[k])) / (e[k] - e[i]);
        bound = upper ? Math.max(bound, log) : Math.min(bound, log);
      }
    }
    // beyond the rounding errors
    bound += (upper ? 1.0e-14 : -1.0e-14) * Math.max(1.0, Math.abs(bound));
    return ApfloatMath.exp(new Apfloat(bound, precision));
  }

  /** The natural logarithm of the absolute value. */
  private static double log(BigInteger x) {
    final int shift = Math.max(0, x.bitLength() - 1000);
    return Math.log(x.abs().shiftRight(shift).doubleValue()) + shift * Math.log(2.0);
  }

  /**
   * The sign of the polynomial at <code>x &gt; 0</code>, or <code>2</code> at a critical point
   * where it vanishes within the working precision.
   */
  private static int sign(long[] e, BigInteger[] c, Apfloat x, boolean critical, long precision) {
    Apfloat sum = Apfloat.ZERO;
    Apfloat scale = Apfloat.ZERO;
    for (int i = 0; i < e.length; i++) {
      Apfloat term = new Apfloat(c[i], precision).multiply(ApfloatMath.pow(x, e[i]));
      sum = sum.add(term);
      scale = scale.add(ApfloatMath.abs(term));
    }
    if (critical && ApfloatMath.abs(sum).compareTo(
        ApfloatMath.scale(scale, 15L - precision)) <= 0) {
      return 2;
    }
    return sum.signum();
  }
}
