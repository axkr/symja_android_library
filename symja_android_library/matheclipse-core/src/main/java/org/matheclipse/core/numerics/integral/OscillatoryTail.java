package org.matheclipse.core.numerics.integral;

import java.util.function.DoubleUnaryOperator;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.numerics.integral.Quadrature.QuadratureResult;

/**
 * The integral of <code>g(x)*Sin(w*x+c)</code> or <code>g(x)*Cos(w*x+c)</code> over
 * <code>[a, Infinity)</code>, for a <code>g</code> which tends to <code>0</code>: integrate from
 * one zero of the oscillating factor to the next and sum the resulting alternating series with
 * {@link WynnEpsilon} acceleration (Longman's method, the idea behind QUADPACK's
 * <code>QAWF</code>).
 *
 * <p>
 * Longman, I. (1956). Note on a method for computing infinite integrals of oscillatory functions.
 * Mathematical Proceedings of the Cambridge Philosophical Society, 52(4), 764-768.
 */
public final class OscillatoryTail {

  /** The maximum number of half periods. */
  public static final int MAX_PIECES = 200;

  private OscillatoryTail() {
    // static methods only
  }

  /**
   * @param f the whole integrand
   * @param a the finite lower limit
   * @param w the frequency, not <code>0</code>
   * @param c the phase
   * @param cosine <code>true</code> for a <code>Cos(w*x+c)</code> factor, <code>false</code> for
   *        <code>Sin(w*x+c)</code>
   * @param epsabs absolute error tolerance
   * @param epsrel relative error tolerance
   * @param maxEvaluations the evaluation budget for each half period
   * @return the result; {@link QuadratureResult#STATUS_DIVERGENT} if the accelerated sums did not
   *         settle within {@link #MAX_PIECES} half periods, or the status of a half period which
   *         failed
   */
  public static QuadratureResult integrate(DoubleUnaryOperator f, double a, double w, double c,
      boolean cosine, double epsabs, double epsrel, int maxEvaluations) {
    final GaussKronrod rule = new GaussKronrod(epsabs, epsrel, maxEvaluations);
    final double halfPeriod = Math.PI / Math.abs(w);
    // the zeros of the factor are the x where t = (w*x + c - phase0)/Pi is an integer
    final double phase0 = cosine ? Math.PI / 2.0 : 0.0;
    final double t = (w * a + c - phase0) / Math.PI;
    final double k = w > 0 ? Math.floor(t) + 1.0 : Math.ceil(t) - 1.0;
    double lower = a;
    double upper = (Math.PI * k + phase0 - c) / w;

    final WynnEpsilon epsilon = new WynnEpsilon(MAX_PIECES);
    double sum = 0.0;
    double error = 0.0;
    int evaluations = 0;
    double previous = Double.NaN;
    double beforePrevious = Double.NaN;
    for (int i = 0; i < MAX_PIECES; i++) {
      QuadratureResult piece = rule.integrate(f, lower, upper);
      evaluations += piece.evaluations;
      if (piece.status != QuadratureResult.STATUS_OK) {
        return new QuadratureResult(sum, Double.NaN, evaluations, piece.status, piece.worstPoint);
      }
      sum += piece.estimate;
      error += piece.error;
      double estimate = epsilon.add(sum);
      double tolerance = Math.max(epsabs, epsrel * Math.abs(estimate));
      if (i >= 4 && Math.abs(estimate - previous) <= tolerance
          && Math.abs(previous - beforePrevious) <= tolerance) {
        return new QuadratureResult(estimate, Math.abs(estimate - previous) + error, evaluations,
            QuadratureResult.STATUS_OK, Double.NaN);
      }
      beforePrevious = previous;
      previous = estimate;
      lower = upper;
      upper += halfPeriod;
    }
    return new QuadratureResult(previous, Double.NaN, evaluations,
        QuadratureResult.STATUS_DIVERGENT, lower);
  }

  /**
   * The highest order of the Levin transformation, and the number of periods less one: beyond it
   * cancellation eats the digits.
   */
  private static final int MAX_LEVIN_ORDER = 30;

  /** The relative tolerance of a period: QUADPACK rejects one below <code>50*ulp(1)</code>. */
  private static final double MIN_PERIOD_RELATIVE_TOLERANCE = 1.0e-13;

  /**
   * How far beyond the tolerance the smallest change between two orders of the transformation may
   * be, for an estimate which did not settle within the tolerance.
   */
  private static final double SETTLED_FACTOR = 100.0;

  /** The most periods which do not count before the first one which does. */
  public static final int MAX_LEADING_PERIODS = 100;

