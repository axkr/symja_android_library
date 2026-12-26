package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Asymptotic expansions of integrals without the exact integral:
 * <ul>
 * <li><code>Integrate(f(t)*E^(x*h(t)), {t,a,b})</code> for <code>x->Infinity</code>, or with
 * <code>1/x</code> for <code>x->0</code>, by the method of Laplace
 * <li><code>Integrate(f(t)*E^q(t), {t,x,Infinity})</code> and <code>{t,a,x}</code> with a polynomial
 * <code>q</code> for <code>x->Infinity</code> by repeated integration by parts
 * </ul>
 */
final class AsymptoticExpansion {

  private static final long EXPANSION_MILLIS = 8000L;

  /** How many further orders are tried if all terms up to the requested order vanish. */
  private static final int MORE_ORDERS = 4;

  private static final int MAX_ORDER = 32;

  private final ISymbol t;
  private final EvalEngine engine;

  private AsymptoticExpansion(ISymbol t, EvalEngine engine) {
    this.t = t;
    this.engine = engine;
  }

  /**
   * The expansion of <code>Integrate(integrand, {t, a, b})</code> for <code>x->x0</code> with the
   * first <code>order</code> powers of the integration variable at its maximum.
   *
   * @return {@link F#NIL} if the integral isn't one of the supported ones, {@link S#Undefined} if
   *         it doesn't converge because of a pole
   */
  static @AllowNIL IExpr integral(IExpr integrand, IExpr spec, IExpr x, IExpr x0, int order,
      EvalEngine engine) {
    if (!spec.isList3() || !spec.first().isSymbol() || !x.isSymbol() || order < 0
        || order > MAX_ORDER || spec.first().equals(x)) {
      return F.NIL;
    }
    final IAST range = (IAST) spec;
    final AsymptoticExpansion expansion =
        new AsymptoticExpansion((ISymbol) range.arg1(), engine);
    final IExpr a = range.arg2();
    final IExpr b = range.arg3();
    if (x0.isInfinity() && integrand.isFree(x)) {
      if (a.equals(x) && b.isInfinity()) {
        return expansion.limited(() -> expansion.exponentialTail(integrand, (ISymbol) x, order, -1, F.NIL));
      }
      if (b.equals(x) && a.isFree(x)) {
        return expansion
            .limited(() -> expansion.exponentialTail(integrand, (ISymbol) x, order, 1, a));
      }
      return F.NIL;
    }
    if (a.isFree(x) && b.isFree(x) && (x0.isInfinity() || x0.isZero())) {
      return expansion.limited(() -> expansion.laplace(integrand, a, b, x, x0.isZero(), order));
    }
    return F.NIL;
  }

  private @AllowNIL IExpr limited(java.util.function.Supplier<IExpr> expansion) {
    return TimeLimits.callOrNil(engine, expansion::get, MachineProfile.millis(EXPANSION_MILLIS));
  }

  /** Whether the integral from <code>a</code> to every larger bound exists. */
  private boolean convergesFrom(IExpr integrand, IExpr amplitude, IExpr a) {
    if (a.isDirectedInfinity() && !(a.isNegativeInfinity() && engine
        .evalQuiet(F.Limit(F.Times(F.Sqr(t), integrand), F.Rule(t, a))).isZero())) {
      return false;
    }
    final IExpr denominator = engine.evaluate(F.Denominator(F.Together(amplitude)));
    return denominator.isFree(t)
        || realSolutions(F.Equal(denominator, F.C0), a, F.CInfinity, S.LessEqual).isEmptyList();
  }

  /** The factors of <code>integrand</code>: the amplitude and the exponent of <code>E</code>. */
  private IExpr[] amplitudeAndExponent(IExpr integrand) {
    final IASTAppendable amplitude = F.TimesAlloc(4);
    final IASTAppendable exponent = F.PlusAlloc(4);
    for (IExpr factor : integrand.isTimes() ? (IAST) integrand : F.List(integrand)) {
      if (factor.isPower() && factor.base().equals(S.E)) {
        exponent.append(factor.exponent());
      } else {
        amplitude.append(factor);
      }
    }
    return new IExpr[] {engine.evaluate(amplitude), engine.evaluate(F.ExpandAll(exponent))};
  }

