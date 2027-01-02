package org.matheclipse.core.eval.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.ArrayRealVector;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.RealVector;
import org.hipparchus.linear.SingularValueDecomposition;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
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

  /** The positions of the variables which each of the equations contains, in ascending order. */
  public static int[][] variablesOf(IExpr[] equations, IExpr[] variables) {
    Map<IExpr, Integer> positions = new HashMap<>();
    for (int i = 0; i < variables.length; i++) {
      positions.put(variables[i], i);
    }
    int[][] result = new int[equations.length][];
    for (int j = 0; j < result.length; j++) {
      BitSet used = new BitSet();
      equations[j].isFree(x -> {
        Integer position = positions.get(x);
        if (position != null) {
          used.set(position);
        }
        return false;
      }, true);
      result[j] = used.stream().toArray();
    }
    return result;
  }

  /** The positions of the equations with each of the variables. */
  private static int[][] equationsWith(IExpr[] equations, IExpr[] variables) {
    BitSet[] uses = new BitSet[variables.length];
    Arrays.setAll(uses, i -> new BitSet());
    int[][] contained = variablesOf(equations, variables);
    for (int j = 0; j < contained.length; j++) {
      for (int i : contained[j]) {
        uses[i].set(j);
      }
    }
    return Arrays.stream(uses).map(used -> used.stream().toArray()).toArray(int[][]::new);
  }

  private static MachineExpression[] compiled(IExpr[] equations, IExpr[] variables,
      EvalEngine engine) {
    return Arrays.stream(equations)
        .map(equation -> MachineExpression.compile(equation, variables, engine))
        .toArray(MachineExpression[]::new);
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
    MachineExpression[] machine = compiled(equations, variables, engine);
    int[][] uses = equationsWith(equations, variables);
    int[] all = IntStream.range(0, m).toArray();
    double[] x = start.clone();
    for (int step = 0; step < MAX_STEPS; step++) {
      double[] residual = values(all, equations, machine, variables, x, engine);
      double[][] jacobian = new double[m][n];
      for (int i = 0; i < n; i++) {
        engine.checkTimeLimit();
        double h = 1.0e-6 * Math.max(1.0, Math.abs(x[i]));
        double[] next = x.clone();
        next[i] = x[i] + h;
        double[] above = values(uses[i], equations, machine, variables, next, engine);
        next[i] = x[i] - h;
        double[] below = values(uses[i], equations, machine, variables, next, engine);
        for (int k = 0; k < uses[i].length; k++) {
          jacobian[uses[i][k]][i] = (above[k] - below[k]) / (2.0 * h);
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
        double[] scale = new double[n];
        Arrays.fill(scale, 1.0);
        return holds(uses, equations, machine, variables, x, scale, STEP_TOLERANCE * largestValue,
            engine) ? x : null;
      }
    }
    return null;
  }

  /**
   * Whether the equations hold up to rounding errors. The slopes are measured with a part of each
   * value: for a time constant of some microseconds, a greater step would show a slope which is
   * steep enough to hide a wrong solution.
   *
   * @param stepError the error of the values, relative to their <code>scale</code>
   */
  private static boolean holds(int[][] uses, IExpr[] equations, MachineExpression[] machine,
      IExpr[] variables, double[] x, double[] scale, double stepError, EvalEngine engine) {
    int[] all = IntStream.range(0, equations.length).toArray();
    double[] left = valuesOrNull(all, equations, machine, variables, x, engine);
    if (left == null) {
      return false;
    }
    double[] allowed = new double[left.length];
    Arrays.fill(allowed, RESIDUAL_TOLERANCE);
    boolean isSmall = true;
    for (int j = 0; j < left.length; j++) {
      isSmall &= Math.abs(left[j]) <= allowed[j];
    }
    for (int i = 0; i < x.length && !isSmall; i++) {
      engine.checkTimeLimit();
      double h = 1.0e-6 * (x[i] == 0.0 ? scale[i] : Math.abs(x[i]));
      double[] slopes = slopes(i, h, uses, equations, machine, variables, x, left, engine);
      for (int k = 0; k < uses[i].length; k++) {
        double slope = Math.abs(slopes[k]);
        int j = uses[i][k];
        allowed[j] = Math.max(allowed[j], RESIDUAL_TOLERANCE * slope * Math.abs(x[i])
            + stepError * slope * scale[i]);
      }
    }
    for (int j = 0; j < left.length; j++) {
      if (!(Math.abs(left[j]) <= allowed[j])) {
        return false;
      }
    }
    return true;
  }

  private static final int MAX_DAMPED_STEPS = 60;

  /** The damping at the start, relative to the square of the greatest singular value. */
  private static final double DAMPING = 1.0e-6;
  private static final double MAX_DAMPING = 1.0e6;
  private static final double MIN_DAMPING = 1.0e-16;

  /**
   * Solve <code>equations == 0</code> for variables of very different sizes. A step after which an
   * equation has no value is replaced by a shorter one.
   *
   * @param equations expressions of the variables
   * @param variables the symbols
   * @param start the values to start from
   * @param scale the sizes of the variables, greater than zero
   * @param isNearer whether each step has to bring the equations nearer to zero
   *        (Levenberg-Marquardt), which is slower, but also works far away from the solution
   * @return <code>null</code> if no solution was found
   */
  public static double[] solveDamped(IExpr[] equations, IExpr[] variables, double[] start,
      double[] scale, boolean isNearer, EvalEngine engine) {
    MachineExpression[] machine = compiled(equations, variables, engine);
    int[] all = IntStream.range(0, equations.length).toArray();
    double[] residual = valuesOrNull(all, equations, machine, variables, start, engine);
    if (residual == null) {
      return null;
    }
    int[][] uses = equationsWith(equations, variables);
    double[] x = all.length == start.length && all.length > MAX_DENSE
        ? solveSparse(uses, equations, machine, variables, start, residual, scale, isNearer, engine)
        : solveDense(uses, equations, machine, variables, start, residual, scale, isNearer, engine);
    return x != null
        && holds(uses, equations, machine, variables, x, scale, STEP_TOLERANCE, engine) ? x : null;
  }

  /** Newton's method with the singular values of the slopes in each step. */
  private static double[] solveDense(int[][] uses, IExpr[] equations, MachineExpression[] machine,
      IExpr[] variables, double[] start, double[] startResidual, double[] scale, boolean isNearer,
      EvalEngine engine) {
    int[] all = IntStream.range(0, equations.length).toArray();
    final int n = start.length;
    double[] x = start.clone();
    double[] residual = startResidual;
    double damping = isNearer ? DAMPING : MIN_DAMPING;
    for (int step = 0; step < (isNearer ? MAX_DAMPED_STEPS : MAX_STEPS); step++) {
      Linear linear = Linear.of(
          jacobian(uses, equations, machine, variables, x, residual, scale, engine), residual);
      if (linear == null || linear.error <= STEP_TOLERANCE) {
        return linear == null ? null : x;
      }
      SingularValueDecomposition svd =
          new SingularValueDecomposition(new Array2DRowRealMatrix(linear.jacobian, false));
      double[] values = svd.getSingularValues();
      double[] projected = svd.getUT().operate(linear.residual);
      double[] next = null;
      double stepSize = 0.0;
      for (; damping <= MAX_DAMPING; damping *= 10.0) {
        engine.checkTimeLimit();
        double limit = damping * values[0] * values[0];
        double[] scaled = new double[values.length];
        for (int i = 0; i < values.length; i++) {
          scaled[i] = values[i] * projected[i] / (values[i] * values[i] + limit);
        }
        double[] delta = svd.getV().operate(scaled);
        double[] candidate = x.clone();
        stepSize = 0.0;
        for (int i = 0; i < n; i++) {
          candidate[i] -= delta[i] * scale[i];
          stepSize = Math.max(stepSize, Math.abs(delta[i]));
        }
        double[] left = valuesOrNull(all, equations, machine, variables, candidate, engine);
        if (left != null && (!isNearer || norm(weighted(left, linear.rowScale)) < linear.error)) {
          next = candidate;
          residual = left;
          break;
        }
      }
      if (next == null) {
        // rounding errors
        return linear.error <= RESIDUAL_TOLERANCE ? x : null;
      }
      x = next;
      damping = Math.max(damping / 100.0, MIN_DAMPING);
      if (stepSize <= STEP_TOLERANCE) {
        // rounding errors, or a point where the equations are nearest to zero
        return linear.error <= RESIDUAL_TOLERANCE ? x : null;
      }
    }
    return null;
  }

  /** Divide each row by its largest value; <code>null</code> if a value isn't finite. */
  private static double[] scaleRows(double[][] matrix) {
    double[] scale = new double[matrix.length];
    for (int j = 0; j < scale.length; j++) {
      for (double value : matrix[j]) {
        scale[j] = Math.max(scale[j], Math.abs(value));
      }
      if (!Double.isFinite(scale[j])) {
        return null;
      }
      scale[j] = scale[j] == 0.0 ? 1.0 : scale[j];
      for (int i = 0; i < matrix[j].length; i++) {
        matrix[j][i] /= scale[j];
      }
    }
    return scale;
  }

  private static double[] weighted(double[] residual, double[] rowScale) {
    double[] weighted = new double[residual.length];
    Arrays.setAll(weighted, j -> residual[j] / rowScale[j]);
    return weighted;
  }

  /**
   * The linear equations of a step.
   *
   * @param jacobian the slopes, where the largest one of each row is 1
   * @param rowScale what the rows were divided by
   * @param residual the residuals, divided in the same way
   * @param error the norm of these residuals
   */
  private record Linear(double[][] jacobian, double[] rowScale, double[] residual, double error) {

    /** Scale the slopes; <code>null</code> if one of them isn't finite. */
    static Linear of(double[][] jacobian, double[] residual) {
      double[] rowScale = scaleRows(jacobian);
      if (rowScale == null) {
        return null;
      }
      double[] weighted = weighted(residual, rowScale);
      return new Linear(jacobian, rowScale, weighted, norm(weighted));
    }
  }

  /** The most equations whose singular values are computed in each damped step. */
  private static final int MAX_DENSE = 120;
  /** The smallest part of a step of a large system. */
  private static final double SMALLEST_PART = 1.0e-6;

  /** Newton's method for as many equations as variables, most of which are in few equations. */
  private static double[] solveSparse(int[][] uses, IExpr[] equations, MachineExpression[] machine,
      IExpr[] variables, double[] start, double[] startResidual, double[] scale, boolean isNearer,
      EvalEngine engine) {
    int[] all = IntStream.range(0, equations.length).toArray();
    double[] x = start.clone();
    double[] residual = startResidual;
    for (int step = 0; step < MAX_DAMPED_STEPS; step++) {
      Linear linear = Linear.of(
          jacobian(uses, equations, machine, variables, x, residual, scale, engine), residual);
      if (linear == null || linear.error <= STEP_TOLERANCE) {
        return linear == null ? null : x;
      }
      UnaryOperator<double[]> values =
          candidate -> valuesOrNull(all, equations, machine, variables, candidate, engine);
      double[] delta = eliminated(linear.jacobian, linear.residual, 0.0, engine);
      Next next = Next.of(x, delta, scale, linear, isNearer, values);
      if (next == null && linear.error > RESIDUAL_TOLERANCE || size(delta) > LARGE_STEP) {
        // if an equation follows from the others, the errors of the slopes may hide it
        Next other = Next.of(x, eliminated(linear.jacobian, linear.residual, SLOPE_ERROR, engine),
            scale, linear, isNearer, values);
        if (next == null || other != null && other.error <= 2.0 * next.error) {
          next = other;
        }
      }
      if (next == null || next.stepSize <= STEP_TOLERANCE) {
        // rounding errors, or a point where the equations are nearest to zero
        return linear.error <= RESIDUAL_TOLERANCE ? next == null ? x : next.x : null;
      }
      x = next.x;
      residual = next.residual;
    }
    return null;
  }

  /** A step relative to the sizes of the variables which may come from errors of the slopes. */
  private static final double LARGE_STEP = 1.0e4;

  private static double size(double[] delta) {
    return Arrays.stream(delta).map(Math::abs).max().orElse(0.0);
  }

  /** The values after a step of a large system, the residuals there and their weighted norm. */
  private record Next(double[] x, double[] residual, double stepSize, double error) {

    /** Go as far as the equations have values; <code>null</code> if there is no such way. */
    static Next of(double[] x, double[] delta, double[] scale, Linear linear, boolean isNearer,
        UnaryOperator<double[]> values) {
      for (double part = 1.0; part >= SMALLEST_PART; part /= 2) {
        double[] candidate = x.clone();
        for (int i = 0; i < delta.length; i++) {
          candidate[i] -= part * delta[i] * scale[i];
        }
        double[] left = values.apply(candidate);
        double error = left == null ? Double.NaN : norm(weighted(left, linear.rowScale));
        if (left != null && (!isNearer || error < (1.0 - part / 4) * linear.error)) {
          return new Next(candidate, left, part * size(delta), error);
        }
      }
      return null;
    }
  }

  /** The relative error of a slope, which is calculated from two values. */
  private static final double SLOPE_ERROR = 1.0e-6;

  /** The part of the largest number in a column which its pivot may be. */
  private static final double PIVOT_PART = 0.1;

  /**
   * The solution of <code>a.x == b</code> for a square matrix which consists mostly of zeros, with
   * the columns and rows of few numbers first. If the matrix is singular, this is the shortest one
   * for as many rows as there are independent ones; the other rows may contradict them.
   *
   * @param rounding the relative size of a difference of two numbers which counts as zero
   */
  static double[] eliminated(double[][] a, double[] b, double rounding, EvalEngine engine) {
    int n = b.length;
    double[] right = b.clone();
    List<Map<Integer, Double>> rows = new ArrayList<>();
    List<Set<Integer>> columns = new ArrayList<>();
    for (int i = 0; i < n; i++) {
      columns.add(new HashSet<>());
    }
    for (int j = 0; j < n; j++) {
      Map<Integer, Double> row = new HashMap<>();
      for (int i = 0; i < n; i++) {
        if (a[j][i] != 0.0) {
          row.put(i, a[j][i]);
          columns.get(i).add(j);
        }
      }
      rows.add(row);
    }
    BitSet open = new BitSet();
    open.set(0, n);
    int[] pivotRow = new int[n];
    int[] pivotColumn = new int[n];
    int rank = 0;
    List<Integer> free = new ArrayList<>();
    while (!open.isEmpty()) {
      engine.checkTimeLimit();
      int column = open.stream().boxed().min(Comparator.comparingInt(i -> columns.get(i).size()))
          .get();
      double largest = columns.get(column).stream()
          .mapToDouble(j -> Math.abs(rows.get(j).get(column))).max().orElse(0.0);
      if (!(largest > RANK_TOLERANCE)) {
        // the other rows don't determine this value
        open.clear(column);
        free.add(column);
        columns.get(column).forEach(j -> rows.get(j).remove(column));
        columns.get(column).clear();
        continue;
      }
      int row = columns.get(column).stream()
          .filter(j -> Math.abs(rows.get(j).get(column)) >= PIVOT_PART * largest)
          .min(Comparator.<Integer>comparingInt(j -> rows.get(j).size())
              .thenComparing(Comparator.naturalOrder()))
          .get();
      pivotRow[rank] = row;
      pivotColumn[rank++] = column;
      open.clear(column);
      Map<Integer, Double> pivot = rows.get(row);
      pivot.keySet().forEach(i -> columns.get(i).remove(row));
      double value = pivot.get(column);
      for (int j : columns.get(column)) {
        Map<Integer, Double> other = rows.get(j);
        double factor = other.remove(column) / value;
        right[j] -= factor * right[row];
        pivot.forEach((i, entry) -> {
          if (i != column) {
            other.merge(i, -factor * entry, (x, y) -> Math.abs(x + y) <= rounding * Math.abs(x)
                ? 0.0
                : x + y);
            columns.get(i).add(j);
          }
        });
      }
      columns.get(column).clear();
    }
    int[] order = Arrays.copyOf(pivotRow, rank);
    double[] x = substituted(rows, order, pivotColumn, right, new double[n]);
    if (free.isEmpty()) {
      return x;
    }
    // the changes of the solution with each of the free values
    double[][] changes = new double[free.size()][];
    for (int i = 0; i < changes.length; i++) {
      engine.checkTimeLimit();
      double[] unit = new double[n];
      unit[free.get(i)] = 1.0;
      changes[i] = substituted(rows, order, pivotColumn, new double[n], unit);
    }
    double[][] products = new double[changes.length][changes.length];
    double[] way = new double[changes.length];
    for (int i = 0; i < changes.length; i++) {
      way[i] = -product(changes[i], x);
      for (int k = 0; k < changes.length; k++) {
        products[i][k] = product(changes[i], changes[k]);
      }
    }
    double[] shortest = linearSolve(products, way);
    for (int i = 0; shortest != null && i < changes.length; i++) {
      for (int k = 0; k < n; k++) {
        x[k] += shortest[i] * changes[i][k];
      }
    }
    return x;
  }

  private static double product(double[] a, double[] b) {
    double sum = 0.0;
    for (int i = 0; i < a.length; i++) {
      sum += a[i] * b[i];
    }
    return sum;
  }

  /**
   * The values of the columns with a pivot.
   *
   * @param rows the rows after the elimination
   * @param pivotRow the rows with a pivot in their order
   * @param x the values of the other columns, which gets the result
   */
  private static double[] substituted(List<Map<Integer, Double>> rows, int[] pivotRow,
      int[] pivotColumn, double[] right, double[] x) {
    for (int k = pivotRow.length - 1; k >= 0; k--) {
      double sum = right[pivotRow[k]];
      double value = Double.NaN;
      for (Map.Entry<Integer, Double> entry : rows.get(pivotRow[k]).entrySet()) {
        if (entry.getKey() == pivotColumn[k]) {
          value = entry.getValue();
        } else {
          sum -= entry.getValue() * x[entry.getKey()];
        }
      }
      x[pivotColumn[k]] = sum / value;
    }
    return x;
  }

  private static double norm(double[] values) {
    double sum = 0.0;
    for (double value : values) {
      sum += value * value;
    }
    return Math.sqrt(sum);
  }

  /** The slopes with respect to the variables divided by their sizes. */
  private static double[][] jacobian(int[][] uses, IExpr[] equations, MachineExpression[] machine,
      IExpr[] variables, double[] x, double[] residual, double[] scale, EvalEngine engine) {
    double[][] jacobian = new double[residual.length][x.length];
    for (int i = 0; i < x.length; i++) {
      engine.checkTimeLimit();
      double h = 1.0e-6 * Math.max(scale[i], Math.abs(x[i]));
      double[] slopes = slopes(i, h, uses, equations, machine, variables, x, residual, engine);
      for (int k = 0; k < uses[i].length; k++) {
        jacobian[uses[i][k]][i] = slopes[k] * scale[i];
      }
    }
    return jacobian;
  }

  /**
   * The slopes of the equations with a variable, measured with a step <code>h</code> to both sides,
   * or to one of them if the equations have no value on the other one.
   *
   * @param residual the values of all equations at <code>x</code>
   */
  private static double[] slopes(int variable, double h, int[][] uses, IExpr[] equations,
      MachineExpression[] machine, IExpr[] variables, double[] x, double[] residual,
      EvalEngine engine) {
    double[] above = valuesNear(variable, h, uses, equations, machine, variables, x, engine);
    double[] below = valuesNear(variable, -h, uses, equations, machine, variables, x, engine);
    double width = above == null || below == null ? h : 2.0 * h;
    double[] slopes = new double[uses[variable].length];
    for (int k = 0; k < slopes.length; k++) {
      int j = uses[variable][k];
      slopes[k] = ((above == null ? residual[j] : above[k])
          - (below == null ? residual[j] : below[k])) / width;
    }
    return slopes;
  }

  /** The values of the equations with a variable after a step <code>h</code> of it, or null. */
  private static double[] valuesNear(int variable, double h, int[][] uses, IExpr[] equations,
      MachineExpression[] machine, IExpr[] variables, double[] x, EvalEngine engine) {
    double[] next = x.clone();
    next[variable] += h;
    return valuesOrNull(uses[variable], equations, machine, variables, next, engine);
  }

  /** The values of some of the equations, <code>null</code> if one of them has none. */
  private static double[] valuesOrNull(int[] numbers, IExpr[] equations,
      MachineExpression[] machine, IExpr[] variables, double[] x, EvalEngine engine) {
    try {
      double[] result = values(numbers, equations, machine, variables, x, engine);
      return Arrays.stream(result).allMatch(Double::isFinite) ? result : null;
    } catch (ArgumentTypeException noValue) {
      return null;
    }
  }

  /** The values of the equations with these numbers. */
  private static double[] values(int[] numbers, IExpr[] equations, MachineExpression[] machine,
      IExpr[] variables, double[] x, EvalEngine engine) {
    double[] result = new double[numbers.length];
    Map<IExpr, IExpr> rules = null;
    for (int k = 0; k < result.length; k++) {
      int j = numbers[k];
      result[k] = machine[j] != null ? machine[j].value(x) : Double.NaN;
      if (!Double.isFinite(result[k])) {
        if (rules == null) {
          rules = new HashMap<>();
          for (int i = 0; i < x.length; i++) {
            rules.put(variables[i], F.num(x[i]));
          }
        }
        result[k] = engine.evalN(F.subst(equations[j], rules)).evalfNaN();
      }
    }
    return result;
  }
}
