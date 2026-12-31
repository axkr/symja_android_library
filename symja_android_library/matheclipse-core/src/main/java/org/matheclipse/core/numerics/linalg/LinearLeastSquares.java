package org.matheclipse.core.numerics.linalg;

import org.matheclipse.core.eval.EvalEngine;

/**
 * The linear least squares problem by Householder's reflections with column pivoting, whose loops
 * check the time limit of the engine.
 */
public final class LinearLeastSquares {

  /**
   * The factors <code>x(j)</code> for which <code>Sum(x(j)*columns(j)) - b</code> has the least
   * norm.
   *
   * @param columns the columns, which aren't longer than their number; they are overwritten
   * @param b is overwritten
   * @param tolerance the columns are dependent if the part of one which is orthogonal to the others
   *        is smaller than this part of the largest one
   * @return <code>null</code> if the columns are dependent
   */
  public static double[] solve(double[][] columns, double[] b, double tolerance,
      EvalEngine engine) {
    final int d = columns.length;
    final int n = b.length;
    final int[] position = new int[d];
    final double[] diagonal = new double[d];
    for (int j = 0; j < d; j++) {
      position[j] = j;
    }
    for (int k = 0; k < d; k++) {
      engine.checkTimeLimit();
      int pivot = k;
      double largest = -1.0;
      for (int j = k; j < d; j++) {
        double sum = 0.0;
        for (int i = k; i < n; i++) {
          sum += columns[j][i] * columns[j][i];
        }
        if (sum > largest) {
          largest = sum;
          pivot = j;
        }
      }
      final double[] v = columns[pivot];
      columns[pivot] = columns[k];
      columns[k] = v;
      final int index = position[pivot];
      position[pivot] = position[k];
      position[k] = index;
      final double norm = Math.sqrt(largest);
      if (!(norm > tolerance * Math.abs(k == 0 ? norm : diagonal[0])) || norm == 0.0) {
        return null;
      }
      diagonal[k] = v[k] > 0.0 ? -norm : norm;
      v[k] -= diagonal[k];
      // the reflection 1 - factor*v.Transpose(v)
      final double factor = -1.0 / (diagonal[k] * v[k]);
      for (int j = k + 1; j < d; j++) {
        reflect(columns[j], v, factor, k);
      }
      reflect(b, v, factor, k);
    }
    final double[] x = new double[d];
    for (int k = d - 1; k >= 0; k--) {
      double sum = b[k];
      for (int j = k + 1; j < d; j++) {
        sum -= columns[j][k] * x[position[j]];
      }
      x[position[k]] = sum / diagonal[k];
    }
    return x;
  }

  private static void reflect(double[] column, double[] v, double factor, int start) {
    double sum = 0.0;
    for (int i = start; i < v.length; i++) {
      sum += column[i] * v[i];
    }
    sum *= factor;
    for (int i = start; i < v.length; i++) {
      column[i] -= sum * v[i];
    }
  }

  private LinearLeastSquares() {}
}
