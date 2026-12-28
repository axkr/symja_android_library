package org.matheclipse.core.reflection.system;

import java.util.Arrays;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.GridInterpolatingFunctionExpr;
import org.matheclipse.core.expression.data.InterpolatingFunctionExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.fastutil.ints.IntArrayList;

/**
 * <code>ListInterpolation(list)</code>, <code>ListInterpolation(list, {{xmin, xmax}})</code>,
 * <code>ListInterpolation(matrix)</code>, <code>ListInterpolation(matrix, {{xmin, xmax}, {ymin,
 * ymax}})</code> - an <code>InterpolatingFunction</code> through values given on an evenly spaced
 * grid: <code>f(i)</code> is <code>list[[i]]</code> and <code>f(i, j)</code> is
 * <code>matrix[[i, j]]</code> unless a domain is given.
 *
 * <p>
 * A list is interpolated as <code>Interpolation</code> interpolates the points
 * <code>{{x1, f1}, ...}</code>. A matrix is interpolated by a bicubic spline for
 * <code>InterpolationOrder -&gt; 3</code>, the default, where there are at least 5 values along
 * each axis, and bilinearly otherwise. An array of three or more dimensions, and a matrix with a
 * single row or column, is interpolated by local polynomials along each axis.
 */
public class ListInterpolation extends AbstractFunctionOptionEvaluator {

  public ListInterpolation() {}

