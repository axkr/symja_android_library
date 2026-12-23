package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Inverse Laplace transforms of functions which are rational in <code>s</code> and an exponential
 * <code>E^(-c*s)</code>, or in <code>Sqrt(s)</code>.
 */
final class LaplaceInversion {

  private LaplaceInversion() {}

  /** The largest power of the common exponential a function is written with. */
  private static final int MAX_EXPONENTIAL_POWER = 64;

  /**
   * The original of a function with <code>e=E^(-c*s)</code> in its denominator. With
   * <code>1/(1-r*e)=Sum(r^k*E^(-c*k*s),{k,0,Infinity})</code> it is the sum of the shifted originals
   * <code>r^k*g(t-c*k)</code> up to <code>k=Floor(t/c)</code>: a periodic function or a staircase.
   *
   * @return {@link F#NIL} if the function isn't of this form or the sum has no closed form
   */
  static @AllowNIL IExpr periodic(IExpr f, IExpr s, IExpr t, EvalEngine engine) {
    IExpr function = f;
    if (!f.isFree(x -> InverseLaplaceTransform.isHyperbolic(x) && !x.isFree(s), true)) {
      function = engine.evaluate(F.TrigToExp(f));
    }
    // the exponents c1*s+c0 as multiples of one number c
    final IRational[] ratios = {null};
    final IExpr[] unit = {F.NIL};
    final boolean[] valid = {true};
    function.isFree(x -> {
      if (x.isExp() && !x.exponent().isFree(s)) {
        final IExpr coefficient = engine.evaluate(F.D(x.exponent(), s));
        if (!coefficient.isFree(s) || !coefficient.isRealResult() || coefficient.isZero()) {
          valid[0] = false;
        } else if (unit[0].isNIL()) {
          unit[0] = engine.evaluate(F.Abs(coefficient));
          ratios[0] = F.C1;
        } else {
          final IExpr ratio = engine.evaluate(F.Divide(coefficient, unit[0]));
          if (ratio.isRational()) {
            ratios[0] = (IRational) engine.evaluate(F.GCD(ratios[0], ratio));
          } else {
            valid[0] = false;
          }
        }
      }
      return false;
    }, true);
    if (!valid[0] || unit[0].isNIL() || !ratios[0].isPositive()) {
      return F.NIL;
    }
    final IExpr c = engine.evaluate(F.Times(ratios[0], unit[0]));
    final ISymbol e = F.Dummy("e");
    final IExpr rational = engine.evaluate(F.Together(F.subst(function, x -> {
      if (x.isExp() && !x.exponent().isFree(s)) {
        final IExpr coefficient = engine.evaluate(F.D(x.exponent(), s));
        final IExpr power = engine.evaluate(F.Divide(F.Negate(coefficient), c));
        final IExpr constant =
            engine.evaluate(F.Expand(F.Subtract(x.exponent(), F.Times(coefficient, s))));
        return F.Times(F.Exp(constant), F.Power(e, power));
      }
      return F.NIL;
    })));
    final IExpr denominator = engine.evaluate(F.Denominator(rational));
    final IExpr numerator = engine.evaluate(F.Numerator(rational));
    if (!numerator.isPolynomial(e) || !denominator.isPolynomial(e)
        || engine.evaluate(F.Exponent(denominator, e)).equals(
            engine.evaluate(F.Exponent(denominator, e, S.Min)))
        || !isSmallDegree(numerator, e, engine) || !isSmallDegree(denominator, e, engine)) {
      return F.NIL;
    }
    // the denominator is one in e^step; the numerator is split into parts e^j*N(e^step)
    final IAST coefficients = (IAST) engine.evaluate(F.CoefficientList(denominator, e));
    int step = 0;
    for (int i = 1; i < coefficients.size(); i++) {
      if (!coefficients.get(i).isZero()) {
        step = org.hipparchus.util.ArithmeticUtils.gcd(step, i - 1);
      }
    }
    final IExpr period = engine.evaluate(F.Times(F.ZZ(step), c));
    final IExpr stepDenominator = inSteps(coefficients, 0, step, e, engine);
    final IAST numerators = (IAST) engine.evaluate(F.CoefficientList(numerator, e));
    final IASTAppendable result = F.PlusAlloc(step);
    for (int j = 0; j < step; j++) {
      final IExpr part = inSteps(numerators, j, step, e, engine);
      if (part.isZero()) {
        continue;
      }
      final IExpr original = periodicPart(F.Divide(part, stepDenominator), e, period, s, t, engine);
      if (original.isNIL()) {
        return F.NIL;
      }
      final IExpr shift = F.Subtract(t, F.Times(F.ZZ(j), c));
      result.append(
          j == 0 ? original : F.Times(F.HeavisideTheta(shift), F.subst(original, t, shift)));
    }
    return engine.evaluate(result);
  }

