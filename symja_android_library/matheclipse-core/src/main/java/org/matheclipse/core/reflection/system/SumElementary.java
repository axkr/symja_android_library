package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Sums with an elementary antidifference which isn't hypergeometric: circular and hyperbolic
 * functions of a linear argument, logarithms, differences <code>g(k+s)-g(k)</code> of an arbitrary
 * function, and the PolyGamma functions of a rational summand without bounds.
 */
final class SumElementary {

  private SumElementary() {}

  /** Largest shift between the two parts of a telescoping summand. */
  private static final int MAX_SHIFT = 8;

  /**
   * <code>Sum(term, {k, from, to})</code> with a finite upper bound <code>to</code>.
   *
   * @return {@link F#NIL} if the summand has another form
   */
  static @AllowNIL IExpr definite(IExpr term, ISymbol k, IExpr from, IExpr to, EvalEngine engine) {
    IExpr trig = trigSum(term, k, from, to, engine);
    return trig.isPresent() ? trig : logSum(term, k, from, to, engine);
  }

  /**
   * An antidifference <code>s(k)</code> of <code>term</code>:
   * <code>s(k+1)-s(k) == term</code>.
   *
   * @return {@link F#NIL} if the summand has another form
   */
  static @AllowNIL IExpr indefinite(IExpr term, ISymbol k, EvalEngine engine) {
    IExpr trig = trigSum(term, k, F.NIL, F.NIL, engine);
    return trig.isPresent() ? trig : rationalAntidifference(term, k, engine);
  }

  private static boolean isTrig(IExpr x) {
    return x.isAST1() && (x.head() == S.Sin || x.head() == S.Cos || x.head() == S.Sinh
        || x.head() == S.Cosh);
  }

  /**
   * Sum the terms <code>c*f(a*k+b)</code> with <code>f</code> one of <code>Sin, Cos, Sinh,
   * Cosh</code>, after powers and products of them are written as such sums. Without bounds the
   * antidifference is returned.
   */
  private static @AllowNIL IExpr trigSum(IExpr term, ISymbol k, IExpr from, IExpr to,
      EvalEngine engine) {
    if (term.isFree(x -> isTrig(x) && !x.isFree(k, true), true)
        || !F.subst(term, x -> isTrig(x) ? F.C1 : F.NIL).isFree(k, true)) {
      return F.NIL;
    }
    IExpr reduced =
        isTrig(term) ? term : engine.evaluate(F.Expand(F.TrigReduce(term)));
    IASTAppendable result = F.PlusAlloc(4);
    for (IExpr part : reduced.makeAST(S.Plus)) {
      IASTAppendable coefficient = F.TimesAlloc(4);
      IExpr function = F.NIL;
      for (IExpr factor : part.makeAST(S.Times)) {
        if (factor.isFree(k, true)) {
          coefficient.append(factor);
        } else if (isTrig(factor) && function.isNIL()) {
          function = factor;
        } else {
          return F.NIL;
        }
      }
      IExpr sum = function.isNIL() ? (from.isNIL() ? k : termCount(from, to))
          : linearTrigSum((IAST) function, k, from, to, engine);
      if (sum.isNIL()) {
        return F.NIL;
      }
      coefficient.append(sum);
      result.append(coefficient);
    }
    return engine.evaluate(result.oneIdentity0());
  }

  private static IExpr termCount(IExpr from, IExpr to) {
    return F.Plus(to, F.Negate(from), F.C1);
  }

