package org.matheclipse.core.reflection.system;

import org.hipparchus.complex.Complex;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.MachineUnderflow;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Infinite series <code>Sum(c*w^k*g(k), {k, from, Infinity})</code> which are the generating
 * function of a known sequence <code>g</code>: circular functions of a linear argument, harmonic
 * numbers, orthogonal polynomials, Bernoulli, Euler and Bell numbers, zeta values, and the
 * reciprocals of factorials, double factorials and powers of a linear argument.
 *
 * <p>
 * A series is only summed if <code>w</code> is a parameter or lies in the region of convergence.
 */
final class SumSeries {

  /** The largest lower limit for which the terms before it are subtracted. */
  private static final int MAX_HEAD = 20;

  /** The largest <code>m</code> for which <code>1/(m*k+j)!</code> is summed. */
  private static final int MAX_SECTION = 12;

  /** The number of terms and the relative error of the check of a series of numbers. */
  private static final int CHECK_TERMS = 160;

  private static final double CHECK_ERROR = 1.0e-7;

  private final ISymbol k;

  private final int from;

  private final EvalEngine engine;

  /** The factor of the terms which is free of the index. */
  private IExpr constant = F.C1;

  /** The base <code>w</code> of the power <code>w^k</code>. */
  private IExpr w = F.C1;

  /** The other factors of the terms. */
  private final IASTAppendable kernel = F.TimesAlloc(4);

  private SumSeries(ISymbol k, int from, EvalEngine engine) {
    this.k = k;
    this.from = from;
    this.engine = engine;
  }

  /**
   * <code>Sum(term, {k, from, Infinity})</code>.
   *
   * @return {@link F#NIL} if the series isn't one of the known ones or doesn't converge
   */
  static @AllowNIL IExpr sum(IExpr term, ISymbol k, IExpr from, EvalEngine engine) {
    final int start = from.toIntDefault();
    if (start < 0 || start > MAX_HEAD || engine.isNumericMode()
        || !term.isFree(x -> x.isInexactNumber(), false)) {
      return F.NIL;
    }
    SumSeries series = new SumSeries(k, start, engine);
    if (!series.split(term)) {
      return F.NIL;
    }
    IExpr sum = series.trigonometric();
    if (sum.isNIL()) {
      sum = series.powerSeries();
    }
    if (sum.isNIL() || !sum.isFreeAST(S.Sum)) {
      return F.NIL;
    }
    IExpr result = engine.evaluate(F.Times(series.constant, sum));
    if (result.has(x -> x.isDirectedInfinity() || x.isIndeterminate(), true)
        || !series.agrees(term, result)) {
      return F.NIL;
    }
    return result;
  }

  /** Write the term as <code>constant*w^k*kernel(k)</code>. */
  private boolean split(IExpr term) {
    IAST factors = term.isTimes() ? (IAST) term : F.List(term);
    IASTAppendable constants = F.TimesAlloc(factors.argSize());
    IASTAppendable bases = F.TimesAlloc(factors.argSize());
    for (IExpr factor : factors) {
      if (factor.isFree(k, true)) {
        constants.append(factor);
      } else if (factor.isPower() && factor.base().isFree(k, true)) {
        IExpr[] linear = linear(factor.exponent());
        if (linear == null) {
          return false;
        }
        constants.append(F.Power(factor.base(), linear[1]));
        bases.append(F.Power(factor.base(), linear[0]));
      } else {
        kernel.append(factor);
      }
    }
    constant = engine.evaluate(constants);
    w = engine.evaluate(bases);
    return !w.isZero();
  }

  /** <code>{a, b}</code> with <code>expr == a*k + b</code>, or <code>null</code>. */
  private IExpr[] linear(IExpr expr) {
    if (!expr.isPolynomial(k)) {
      return null;
    }
    IExpr b = engine.evaluate(F.xreplace(expr, k, F.C0));
    IExpr a = engine.evaluate(F.Subtract(F.xreplace(expr, k, F.C1), b));
    return !a.isZero()
        && engine.evaluate(F.Expand(F.Subtract(expr, F.Plus(F.Times(a, k), b)))).isZero()
            ? new IExpr[] {a, b}
            : null;
  }

  /** <code>{m, j}</code> with integers <code>m > 0</code> and <code>j</code>, or null. */
  private int[] integerLinear(IExpr expr) {
    IExpr[] linear = linear(expr);
    if (linear == null) {
      return null;
    }
    int m = linear[0].toIntDefault();
    int j = linear[1].toIntDefault();
    return m > 0 && j != Integer.MIN_VALUE ? new int[] {m, j} : null;
  }

