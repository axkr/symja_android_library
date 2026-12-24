package org.matheclipse.graphtheory.reflection;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.graphtheory.eval.GraphUtil;
import org.matheclipse.graphtheory.expression.data.GraphExpr;
import org.matheclipse.graphtheory.graphics.GraphGraphics;

/**
 * <code>CirculantGraph(n, j)</code> - the circulant graph on <code>n</code> vertices in which each
 * vertex <code>i</code> is joined to <code>i+j</code> and <code>i-j (mod n)</code>;
 * <code>CirculantGraph(n, {j1, j2, ...})</code> joins it to <code>i+-j1, i+-j2, ...</code>.
 * The graph is undirected, also with the option <code>DirectedEdges->True</code>.
 */
public class CirculantGraph extends AbstractFunctionOptionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine, IAST originalAST) {
    int n = ast.arg1().toIntDefault();
    if (n <= 0) {
      return F.NIL;
    }
    IAST jumps = ast.arg2().isList() ? (IAST) ast.arg2() : F.list(ast.arg2());
    List<int[]> pairs = new ArrayList<int[]>();
    for (IExpr jump : jumps) {
      int j = jump.toIntDefault();
      if (j < 0) {
        return F.NIL;
      }
      for (int i = 1; i <= n; i++) {
        pairs.add(new int[] {i, (i - 1 + j) % n + 1});
      }
    }
    GraphUtil.checkGraphSize(n, pairs.size());
    options[GraphGraphics.X_DIRECTED_EDGES] = S.False;
    return GraphExpr.newInstance(GraphUtil.sortedPairGraph(n, pairs).toData(),
        GraphGraphics.createOptionsList(options));
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_2;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, GraphGraphics.defaultGraphOptionKeys(),
        GraphGraphics.defaultGraphOptionValues());
  }
}
