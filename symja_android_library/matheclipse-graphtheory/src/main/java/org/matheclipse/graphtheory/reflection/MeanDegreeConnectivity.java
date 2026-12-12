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
 * <code>MeanDegreeConnectivity(g)</code> - the list <code>{k0, k1, ...}</code> where
 * <code>ki</code> is the mean of the <code>MeanNeighborDegree</code> values of the vertices of
 * degree <code>i</code>, <code>0</code> if there is no such vertex. The list ends at the largest
 * degree.
 */
public class MeanDegreeConnectivity extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    GraphExpr<?> gex = GraphConstruct.toGraph(ast.arg1());
    if (gex == null) {
      return F.NIL;
    }
    GraphView view = GraphView.of(gex.toData());
    int[] degree = GraphConstruct.degrees(view);
    IRational[] mean = MeanNeighborDegree.meanNeighbourDegrees(view);
    int maxDegree = 0;
    for (int d : degree) {
      maxDegree = Math.max(maxDegree, d);
    }
    IRational[] sum = new IRational[maxDegree + 1];
    int[] count = new int[maxDegree + 1];
    for (int v = 0; v < view.n; v++) {
      int d = degree[v];
      sum[d] = sum[d] == null ? mean[v] : sum[d].add(mean[v]);
      count[d]++;
    }
    return F.mapRange(0, maxDegree + 1,
        d -> count[d] == 0 ? F.C0 : sum[d].divideBy(F.ZZ(count[d])));
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }
}