  /** The absolute value of <code>w</code>, or NaN if it isn't a number. */
  private static double modulus(IExpr w) {
    if (!w.isNumericFunction(true)) {
      return Double.NaN;
    }
    Complex value = w.evalfc();
    return value == null ? Double.NaN : value.norm();
  }

  /** Whether <code>w</code> is a parameter or a number inside the circle of convergence. */
  private static boolean isInside(IExpr w, double radius) {
    return !w.isNumericFunction(true) || modulus(w) < radius * (1.0 - 1.0e-12);
  }

  /**
   * Whether <code>w^k*p(k, y)</code> with an orthogonal polynomial <code>p</code> on
   * <code>-1..1</code> can be summed: for <code>y</code> outside of the interval these polynomials
   * grow like the powers of <code>y+Sqrt(y^2-1)</code>.
   */
  private boolean isInsideForArgument(IExpr y) {
    if (!w.isNumericFunction(true) || !y.isNumericFunction(true)) {
      return true;
    }
    final Complex value = y.evalfc();
    if (value == null) {
      return false;
    }
    final Complex root = value.multiply(value).subtract(1.0).sqrt();
    return modulus(w) * Math.max(value.add(root).norm(), value.subtract(root).norm()) < 1.0
        - 1.0e-12;
  }

  /** Whether <code>w</code> is a number of absolute value 1 but not 1. */
  private static boolean isOnUnitCircle(IExpr w) {
    return w.isNumericFunction(true) && Math.abs(modulus(w) - 1.0) < 1.0e-12
        && w.evalfc().subtract(1.0).norm() > 1.0e-9;
  }

  /**
   * A series with one factor <code>Cos(a*k+b)</code> or <code>Sin(a*k+b)</code>, as the
   * combination of the two series in <code>w*E^(I*a)</code> and <code>w*E^(-I*a)</code>.
   */
  private @AllowNIL IExpr trigonometric() {
    final int position = kernel.indexOf(x -> x.isCos() || x.isSin());
    if (position < 0) {
      return F.NIL;
    }
    final IExpr function = kernel.get(position);
    final IExpr[] linear = linear(function.first());
    if (linear == null || !linear[0].isFree(x -> x.isImaginaryUnit() || x.isComplex(), false)) {
      return F.NIL;
    }
    final IAST rest = kernel.splice(position);
    if (!rest.isFree(x -> x.isCos() || x.isSin(), true)) {
      return F.NIL;
    }
    final IExpr a = linear[0];
    final IExpr b = linear[1];
    final IExpr rotation = engine.evaluate(F.Exp(F.Times(F.CI, a)));
    if (rotation.isOne() || rotation.isMinusOne()) {
      return F.NIL;
    }
    final boolean cosine = function.isCos();
    final IExpr g = rest.oneIdentity1();
    if (g.isOne()) {
      if (!isInside(w, 1.0)) {
        return F.NIL;
      }
      // w^n*(f(b+n*a) - w*f(b+(n-1)*a))/(1-2*w*Cos(a)+w^2)
      final IExpr first = F.Plus(b, F.Times(F.ZZ(from), a));
      final IExpr before = F.Plus(b, F.Times(F.ZZ(from - 1), a));
      return F.Times(F.Power(w, F.ZZ(from)),
          F.Subtract(F.unaryAST1(function.head(), first),
              F.Times(w, F.unaryAST1(function.head(), before))),
          F.Power(F.Plus(F.C1, F.Times(F.CN2, w, F.Cos(a)), F.Sqr(w)), F.CN1));
    }
    if (g.equals(F.Power(F.Factorial(k), F.CN1))) {
      // Exp(w*Cos(a))*f(b + w*Sin(a))
      return minusHead(F.Times(F.Exp(F.Times(w, F.Cos(a))),
          F.unaryAST1(function.head(), F.Plus(b, F.Times(w, F.Sin(a))))),
          i -> F.Times(F.Power(w, F.ZZ(i)), F.Power(F.Factorial(F.ZZ(i)), F.CN1),
              F.unaryAST1(function.head(), F.Plus(b, F.Times(F.ZZ(i), a)))));
    }
    final int[] power = reciprocalPower(g);
    if (power == null || !(isInside(w, 1.0) || Math.abs(modulus(w) - 1.0) < 1.0e-12)) {
      return F.NIL;
    }
    // the series of the reciprocal power converges on the unit circle except at 1
    final IExpr plus = lerchSeries(F.Times(w, F.Exp(F.Times(F.CI, a))), power);
    final IExpr minus = lerchSeries(F.Times(w, F.Exp(F.Times(F.CNI, a))), power);
    if (plus.isNIL() || minus.isNIL()) {
      return F.NIL;
    }
    final IExpr first = F.Times(F.Exp(F.Times(F.CI, b)), plus);
    final IExpr second = F.Times(F.Exp(F.Times(F.CNI, b)), minus);
    return cosine ? F.Times(F.C1D2, F.Plus(first, second))
        : F.Times(F.CC(0L, 1L, 1L, 2L), F.Subtract(second, first));
  }

