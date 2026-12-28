package org.matheclipse.core.numerics.optim;

import java.util.ArrayList;
import java.util.List;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.CholeskyDecomposition;
import org.hipparchus.optim.OptimizationData;
import org.hipparchus.optim.nonlinear.scalar.ObjectiveFunction;
import org.hipparchus.optim.nonlinear.vector.constrained.LagrangeSolution;
import org.hipparchus.optim.nonlinear.vector.constrained.LinearEqualityConstraint;
import org.hipparchus.optim.nonlinear.vector.constrained.LinearInequalityConstraint;
import org.hipparchus.optim.nonlinear.vector.constrained.QPDualActiveSolver;
import org.hipparchus.optim.nonlinear.vector.constrained.QuadraticFunction;

/**
 * The minimum of the strictly convex quadratic function <code>1/2*x.q.x + c.x</code> under linear
 * equations and inequalities, from the dual active set method. The minimum is unique, so there is
 * no start point.
 * <p>
 * An equation <code>a.x == b</code> and an inequality <code>a.x &gt;= b</code> are given as the row
 * <code>{a_1, ..., a_n, b}</code>.
 */
public final class ConvexQuadraticProgram {

  /** The minimum with the multipliers which prove it. */
  public static final class Solution {
    /** the point of the minimum */
    public final double[] point;
    /**
     * the multipliers of the inequalities: the gradient at the minimum is the sum of the
     * multipliers times the coefficients <code>a</code>, up to a combination of the equations. An
     * inequality with a positive multiplier is active.
     */
    public final double[] multipliers;

    Solution(double[] point, double[] multipliers) {
      this.point = point;
      this.multipliers = multipliers;
    }
  }

  /** The relative tolerance of the conditions a solution has to satisfy. */
  private static final double TOLERANCE = 1e-9;

  /** A smaller pivot relative to the largest diagonal element is no positive definite matrix. */
  private static final double DEFINITE = 1e-10;

  private ConvexQuadraticProgram() {}

  /**
   * @param q the symmetric matrix of the quadratic part
   * @param c the linear part
   * @param equations the rows of the equations
   * @param inequalities the rows of the inequalities
   * @return <code>null</code> if the matrix isn't positive definite, the constraints have no common
   *         point, or the point found doesn't satisfy the conditions of the minimum
   */
  public static Solution solve(double[][] q, double[] c, List<double[]> equations,
      List<double[]> inequalities) {
    final int n = c.length;
    if (!isPositiveDefinite(q)) {
      return null;
    }
    List<double[]> independent = independentRows(equations, n);
    // the inequalities scaled to coefficients of length 1
    List<double[]> scaled = new ArrayList<double[]>(inequalities.size());
    int[] index = new int[inequalities.size()];
    for (int i = 0; i < inequalities.size(); i++) {
      double[] row = inequalities.get(i);
      double length = length(row, n);
      if (length == 0.0) {
        if (row[n] > 0.0) {
          return null;
        }
        continue;
      }
      index[scaled.size()] = i;
      scaled.add(scale(row, 1.0 / length));
    }
    double[] x;
    double[] lambda;
    try {
      List<OptimizationData> data = new ArrayList<OptimizationData>();
      data.add(new ObjectiveFunction(new QuadraticFunction(q, c, 0.0)));
      if (!independent.isEmpty()) {
        data.add(new LinearEqualityConstraint(coefficients(independent, n), bounds(independent, n)));
      }
      if (!scaled.isEmpty()) {
        data.add(new LinearInequalityConstraint(coefficients(scaled, n), bounds(scaled, n)));
      }
      LagrangeSolution solution =
          new QPDualActiveSolver().optimize(data.toArray(new OptimizationData[data.size()]));
      if (solution == null || solution.getX().getDimension() != n) {
        return null;
      }
      x = solution.getX().toArray();
      lambda = solution.getLambda().toArray();
    } catch (MathRuntimeException | ArithmeticException e) {
      return null;
    }
    if (!isMinimum(q, c, equations, independent, scaled, x, lambda)) {
      return null;
    }
    double[] multipliers = new double[inequalities.size()];
    for (int i = 0; i < scaled.size(); i++) {
      multipliers[index[i]] =
          lambda[independent.size() + i] / length(inequalities.get(index[i]), n);
    }
    return new Solution(x, multipliers);
  }

