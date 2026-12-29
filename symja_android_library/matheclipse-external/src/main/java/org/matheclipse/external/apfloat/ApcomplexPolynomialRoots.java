package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.FixedPrecisionApfloatHelper;

/**
 * All the roots of a polynomial with complex coefficients at once.
 */
public final class ApcomplexPolynomialRoots {

  /** The most steps of the simultaneous iteration. */
  private static final int MAX_ITERATIONS = 1000;

  private ApcomplexPolynomialRoots() {}

  /**
   * All roots of the polynomial with the coefficients <code>a</code> by the simultaneous iteration
   * of Aberth and Ehrlich. The start values are the approximations <code>start</code>, each moved
   * in another direction so that a pair of complex roots can split from two real approximations;
   * if the iteration doesn't converge from them, or there are none, it starts on circles with the
   * sizes of the roots.
   *
   * @param a the coefficients of <code>x^0, x^1, ...</code>, the last one isn't zero
   * @param start the approximations or <code>null</code>
   * @param h the arithmetic, its precision is the working precision
   * @param fromStart receives at index 0 whether the roots come from the start values in their
   *        order
   * @param checkpoint called before every step; it may throw to stop the computation
   * @return <code>null</code> if the iteration doesn't converge to half of the working precision
   */
  public static Apcomplex[] roots(Apcomplex[] a, Apcomplex[] start, FixedPrecisionApfloatHelper h,
      boolean[] fromStart, Runnable checkpoint) {
    final int degree = a.length - 1;
    final long precision = h.precision();
    Apcomplex[] z = new Apcomplex[degree];
    for (int i = 0; start != null && i < degree; i++) {
      // a different direction for every start value, so that equal approximations of a cluster
      // move apart
      double shift = 1.0e-3 * Math.max(1.0, h.abs(start[i]).doubleValue());
      double angle = 2.0 * Math.PI * i / degree + 0.4;
      z[i] = h.add(start[i], new Apcomplex(new Apfloat(shift * Math.cos(angle), precision),
          new Apfloat(shift * Math.sin(angle), precision)));
    }
    if (start != null) {
      Apcomplex[] roots = iterate(a, z, h, checkpoint);
      if (roots != null) {
        fromStart[0] = true;
        return roots;
      }
    }
    setStartValues(a, z, precision);
    return iterate(a, z, h, checkpoint);
  }

  /**
   * The start values on circles whose radii come from the upper convex hull of the points
   * <code>(k, log10(abs(a[k])))</code>: an edge from <code>i</code> to <code>j</code> stands for
   * <code>j-i</code> roots of about the same absolute value
   * <code>abs(a[i]/a[j])^(1/(j-i))</code>. The roots of <code>10^-1000*x^3+x-1</code> have the
   * absolute values <code>1</code> and <code>10^500</code>.
   */
  private static void setStartValues(Apcomplex[] a, Apcomplex[] z, long precision) {
    final int degree = z.length;
    final double[] log = new double[degree + 1];
    final int[] hull = new int[degree + 1];
    int size = 0;
    int zeros = 0;
    while (ApfloatNumbers.isZeroValue(a[zeros])) {
      zeros++;
    }
    for (int k = zeros; k <= degree; k++) {
      if (ApfloatNumbers.isZeroValue(a[k])) {
        continue;
      }
      // the logarithms: the coefficients may be beyond the range of the machine numbers
      log[k] = ApfloatNumbers.log10Abs(a[k]);
      while (size >= 2 && (log[hull[size - 1]] - log[hull[size - 2]])
          * (k - hull[size - 1]) <= (log[k] - log[hull[size - 1]])
              * (hull[size - 1] - hull[size - 2])) {
        size--;
      }
      hull[size++] = k;
    }
    int index = 0;
    for (; index < zeros; index++) {
      // near the root 0
      setStartValue(z, index, zeros, -20.0, 0.4, precision);
    }
    for (int edge = 1; edge < size; edge++) {
      final int i = hull[edge - 1];
      final int j = hull[edge];
      for (int k = i; k < j; k++) {
        setStartValue(z, index, j - i, (log[i] - log[j]) / (j - i), 0.4 + 0.7 * edge, precision);
        index++;
      }
    }
  }

  private static void setStartValue(Apcomplex[] z, int index, int count, double logRadius,
      double shift, long precision) {
    final long exponent = (long) Math.floor(logRadius);
    final double radius = Math.pow(10.0, logRadius - exponent);
    final double angle = 2.0 * Math.PI * index / count + shift;
    z[index] = new Apcomplex(
        ApfloatMath.scale(new Apfloat(radius * Math.cos(angle), precision), exponent),
        ApfloatMath.scale(new Apfloat(radius * Math.sin(angle), precision), exponent));
  }