  /** <code>{m, j, s}</code> for <code>g == 1/(m*k+j)^s</code>, or <code>null</code>. */
  private int[] reciprocalPower(IExpr g) {
    if (!g.isPower() || !g.exponent().isInteger() || !g.exponent().isNegative()) {
      return null;
    }
    final int s = -g.exponent().toIntDefault(0);
    final int[] linear = integerLinear(g.base());
    // no pole at an index of the range
    return s <= 0 || linear == null || linear[0] * from + linear[1] <= 0 ? null
        : new int[] {linear[0], linear[1], s};
  }

  /**
   * <code>Sum(z^k/(m*k+j)^s, {k, from, Infinity})</code>, for <code>m == 1</code> by
   * <code>PolyLog</code>.
   */
  private @AllowNIL IExpr lerchSeries(IExpr z, int[] power) {
    final int m = power[0];
    final int j = power[1];
    final int s = power[2];
    if (m == 1) {
      final int first = from + j;
      if (first - 1 > MAX_HEAD) {
        return F.NIL;
      }
      // z^(-j)*Sum(z^i/i^s, {i, from+j, Infinity})
      final IASTAppendable sum = F.PlusAlloc(first + 1);
      sum.append(s == 1 ? F.Negate(F.Log(F.Subtract(F.C1, z))) : F.PolyLog(F.ZZ(s), z));
      for (int i = 1; i < first; i++) {
        sum.append(F.Times(F.CN1, F.Power(z, F.ZZ(i)), F.Power(F.ZZ(i), F.ZZ(-s))));
      }
      return F.Times(F.Power(z, F.ZZ(-j)), sum);
    }
    final IExpr start = F.QQ((long) m * from + j, m);
    final IExpr shift = F.Power(z, F.ZZ(from));
    if (s == 1) {
      // z^from/(m*from+j)*2F1(1, x; 1+x; z)
      return F.Times(shift, F.QQ(1, (long) m * from + j),
          F.Hypergeometric2F1(F.C1, start, F.Plus(F.C1, start), z));
    }
    return F.Times(shift, F.Power(F.ZZ(m), F.ZZ(-s)), F.LerchPhi(z, F.ZZ(s), start));
  }

  /** A term of the series from 0 which is subtracted. */
  private interface Term {
    IExpr at(int index);
  }

  /** The series from <code>0</code> without the terms before the lower limit. */
  private IExpr minusHead(IExpr series, Term term) {
    if (from == 0) {
      return series;
    }
    final IASTAppendable result = F.PlusAlloc(from + 1);
    result.append(series);
    for (int i = 0; i < from; i++) {
      result.append(F.Negate(term.at(i)));
    }
    return result;
  }

  /** <code>w^i*kernel(i)</code>, the terms of the series. */
  private IExpr termAt(int i) {
    return F.Times(F.Power(w, F.ZZ(i)), F.xreplace(kernel, k, F.ZZ(i)));
  }

