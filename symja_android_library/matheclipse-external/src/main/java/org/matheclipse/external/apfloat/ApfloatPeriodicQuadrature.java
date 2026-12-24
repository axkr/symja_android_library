package org.matheclipse.external.apfloat;

import java.util.HashMap;
import java.util.Map;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;

/**
 * Integrals of a periodic function with a decaying envelope over an infinite interval.
 */
public final class ApfloatPeriodicQuadrature {

  private ApfloatPeriodicQuadrature() {}

  /** The most periods of an arbitrary precision integral over an infinite range. */
  private static final int MAX_PERIODS = 40;

  /** The most periods which are <code>0</code> before the first one which is not. */
  private static final int MAX_LEADING_PERIODS = 100;

  /** Digits beyond the working precision of the periods, which the extrapolation magnifies. */
  private static final long PERIOD_GUARD_DIGITS = 20L;

  /**
   * The integral of a periodic integrand with a decaying envelope from <code>a</code> to
   * <code>b</code>, one of them infinite, in arbitrary precision: the sum over its periods, each
   * integrated by {@link #period}, extrapolated with the Levin u transformation.
   *
   * @param f the integrand
   * @param a the lower end, <code>null</code> for minus infinity
   * @param b the upper end, <code>null</code> for infinity
   * @param period the period
   * @param precision the number of correct digits wanted
   * @param checkpoint called before every period; it may throw to stop the computation
   * @return <code>null</code> if the extrapolations do not settle
   */
  public static Apcomplex integrate(ApfloatDoubleExponential.Sampler f, Apfloat a, Apfloat b,
      Apfloat period, long precision, Runnable checkpoint)
      throws ApfloatDoubleExponential.Failure {
    // the Gauss-Legendre rules by their number of nodes
    final Map<Integer, Apfloat[][]> rules = new HashMap<>();
    if (a == null && b == null) {
      Apcomplex right = sumOfPeriods(f, Apfloat.ZERO, period, precision, rules, checkpoint);
      if (right == null) {
        return null;
      }
      Apcomplex left = sumOfPeriods(z -> f.value(z.negate()), Apfloat.ZERO, period, precision, rules,
          checkpoint);
      return left == null ? null : right.add(left);
    }
    if (b == null) {
      return sumOfPeriods(f, a, period, precision, rules, checkpoint);
    }
    // Integrate(f(x), {x, -Infinity, b}) == Integrate(f(-t), {t, -b, Infinity})
    return sumOfPeriods(z -> f.value(z.negate()), b.negate(), period, precision, rules, checkpoint);
  }

  /**
   * The integral of <code>f</code> over <code>[a, Infinity)</code>, period by period. Periods which
   * are <code>0</code> before the first one which is not are added but don't start the series;
   * two in a row after it end the sum.
   *
   * @return <code>null</code> if the extrapolations do not settle, or no period among the first
   *         {@link #MAX_LEADING_PERIODS} is not <code>0</code>
   */
  private static Apcomplex sumOfPeriods(ApfloatDoubleExponential.Sampler f, Apfloat a,
      Apfloat period, long precision, Map<Integer, Apfloat[][]> rules, Runnable checkpoint)
      throws ApfloatDoubleExponential.Failure {
    final long piecePrecision = precision + PERIOD_GUARD_DIGITS;
    final long workPrecision = piecePrecision + 10L;
    final Apfloat start = a.precision() < workPrecision ? a.precision(workPrecision) : a;
    final Apfloat goal = ApfloatMath.pow(new Apfloat(10, workPrecision), -(precision + 2));
    final Apcomplex[] partialSums = new Apcomplex[MAX_PERIODS];
    Apcomplex sum = Apcomplex.ZERO;
    Apcomplex previous = null;
    Apcomplex best = null;
    Apfloat bestChange = null;
    // the index of the last partial sum of the series, -1 before its first period
    int n = -1;
    boolean lastZero = false;
    boolean lastNegligible = false;
    Apfloat upper = start;
    for (int i = 0; n < MAX_PERIODS - 1; i++) {
      checkpoint.run();
      if (n < 0 && i > MAX_LEADING_PERIODS) {
        // no period which counts
        return null;
      }
      Apfloat lower = upper;
      upper = start.add(period.multiply(new Apfloat(i + 1)));
      Apcomplex piece = period(f, lower, upper, piecePrecision, rules);
      sum = sum.add(piece);
      final boolean zero = piece.real().signum() == 0 && piece.imag().signum() == 0;
      if (n < 0 && zero) {
        // the series starts with the first period which counts: UnitStep(x-10)*Sin(x)/x^2
        continue;
      }
      if (zero && lastZero) {
        // two periods in a row which are 0: so are the remaining ones
        return sum;
      }
      lastZero = zero;
      partialSums[++n] = sum;
      // a period which adds nothing at the precision, twice in a row: the envelope decays so fast
      // that the sum itself has converged, an extrapolation of such terms only loses digits
      final boolean negligible = ApcomplexMath.abs(piece)
          .compareTo(goal.multiply(ApcomplexMath.abs(sum))) <= 0;
      if (negligible && lastNegligible) {
        return sum;
      }
      lastNegligible = negligible;
      if (n < 3) {
        continue;
      }
      Apcomplex estimate =
          ApfloatSeriesAcceleration.levinUOfPartialSums(partialSums, n, workPrecision);
      if (estimate == null) {
        continue;
      }
      if (previous != null) {
        Apfloat change = ApcomplexMath.abs(estimate.subtract(previous));
        Apfloat size = ApcomplexMath.abs(estimate);
        if (change.compareTo(goal.multiply(size)) <= 0 && n >= 6) {
          return estimate;
        }
        if (bestChange == null || change.compareTo(bestChange) < 0) {
          bestChange = change;
          best = estimate;
        }
      }
      previous = estimate;
    }
    // the estimate which changed least, if it changed within the precision
    if (best != null && bestChange
        .compareTo(goal.multiply(new Apfloat(100)).multiply(ApcomplexMath.abs(best))) <= 0) {
      return best;
    }
    return null;
  }

