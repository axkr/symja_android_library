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
 * <code>RelationGraph(f, {v1, v2, ...})</code> - the graph with an edge from <code>vi</code> to
 * <code>vj</code> where <code>f(vi, vj)</code> is <code>True</code>. A symmetric relation gives an
 * undirected graph, any other a directed one.
 */
public class RelationGraph extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (!ast.arg2().isList()) {
      return F.NIL;
    }
    IAST options = GraphConstruct.trailingOptions(ast, 3);
    if (options.isNIL()) {
      return F.NIL;
    }
    java.util.Set<IExpr> distinct = new java.util.LinkedHashSet<IExpr>();
    ((IAST) ast.arg2()).forEach(x -> distinct.add(x));
    IAST vertices = F.mapSet(distinct, x -> x);
    IExpr f = ast.arg1();
    int n = vertices.argSize();
    GraphUtil.checkGraphSize(n, (long) n * n);
    boolean[][] related = new boolean[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        engine.checkTimeLimit();
        related[i][j] = engine.evaluate(F.binaryAST2(f, vertices.get(i + 1), vertices.get(j + 1)))
            .isTrue();
      }
    }
    boolean symmetric = true;
    for (int i = 0; i < n && symmetric; i++) {
      for (int j = i + 1; j < n; j++) {
        if (related[i][j] != related[j][i]) {
          symmetric = false;
          break;
        }
      }
    }
    IASTAppendable edges = F.ListAlloc();
    for (int i = 0; i < n; i++) {
      for (int j = symmetric ? i : 0; j < n; j++) {
        if (related[i][j]) {
          IExpr a = vertices.get(i + 1);
          IExpr b = vertices.get(j + 1);
          edges.append(symmetric ? F.UndirectedEdge(a, b) : F.DirectedEdge(a, b));
        }
      }
    }
    return GraphConstruct.graph(vertices, edges, options, engine);
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_INFINITY;
  }
}
