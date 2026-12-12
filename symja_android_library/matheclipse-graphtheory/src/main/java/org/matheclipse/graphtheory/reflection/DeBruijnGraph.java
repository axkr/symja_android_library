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
 * <code>DeBruijnGraph(m, n)</code> - the <code>n</code>-dimensional De Bruijn graph of
 * <code>m</code> symbols. Vertex <code>v</code> stands for the word of the <code>n</code> base
 * <code>m</code> digits of <code>v-1</code>; an edge leads from each word to the <code>m</code>
 * words which drop its first digit and append another one.
 */
public class DeBruijnGraph extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    int m = ast.arg1().toIntDefault();
    int n = ast.arg2().toIntDefault();
    IAST options = GraphConstruct.trailingOptions(ast, 3);
    if (m < 1 || n < 1 || options.isNIL()) {
      return F.NIL;
    }
    double count = Math.pow(m, n);
    GraphUtil.checkGraphSize((long) Math.min(count, Long.MAX_VALUE),
        (long) Math.min(count * m, Long.MAX_VALUE));
    int size = (int) count;
    int shift = size / m;
    IASTAppendable vertices = F.ListAlloc(size);
    IASTAppendable edges = F.ListAlloc(size * m);
    for (int v = 0; v < size; v++) {
      vertices.append(F.ZZ(v + 1));
      int base = (v % shift) * m;
      for (int c = 0; c < m; c++) {
        edges.append(F.DirectedEdge(F.ZZ(v + 1), F.ZZ(base + c + 1)));
      }
    }
    return GraphConstruct.graph(vertices, edges, options, engine);
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_INFINITY;
  }
}
