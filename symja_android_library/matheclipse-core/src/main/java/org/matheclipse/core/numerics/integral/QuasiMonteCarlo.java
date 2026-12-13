package org.matheclipse.core.numerics.integral;

import java.util.SplittableRandom;
import java.util.function.ToDoubleFunction;
import org.hipparchus.random.SobolSequenceGenerator;
import org.matheclipse.core.eval.EvalEngine;

/**
 * Monte Carlo and randomized quasi-Monte Carlo integration over a box of any dimension, with
 * finite or infinite limits.
 *
 * <p>
 * The quasi-Monte Carlo rule samples the points of a Sobol sequence, shifted modulo 1 by a random
 * vector (a Cranley-Patterson rotation). {@link #REPLICATES} independent shifts give independent
 * unbiased estimates of the integral; their mean is the result and three standard errors of the
 * mean are the error estimate. The plain Monte Carlo rule takes pseudorandom points in each
 * replicate instead. The number of points is doubled until the error estimate meets the goal or
 * the next doubling would exceed the allowed number of integrand evaluations.
 *
 * <p>
 * An infinite limit is mapped onto the unit interval: <code>x = a + u/(1-u)</code> for <code>[a,
 * Infinity)</code>, <code>x = b - (1-u)/u</code> for <code>(-Infinity, b]</code> and <code>x =
 * tan(Pi (u - 1/2))</code> for the whole real line, each with its Jacobian.
 *
 * <p>
 * The error of the quasi-Monte Carlo rule decreases nearly like <code>1/n</code> for a smooth
 * integrand, the one of the Monte Carlo rule like <code>1/Sqrt(n)</code> - both independent of the
 * dimension, unlike nested one-dimensional rules whose cost grows exponentially with it.
 */
public final class QuasiMonteCarlo {

  /** The number of independently shifted (or independently drawn) point sets. */
  public static final int REPLICATES = 8;

  /** The number of points of each replicate in the first round. */
  private static final int FIRST_ROUND = 256;

  /** The factor of the standard error of the replicate means which is the error estimate. */
  private static final double ERROR_FACTOR = 3.0;

  /** The largest dimension of the Sobol sequence's direction numbers. */
  public static final int MAX_DIMENSION = 1000;

  /** The estimate and the error estimate of an integral. */
  public static final class Result {
    /** The mean of the replicate estimates. */
    public final double estimate;
    /** Three standard errors of {@link #estimate}. */
    public final double error;
    /** The number of integrand evaluations. */
    public final long evaluations;
    /** Whether the error estimate met the goal. */
    public final boolean converged;

    Result(double estimate, double error, long evaluations, boolean converged) {
      this.estimate = estimate;
      this.error = error;
      this.evaluations = evaluations;
      this.converged = converged;
    }
  }

  private QuasiMonteCarlo() {}

