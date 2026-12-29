package org.matheclipse.core.reflection.system;

import java.util.Arrays;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.numerics.linalg.SymmetricEigenvalues;

/**
 * The fit of a mixture of normal distributions to the rows of a matrix by the expectation
 * maximization algorithm.
 *
 * <p>
 * The likelihood of a mixture is unbounded, because a component may contract to a single point. A
 * component therefore gets a variance of at least the squared median distance of the different
 * points to their nearest neighbors in every direction.
 */
final class GaussianMixtureFit {

  /** The largest number of components which are tried. */
  static final int MAX_COMPONENTS = 10;

  private static final int MAX_STEPS = 500;

  private final int n;
  private final int d;
  private final double[][] x;
  final double[] weights;
  final double[][] means;
  final double[][][] covariances;
  private double logLikelihood = Double.NEGATIVE_INFINITY;

  private GaussianMixtureFit(double[][] x, int k) {
    this.x = x;
    this.n = x.length;
    this.d = x[0].length;
    this.weights = new double[k];
    this.means = new double[k][d];
    this.covariances = new double[k][d][d];
  }

  /**
   * @param components the number of components, or <code>0</code> for the one with the least
   * Bayesian
   *        information criterion
   * @return <code>null</code> if there is no fit
   */
  static GaussianMixtureFit of(double[][] x, int components, EvalEngine engine) {
    final int d = x[0].length;
    final double[][] different = different(x);
    if (different.length < 2 || components > different.length) {
      return null;
    }
    final double floor = floor(x, different, engine);
    if (components > 0) {
      return fit(x, components, floor, engine);
    }
    final int largest =
        Math.max(1, Math.min(MAX_COMPONENTS, Math.min(different.length, x.length / (d + 1))));
    GaussianMixtureFit best = null;
    double least = Double.POSITIVE_INFINITY;
    for (int k = 1; k <= largest; k++) {
      final GaussianMixtureFit fit = fit(x, k, floor, engine);
      if (fit != null) {
        final double parameters = k * (1.0 + d + d * (d + 1) / 2.0) - 1.0;
        final double criterion = parameters * Math.log(x.length) - 2.0 * fit.logLikelihood;
        if (criterion < least) {
          least = criterion;
          best = fit;
        }
      }
    }
    return best;
  }

  private static double[][] different(double[][] x) {
    final double[][] sorted = x.clone();
    Arrays.sort(sorted, Arrays::compare);
    int count = 0;
    for (int i = 0; i < sorted.length; i++) {
      if (count == 0 || !Arrays.equals(sorted[count - 1], sorted[i])) {
        sorted[count++] = sorted[i];
      }
    }
    return Arrays.copyOf(sorted, count);
  }

  private static double squaredDistance(double[] a, double[] b) {
    double sum = 0.0;
    for (int j = 0; j < a.length; j++) {
      sum += (a[j] - b[j]) * (a[j] - b[j]);
    }
    return sum;
  }

  /** The least variance of a component. */
  private static double floor(double[][] x, double[][] different, EvalEngine engine) {
    final double[] nearest = new double[different.length];
    for (int i = 0; i < different.length; i++) {
      engine.checkTimeLimit();
      nearest[i] = Double.POSITIVE_INFINITY;
      // the points are sorted by their first coordinates
      for (int step = -1; step <= 1; step += 2) {
        for (int j = i + step; j >= 0 && j < different.length; j += step) {
          final double first = different[i][0] - different[j][0];
          if (first * first >= nearest[i]) {
            break;
          }
          nearest[i] = Math.min(nearest[i], squaredDistance(different[i], different[j]));
        }
      }
    }
    Arrays.sort(nearest);
    final double median =
        0.5 * (nearest[(nearest.length - 1) / 2] + nearest[nearest.length / 2]);
    return Math.max(median,
        1.0e-4 * trace(covariance(x, mean(x), x.length, engine)) / x[0].length);
  }

  static double[] mean(double[][] x) {
    final double[] mean = new double[x[0].length];
    for (double[] row : x) {
      for (int j = 0; j < mean.length; j++) {
        mean[j] += row[j] / x.length;
      }
    }
    return mean;
  }

  static double[][] covariance(double[][] x, double[] mean, double divisor, EvalEngine engine) {
    final int d = mean.length;
    final double[][] covariance = new double[d][d];
    for (double[] row : x) {
      engine.checkTimeLimit();
      for (int a = 0; a < d; a++) {
        for (int b = 0; b <= a; b++) {
          covariance[a][b] += (row[a] - mean[a]) * (row[b] - mean[b]) / divisor;
        }
      }
    }
    for (int a = 0; a < d; a++) {
      for (int b = 0; b < a; b++) {
        covariance[b][a] = covariance[a][b];
      }
    }
    return covariance;
  }

  private static double trace(double[][] m) {
    double sum = 0.0;
    for (int i = 0; i < m.length; i++) {
      sum += m[i][i];
    }
    return sum;
  }

  /**
   * The lower triangular matrix <code>L</code> with <code>L.Transpose(L) == m</code>, or
   * <code>null</code> if <code>m</code> isn't positive definite up to rounding errors.
   */
  static double[][] cholesky(double[][] m) {
    final int d = m.length;
    final double[][] l = new double[d][d];
    for (int i = 0; i < d; i++) {
      for (int j = 0; j <= i; j++) {
        double sum = m[i][j];
        for (int k = 0; k < j; k++) {
          sum -= l[i][k] * l[j][k];
        }
        if (i > j) {
          l[i][j] = sum / l[j][j];
        } else if (sum > 1.0e-13 * m[i][i]) {
          l[i][i] = Math.sqrt(sum);
        } else {
          return null;
        }
      }
    }
    return l;
  }

