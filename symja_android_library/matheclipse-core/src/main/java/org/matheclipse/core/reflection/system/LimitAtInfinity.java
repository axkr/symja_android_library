package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Limits at <code>Infinity</code> and <code>-Infinity</code> which are decided by comparing the
 * absolute values of terms.
 *
 * <ul>
 * <li>Rational functions of the variable <code>x</code> and of powers <code>b^(k*x+c)</code> with a
 * constant base <code>b</code> of any sign or phase, where the base may contain parameters about
 * which something is assumed: <code>(1-r^n)/(1-r)</code> for <code>-1&lt;r&lt;1</code>.
 * <li>Hypergeometric functions whose parameters run to infinity, also with an argument which grows in
 * proportion to them, and <code>Gamma(u,z)</code> with <code>u</code> and <code>z</code>
 * in proportion.
 * <li>Functions of a small argument, like <code>Sin((-1/3)^x)</code>.
 * <li>Sums of oscillating terms which tend to <code>0</code>, like
 * <code>BesselJ(1,x)+BesselY(2,x)</code>.
 * <li>Partial sums and products with the variable as the upper bound only.
 * </ul>
 */
final class LimitAtInfinity {

  private static final long DECISION_MILLIS = 1000;

  private static final long TOGETHER_MILLIS = 1000;

  private static final long SERIES_MILLIS = 5000;

  /** The arguments and the precision at which a result is confirmed. */
  private static final int[] CONFIRMING_POINTS = {15, 30, 60};
  private static final int CONFIRMING_DIGITS = 200;
  private static final double CONFIRMED_ERROR = 1.0e-20;

  /** The most terms of a numerator or a denominator whose growth is compared. */
  private static final int MAX_TERMS = 40;

  /** <code>coefficient*Product(bases^x)*x^degree</code>. */
  private static final class Term {
    final IExpr expr;
    IExpr coefficient = F.C1;
    IExpr degree = F.C0;
    /** The exponents <code>k</code> of the powers <code>b^(k*x)</code> by their base. */
    final Map<IExpr, IExpr> bases = new LinkedHashMap<IExpr, IExpr>();

    Term(IExpr expr) {
      this.expr = expr;
    }
  }

  private final ISymbol x;
  private final IExpr assumptions;
  private final EvalEngine engine;

  private LimitAtInfinity(ISymbol x, IExpr assumptions, EvalEngine engine) {
    this.x = x;
    this.assumptions = assumptions;
    this.engine = engine;
  }

  /**
   * @param rule <code>x-&gt;Infinity</code> or <code>x-&gt;-Infinity</code>
   * @param assumptions the assumptions of the limit or {@link F#NIL}
   * @return {@link F#NIL} if the function is of another kind, and {@link S#$Failed} if the result
   *         of another method must be confirmed by {@link #isConfirmed}
   */
  static @AllowNIL IExpr limit(IExpr function, IAST rule, IExpr assumptions, EvalEngine engine) {
    if (!rule.arg1().isSymbol() || function.isFree(rule.arg1(), true)) {
      return F.NIL;
    }
    final ISymbol x = (ISymbol) rule.arg1();
    final boolean fromBelow = rule.arg2().isNegativeInfinity();
    if (!fromBelow && !rule.arg2().isInfinity()) {
      return F.NIL;
    }
    final IExpr f = fromBelow ? engine.evalQuiet(F.subst(function, x, F.Negate(x))) : function;
    final LimitAtInfinity limit = new LimitAtInfinity(x, assumptions, engine);
    IExpr result = limit.partialSum(f);
    if (result.isNIL()) {
      result = limit.decaying(f);
    }
    if (result.isNIL()) {
      result = limit.sign(f);
    }
    if (result.isNIL()) {
      result = limit.uniform(f);
    }
    if (result.isNIL()) {
      result = limit.hypergeometric(f);
    }
    if (result.isNIL()) {
      result = limit.incompleteGamma(f);
    }
    if (result.isNIL()) {
      result = limit.exponentials(f);
    }
    return result;
  }

  /**
   * Test numerically if the function approaches <code>value</code>. Other methods may replace a
   * function by its largest term, although the largest terms of the sum cancel.
   *
   * @return <code>false</code> if that can't be decided, e.g. for a function with parameters
   */
  static boolean isConfirmed(IExpr function, IAST rule, IExpr value, EvalEngine engine) {
    final boolean infinite = value.isInfinity() || value.isNegativeInfinity();
    if (value.isNIL() || !infinite && !value.isNumericFunction(true)) {
      return false;
    }
    final int sign = rule.arg2().isNegativeInfinity() ? -1 : 1;
    final double[] samples = new double[CONFIRMING_POINTS.length];
    for (int i = 0; i < samples.length; i++) {
      final IExpr f = F.subst(function, rule.arg1(), F.ZZ(sign * CONFIRMING_POINTS[i]));
      final IExpr difference = infinite //
          ? value.isInfinity() ? f : F.Negate(f)
          : F.Abs(F.Subtract(f, value));
      final IExpr sample = TimeLimits.callOrNil(engine,
          () -> engine.evalQuiet(F.N(difference, F.ZZ(CONFIRMING_DIGITS))), SERIES_MILLIS);
      if (!sample.isReal()) {
        return false;
      }
      samples[i] = sample.evalf();
    }
    if (infinite) {
      // the points are doubled: the steps of a function with a limit would become smaller
      final double step = samples[1] - samples[0];
      return step > 0.0 && samples[2] - samples[1] >= 0.75 * step;
    }
    return samples[2] < CONFIRMED_ERROR
        || samples[1] <= 0.75 * samples[0] && samples[2] <= 0.75 * samples[1];
  }

