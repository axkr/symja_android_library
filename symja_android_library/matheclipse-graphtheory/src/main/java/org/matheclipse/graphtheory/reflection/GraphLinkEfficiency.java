package org.matheclipse.graphtheory.reflection;

import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.graphtheory.eval.GraphConstruct;
import org.matheclipse.graphtheory.expression.data.GraphExpr;

/**
 * <code>GraphLinkEfficiency(g)</code> - <code>1 - MeanGraphDistance(g)/EdgeCount(g)</code>, how
 * well the edges of the graph shorten its paths. A disconnected graph gives
 * <code>-Infinity</code>.
 */
public class GraphLinkEfficiency extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    GraphExpr<?> gex = GraphConstruct.toGraph(ast.arg1());
    if (gex == null) {
      return F.NIL;
    }
    int edgeCount = gex.toData().edgeSet().size();
    if (edgeCount == 0) {
      return F.NIL;
    }
    IExpr mean = engine.evaluate(F.unaryAST1(S.MeanGraphDistance, gex));
    if (mean.isAST(S.MeanGraphDistance)) {
      return F.NIL;
    }
    return engine.evaluate(F.Subtract(F.C1, F.Divide(mean, F.ZZ(edgeCount))));
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }
}