  /**
   * With <code>u = a*k+b</code> the sum of <code>Sin(u)</code> for <code>k</code> from
   * <code>m</code> to <code>n</code> is
   * <code>Csc(a/2)*Sin(a*(n-m+1)/2)*Sin((a*(m+n)+2*b)/2)</code>; the other functions have the same
   * form.
   */
  private static @AllowNIL IExpr linearTrigSum(IAST function, ISymbol k, IExpr from, IExpr to,
      EvalEngine engine) {
    final IExpr argument = engine.evaluate(F.Expand(function.arg1()));
    if (!argument.isPolynomial(k) || !engine.evaluate(F.Exponent(argument, k)).isOne()) {
      return F.NIL;
    }
    final IExpr a = engine.evaluate(F.Coefficient(argument, k, F.C1));
    final IExpr b = engine.evaluate(F.Coefficient(argument, k, F.C0));
    final boolean circular = function.head() == S.Sin || function.head() == S.Cos;
    final IExpr half = engine.evaluate(F.Times(F.C1D2, a));
    final IExpr sine = engine.evaluate(circular ? F.Sin(half) : F.Sinh(half));
    if (sine.isZero() || sine.isPossibleZero(true)) {
      // the terms are all the same, for a multiple of 2*Pi
      return from.isPresent() ? F.Times(termCount(from, to), F.unaryAST1(function.head(), b))
          : F.Times(k, F.unaryAST1(function.head(), b));
    }
    final IExpr factor = circular ? F.Csc(half) : F.Csch(half);
    if (from.isPresent()) {
      IExpr width = engine.evaluate(F.Factor(F.Times(half, termCount(from, to))));
      IExpr center = engine
          .evaluate(F.Factor(F.Plus(F.Times(half, F.Plus(from, to)), b)));
      return F.Times(factor, circular ? F.Sin(width) : F.Sinh(width),
          F.unaryAST1(function.head(), center));
    }
    IExpr shifted = engine.evaluate(F.Expand(F.Subtract(argument, half)));
    final IExpr antidifference;
    if (function.head() == S.Sin) {
      antidifference = F.Negate(F.Cos(shifted));
    } else if (function.head() == S.Cos) {
      antidifference = F.Sin(shifted);
    } else if (function.head() == S.Sinh) {
      antidifference = F.Cosh(shifted);
    } else {
      antidifference = F.Sinh(shifted);
    }
    return F.Times(F.C1D2, factor, antidifference);
  }

  /** The sum of <code>Log(k+c)</code> over positive arguments is the logarithm of their product. */
  private static @AllowNIL IExpr logSum(IExpr term, ISymbol k, IExpr from, IExpr to,
      EvalEngine engine) {
    if (!term.isLog() || term.argSize() != 1 || !from.isInteger()) {
      return F.NIL;
    }
    if (!term.first().isPolynomial(k)) {
      return logQuotientSum(term.first(), k, (IInteger) from, to, engine);
    }
    IExpr shift = engine.evaluate(F.Subtract(term.first(), k));
    if (!shift.isRational()) {
      return F.NIL;
    }
    IExpr first = engine.evaluate(F.Plus(from, shift));
    return first.isPositive()
        ? engine.evaluate(F.Log(F.Pochhammer(first, termCount(from, to))))
        : F.NIL;
  }

  /**
   * The logarithms of a quotient of linear factors <code>k+c</code> which are positive from the
   * first term on: the logarithm of the product, if that has a closed form.
   */
  private static @AllowNIL IExpr logQuotientSum(IExpr quotient, ISymbol k, IInteger from, IExpr to,
      EvalEngine engine) {
    final IExpr factored = engine.evaluate(F.Factor(quotient));
    for (IExpr factor : factored.makeAST(S.Times)) {
      final IExpr base = factor.isPower() && factor.exponent().isInteger() ? factor.base() : factor;
      if (base.isFree(k, true)) {
        if (!factor.isPositiveResult()) {
          return F.NIL;
        }
        continue;
      }
      final IExpr slope = engine.evaluate(F.D(base, k));
      if (!slope.isRational() || !slope.isPositive()
          || !engine.evaluate(F.subst(base, k, from)).isPositive()) {
        return F.NIL;
      }
    }
    final IExpr product = engine.evaluate(F.Product(factored, F.list(k, from, to)));
    return product.isFree(S.Product, true) && product.isFree(k, true)
        ? engine.evaluate(F.Log(product))
        : F.NIL;
  }