  /**
   * The conditions of the minimum: the point satisfies the constraints, the multipliers of the
   * inequalities aren't negative and vanish where the inequality isn't active, and the gradient is
   * the combination of the constraints with the multipliers.
   */
  private static boolean isMinimum(double[][] q, double[] c, List<double[]> equations,
      List<double[]> independent, List<double[]> scaled, double[] x, double[] lambda) {
    final int n = c.length;
    double[] residual = new double[n];
    double size = 1.0;
    for (int i = 0; i < n; i++) {
      residual[i] = c[i];
      double terms = Math.abs(c[i]);
      for (int j = 0; j < n; j++) {
        residual[i] += q[i][j] * x[j];
        terms += Math.abs(q[i][j] * x[j]);
      }
      size = Math.max(size, terms);
    }
    if (!(size < Double.POSITIVE_INFINITY)) {
      return false;
    }
    for (double[] row : equations) {
      if (!(Math.abs(slack(row, x)) <= TOLERANCE * slackSize(row, x))) {
        return false;
      }
    }
    for (int k = 0; k < independent.size() + scaled.size(); k++) {
      final boolean inequality = k >= independent.size();
      double[] row = inequality ? scaled.get(k - independent.size()) : independent.get(k);
      if (inequality) {
        double slack = slack(row, x);
        double tolerance = TOLERANCE * slackSize(row, x);
        if (!(slack >= -tolerance) || !(lambda[k] >= -TOLERANCE * size)
            || (slack > tolerance && lambda[k] > TOLERANCE * size)) {
          return false;
        }
      }
      for (int i = 0; i < n; i++) {
        residual[i] -= lambda[k] * row[i];
      }
    }
    for (double r : residual) {
      if (!(Math.abs(r) <= TOLERANCE * size)) {
        return false;
      }
    }
    return true;
  }

  private static boolean isPositiveDefinite(double[][] q) {
    double max = 0.0;
    for (int i = 0; i < q.length; i++) {
      max = Math.max(max, q[i][i]);
    }
    if (!(max > 0.0) || max == Double.POSITIVE_INFINITY) {
      return false;
    }
    try {
      new CholeskyDecomposition(new Array2DRowRealMatrix(q, false), TOLERANCE, DEFINITE * max);
      return true;
    } catch (MathRuntimeException e) {
      return false;
    }
  }

  /**
   * The equations without those which are a combination of the others. A contradiction between the
   * equations is found by the test of the solution, which takes all of them.
   */
  private static List<double[]> independentRows(List<double[]> rows, int n) {
    List<double[]> result = new ArrayList<double[]>(rows.size());
    List<double[]> basis = new ArrayList<double[]>(rows.size());
    for (double[] row : rows) {
      double length = length(row, n);
      if (length == 0.0) {
        continue;
      }
      double[] unit = scale(row, 1.0 / length);
      double[] rest = unit.clone();
      // the second pass removes the rounding errors of the first one
      for (int pass = 0; pass < 2; pass++) {
        for (double[] b : basis) {
          double dot = 0.0;
          for (int i = 0; i < n; i++) {
            dot += b[i] * rest[i];
          }
          for (int i = 0; i < n; i++) {
            rest[i] -= dot * b[i];
          }
        }
      }
      double left = length(rest, n);
      if (left > 1e-10) {
        basis.add(scale(rest, 1.0 / left));
        result.add(unit);
      }
    }
    return result;
  }

  private static double slack(double[] row, double[] x) {
    double sum = -row[x.length];
    for (int i = 0; i < x.length; i++) {
      sum += row[i] * x[i];
    }
    return sum;
  }

  /** The size of the terms of {@link #slack}, which its rounding error is relative to. */
  private static double slackSize(double[] row, double[] x) {
    double sum = Math.max(length(row, x.length), Math.abs(row[x.length]));
    for (int i = 0; i < x.length; i++) {
      sum += Math.abs(row[i] * x[i]);
    }
    return sum;
  }

  private static double length(double[] row, int n) {
    double sum = 0.0;
    for (int i = 0; i < n; i++) {
      sum = Math.hypot(sum, row[i]);
    }
    return sum;
  }

  private static double[] scale(double[] row, double factor) {
    double[] result = new double[row.length];
    for (int i = 0; i < row.length; i++) {
      result[i] = factor * row[i];
    }
    return result;
  }

  private static double[][] coefficients(List<double[]> rows, int n) {
    double[][] result = new double[rows.size()][];
    for (int i = 0; i < result.length; i++) {
      result[i] = java.util.Arrays.copyOf(rows.get(i), n);
    }
    return result;
  }

  private static double[] bounds(List<double[]> rows, int n) {
    double[] result = new double[rows.size()];
    for (int i = 0; i < result.length; i++) {
      result[i] = rows.get(i)[n];
    }
    return result;
  }
}
