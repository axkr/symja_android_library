package org.matheclipse.core.integrate;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;

/**
 * Antiderivatives of <code>c*x^m/(a+b*x^n)</code> for a large degree <code>n</code>. The elementary
 * form has a logarithm and an arctangent for every pair of roots of the denominator and its size
 * grows with <code>n</code>; the hypergeometric form has the same size for every <code>n</code>.
 */
public final class HighDegreeRational {

  /** The largest degree of a denominator with numeric coefficients which is split into factors. */
  private static final int MAX_SPLIT_DEGREE = 64;

  /** The largest degree of a denominator with symbolic coefficients which is split into factors. */
  private static final int MAX_SYMBOLIC_SPLIT_DEGREE = 20;

  private HighDegreeRational() {}

  /**
   * Integrate <code>c*x^m/(a+b*x^n)</code> with <code>c, a, b</code> free of <code>x</code> and
   * integers <code>m &gt;= 0, n &gt; 0</code> as
   *
   * <pre>
   * c*x^(m+1)/(a*(m+1)) * Hypergeometric2F1(1, (m+1)/n, 1+(m+1)/n, -b*x^n/a)
   * </pre>
   *
   * @return {@link F#NIL} if the integrand has another form, or if the degree of the denominator is
   *         small after the substitution of <code>x^GCD(m+1,n)</code>
   */
  public static @AllowNIL IExpr integrate(IExpr integrand, IExpr x, EvalEngine engine) {
    IAST factors = integrand.isTimes() ? (IAST) integrand : F.Times(integrand);
    IExpr denominator = F.NIL;
    IInteger m = F.C0;
    IExpr coefficient = F.C1;
    for (IExpr factor : factors) {
      if (factor.isFree(x)) {
        coefficient = engine.evaluate(F.Times(coefficient, factor));
      } else if (factor.isPower() && factor.exponent().isMinusOne() && factor.base().isPlus2()
          && denominator.isNIL()) {
        denominator = factor.base();
      } else {
        IInteger exponent = powerOf(factor, x);
        if (exponent == null) {
          return F.NIL;
        }
        m = m.add(exponent);
      }
    }
    if (denominator.isNIL()) {
      return F.NIL;
    }
    IExpr a = denominator.first();
    IExpr term = denominator.second();
    if (!a.isFree(x)) {
      a = term;
      term = denominator.first();
    }
    if (!a.isFree(x)) {
      return F.NIL;
    }
    IInteger n = null;
    IExpr b = F.C1;
    for (IExpr factor : term.isTimes() ? (IAST) term : F.Times(term)) {
      if (factor.isFree(x)) {
        b = engine.evaluate(F.Times(b, factor));
      } else if (n == null) {
        n = powerOf(factor, x);
        if (n == null) {
          return F.NIL;
        }
      } else {
        return F.NIL;
      }
    }
    if (n == null) {
      return F.NIL;
    }
    final IInteger next = m.add(F.C1);
    final IRational ratio = F.QQ(next, n);
    final int limit = a.isNumericFunction(true) && b.isNumericFunction(true) ? MAX_SPLIT_DEGREE
        : MAX_SYMBOLIC_SPLIT_DEGREE;
    if (ratio.denominator().isLE(F.ZZ(limit))) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(coefficient, F.Power(a, F.CN1), F.QQ(F.C1, next),
        F.Power(x, next), F.Hypergeometric2F1(F.C1, ratio, ratio.add(F.C1),
            F.Times(F.CN1, b, F.Power(x, n), F.Power(a, F.CN1)))));
  }

  /** The exponent of a positive integer power of <code>x</code> or <code>null</code>. */
  private static IInteger powerOf(IExpr factor, IExpr x) {
    if (factor.equals(x)) {
      return F.C1;
    }
    return factor.isPower() && factor.base().equals(x) && factor.exponent().isInteger()
        && factor.exponent().isPositive() ? (IInteger) factor.exponent() : null;
  }
}