  /**
   * The integral of <code>f</code> over the box <code>lower[i] &lt;= x[i] &lt;= upper[i]</code>.
   *
   * @param f the integrand; a value which isn't finite stops the integration
   * @param lower the lower limits, which may be <code>-Infinity</code>
   * @param upper the upper limits, which may be <code>Infinity</code>; each at least the lower one
   * @param quasi <code>true</code> for Sobol points, <code>false</code> for pseudorandom points
   * @param epsabs the absolute error goal
   * @param epsrel the relative error goal
   * @param maxEvaluations the largest number of integrand evaluations
   * @param seed the seed of the random shifts or points
   * @param engine checks the time limit between the rounds
   * @return <code>null</code> if the integrand had a value which isn't a finite real number
   */
  public static Result integrate(ToDoubleFunction<double[]> f, double[] lower, double[] upper,
      boolean quasi, double epsabs, double epsrel, long maxEvaluations, long seed,
      EvalEngine engine) {
    final int dimension = lower.length;
    if (dimension < 1 || dimension > MAX_DIMENSION) {
      throw new IllegalArgumentException("dimension " + dimension);
    }
    final SplittableRandom random = new SplittableRandom(seed);
    // the random shifts of the Sobol points, or the generators of the pseudorandom points
    final double[][] shifts = new double[REPLICATES][dimension];
    final SplittableRandom[] generators = new SplittableRandom[REPLICATES];
    for (int r = 0; r < REPLICATES; r++) {
      for (int d = 0; d < dimension; d++) {
        shifts[r][d] = random.nextDouble();
      }
      generators[r] = random.split();
    }
    final SobolSequenceGenerator sobol = quasi ? new SobolSequenceGenerator(dimension) : null;
    final double[] sums = new double[REPLICATES];
    final double[] unit = new double[dimension];
    final double[] point = new double[dimension];
    long perReplicate = 0;
    long evaluations = 0;
    // the two rounds which an estimate needs at least fit into the evaluations allowed
    long round = Math.max(1L, Math.min(FIRST_ROUND, maxEvaluations / (2L * REPLICATES)));
    double estimate = 0.0;
    double error = Double.POSITIVE_INFINITY;
    int rounds = 0;
    while (true) {
      for (long i = 0; i < round; i++) {
        final double[] base = quasi ? sobol.nextVector() : null;
        for (int r = 0; r < REPLICATES; r++) {
          for (int d = 0; d < dimension; d++) {
            if (quasi) {
              double u = base[d] + shifts[r][d];
              unit[d] = u >= 1.0 ? u - 1.0 : u;
            } else {
              unit[d] = generators[r].nextDouble();
            }
          }
          final double jacobian = toBox(unit, lower, upper, point);
          double value = 0.0;
          if (jacobian != 0.0) {
            value = f.applyAsDouble(point);
            if (!Double.isFinite(value)) {
              return null;
            }
            value *= jacobian;
          }
          sums[r] += value;
        }
        if ((i & 63) == 63) {
          engine.checkTimeLimit();
        }
      }
      perReplicate += round;
      evaluations = perReplicate * REPLICATES;
      rounds++;
      // the mean and the standard error of the replicate means
      double mean = 0.0;
      for (int r = 0; r < REPLICATES; r++) {
        mean += sums[r] / perReplicate;
      }
      mean /= REPLICATES;
      double variance = 0.0;
      for (int r = 0; r < REPLICATES; r++) {
        double deviation = sums[r] / perReplicate - mean;
        variance += deviation * deviation;
      }
      variance /= REPLICATES - 1;
      estimate = mean;
      error = ERROR_FACTOR * Math.sqrt(variance / REPLICATES);
      if (rounds >= 2 && error <= Math.max(epsabs, epsrel * Math.abs(estimate))) {
        return new Result(estimate, error, evaluations, true);
      }
      // the next round doubles the points of each replicate
      round = perReplicate;
      if (evaluations + round * REPLICATES > maxEvaluations) {
        return new Result(estimate, error, evaluations, false);
      }
      engine.checkTimeLimit();
    }
  }

  /**
   * Map a point of the unit cube into the box.
   *
   * @param unit the coordinates in <code>[0, 1)</code>
   * @param point receives the coordinates in the box
   * @return the Jacobian of the map, <code>0</code> at a point which an infinite limit maps to
   *         infinity
   */
  private static double toBox(double[] unit, double[] lower, double[] upper, double[] point) {
    double jacobian = 1.0;
    for (int d = 0; d < unit.length; d++) {
      final double u = unit[d];
      final double a = lower[d];
      final double b = upper[d];
      if (Double.isFinite(a) && Double.isFinite(b)) {
        point[d] = a + (b - a) * u;
        jacobian *= b - a;
      } else if (Double.isFinite(a)) {
        // [a, Infinity)
        final double rest = 1.0 - u;
        point[d] = a + u / rest;
        jacobian /= rest * rest;
      } else if (u <= 0.0) {
        // u == 0 is the end at -Infinity, which carries no weight
        return 0.0;
      } else if (Double.isFinite(b)) {
        // (-Infinity, b]
        point[d] = b - (1.0 - u) / u;
        jacobian /= u * u;
      } else {
        // (-Infinity, Infinity)
        final double x = Math.tan(Math.PI * (u - 0.5));
        point[d] = x;
        jacobian *= Math.PI * (1.0 + x * x);
      }
    }
    return jacobian;
  }
}
