package org.matheclipse.core.eval.util;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Polynomial functions of expressions like <code>f(x)</code> or <code>a(1)</code>, which stand for
 * variables: the function is evaluated with new symbols in the place of these expressions.
 */
public final class KernelVariables {

  private KernelVariables() {}

  /** Is <code>expr</code> an expression like <code>f(x)</code>, but no sum, product or power? */
  public static boolean isKernel(IExpr expr) {
    return expr.isAST() && !expr.isPlus() && !expr.isTimes() && !expr.isPower() && !expr.isList()
        && !expr.isNumericFunction() && !expr.isRuleAST();
  }

  /** Test if <code>variables</code> is a kernel or a list with at least one kernel. */
  public static boolean hasKernel(IExpr variables) {
    return variables.isList() ? ((IAST) variables).exists(x -> isKernel(x)) : isKernel(variables);
  }

  /**
   * Evaluate <code>ast</code> with new symbols instead of the kernels in <code>variables</code>.
   *
   * @return {@link F#NIL} if the function stays unevaluated
   */
  public static @AllowNIL IExpr evaluate(IAST ast, IAST variables, EvalEngine engine) {
    final IAST kernels = variables.select(x -> isKernel(x));
    final IAST symbols = kernels.map(x -> F.Dummy("k"));
    final IExpr substituted = F.subst(ast, x -> {
      final int position = kernels.indexOf(x);
      return position > 0 ? symbols.get(position) : F.NIL;
    });
    final IExpr result = engine.evaluate(substituted);
    if (result.head().equals(ast.head())) {
      return F.NIL;
    }
    return F.subst(result, x -> {
      final int position = symbols.indexOf(x);
      return position > 0 ? kernels.get(position) : F.NIL;
    });
  }
}