  private @AllowNIL IExpr powerSeries() {
    if (kernel.argSize() == 0) {
      return F.NIL;
    }
    final int position = kernel.indexOf(x -> isSequence(x));
    if (position > 0) {
      return sequenceSeries((IAST) kernel.get(position), kernel.splice(position).oneIdentity1());
    }
    final IExpr g = kernel.oneIdentity1();
    if (g.isPower() && g.base().equals(k) && g.exponent().isRealResult() && w.isMinusOne()
        && g.exponent().isNegative() && !g.exponent().isInteger() && from >= 1) {
      // the alternating series of a real power: (2^(1-s)-1)*Zeta(s)
      final IExpr s = F.Negate(g.exponent());
      final IExpr series =
          F.Times(F.Plus(F.CN1, F.Power(F.C2, F.Subtract(F.C1, s))), F.Zeta(s));
      final IASTAppendable result = F.PlusAlloc(from);
      result.append(series);
      for (int i = 1; i < from; i++) {
        result.append(F.Negate(termAt(i)));
      }
      return result;
    }
    if (g.isPower() && g.exponent().isMinusOne()) {
      final IExpr base = g.base();
      if (base.isAST(S.Factorial, 2)) {
        return factorialSection(integerLinear(base.first()));
      }
      if (base.isAST(S.Factorial2, 2)) {
        return doubleFactorial(integerLinear(base.first()));
      }
    }
    final int[] power = reciprocalPower(g);
    if (power != null && power[0] > 1 && isInside(w, 1.0)) {
      return lerchSeries(w, power);
    }
    final IExpr rational = partialFractions(g);
    if (rational.isPresent()) {
      return rational;
    }
    if (g.isTimes2() && isInside(w, 4.0)) {
      // 1/(k^2*Binomial(2*k,k)): 2*ArcSin(Sqrt(w)/2)^2
      final IExpr central = F.Power(F.Binomial(F.Times(F.C2, k), k), F.CN1);
      final IExpr square = F.Power(k, F.CN2);
      if ((g.first().equals(central) && g.second().equals(square))
          || (g.first().equals(square) && g.second().equals(central))) {
        return from == 1 ? F.Times(F.C2, F.Sqr(F.ArcSin(F.Times(F.C1D2, squareRoot(w))))) : F.NIL;
      }
    }
    return F.NIL;
  }

  /**
   * The series of <code>w^k</code> times a rational function which splits into reciprocal powers of
   * linear functions of the index, or <code>1/(k^2+c)^n</code> with a parameter <code>c</code>.
   */
  private @AllowNIL IExpr partialFractions(IExpr g) {
    if (!g.isRationalFunctionShape(x -> x.isFree(k, true) || x.equals(k))) {
      return F.NIL;
    }
    if (w.isOne()) {
      return repeatedQuadratic(g);
    }
    if (!isInside(w, 1.0)) {
      return F.NIL;
    }
    final IExpr parts = engine.evaluate(F.Apart(g, k));
    if (!parts.isPlus() || parts.argSize() > MAX_SECTION) {
      return F.NIL;
    }
    final IASTAppendable sum = F.PlusAlloc(parts.argSize());
    for (IExpr part : (IAST) parts) {
      final IASTAppendable coefficient = F.TimesAlloc(2);
      IExpr rest = F.C1;
      for (IExpr factor : part.isTimes() ? (IAST) part : F.List(part)) {
        if (factor.isFree(k, true)) {
          coefficient.append(factor);
        } else if (rest.isOne()) {
          rest = factor;
        } else {
          return F.NIL;
        }
      }
      final int[] power = reciprocalPower(rest);
      final IExpr series = power == null ? F.NIL : lerchSeries(w, power);
      if (series.isNIL()) {
        return F.NIL;
      }
      sum.append(F.Times(coefficient.oneIdentity1(), series));
    }
    return sum;
  }

  /** <code>Sum(1/(k^2+c)^n)</code> with a parameter <code>c</code> by derivatives of n == 1. */
  private @AllowNIL IExpr repeatedQuadratic(IExpr g) {
    if (!g.isPower() || !g.base().isPlus() || g.base().argSize() != 2 || from > 1) {
      return F.NIL;
    }
    final int n = -g.exponent().toIntDefault(0);
    final IExpr c = engine.evaluate(F.Subtract(g.base(), F.Sqr(k)));
    if (n < 2 || n > 4 || !c.isFree(k, true) || c.isNumericFunction(true)) {
      return F.NIL;
    }
    final IExpr r = c.isPower() && c.exponent().equals(F.C2) ? c.base() : F.Sqrt(c);
    // the series for n == 1 from 0: (1 + r*Pi*Coth(r*Pi))/(2*r^2) with r^2 == c
    final ISymbol x = F.Dummy("x");
    final IExpr argument = F.Times(S.Pi, x);
    IExpr series = F.Divide(F.Plus(F.C1, F.Times(argument, F.Coth(argument))),
        F.Times(F.C2, F.Sqr(x)));
    for (int i = 1; i < n; i++) {
      // d/dc == 1/(2*x)*d/dx
      series = engine.evaluate(F.Times(F.QQ(-1, 2L * i), F.Power(x, F.CN1), F.D(series, x)));
    }
    final IExpr result = F.subst(series, x, r);
    return from == 0 ? result : F.Together(F.Subtract(result, F.Power(c, F.ZZ(-n))));
  }