  /**
   * <code>W</code> with <code>D(E^q*W) == f*E^q</code> as series in <code>1/x</code>:
   * <code>W == f/q'-W'/q'</code>.
   *
   * @param sign <code>-1</code> for the tail from <code>x</code>, <code>1</code> for the integral up
   *        to <code>x</code>
   * @param from the lower bound of the integral up to <code>x</code>
   */
  private @AllowNIL IExpr exponentialTail(IExpr integrand, ISymbol x, int order, int sign,
      IExpr from) {
    final IExpr[] parts = amplitudeAndExponent(integrand);
    final IExpr q = parts[1];
    if (q.isFree(t)) {
      return sign < 0 ? algebraicTail(integrand, x, order) : F.NIL;
    }
    if (!engine.evalTrue(F.PolynomialQ(q, t))
        || !parts[0].isRationalFunctionShape(y -> y.isFree(t) || y.equals(t))) {
      return F.NIL;
    }
    final IExpr degree = engine.evaluate(F.Exponent(q, t));
    final IExpr leading = engine.evaluate(F.Coefficient(q, t, degree));
    if (sign < 0 ? !leading.isNegativeResult() : !leading.isPositiveResult()) {
      return F.NIL;
    }
    if (sign > 0 && !convergesFrom(integrand, parts[0], from)) {
      return F.NIL;
    }
    final IExpr derivative = engine.evaluate(F.D(q, t));
    final IExpr first = engine.evaluate(F.Together(F.Divide(parts[0], derivative)));
    // every step gives one more power: also the ones from the leading power down to t^0
    final int growth = Math.max(0,
        engine.evaluate(F.Subtract(F.Exponent(F.Numerator(first), t),
            F.Exponent(F.Denominator(first), t))).toIntDefault(0));
    for (int n = Math.max(order, 1); n <= order + MORE_ORDERS; n++) {
      IExpr w = first;
      for (int i = 0; i < n + growth; i++) {
        engine.checkTimeLimit();
        w = engine.evaluate(F.Together(F.Subtract(first, F.Divide(F.D(w, t), derivative))));
      }
      final IExpr series =
          engine.evaluate(F.Normal(F.Series(w, F.List(t, F.CInfinity, F.ZZ(n)))));
      if (!series.isFree(S.Series)) {
        return F.NIL;
      }
      if (!series.isZero()) {
        return engine.evaluate(
            F.Times(F.ZZ(sign), F.Exp(F.subst(q, t, x)), F.subst(series, t, x)));
      }
    }
    return F.NIL;
  }

  /**
   * The integral from <code>x</code> to <code>Infinity</code> of the powers
   * <code>t^(-1),...,t^(-order)</code> in the series of an algebraic function.
   */
  private @AllowNIL IExpr algebraicTail(IExpr integrand, ISymbol x, int order) {
    if (!isAlgebraic(integrand)) {
      return F.NIL;
    }
    for (int n = Math.max(order, 1); n <= order + MORE_ORDERS; n++) {
      final IExpr series = engine
          .evaluate(F.Normal(F.Series(integrand, F.List(t, F.CInfinity, F.ZZ(n)))));
      if (!series.isFree(S.Series)) {
        return F.NIL;
      }
      if (series.isZero()) {
        continue;
      }
      final IExpr expanded = engine.evaluate(F.PowerExpand(F.Expand(series)));
      final IASTAppendable sum = F.PlusAlloc(8);
      for (IExpr term : expanded.isPlus() ? (IAST) expanded : F.List(expanded)) {
        final IExpr power =
            engine.evaluate(F.Simplify(F.Divide(F.Times(t, F.D(term, t)), term)));
        if (!power.isRational() || ((IRational) power).compareTo(F.CN1) >= 0) {
          return F.NIL;
        }
        sum.append(F.Times(F.CN1, F.Power(F.Plus(power, F.C1), F.CN1), x,
            F.subst(term, t, x)));
      }
      return engine.evaluate(sum);
    }
    return F.NIL;
  }