  /**
   * A summand of two parts <code>g(k)-g(k+s)</code>: only the first and the last <code>s</code>
   * values of <code>g</code> remain.
   *
   * @param to a finite bound or <code>Infinity</code>, where <code>g</code> needs a finite limit
   */
  static @AllowNIL IExpr telescopingSum(IAST plus, ISymbol k, IExpr from, IExpr to,
      EvalEngine engine) {
    if (!plus.isAST2() || to.isNegativeInfinity() || !from.isFree(x -> x.isInfinity(), true)) {
      return F.NIL;
    }
    for (int i = 1; i <= 2; i++) {
      final IExpr g = plus.get(i);
      final IExpr other = engine.evaluate(F.Negate(plus.get(3 - i)));
      if (g.isFree(k, true)) {
        return F.NIL;
      }
      for (int s = 1; s <= MAX_SHIFT; s++) {
        IExpr shifted = engine.evaluate(F.subst(g, k, F.Plus(k, F.ZZ(s))));
        if (!shifted.equals(other)
            && !engine.evaluate(F.Expand(F.Subtract(shifted, other))).isZero()) {
          continue;
        }
        IASTAppendable result = F.PlusAlloc(2 * s);
        IExpr limit = F.NIL;
        if (to.isInfinity()) {
          limit = engine.evaluate(F.Limit(g, F.Rule(k, F.CInfinity)));
          if (!limit.isFree(S.Limit, true) || !limit.isFree(k, true)
              || !limit.isFree(x -> x.isDirectedInfinity() || x.isIndeterminate()
                  || x.isAST(S.Interval), true)) {
            return F.NIL;
          }
        }
        for (int j = 0; j < s; j++) {
          result.append(F.subst(g, k, F.Plus(from, F.ZZ(j))));
          result.append(F.Negate(limit.isPresent() ? limit
              : F.subst(g, k, F.Plus(to, F.ZZ(j + 1)))));
        }
        return engine.evaluate(result);
      }
    }
    return F.NIL;
  }

  /**
   * The partial fractions <code>c/(k+s)^m</code> have the antidifference
   * <code>-c*(-1)^m/(m-1)!*PolyGamma(m-1, k+s)</code>.
   */
  private static @AllowNIL IExpr rationalAntidifference(IExpr term, ISymbol k,
      EvalEngine engine) {
    IExpr together = engine.evaluate(F.Together(term));
    IExpr numerator = engine.evaluate(F.Numerator(together));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    if (denominator.isFree(k, true) || !numerator.isPolynomial(k)
        || !denominator.isPolynomial(k)) {
      return F.NIL;
    }
    IExpr polynomial = engine.evaluate(F.PolynomialQuotient(numerator, denominator, k));
    IExpr remainder = engine.evaluate(F.PolynomialRemainder(numerator, denominator, k));
    IExpr apart = engine.evaluate(F.Apart(F.Divide(remainder, denominator), k));
    IASTAppendable result = F.PlusAlloc(4);
    if (!polynomial.isZero()) {
      IExpr sum = engine.evaluate(F.Sum(polynomial, k));
      if (!sum.isFreeAST(S.Sum)) {
        return F.NIL;
      }
      result.append(sum);
    }
    for (IExpr part : apart.makeAST(S.Plus)) {
      IExpr[] shiftedPower = Sum.linearDenominatorPower(part, k, engine);
      if (shiftedPower == null) {
        return F.NIL;
      }
      int power = shiftedPower[2].toIntDefault();
      if (power < 1) {
        return F.NIL;
      }
      result.append(F.Times(F.CN1, shiftedPower[0], Sum.polyGammaTailFactor(power),
          F.PolyGamma(F.ZZ(power - 1), F.Plus(k, shiftedPower[1]))));
    }
    return engine.evaluate(result.oneIdentity0());
  }
}
