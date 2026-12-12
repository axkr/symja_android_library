package org.matheclipse.graphtheory.reflection;

import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.graphtheory.eval.GraphConstruct;
import org.matheclipse.graphtheory.eval.GraphView;
import org.matheclipse.graphtheory.expression.data.GraphExpr;

/**
 * <code>MeanNeighborDegree(g)</code> - for each vertex the mean degree of the other ends of its
 * edges other than self-loops, <code>0</code> for a vertex without such edges. The degree counts
 * the edges in both directions.
 */
public class MeanNeighborDegree extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    GraphExpr<?> gex = GraphConstruct.toGraph(ast.arg1());
    if (gex == null) {
      return F.NIL;
    }
    IRational[] mean = meanNeighbourDegrees(GraphView.of(gex.toData()));
    return F.mapRange(0, mean.length, i -> mean[i]);
  }

  /**
   * The mean degree of the other ends of the edges of every vertex. Self-loops count in the degree
   * of their vertex but give it no neighbour.
   */
  static IRational[] meanNeighbourDegrees(GraphView view) {
    int[] degree = GraphConstruct.degrees(view);
    long[] sum = new long[view.n];
    int[] count = new int[view.n];
    for (int e = 0; e < view.m; e++) {
      int s = view.source[e];
      int t = view.target[e];
      if (s != t) {
        sum[s] += degree[t];
        count[s]++;
        sum[t] += degree[s];
        count[t]++;
      }
    }
    IRational[] result = new IRational[view.n];
    for (int v = 0; v < view.n; v++) {
      result[v] = count[v] == 0 ? F.C0 : F.QQ(sum[v], count[v]);
    }
    return result;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }
}