  @Override
  public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
      IAST originalAST) {
    int order = options[0].toIntDefault();
    if (order < 0) {
      order = 3;
    }
    IExpr array = engine.evaluate(ast.arg1());
    IntArrayList arrayDimensions =
        LinearAlgebraUtil.dimensions(array, S.List, Integer.MAX_VALUE, false);
    if (arrayDimensions.size() > 2 || (arrayDimensions.size() == 2
        && Math.min(arrayDimensions.getInt(0), arrayDimensions.getInt(1)) == 1)) {
      // an array of three or more dimensions, or a matrix with a single row or column
      return localGrid((IAST) array, arrayDimensions.toIntArray(),
          argSize >= 2 ? engine.evaluate(ast.arg2()) : F.NIL, order, engine);
    }
    IExpr data = engine.evalN(ast.arg1());
    if (!data.isList() || data.argSize() < 2) {
      return F.NIL;
    }
    if (argSize >= 2 && data.isMatrix() == null) {
      // a list has one axis, {min, max} stands for {{min, max}}
      IExpr range = engine.evaluate(ast.arg2());
      if (range.isList() && range.argSize() == 1 && range.first().isList2()
          && range.first().first().isReal() && range.first().second().isReal()
          && range.first().first().greater(range.first().second()).isTrue()) {
        // the domain in decreasing order: the values from the last to the first
        IASTMutable reversed = originalAST.copy();
        reversed.set(1, engine.evaluate(F.Reverse(array)));
        reversed.set(2, F.list(F.list(range.first().second(), range.first().first())));
        return engine.evaluate(reversed);
      }
      if (range.isList() && ((IAST) range).forAll(x -> !x.isList())) {
        IASTMutable nested = originalAST.copy();
        nested.set(1, array);
        nested.set(2, F.list(range));
        return engine.evaluate(nested);
      }
    }
    IExpr domain = argSize >= 2 ? engine.evalN(ast.arg2()) : F.NIL;

    int[] dims = data.isMatrix();
    if (dims != null && dims[0] >= 2 && dims[1] >= 2) {
      if (!((IAST) data).forAll(
          row -> ((IAST) row).forAll(value -> Double.isFinite(value.evalfNaN())))) {
        return F.NIL;
      }
      double[] xs = axis(domain, 1, dims[0]);
      double[] ys = axis(domain, 2, dims[1]);
      if (xs == null || ys == null) {
        return F.NIL;
      }
      if (order > Math.min(dims[0], dims[1]) - 1) {
        // Requested order is too high; order has been reduced to `1`.
        Errors.printMessage(S.ListInterpolation, "inhr", F.list(
            F.list(F.ZZ(Math.min(order, dims[0] - 1)), F.ZZ(Math.min(order, dims[1] - 1)))),
            engine);
      }
      IExpr[][] coordinates = {machineNumbers(xs), machineNumbers(ys)};
      IAST matrix = (IAST) data;
      if (array.isMatrix() != null && ((IAST) array).forAll(
          row -> ((IAST) row).forAll(value -> value.isReal() && !value.isInexactNumber()))) {
        // exact values on an exact grid give exact values of the function
        IExpr exactDomain = argSize >= 2 ? engine.evaluate(ast.arg2()) : F.NIL;
        IAST exactXs = exactAxis(exactDomain, 1, dims[0], engine);
        IAST exactYs = exactAxis(exactDomain, 2, dims[1], engine);
        if (exactXs != null && exactYs != null) {
          coordinates[0] = Arrays.copyOfRange(exactXs.toArray(), 1, exactXs.size());
          coordinates[1] = Arrays.copyOfRange(exactYs.toArray(), 1, exactYs.size());
          matrix = (IAST) array;
        }
      }
      IExpr[][] valuesOnGrid = new IExpr[dims[0] * dims[1]][];
      for (int i = 0; i < valuesOnGrid.length; i++) {
        valuesOnGrid[i] =
            new IExpr[] {matrix.getPart(i / dims[1] + 1, i % dims[1] + 1)};
      }
      return GridInterpolatingFunctionExpr.newLocal(coordinates, valuesOnGrid,
          new int[] {Math.min(order, dims[0] - 1), Math.min(order, dims[1] - 1)}, engine);
    }

    // a list of values: the points {x_i, f_i} are what Interpolation interpolates
    IAST list = (IAST) data;
    for (IExpr value : list) {
      if (!value.isNumber()) {
        return F.NIL;
      }
    }
    double[] xs = axis(domain, 1, list.argSize());
    if (xs == null) {
      return F.NIL;
    }
    IASTAppendable points = F.ListAlloc(list.argSize());
    // exact values on an exact grid give exact values of the function
    IAST exactXs = ((IAST) array).forAll(value -> value.isRational())
        ? exactAxis(argSize >= 2 ? engine.evaluate(ast.arg2()) : F.NIL, 1, list.argSize(), engine)
        : null;
    for (int i = 1; i <= list.argSize(); i++) {
      points.append(exactXs != null ? F.List(exactXs.get(i), ((IAST) array).get(i))
          : F.List(F.num(xs[i - 1]), list.get(i)));
    }
    return engine.evaluate(options[0].isInteger() //
        ? F.binaryAST2(S.Interpolation, points, F.Rule(S.InterpolationOrder, options[0]))
        : F.unaryAST1(S.Interpolation, points));
  }

  /**
   * The local polynomial interpolation through the values of an array with the dimensions
   * <code>dims</code>, the grid points <code>1 .. n</code> along each axis or evenly spaced in the
   * domain. An axis with a single point has the order 0. Exact values on an exact grid give exact
   * values of the function.
   */
  private static IExpr localGrid(IAST array, int[] dims, IExpr domain, int order,
      EvalEngine engine) {
    IAST flat = (IAST) engine.evaluate(F.Flatten(array));
    boolean exact = true;
    for (IExpr value : flat) {
      if (!value.isReal()) {
        return F.NIL;
      }
      exact &= !value.isInexactNumber();
    }
    IExpr[][] coordinates = new IExpr[dims.length][];
    for (int k = 0; k < dims.length; k++) {
      IExpr min = F.C1;
      IExpr max = F.ZZ(dims[k]);
      if (domain.isPresent()) {
        if (!domain.isList() || domain.argSize() != dims.length
            || !domain.getAt(k + 1).isList2()) {
          return F.NIL;
        }
        min = domain.getAt(k + 1).first();
        max = domain.getAt(k + 1).second();
        if (!min.isReal() || !max.isReal() || !max.greater(min).isTrue()) {
          return F.NIL;
        }
      }
      coordinates[k] = new IExpr[dims[k]];
      for (int i = 0; i < dims[k]; i++) {
        IExpr x = dims[k] == 1 ? min
            : engine.evaluate(F.Plus(min, F.Times(F.Subtract(max, min), F.QQ(i, dims[k] - 1))));
        coordinates[k][i] = exact ? x : engine.evalN(x);
      }
    }
    IExpr[][] data = new IExpr[flat.argSize()][];
    for (int i = 0; i < data.length; i++) {
      data[i] = new IExpr[] {flat.get(i + 1)};
    }
    int[] orders = new int[dims.length];
    Arrays.fill(orders, order);
    return GridInterpolatingFunctionExpr.newLocal(coordinates, data, orders, engine);
  }

  /**
   * An <code>InterpolatingFunction</code> of two variables through <code>values[i][j]</code> at
   * <code>(xs[i], ys[j])</code>, a bicubic spline, which <code>NDSolve</code> of a partial
   * differential equation hands back.
   */
  public static IExpr grid(double[] xs, double[] ys, double[][] values, int order) {
    return InterpolatingFunctionExpr.newGrid(xs, ys, values, order);
  }

  private static IExpr[] machineNumbers(double[] values) {
    final IExpr[] result = new IExpr[values.length];
    for (int i = 0; i < values.length; i++) {
      result[i] = F.num(values[i]);
    }
    return result;
  }

  /**
   * The <code>n</code> evenly spaced points of axis <code>k</code>: <code>1 .. n</code>, or the
   * domain's <code>{min, max}</code> for that axis, or the <code>n</code> increasing coordinates
   * the domain lists for that axis; <code>null</code> for any other domain.
   */
  private static double[] axis(IExpr domain, int k, int n) {
    double min = 1.0;
    double max = n;
    if (domain.isPresent()) {
      if (domain.isList() && domain.argSize() >= k && domain.getAt(k).isList()
          && domain.getAt(k).argSize() == n && n > 2) {
        // the increasing coordinates of the values
        double[] axis = new double[n];
        for (int i = 0; i < n; i++) {
          axis[i] = domain.getAt(k).getAt(i + 1).evalfNaN();
          if (!Double.isFinite(axis[i]) || (i > 0 && !(axis[i] > axis[i - 1]))) {
            return null;
          }
        }
        return axis;
      }
      if (!domain.isList() || domain.argSize() < k || !domain.getAt(k).isList2()) {
        return null;
      }
      min = domain.getAt(k).first().evalfNaN();
      max = domain.getAt(k).second().evalfNaN();
      if (!(max > min)) {
        return null;
      }
    }
    double[] axis = new double[n];
    for (int i = 0; i < n; i++) {
      axis[i] = n == 1 ? min : min + (max - min) * i / (n - 1);
    }
    return axis;
  }

  /**
   * The exact coordinates of the <code>n</code> points of axis <code>k</code>, chosen as
   * {@link #axis(IExpr, int, int)} chooses them; <code>null</code> if the domain isn't exact.
   */
  private static IAST exactAxis(IExpr domain, int k, int n, EvalEngine engine) {
    IExpr min = F.C1;
    IExpr max = F.ZZ(n);
    if (domain.isPresent()) {
      if (!domain.isList() || domain.argSize() < k || !domain.getAt(k).isList()) {
        return null;
      }
      IAST axis = (IAST) domain.getAt(k);
      if (!axis.forAll(x -> x.isReal() && !x.isInexactNumber())) {
        return null;
      }
      if (axis.argSize() == n && n > 2) {
        return axis;
      }
      if (axis.argSize() != 2) {
        return null;
      }
      min = axis.arg1();
      max = axis.arg2();
    }
    final IExpr from = min;
    final IExpr to = max;
    return F.mapRange(0, n, i -> n == 1 ? from
        : engine.evaluate(F.Plus(from, F.Times(F.Subtract(to, from), F.QQ(i, n - 1)))));
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_1_2;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, //
        new IBuiltInSymbol[] {S.InterpolationOrder}, //
        new IExpr[] {S.Automatic});
  }
}
