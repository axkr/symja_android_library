package org.matheclipse.graphtheory.reflection;

import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.graphtheory.eval.GraphUtil;
import org.matheclipse.graphtheory.eval.GraphView;
import org.matheclipse.graphtheory.expression.data.GraphExpr;

/**
 * <code>FindMinimumCut(g)</code> - <code>{value, {shore, rest}}</code>, a minimum cut of
 * <code>g</code> weighted by the edge weights; of the minimum cuts the smallest shore containing
 * the last vertex. <code>FindMinimumCut(g, EdgeWeight -> {w1, w2, ...})</code> weights the edges
 * by the given list.
 */
public class FindMinimumCut extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr graph = ast.arg1();
    if (ast.isAST2()) {
      IExpr option = ast.arg2();
      if (!option.isRuleAST() || option.first() != S.EdgeWeight) {
        return F.NIL;
      }
      IExpr weights = option.second();
      if (weights != S.Automatic) {
        if (!weights.isList()) {
          return F.NIL;
        }
        // the graph with the given edge weights
        IExpr g = graph.isList() ? engine.evaluate(F.Graph(graph)) : graph;
        graph = engine.evaluate(F.Graph(engine.evaluate(F.unaryAST1(S.VertexList, g)),
            engine.evaluate(F.unaryAST1(S.EdgeList, g)), F.list(F.Rule(S.EdgeWeight, weights))));
      }
    }
    GraphExpr<?> gex = GraphExpr.newInstance(graph);
    if (gex == null) {
      return F.NIL;
    }
    GraphView view = GraphView.of(gex.toData());
    if (view.hasNegativeWeight()) {
      return F.NIL;
    }
    Object[] cut = GraphUtil.globalMinimumCut(view);
    if (cut == null) {
      return F.NIL;
    }
    boolean[] shore = (boolean[]) cut[1];
    IASTAppendable part1 = F.ListAlloc();
    IASTAppendable part2 = F.ListAlloc();
    for (int v = 0; v < view.n; v++) {
      (shore[v] ? part1 : part2).append(view.vertex(v));
    }
    return F.list(GraphUtil.weightNumber((Double) cut[0], GraphUtil.hasIntegerWeights(gex)),
        F.list(part1, part2));
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_2;
  }
}
