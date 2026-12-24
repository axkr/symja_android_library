package org.matheclipse.core.reduce;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * A relation over the reals in which the variable occurs inside of <code>Floor(u)</code> or
 * <code>Ceiling(u)</code> and also outside of it, like <code>Floor(x) &gt; x^2-3</code>. If only
 * finitely many integers <code>k</code> can be the value of <code>Floor(u)</code>, the relation is
 * reduced for each of them together with <code>k &lt;= u &lt; k+1</code>. Otherwise the relation may
 * hold in the whole interval for all but finitely many of them: <code>Floor(x)+2*x &gt; 3</code>
 * does for <code>k &gt;= 2</code>, that is <code>x &gt;= 2</code>, and <code>k == 1</code> is
 * reduced on its own.
 */
public final class FloorRelation {

  /** The limit in milliseconds for the values of the integer valued function. */
  private static final long VALUES_LIMIT = 4000L;

  /** The largest number of values. */
  private static final int MAX_VALUES = 64;

  private FloorRelation() {}

  /**
   * @param integers the reduction of a condition for an integer variable
   * @param reals the reduction of a condition for the variable <code>x</code>
   * @return {@link F#NIL} if the relation doesn't have this form or a step isn't decided
   */
  public static @AllowNIL IExpr reduce(IExpr expr, IExpr x, BiFunction<IExpr, IExpr, IExpr> integers,
      Function<IExpr, IExpr> reals, EvalEngine engine) {
    final Set<IExpr> kernels = new LinkedHashSet<IExpr>();
    final Set<IExpr> radicals = new LinkedHashSet<IExpr>();
    expr.isFree(t -> {
      if ((t.isAST(S.Floor, 2) || t.isAST(S.Ceiling, 2)) && !t.isFree(x, true)) {
        kernels.add(t);
      } else if (t.isSqrt() && !t.isFree(x, true)) {
        radicals.add(t);
      }
      return false;
    }, false);
    if (kernels.size() != 1 || radicals.size() > 1) {
      return F.NIL;
    }
    final IExpr kernel = kernels.iterator().next();
    final IExpr u = kernel.first();
    if (!u.isPolynomialOfMaxDegree(x, 1)) {
      return F.NIL;
    }
    final ISymbol k = F.Dummy("k");
    final IAST interval = kernel.isAST(S.Floor) //
        ? F.And(F.LessEqual(k, u), F.Less(u, F.Plus(k, F.C1)))
        : F.And(F.Less(F.Subtract(k, F.C1), u), F.LessEqual(u, k));
    final IExpr condition = F.And(F.subst(expr, kernel, k), interval);

    IExpr real = condition;
    IExpr variable = x;
    if (!radicals.isEmpty()) {
      // y == Sqrt(a*x+b) instead of x
      final IExpr radical = radicals.iterator().next();
      final IExpr a = engine.evaluate(F.D(radical.base(), x));
      if (!a.isRational() || a.isZero()) {
        return F.NIL;
      }
      final ISymbol y = F.Dummy("y");
      final IExpr b = F.subst(radical.base(), x, F.C0);
      final IExpr value =
          engine.evaluate(F.Expand(F.Divide(F.Subtract(F.Sqr(y), b), a)));
      real = F.And(F.GreaterEqual(y, F.C0), F.subst(F.subst(condition, radical, y), x, value));
      variable = y;
    }
    final IExpr possible =
        TimeLimits.evaluateOrNil(F.binaryAST2(S.Resolve, F.binaryAST2(S.Exists, variable, real),
            S.Reals), VALUES_LIMIT);
    if (possible.isNIL() || !possible.isFree(S.Resolve) || !possible.isFree(S.Exists)) {
      return F.NIL;
    }
    if (possible.isFalse()) {
      return S.False;
    }
    IExpr values = integers.apply(possible, k);
    if (values.isNIL()) {
      return F.NIL;
    }
    if (values.isFalse()) {
      return S.False;
    }
    IExpr whole = S.False;
    if (!isFinite(values, k)) {
      if (!radicals.isEmpty() || !isPolynomialCondition(F.subst(expr, kernel, k), x)) {
        return F.NIL;
      }
      final IExpr violated = TimeLimits.evaluateOrNil(F.binaryAST2(S.Resolve,
          F.binaryAST2(S.Exists, x, F.And(F.Not(F.subst(expr, kernel, k)), interval)), S.Reals),
          VALUES_LIMIT);
      if (violated.isNIL() || !violated.isFree(S.Resolve) || !violated.isFree(S.Exists)) {
        return F.NIL;
      }
      values = integers.apply(engine.evaluate(F.And(possible, violated)), k);
      if (values.isNIL() || !(values.isFalse() || isFinite(values, k))) {
        return F.NIL;
      }
      final IExpr wholeValues =
          integers.apply(engine.evaluate(F.And(possible, F.Not(violated))), k);
      if (wholeValues.isNIL()) {
        return F.NIL;
      }
      whole = inArgument(wholeValues, k, u, kernel.isAST(S.Floor));
      if (whole.isNIL()) {
        return F.NIL;
      }
      whole = engine.evaluate(whole);
      if (!whole.isTrue() && !whole.isFalse()) {
        whole = reals.apply(whole);
        if (whole.isNIL()) {
          return F.NIL;
        }
      }
      if (values.isFalse() || whole.isTrue()) {
        return whole;
      }
    }
    final IAST alternatives = values.isOr() ? (IAST) values : F.Or(values);
    final IASTAppendable result = F.OrAlloc(alternatives.argSize() + 1);
    if (!whole.isFalse()) {
      result.append(whole);
    }
    for (IExpr value : alternatives) {
      engine.checkTimeLimit();
      final IExpr reduced =
          reals.apply(engine.evaluate(F.subst(condition, k, value.second())));
      if (reduced.isNIL()) {
        return F.NIL;
      }
      if (!reduced.isFalse()) {
        result.append(reduced);
      }
    }
    return result.isEmpty() ? S.False : engine.evaluate(result);
  }

