package org.matheclipse.graphtheory.reflection;

import java.util.HashMap;
import java.util.Map;
import org.jgrapht.Graph;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.graphtheory.eval.GraphConstruct;
import org.matheclipse.graphtheory.expression.data.GraphExpr;

/**
 * <code>SimpleGraph(g)</code> - the graph <code>g</code> without its self-loops and with each of
 * its multiple edges once. Directed edges in opposite directions stay; the vertices, the options
 * of the remaining edges stay; of parallel edges the first one stays, with its tag and the sum of
 * the weights of all of them. The directed edges come before the undirected ones.
 */
public class SimpleGraph extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    GraphExpr<?> gex = GraphConstruct.toGraph(ast.arg1());
    if (gex == null) {
      return F.NIL;
    }
    Graph<IExpr, ?> graph = gex.toData();
    IASTAppendable[] edgeData = GraphExpr.edgesToIExpr(graph);
    IAST edges = edgeData[0];
    IAST weights = edgeData[1];
    IASTAppendable simpleEdges = F.ListAlloc(edges.argSize());
    IASTAppendable simpleWeights = F.ListAlloc(edges.argSize());
    // the position of the edge which stays, for each edge key
    Map<IExpr, Integer> seen = new HashMap<IExpr, Integer>();
    boolean reordered = false;
    // the directed edges first, then the undirected ones
    for (boolean directedPass : new boolean[] {true, false}) {
      for (int i = 1; i < edges.size(); i++) {
        IExpr edge = edges.get(i);
        boolean directed = edge.isAST(S.DirectedEdge);
        IExpr a = edge.first();
        IExpr b = edge.second();
        if (directed != directedPass || a.equals(b)) {
          continue;
        }
        // an undirected edge in a canonical direction
        IExpr key = directed || a.compareTo(b) <= 0 ? F.List(edge.head(), a, b)
            : F.List(edge.head(), b, a);
        Integer kept = seen.get(key);
        if (kept == null) {
          reordered |= !edges.get(simpleEdges.argSize() + 1).equals(edge);
          simpleEdges.append(edge);
          seen.put(key, simpleEdges.argSize());
          if (weights.isPresent()) {
            simpleWeights.append(weights.get(i));
          }
        } else if (weights.isPresent()) {
          simpleWeights.set(kept, S.Plus.of(simpleWeights.get(kept), weights.get(i)));
        }
      }
    }
    if (!reordered && simpleEdges.argSize() == edges.argSize()
        && ast.arg1() instanceof GraphExpr) {
      return gex;
    }
    IASTAppendable options = GraphConstruct.optionsWithoutEdgeWeight(gex);
    if (weights.isPresent()) {
      options.append(F.Rule(S.EdgeWeight, simpleWeights));
    }
    return GraphConstruct.graph(GraphExpr.vertexToIExpr(graph), simpleEdges, options, engine);
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }
}
