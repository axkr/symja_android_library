package org.matheclipse.core.numerics.linalg;

import org.matheclipse.core.eval.EvalEngine;

/**
 * The eigenvalues and orthonormal eigenvectors of a real symmetric matrix, by Householder's
 * reduction to a tridiagonal matrix and the implicit QL algorithm.
 *
 * <p>
 * All loops check the time limit of the engine. An element next to the diagonal is neglected if it
 * is small in comparison with the whole matrix, so that singular matrices converge, too.
 */
public final class SymmetricEigenvalues {

  private static final double EPSILON = 0x1.0p-52;

  /** The largest number of QL steps for one eigenvalue. */
  private static final int MAX_STEPS = 100;

  /** the eigenvalues in descending order */
  public final double[] values;
  /** the eigenvectors as rows */
  public final double[][] vectors;

  private SymmetricEigenvalues(double[] values, double[][] vectors) {
    this.values = values;
    this.vectors = vectors;
  }

  /**
   * @param matrix a symmetric matrix, which isn't changed
   * @return <code>null</code> if an element isn't finite or the algorithm doesn't converge
   */
  public static SymmetricEigenvalues of(double[][] matrix, EvalEngine engine) {
    final int n = matrix.length;
    final double[][] a = new double[n][];
    double largest = 0.0;
    for (int i = 0; i < n; i++) {
      a[i] = matrix[i].clone();
      for (double x : a[i]) {
        if (!Double.isFinite(x)) {
          return null;
        }
        largest = Math.max(largest, Math.abs(x));
      }
    }
    if (largest > 0.0) {
      // a power of two, so that squares neither overflow nor vanish
      final int exponent = Math.getExponent(largest);
      for (double[] row : a) {
        for (int j = 0; j < n; j++) {
          row[j] = Math.scalb(row[j], -exponent);
        }
      }
      final SymmetricEigenvalues result = decompose(a, engine);
      if (result != null) {
        for (int i = 0; i < n; i++) {
          result.values[i] = Math.scalb(result.values[i], exponent);
        }
      }
      return result;
    }
    return decompose(a, engine);
  }

  private static SymmetricEigenvalues decompose(double[][] a, EvalEngine engine) {
    final int n = a.length;
    final double[] d = new double[n];
    // e[k] is the element at (k, k+1)
    final double[] e = new double[n];
    final double[] factors = new double[n];
    final double[] p = new double[n];
    for (int k = 0; k + 1 < n; k++) {
      engine.checkTimeLimit();
      d[k] = a[k][k];
      // a[k][k+1..] becomes the vector of the reflection 1 - factor*v.Transpose(v)
      final double[] v = a[k];
      double tail = 0.0;
      for (int j = k + 2; j < n; j++) {
        tail += v[j] * v[j];
      }
      if (tail == 0.0) {
        e[k] = v[k + 1];
        continue;
      }
      final double norm = Math.sqrt(v[k + 1] * v[k + 1] + tail);
      e[k] = v[k + 1] > 0.0 ? -norm : norm;
      v[k + 1] -= e[k];
      final double factor = 2.0 / (v[k + 1] * v[k + 1] + tail);
      factors[k] = factor;
      double product = 0.0;
      for (int i = k + 1; i < n; i++) {
        final double[] row = a[i];
        double sum = 0.0;
        for (int j = k + 1; j < n; j++) {
          sum += row[j] * v[j];
        }
        p[i] = factor * sum;
        product += p[i] * v[i];
      }
      final double half = 0.5 * factor * product;
      for (int i = k + 1; i < n; i++) {
        p[i] -= half * v[i];
      }
      for (int i = k + 1; i < n; i++) {
        final double[] row = a[i];
        final double vi = v[i];
        final double pi = p[i];
        for (int j = k + 1; j < n; j++) {
          row[j] -= vi * p[j] + pi * v[j];
        }
      }
    }
    d[n - 1] = a[n - 1][n - 1];

    // the product of the reflections; its rows become the eigenvectors
    final double[][] q = new double[n][n];
    for (int i = 0; i < n; i++) {
      q[i][i] = 1.0;
    }
    for (int k = n - 3; k >= 0; k--) {
      if (factors[k] == 0.0) {
        continue;
      }
      engine.checkTimeLimit();
      final double[] v = a[k];
      for (int i = k + 1; i < n; i++) {
        final double[] row = q[i];
        double sum = 0.0;
        for (int j = k + 1; j < n; j++) {
          sum += row[j] * v[j];
        }
        sum *= factors[k];
        for (int j = k + 1; j < n; j++) {
          row[j] -= sum * v[j];
        }
      }
    }
    if (!iterate(d, e, q, engine)) {
      return null;
    }
    final Integer[] order = new Integer[n];
    for (int i = 0; i < n; i++) {
      order[i] = i;
    }
    java.util.Arrays.sort(order, (i, j) -> Double.compare(d[j], d[i]));
    final double[] values = new double[n];
    final double[][] vectors = new double[n][];
    for (int i = 0; i < n; i++) {
      values[i] = d[order[i]];
      vectors[i] = q[order[i]];
    }
    return new SymmetricEigenvalues(values, vectors);
  }

