package org.matheclipse.core.reduce;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Helpers of the reductions of one polynomial equation in two integer variables, possibly with
 * relations of the variables: <code>x^3+y^3==9 &amp;&amp; x&gt;0</code>.
 */
public final class IntegerEquation {

  private IntegerEquation() {}

  /**
   * Split a formula into its equation and the conjunction of the relations of the variables.
   *
   * @return <code>{equation, conditions}</code>, or <code>null</code> for another formula
   */
  public static IExpr[] equationAndConditions(IExpr formula, IAST vars) {
    IExpr equation = F.NIL;
    IASTAppendable conditions = F.AndAlloc(2);
    IAST parts = formula.isAnd() ? (IAST) formula : F.And(formula);
    for (IExpr part : parts) {
      if (part.isEqual() && equation.isNIL()) {
        equation = part;
      } else if (part.isComparatorFunction() && !part.isEqual()
          && new VariablesSet(part).toSet().stream().allMatch(v -> vars.contains(v))) {
        conditions.append(part);
      } else {
        return null;
      }
    }
    return equation.isNIL() ? null : new IExpr[] {equation, conditions};
  }

  /**
   * <code>lhs-rhs</code> of the equation, multiplied by the common denominator of its coefficients,
   * so that they are integers.
   *
   * @return {@link F#NIL} if it isn't a polynomial in the variables with rational coefficients
   */
  @AllowNIL
  public static IExpr integerPolynomial(IExpr equation, IAST vars, EvalEngine engine) {
    IExpr polynomial = engine.evaluate(F.Expand(F.Subtract(equation.first(), equation.second())));
    if (!polynomial.isPolynomial(vars)) {
      return F.NIL;
    }
    IExpr denominator = engine.evaluate(F.Denominator(F.Together(polynomial)));
    if (!denominator.isInteger() || !denominator.isPositive()) {
      return F.NIL;
    }
    if (!denominator.isOne()) {
      polynomial = engine.evaluate(F.Expand(F.Times(denominator, polynomial)));
    }
    if (!polynomial.isFree(t -> t.isNumber() && !t.isInteger(), true)) {
      return F.NIL;
    }
    return polynomial;
  }

  /**
   * The disjunction of integer points <code>x==a &amp;&amp; y==b</code>, ordered by <code>a</code> and
   * then <code>b</code>; <code>False</code> for none.
   */
  public static IExpr orderedPoints(Collection<IExpr> points) {
    if (points.isEmpty()) {
      return S.False;
    }
    List<IExpr> sorted = new ArrayList<IExpr>(points);
    sorted.sort((left, right) -> {
      int first = left.first().second().compareTo(right.first().second());
      return first != 0 ? first : left.second().second().compareTo(right.second().second());
    });
    IASTAppendable or = F.OrAlloc(sorted.size());
    or.appendAll(sorted);
    return or.oneIdentity1();
  }
}