  /**
   * The integral of a periodic integrand with a decaying envelope over <code>[a, Infinity)</code>,
   * for example <code>1/((2+Sin(x))*(1+x^2))</code>: integrate period by period and extrapolate the
   * series of the periods with the Levin u transformation. Its terms need not alternate - the
   * periods of a positive integrand form a series which converges like <code>1/n^2</code>, which
   * the epsilon algorithm accelerates badly.
   *
   * <p>
   * The caller makes sure that the envelope decays: the periods of <code>Sin(x)</code> sum to
   * <code>0</code>. Periods which do not count before the first one which does, like those of
   * <code>UnitStep(x-10)*Sin(x)/x^2</code> before <code>10</code>, are added but don't start the
   * series; two such periods in a row after it end the sum.
   *
   * <p>
   * Levin, D. (1973). Development of non-linear transformations for improving convergence of
   * sequences. International Journal of Computer Mathematics, 3, 371-388.
   *
   * @param f the integrand
   * @param a the finite lower limit
   * @param period the length of a period, positive
   * @param epsabs absolute error tolerance
   * @param epsrel relative error tolerance
   * @param maxEvaluations the evaluation budget for each period
   * @param engine the engine whose time limit the periods check
   * @return the result; {@link QuadratureResult#STATUS_DIVERGENT} if the transformed sums did not
   *         settle within <code>MAX_LEVIN_ORDER+1</code> periods or no period counts among the
   *         first {@link #MAX_LEADING_PERIODS}, or the status of a period which failed
   */
  public static QuadratureResult integratePeriods(DoubleUnaryOperator f, double a, double period,
      double epsabs, double epsrel, int maxEvaluations, EvalEngine engine) {
    // the transformation magnifies the errors of the periods: integrate them close to roundoff
    final GaussKronrod rule = new GaussKronrod(epsabs * 1.0e-3,
        Math.max(MIN_PERIOD_RELATIVE_TOLERANCE, epsrel * 1.0e-3), maxEvaluations);
    final double[] partialSums = new double[MAX_LEVIN_ORDER + 1];
    double sum = 0.0;
    double error = 0.0;
    int evaluations = 0;
    double previous = Double.NaN;
    double best = Double.NaN;
    double bestChange = Double.POSITIVE_INFINITY;
    // the index of the last partial sum of the series, -1 before its first period
    int n = -1;
    boolean lastNegligible = false;
    double upper = a;
    for (int i = 0; n < MAX_LEVIN_ORDER; i++) {
      engine.checkTimeLimit();
      if (n < 0 && i > MAX_LEADING_PERIODS) {
        // no period which counts: not an integrand with a decaying envelope
        return new QuadratureResult(sum, Double.NaN, evaluations,
            QuadratureResult.STATUS_DIVERGENT, upper);
      }
      double lower = upper;
      upper = a + (i + 1) * period;
      QuadratureResult piece = rule.integrate(f, lower, upper);
      evaluations += piece.evaluations;
      if (piece.status != QuadratureResult.STATUS_OK) {
        return new QuadratureResult(sum, Double.NaN, evaluations, piece.status, piece.worstPoint);
      }
      sum += piece.estimate;
      error += piece.error;
      final boolean negligible =
          piece.estimate == 0.0 || Math.abs(piece.estimate) <= 0.01 * epsabs;
      if (n < 0 && negligible) {
        // the series starts with the first period which counts: UnitStep(x-10)*Sin(x)/x^2
        continue;
      }
      if (negligible && lastNegligible) {
        // two periods in a row which do not count: neither do the remaining ones
        return new QuadratureResult(sum, error, evaluations, QuadratureResult.STATUS_OK,
            Double.NaN);
      }
      lastNegligible = negligible;
      partialSums[++n] = sum;
      if (n < 3) {
        continue;
      }
      double estimate = levinU(partialSums, 0, n);
      if (!Double.isFinite(estimate)) {
        continue;
      }
      double change = Math.abs(estimate - previous);
      double tolerance = Math.max(epsabs, epsrel * Math.abs(estimate));
      if (change <= tolerance && n >= 6) {
        return new QuadratureResult(estimate, change + error, evaluations,
            QuadratureResult.STATUS_OK, Double.NaN);
      }
      if (change < bestChange) {
        bestChange = change;
        best = estimate;
      }
      previous = estimate;
    }
    // the transformation of a higher order loses more digits than it gains: the estimate which
    // changed least, if that change is small
    double tolerance = Math.max(epsabs, epsrel * Math.abs(best));
    if (bestChange <= SETTLED_FACTOR * tolerance) {
      return new QuadratureResult(best, bestChange + error, evaluations,
          QuadratureResult.STATUS_OK, Double.NaN);
    }
    return new QuadratureResult(best, Double.NaN, evaluations, QuadratureResult.STATUS_DIVERGENT,
        upper);
  }

  /**
   * The Levin u transformation <code>L(k, n)</code> of the partial sums
   * <code>s[n], ..., s[n+k]</code>, with the remainder estimates <code>(m+1)*(s[m]-s[m-1])</code>.
   *
   * @return <code>NaN</code> if a term is <code>0</code>
   */
  static double levinU(double[] s, int n, int k) {
    double numerator = 0.0;
    double denominator = 0.0;
    double binomial = 1.0;
    final double last = n + k + 1.0;
    for (int j = 0; j <= k; j++) {
      int m = n + j;
      double term = m == 0 ? s[0] : s[m] - s[m - 1];
      if (term == 0.0) {
        return Double.NaN;
      }
      double omega = (m + 1.0) * term;
      double weight = binomial * Math.pow((m + 1.0) / last, k - 1) / omega;
      if ((j & 1) != 0) {
        weight = -weight;
      }
      numerator += weight * s[m];
      denominator += weight;
      binomial = binomial * (k - j) / (j + 1.0);
    }
    return numerator / denominator;
  }
}
