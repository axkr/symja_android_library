package org.matheclipse.graphtheory.reflection;

import org.jgrapht.Graph;
import org.jgrapht.Graphs;
import org.jgrapht.graph.DefaultDirectedWeightedGraph;
import org.jgrapht.graph.DefaultUndirectedWeightedGraph;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.graphtheory.eval.GraphConstruct;
import org.matheclipse.graphtheory.expression.data.ExprWeightedEdge;
import org.matheclipse.graphtheory.expression.data.GraphExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Returns a new graph with the specified edges added. If the edges contain vertices not present in
 * the original graph, those vertices are automatically added.
 */
public class EdgeAdd extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.argSize() == 2) {
      GraphExpr<?> gex = GraphConstruct.toGraph(ast.arg1());
      if (gex == null) {
        return F.NIL;
      }

      IExpr arg2 = ast.arg2();
      IAST edgesToAdd;

      // Support either a single edge or a list of edges
      if (arg2.isList()) {
        edgesToAdd = (IAST) arg2;
      } else {
        edgesToAdd = F.List(arg2);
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

        // Copy existing vertices and edges
        Graphs.addAllVertices(resultGraph, g.vertexSet());
        Graphs.addAllEdges(resultGraph, g, g.edgeSet());

        // Process new edges
        for (IExpr edgeExpr : edgesToAdd) {
          if (edgeExpr.isAST2()) { // Ensure it has a source and target (e.g., DirectedEdge, Rule)
            IAST edgeAst = (IAST) edgeExpr;
            IExpr source = edgeAst.first();
            IExpr target = edgeAst.second();

            // Implicitly add vertices if they don't exist
            resultGraph.addVertex(source);
            resultGraph.addVertex(target);

            // Add the edge
            resultGraph.addEdge(source, target);
          }
        }
        return GraphExpr.newInstance(resultGraph);
      }

      // a new edge keeps its head, tag and place beside a parallel edge
      IASTAppendable edges = GraphExpr.edgesToIExpr(gex.toData())[0].copyAppendable();
      final boolean undirected = !edges.isEmpty() && edges.forAll(x -> x.isAST(S.UndirectedEdge));
      final IASTAppendable vertices = GraphExpr.vertexToIExpr(gex.toData()).copyAppendable();
      for (IExpr edge : edgesToAdd) {
        if (edge.argSize() >= 2) {
          for (IExpr end : new IExpr[] {edge.first(), edge.second()}) {
            if (!vertices.contains(end)) {
              vertices.append(end);
            }
          }
        }
        // a rule has the direction of the edges of the graph
        edges.append(undirected && edge.isRuleAST() ? F.UndirectedEdge(edge.first(), edge.second())
            : edge);
      }
      return GraphConstruct.graph(vertices, edges,
          GraphConstruct.optionsWithoutEdgeWeight(gex), engine);
    }
    return F.NIL;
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
