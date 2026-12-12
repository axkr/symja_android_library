package org.matheclipse.core.graphics;

import java.util.Arrays;

/**
 * The automatic range of one axis of a plot: the body of the drawn values, without the far outliers
 * a pole, a steep end or a stray point produces.
 *
 * <p>
 * The body lies between the quantiles {@link #BODY_TAIL} and <code>1 - BODY_TAIL</code> of the
 * values. A side is cut only if the values run more than {@link #REACH} plus {@link #OUTRUN} body
 * spans past the body, and then at {@link #REACH} spans past it; otherwise it keeps all of its
 * values. With weights the quantiles are taken over what the weights measure, for a curve the
 * stretch of its variable each point stands for, so the points an adaptive sampling crowds next to
 * a pole don't make the pole the body of the data. The steep end of a bounded curve, as of an
 * exponential, a logarithm near 0 or a narrow peak, is cut the same way when it covers only a small
 * part of the variable's range.
 */
public final class AutomaticPlotRange {

  /** The share of the values below the body, and the share above it. */
  private static final double BODY_TAIL = 0.175;

  /** How far a cut side reaches past the body, in body spans. */
  private static final double REACH = 1.4;

  /** How much farther than {@link #REACH} the values of a side have to run before it is cut. */
  private static final double OUTRUN = 1.25;

  private AutomaticPlotRange() {}

  /**
   * The range narrowed to the body of the values. It only ever shrinks; a cut end lies
   * {@link #REACH} body spans past the body, between two values of the data.
   *
   * @param values the finite values
   * @param weights the weight of each value, or <code>null</code> to count each value once
   * @param min the smallest value of the full range
   * @param max the largest value of the full range
   * @return <code>{min, max}</code> narrowed, or <code>null</code> if there are too few values or
   *         no spread to tell a body from
   */
  public static double[] narrow(double[] values, double[] weights, double min, double max) {
    return narrow(values, weights, min, max, REACH, OUTRUN);
  }

  /**
   * The range narrowed to the body of the values, with another reach. A side is cut if its values
   * run more than <code>reach + outrun</code> body spans past the body, and then at
   * <code>reach</code> spans past it.
   *
   * @param values the finite values
   * @param weights the weight of each value, or <code>null</code> to count each value once
   * @param min the smallest value of the full range
   * @param max the largest value of the full range
   * @param reach how far a cut side reaches past the body, in body spans
   * @param outrun how much farther than <code>reach</code> the values have to run before a side is
   *        cut
   * @return <code>{min, max}</code> narrowed, or <code>null</code> if there are too few values or
   *         no spread to tell a body from
   */
  public static double[] narrow(double[] values, double[] weights, double min, double max,
      double reach, double outrun) {
    int n = values.length;
    if (n < 10) {
      return null;
    }
    double[] sorted;
    double[] cumulative = null;
    if (weights == null) {
      sorted = values.clone();
      Arrays.sort(sorted);
    } else {
      Integer[] order = new Integer[n];
      for (int i = 0; i < n; i++) {
        order[i] = i;
      }
      Arrays.sort(order, (a, b) -> Double.compare(values[a], values[b]));
      sorted = new double[n];
      cumulative = new double[n];
      double total = 0.0;
      for (int i = 0; i < n; i++) {
        sorted[i] = values[order[i]];
        total += weights[order[i]];
        cumulative[i] = total;
      }
      if (!(total > 0.0) || !Double.isFinite(total)) {
        return narrow(values, null, min, max, reach, outrun);
      }
      for (int i = 0; i < n; i++) {
        cumulative[i] /= total;
      }
    }
    double lower = quantile(sorted, cumulative, BODY_TAIL);
    double upper = quantile(sorted, cumulative, 1.0 - BODY_TAIL);
    double body = upper - lower;
    // a body of tiny values is still a body; equal values are none
    if (!(body > 1e-10 * Math.max(Math.abs(lower), Math.abs(upper)))) {
      return null;
    }
    double newMin = min < lower - (reach + outrun) * body ? lower - reach * body : min;
    double newMax = max > upper + (reach + outrun) * body ? upper + reach * body : max;
    return new double[] {newMin, newMax};
  }

  /**
   * The value at the share <code>p</code>: counted, the value at that index; weighted, the first
   * value whose cumulative share reaches it.
   */
  private static double quantile(double[] sorted, double[] cumulative, double p) {
    int n = sorted.length;
    if (cumulative == null) {
      return sorted[Math.min(n - 1, (int) (p * n))];
    }
    for (int i = 0; i < n; i++) {
      if (cumulative[i] >= p) {
        return sorted[i];
      }
    }
    return sorted[n - 1];
  }
}