  /** The logarithm of the density of the normal distribution. */
  static double logDensity(double[] x, double[] mean, double[][] l) {
    final int d = mean.length;
    final double[] z = new double[d];
    double sum = d * Math.log(2.0 * Math.PI);
    for (int i = 0; i < d; i++) {
      double value = x[i] - mean[i];
      for (int k = 0; k < i; k++) {
        value -= l[i][k] * z[k];
      }
      z[i] = value / l[i][i];
      sum += z[i] * z[i] + 2.0 * Math.log(l[i][i]);
    }
    return -0.5 * sum;
  }

  /** The starting means: each one is the point which is farthest from the ones before. */
  private void start() {
    final double[] distance = new double[n];
    final double[] mean = mean(x);
    Arrays.fill(distance, Double.POSITIVE_INFINITY);
    int next = 0;
    for (int i = 1; i < n; i++) {
      if (squaredDistance(x[i], mean) > squaredDistance(x[next], mean)) {
        next = i;
      }
    }
    for (int c = 0; c < means.length; c++) {
      means[c] = x[next].clone();
      next = 0;
      for (int i = 0; i < n; i++) {
        distance[i] = Math.min(distance[i], squaredDistance(x[i], means[c]));
        if (distance[i] > distance[next]) {
          next = i;
        }
      }
    }
  }

  private static GaussianMixtureFit fit(double[][] x, int k, double floor, EvalEngine engine) {
    final GaussianMixtureFit fit = new GaussianMixtureFit(x, k);
    fit.start();
    // the points belong to the nearest starting mean at first
    final double[][] parts = new double[fit.n][k];
    for (int i = 0; i < fit.n; i++) {
      int nearest = 0;
      for (int c = 1; c < k; c++) {
        if (squaredDistance(x[i], fit.means[c]) < squaredDistance(x[i], fit.means[nearest])) {
          nearest = c;
        }
      }
      parts[i][nearest] = 1.0;
    }
    for (int step = 0; step < MAX_STEPS; step++) {
      engine.checkTimeLimit();
      final double before = fit.logLikelihood;
      if (!fit.maximize(parts, floor, engine) || !fit.expect(parts, engine)) {
        return null;
      }
      if (Math.abs(fit.logLikelihood - before) <= 1.0e-10 * Math.abs(fit.logLikelihood)) {
        break;
      }
    }
    return fit;
  }

  /** The weights, means and covariances for the given parts of the points. */
  private boolean maximize(double[][] parts, double floor, EvalEngine engine) {
    for (int c = 0; c < weights.length; c++) {
      double total = 0.0;
      Arrays.fill(means[c], 0.0);
      for (int i = 0; i < n; i++) {
        total += parts[i][c];
        for (int a = 0; a < d; a++) {
          means[c][a] += parts[i][c] * x[i][a];
        }
      }
      if (!(total > 1.0e-10)) {
        return false;
      }
      weights[c] = total / n;
      for (int a = 0; a < d; a++) {
        means[c][a] /= total;
      }
      final double[][] covariance = new double[d][d];
      for (int i = 0; i < n; i++) {
        engine.checkTimeLimit();
        for (int a = 0; a < d; a++) {
          for (int b = 0; b < d; b++) {
            covariance[a][b] +=
                parts[i][c] * ((x[i][a] - means[c][a]) * (x[i][b] - means[c][b])) / total;
          }
        }
      }
      covariances[c] = raise(covariance, floor, engine);
    }
    return true;
  }

  /** The matrix with its eigenvalues raised to at least <code>floor</code>. */
  private static double[][] raise(double[][] covariance, double floor, EvalEngine engine) {
    final int d = covariance.length;
    if (d == 1) {
      covariance[0][0] = Math.max(covariance[0][0], floor);
      return covariance;
    }
    final SymmetricEigenvalues eigen = SymmetricEigenvalues.of(covariance, engine);
    if (eigen == null) {
      for (int a = 0; a < d; a++) {
        covariance[a][a] += floor;
      }
      return covariance;
    }
    final double[] values = eigen.values;
    if (Arrays.stream(values).allMatch(value -> value >= floor)) {
      return covariance;
    }
    final double[][] result = new double[d][d];
    for (int e = 0; e < d; e++) {
      final double[] vector = eigen.vectors[e];
      final double value = Math.max(values[e], floor);
      for (int a = 0; a < d; a++) {
        for (int b = 0; b < d; b++) {
          result[a][b] += value * (vector[a] * vector[b]);
        }
      }
    }
    return result;
  }

  /** The parts of the points which belong to the components, and the likelihood. */
  private boolean expect(double[][] parts, EvalEngine engine) {
    final int k = weights.length;
    final double[][][] roots = new double[k][][];
    for (int c = 0; c < k; c++) {
      roots[c] = cholesky(covariances[c]);
      if (roots[c] == null) {
        return false;
      }
    }
    double total = 0.0;
    for (int i = 0; i < n; i++) {
      engine.checkTimeLimit();
      double largest = Double.NEGATIVE_INFINITY;
      for (int c = 0; c < k; c++) {
        parts[i][c] = Math.log(weights[c]) + logDensity(x[i], means[c], roots[c]);
        largest = Math.max(largest, parts[i][c]);
      }
      double sum = 0.0;
      for (int c = 0; c < k; c++) {
        parts[i][c] = Math.exp(parts[i][c] - largest);
        sum += parts[i][c];
      }
      for (int c = 0; c < k; c++) {
        parts[i][c] /= sum;
      }
      total += largest + Math.log(sum);
    }
    logLikelihood = total;
    return Double.isFinite(total);
  }
}
