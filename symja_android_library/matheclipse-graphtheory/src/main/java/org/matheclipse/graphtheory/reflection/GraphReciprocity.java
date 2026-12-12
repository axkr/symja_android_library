package org.matheclipse.graphtheory.reflection;

import java.util.HashSet;
import java.util.Set;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.graphtheory.eval.GraphConstruct;
import org.matheclipse.graphtheory.eval.GraphView;
import org.matheclipse.graphtheory.expression.data.GraphExpr;

/**
 * <code>GraphReciprocity(g)</code> - the fraction of the edges of a directed graph whose reverse
 * edge is in the graph too; a self-loop is its own reverse. An undirected graph gives
 * <code>1</code>.
 */
public class GraphReciprocity extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    GraphExpr<?> gex = GraphConstruct.toGraph(ast.arg1());
    if (gex == null) {
      return F.NIL;
    }
    GraphView view = GraphView.of(gex.toData());
    if (view.m == 0 || view.isMixed()) {
      return F.NIL;
    }
    if (!view.hasDirectedEdge()) {
      return F.C1;
    }
    Set<Long> arcs = new HashSet<Long>();
    for (int e = 0; e < view.m; e++) {
      arcs.add(((long) view.source[e] << 32) | view.target[e]);
    }
    int reciprocal = 0;
    for (int e = 0; e < view.m; e++) {
      if (arcs.contains(((long) view.target[e] << 32) | view.source[e])) {
        reciprocal++;
      }
    }
    return F.QQ(reciprocal, view.m);
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }
}
