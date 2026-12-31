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
 * Series with one harmonic number <code>HarmonicNumber(k+a, p)</code> as a factor, whose other
 * factor is <code>1/(k+b)^q</code>, <code>(-1)^k/(k+b)^q</code> or <code>1/(k+b)!</code> with
 * integers <code>a, b</code>. With the new index <code>j == k+b</code> the harmonic number is
 * <code>HarmonicNumber(j, p)</code> and a rational function of <code>j</code>. The series of
 * <code>HarmonicNumber(j, p)/j^q</code> is a polynomial in values of {@link S#Zeta} for
 * <code>p == 1</code>, for <code>p == q</code>, for an odd <code>p+q</code> and for
 * <code>p+q == 6</code>.
 */
final class SumEuler {

  /** The largest distance of two arguments. */
  private static final int MAX_SHIFT = 20;

  /** The largest value of <code>p+q</code>. */
  private static final int MAX_WEIGHT = 60;

  private final ISymbol k;

  private final EvalEngine engine;

  private SumEuler(ISymbol k, EvalEngine engine) {
    this.k = k;
    this.engine = engine;
  }

  /**
   * <code>Sum(term, {k, start, Infinity})</code>.
   *
   * @return {@link F#NIL} if the term has another form or the value isn't known
   */
  static @AllowNIL IExpr sum(IExpr term, ISymbol k, int start, EvalEngine engine) {
    final SumEuler series = new SumEuler(k, engine);
    final IExpr f = term.isFree(S.PolyGamma, true) ? term
        : engine.evaluate(F.Factor(F.Expand(F.subst(term, series::digammaAsHarmonicNumber))));
    if (f.isFree(S.HarmonicNumber, true)) {
      return F.NIL;
    }
    final IExpr whole = series.product(f, start);
    if (whole.isPresent() || f == term) {
      return whole;
    }
    // (HarmonicNumber(k-1)-EulerGamma)/k^2: each term has a convergent series
    final IExpr expanded = engine.evaluate(F.Expand(f));
    if (!expanded.isPlus()) {
      return F.NIL;
    }
    final IASTAppendable sum = F.PlusAlloc(expanded.argSize());
    for (IExpr part : (IAST) expanded) {
      final IExpr value = part.isFree(S.HarmonicNumber, true) ? series.closed(part, k, start)
          : series.product(part, start);
      if (value.isNIL() || !value.isSpecialsFree()) {
        return F.NIL;
      }
      sum.append(value);
    }
    return engine.evaluate(F.Expand(sum));
  }

  /** The series of a product with one harmonic number. */
  private @AllowNIL IExpr product(IExpr f, int start) {
    IExpr harmonic = F.NIL;
    final IASTAppendable rest = F.TimesAlloc(4);
    for (IExpr factor : f.isTimes() ? (IAST) f : F.List(f)) {
      if (harmonic.isNIL() && factor.isAST(S.HarmonicNumber)) {
        harmonic = factor;
      } else {
        rest.append(factor);
      }
    }
    return harmonic.isPresent() ? linearSum((IAST) harmonic, rest, start) : F.NIL;
  }

  /** <code>PolyGamma(0, k+c) == HarmonicNumber(k+c-1)-EulerGamma</code>. */
  private @AllowNIL IExpr digammaAsHarmonicNumber(IExpr x) {
    if (x.isAST(S.PolyGamma, 3) && x.first().isZero() && shift(x.second()) != null) {
      return F.Subtract(F.HarmonicNumber(engine.evaluate(F.Plus(x.second(), F.CN1))),
          S.EulerGamma);
    }
    return F.NIL;
  }

  /** The integer <code>c</code> if <code>x == k+c</code>, else <code>null</code>. */
  private Integer shift(IExpr x) {
    final int c = engine.evaluate(F.Subtract(x, k)).toIntDefault();
    return F.isPresent(c) && Math.abs(c) <= MAX_SHIFT ? c : null;
  }

  private @AllowNIL IExpr linearSum(IAST harmonic, IAST rest, int start) {
    final Integer a = shift(harmonic.arg1());
    final int p = harmonic.isAST2() ? harmonic.arg2().toIntDefault() : 1;
    if (a == null || p < 1 || p > MAX_WEIGHT) {
      return F.NIL;
    }
    final IASTAppendable constant = F.TimesAlloc(4);
    boolean alternating = false;
    Integer b = null;
    // the exponent of 1/(k+b)^q, 0 for the factorial
    int q = -1;
    for (IExpr factor : rest) {
      if (factor.isFree(k, true)) {
        constant.append(factor);
        continue;
      }
      if (!factor.isPower()) {
        return F.NIL;
      }
      final IExpr base = factor.base();
      final IExpr exponent = factor.exponent();
      if (base.isMinusOne()) {
        final Integer c = shift(exponent);
        if (c == null || alternating) {
          return F.NIL;
        }
        alternating = true;
        constant.append(F.Power(F.CN1, F.ZZ(c)));
        continue;
      }
      final int n = exponent.toIntDefault();
      if (b != null || F.isNotPresent(n) || n >= 0) {
        return F.NIL;
      }
      if (n == -1 && (base.isAST(S.Factorial, 2) || base.isAST(S.Gamma, 2))) {
        b = shift(base.first());
        if (b != null && base.isAST(S.Gamma)) {
          b = b - 1;
        }
        q = 0;
      } else {
        final IExpr[] linear = base.linear(k);
        if (linear == null || !linear[0].isInteger() || !linear[1].isInteger()
            || linear[1].isZero()) {
          return F.NIL;
        }
        b = shift(engine.evaluate(F.Expand(F.Divide(base, linear[1]))));
        constant.append(F.Power(linear[1], exponent));
        q = -n;
      }
      if (b == null) {
        return F.NIL;
      }
    }
    if (b == null || p + q > MAX_WEIGHT || start + b < 1 || start + a < 0
        || q == 0 && (p != 1 || alternating || a == 0 && b == 0)) {
      return F.NIL;
    }
    if (alternating && b % 2 != 0) {
      constant.append(F.CN1);
    }
    final ISymbol j = F.Dummy("j");
    final int first = start + b;
    final IExpr weight = q == 0 ? F.Power(F.Factorial(j), F.CN1)
        : F.Times(alternating ? F.Power(F.CN1, j) : F.C1, F.Power(j, F.ZZ(-q)));
    final IASTAppendable result = F.PlusAlloc(4);
    if (q == 0) {
      final IExpr value = closed(F.Times(F.HarmonicNumber(j), weight), j, first);
      if (value.isNIL()) {
        return F.NIL;
      }
      result.append(value);
    } else {
      final IExpr value = alternating ? alternatingValue(p, q) : value(p, q);
      if (value.isNIL()) {
        return F.NIL;
      }
      result.append(value);
      for (int i = 1; i < first; i++) {
        result.append(F.Negate(
            F.subst(F.Times(F.HarmonicNumber(j, F.ZZ(p)), weight), j, F.ZZ(i))));
      }
    }
    // HarmonicNumber(j+d, p) - HarmonicNumber(j, p)
    final int d = a - b;
    for (int i = Math.min(d, 0) + 1; i <= Math.max(d, 0); i++) {
      engine.checkTimeLimit();
      final IExpr sum =
          closed(F.Times(F.Power(F.Plus(j, F.ZZ(i)), F.ZZ(-p)), weight), j, first);
      if (sum.isNIL()) {
        return F.NIL;
      }
      result.append(d > 0 ? sum : F.Negate(sum));
    }
    final IExpr sum = engine.evaluate(F.Times(constant, result));
    return sum.isSpecialsFree() ? engine.evaluate(F.Expand(sum)) : F.NIL;
  }

  /** <code>Sum(term, {j, first, Infinity})</code>, {@link F#NIL} if it isn't closed. */
  private @AllowNIL IExpr closed(IExpr term, ISymbol j, int first) {
    final IExpr sum = engine.evaluate(F.Sum(term, F.list(j, F.ZZ(first), F.CInfinity)));
    if (!sum.isFreeAST(S.Sum)) {
      return F.NIL;
    }
    // PolyGamma(2, 3) in values of Zeta
    return sum.isFree(S.PolyGamma, true) ? sum : engine.evaluate(F.FunctionExpand(sum));
  }

  private static IExpr zeta(int n) {
    return F.Zeta(F.ZZ(n));
  }

  /** <code>Sum(HarmonicNumber(j, p)/j^q, {j, 1, Infinity})</code>. */
  private static @AllowNIL IExpr value(int p, int q) {
    if (q < 2) {
      return F.NIL;
    }
    final int m = p + q;
    if (p == 1) {
      // 2*S(1, q) == (q+2)*Zeta(q+1) - Sum(Zeta(i+1)*Zeta(q-i), {i, 1, q-2})
      final IASTAppendable sum = F.PlusAlloc(q);
      sum.append(F.Times(F.ZZ(q + 2), zeta(m)));
      for (int i = 1; i <= q - 2; i++) {
        sum.append(F.Times(F.CN1, zeta(i + 1), zeta(q - i)));
      }
      return F.Times(F.C1D2, sum);
    }
    if (p == q) {
      return F.Times(F.C1D2, F.Plus(F.Sqr(zeta(p)), zeta(m)));
    }
    if (m == 6) {
      // S(2, 4) and S(2, 4)+S(4, 2) == Zeta(2)*Zeta(4)+Zeta(6)
      final IExpr s24 = F.Plus(F.Sqr(zeta(3)), F.Times(F.QQ(-1, 3), zeta(6)));
      return p == 2 ? s24
          : F.Plus(F.Times(zeta(2), zeta(4)), zeta(6), F.Negate(s24));
    }
    if (m % 2 == 0) {
      return F.NIL;
    }
    final IInteger sign = p % 2 == 0 ? F.C1 : F.CN1;
    final IASTAppendable sum = F.PlusAlloc(m);
    sum.append(F.Times(zeta(m), F.Plus(F.C1D2, F.Times(F.CN1D2, sign,
        F.Plus(F.Binomial(F.ZZ(m - 1), F.ZZ(p)), F.Binomial(F.ZZ(m - 1), F.ZZ(q)))))));
    if (p % 2 != 0) {
      sum.append(F.Times(zeta(p), zeta(q)));
    }
    for (int i = 1; i <= p / 2; i++) {
      sum.append(
          F.Times(sign, F.Binomial(F.ZZ(m - 2 * i - 1), F.ZZ(q - 1)), evenTimesOdd(i, m)));
    }
    for (int i = 1; i <= q / 2; i++) {
      sum.append(
          F.Times(sign, F.Binomial(F.ZZ(m - 2 * i - 1), F.ZZ(p - 1)), evenTimesOdd(i, m)));
    }
    return sum;
  }

  /** <code>Zeta(2*i)*Zeta(m-2*i)</code>, where <code>Zeta(1)</code> stands for <code>0</code>. */
  private static IExpr evenTimesOdd(int i, int m) {
    return m - 2 * i == 1 ? F.C0 : F.Times(zeta(2 * i), zeta(m - 2 * i));
  }

  /**
   * <code>Sum((-1)^j*HarmonicNumber(j)/j^q, {j, 1, Infinity})</code> for an even <code>q</code> or
   * <code>q == 1</code>.
   */
  private static @AllowNIL IExpr alternatingValue(int p, int q) {
    if (p != 1) {
      return F.NIL;
    }
    if (q == 1) {
      return F.Subtract(F.Times(F.C1D2, F.Sqr(F.Log(F.C2))), F.Times(F.C1D2, zeta(2)));
    }
    if (q % 2 != 0) {
      return F.NIL;
    }
    // with eta(s) == (1-2^(1-s))*Zeta(s):
    // 2*A(q) == (q+1)*eta(q+1) - Zeta(q+1) - 2*Sum(eta(2*i)*Zeta(q+1-2*i), {i, 1, q/2-1})
    final IASTAppendable sum = F.PlusAlloc(q);
    sum.append(F.Times(F.ZZ(q + 1), eta(q + 1)));
    sum.append(F.Negate(zeta(q + 1)));
    for (int i = 1; i < q / 2; i++) {
      sum.append(F.Times(F.CN2, eta(2 * i), zeta(q + 1 - 2 * i)));
    }
    return F.Times(F.CN1D2, sum);
  }

  private static IExpr eta(int s) {
    return F.Times(F.Subtract(F.C1, F.Power(F.C2, F.ZZ(1 - s))), zeta(s));
  }
}
