package org.matheclipse.core.eval.util;

import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.ArrayRealVector;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.RealVector;
import org.hipparchus.linear.SingularValueDecomposition;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Newton's method for equations which don't determine all of their variables, like the ones of two
 * brakes which hold the same shaft: only the sum of their torques follows from the equations. Each
 * step is the shortest one which solves the linear equations, so that the variables stay near the
 * values they have before.
 */
public final class MinimumNormNewton {

  /** Singular values below this part of the greatest one count as zero. */
  private static final double RANK_TOLERANCE = 1.0e-9;

  /** The difference of the sides of an equation which holds, relative to their size. */
  private static final double RESIDUAL_TOLERANCE = 1.0e-7;

  private static final double STEP_TOLERANCE = 1.0e-10;

  private static final int MAX_STEPS = 50;

  private MinimumNormNewton() {}

  /**
   * The shortest solution <code>x</code> of <code>a.x == b</code>.
   *
   * @return <code>null</code> if the equations contradict each other
   */
  public static double[] linearSolve(double[][] a, double[] b) {
    double scale = 0.0;
    double size = 0.0;
    for (int i = 0; i < a.length; i++) {
      size = Math.max(size, Math.abs(b[i]));
      for (double value : a[i]) {
        scale = Math.max(scale, Math.abs(value));
      }
    }
    if (!Double.isFinite(scale) || !Double.isFinite(size)) {
      return null;
    }
    if (scale == 0.0) {
      return size <= RESIDUAL_TOLERANCE ? new double[a[0].length] : null;
    }
    // copied, as the decomposition works in place
    RealMatrix matrix = new Array2DRowRealMatrix(a, true);
    SingularValueDecomposition svd = new SingularValueDecomposition(matrix);
    double[] values = svd.getSingularValues();
    RealVector projected = svd.getUT().operate(new ArrayRealVector(b, true));
    double[] scaled = new double[values.length];
    for (int i = 0; i < values.length; i++) {
      scaled[i] = values[i] > RANK_TOLERANCE * values[0] ? projected.getEntry(i) / values[i] : 0.0;
    }
    double[] x = svd.getV().operate(scaled);
    double[] found = matrix.operate(x);
    for (int i = 0; i < b.length; i++) {
      if (!(Math.abs(found[i] - b[i]) <= RESIDUAL_TOLERANCE * Math.max(1.0, size))) {
        return null;
      }
    }
    return x;
  }

  /**
   * Solve <code>equations == 0</code> near the given values.
   *
   * @param equations expressions of the variables
   * @param variables the symbols
   * @param start the values to start from
   * @return <code>null</code> if no solution was found
   */
  public static double[] solve(IExpr[] equations, IExpr[] variables, double[] start,
      EvalEngine engine) {
    final int m = equations.length;
    final int n = variables.length;
    MachineExpression[] machine = new MachineExpression[m];
    for (int j = 0; j < m; j++) {
      machine[j] = MachineExpression.compile(equations[j], variables, engine);
    }
    double[] x = start.clone();
    for (int step = 0; step < MAX_STEPS; step++) {
      engine.checkTimeLimit();
      double[] residual = values(equations, machine, variables, x, engine);
      double[][] jacobian = new double[m][n];
      for (int i = 0; i < n; i++) {
        double h = 1.0e-6 * Math.max(1.0, Math.abs(x[i]));
        double[] next = x.clone();
        next[i] = x[i] + h;
        double[] above = values(equations, machine, variables, next, engine);
        next[i] = x[i] - h;
        double[] below = values(equations, machine, variables, next, engine);
        for (int j = 0; j < m; j++) {
          jacobian[j][i] = (above[j] - below[j]) / (2.0 * h);
        }
      }
      // equations between large and between small numbers count the same
      double[] rowScale = new double[m];
      for (int j = 0; j < m; j++) {
        for (double value : jacobian[j]) {
          rowScale[j] = Math.max(rowScale[j], Math.abs(value));
        }
        if (rowScale[j] > 1.0) {
          for (int i = 0; i < n; i++) {
            jacobian[j][i] /= rowScale[j];
          }
          residual[j] /= rowScale[j];
        }
      }
      double[] delta = linearSolve(jacobian, residual);
      if (delta == null) {
        return null;
      }
      double largestStep = 0.0;
      double largestValue = 1.0;
      for (int i = 0; i < n; i++) {
        x[i] -= delta[i];
        largestStep = Math.max(largestStep, Math.abs(delta[i]));
        largestValue = Math.max(largestValue, Math.abs(x[i]));
      }
      if (largestStep <= STEP_TOLERANCE * largestValue) {
        double[] left = values(equations, machine, variables, x, engine);
        for (int j = 0; j < m; j++) {
          if (!(Math.abs(left[j]) <= RESIDUAL_TOLERANCE * largestValue
              * Math.max(1.0, rowScale[j]))) {
            return null;
          }
        }
        return x;
      }
    }
    return null;
  }

  private static double[] values(IExpr[] equations, MachineExpression[] machine,
      IExpr[] variables, double[] x, EvalEngine engine) {
    double[] result = new double[equations.length];
    IASTAppendable rules = null;
    for (int j = 0; j < result.length; j++) {
      result[j] = machine[j] != null ? machine[j].value(x) : Double.NaN;
      if (!Double.isFinite(result[j])) {
        if (rules == null) {
          rules = F.ListAlloc(x.length);
          for (int i = 0; i < x.length; i++) {
            rules.append(F.Rule(variables[i], F.num(x[i])));
          }
        }
        result[j] = engine.evalN(F.subst(equations[j], rules)).evalfNaN();
      }
    }
    return result;
  }
}
