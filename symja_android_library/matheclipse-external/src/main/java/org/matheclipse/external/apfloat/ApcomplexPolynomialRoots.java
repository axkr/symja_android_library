package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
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
   * if the iteration doesn't converge from them, or there are none, it starts on a circle around
   * all roots.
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
    // start on a circle which encloses all roots instead
    double radius = 1.0e-3;
    // the logarithms: the coefficients may be beyond the range of the machine numbers
    final double leading = ApfloatNumbers.log10Abs(a[degree]);
    for (int k = 0; k < degree; k++) {
      if (!ApfloatNumbers.isZeroValue(a[k])) {
        radius = Math.max(radius,
            2.0 * Math.pow(10.0, (ApfloatNumbers.log10Abs(a[k]) - leading) / (degree - k)));
      }
    }
    for (int i = 0; i < degree; i++) {
      double angle = 2.0 * Math.PI * i / degree + 0.4;
      z[i] = new Apcomplex(new Apfloat(radius * Math.cos(angle), precision),
          new Apfloat(radius * Math.sin(angle), precision));
    }
    return iterate(a, z, h, checkpoint);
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
    final double tolerance = Math.pow(10.0, -(h.precision() / 2));
    for (int iteration = 0; iteration < MAX_ITERATIONS; iteration++) {
      checkpoint.run();
      boolean converged = true;
      for (int i = 0; i < degree; i++) {
        Apcomplex[] value = ApfloatPolynomials.valueWithDerivative(a, z[i], h);
        if (ApfloatNumbers.isZeroValue(value[0])) {
          continue;
        }
        if (ApfloatNumbers.isZeroValue(value[1])) {
          return null;
        }
        Apcomplex ratio = h.divide(value[0], value[1]);
        Apcomplex sum = Apcomplex.ZERO;
        for (int j = 0; j < degree; j++) {
          if (j != i) {
            Apcomplex difference = h.subtract(z[i], z[j]);
            if (ApfloatNumbers.isZeroValue(difference)) {
              return null;
            }
            sum = h.add(sum, h.divide(Apcomplex.ONE, difference));
          }
        }
        Apcomplex denominator = h.subtract(Apcomplex.ONE, h.multiply(ratio, sum));
        if (ApfloatNumbers.isZeroValue(denominator)) {
          return null;
        }
        Apcomplex step = h.divide(ratio, denominator);
        z[i] = h.subtract(z[i], step);
        if (!(h.abs(step).doubleValue() <= tolerance
            * Math.max(1.0, h.abs(z[i]).doubleValue()))) {
          converged = false;
        }
      }
      if (converged) {
        return z;
      }
    }
    return null;
  }
}