  /**
   * <code>Sum(f(k),{k,a,x})</code> and <code>Product(f(k),{k,a,x})</code>: the limit is the
   * infinite sum or product, if it has a value.
   */
  private @AllowNIL IExpr partialSum(IExpr f) {
    if (!f.isAST(S.Sum, 3) && !f.isAST(S.Product, 3)) {
      return F.NIL;
    }
    final IExpr iterator = f.second();
    if (!iterator.isList3() || !f.first().isFree(x) || !iterator.second().isFree(x)
        || !iterator.last().equals(x)) {
      return F.NIL;
    }
    final IAST infinite =
        ((IAST) f).setAtCopy(2, ((IAST) iterator).setAtCopy(3, F.CInfinity));
    final IExpr value =
        TimeLimits.callOrNil(engine, () -> engine.evalQuiet(infinite), SERIES_MILLIS);
    return value.isPresent() && value.isFree(h -> h == S.Sum || h == S.Product, true)
        && value.isIndeterminateFree() ? value : F.NIL;
  }

  /**
   * A sum with Bessel or Airy functions: the terms with these functions which are
   * <code>O(x^e)</code> for a negative <code>e</code> are dropped.
   */
  private @AllowNIL IExpr decaying(IExpr f) {
    if (!f.has(e -> isDecaying(e), true)) {
      return F.NIL;
    }
    final IExpr sum = engine.evalQuiet(F.Expand(f));
    final IASTAppendable[] terms = (sum.isPlus() ? (IAST) sum : F.unaryAST1(S.Plus, sum))
        .filter(term -> isDecayingTerm(term));
    if (terms[0].isEmpty()) {
      return F.NIL;
    }
    return terms[1].isEmpty() ? F.C0 : limitOf(terms[1].oneIdentity0());
  }

  private boolean isDecayingTerm(IExpr term) {
    boolean decaying = false;
    double order = 0.0;
    for (IExpr factor : term.isTimes() ? (IAST) term : F.unaryAST1(S.Times, term)) {
      if (factor.isFree(x, true)) {
        continue;
      }
      final boolean isPower = factor.isPower() && factor.exponent().isRational();
      final IExpr base = isPower ? factor.base() : factor;
      final double exponent = isPower ? factor.exponent().evalf() : 1.0;
      if (base.equals(x)) {
        order += exponent;
      } else if (exponent > 0.0 && isDecaying(base)) {
        decaying = true;
        order -= exponent * (base.isAST2() ? 0.5 : 0.25);
      } else if (exponent <= 0.0 || !(base.isSin() || base.isCos())
          || !hasRealSlope(base.first(), false)) {
        return false;
      }
    }
    return decaying && order < -1.0e-6;
  }

  /** A Bessel function is <code>O(x^(-1/2))</code> and an Airy function <code>O(x^(-1/4))</code>. */
  private boolean isDecaying(IExpr e) {
    return (e.isAST(S.BesselJ, 3) || e.isAST(S.BesselY, 3) || e.isAST(S.HankelH1, 3)
        || e.isAST(S.HankelH2, 3)) && e.first().isFree(x) && hasRealSlope(e.second(), false)
        || (e.isAST(S.AiryAi, 2) || e.isAST(S.AiryBi, 2)) && hasRealSlope(e.first(), true);
  }

  private boolean hasRealSlope(IExpr argument, boolean negative) {
    final IExpr[] linear = argument.linear(x);
    return linear != null && (!negative && linear[1].isPositiveResult()
        || linear[1].isNegativeResult());
  }

  /**
   * <code>c*Sign(g)</code> for a function <code>g</code> with hypergeometric or incomplete gamma
   * functions: <code>Sign</code> is continuous except at <code>0</code>.
   */
  private @AllowNIL IExpr sign(IExpr f) {
    final IAST factors = f.isTimes() ? (IAST) f : F.unaryAST1(S.Times, f);
    final int position = factors.indexOf(e -> e.isAST(S.Sign, 2) && !e.isFree(x));
    if (position < 0) {
      return F.NIL;
    }
    final IExpr g = factors.get(position).first();
    if (!factors.removeAtCopy(position).isFree(x)
        || g.isFree(e -> isRegularHypergeometric(e) || isIncompleteGamma(e), true)) {
      return F.NIL;
    }
    final IExpr value = limitOf(g);
    return value.isPresent() && (value.isDirectedInfinity() && !value.isComplexInfinity()
        || value.isNumericFunction(true) && !value.isPossibleZero(true))
            ? engine.evalQuiet(factors.setAtCopy(position, F.Sign(value)))
            : F.NIL;
  }

  /**
   * Hypergeometric functions with lower parameters which are linear in <code>x</code>: they are
   * replaced by the first terms of their series, whose <code>k</code>-th term is
   * <code>O(x^(-k))</code>. The limit is used if two truncations agree. The same series stands for
   * <code>Gamma(u)-Gamma(u,z)</code>, in which the large terms cancel for <code>u-&gt;Infinity</code>.
   */
  private @AllowNIL IExpr hypergeometric(IExpr f) {
    if (!f.has(e -> isRegularHypergeometric(e) || isLowerGamma(e), true)) {
      return F.NIL;
    }
    final IAST rule = F.Rule(x, F.CInfinity);
    IExpr previous = F.NIL;
    for (int terms = 3; terms <= 4; terms++) {
      final int n = terms;
      final IExpr truncated = F.subst(f, e -> isRegularHypergeometric(e) ? series(e, n)
          : isLowerGamma(e) ? lowerGammaSeries((IAST) e, n) : F.NIL);
      if (truncated.has(e -> e.isAST() && isHypergeometric(e) && !e.isFree(x), true)) {
        return F.NIL;
      }
      final IExpr value = TimeLimits.callOrNil(engine,
          () -> engine.evalQuiet(F.Limit(truncated, rule)), SERIES_MILLIS);
      if (value.isNIL() || !value.isFree(S.Limit, true) || !value.isIndeterminateFree()) {
        return S.$Failed;
      }
      if (previous.isPresent()) {
        return previous.equals(value) ? value : S.$Failed;
      }
      previous = value;
    }
    return F.NIL;
  }

