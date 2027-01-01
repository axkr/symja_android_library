package org.matheclipse.core.numerics.series;

import java.util.Arrays;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The series <code>c(0)*x^v+c(1)*x^(v+1)+...</code> in <code>x = 1/p</code> with rational
 * coefficients of an expression in <code>p</code> for large <code>p</code>, with a fixed number of
 * known coefficients: of a rational function, a logarithm, an exponential or circular function or
 * a power, as in <code>Log(1-1/p)/p</code> or <code>(1-1/p)^(1/p)</code>.
 */
final class ReciprocalSeries {

  /** The exponent of the first known coefficient. */
  private final int valuation;

  /** The known coefficients; the first one is not <code>0</code> unless all are. */
  private final IRational[] coefficients;

  private final EvalEngine engine;

  private ReciprocalSeries(int valuation, IRational[] coefficients, EvalEngine engine) {
    int zeros = 0;
    while (zeros < coefficients.length && coefficients[zeros].isZero()) {
      zeros++;
    }
    final boolean isZero = zeros == coefficients.length;
    this.valuation = isZero ? valuation : valuation + zeros;
    this.coefficients =
        isZero ? coefficients : Arrays.copyOfRange(coefficients, zeros, coefficients.length);
    this.engine = engine;
  }

  /**
   * The series of <code>function</code> in <code>1/p</code>.
   *
   * @param terms the number of coefficients the calculation starts with
   * @return <code>null</code> if there is no series with rational coefficients, like for
   *         <code>Log(p)</code> or <code>Exp(1+1/p)</code>
   */
  static ReciprocalSeries of(IExpr function, ISymbol p, int terms, EvalEngine engine) {
    engine.checkTimeLimit();
    if (function.isRational()) {
      return monomial((IRational) function, 0, terms, engine);
    }
    if (function.equals(p)) {
      return monomial(F.C1, -1, terms, engine);
    }
    if (function.isPlus() || function.isTimes()) {
      ReciprocalSeries result = null;
      for (IExpr x : (IAST) function) {
        final ReciprocalSeries s = of(x, p, terms, engine);
        if (s == null) {
          return null;
        }
        result = result == null ? s : function.isPlus() ? result.plus(s) : result.times(s);
      }
      return result;
    }
    if (function.isLog()) {
      final ReciprocalSeries s = of(function.first(), p, terms, engine);
      return s == null ? null : s.log();
    }
    if (function.isExp()) {
      final ReciprocalSeries s = of(function.exponent(), p, terms, engine);
      return s == null ? null : s.exp();
    }
    if (function.isSin() || function.isCos()) {
      final ReciprocalSeries s = of(function.first(), p, terms, engine);
      return s == null ? null : s.circular(function.isSin());
    }
    if (function.isPower()) {
      final ReciprocalSeries base = of(function.base(), p, terms, engine);
      if (base == null) {
        return null;
      }
      if (function.exponent().isRational()) {
        return base.power((IRational) function.exponent());
      }
      final ReciprocalSeries exponent = of(function.exponent(), p, terms, engine);
      final ReciprocalSeries log = exponent == null ? null : base.log();
      return log == null ? null : log.times(exponent).exp();
    }
    return null;
  }

  private static ReciprocalSeries monomial(IRational c, int exponent, int terms,
      EvalEngine engine) {
    final IRational[] result = zeros(terms);
    result[0] = c;
    return new ReciprocalSeries(exponent, result, engine);
  }

  private static IRational[] zeros(int length) {
    final IRational[] result = new IRational[length];
    Arrays.fill(result, F.C0);
    return result;
  }

  /** The exponent of the first coefficient which isn't 0. */
  int valuation() {
    return valuation;
  }

  boolean isZero() {
    return coefficients.length == 0 || coefficients[0].isZero();
  }

  /**
   * The coefficients of <code>x^0, x^1, ..., x^n</code>.
   *
   * @return <code>null</code> if they aren't all known
   */
  IRational[] coefficients(int n) {
    if (valuation < 0 || valuation + coefficients.length <= n) {
      return null;
    }
    final IRational[] result = zeros(n + 1);
    for (int i = valuation; i <= n; i++) {
      result[i] = coefficients[i - valuation];
    }
    return result;
  }

  private IRational coefficient(int exponent) {
    return exponent < valuation ? F.C0 : coefficients[exponent - valuation];
  }

