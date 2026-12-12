package org.matheclipse.graphtheory.reflection;

import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.graphtheory.eval.GraphConstruct;
import org.matheclipse.graphtheory.eval.GraphUtil;

/**
 * <code>KirchhoffGraph(k)</code> - the graph whose Kirchhoff matrix is <code>k</code>;
 * <code>KirchhoffGraph({v1, v2, ...}, k)</code> with these vertices. A negative entry outside the
 * diagonal is an edge. A symmetric matrix gives an undirected graph, any other a directed one with
 * an edge from the vertex of the row to the vertex of the column.
 */
public class KirchhoffGraph extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    IAST[] arguments = GraphConstruct.verticesMatrixOptions(ast);
    if (arguments == null) {
      return F.NIL;
    }
    IAST vertices = arguments[0];
    IAST matrix = arguments[1];
    int n = vertices.argSize();
    if (matrix.arg1().argSize() != n) {
      return F.NIL;
    }
    boolean[][] edge = new boolean[n][n];
    boolean symmetric = true;
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        if (i == j) {
          continue;
        }
        IExpr entry = matrix.getAt(i + 1).getAt(j + 1);
        if (!entry.isInteger() || entry.isPositive()) {
          return F.NIL;
        }
        edge[i][j] = entry.isNegative();
      }
    }
    for (int i = 0; i < n && symmetric; i++) {
      for (int j = i + 1; j < n; j++) {
        if (edge[i][j] != edge[j][i]
            || !matrix.getAt(i + 1).getAt(j + 1).equals(matrix.getAt(j + 1).getAt(i + 1))) {
          symmetric = false;
          break;
        }
      }
    }
    GraphUtil.checkGraphSize(n, (long) n * n);
    IASTAppendable edges = F.ListAlloc();
    for (int i = 0; i < n; i++) {
      for (int j = symmetric ? i + 1 : 0; j < n; j++) {
        if (edge[i][j]) {
          IExpr a = vertices.get(i + 1);
          IExpr b = vertices.get(j + 1);
          edges.append(symmetric ? F.UndirectedEdge(a, b) : F.DirectedEdge(a, b));
        }
      }
    }
    return GraphConstruct.graph(vertices, edges, arguments[2], engine);
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_INFINITY;
  }
}
