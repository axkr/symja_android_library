package org.matheclipse.graphtheory.reflection;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.graphtheory.expression.data.GraphExpr;

/**
 * <code>PlanarGraph({e1, e2, ...})</code>, <code>PlanarGraph({v1, v2, ...}, {e1, e2, ...})</code>,
 * <code>PlanarGraph(g)</code> - the planar graph with these edges, drawn with straight edges which
 * don't cross (<code>GraphLayout -&gt; "TutteEmbedding"</code>, which replaces the layout of
 * <code>g</code>; a <code>GraphLayout</code> option given to <code>PlanarGraph</code> wins). A graph
 * which isn't planar prints the message <code>PlanarGraph::nplanar</code> and stays unevaluated.
 */
public class PlanarGraph extends AbstractFunctionEvaluator {

  @Override
  public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr graph = ast.arg1() instanceof GraphExpr ? ast.arg1()
        : engine.evaluate(ast.setAtCopy(0, S.Graph));
    if (!(graph instanceof GraphExpr)) {
      return F.NIL;
    }
    GraphExpr<?> gex = (GraphExpr<?>) graph;
    if (!engine.evaluate(F.unaryAST1(S.PlanarGraphQ, gex)).isTrue()) {
      return Errors.printMessage(S.PlanarGraph, "nplanar", F.list(gex), engine);
    }
    IASTAppendable options = gex.options().copyAppendable();
    if (ast.arg1() instanceof GraphExpr) {
      // the planar layout replaces the layout of g
      int layout = options.indexOf(x -> x.isRuleAST() && x.first() == S.GraphLayout);
      if (layout > 0) {
        options.remove(layout);
      }
      // PlanarGraph(g, opts): the options of g, a new value replacing the old one
      for (int i = 2; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        IAST rules = arg.isRuleAST() ? F.list(arg) : arg.isList() ? (IAST) arg : F.NIL;
        if (rules.isNIL() || !rules.forAll(x -> x.isRuleAST())) {
          return F.NIL;
        }
        for (IExpr rule : rules) {
          int position = options.indexOf(x -> x.first().equals(rule.first()));
          if (position > 0) {
            options.set(position, rule);
          } else {
            options.append(rule);
          }
        }
      }
    }
    if (!options.exists(x -> x.isRuleAST() && x.first() == S.GraphLayout)) {
      options.append(F.Rule(S.GraphLayout, F.stringx("TutteEmbedding")));
    }
    GraphExpr<?> result = (GraphExpr<?>) gex.copy();
    result.setOptions(options);
    return result;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_INFINITY;
  }
}
