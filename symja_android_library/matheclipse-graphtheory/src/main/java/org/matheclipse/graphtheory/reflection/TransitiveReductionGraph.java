package org.matheclipse.graphtheory.reflection;

import java.util.ArrayDeque;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.graphtheory.eval.GraphConstruct;
import org.matheclipse.graphtheory.eval.GraphView;
import org.matheclipse.graphtheory.expression.data.GraphExpr;

/**
 * <code>TransitiveReductionGraph(g)</code> - a graph with the vertices and the reachability of
 * <code>g</code> and as few of its edges as possible. In <code>EdgeList</code> order an edge is
 * dropped when its end can still be reached from its start without it; self-loops are dropped.
 * The reduction of an acyclic graph is unique. An undirected graph gives a breadth-first spanning
 * forest.
 */
public class TransitiveReductionGraph extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    GraphExpr<?> gex = GraphConstruct.toGraph(ast.arg1());
    IAST extraOptions = GraphConstruct.trailingOptions(ast, 2);
    if (gex == null || extraOptions.isNIL()) {
      return F.NIL;
    }
    GraphView view = GraphView.of(gex.toData());
    IASTAppendable options = GraphConstruct.optionsWithoutEdgeWeight(gex);
    options.appendArgs(extraOptions);
    IAST vertices = GraphExpr.vertexToIExpr(gex.toData());
    if (!view.hasDirectedEdge()) {
      return GraphConstruct.graph(vertices, spanningForest(view), options, engine);
    }
    boolean[] removed = new boolean[view.m];
    for (int e = 0; e < view.m; e++) {
      engine.checkTimeLimit();
      removed[e] = true;
      if (view.source[e] != view.target[e] && !reaches(view, removed, e)) {
        removed[e] = false;
      }
    }
    IAST allEdges = GraphExpr.edgesToIExpr(gex.toData())[0];
    IASTAppendable edges = F.ListAlloc();
    for (int e = 0; e < view.m; e++) {
      if (!removed[e]) {
        edges.append(allEdges.get(e + 1));
      }
    }
    return GraphConstruct.graph(vertices, edges, options, engine);
  }

  /**
   * The edges of a breadth-first spanning forest of an undirected graph, as
   * <code>parent &lt;-&gt; child</code> in the order the search finds them. The trees grow from the
   * vertices in <code>VertexList</code> order and take the neighbours in <code>EdgeList</code>
   * order.
   */
  private static IAST spanningForest(GraphView view) {
    IASTAppendable edges = F.ListAlloc();
    boolean[] visited = new boolean[view.n];
    ArrayDeque<Integer> queue = new ArrayDeque<Integer>();
    for (int root = 0; root < view.n; root++) {
      if (visited[root]) {
        continue;
      }
      visited[root] = true;
      queue.add(root);
      while (!queue.isEmpty()) {
        int u = queue.poll();
        for (int e : view.out[u]) {
          int w = view.other(e, u);
          if (!visited[w]) {
            visited[w] = true;
            edges.append(F.UndirectedEdge(view.vertex(u), view.vertex(w)));
            queue.add(w);
          }
        }
      }
    }
    return edges;
  }

  /** Whether the end of edge <code>e</code> can be reached from its start without the removed edges. */
  private static boolean reaches(GraphView view, boolean[] removed, int e) {
    int start = view.source[e];
    int goal = view.target[e];
    boolean[] seen = new boolean[view.n];
    seen[start] = true;
    ArrayDeque<Integer> queue = new ArrayDeque<Integer>();
    queue.add(start);
    while (!queue.isEmpty()) {
      int u = queue.poll();
      for (int f : view.out[u]) {
        if (removed[f]) {
          continue;
        }
        int w = view.other(f, u);
        if (w == goal) {
          return true;
        }
        if (!seen[w]) {
          seen[w] = true;
          queue.add(w);
        }
      }
    }
    return false;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_INFINITY;
  }
}