  /** A square root of <code>w</code>, for functions which are even in it. */
  private static IExpr squareRoot(IExpr w) {
    if (w.isTimes()) {
      return ((IAST) w).map(SumSeries::squareRoot, 1);
    }
    if (w.isPower() && w.exponent().isEvenResult() && w.exponent().isInteger()) {
      return F.Power(w.base(), F.Times(F.C1D2, w.exponent()));
    }
    return F.Sqrt(w);
  }

  /** <code>Sum(w^k/(m*k+j)!)</code>: every m-th term of the exponential series. */
  private @AllowNIL IExpr factorialSection(int[] linear) {
    if (linear == null || linear[0] < 3 || linear[0] > MAX_SECTION || linear[1] < 0
        || linear[1] >= linear[0]) {
      return F.NIL;
    }
    final int m = linear[0];
    final int j = linear[1];
    final boolean negative = w.isNegativeResult();
    // t^m == w, or t^m == -w for a negative number
    // the value is the same for each of the roots, so that (y^3)^(1/3) is y
    final IExpr t =
        engine.evaluate(F.PowerExpand(F.Power(negative ? F.Negate(w) : w, F.QQ(1, m))));
    final IASTAppendable sum = F.PlusAlloc(m);
    for (int i = 0; i < m; i++) {
      // the angles t(i) of the roots E^(I*t(i)) of z^m == 1 or z^m == -1; conjugate ones together
      final int numerator = negative ? 2 * i + 1 : 2 * i;
      if (numerator > m) {
        break;
      }
      if (!negative && m % 2 == 0 && (numerator == 0 || numerator == m)) {
        // the roots 1 and -1: E^t+E^(-t) or E^t-E^(-t)
        if (numerator == 0) {
          sum.append(F.Times(F.C2, j % 2 == 0 ? F.Cosh(t) : F.Sinh(t)));
        }
        continue;
      }
      final IExpr angle = F.Times(F.QQ(numerator, m), S.Pi);
      final IExpr weight = numerator == 0 || numerator == m ? F.C1 : F.C2;
      sum.append(F.Times(weight, F.Exp(F.Times(t, F.Cos(angle))),
          F.Cos(F.Subtract(F.Times(t, F.Sin(angle)), F.Times(F.ZZ(j), angle)))));
    }
    return minusHead(F.Times(F.QQ(1, m), F.Power(t, F.ZZ(-j)), sum), this::termAt);
  }

  /** <code>Sum(w^k/(2*k+j)!!)</code> for an odd <code>j</code>. */
  private @AllowNIL IExpr doubleFactorial(int[] linear) {
    if (linear == null || linear[0] != 2 || Math.abs(linear[1]) != 1) {
      return F.NIL;
    }
    // Sum(w^k/(2*k+1)!!, {k,0,Infinity}) == E^(w/2)*Sqrt(Pi/(2*w))*Erf(Sqrt(w/2))
    final IExpr root = squareRoot(w);
    final IExpr odd = F.Times(F.Exp(F.Times(F.C1D2, w)), F.Sqrt(F.CPiHalf), F.Power(root, F.CN1),
        F.Erf(F.Times(F.C1DSqrt2, root)));
    return minusHead(linear[1] == 1 ? odd : F.Plus(F.C1, F.Times(w, odd)), this::termAt);
  }

  private boolean isSequence(IExpr x) {
    if (!x.isAST()) {
      return false;
    }
    final IExpr head = x.head();
    if (head == S.HarmonicNumber || head == S.ChebyshevT || head == S.ChebyshevU
        || head == S.LegendreP || head == S.LaguerreL || head == S.HermiteH
        || head == S.GegenbauerC || head == S.BernoulliB || head == S.EulerE || head == S.BellB) {
      return x.argSize() >= 1 && x.first().equals(k)
          && ((IAST) x).forAll((arg, i) -> i == 1 || arg.isFree(k, true));
    }
    return head == S.Zeta && x.argSize() == 1 && !x.first().isFree(k, true);
  }