  /** Test if <code>expr</code> consists of rational powers, products and sums. */
  private boolean isAlgebraic(IExpr expr) {
    if (expr.isFree(t) || expr.equals(t)) {
      return true;
    }
    if (expr.isPower()) {
      return expr.exponent().isRational() && isAlgebraic(expr.base());
    }
    return (expr.isPlus() || expr.isTimes()) && ((IAST) expr).forAll(this::isAlgebraic);
  }

  /** The method of Laplace for the large parameter <code>x</code> or <code>1/x</code>. */
  private @AllowNIL IExpr laplace(IExpr integrand, IExpr a, IExpr b, IExpr x, boolean reciprocal,
      int order) {
    if (!isRealBound(a) || !isRealBound(b) || !(a.isNegativeInfinity() || b.isInfinity()
        || engine.evalLess(a, b))) {
      return F.NIL;
    }
    final ISymbol large = F.Dummy("large");
    final IExpr[] parts = amplitudeAndExponent(
        reciprocal ? engine.evaluate(F.subst(integrand, x, F.Power(large, F.CN1)))
            : F.subst(integrand, x, large));
    final IExpr exponent = parts[1];
    if (!parts[0].isFree(large) || exponent.isFree(large)
        || !engine.evalTrue(F.PolynomialQ(exponent, large))
        || !engine.evaluate(F.Exponent(exponent, large)).isOne()) {
      return F.NIL;
    }
    final IExpr h = engine.evaluate(F.Coefficient(exponent, large, F.C1));
    if (h.isFree(t)) {
      return F.NIL;
    }
    final IExpr f = engine
        .evaluate(F.Times(parts[0], F.Exp(F.Coefficient(exponent, large, F.C0))));
    final IExpr integrable = isIntegrable(f, h, a, b);
    if (!integrable.isTrue()) {
      return integrable.isFalse() ? S.Undefined : F.NIL;
    }

    final List<IExpr> points = maximumPoints(h, a, b);
    if (points == null || points.isEmpty()) {
      return F.NIL;
    }
    for (int n = Math.max(order, 1); n <= order + MORE_ORDERS; n++) {
      final IExpr sum = contributions(f, h, a, b, points, n, reciprocal ? x : F.Power(x, F.CN1));
      if (sum.isNIL()) {
        return F.NIL;
      }
      if (!sum.isZero()) {
        return engine.evaluate(F.Times(
            F.Exp(F.Times(reciprocal ? F.Power(x, F.CN1) : x, valueAt(h, points.get(0)))), sum));
      }
    }
    return F.NIL;
  }

  private static boolean isRealBound(IExpr bound) {
    return bound.isInfinity() || bound.isNegativeInfinity() || bound.isRealResult()
        && bound.isNumericFunction(true);
  }

  private IExpr valueAt(IExpr expr, IExpr point) {
    return engine.evalQuiet(F.subst(expr, t, point));
  }

  /**
   * Test if the integrand has no pole on the closed range and vanishes at an infinite bound for a
   * large parameter.
   *
   * @return {@link S#False} if the integral diverges at a pole, {@link F#NIL} if this isn't decided
   */
  private @AllowNIL IExpr isIntegrable(IExpr f, IExpr h, IExpr a, IExpr b) {
    final IExpr denominator = engine.evaluate(F.Denominator(F.Together(f)));
    if (!denominator.isFree(t)) {
      final IExpr integrable = isIntegrableAt(F.Equal(denominator, F.C0), f, h, a, b, false);
      if (!integrable.isTrue()) {
        return integrable;
      }
    }
    for (IExpr condition : functionPoles(f)) {
      final IExpr integrable = isIntegrableAt(condition, f, h, a, b, true);
      if (!integrable.isTrue()) {
        return integrable;
      }
    }
    for (IExpr bound : new IExpr[] {a, b}) {
      if (bound.isDirectedInfinity() && !engine
          .evalQuiet(F.Limit(F.Times(t, t, f, F.Exp(F.Times(F.C10, h))), F.Rule(t, bound)))
          .isZero()) {
        return F.NIL;
      }
    }
    return S.True;
  }