  /**
   * The simultaneous iteration of Aberth and Ehrlich from the start values <code>z</code>, which
   * it overwrites.
   *
   * @return the roots, or <code>null</code> if the iteration doesn't converge
   */
  private static Apcomplex[] iterate(Apcomplex[] a, Apcomplex[] z,
      FixedPrecisionApfloatHelper h, Runnable checkpoint) {
    final int degree = z.length;
    // half of the working digits: the rounding errors of an ill-conditioned polynomial's value
    // keep the last steps from getting smaller, and machine numbers need far fewer digits
    final double tolerance = -(h.precision() / 2);
    // the digits of the root 0 have no relative error
    final boolean hasRootZero = ApfloatNumbers.isZeroValue(a[0]);
    // the correction for the other roots needs no more than machine numbers
    final double[] re = new double[degree];
    final double[] im = new double[degree];
    for (int i = 0; i < degree; i++) {
      re[i] = z[i].real().doubleValue();
      im[i] = z[i].imag().doubleValue();
    }
    final boolean[] done = new boolean[degree];
    for (int iteration = 0; iteration < MAX_ITERATIONS; iteration++) {
      checkpoint.run();
      boolean converged = true;
      for (int i = 0; i < degree; i++) {
        if (done[i]) {
          continue;
        }
        Apcomplex[] value = ApfloatPolynomials.valueWithDerivative(a, z[i], h);
        if (ApfloatNumbers.isZeroValue(value[0])) {
          continue;
        }
        if (ApfloatNumbers.isZeroValue(value[1])) {
          return null;
        }
        Apcomplex ratio = h.divide(value[0], value[1]);
        Apcomplex sum = Apcomplex.ZERO;
        double sumRe = 0.0;
        double sumIm = 0.0;
        for (int j = 0; j < degree; j++) {
          if (j != i) {
            final double dRe = re[i] - re[j];
            final double dIm = im[i] - im[j];
            final double norm = dRe * dRe + dIm * dIm;
            if (norm > 1.0e-200 && norm < 1.0e200
                && norm > 1.0e-16 * (re[i] * re[i] + im[i] * im[i])) {
              sumRe += dRe / norm;
              sumIm -= dIm / norm;
              continue;
            }
            Apcomplex difference = h.subtract(z[i], z[j]);
            if (ApfloatNumbers.isZeroValue(difference)) {
              return null;
            }
            sum = h.add(sum, h.divide(Apcomplex.ONE, difference));
          }
        }
        if (sumRe != 0.0 || sumIm != 0.0) {
          sum = h.add(sum, new Apcomplex(new Apfloat(sumRe, h.precision()),
              new Apfloat(sumIm, h.precision())));
        }
        Apcomplex denominator = h.subtract(Apcomplex.ONE, h.multiply(ratio, sum));
        if (ApfloatNumbers.isZeroValue(denominator)) {
          return null;
        }
        Apcomplex step = h.divide(ratio, denominator);
        z[i] = h.subtract(z[i], step);
        re[i] = z[i].real().doubleValue();
        im[i] = z[i].imag().doubleValue();
        // the logarithms: a root may be beyond the range of the machine numbers
        if (!ApfloatNumbers.isZeroValue(step)) {
          double size = ApfloatNumbers.isZeroValue(z[i]) ? 0.0 : ApfloatNumbers.log10Abs(z[i]);
          if (hasRootZero && size < 0.0) {
            size = 0.0;
          }
          if (ApfloatNumbers.log10Abs(step) <= tolerance + size) {
            done[i] = true;
          } else {
            converged = false;
          }
        }
      }
      if (converged) {
        return z;
      }
    }
    return null;
  }

  /**
   * The digits which a root loses: the logarithm of its condition number
   * <code>Sum(Abs(a(k)*z^k))/Abs(z*p'(z))</code>, the largest one of the approximations
   * <code>z</code>.
   */
  public static long conditionDigits(Apcomplex[] a, Apcomplex[] z, FixedPrecisionApfloatHelper h) {
    double digits = 0.0;
    for (Apcomplex root : z) {
      if (ApfloatNumbers.isZeroValue(root)) {
        continue;
      }
      final Apfloat modulus = h.abs(root);
      Apcomplex sum = Apcomplex.ZERO;
      for (int k = a.length - 1; k >= 0; k--) {
        sum = h.add(h.multiply(sum, modulus), h.abs(a[k]));
      }
      final Apcomplex derivative =
          h.multiply(root, ApfloatPolynomials.valueWithDerivative(a, root, h)[1]);
      if (!ApfloatNumbers.isZeroValue(derivative)) {
        digits = Math.max(digits,
            ApfloatNumbers.log10Abs(sum) - ApfloatNumbers.log10Abs(derivative));
      }
    }
    return (long) Math.min(digits, MAX_CONDITION_DIGITS);
  }

  private static final long MAX_CONDITION_DIGITS = 100L;
}