  /**
   * Functions <code>g</code> which are asymptotic to <code>c*h</code> for a constant <code>c</code>
   * and a simpler function <code>h</code>: the limit is calculated for <code>c*h</code> with a
   * symbol <code>c</code>. If it is finite for all <code>c</code>, the large terms don't cancel for
   * the value of <code>c</code> only.
   */
  private @AllowNIL IExpr uniform(IExpr f) {
    final Map<IExpr, IExpr> values = new LinkedHashMap<IExpr, IExpr>();
    final IExpr scaled = uniform(f, values, 0);
    if (scaled.isNIL()) {
      return S.$Failed;
    }
    if (values.isEmpty()) {
      return F.NIL;
    }
    IExpr value = limitOf(scaled);
    if (value.isPresent() && value.isFree(e -> e.isDirectedInfinity(), true)) {
      for (Map.Entry<IExpr, IExpr> c : values.entrySet()) {
        value = F.subst(value, c.getKey(), c.getValue());
      }
      value = engine.evalQuiet(value);
      if (value.isIndeterminateFree() && !value.isDirectedInfinity()) {
        return value;
      }
    }
    final IExpr infinite = infiniteForAll(scaled, values);
    if (infinite.isPresent()) {
      return infinite;
    }
    if (f.isFree(e -> isLowerGammaOfTwoLargeArguments(e), true)) {
      return S.$Failed;
    }
    // the first terms cancel
    IExpr previous = F.NIL;
    for (int terms = 3; terms <= 4; terms++) {
      final IExpr truncated = uniform(f, new LinkedHashMap<IExpr, IExpr>(), terms);
      value = truncated.isPresent() ? limitOf(F.PowerExpand(truncated)) : F.NIL;
      if (value.isNIL() || previous.isPresent() && !previous.equals(value)) {
        return S.$Failed;
      }
      previous = value;
    }
    return previous;
  }

  /**
   * <code>Infinity</code> or <code>-Infinity</code> if this is the limit for the
   * <code>values</code> of the symbols, and also if any one of them is halved or doubled: the large
   * terms don't cancel then. In <code>c1*Gamma(x)-c2*Gamma(x)+x</code> they cancel for
   * <code>c1==c2</code>, which stays true if both are doubled.
   */
  private @AllowNIL IExpr infiniteForAll(IExpr scaled, Map<IExpr, IExpr> values) {
    final IExpr result = limitWithFactor(scaled, values, F.NIL, F.C1);
    if (!result.isInfinity() && !result.isNegativeInfinity()) {
      return F.NIL;
    }
    for (IExpr symbol : values.keySet()) {
      for (IExpr factor : new IExpr[] {F.C1D2, F.C2}) {
        if (!result.equals(limitWithFactor(scaled, values, symbol, factor))) {
          return F.NIL;
        }
      }
    }
    return result;
  }

  /** The limit for the values of the symbols, where the one of <code>symbol</code> is scaled. */
  private @AllowNIL IExpr limitWithFactor(IExpr scaled, Map<IExpr, IExpr> values, IExpr symbol,
      IExpr factor) {
    return limitOf(F.subst(scaled, e -> {
      final IExpr value = values.get(e);
      return value == null ? F.NIL : e.equals(symbol) ? F.Times(factor, value) : value;
    }));
  }

  /**
   * @param values the values of the symbols <code>c</code>
   * @param terms if not <code>0</code>, only differences <code>Gamma(u)-Gamma(u,z)</code> are
   *        replaced, by this number of terms
   * @return {@link F#NIL} if a function has no known asymptotic form
   */
  private @AllowNIL IExpr uniform(IExpr f, Map<IExpr, IExpr> values, int terms) {
    final boolean[] unknown = new boolean[1];
    final boolean isGamma = f.has(e -> isGammaOfTwoLargeArguments(e), true);
    final IExpr result = F.subst(f, e -> {
      if (unknown[0] || !e.isAST() || e.isFree(x)) {
        return F.NIL;
      }
      final IExpr[] pair;
      if (isLowerGammaOfTwoLargeArguments(e)) {
        pair = lowerGamma((IAST) e, terms);
      } else if (isGammaOfTwoLargeArguments(e)) {
        pair = terms > 0 ? null : upperGamma(e);
      } else if (isHypergeometric(e) && !isRegularHypergeometric(e)) {
        pair = terms > 0 ? null : proportionalHypergeometric(e);
        if (pair == null && ((IAST) e).removeFromEnd(((IAST) e).argSize()).isFree(x)) {
          // the other methods know the behaviour for a large argument only
          return F.NIL;
        }
      } else if (isLinearAtZero(e) && e.has(p -> isUndecidedExponential(p), false)) {
        if (terms > 0 || !limitOf(e.first()).isZero()) {
          return F.NIL;
        }
        pair = new IExpr[] {e.first(), F.C1};
      } else {
        return isGamma ? gammaOfFactorial(e) : F.NIL;
      }
      if (pair == null) {
        unknown[0] = true;
        return F.NIL;
      }
      if (terms > 0) {
        return pair[0];
      }
      final IExpr c = F.Dummy(EvalEngine.uniqueName("c$"));
      values.put(c, pair[1]);
      return F.Times(c, pair[0]);
    });
    return unknown[0] ? F.NIL : result;
  }

  private boolean isLowerGammaOfTwoLargeArguments(IExpr e) {
    return isDifferenceOfGamma(e) && isGammaOfTwoLargeArguments(gammaOf(e.second()));
  }

  /** Test for a function which is asymptotic to its argument at <code>0</code>. */
  private static boolean isLinearAtZero(IExpr e) {
    return e.isSin() || e.isTan() || e.isArcSin() || e.isArcTan() || e.isAST(S.Sinh, 2)
        || e.isAST(S.Tanh, 2) || e.isAST(S.ArcSinh, 2) || e.isAST(S.ArcTanh, 2);
  }

  /** Test for <code>Gamma(u,z)</code> in which <code>u</code> and <code>z</code> aren't constant. */
  private boolean isGammaOfTwoLargeArguments(IExpr e) {
    if (!e.isAST(S.Gamma, 3) || e.second().isFree(x)) {
      return false;
    }
    final IExpr[] linear = e.first().linear(x);
    return linear != null && linear[1].isPositiveResult();
  }

  /** The limit of <code>z/u</code> if it is a real number, or {@link F#NIL}. */
  private @AllowNIL IExpr proportion(IExpr z, IExpr u) {
    final IExpr quotient = limitOf(F.Divide(z, u));
    return quotient.isPresent() && !quotient.isDirectedInfinity() && quotient.isRealResult()
        ? quotient
        : F.NIL;
  }