  /** The polynomial of the coefficients at <code>j, j+step, j+2*step, ...</code>. */
  private static IExpr inSteps(IAST coefficients, int j, int step, IExpr e, EvalEngine engine) {
    final IASTAppendable polynomial = F.PlusAlloc(coefficients.argSize() / step + 1);
    for (int i = j; i < coefficients.argSize(); i += step) {
      polynomial.append(F.Times(coefficients.get(i + 1), F.Power(e, F.ZZ((i - j) / step))));
    }
    return engine.evaluate(polynomial);
  }

  private static @AllowNIL IExpr periodicPart(IExpr rational, IExpr e, IExpr c, IExpr s, IExpr t,
      EvalEngine engine) {
    final IExpr apart = engine.evaluate(F.Apart(rational, e));
    final IAST terms = apart.isPlus() ? (IAST) apart : F.Plus(apart);
    final IASTAppendable result = F.PlusAlloc(terms.argSize());
    for (IExpr term : terms) {
      final IExpr original = periodicTerm(term, e, c, s, t, engine);
      if (original.isNIL()) {
        return F.NIL;
      }
      result.append(original);
    }
    return engine.evaluate(F.Simplify(result));
  }

  private static boolean isSmallDegree(IExpr polynomial, IExpr e, EvalEngine engine) {
    final int degree = engine.evaluate(F.Exponent(polynomial, e)).toIntDefault();
    return degree >= 0 && degree <= MAX_EXPONENTIAL_POWER;
  }

  /** The original of <code>G(s)*e^m</code> or <code>G(s)/(p*e+q)</code>. */
  private static @AllowNIL IExpr periodicTerm(IExpr term, IExpr e, IExpr c, IExpr s, IExpr t,
      EvalEngine engine) {
    final IExpr denominator = engine.evaluate(F.Denominator(term));
    final IExpr numerator = engine.evaluate(F.Numerator(term));
    IExpr linear = F.C1;
    final IASTAppendable rest = F.TimesAlloc();
    for (IExpr factor : denominator.isTimes() ? (IAST) denominator : F.Times(denominator)) {
      if (factor.isFree(e)) {
        rest.append(factor);
      } else if (linear.isOne()) {
        linear = factor;
      } else {
        return F.NIL;
      }
    }
    if (linear.isOne()) {
      final int power = engine.evaluate(F.Exponent(numerator, e)).toIntDefault();
      final IExpr function =
          engine.evaluate(F.Divide(F.Coefficient(numerator, e, F.ZZ(power)), rest));
      final IExpr original = original(function, s, t, engine);
      if (power < 0 || original.isNIL()) {
        return F.NIL;
      }
      final IExpr shift = F.Subtract(t, F.Times(F.ZZ(power), c));
      return power == 0 ? original
          : F.Times(F.HeavisideTheta(shift), F.subst(original, t, shift));
    }
    final IExpr p = engine.evaluate(F.Coefficient(linear, e, F.C1));
    final IExpr q = engine.evaluate(F.Coefficient(linear, e, F.C0));
    if (!numerator.isFree(e) || !p.isNumericFunction(true) || !q.isNumericFunction(true)
        || q.isZero() || !engine.evaluate(F.Subtract(linear, F.Plus(F.Times(p, e), q))).isZero()) {
      return F.NIL;
    }
    final IExpr original =
        original(engine.evaluate(F.Divide(numerator, F.Times(q, rest))), s, t, engine);
    if (original.isNIL()) {
      return F.NIL;
    }
    final IExpr ratio = engine.evaluate(F.Negate(F.Divide(p, q)));
    final ISymbol k = F.Dummy("k");
    final ISymbol n = F.Dummy("n");
    final IExpr summand = engine.evaluate(F.Expand(
        F.Times(F.Power(ratio, k), F.subst(original, t, F.Subtract(t, F.Times(c, k))))));
    final IExpr sum = engine.evaluate(F.Sum(summand, F.list(k, F.C0, n)));
    if (!sum.isFree(x -> x == k || x.isAST(S.Sum) || x.isIndeterminate(), true)) {
      return F.NIL;
    }
    return F.subst(sum, n, F.Floor(F.Divide(t, c)));
  }