  /**
   * The conditions for the poles of the functions in <code>f</code>, which
   * <code>Denominator</code> doesn't show, like <code>Cos(t)==0</code> for <code>Tan(t)</code>, and
   * for the zeros of the denominators inside of functions.
   */
  private Set<IExpr> functionPoles(IExpr f) {
    final Set<IExpr> conditions = new LinkedHashSet<>();
    f.has(x -> {
      if (x.isFree(t) || !x.isAST()) {
        return false;
      }
      final IExpr u = ((IAST) x).last();
      if (x.isPower() && x.exponent().isNegative()) {
        conditions.add(F.Equal(x.base(), F.C0));
      } else if (x.isAST1() && x.isFunctionID(ID.Tan, ID.Sec)) {
        conditions.add(F.Equal(F.Cos(u), F.C0));
      } else if (x.isAST1() && x.isFunctionID(ID.Cot, ID.Csc)) {
        conditions.add(F.Equal(F.Sin(u), F.C0));
      } else if (x.isAST1() && x.isFunctionID(ID.Coth, ID.Csch)) {
        conditions.add(F.Equal(u, F.C0));
      } else if (x.isAST1() && x.isFunctionID(ID.Zeta)) {
        conditions.add(F.Equal(u, F.C1));
      } else if (x.isAST1() && x.isFunctionID(ID.Gamma) || x.isAST(S.PolyGamma, 3)) {
        conditions
            .add(F.And(F.Equal(F.Sin(F.Times(S.Pi, u)), F.C0), F.LessEqual(u, F.C0)));
      }
      return false;
    }, false);
    return conditions;
  }

  /**
   * Test if <code>f*E^(x*h)</code> is integrable next to the real points of the closed range which
   * fulfill the <code>condition</code>: a pole of order one at least isn't.
   *
   * @param inside if <code>false</code>, a point between the bounds isn't decided even if the
   *        integrand is integrable there
   */
  private @AllowNIL IExpr isIntegrableAt(IExpr condition, IExpr f, IExpr h, IExpr a, IExpr b,
      boolean inside) {
    final IExpr points = realSolutions(condition, a, b, S.LessEqual);
    if (points.isNIL()) {
      return F.NIL;
    }
    for (IExpr p : (IAST) points) {
      if (!p.isNumericFunction(true)) {
        return F.NIL;
      }
      for (String direction : new String[] {"FromAbove", "FromBelow"}) {
        if (p.equals(direction.equals("FromAbove") ? b : a)) {
          // outside of the range
          continue;
        }
        final IExpr limit = engine.evalQuiet(F.Limit(F.Times(F.Subtract(t, p), f), F.Rule(t, p),
            F.Rule(S.Direction, F.stringx(direction))));
        if (!limit.isZero()) {
          final boolean pole = limit.isDirectedInfinity()
              || limit.isNumericFunction(true) && !limit.isIndeterminate();
          return pole && Double.isFinite(numeric(valueAt(h, p))) ? S.False : F.NIL;
        }
      }
      if (!inside && !p.equals(a) && !p.equals(b)) {
        return F.NIL;
      }
    }
    return S.True;
  }

  /** The list of the real solutions between the bounds, or {@link F#NIL}. */
  private @AllowNIL IExpr realSolutions(IExpr equation, IExpr a, IExpr b, IExpr relation) {
    final IASTAppendable conditions = F.And();
    conditions.append(equation);
    if (!a.isDirectedInfinity()) {
      conditions.append(F.binaryAST2(relation, a, t));
    }
    if (!b.isDirectedInfinity()) {
      conditions.append(F.binaryAST2(relation, t, b));
    }
    final IExpr solutions = engine.evalQuiet(F.ternaryAST3(S.SolveValues, conditions, t, S.Reals));
    return solutions.isList() ? solutions : F.NIL;
  }

