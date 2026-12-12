package org.matheclipse.graphtheory.reflection;

import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.graphtheory.eval.GraphConstruct;
import org.matheclipse.graphtheory.eval.GraphUtil;

/**
 * <code>IncidenceGraph(m)</code> - the graph whose incidence matrix is <code>m</code>, a row for
 * each vertex and a column for each edge; <code>IncidenceGraph({v1, v2, ...}, m)</code> with these
 * vertices. A column with two entries <code>1</code> is an undirected edge, with <code>-1</code>
 * and <code>1</code> an edge from the vertex of <code>-1</code> to the vertex of <code>1</code>,
 * with a single <code>2</code> an undirected and with a single <code>-2</code> a directed
 * self-loop. The edges are listed in column order, the directed edges first and the self-loops
 * after the other edges of their kind.
 */
public class IncidenceGraph extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    IAST[] arguments = GraphConstruct.verticesMatrixOptions(ast);
    if (arguments == null) {
      return F.NIL;
    }
    IAST vertices = arguments[0];
    IAST matrix = arguments[1];
    int m = matrix.arg1().argSize();
    GraphUtil.checkGraphSize(vertices.argSize(), m);
    // directed edges, directed self-loops, undirected edges, undirected self-loops
    IASTAppendable[] kinds = new IASTAppendable[4];
    for (int k = 0; k < kinds.length; k++) {
      kinds[k] = F.ListAlloc();
    }
    for (int j = 1; j <= m; j++) {
      IExpr edge = columnEdge(matrix, j, vertices);
      if (edge.isNIL()) {
        return F.NIL;
      }
      int kind = (edge.isAST(S.DirectedEdge) ? 0 : 2) + (edge.first().equals(edge.second()) ? 1 : 0);
      kinds[kind].append(edge);
    }
    IASTAppendable edges = F.ListAlloc(m);
    for (IASTAppendable kind : kinds) {
      edges.appendArgs(kind);
    }
    return GraphConstruct.graph(vertices, edges, arguments[2], engine);
  }

  /** The edge of column <code>j</code>, {@link F#NIL} if the column is no edge. */
  private static IExpr columnEdge(IAST matrix, int j, IAST vertices) {
    int first = -1;
    int second = -1;
    int firstValue = 0;
    int secondValue = 0;
    for (int i = 1; i < matrix.size(); i++) {
      IExpr entry = matrix.get(i).getAt(j);
      if (!entry.isInteger()) {
        return F.NIL;
      }
      int value = entry.toIntDefault(Integer.MIN_VALUE);
      if (value == 0) {
        continue;
      }
      if (first < 0) {
        first = i;
        firstValue = value;
      } else if (second < 0) {
        second = i;
        secondValue = value;
      } else {
        return F.NIL;
      }
    }
    if (first < 0) {
      return F.NIL;
    }
    IExpr a = vertices.get(first);
    if (second < 0) {
      if (firstValue == 2) {
        return F.UndirectedEdge(a, a);
      }
      return firstValue == -2 ? F.DirectedEdge(a, a) : F.NIL;
    }
    IExpr b = vertices.get(second);
    if (firstValue == 1 && secondValue == 1) {
      return F.UndirectedEdge(a, b);
    }
    if (firstValue == -1 && secondValue == 1) {
      return F.DirectedEdge(a, b);
    }
    if (firstValue == 1 && secondValue == -1) {
      return F.DirectedEdge(b, a);
    }
    return F.NIL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_INFINITY;
  }
}