  /** The original of a function without exponentials as a function without distributions. */
  private static @AllowNIL IExpr original(IExpr function, IExpr s, IExpr t, EvalEngine engine) {
    final IExpr original = engine.evaluate(F.InverseLaplaceTransform(function, s, t));
    return original.isFree(x -> x == S.InverseLaplaceTransform || x == S.DiracDelta
        || x == S.HeavisideTheta, true) ? original : F.NIL;
  }

  /**
   * The original of a function which is rational in <code>w=Sqrt(s)</code>, from
   * <code>1/(w+a)</code>, whose original is
   * <code>1/Sqrt(Pi*t)-a*E^(a^2*t)*Erfc(a*Sqrt(t))</code>, and of <code>E^(-a*w)/w^n</code> for
   * <code>n=-1,0,1,2</code>.
   *
   * @return {@link F#NIL} if the function isn't of this form
   */
  static @AllowNIL IExpr inSquareRoot(IExpr f, IExpr s, IExpr t, EvalEngine engine) {
    if (f.isFree(x -> x.isPower() && x.base().equals(s) && x.exponent().isFraction(), true)) {
      return F.NIL;
    }
    final boolean numericMode = engine.isNumericMode();
    try {
      // the powers of w are integers and not machine numbers
      engine.setNumericMode(false);
      return rationalInSquareRoot(f, s, t, engine);
    } finally {
      engine.setNumericMode(numericMode);
    }
  }