  /** The series of <code>w^k*sequence(k)*g(k)</code>. */
  private @AllowNIL IExpr sequenceSeries(IAST sequence, IExpr g) {
    final IExpr head = sequence.head();
    final int args = sequence.argSize();
    if (head == S.Zeta) {
      return g.isOne() ? zetaSeries(sequence) : F.NIL;
    }
    final boolean exponential = g.equals(F.Power(F.Factorial(k), F.CN1));
    if (head == S.HarmonicNumber) {
      return harmonicSeries(sequence, g, exponential);
    }
    if (!exponential && !g.isOne()) {
      return F.NIL;
    }
    final IExpr y = args >= 2 ? sequence.last() : F.NIL;
    IExpr series = F.NIL;
    if (exponential) {
      if (head == S.HermiteH && args == 2) {
        series = F.Exp(F.Subtract(F.Times(F.C2, w, y), F.Sqr(w)));
      } else if (head == S.LegendreP && args == 2) {
        series = F.Times(F.Exp(F.Times(w, y)),
            F.BesselJ(F.C0, F.Times(w, F.Sqrt(F.Subtract(F.C1, F.Sqr(y))))));
      } else if (head == S.ChebyshevT && args == 2) {
        series = F.Times(F.Exp(F.Times(w, y)),
            F.Cosh(F.Times(w, F.Sqrt(F.Plus(F.CN1, F.Sqr(y))))));
      } else if (head == S.BernoulliB && args <= 2 && isInside(w, 2.0 * Math.PI)) {
        series = F.Times(w, F.Power(F.Plus(F.CN1, F.Exp(w)), F.CN1));
      } else if (head == S.EulerE && args <= 2
          && isInside(w, args == 1 ? Math.PI / 2.0 : Math.PI)) {
        series = args == 1 ? F.Sech(w) : F.Times(F.C2, F.Power(F.Plus(F.C1, F.Exp(w)), F.CN1));
      } else if (head == S.BellB && args <= 2) {
        final IExpr exponent = F.Plus(F.CN1, F.Exp(w));
        series = F.Exp(args == 1 ? exponent : F.Times(y, exponent));
      }
      if (series.isPresent() && args == 2 && (head == S.BernoulliB || head == S.EulerE)) {
        series = F.Times(series, F.Exp(F.Times(w, y)));
      }
    } else if (isInside(w, 1.0)
        && (head == S.LaguerreL || y.isNIL() || isInsideForArgument(y))) {
      if (head == S.LaguerreL) {
        final IExpr order = args == 3 ? sequence.arg2() : F.C0;
        series = F.Times(F.Exp(F.Divide(F.Times(w, y), F.Plus(F.CN1, w))),
            F.Power(F.Subtract(F.C1, w), F.Subtract(F.CN1, order)));
      } else {
        // 1 - 2*w*y + w^2
        final IExpr kernelPolynomial = args == 2 || (head == S.GegenbauerC && args == 3)
            ? F.Plus(F.C1, F.Times(F.CN2, w, y), F.Sqr(w))
            : F.NIL;
        if (kernelPolynomial.isNIL()) {
          return F.NIL;
        }
        if (head == S.ChebyshevT) {
          series = F.Divide(F.Subtract(F.C1, F.Times(w, y)), kernelPolynomial);
        } else if (head == S.ChebyshevU) {
          series = F.Power(kernelPolynomial, F.CN1);
        } else if (head == S.LegendreP) {
          series = F.Power(kernelPolynomial, F.CN1D2);
        } else if (head == S.GegenbauerC && args == 3) {
          series = F.Power(kernelPolynomial, F.Negate(sequence.arg2()));
        }
      }
    }
    return series.isPresent() ? minusHead(series, this::termAt) : F.NIL;
  }