  /**
   * <code>Gamma(u,z)/Gamma(u)</code> tends to <code>1</code> for <code>z/u-&gt;r</code> with
   * <code>0&lt;=r&lt;1</code>, to <code>0</code> for <code>r&gt;1</code>, and to <code>1/2</code> if
   * the difference <code>z-u</code> is bounded.
   */
  private IExpr[] upperGamma(IExpr e) {
    final IExpr u = e.first();
    final IExpr z = e.second();
    final IExpr r = proportion(z, u);
    if (r.isNIL() || !r.isPositiveResult() && !(r.isZero() && limitOf(z).isInfinity())) {
      return null;
    }
    final IExpr value;
    if (engine.evalTrue(F.Less(r, F.C1))) {
      value = F.C1;
    } else if (engine.evalTrue(F.Greater(r, F.C1))) {
      value = F.C0;
    } else if (r.isOne() && engine.evalQuiet(F.Expand(F.Subtract(z, u))).isFree(x)) {
      value = F.C1D2;
    } else {
      return null;
    }
    return new IExpr[] {F.Gamma(u), value};
  }

  /**
   * <code>Gamma(u)-Gamma(u,z) == z^u*E^(-z)/u*s</code> with
   * <code>s=Hypergeometric1F1(1,u+1,z)</code>. With <code>t=z/u</code> the differential equation
   * <code>s*(1-t)+t/u*D(s,t)==1</code> gives the coefficients of the series of <code>s</code> in
   * powers of <code>1/u</code>: <code>1/(1-t)</code>, and <code>-t*a'(t)/(1-t)</code> after
   * <code>a(t)</code>. The series is asymptotic if <code>t</code> tends to a number less than
   * <code>1</code>.
   *
   * @param terms the number of terms of the series, or <code>0</code> for the limit of
   *        <code>s</code> as a separate factor
   */
  private IExpr[] lowerGamma(IAST difference, int terms) {
    final IExpr incomplete = gammaOf(difference.arg2());
    final IExpr u = incomplete.first();
    final IExpr z = incomplete.second();
    final IExpr r = proportion(z, u);
    if (r.isPresent() && terms == 0 && engine.evalTrue(F.Greater(r, F.C1))) {
      // Gamma(u,z)/Gamma(u) tends to 0
      return new IExpr[] {difference.arg1().isTimes() ? F.Negate(F.Gamma(u)) : F.Gamma(u), F.C1};
    }
    if (r.isNIL() || !engine.evalTrue(F.Less(r, F.C1))) {
      return null;
    }
    IExpr power = F.Power(z, u);
    if (z.isTimes() && z.first().isReal()) {
      // (-x/2)^u is (1/2)^u*(-x)^u
      final IExpr modulus = z.first().abs();
      power = F.Times(F.Power(modulus, u), F.Power(F.Divide(z, modulus), u));
    }
    final IExpr factor = F.Times(difference.arg1().isTimes() ? F.CN1 : F.C1, power,
        F.Exp(F.Negate(z)), F.Power(u, F.CN1));
    if (terms == 0) {
      return new IExpr[] {factor, engine.evaluate(F.Power(F.Subtract(F.C1, r), F.CN1))};
    }
    final ISymbol t = F.Dummy(EvalEngine.uniqueName("t$"));
    final IExpr quotient = engine.evaluate(F.Together(F.Divide(z, u)));
    final IASTAppendable series = F.PlusAlloc(terms);
    IExpr coefficient = F.Power(F.Subtract(F.C1, t), F.CN1);
    for (int n = 0; n < terms; n++) {
      series.append(F.Times(F.subst(coefficient, t, quotient), F.Power(u, F.ZZ(-n))));
      coefficient = engine.evaluate(F.Together(
          F.Times(F.CN1, t, F.D(coefficient, t), F.Power(F.Subtract(F.C1, t), F.CN1))));
    }
    return new IExpr[] {F.Times(factor, engine.evaluate(F.Together(series))), F.C1};
  }

  /**
   * The limit of a hypergeometric function in which parameters or the argument <code>z</code> grow
   * with <code>x</code>: the <code>k</code>-th term has the factor
   * <code>(z*a1*a2*.../(b1*b2*...))^k</code> with the large upper parameters <code>a</code> and the
   * large lower parameters <code>b</code>. If its base tends to <code>r</code> and the series
   * converges uniformly, the limit is the function of <code>r</code> without these parameters.
   *
   * @return <code>null</code> for another function
   */
  private IExpr[] proportionalHypergeometric(IExpr e) {
    final IAST[] parameters = parameters(e);
    if (parameters == null) {
      return null;
    }
    final IExpr z = ((IAST) e).last();
    final IASTAppendable upper = F.ListAlloc(parameters[0].argSize());
    final IASTAppendable largeUpper = F.ListAlloc(parameters[0].argSize());
    final IASTAppendable lower = F.ListAlloc(parameters[1].argSize());
    final IASTAppendable largeLower = F.ListAlloc(parameters[1].argSize());
    if (!split(parameters[0], upper, largeUpper) || !split(parameters[1], lower, largeLower)
        || largeUpper.argSize() > largeLower.argSize()
        || lower.exists(b -> !b.isNumericFunction(true) || b.isInteger() && !b.isPositive())) {
      return null;
    }
    // (a)_k/(b)_k is less than Max(1,a/b)^k
    final IASTAppendable argument = F.TimesAlloc(5);
    final IASTAppendable bound = F.TimesAlloc(5);
    argument.append(z);
    bound.append(z);
    for (int i = 1; i <= largeLower.argSize(); i++) {
      final IExpr reciprocal = F.Power(largeLower.get(i), F.CN1);
      argument.append(reciprocal);
      if (i <= largeUpper.argSize()) {
        argument.append(largeUpper.get(i));
        final IExpr quotient = proportion(largeUpper.get(i), largeLower.get(i));
        if (quotient.isNIL()) {
          return null;
        }
        bound.append(engine.evalTrue(F.Greater(quotient, F.C1)) ? quotient : F.C1);
      } else {
        bound.append(reciprocal);
      }
    }
    final IExpr r = proportion(argument, F.C1);
    final IExpr rho = proportion(bound, F.C1);
    if (r.isNIL() || rho.isNIL()) {
      return null;
    }
    final int p = upper.argSize();
    final int q = lower.argSize();
    if (p > q && !(p == q + 1 && engine.evalTrue(F.Less(F.Abs(rho), F.C1)))
        // Hypergeometric1F1(a,b,z) is asymptotic to (1-z/b)^(-a) for z/b<1
        && !(p == 1 && q == 0 && largeUpper.isEmpty() && engine.evalTrue(F.Less(r, F.C1)))) {
      return null;
    }
    return new IExpr[] {F.C1, engine.evaluate(q == 0 && p <= 1 //
        ? p == 0 ? F.Exp(r) : F.Power(F.Subtract(F.C1, r), F.Negate(upper.arg1()))
        : F.HypergeometricPFQ(upper, lower, r))};
  }

