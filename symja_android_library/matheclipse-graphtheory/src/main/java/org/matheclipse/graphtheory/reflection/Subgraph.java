package org.matheclipse.graphtheory.reflection;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.jgrapht.Graph;
import org.jgrapht.graph.DefaultDirectedGraph;
import org.jgrapht.graph.DefaultDirectedWeightedGraph;
import org.jgrapht.graph.DefaultUndirectedGraph;
import org.jgrapht.graph.DefaultUndirectedWeightedGraph;
import org.matheclipse.graphtheory.builtin.GraphFunctions;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.graphtheory.expression.data.ExprEdge;
import org.matheclipse.graphtheory.expression.data.ExprWeightedEdge;
import org.matheclipse.graphtheory.expression.data.GraphExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.patternmatching.IPatternMatcher;

/**
 * Returns the subgraph induced by a specified set of vertices, or by the end vertices of a set of edges.
 */
public class Subgraph extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.argSize() > 2) {
      final IASTAppendable options = F.ListAlloc(ast.argSize() - 2);
      for (int i = 3; i < ast.size(); i++) {
        if (!ast.get(i).isRuleAST()) {
          // Options expected (instead of `1`) beyond position `2` in `3`.
          return Errors.printMessage(S.Subgraph, "nonopt", F.list(ast.last(), F.C2, ast), engine);
        }
        options.append(ast.get(i));
      }
      final IExpr subgraph = evaluate(ast.copyUntil(3), engine);
      if (subgraph instanceof GraphExpr) {
        // the options of the graph itself come after the given ones
        for (IExpr option : ((GraphExpr<?>) subgraph).options()) {
          if (!options.exists(x -> x.first().equals(option.first()))) {
            options.append(option);
          }
        }
        ((GraphExpr<?>) subgraph).setOptions(options);
      }
      return subgraph;
    }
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

        return GraphExpr.newInstance(resultGraph, inheritedOptions(gex, resultGraph));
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

        return GraphExpr.newInstance(resultGraph, inheritedOptions(gex, resultGraph));
      }
    }
    return F.NIL;
  }

  /**
   * The options of <code>graph</code> for its subgraph: of an option for single vertices or edges,
   * as <code>VertexSize -> {v -> s}</code>, only the rules for those in the subgraph.
   */
  private static IASTAppendable inheritedOptions(GraphExpr<?> graph, Graph<IExpr, ?> subgraph) {
    final IASTAppendable result = F.ListAlloc();
    for (IExpr option : graph.options()) {
      if (!option.isRuleAST() || option.first() == S.EdgeWeight) {
        continue;
      }
      IExpr value = option.second();
      if (isPerVertex(option.first()) && value.isList()
          && !((IAST) value).forAll(x -> x.isRuleAST())) {
        value = valuesOfVertices((IAST) value, graph.toData(), subgraph);
        if (value.isNIL()) {
          continue;
        }
      } else if (value.isList() && value.argSize() > 0) {
        final IAST selected = ((IAST) value)
            .select(x -> !x.isRuleAST() || isPart(x.first(), graph.toData(), subgraph));
        if (selected.isEmpty()) {
          continue;
        }
        value = selected;
      }
      result.append(F.Rule(option.first(), value));
    }
    return result;
  }

  /** Whether the value of an option may be a list with one element for each vertex. */
  private static boolean isPerVertex(IExpr option) {
    return option == S.VertexCoordinates || option == S.VertexWeight || option == S.VertexCapacity;
  }

  /**
   * The elements of <code>values</code>, one for each vertex of <code>graph</code>, in the order of
   * the vertices of the subgraph; {@link F#NIL} for a list of another length.
   */
  private static @AllowNIL IAST valuesOfVertices(IAST values, Graph<IExpr, ?> graph,
      Graph<IExpr, ?> subgraph) {
    if (values.argSize() != graph.vertexSet().size()) {
      return F.NIL;
    }
    final Map<IExpr, IExpr> valueOf = new HashMap<>();
    int i = 1;
    for (IExpr v : graph.vertexSet()) {
      valueOf.put(v, values.get(i++));
    }
    return F.mapSet(subgraph.vertexSet(), valueOf::get);
  }

  /** Whether a vertex or an edge of <code>graph</code> is in the subgraph; true for others. */
  private static boolean isPart(IExpr item, Graph<IExpr, ?> graph, Graph<IExpr, ?> subgraph) {
    if (graph.containsVertex(item)) {
      return subgraph.containsVertex(item);
    }
    return !isEdge(item)
        || subgraph.containsVertex(item.first()) && subgraph.containsVertex(item.second());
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
    return ARGS_2_INFINITY;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }
}
