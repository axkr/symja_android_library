package org.matheclipse.core.reflection.system;

import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.reduce.CylindricalAlgebraicDecomposition;

/**
 *
 *
 * <pre>
 * CylindricalDecomposition(formula, {x1, x2, ...})
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * gives the real solutions of the formula of polynomial equations and inequalities as a formula in
 * which <code>x1</code> has constant bounds, <code>x2</code> bounds in <code>x1</code> and so on.
 *
 * </blockquote>
 *
 * <h3>Examples</h3>
 *
 * <pre>
 * &gt;&gt; CylindricalDecomposition(x^2 + y^2 &lt; 1, {x, y})
 * -1&lt;x&lt;1&amp;&amp;-Sqrt(1-x^2)&lt;y&lt;Sqrt(1-x^2)
 * </pre>
 */
public class CylindricalDecomposition extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(IAST ast, EvalEngine engine) {
    if (ast.isAST3()) {
      // `1` is not a valid CylindricalDecomposition output specification.
      return Errors.printMessage(S.CylindricalDecomposition, "cadop", F.List(ast.arg3()), engine);
    }
    IExpr variables = ast.arg2().isList() ? ast.arg2() : F.List(ast.arg2());
    if (variables.argSize() == 0 || !((IAST) variables).forAll(x -> x.isVariable())) {
      return F.NIL;
    }
    IExpr statement = ast.arg1().isList() ? ((IAST) ast.arg1()).setAtCopy(0, S.And) : ast.arg1();
    IExpr result = F.NIL;
    if (isPolynomialFormula(statement, (IAST) variables)) {
      // the variables of the decomposition are real
      statement = engine.evaluate(statement
          .replaceAll(x -> x.isAST(S.Element, 3) && x.second() == S.Reals ? S.True : F.NIL)
          .orElse(statement));
    } else {
      statement = F.NIL;
    }
    if (statement.isTrue() || statement.isFalse()) {
      return statement;
    }
    if (statement.isPresent()
        && new VariablesSet(statement).getVarList().forAll(((IAST) variables)::contains)) {
      result = CylindricalAlgebraicDecomposition.reduce(statement, (IAST) variables, engine);
      if (result.isNIL()) {
        result = engine.evaluate(F.ternaryAST3(S.Reduce, statement, variables, S.Reals));
      }
    }
    if (result.isNIL() || result.isAST(S.Reduce)) {
      // `1` is not a logical formula consisting of polynomial equations and inequalities in `2`
      // with rational number coefficients.
      return Errors.printMessage(S.CylindricalDecomposition, "nrtpi",
          F.List(ast.arg1(), ast.arg2()), engine);
    }
    return result;
  }

  /**
   * Whether <code>formula</code> is a logical combination of equations and inequalities of
   * algebraic expressions in <code>variables</code> with exact coefficients: polynomials, rational
   * functions, radicals and absolute values.
   */
  private static boolean isPolynomialFormula(IExpr formula, IAST variables) {
    if (formula.isTrue() || formula.isFalse()) {
      return true;
    }
    if (formula.isAST(S.And) || formula.isAST(S.Or) || formula.isAST(S.Not)
        || formula.isAST(S.Implies) || formula.isAST(S.Xor) || formula.isAST(S.Nand)
        || formula.isAST(S.Nor) || formula.isAST(S.Equivalent)) {
      return ((IAST) formula).forAll(x -> isPolynomialFormula(x, variables));
    }
    if (formula.isAST(S.Element, 3)) {
      return formula.second() == S.Reals && isExactAlgebraic(formula.first(), variables)
          && formula.first().isFree(x -> x.isComplex() || x.isComplexNumeric(), false);
    }
    if (formula.isAST(S.Inequality)) {
      IAST inequality = (IAST) formula;
      for (int i = 1; i < inequality.size(); i += 2) {
        if (!isExactAlgebraic(inequality.get(i), variables)) {
          return false;
        }
      }
      return true;
    }
    if (formula.isComparatorFunction() && formula.argSize() >= 2) {
      return ((IAST) formula).forAll(x -> isExactAlgebraic(x, variables));
    }
    return false;
  }

  /**
   * Whether <code>expr</code> is built from the variables and exact constants with sums, products,
   * rational powers and absolute values.
   */
  private static boolean isExactAlgebraic(IExpr expr, IAST variables) {
    if (expr.isFree(x -> variables.contains(x), false)) {
      return expr.isFree(x -> x.isInexactNumber(), false);
    }
    if (variables.contains(expr)) {
      return true;
    }
    if (expr.isPlus() || expr.isTimes()) {
      return ((IAST) expr).forAll(x -> isExactAlgebraic(x, variables));
    }
    if (expr.isPower()) {
      return expr.exponent().isRational() && isExactAlgebraic(expr.base(), variables);
    }
    if (expr.isAbs()) {
      return isExactAlgebraic(expr.first(), variables);
    }
    return false;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_3;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }
}
