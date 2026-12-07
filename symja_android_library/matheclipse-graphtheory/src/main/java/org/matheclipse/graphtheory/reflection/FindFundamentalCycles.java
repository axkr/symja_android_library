package org.matheclipse.graphtheory.reflection;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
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
 * <code>FindFundamentalCycles(g)</code> - the fundamental cycles of an undirected graph for a
 * breadth-first spanning forest: one cycle for each edge outside the forest, as a list of edges.
 *
 * <p>
 * The forest grows from the vertices in <code>VertexList</code> order and takes the neighbours in
 * <code>EdgeList</code> order. The cycles are listed in the reverse order in which the search meets
 * their closing edges. A cycle runs from the second end of its closing edge up the forest to the
 * nearest common ancestor, down to the first end, and ends with the closing edge.
 */
public class FindFundamentalCycles extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    GraphExpr<?> gex = GraphConstruct.toGraph(ast.arg1());
    if (gex == null || GraphConstruct.trailingOptions(ast, 2).isNIL()) {
      return F.NIL;
    }
    GraphView view = GraphView.of(gex.toData());
    if (view.hasDirectedEdge()) {
      return F.NIL;
    }
    int n = view.n;
    int[] parent = new int[n];
    boolean[] visited = new boolean[n];
    boolean[] treeEdge = new boolean[view.m];
    boolean[] closing = new boolean[view.m];
    // the edges outside the forest in the order the search meets them
    List<Integer> closingEdges = new ArrayList<Integer>();
    for (int root = 0; root < n; root++) {
      if (visited[root]) {
        continue;
      }
      parent[root] = -1;
      visited[root] = true;
      ArrayDeque<Integer> queue = new ArrayDeque<Integer>();
      queue.add(root);
      while (!queue.isEmpty()) {
        int u = queue.poll();
        for (int e : view.out[u]) {
          int w = view.other(e, u);
          if (!visited[w]) {
            visited[w] = true;
            parent[w] = u;
            treeEdge[e] = true;
            queue.add(w);
          } else if (!treeEdge[e] && !closing[e]) {
            closing[e] = true;
            closingEdges.add(e);
          }
        }
      }
    }
    IASTAppendable cycles = F.ListAlloc(closingEdges.size());
    for (int c = closingEdges.size() - 1; c >= 0; c--) {
      int e = closingEdges.get(c);
      engine.checkTimeLimit();
      int u = view.source[e];
      int v = view.target[e];
      IASTAppendable cycle = F.ListAlloc();
      if (u != v) {
        List<Integer> up = pathToRoot(parent, u);
        List<Integer> vp = pathToRoot(parent, v);
        int lu = up.size();
        int lv = vp.size();
        // drop the common part above the nearest common ancestor
        while (lu > 1 && lv > 1 && up.get(lu - 2).equals(vp.get(lv - 2))) {
          lu--;
          lv--;
        }
        for (int i = 0; i < lv - 1; i++) {
          cycle.append(edge(view, vp.get(i), vp.get(i + 1)));
        }
        for (int i = lu - 2; i >= 0; i--) {
          cycle.append(edge(view, up.get(i + 1), up.get(i)));
        }
      }
      cycle.append(edge(view, u, v));
      cycles.append(cycle);
    }
    return cycles;
  }

  private static List<Integer> pathToRoot(int[] parent, int v) {
    List<Integer> path = new ArrayList<Integer>();
    path.add(v);
    while (parent[v] >= 0) {
      v = parent[v];
      path.add(v);
    }
    return path;
  }

  private static IExpr edge(GraphView view, int a, int b) {
    return F.UndirectedEdge(view.vertex(a), view.vertex(b));
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_INFINITY;
  }
}