  private static @AllowNIL IExpr rationalInSquareRoot(IExpr f, IExpr s, IExpr t,
      EvalEngine engine) {
    final ISymbol w = F.Dummy("w");
    final IExpr function = engine.evaluate(F.subst(f, x -> {
      if (x.isPower() && x.base().equals(s) && x.exponent().isRational()) {
        final IExpr power = x.exponent().isFraction() //
            ? ((IFraction) x.exponent()).multiply(F.C2)
            : ((IInteger) x.exponent()).multiply(F.C2);
        return F.Power(w, power);
      }
      return x.equals(s) ? F.Sqr(w) : F.NIL;
    }));
    if (!function.isFree(s) || !function.isFree(
        x -> x.isPower() && x.base().equals(w) && x.exponent().isFraction(), true)) {
      return F.NIL;
    }
    if (!function.isFree(x -> x.isExp() && !x.isFree(w), true)) {
      return exponentialOfRoot(function, w, t, engine);
    }
    final IExpr rational = engine.evaluate(F.Together(function));
    if (!engine.evaluate(F.Numerator(rational)).isPolynomial(w)
        || !engine.evaluate(F.Denominator(rational)).isPolynomial(w)) {
      return F.NIL;
    }
    final IExpr apart = engine.evaluate(F.Apart(rational, w));
    final IAST terms = apart.isPlus() ? (IAST) apart : F.Plus(apart);
    final IASTAppendable result = F.PlusAlloc(terms.argSize());
    for (IExpr term : terms) {
      final IExpr numerator = engine.evaluate(F.Numerator(term));
      final IExpr denominator = engine.evaluate(F.Denominator(term));
      if (!numerator.isFree(w)) {
        return F.NIL;
      }
      final int degree = engine.evaluate(F.Exponent(denominator, w)).toIntDefault();
      final IExpr lead = engine.evaluate(F.Coefficient(denominator, w, F.ZZ(degree)));
      if (degree <= 0 || !lead.isFree(w) || lead.isZero()) {
        return F.NIL;
      }
      final IExpr factor = F.Divide(numerator, lead);
      if (engine.evaluate(F.Exponent(denominator, w, S.Min)).equals(F.ZZ(degree))) {
        // w^(-n) = s^(-n/2)
        result.append(F.Times(factor, F.Power(t, F.QQ(degree - 2, 2)),
            F.Power(F.Gamma(F.QQ(degree, 2)), F.CN1)));
      } else if (degree == 1) {
        final IExpr a = engine.evaluate(F.Divide(F.Coefficient(denominator, w, F.C0), lead));
        result.append(F.Times(factor, F.Subtract(F.Power(F.Times(S.Pi, t), F.CN1D2),
            F.Times(a, F.Exp(F.Times(F.Sqr(a), t)), F.Erfc(F.Times(a, F.Sqrt(t)))))));
      } else {
        return F.NIL;
      }
    }
    return engine.evaluate(result.argSize() > 1 ? F.Expand(result) : result);
  }

  /**
   * The original of <code>E^(-a*w)/w^n</code> for <code>w=Sqrt(s)</code>, which holds only for a
   * positive <code>a</code>.
   */
  private static @AllowNIL IExpr exponentialOfRoot(IExpr function, IExpr w, IExpr t,
      EvalEngine engine) {
    IExpr a = F.NIL;
    int n = 0;
    for (IExpr factor : function.isTimes() ? (IAST) function : F.Times(function)) {
      if (factor.isExp() && a.isNIL()) {
        a = engine.evaluate(F.Divide(F.Negate(factor.exponent()), w));
      } else if (factor.equals(w)) {
        n = -1;
      } else if (factor.isPower() && factor.base().equals(w)) {
        n = -factor.exponent().toIntDefault();
      } else {
        return F.NIL;
      }
    }
    if (a.isNIL() || !a.isFree(w) || a.isNegativeSigned() || a.isNegativeResult()
        || (a.isNumericFunction(true) && !a.isPositiveResult())) {
      return F.NIL;
    }
    final IExpr gauss = F.Exp(F.Divide(F.Negate(F.Sqr(a)), F.Times(F.C4, t)));
    final IExpr original;
    switch (n) {
      case -1:
        original = F.Times(F.C1D4, F.Subtract(F.Sqr(a), F.Times(F.C2, t)),
            F.Power(S.Pi, F.CN1D2), F.Power(t, F.QQ(-5, 2)), gauss);
        break;
      case 0:
        original =
            F.Times(F.C1D2, a, F.Power(S.Pi, F.CN1D2), F.Power(t, F.QQ(-3, 2)), gauss);
        break;
      case 1:
        original = F.Times(F.Power(F.Times(S.Pi, t), F.CN1D2), gauss);
        break;
      case 2:
        original = F.Erfc(F.Divide(a, F.Times(F.C2, F.Sqrt(t))));
        break;
      default:
        return F.NIL;
    }
    final IExpr positive = engine.evaluate(F.Refine(F.Greater(a, F.C0)));
    return engine
        .evaluate(positive.isTrue() ? original : F.ConditionalExpression(original, positive));
  }
}
