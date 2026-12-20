package org.matheclipse.core.optimization;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/** The variables of <code>Minimize</code>, <code>NMinimize</code> and the related functions. */
public final class OptimizationVariables {

  private OptimizationVariables() {}

  /**
   * Print the message <code>head::ivar</code> for the first of the <code>variables</code> which
   * can't be one.
   *
   * @param variables a variable or a list of variables
   * @param numeric see {@link #isVariable(IExpr, boolean)}
   * @return <code>true</code> if a variable is invalid
   */
  public static boolean isInvalid(ISymbol head, IExpr variables, boolean numeric,
      EvalEngine engine) {
    if (variables.isList()) {
      final IAST list = (IAST) variables;
      for (int i = 1; i < list.size(); i++) {
        if (isInvalidVariable(head, list.get(i), numeric, engine)) {
          return true;
        }
      }
      return false;
    }
    return isInvalidVariable(head, variables, numeric, engine);
  }

  /**
   * Optimize with symbols in place of variables which are function calls like <code>x(1)</code>:
   * the methods for symbols are used, and the messages of other functions about such a variable
   * don't appear.
   *
   * @param ast the call <code>head(problem, variables, ...)</code>
   * @param optimize evaluates the call
   * @return {@link F#NIL} if all the variables are symbols
   */
  public static @AllowNIL IExpr optimizeWithSymbols(IAST ast, Function<IAST, IExpr> optimize) {
    final Map<IExpr, IExpr> symbols = new HashMap<>();
    final Map<IExpr, IExpr> variables = new HashMap<>();
    for (IExpr spec : ast.arg2().makeList()) {
      final IExpr variable = spec.isList() && spec.argSize() > 1 ? spec.first() : spec;
      if (variable.isAST() && !variable.isList() && !variable.isAST(S.Element)
          && !symbols.containsKey(variable)) {
        final IExpr symbol = F.Dummy("v" + (symbols.size() + 1) + "$");
        symbols.put(variable, symbol);
        variables.put(symbol, variable);
      }
    }
    if (symbols.isEmpty()) {
      return F.NIL;
    }
    final IExpr result =
        optimize.apply((IAST) ast.replaceAll(x -> symbols.getOrDefault(x, F.NIL)).orElse(ast));
    return result.isPresent() //
        ? result.replaceAll(x -> variables.getOrDefault(x, F.NIL)).orElse(result) //
        : ast;
  }

  private static boolean isInvalidVariable(ISymbol head, IExpr variable, boolean numeric,
      EvalEngine engine) {
    if (isVariable(variable, numeric)) {
      return false;
    }
    // `1` is not a valid variable.
    Errors.printMessage(head, "ivar", F.list(variable), engine);
    return true;
  }

  /**
   * Test if a function can be optimized in <code>expr</code>: a symbol or a function call like
   * <code>x(1)</code> or <code>Subscript(x,1)</code>, but no number, string or infinity and no sum,
   * product, power, relation, logical expression, rule or list.
   *
   * @param numeric <code>true</code> for a numerical search, which takes no call of a numeric
   *        function like <code>Sin(x)</code> and no <code>Interval</code> either
   */
  public static boolean isVariable(IExpr expr, boolean numeric) {
    if (expr.isNumber() || expr.isString() || expr.isDirectedInfinity() || expr.isIndeterminate()
        || expr.isNumericFunction(true)) {
      return false;
    }
    if (!expr.isAST() || !expr.head().isSymbol()) {
      return true;
    }
    final ISymbol head = (ISymbol) expr.head();
    switch (head.ordinal()) {
      case ID.Plus:
      case ID.Times:
      case ID.Power:
      case ID.Not:
      case ID.And:
      case ID.Or:
      case ID.Xor:
      case ID.Nand:
      case ID.Nor:
      case ID.Implies:
      case ID.Equivalent:
      case ID.Equal:
      case ID.Unequal:
      case ID.Less:
      case ID.LessEqual:
      case ID.Greater:
      case ID.GreaterEqual:
      case ID.Inequality:
      case ID.Rule:
      case ID.RuleDelayed:
      case ID.List:
        return false;
      case ID.Interval:
        return !numeric;
      default:
        return !numeric || !head.hasNumericFunctionAttribute();
    }
  }
}