  /**
   * Split the parameters into the ones without <code>x</code> and the ones which go to infinity.
   *
   * @return <code>false</code> if there is another parameter
   */
  private boolean split(IAST parameters, IASTAppendable constant, IASTAppendable large) {
    for (IExpr parameter : parameters) {
      if (parameter.isFree(x)) {
        constant.append(parameter);
        continue;
      }
      final IExpr[] linear = parameter.linear(x);
      if (linear == null || !linear[1].isPositiveResult()) {
        return false;
      }
      large.append(parameter);
    }
    return true;
  }

  private static boolean isHypergeometric(IExpr e) {
    final IExpr head = e.head();
    return head == S.Hypergeometric0F1 || head == S.Hypergeometric1F1 || head == S.Hypergeometric2F1
        || head == S.HypergeometricPFQ;
  }

  /** The upper and the lower parameters of a hypergeometric function, or <code>null</code>. */
  private static IAST[] parameters(IExpr e) {
    if (e.isAST(S.Hypergeometric0F1, 3)) {
      return new IAST[] {F.CEmptyList, F.List(e.first())};
    }
    if (e.isAST(S.Hypergeometric1F1, 4)) {
      return new IAST[] {F.List(e.first()), F.List(e.second())};
    }
    if (e.isAST(S.Hypergeometric2F1, 5)) {
      final IAST ast = (IAST) e;
      return new IAST[] {F.List(ast.arg1(), ast.arg2()), F.List(ast.arg3())};
    }
    if (e.isAST(S.HypergeometricPFQ, 4) && e.first().isList() && e.second().isList()) {
      return new IAST[] {(IAST) e.first(), (IAST) e.second()};
    }
    return null;
  }

  /**
   * Test for a hypergeometric function which contains <code>x</code> only in lower parameters which
   * go to infinity, and whose series converges uniformly in them.
   */
  private boolean isRegularHypergeometric(IExpr e) {
    if (!e.isAST() || e.isFree(x)) {
      return false;
    }
    final IAST[] parameters = parameters(e);
    if (parameters == null) {
      return false;
    }
    final IExpr z = ((IAST) e).last();
    if (!z.isFree(x) || !parameters[0].isFree(x)) {
      return false;
    }
    boolean unbounded = false;
    for (IExpr b : parameters[1]) {
      if (b.isFree(x)) {
        if (!b.isNumericFunction(true) || (b.isInteger() && !b.isPositive())) {
          return false;
        }
      } else {
        final IExpr[] linear = b.linear(x);
        if (linear == null || !linear[1].isPositiveResult()) {
          return false;
        }
        unbounded = true;
      }
    }
    final int p = parameters[0].argSize();
    final int q = parameters[1].argSize();
    if (!unbounded || p <= q) {
      return unbounded;
    }
    // the series converges for Abs(z)<1; for Hypergeometric2F1 it is asymptotic off the branch cut
    return p == q + 1 && z.isNumericFunction(true)
        && (engine.evalTrue(F.Less(F.Abs(z), F.C1)) || (p == 2 && z.isNegativeResult()));
  }

  /**
   * Test for <code>+/-(Gamma(u)-Gamma(u,z))</code> with <code>u-&gt;Infinity</code> and a constant
   * <code>z</code>.
   */
  private boolean isLowerGamma(IExpr e) {
    return isDifferenceOfGamma(e) && gammaOf(e.second()).second().isFree(x);
  }

  /** Test for <code>+/-(Gamma(u)-Gamma(u,z))</code> with <code>u-&gt;Infinity</code>. */
  private boolean isDifferenceOfGamma(IExpr e) {
    if (!e.isPlus() || e.argSize() != 2 || e.isFree(x)) {
      return false;
    }
    final IExpr complete = gammaOf(e.first());
    final IExpr incomplete = gammaOf(e.second());
    if (!complete.isAST(S.Gamma, 2) || !incomplete.isAST(S.Gamma, 3)
        || (complete == e.first()) == (incomplete == e.second())
        || !complete.first().equals(incomplete.first())) {
      return false;
    }
    final IExpr[] linear = complete.first().linear(x);
    return linear != null && linear[1].isPositiveResult();
  }