  /**
   * The points at which the real function <code>h</code> has its largest value, or <code>null</code>
   * if they can't be determined.
   */
  private List<IExpr> maximumPoints(IExpr h, IExpr a, IExpr b) {
    final IExpr derivative = engine.evaluate(F.Simplify(F.D(h, t)));
    final IASTAppendable candidates = F.ListAlloc(4);
    if (!a.isDirectedInfinity()) {
      candidates.append(a);
    }
    if (!b.isDirectedInfinity()) {
      candidates.append(b);
    }
    if (!derivative.isFree(t)) {
      final IExpr critical = realSolutions(F.Equal(derivative, F.C0), a, b, S.LessEqual);
      if (critical.isNIL()) {
        return null;
      }
      for (IExpr point : (IAST) critical) {
        if (!point.isNumericFunction(true)) {
          return null;
        }
        if (!candidates.contains(point)) {
          candidates.append(point);
        }
      }
    }
    double maximum = Double.NEGATIVE_INFINITY;
    final List<IExpr> result = new ArrayList<>();
    for (IExpr point : candidates) {
      final IExpr exact = valueAt(h, point);
      if (exact.isNegativeInfinity()) {
        continue;
      }
      final double value = numeric(exact);
      if (Double.isNaN(value) || Double.isInfinite(value)) {
        return null;
      }
      if (value > maximum + 1.0e-10) {
        maximum = value;
        result.clear();
        result.add(point);
      } else if (value > maximum - 1.0e-10) {
        result.add(point);
      }
    }
    for (IExpr bound : new IExpr[] {a, b}) {
      if (bound.isDirectedInfinity()) {
        // the largest value may only be approached at infinity
        final IExpr limit = engine.evalQuiet(F.Limit(h, F.Rule(t, bound)));
        if (!limit.isNegativeInfinity() && !(numeric(limit) < maximum - 1.0e-10)) {
          return null;
        }
      }
    }
    return result;
  }

  private double numeric(IExpr value) {
    final IExpr number = engine.evalQuiet(F.N(value));
    return number.isReal() ? number.evalf() : Double.NaN;
  }

  /**
   * The sum of the integrals over the neighbourhoods of the <code>points</code>, divided by the
   * exponential function of the maximum.
   *
   * @param small the reciprocal of the large parameter
   */
  private @AllowNIL IExpr contributions(IExpr f, IExpr h, IExpr a, IExpr b, List<IExpr> points,
      int n, IExpr small) {
    final List<IRational> powers = new ArrayList<>();
    final List<IExpr> coefficients = new ArrayList<>();
    IRational end = null;
    for (IExpr point : points) {
      for (int side = -1; side <= 1; side += 2) {
        if (point.equals(side < 0 ? a : b)) {
          continue;
        }
        final int m = oneSided(f, h, point, side, n, powers, coefficients);
        if (m == 0) {
          return F.NIL;
        }
        final IRational error = F.QQ(n + 1, m);
        if (end == null || error.compareTo(end) < 0) {
          end = error;
        }
      }
    }
    final TreeMap<IRational, IASTAppendable> sums = new TreeMap<>();
    for (int i = 0; i < powers.size(); i++) {
      if (powers.get(i).compareTo(end) < 0) {
        sums.computeIfAbsent(powers.get(i), k -> F.PlusAlloc(4)).append(coefficients.get(i));
      }
    }
    final IASTAppendable sum = F.PlusAlloc(sums.size());
    sums.forEach((power, coefficient) -> sum
        .append(F.Times(F.Simplify(coefficient), F.Power(small, power))));
    return engine.evaluate(sum);
  }