  /**
   * Make the tridiagonal matrix diagonal.
   *
   * @param d the diagonal, which becomes the eigenvalues
   * @param e the elements next to it
   * @param q the rows are rotated with the matrix
   * @return <code>false</code> if there is no convergence
   */
  private static boolean iterate(double[] d, double[] e, double[][] q, EvalEngine engine) {
    final int n = d.length;
    double scale = 0.0;
    for (int i = 0; i < n; i++) {
      scale = Math.max(scale, Math.abs(d[i]) + Math.abs(e[i]));
    }
    final double negligible = EPSILON * scale;
    for (int l = 0; l < n; l++) {
      for (int step = 0;; step++) {
        int m = l;
        while (m + 1 < n && Math.abs(e[m]) > negligible) {
          m++;
        }
        if (m == l) {
          break;
        }
        if (step == MAX_STEPS) {
          return false;
        }
        engine.checkTimeLimit();
        // the eigenvalue of the first 2 x 2 block next to d[l]
        double g = (d[l + 1] - d[l]) / (2.0 * e[l]);
        double r = Math.hypot(g, 1.0);
        g = d[m] - d[l] + e[l] / (g + Math.copySign(r, g));
        double s = 1.0;
        double c = 1.0;
        double shift = 0.0;
        int i = m - 1;
        for (; i >= l; i--) {
          double f = s * e[i];
          final double b = c * e[i];
          r = Math.hypot(f, g);
          e[i + 1] = r;
          if (r == 0.0) {
            d[i + 1] -= shift;
            e[m] = 0.0;
            break;
          }
          s = f / r;
          c = g / r;
          g = d[i + 1] - shift;
          r = (d[i] - g) * s + 2.0 * c * b;
          shift = s * r;
          d[i + 1] = g + shift;
          g = c * r - b;
          final double[] upper = q[i];
          final double[] lower = q[i + 1];
          for (int k = 0; k < n; k++) {
            f = lower[k];
            lower[k] = s * upper[k] + c * f;
            upper[k] = c * upper[k] - s * f;
          }
        }
        if (r == 0.0 && i >= l) {
          continue;
        }
        d[l] -= shift;
        e[l] = g;
        e[m] = 0.0;
      }
    }
    return true;
  }

  /**
   * The vector <code>x</code> of least norm with the least error of <code>matrix.x == b</code>.
   * Eigenvalues which are rounding errors count as zero.
   */
  public double[] solve(double[] b) {
    final int n = values.length;
    double largest = 0.0;
    for (double value : values) {
      largest = Math.max(largest, Math.abs(value));
    }
    final double[] x = new double[n];
    for (int i = 0; i < n; i++) {
      if (Math.abs(values[i]) > n * EPSILON * largest) {
        double sum = 0.0;
        for (int j = 0; j < n; j++) {
          sum += vectors[i][j] * b[j];
        }
        sum /= values[i];
        for (int j = 0; j < n; j++) {
          x[j] += sum * vectors[i][j];
        }
      }
    }
    return x;
  }
}