  /** Whether the reduced form is a disjunction of at most {@link #MAX_VALUES} values. */
  private static boolean isFinite(IExpr values, IExpr k) {
    final IAST alternatives = values.isOr() ? (IAST) values : F.Or(values);
    return alternatives.argSize() <= MAX_VALUES && alternatives.forAll(value -> value.isEqual()
        && value.first().equals(k) && value.second().isInteger());
  }

  private static boolean isPolynomialCondition(IExpr condition, IExpr x) {
    if (condition.isAnd() || condition.isOr() || condition.isNot()) {
      return ((IAST) condition).forAll(part -> isPolynomialCondition(part, x));
    }
    return condition.isAST2() && (condition.isComparatorFunction() || condition.isAST(S.Unequal))
        && condition.first().isPolynomial(x) && condition.second().isPolynomial(x);
  }

  /**
   * The condition for <code>u</code> which a condition for the integer <code>k</code>, the value of
   * <code>Floor(u)</code> or <code>Ceiling(u)</code>, is.
   *
   * @return {@link F#NIL} if a part of the condition isn't a comparison with an integer
   */
  private static @AllowNIL IExpr inArgument(IExpr values, IExpr k, IExpr u, boolean floor) {
    if (values.isTrue() || values.isFalse()) {
      return values;
    }
    if (values.isAnd() || values.isOr()) {
      final IAST junction = (IAST) values;
      final IASTAppendable result = junction.copyHead(junction.argSize());
      for (IExpr part : junction) {
        final IExpr replaced = inArgument(part, k, u, floor);
        if (replaced.isNIL()) {
          return F.NIL;
        }
        result.append(replaced);
      }
      return result;
    }
    if (values.isAST(S.Element, 3) && values.first().equals(k) && values.second() == S.Integers) {
      return S.True;
    }
    if (!values.isAST2() || !values.first().equals(k) || !values.second().isInteger()) {
      return F.NIL;
    }
    final IExpr n = values.second();
    if (values.isEqual()) {
      return F.And(atLeast(n, u, floor), F.Not(atLeast(F.Plus(n, F.C1), u, floor)));
    }
    if (values.isAST(S.GreaterEqual)) {
      return atLeast(n, u, floor);
    }
    if (values.isAST(S.Greater)) {
      return atLeast(F.Plus(n, F.C1), u, floor);
    }
    if (values.isAST(S.LessEqual)) {
      return F.Not(atLeast(F.Plus(n, F.C1), u, floor));
    }
    if (values.isAST(S.Less)) {
      return F.Not(atLeast(n, u, floor));
    }
    return F.NIL;
  }

  /** <code>Floor(u) &gt;= n</code> or <code>Ceiling(u) &gt;= n</code> */
  private static IExpr atLeast(IExpr n, IExpr u, boolean floor) {
    return floor ? F.GreaterEqual(u, n) : F.Greater(u, F.Subtract(n, F.C1));
  }
}
