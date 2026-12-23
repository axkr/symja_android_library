package org.matheclipse.external.apfloat;

import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApfloatHelper;

/** Gauss-Legendre rules in arbitrary precision. */
public final class ApfloatGaussLegendre {

  private static final long GUARD_DIGITS = 5;

  private ApfloatGaussLegendre() {
    // static methods only
  }

  /**
   * The nodes and weights of the Gauss-Legendre rule with <code>m</code> nodes on
   * <code>[-1, 1]</code>: the zeros of the Legendre polynomial <code>P_m</code>, polished by Newton
   * steps from the asymptotic estimates.
   *
   * @param m the number of nodes, at least <code>1</code>
   * @param precision the number of digits of the nodes and weights
   * @return <code>{nodes, weights}</code>, the nodes in increasing order
   */
  public static Apfloat[][] rule(int m, long precision) {
    Apfloat[][] rule = guardedRule(m, precision + GUARD_DIGITS + 2 * Integer.toString(m).length());
    for (Apfloat[] values : rule) {
      for (int i = 0; i < m; i++) {
        values[i] = values[i].precision(precision);
      }
    }
    return rule;
  }

  // The last digits are lost: next to the ends 1 - z^2 is small and P_m' is large
  private static Apfloat[][] guardedRule(int m, long precision) {
    final FixedPrecisionApfloatHelper helper = new FixedPrecisionApfloatHelper(precision);
    Apfloat[] x = new Apfloat[m];
    Apfloat[] w = new Apfloat[m];
    Apfloat one = new Apfloat(1, precision);
    Apfloat two = new Apfloat(2, precision);
    for (int i = 0; i < (m + 1) / 2; i++) {
      ApfloatHelperShim.checkInterrupted();
      // the middle one of an odd number of nodes is 0
      Apfloat z = 2 * i + 1 == m ? new Apfloat(0, precision)
          : new Apfloat(Math.cos(Math.PI * (i + 0.75) / (m + 0.5)), precision);
      Apfloat derivative = one;
      for (int iteration = 0; iteration < 100; iteration++) {
        // P_m(z) and P_m'(z) by the three-term recurrence
        Apfloat p0 = one;
        Apfloat p1 = z;
        for (int k = 2; k <= m; k++) {
          Apfloat p2 = helper.divide(
              helper.subtract(helper.multiply(new Apfloat(2 * k - 1, precision),
                  helper.multiply(z, p1)), helper.multiply(new Apfloat(k - 1, precision), p0)),
              new Apfloat(k, precision));
          p0 = p1;
          p1 = p2;
        }
        derivative = helper.divide(
            helper.multiply(new Apfloat(m, precision), helper.subtract(helper.multiply(z, p1), p0)),
            helper.subtract(helper.multiply(z, z), one));
        Apfloat delta = helper.divide(p1, derivative);
        z = helper.subtract(z, delta);
        if (delta.signum() == 0 || delta.scale() < -precision + 2L) {
          break;
        }
      }
      Apfloat weight = helper.divide(two,
          helper.multiply(helper.subtract(one, helper.multiply(z, z)),
              helper.multiply(derivative, derivative)));
      x[i] = helper.negate(z);
      x[m - 1 - i] = z;
      w[i] = weight;
      w[m - 1 - i] = weight;
    }
    return new Apfloat[][] {x, w};
  }
}
