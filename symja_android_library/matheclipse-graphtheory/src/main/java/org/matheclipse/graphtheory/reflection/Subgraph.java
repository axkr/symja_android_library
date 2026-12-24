package org.matheclipse.graphtheory.reflection;

import java.util.LinkedHashSet;
import java.util.Set;
import org.jgrapht.Graph;
import org.jgrapht.graph.DefaultDirectedGraph;
import org.jgrapht.graph.DefaultDirectedWeightedGraph;
import org.jgrapht.graph.DefaultUndirectedGraph;
import org.jgrapht.graph.DefaultUndirectedWeightedGraph;
import org.matheclipse.graphtheory.builtin.GraphFunctions;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.graphtheory.expression.data.ExprEdge;
import org.matheclipse.graphtheory.expression.data.ExprWeightedEdge;
import org.matheclipse.graphtheory.expression.data.GraphExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.patternmatching.IPatternMatcher;

/**
 * Returns the subgraph induced by a specified set of vertices, or by the end vertices of a set of edges.
 */
public class Subgraph extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.argSize() == 2) {
      // a graph or a list of edges or rules
      GraphExpr<?> gex = ast.arg1().isList() ? GraphExpr.newInstance(ast.arg1())
          : GraphFunctions.getGraphExpr(ast.arg1());
      if (gex == null) {
        return F.NIL;
      }

      IExpr arg2 = ast.arg2();
      // the vertices of the result come in the given order
      Set<IExpr> vertexSet = new LinkedHashSet<>();

      // Extract the target vertices to form the induced subgraph
      if (arg2.isList()) {
        for (IExpr v : (IAST) arg2) {
          if (isEdge(v) && !gex.toData().containsVertex(v)) {
            addEndVertices(v, gex.toData(), vertexSet);
          } else {
            vertexSet.add(v);
          }
        }
      } else if (gex.toData().containsVertex(arg2)) {
        // a single vertex argument
        vertexSet.add(arg2);
      } else if (isEdge(arg2) && arg2.isFreeOfPatterns()) {
        // a single edge argument
        addEndVertices(arg2, gex.toData(), vertexSet);
      } else {
        // the vertices which match a pattern
        IPatternMatcher matcher = engine.evalPatternMatcher(arg2);
        for (IExpr v : gex.toData().vertexSet()) {
          if (matcher.test(v, engine)) {
            vertexSet.add(v);
          }
        }
      }

      // 1. Handle Weighted Graphs
      if (gex.isWeightedGraph()) {
        @SuppressWarnings("unchecked")
        Graph<IExpr, ExprWeightedEdge> g = (Graph<IExpr, ExprWeightedEdge>) gex.toData();
        Graph<IExpr, ExprWeightedEdge> resultGraph;

        if (g.getType().isDirected()) {
          resultGraph = new DefaultDirectedWeightedGraph<>(ExprWeightedEdge.class);
        } else {
          resultGraph = new DefaultUndirectedWeightedGraph<>(ExprWeightedEdge.class);
        }

        // Add valid vertices to the subgraph
        for (IExpr v : vertexSet) {
          if (g.containsVertex(v)) {
            resultGraph.addVertex(v);
          }
        }

        // Add corresponding edges and preserve weights
        for (ExprWeightedEdge edge : g.edgeSet()) {
          IExpr source = g.getEdgeSource(edge);
          IExpr target = g.getEdgeTarget(edge);

          if (resultGraph.containsVertex(source) && resultGraph.containsVertex(target)) {
            ExprWeightedEdge newEdge = resultGraph.addEdge(source, target);
            if (newEdge != null) {
              resultGraph.setEdgeWeight(newEdge, g.getEdgeWeight(edge));
              ExprWeightedEdge.copyExactWeight(edge, newEdge);
            }
          }
        }

        return GraphExpr.newInstance(resultGraph);
      }

      // 2. Handle Unweighted Graphs
      else {
        @SuppressWarnings("unchecked")
        Graph<IExpr, ExprEdge> g = (Graph<IExpr, ExprEdge>) gex.toData();
        Graph<IExpr, ExprEdge> resultGraph;

        if (g.getType().isDirected()) {
          resultGraph = new DefaultDirectedGraph<>(ExprEdge.class);
        } else {
          resultGraph = new DefaultUndirectedGraph<>(ExprEdge.class);
        }

        // Add valid vertices to the subgraph
        for (IExpr v : vertexSet) {
          if (g.containsVertex(v)) {
            resultGraph.addVertex(v);
          }
        }

        // Add corresponding edges
        for (ExprEdge edge : g.edgeSet()) {
          IExpr source = g.getEdgeSource(edge);
          IExpr target = g.getEdgeTarget(edge);

          if (resultGraph.containsVertex(source) && resultGraph.containsVertex(target)) {
            resultGraph.addEdge(source, target);
          }
        }

        return GraphExpr.newInstance(resultGraph);
      }
    }
    return F.NIL;
  }

  private static boolean isEdge(IExpr expr) {
    return expr.isRuleAST() || expr.isAST(S.DirectedEdge, 3) || expr.isAST(S.UndirectedEdge, 3)
        || expr.isAST(S.TwoWayRule, 3);
  }

  /**
   * Add the end vertices of an edge of the graph in the order in which the edge is written. An
   * undirected edge may be written either way round; an edge which isn't in the graph adds nothing.
   */
  private static void addEndVertices(IExpr edge, Graph<IExpr, ?> g, Set<IExpr> vertexSet) {
    final boolean directed = edge.isRuleAST() || edge.isAST(S.DirectedEdge, 3);
    if (directed == g.getType().isDirected() && g.containsEdge(edge.first(), edge.second())) {
      vertexSet.add(edge.first());
      vertexSet.add(edge.second());
    }
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_2;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }
}