  private ReciprocalSeries plus(ReciprocalSeries s) {
    final int from = Math.min(valuation, s.valuation);
    final int to = Math.min(valuation + coefficients.length, s.valuation + s.coefficients.length);
    final IRational[] result = new IRational[Math.max(to - from, 0)];
    for (int i = 0; i < result.length; i++) {
      result[i] = coefficient(from + i).add(s.coefficient(from + i));
    }
    return new ReciprocalSeries(from, result, engine);
  }

  private ReciprocalSeries times(ReciprocalSeries s) {
    final IRational[] result = zeros(Math.min(coefficients.length, s.coefficients.length));
    for (int i = 0; i < result.length; i++) {
      if (coefficients[i].isZero()) {
        continue;
      }
      engine.checkTimeLimit();
      for (int j = 0; i + j < result.length; j++) {
        if (!s.coefficients[j].isZero()) {
          result[i + j] = result[i + j].add(coefficients[i].multiply(s.coefficients[j]));
        }
      }
    }
    return new ReciprocalSeries(valuation + s.valuation, result, engine);
  }

  /** With <code>u == s^q</code>: <code>s*u' == q*s'*u</code>. */
  private ReciprocalSeries power(IRational q) {
    final IRational exponent = q.multiply(valuation);
    if (isZero() || !exponent.isInteger()) {
      return null;
    }
    final IExpr first = EulerProduct.exact(engine, F.Power(coefficients[0], q));
    if (!first.isRational() || F.isNotPresent(exponent.toIntDefault())) {
      return null;
    }
    final IRational[] result = zeros(coefficients.length);
    result[0] = (IRational) first;
    for (int n = 1; n < result.length; n++) {
      engine.checkTimeLimit();
      IRational sum = F.C0;
      for (int j = 1; j <= n; j++) {
        if (!coefficients[j].isZero()) {
          sum = sum.add(coefficients[j].multiply(result[n - j])
              .multiply(q.multiply(j).subtract(F.ZZ(n - j))));
        }
      }
      result[n] = sum.divideBy(coefficients[0].multiply(n));
    }
    return new ReciprocalSeries(exponent.toIntDefault(), result, engine);
  }

  /** The logarithm of a series <code>1+c(1)*x+...</code>, else <code>null</code>. */
  ReciprocalSeries log() {
    if (isZero() || valuation != 0 || !coefficients[0].isOne()) {
      return null;
    }
    final IRational[] result = zeros(coefficients.length);
    for (int n = 1; n < result.length; n++) {
      engine.checkTimeLimit();
      IRational sum = coefficients[n].multiply(n);
      for (int j = 1; j < n; j++) {
        if (!coefficients[n - j].isZero()) {
          sum = sum.subtract(result[j].multiply(coefficients[n - j]).multiply(j));
        }
      }
      result[n] = sum.divideBy(F.ZZ(n));
    }
    return new ReciprocalSeries(0, result, engine);
  }

  /** The sine or cosine of a series <code>c(1)*x+...</code>, else <code>null</code>. */
  private ReciprocalSeries circular(boolean isSine) {
    if (!isZero() && valuation <= 0) {
      return null;
    }
    final int length = Math.max(valuation + coefficients.length, 1);
    final IRational[] sin = zeros(length);
    final IRational[] cos = zeros(length);
    cos[0] = F.C1;
    for (int n = 1; n < length; n++) {
      engine.checkTimeLimit();
      for (int j = Math.max(valuation, 1); j <= n; j++) {
        final IRational c = coefficient(j);
        if (!c.isZero()) {
          final IRational factor = c.multiply(j).divideBy(F.ZZ(n));
          sin[n] = sin[n].add(factor.multiply(cos[n - j]));
          cos[n] = cos[n].subtract(factor.multiply(sin[n - j]));
        }
      }
    }
    return new ReciprocalSeries(0, isSine ? sin : cos, engine);
  }

  /** The exponential function of a series <code>c(1)*x+...</code>, else <code>null</code>. */
  private ReciprocalSeries exp() {
    if (!isZero() && valuation <= 0) {
      return null;
    }
    final int length = valuation + coefficients.length;
    final IRational[] result = zeros(Math.max(length, 1));
    result[0] = F.C1;
    for (int n = 1; n < result.length; n++) {
      engine.checkTimeLimit();
      IRational sum = F.C0;
      for (int j = Math.max(valuation, 1); j <= n; j++) {
        final IRational c = coefficient(j);
        if (!c.isZero()) {
          sum = sum.add(c.multiply(result[n - j]).multiply(j));
        }
      }
      result[n] = sum.divideBy(F.ZZ(n));
    }
    return new ReciprocalSeries(0, result, engine);
  }
}