  /** The fewest nodes of the Gauss-Legendre rules for a period; the next rules double them. */
  private static final int PERIOD_NODES = 20;

  /** The most nodes of the Gauss-Legendre rules for a period. */
  private static final int MAX_PERIOD_NODES = 320;

  /** The factor by which the square of a relative change must stay below the goal. */
  private static final Apfloat SQUARE_MARGIN = new Apfloat(10000);

  /**
   * The integral over one period, where the integrand is smooth: Gauss-Legendre rules of
   * {@link #PERIOD_NODES}, twice as many, ... nodes until the change between two of them shows
   * that the last one is accurate to the precision. Double exponential quadrature is accurate as
   * well, with many more samples.
   *
   * @param rules the rules computed so far, by their number of nodes
   */
  private static Apcomplex period(ApfloatDoubleExponential.Sampler f, Apfloat a, Apfloat b,
      long precision, Map<Integer, Apfloat[][]> rules) throws ApfloatDoubleExponential.Failure {
    final long workPrecision = precision + 10L;
    final Apfloat half = b.subtract(a).divide(new Apfloat(2, workPrecision));
    final Apfloat middle = a.add(half);
    final Apfloat goal = ApfloatMath.pow(new Apfloat(10, workPrecision), -precision);
    Apcomplex previous = null;
    for (int m = PERIOD_NODES; m <= MAX_PERIOD_NODES; m *= 2) {
      Apfloat[][] rule = rules.computeIfAbsent(m, k -> ApfloatGaussLegendre.rule(k, workPrecision));
      Apcomplex sum = Apcomplex.ZERO;
      for (int i = 0; i < m; i++) {
        Apcomplex value = f.value(middle.add(half.multiply(rule[0][i])));
        if (value == null) {
          // no numerical value at a node: the double exponential rule reports it
          return ApfloatDoubleExponential.integrate(f, a, b, precision);
        }
        sum = sum.add(value.multiply(rule[1][i]));
      }
      Apcomplex estimate = sum.multiply(half);
      if (previous != null) {
        // the error falls geometrically with the nodes: the rule of twice the nodes has about the
        // square of the relative error of the other one, which is about their difference
        Apfloat size = ApcomplexMath.abs(estimate);
        Apfloat change = ApcomplexMath.abs(estimate.subtract(previous));
        if (change.signum() == 0 || size.signum() != 0 && change.multiply(change)
            .compareTo(goal.multiply(size).multiply(size).divide(SQUARE_MARGIN)) <= 0) {
          return estimate;
        }
      }
      previous = estimate;
    }
    return ApfloatDoubleExponential.integrate(f, a, b, precision);
  }
}