  /**
   * One side of the maximum at <code>c</code> with <code>h(c+side*s) == h(c)-a*s^m+...</code>: the
   * substitution <code>s == r*u</code> with <code>r^m</code> as reciprocal of the large parameter
   * gives a series in <code>r</code> with integrals of <code>u^k*E^(-a*u^m)</code>.
   *
   * @return m, or <code>0</code> if the series isn't found
   */
  private int oneSided(IExpr f, IExpr h, IExpr c, int side, int n, List<IRational> powers,
      List<IExpr> coefficients) {
    final ISymbol r = F.Dummy("r");
    final ISymbol u = F.Dummy("u");
    final IExpr moved = F.Plus(c, F.Times(F.ZZ(side), r));
    int m = 0;
    IExpr scale = F.C0;
    IExpr derivative = h;
    while (m < 2 * MORE_ORDERS && scale.isZero()) {
      m++;
      derivative = engine.evaluate(F.D(derivative, t));
      scale = engine.evaluate(F.Simplify(F.Times(F.QQ(m % 2 == 1 ? -side : -1, 1L),
          F.Power(F.Factorial(F.ZZ(m)), F.CN1), valueAt(derivative, c))));
    }
    if (!scale.isPositiveResult()) {
      return 0;
    }
    final IExpr local =
        normalSeries(F.Subtract(F.subst(h, t, moved), F.subst(h, t, c)), r, m + n);
    if (local.isNIL()) {
      return 0;
    }
    // the exponent without its leading term, divided by r^m
    final IExpr rest = engine.evaluate(F.Expand(F.Times(F.Power(r, F.ZZ(-m)),
        F.Plus(local, F.Times(scale, F.Power(r, F.ZZ(m)))))));
    final IExpr[] exponent = {F.C0};
    final IAST terms = rest.isPlus() ? (IAST) rest : F.List(rest);
    final IASTAppendable scaled = F.PlusAlloc(terms.argSize());
    for (IExpr term : terms) {
      if (!term.isZero()) {
        final int k = engine.evaluate(F.Exponent(term, r)).toIntDefault();
        scaled.append(F.Times(term, F.Power(u, F.ZZ(k + m))));
      }
    }
    exponent[0] = engine.evaluate(scaled);
    final IExpr amplitude = normalSeries(F.subst(f, t, moved), r, n);
    if (amplitude.isNIL()) {
      return 0;
    }
    final IExpr factor = normalSeries(F.Exp(exponent[0]), r, n);
    if (factor.isNIL()) {
      return 0;
    }
    final IExpr product = engine.evaluate(F.Expand(
        F.Times(F.PowerExpand(F.subst(amplitude, r, F.Times(r, u))), factor)));
    for (IExpr term : product.isPlus() ? (IAST) product : F.List(product)) {
      if (term.isZero()) {
        continue;
      }
      IExpr rPower = F.C0;
      IExpr uPower = F.C0;
      final IASTAppendable coefficient = F.TimesAlloc(4);
      for (IExpr part : term.isTimes() ? (IAST) term : F.List(term)) {
        if (part.equals(r) || part.isPower() && part.base().equals(r)) {
          rPower = part.equals(r) ? F.C1 : part.exponent();
        } else if (part.equals(u) || part.isPower() && part.base().equals(u)) {
          uPower = part.equals(u) ? F.C1 : part.exponent();
        } else if (part.isFree(r) && part.isFree(u)) {
          coefficient.append(part);
        } else {
          return 0;
        }
      }
      if (!rPower.isRational() || !uPower.isRational()
          || ((IRational) uPower).compareTo(F.CN1) <= 0) {
        // a logarithm or a singularity which can't be integrated
        return 0;
      }
      if (((IRational) rPower).compareTo(F.ZZ(n)) >= 0) {
        continue;
      }
      final IRational beta = ((IRational) uPower).add(F.C1).divideBy(F.ZZ(m));
      powers.add(((IRational) rPower).add(F.C1).divideBy(F.ZZ(m)));
      coefficients.add(F.Times(coefficient, F.QQ(1L, m), F.Gamma(beta),
          F.Power(scale, beta.negate())));
    }
    return m;
  }

  private @AllowNIL IExpr normalSeries(IExpr expr, ISymbol r, int n) {
    final IExpr series =
        engine.evaluate(F.Normal(F.Series(engine.evaluate(expr), F.List(r, F.C0, F.ZZ(n)))));
    return series.isFree(S.Series) && series.isFree(S.SeriesData) ? series : F.NIL;
  }
}