  /** The series of harmonic numbers with a factor <code>1</code>, <code>1/k</code>, ... */
  private @AllowNIL IExpr harmonicSeries(IAST sequence, IExpr g, boolean exponential) {
    IExpr series = F.NIL;
    int first = 0;
    if (g.isOne()) {
      if (isInside(w, 1.0)) {
        series = sequence.argSize() == 1
            ? F.Divide(F.Log(F.Subtract(F.C1, w)), F.Plus(F.CN1, w))
            : F.Divide(F.PolyLog(sequence.arg2(), w), F.Subtract(F.C1, w));
      }
    } else if (sequence.argSize() == 1) {
      if (exponential) {
        // E^w*(EulerGamma + Log(w) + Gamma(0,w)), for a negative number w without the imaginary
        // parts of the two functions, which cancel
        series = F.Times(F.Exp(w), w.isNegativeResult()
            ? F.Plus(S.EulerGamma, F.Log(F.Negate(w)), F.Negate(F.ExpIntegralEi(F.Negate(w))))
            : F.Plus(S.EulerGamma, F.Log(w), F.Gamma(F.C0, w)));
      } else if (g.equals(F.Power(k, F.CN1)) && (isInside(w, 1.0) || isOnUnitCircle(w))) {
        first = 1;
        series = F.Plus(F.Times(F.C1D2, F.Sqr(F.Log(F.Subtract(F.C1, w)))),
            F.PolyLog(F.C2, w));
      } else if (g.equals(F.Power(F.Plus(F.C1, k), F.CN1))
          && (isInside(w, 1.0) || isOnUnitCircle(w))) {
        series = F.Times(F.C1D2, F.Power(w, F.CN1), F.Sqr(F.Log(F.Subtract(F.C1, w))));
      }
    }
    if (series.isNIL() || from < first) {
      return F.NIL;
    }
    // HarmonicNumber(0) is 0
    final IASTAppendable result = F.PlusAlloc(from + 1);
    result.append(series);
    for (int i = 1; i < from; i++) {
      result.append(F.Negate(termAt(i)));
    }
    return result;
  }

  /** <code>Sum(w^k*Zeta(2*k))</code> and <code>Sum(w^k*Zeta(k))</code>. */
  private @AllowNIL IExpr zetaSeries(IAST zeta) {
    final int[] linear = integerLinear(zeta.arg1());
    if (linear == null || linear[1] != 0 || !isInside(w, 1.0)) {
      return F.NIL;
    }
    IExpr series;
    int first;
    if (linear[0] == 2) {
      // from 0: -Pi*x*Cot(Pi*x)/2 with x^2 == w
      final IExpr x = F.Times(S.Pi, squareRoot(w));
      first = 0;
      series = F.Times(F.CN1D2, x, F.Cot(x));
    } else if (linear[0] == 1 && from >= 2) {
      first = 2;
      series = F.Times(F.CN1, w, F.Plus(S.EulerGamma, F.PolyGamma(F.C0, F.Subtract(F.C1, w))));
    } else {
      return F.NIL;
    }
    final IASTAppendable result = F.PlusAlloc(from + 1);
    result.append(series);
    for (int i = first; i < from; i++) {
      result.append(F.Negate(termAt(i)));
    }
    return result;
  }

  /** Compare the value <code>result</code> of the series from <code>from</code> with its terms. */
  static boolean agrees(IExpr term, ISymbol k, int from, IExpr result, EvalEngine engine) {
    return new SumSeries(k, from, engine).agrees(term, result);
  }

  /**
   * Compare a sum of numbers with its first terms. A series which converges slower than this
   * number of terms shows isn't refused if the last terms are still sizeable.
   */
  private boolean agrees(IExpr term, IExpr result) {
    if (!result.isNumericFunction(true)) {
      return true;
    }
    final Complex value = result.evalfc();
    if (value == null || value.isNaN() || value.isInfinite()) {
      return false;
    }
    Complex sum = Complex.ZERO;
    double last = 0.0;
    // polynomials of a higher degree aren't evaluated
    final int terms = Math.min(CHECK_TERMS, Config.MAX_POLYNOMIAL_DEGREE - from);
    // the late terms are often too small for machine numbers
    try (MachineUnderflow.Quiet quiet = engine.machineUnderflow().quiet()) {
      for (int i = from; i < from + terms; i++) {
        final IExpr number = engine.evalN(F.xreplace(term, k, F.ZZ(i)));
        if (!number.isNumber()) {
          return i > from + terms / 4;
        }
        final Complex next = number.evalfc();
        if (!Double.isFinite(next.norm())) {
          // the numbers of the sequence leave the range of machine numbers
          return i > from + terms / 4;
        }
        sum = sum.add(next);
        last = Math.max(next.norm(), last * 0.9);
      }
    }
    final double error = sum.subtract(value).norm();
    // the rest of the terms Log(i)/i^2 is a bit larger than terms*last
    return error <= CHECK_ERROR * (1.0 + value.norm()) + 2.0 * terms * last;
  }
}
