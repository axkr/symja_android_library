package org.matheclipse.graphtheory.reflection;

import java.math.BigInteger;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.graphtheory.eval.GraphConstruct;
import org.matheclipse.graphtheory.eval.GraphView;
import org.matheclipse.graphtheory.expression.data.GraphExpr;

/**
 * <code>GraphAssortativity(g)</code> - the degree assortativity coefficient of the graph, the
 * correlation of the degrees at the two ends of the edges. For an undirected graph every edge
 * counts in both directions; for a directed graph the out-degrees of the start and the end of the
 * edges are correlated. A graph without edges or with equal degrees gives <code>0</code>.
 */
public class GraphAssortativity extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    GraphExpr<?> gex = GraphConstruct.toGraph(ast.arg1());
    if (gex == null) {
      return F.NIL;
    }
    GraphView view = GraphView.of(gex.toData());
    if (view.isMixed()) {
      return F.NIL;
    }
    if (view.m == 0) {
      return F.C0;
    }
    BigInteger m = BigInteger.valueOf(view.m);
    if (view.hasDirectedEdge()) {
      int[] outDegree = new int[view.n];
      for (int e = 0; e < view.m; e++) {
        outDegree[view.source[e]]++;
      }
      BigInteger sumJ = BigInteger.ZERO;
      BigInteger sumK = BigInteger.ZERO;
      BigInteger sumJK = BigInteger.ZERO;
      BigInteger sumJJ = BigInteger.ZERO;
      BigInteger sumKK = BigInteger.ZERO;
      for (int e = 0; e < view.m; e++) {
        BigInteger j = BigInteger.valueOf(outDegree[view.source[e]]);
        BigInteger k = BigInteger.valueOf(outDegree[view.target[e]]);
        sumJ = sumJ.add(j);
        sumK = sumK.add(k);
        sumJK = sumJK.add(j.multiply(k));
        sumJJ = sumJJ.add(j.multiply(j));
        sumKK = sumKK.add(k.multiply(k));
      }
      BigInteger numerator = m.multiply(sumJK).subtract(sumJ.multiply(sumK));
      BigInteger varianceJ = m.multiply(sumJJ).subtract(sumJ.multiply(sumJ));
      BigInteger varianceK = m.multiply(sumKK).subtract(sumK.multiply(sumK));
      if (varianceJ.signum() == 0 || varianceK.signum() == 0) {
        return F.C0;
      }
      return engine.evaluate(
          F.Times(F.ZZ(numerator), F.Power(F.ZZ(varianceJ.multiply(varianceK)), F.CN1D2)));
    }
    int[] degree = GraphConstruct.degrees(view);
    BigInteger sumJK = BigInteger.ZERO;
    BigInteger sumJplusK = BigInteger.ZERO;
    BigInteger sumSquares = BigInteger.ZERO;
    for (int e = 0; e < view.m; e++) {
      BigInteger j = BigInteger.valueOf(degree[view.source[e]]);
      BigInteger k = BigInteger.valueOf(degree[view.target[e]]);
      sumJK = sumJK.add(j.multiply(k));
      sumJplusK = sumJplusK.add(j.add(k));
      sumSquares = sumSquares.add(j.multiply(j)).add(k.multiply(k));
    }
    BigInteger square = sumJplusK.multiply(sumJplusK);
    BigInteger numerator = BigInteger.valueOf(4).multiply(m).multiply(sumJK).subtract(square);
    BigInteger denominator = BigInteger.TWO.multiply(m).multiply(sumSquares).subtract(square);
    if (denominator.signum() == 0) {
      return F.C0;
    }
    return F.QQ(F.ZZ(numerator), F.ZZ(denominator));
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }
}