  /**
   * <code>Gamma(u,z)</code> with <code>u-&gt;Infinity</code> and a constant <code>z</code> is
   * <code>Gamma(u)</code> up to a factor <code>1+O(z^u/Gamma(u+1))</code>. The limit is calculated
   * for <code>c*Gamma(u)</code> with another <code>c</code> for every function: if it is finite
   * for all <code>c</code>, the large terms don't cancel for <code>c=1</code> only, and its value
   * for <code>c=1</code> is the limit. If they cancel, the difference
   * <code>Gamma(u)-Gamma(u,z)</code> is replaced by the first terms of its series.
   */
  private @AllowNIL IExpr incompleteGamma(IExpr f) {
    if (!f.has(e -> isIncompleteGamma(e), true)) {
      return F.NIL;
    }
    final Map<IExpr, IExpr> factors = new LinkedHashMap<IExpr, IExpr>();
    IExpr value = limitOf(F.subst(f, e -> isIncompleteGamma(e)
        ? F.Times(factors.computeIfAbsent(e, g -> F.Dummy(EvalEngine.uniqueName("c$"))),
            F.Gamma(e.first()))
        : gammaOfFactorial(e)));
    if (value.isPresent() && value.isFree(e -> e.isDirectedInfinity(), true)) {
      for (IExpr c : factors.values()) {
        value = F.subst(value, c, F.C1);
      }
      final IExpr limit = engine.evalQuiet(value);
      if (limit.isIndeterminateFree() && !limit.isDirectedInfinity()) {
        return limit;
      }
    }
    if (!factors.keySet().stream().allMatch(e -> e.second().isPositiveResult())) {
      return factors.size() > 1 ? S.$Failed : F.NIL;
    }
    IExpr previous = F.NIL;
    for (int terms = 2; terms <= 3; terms++) {
      final int n = terms;
      value = limitOf(F.subst(f, e -> isIncompleteGamma(e)
          ? F.Subtract(F.Gamma(e.first()), lowerGammaSeries(e.first(), e.second(), n))
          : gammaOfFactorial(e)));
      if (value.isNIL() || previous.isPresent() && !previous.equals(value)) {
        return S.$Failed;
      }
      previous = value;
    }
    return previous;
  }

  private static @AllowNIL IExpr gammaOfFactorial(IExpr e) {
    return e.isAST(S.Factorial, 2) ? F.Gamma(F.Plus(e.first(), F.C1)) : F.NIL;
  }

