package org.matheclipse.graphtheory.reflection;

import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.graphtheory.eval.GraphConstruct;
import org.matheclipse.graphtheory.eval.GraphView;
import org.matheclipse.graphtheory.expression.data.GraphExpr;

/**
 * <code>RadialityCentrality(g)</code> - for each vertex <code>u</code> the sum of
 * <code>D + 1 - d(u, v)</code> over the vertices <code>v</code> which can be reached from
 * <code>u</code>, divided by <code>(n - 1) D</code>, where <code>D</code> is the largest finite
 * distance in the graph and <code>n</code> the number of vertices.
 */
public class RadialityCentrality extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    GraphExpr<?> gex = GraphConstruct.toGraph(ast.arg1());
    if (gex == null) {
      return F.NIL;
    }
    GraphView view = GraphView.of(gex.toData());
    if (view.weighted && view.hasNegativeWeight()) {
      return F.NIL;
    }
    int n = view.n;
    double[][] distance = new double[n][];
    double diameter = 0.0;
    for (int u = 0; u < n; u++) {
      engine.checkTimeLimit();
      distance[u] = view.distances(u);
      for (double d : distance[u]) {
        if (d > diameter && d < Double.POSITIVE_INFINITY) {
          diameter = d;
        }
      }
    }
    double[] result = new double[n];
    if (n > 1 && diameter > 0.0) {
      for (int u = 0; u < n; u++) {
        double sum = 0.0;
        for (int v = 0; v < n; v++) {
          double d = distance[u][v];
          if (v != u && d < Double.POSITIVE_INFINITY) {
            sum += diameter + 1.0 - d;
          }
        }
        result[u] = sum / ((n - 1) * diameter);
      }
    }
    return F.mapRange(0, n, i -> F.num(result[i]));
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }
}
