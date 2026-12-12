package org.matheclipse.graphtheory.reflection;

import java.util.Arrays;
import java.util.Comparator;
import java.util.TreeSet;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.graphtheory.eval.GraphConstruct;
import org.matheclipse.graphtheory.eval.GraphUtil;

/**
 * <code>NearestNeighborGraph({p1, p2, ...})</code> - the undirected graph which joins every point
 * to its nearest other point; <code>NearestNeighborGraph({p1, p2, ...}, k)</code> to its
 * <code>k</code> nearest ones. The points are numbers or vectors of numbers, the distance is
 * Euclidean; of equally distant points the earlier ones are taken.
 */
public class NearestNeighborGraph extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (!ast.arg1().isList() || ast.arg1().argSize() == 0) {
      return F.NIL;
    }
    int k = 1;
    int optionStart = 2;
    if (ast.argSize() >= 2 && !ast.arg2().isRuleAST() && !ast.arg2().isList()) {
      k = ast.arg2().toIntDefault();
      if (k < 1) {
        return F.NIL;
      }
      optionStart = 3;
    }
    IAST options = GraphConstruct.trailingOptions(ast, optionStart);
    if (options.isNIL()) {
      return F.NIL;
    }
    IAST points = (IAST) ast.arg1();
    int n = points.argSize();
    double[][] coordinates = new double[n][];
    for (int i = 0; i < n; i++) {
      coordinates[i] = coordinates(points.get(i + 1));
      if (coordinates[i] == null
          || (i > 0 && coordinates[i].length != coordinates[0].length)) {
        return F.NIL;
      }
    }
    GraphUtil.checkGraphSize(n, (long) n * Math.min(k, n));
    TreeSet<long[]> pairs = new TreeSet<long[]>(
        (x, y) -> x[0] != y[0] ? Long.compare(x[0], y[0]) : Long.compare(x[1], y[1]));
    Integer[] order = new Integer[n];
    for (int i = 0; i < n; i++) {
      engine.checkTimeLimit();
      final double[] distance = new double[n];
      for (int j = 0; j < n; j++) {
        distance[j] = squaredDistance(coordinates[i], coordinates[j]);
        order[j] = j;
      }
      // a stable sort keeps equally distant points in their order
      Arrays.sort(order, Comparator.comparingDouble(j -> distance[j]));
      int taken = 0;
      for (int position = 0; position < n && taken < k; position++) {
        int j = order[position];
        if (j != i) {
          pairs.add(new long[] {Math.min(i, j), Math.max(i, j)});
          taken++;
        }
      }
    }
    IASTAppendable edges = F.ListAlloc(pairs.size());
    for (long[] pair : pairs) {
      edges.append(F.UndirectedEdge(points.get((int) pair[0] + 1), points.get((int) pair[1] + 1)));
    }
    return GraphConstruct.graph(points, edges, options, engine);
  }

  /** The coordinates of a number or a vector of numbers, <code>null</code> for anything else. */
  private static double[] coordinates(IExpr point) {
    if (point.isList()) {
      double[] result = new double[point.argSize()];
      for (int i = 0; i < result.length; i++) {
        IExpr x = point.getAt(i + 1);
        if (!x.isReal()) {
          return null;
        }
        result[i] = x.evalf();
      }
      return result;
    }
    return point.isReal() ? new double[] {point.evalf()} : null;
  }

  private static double squaredDistance(double[] a, double[] b) {
    double sum = 0.0;
    for (int i = 0; i < a.length; i++) {
      double d = a[i] - b[i];
      sum += d * d;
    }
    return sum;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_INFINITY;
  }
}