  /** The limit of the expanded function, or {@link F#NIL} if it isn't found. */
  private @AllowNIL IExpr limitOf(IExpr f) {
    final IExpr expanded = engine.evalQuiet(F.Expand(f));
    final IExpr value = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Limit(expanded, F.Rule(x, F.CInfinity))), SERIES_MILLIS);
    return value.isPresent() && value.isFree(S.Limit, true) && value.isIndeterminateFree() ? value
        : F.NIL;
  }

  private boolean isIncompleteGamma(IExpr e) {
    if (!e.isAST(S.Gamma, 3) || !e.second().isFree(x)) {
      return false;
    }
    final IExpr[] linear = e.first().linear(x);
    return linear != null && linear[1].isPositiveResult();
  }

  /** <code>g</code> for <code>-g</code>, otherwise the expression itself. */
  private static IExpr gammaOf(IExpr e) {
    return e.isTimes2() && e.first().isMinusOne() ? e.second() : e;
  }

  private static IExpr lowerGammaSeries(IAST difference, int terms) {
    final IAST incomplete = (IAST) gammaOf(difference.arg2());
    return F.Times(difference.arg1().isTimes() ? F.CN1 : F.C1,
        lowerGammaSeries(incomplete.arg1(), incomplete.arg2(), terms));
  }

  /**
   * The first terms of <code>Gamma(u)-Gamma(u,z) ==
   * z^u*E^(-z)*Sum(z^k/Pochhammer(u,k+1),{k,0,Infinity})</code>.
   */
  private static IExpr lowerGammaSeries(IExpr u, IExpr z, int terms) {
    return F.Times(F.Power(z, u), F.Exp(F.Negate(z)), F.Power(u, F.CN1),
        series(F.Hypergeometric1F1(F.C1, F.Plus(u, F.C1), z), terms));
  }

  private static IExpr series(IExpr e, int terms) {
    final IAST[] parameters = parameters(e);
    final IExpr z = ((IAST) e).last();
    final IASTAppendable sum = F.PlusAlloc(terms);
    for (int k = 0; k < terms; k++) {
      final IExpr n = F.ZZ(k);
      final IASTAppendable term = F.TimesAlloc(8);
      for (int i = 0; i < k; i++) {
        final IExpr shift = F.ZZ(i);
        parameters[0].forEach(a -> term.append(F.Plus(a, shift)));
        parameters[1].forEach(b -> term.append(F.Power(F.Plus(b, shift), F.CN1)));
      }
      term.append(F.Power(z, n));
      term.append(F.Power(F.Factorial(n), F.CN1));
      sum.append(k == 0 ? F.C1 : term);
    }
    return sum;
  }

  /** Test for <code>b^(k*x+c)</code> with a rational <code>k</code>. */
  private boolean isExponential(IExpr e) {
    if (!e.isPower() || !e.base().isFree(x) || e.exponent().isFree(x)) {
      return false;
    }
    final IExpr[] linear = e.exponent().linear(x);
    return linear != null && linear[1].isRational();
  }

  /** An exponential for which the other methods have no order of growth. */
  private boolean isUndecidedExponential(IExpr e) {
    if (!isExponential(e)) {
      return false;
    }
    final IExpr base = e.base();
    return base.isNumericFunction(true) ? !base.isPositiveResult()
        : assumptions.isPresent() && assumptions.isAST();
  }

  private @AllowNIL IExpr exponentials(IExpr f) {
    if (!f.has(e -> isUndecidedExponential(e), false)) {
      return F.NIL;
    }
    // Log(s) and s^e for a sum s of exponentials: the terms which are too small for the limit are
    // dropped
    if (f.isPower() && !f.base().isFree(x) && !f.exponent().isFree(x)) {
      final List<Term> growth = terms(engine.evalQuiet(F.ExpandAll(f.exponent())));
      final IExpr[] sum = growth == null ? null : relevantTerms(f.base(), growth);
      if (sum == null) {
        return F.NIL;
      }
      final IExpr exponent = limitWithoutExponentials(F.Times(f.exponent(), logarithm(sum)));
      return exponent.isPresent() && !exponent.isDirectedInfinity()
          ? engine.evalQuiet(F.PowerExpand(F.Exp(exponent)))
          : F.NIL;
    }
    if (f.has(e -> isLogOfSum(e), false)) {
      final List<Term> growth = growthOfLogarithms(engine.evalQuiet(F.ExpandAll(f)));
      if (growth == null) {
        return F.NIL;
      }
      final boolean[] unknown = new boolean[1];
      final IExpr logarithms = F.subst(f, e -> {
        if (!isLogOfSum(e)) {
          return F.NIL;
        }
        final IExpr[] sum = relevantTerms(e.first(), growth);
        unknown[0] |= sum == null;
        return sum == null ? F.NIL : logarithm(sum);
      });
      return unknown[0] ? F.NIL : limitWithoutExponentials(logarithms);
    }
    return rational(f);
  }

  private boolean isLogOfSum(IExpr e) {
    return e.isLog() && e.first().isPlus() && !e.isFree(x);
  }

  /** The limit of a function in which no exponential is left which needs the assumptions. */
  private @AllowNIL IExpr limitWithoutExponentials(IExpr f) {
    final IExpr function = engine.evalQuiet(f);
    if (function.isFree(x, true)) {
      return function;
    }
    if (function.has(e -> isUndecidedExponential(e), false)) {
      return F.NIL;
    }
    final IExpr value = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Limit(function, F.Rule(x, F.CInfinity))), SERIES_MILLIS);
    return value.isPresent() && value.isFree(S.Limit, true) && value.isIndeterminateFree() ? value
        : F.NIL;
  }

  /**
   * The growth of the factors of the logarithms in an expanded sum: an error <code>r</code> of
   * <code>Log(s)</code> changes <code>g*Log(s)^p</code> by <code>g*p*Log(s)^(p-1)*r</code>, and
   * <code>Log(s)</code> grows at most like <code>x</code>.
   *
   * @return <code>null</code> if a logarithm has another kind of factor
   */
  private List<Term> growthOfLogarithms(IExpr sum) {
    final List<Term> result = new ArrayList<Term>();
    for (IExpr summand : sum.isPlus() ? (IAST) sum : F.unaryAST1(S.Plus, sum)) {
      if (summand.isFree(e -> isLogOfSum(e), false)) {
        continue;
      }
      final Term term = new Term(summand);
      for (IExpr factor : summand.isTimes() ? (IAST) summand : F.unaryAST1(S.Times, summand)) {
        final boolean isPower = factor.isPower() && factor.exponent().isReal();
        if (isLogOfSum(isPower ? factor.base() : factor)) {
          if (isPower && factor.exponent().isNegative()) {
            return null;
          }
          term.degree = F.Plus(term.degree, isPower ? factor.exponent() : F.C1);
        } else if (!addFactor(term, factor)) {
          return null;
        }
      }
      term.degree = engine.evalQuiet(term.degree);
      result.add(term);
    }
    return result;
  }

  /**
   * The largest term <code>u</code> of a sum of exponentials and the quotient <code>s/u</code>,
   * where <code>s</code> is the sum without the terms <code>t</code> for which
   * <code>g*t/u</code> tends to <code>0</code> for every <code>g</code> in <code>growth</code>.
   *
   * @return <code>null</code> if there is no positive largest term
   */
  private IExpr[] relevantTerms(IExpr sum, List<Term> growth) {
    final List<Term> terms = terms(engine.evalQuiet(F.ExpandAll(sum)));
    final Term largest = terms == null ? null : largest(terms);
    if (largest == null || !isPositive(largest.coefficient)
        || !largest.bases.keySet().stream().allMatch(b -> isPositive(b))) {
      return null;
    }
    final IASTAppendable quotient = F.PlusAlloc(terms.size());
    quotient.append(F.C1);
    for (Term term : terms) {
      if (term != largest
          && !growth.stream().allMatch(g -> isSmaller(product(term, g), largest))) {
        quotient.append(F.Simplify(F.Divide(term.expr, largest.expr)));
      }
    }
    return new IExpr[] {largest.expr, engine.evalQuiet(quotient)};
  }

  private boolean isSmaller(Term a, Term b) {
    final Integer sign = compare(a, b);
    return sign != null && sign < 0;
  }

  /** The bases and the degree of the product of two terms. */
  private Term product(Term a, Term b) {
    final Term result = new Term(F.Times(a.expr, b.expr));
    result.bases.putAll(a.bases);
    b.bases.forEach((base, k) -> result.bases.merge(base, k,
        (r, s) -> engine.evalQuiet(F.Plus(r, s))));
    result.degree = engine.evalQuiet(F.Plus(a.degree, b.degree));
    return result;
  }

  private static IExpr logarithm(IExpr[] sum) {
    return F.Plus(F.PowerExpand(F.Log(sum[0])), F.Log(sum[1]));
  }

  private @AllowNIL IExpr rational(IExpr f) {
    final IExpr together = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Together(f)), TOGETHER_MILLIS);
    if (together.isNIL()) {
      return F.NIL;
    }
    final IExpr denominator = engine.evalQuiet(F.Denominator(together));
    final IExpr numerator = engine.evalQuiet(F.Numerator(together));
    final List<Term> numeratorTerms = terms(engine.evalQuiet(F.ExpandAll(numerator)));
    final List<Term> denominatorTerms = terms(engine.evalQuiet(F.ExpandAll(denominator)));
    if (numeratorTerms == null || denominatorTerms == null) {
      return F.NIL;
    }
    final Term divisor = largest(denominatorTerms);
    if (divisor == null) {
      return F.NIL;
    }
    if (!isGrowthFree(divisor) && !isNonZero(divisor.coefficient)) {
      // the coefficient of the largest term may be zero
      return F.NIL;
    }
    final IASTAppendable constants = F.PlusAlloc(numeratorTerms.size());
    final List<Term> unbounded = new ArrayList<Term>();
    for (Term term : numeratorTerms) {
      final Integer sign = compare(term, divisor);
      if (sign == null) {
        return F.NIL;
      }
      if (sign < 0) {
        continue;
      }
      if (sign > 0) {
        unbounded.add(term);
        continue;
      }
      final IExpr quotient =
          engine.evalQuiet(F.Simplify(F.Divide(term.expr, divisor.expr)));
      if (!quotient.isFree(x, true)) {
        // a phase which turns around
        return F.NIL;
      }
      constants.append(quotient);
    }
    if (unbounded.isEmpty()) {
      final IExpr value = engine.evalQuiet(constants);
      return value.isIndeterminateFree() && value.isFree(h -> h == S.DirectedInfinity, true)
          ? value
          : F.NIL;
    }
    final Term largest = largest(unbounded);
    if (largest == null || !isNonZero(largest.coefficient)) {
      return F.NIL;
    }
    final IExpr coefficient =
        engine.evalQuiet(F.Divide(largest.coefficient, divisor.coefficient));
    if (largest.bases.keySet().stream().allMatch(b -> isPositive(b))
        && divisor.bases.keySet().stream().allMatch(b -> isPositive(b))) {
      return isPositive(coefficient) ? F.CInfinity
          : isPositive(engine.evalQuiet(F.Negate(coefficient))) ? F.CNInfinity : F.NIL;
    }
    // the sign or the phase of the values changes
    return coefficient.isNumericFunction(true) ? F.CComplexInfinity : F.NIL;
  }

  private static boolean isGrowthFree(Term term) {
    return term.bases.isEmpty() && term.degree.isZero();
  }

  private boolean isPositive(IExpr e) {
    return e.isPositiveResult() || engine.evalTrue(F.Greater(e, F.C0))
        || (!e.isNumericFunction(true) && isImplied(F.Greater(e, F.C0)));
  }

  private boolean isNonZero(IExpr e) {
    if (e.isNumericFunction(true)) {
      return !e.isZero() && !engine.evalQuiet(F.PossibleZeroQ(e)).isTrue();
    }
    return isImplied(F.Unequal(e, F.C0));
  }

  /** The summands of an expanded sum, or <code>null</code> if one of them has another form. */
  private List<Term> terms(IExpr sum) {
    final IAST summands = sum.isPlus() ? (IAST) sum : F.unaryAST1(S.Plus, sum);
    if (summands.argSize() > MAX_TERMS) {
      return null;
    }
    final List<Term> result = new ArrayList<Term>(summands.argSize());
    for (IExpr summand : summands) {
      final Term term = new Term(summand);
      final IAST factors = summand.isTimes() ? (IAST) summand : F.unaryAST1(S.Times, summand);
      for (IExpr factor : factors) {
        if (!addFactor(term, factor)) {
          return null;
        }
      }
      term.coefficient = engine.evalQuiet(term.coefficient);
      term.degree = engine.evalQuiet(term.degree);
      result.add(term);
    }
    return result;
  }

  private boolean addFactor(Term term, IExpr factor) {
    if (factor.isFree(x, true)) {
      term.coefficient = F.Times(term.coefficient, factor);
      return true;
    }
    if (factor.equals(x)) {
      term.degree = F.Plus(term.degree, F.C1);
      return true;
    }
    if (factor.isPower() && factor.base().equals(x) && factor.exponent().isReal()) {
      term.degree = F.Plus(term.degree, factor.exponent());
      return true;
    }
    if (isExponential(factor)) {
      final IExpr[] linear = factor.exponent().linear(x);
      term.coefficient = F.Times(term.coefficient, F.Power(factor.base(), linear[0]));
      term.bases.merge(factor.base(), linear[1], (a, b) -> engine.evalQuiet(F.Plus(a, b)));
      return true;
    }
    return false;
  }

  /** The unique term with the largest absolute value, or <code>null</code>. */
  private Term largest(List<Term> terms) {
    Term largest = null;
    for (Term term : terms) {
      if (largest == null) {
        largest = term;
        continue;
      }
      final Integer sign = compare(term, largest);
      if (sign == null) {
        return null;
      }
      if (sign > 0) {
        largest = term;
      }
    }
    for (Term term : terms) {
      if (term != largest) {
        final Integer sign = compare(term, largest);
        if (sign == null || sign >= 0) {
          return null;
        }
      }
    }
    return largest;
  }

  /**
   * Compare the growth of the absolute values of two terms.
   *
   * @return <code>-1, 0, 1</code>, or <code>null</code> if it isn't decided
   */
  private Integer compare(Term a, Term b) {
    final Map<IExpr, IExpr> quotient = new LinkedHashMap<IExpr, IExpr>(a.bases);
    b.bases.forEach((base, k) -> quotient.merge(base, k.negate(),
        (r, s) -> engine.evalQuiet(F.Plus(r, s))));
    quotient.values().removeIf(IExpr::isZero);
    if (!quotient.isEmpty()) {
      final IASTAppendable modulus = F.TimesAlloc(quotient.size());
      quotient.forEach((base, k) -> modulus.append(F.Power(F.Abs(base), k)));
      final IExpr ratio = engine.evalQuiet(modulus);
      if (ratio.isNumericFunction(true)) {
        if (engine.evalTrue(F.Less(ratio, F.C1))) {
          return -1;
        }
        if (engine.evalTrue(F.Greater(ratio, F.C1))) {
          return 1;
        }
        if (!engine.evalTrue(F.Equal(ratio, F.C1))) {
          return null;
        }
      } else {
        if (isImplied(F.Less(ratio, F.C1))) {
          return -1;
        }
        return isImplied(F.Greater(ratio, F.C1)) ? 1 : null;
      }
    }
    final IExpr difference = engine.evalQuiet(F.Subtract(a.degree, b.degree));
    return difference.isZero() ? Integer.valueOf(0)
        : Integer.valueOf(difference.isNegativeResult() ? -1 : 1);
  }

  /** Test if a relation between the parameters follows from the assumptions. */
  private boolean isImplied(IExpr relation) {
    if (engine.evalTrue(relation)) {
      return true;
    }
    if (assumptions.isNIL() || !assumptions.isAST() || !assumptions.isFree(x)) {
      return false;
    }
    // no real point satisfies the assumptions and the negated relation
    if (!areRealParameters(relation)) {
      return false;
    }
    final IExpr contradiction = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.ternaryAST3(S.Reduce, F.And(assumptions, F.Not(relation)),
            new VariablesSet(F.List(assumptions, relation)).getVarList(), S.Reals)),
        DECISION_MILLIS);
    return contradiction.isFalse();
  }

  private boolean areRealParameters(IExpr relation) {
    return new VariablesSet(relation).getVarList()
        .forAll(v -> engine.evalQuiet(F.Element(v, S.Reals)).isTrue());
  }
}
