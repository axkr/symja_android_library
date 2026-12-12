package org.matheclipse.graphtheory.reflection;

import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.graphtheory.eval.GraphConstruct;
import org.matheclipse.graphtheory.eval.GraphUtil;
import org.matheclipse.graphtheory.eval.GraphView;
import org.matheclipse.graphtheory.expression.data.GraphExpr;

/**
 * <code>TransitiveClosureGraph(g)</code> - the graph with an edge from <code>u</code> to every
 * other vertex <code>v</code> which can be reached from <code>u</code> in <code>g</code>. The
 * closure of an undirected graph joins the vertices of each connected component.
 */
public class TransitiveClosureGraph extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    GraphExpr<?> gex = GraphConstruct.toGraph(ast.arg1());
    IAST extraOptions = GraphConstruct.trailingOptions(ast, 2);
    if (gex == null || extraOptions.isNIL()) {
      return F.NIL;
    }
    GraphView view = GraphView.of(gex.toData());
    boolean directed = view.hasDirectedEdge();
    IASTAppendable edges = F.ListAlloc();
    for (int u = 0; u < view.n; u++) {
      engine.checkTimeLimit();
      int[] distance = view.bfsDistances(u);
      for (int v = directed ? 0 : u + 1; v < view.n; v++) {
        if (v != u && distance[v] > 0) {
          edges.append(directed ? F.DirectedEdge(view.vertex(u), view.vertex(v))
              : F.UndirectedEdge(view.vertex(u), view.vertex(v)));
        }
      }
      GraphUtil.checkGraphSize(view.n, edges.argSize());
    }
    IASTAppendable options = GraphConstruct.optionsWithoutEdgeWeight(gex);
    options.appendArgs(extraOptions);
    return GraphConstruct.graph(GraphExpr.vertexToIExpr(gex.toData()), edges, options, engine);
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_INFINITY;
  }
}
