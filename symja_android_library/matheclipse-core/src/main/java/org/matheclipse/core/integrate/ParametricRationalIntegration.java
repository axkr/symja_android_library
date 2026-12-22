package org.matheclipse.core.integrate;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Integration of a rational function whose coefficients are parameters, algebraic or complex
 * numbers, with an irreducible factor <code>q</code> of the denominator which has no roots in plain
 * radicals, like <code>x^3+a*x+1</code> or <code>x^5+Sqrt(2)*x+1</code>.
 *
 * <p>
 * After the partial fraction decomposition the repeated factors are reduced with Hermite's method,
 * and a proper fraction <code>p/q</code> has the antiderivative
 * <code>RootSum(q, Log(x-#1)*p(#1)/q'(#1)&amp;)</code>. The remaining partial fractions are
 * integrated on their own. {@link RationalIntegration} does the same over the rational numbers.
 */
public final class ParametricRationalIntegration {

  /** The largest degree of a factor in a <code>RootSum</code>. */
  private static final int MAX_DEGREE = 20;

  /** The largest power of a factor which is reduced step by step. */
  private static final int MAX_POWER = 12;

  /** The time for the whole decomposition. */
  private static final long TIME_LIMIT_MILLIS = 4000L;

  private final IExpr x;
  private final EvalEngine engine;

  private ParametricRationalIntegration(IExpr x, EvalEngine engine) {
    this.x = x;
    this.engine = engine;
  }

  /**
   * @param integrand the integrand
   * @param x the integration variable
   * @param engine the evaluation engine
   * @return {@link F#NIL} if the integrand is no such rational function
   */
  @AllowNIL
  public static IExpr integrate(IExpr integrand, IExpr x, EvalEngine engine) {
    if (!Config.INTEGRATE_ALGORITHM_RATIONAL || !integrand.isAST() || !x.isVariable()
        || !integrand.isRationalFunctionShape(part -> part.isFree(x, true) || part.equals(x))) {
      return F.NIL;
    }
    ParametricRationalIntegration stage = new ParametricRationalIntegration(x, engine);
    if (!stage.hasHardDenominator(integrand) || !integrand.isFree(e -> e.isInexactNumber(), true)) {
      return F.NIL;
    }
    return TimeLimits.callOrNil(engine, () -> stage.integrate(integrand), TIME_LIMIT_MILLIS);
  }

  /**
   * Test for a power with a negative exponent of a polynomial in <code>x</code> with a coefficient
   * which isn't rational, and which isn't linear or quadratic in a power of <code>x</code>.
   */
  private boolean hasHardDenominator(IExpr expr) {
    if (expr.isFree(x, true)) {
      return false;
    }
    if (expr.isPower() && expr.exponent().isNegative() && expr.base().isPlus()) {
      IAST coefficients = coefficients(expr.base());
      if (coefficients.isPresent() && isHard(coefficients)) {
        return true;
      }
    }
    return expr.isAST() && ((IAST) expr).exists(e -> hasHardDenominator(e));
  }

  /** The coefficients of a polynomial, the constant one first; {@link F#NIL} for no polynomial. */
  @AllowNIL
  private IAST coefficients(IExpr polynomial) {
    IExpr list = engine.evaluate(F.CoefficientList(polynomial, x));
    return list.isList() && list.isFree(x, true) ? (IAST) list : F.NIL;
  }

  private static boolean isHard(IAST coefficients) {
    final int degree = coefficients.argSize() - 1;
    if (degree < 3 || degree > MAX_DEGREE) {
      return false;
    }
    int gcd = 0;
    for (int i = 1; i <= degree; i++) {
      if (!coefficients.get(i + 1).isZero()) {
        gcd = java.math.BigInteger.valueOf(gcd).gcd(java.math.BigInteger.valueOf(i)).intValue();
      }
    }
    return degree / gcd >= 3;
  }

  /**
   * Test for a polynomial which isn't linear or quadratic in a power of <code>x+s</code>: the
   * integral of <code>1/((x+s)^3+r)</code> has a form in plain radicals.
   */
  private boolean isHardShifted(IAST coefficients) {
    if (!isHard(coefficients)) {
      return false;
    }
    final int degree = coefficients.argSize() - 1;
    IExpr next = coefficients.get(degree);
    if (next.isZero()) {
      return true;
    }
    IExpr shift = F.Divide(next, F.Times(F.ZZ(degree), coefficients.get(degree + 1)));
    IAST shifted =
        coefficients(F.subst(polynomial(coefficients, x), x, F.Subtract(x, shift)));
    if (shifted.isNIL()) {
      return true;
    }
    return isHard(shifted.map(c -> engine.evaluate(F.Together(c)), 1));
  }

  private static IExpr polynomial(IAST coefficients, IExpr variable) {
    IASTAppendable plus = F.PlusAlloc(coefficients.argSize());
    for (int i = 1; i < coefficients.size(); i++) {
      if (!coefficients.get(i).isZero()) {
        plus.append(F.Times(coefficients.get(i), F.Power(variable, F.ZZ(i - 1))));
      }
    }
    return plus.oneIdentity0();
  }

  /** The numerators of the partial fractions with the denominators <code>q, q^2, ...</code>. */
  private static final class Factor {
    final IExpr q;
    final IAST coefficients;
    final IExpr[] numerators = new IExpr[MAX_POWER + 1];

    Factor(IExpr q, IAST coefficients) {
      this.q = q;
      this.coefficients = coefficients;
    }
  }

  @AllowNIL
  private IExpr integrate(IExpr integrand) {
    IExpr apart = engine.evaluate(F.Apart(integrand, x));
    IAST terms = apart.isPlus() ? (IAST) apart : F.Plus(apart);
    IASTAppendable rest = F.PlusAlloc(terms.argSize());
    List<Factor> factors = new ArrayList<Factor>();
    boolean onlyRational = true;
    for (IExpr term : terms) {
      engine.checkTimeLimit();
      if (!addPartialFraction(term, factors)) {
        rest.append(F.Integrate(term, x));
      }
    }
    if (factors.isEmpty()) {
      return F.NIL;
    }
    for (Factor factor : factors) {
      onlyRational &= factor.coefficients.forAll(c -> c.isRational());
    }
    if (onlyRational && rest.isEmpty() && integrand.isFree(e -> !isRationalPart(e), true)) {
      return F.NIL;
    }
    IASTAppendable result = F.PlusAlloc(factors.size() * 2 + 1);
    for (Factor factor : factors) {
      IExpr integral = integrate(factor);
      if (integral.isNIL()) {
        return F.NIL;
      }
      result.append(integral);
    }
    if (rest.argSize() > 0) {
      result.append(rest);
    }
    return result.oneIdentity0();
  }

  /** Test for the parts of a rational function of <code>x</code> over the rational numbers. */
  private boolean isRationalPart(IExpr e) {
    return e.isRational() || e.equals(x) || e.equals(S.Plus) || e.equals(S.Times)
        || e.equals(S.Power) || e.isPlus() || e.isTimes() || e.isPower();
  }

  /**
   * Add the partial fraction <code>p/q^k</code> to the factor <code>q</code>.
   *
   * @return <code>false</code> if the term is no such fraction or <code>q</code> has roots in plain
   *         radicals
   */
  private boolean addPartialFraction(IExpr term, List<Factor> factors) {
    IExpr together = engine.evaluate(F.Together(term));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    if (denominator.isFree(x, true)) {
      return false;
    }
    IExpr factorList = engine.evaluate(F.FactorList(denominator));
    if (!factorList.isListOfLists()) {
      return false;
    }
    IExpr q = F.NIL;
    int power = 0;
    IASTAppendable constant = F.TimesAlloc(factorList.argSize());
    for (IExpr pair : (IAST) factorList) {
      if (pair.first().isFree(x, true)) {
        constant.append(F.Power(pair.first(), pair.second()));
      } else if (q.isPresent()) {
        return false;
      } else {
        q = pair.first();
        power = pair.second().toIntDefault();
      }
    }
    if (q.isNIL() || power < 1 || power > MAX_POWER) {
      return false;
    }
    IAST coefficients = coefficients(q);
    if (coefficients.isNIL() || !isHardShifted(coefficients)) {
      return false;
    }
    IExpr numerator = F.Divide(F.Numerator(together), constant.oneIdentity1());
    for (Factor factor : factors) {
      if (factor.q.equals(q)) {
        IExpr old = factor.numerators[power];
        factor.numerators[power] = old == null ? numerator : F.Plus(old, numerator);
        return true;
      }
    }
    Factor factor = new Factor(q, coefficients);
    factor.numerators[power] = numerator;
    factors.add(factor);
    return true;
  }

  /** The polynomial in <code>x</code> with every coefficient written as one fraction. */
  @AllowNIL
  private IAST normalize(IExpr polynomial) {
    IAST coefficients = coefficients(polynomial);
    if (coefficients.isNIL()) {
      return F.NIL;
    }
    IASTAppendable result = F.ListAlloc(coefficients.argSize());
    int size = 0;
    for (int i = 1; i < coefficients.size(); i++) {
      IExpr c = engine.evaluate(F.Together(coefficients.get(i)));
      if (!c.isZero() && !c.isNumber() && c.isNumericFunction() && c.isPossibleZero(true)) {
        c = F.C0;
      }
      result.append(c);
      if (!c.isZero()) {
        size = i;
      }
    }
    return result.copyUntil(size + 1);
  }

  @AllowNIL
  private IExpr integrate(Factor factor) {
    final IExpr q = factor.q;
    final IExpr dq = engine.evaluate(F.D(q, x));
    IExpr discriminant = engine.evaluate(F.Together(F.Discriminant(q, x)));
    if (!discriminant.isFree(S.Discriminant, true) || discriminant.isPossibleZero(true)) {
      // a double root, which the algebraic coefficients hide
      return F.NIL;
    }
    IASTAppendable result = F.PlusAlloc(4);
    IAST numerator = F.List();
    IAST gcd = F.NIL;
    for (int k = MAX_POWER; k >= 1; k--) {
      engine.checkTimeLimit();
      if (factor.numerators[k] != null) {
        numerator = normalize(F.Plus(polynomial(numerator, x), factor.numerators[k]));
        if (numerator.isNIL()) {
          return F.NIL;
        }
      }
      if (numerator.isEmpty() || k == 1) {
        continue;
      }
      // p == s*q+t*q': p/q^k == D(-t/((k-1)*q^(k-1)),x) + (s+t'/(k-1))/q^(k-1)
      if (gcd.isNIL()) {
        IExpr extended = engine.evaluate(F.ternaryAST3(S.PolynomialExtendedGCD, q, dq, x));
        if (!extended.isList2() || !extended.first().isOne() || !extended.second().isList2()) {
          return F.NIL;
        }
        gcd = (IAST) extended.second();
      }
      IExpr p = polynomial(numerator, x);
      IExpr division =
          engine.evaluate(F.PolynomialQuotientRemainder(F.Expand(F.Times(p, gcd.arg2()), x), q, x));
      if (!division.isList2()) {
        return F.NIL;
      }
      IAST t = normalize(division.second());
      if (t.isNIL()) {
        return F.NIL;
      }
      IExpr tPolynomial = polynomial(t, x);
      IExpr s = engine.evaluate(F.PolynomialQuotient(
          polynomial(normalize(F.Subtract(p, F.Times(tPolynomial, dq))), x), q, x));
      IExpr order = F.ZZ(k - 1);
      if (!t.isEmpty()) {
        // the constant denominator of the coefficients goes to the one of the fraction
        IExpr[] fraction = overConstant(t);
        result.append(F.Times(F.CN1, fraction[0],
            F.Power(F.Times(order, fraction[1], F.Power(q, order)), F.CN1)));
      }
      numerator = normalize(F.Plus(s, F.Divide(F.D(tPolynomial, x), order)));
      if (numerator.isNIL()) {
        return F.NIL;
      }
    }
    if (!numerator.isEmpty()) {
      result.append(logarithmicPart(q, dq, factor.coefficients, numerator));
    }
    return result.oneIdentity0();
  }

  /** The antiderivative of <code>p/q</code> for a polynomial <code>q</code> without double roots. */
  private IExpr logarithmicPart(IExpr q, IExpr dq, IAST coefficients, IAST numerator) {
    final int degree = coefficients.argSize() - 1;
    if (numerator.argSize() == degree) {
      IExpr ratio = engine.evaluate(F.Together(
          F.Divide(numerator.last(), F.Times(F.ZZ(degree), coefficients.last()))));
      if (normalize(F.Subtract(polynomial(numerator, x), F.Times(ratio, dq))).isEmpty()) {
        // every root has the same residue
        return F.Times(ratio, F.Log(q));
      }
    }
    IExpr[] fraction = overConstant(numerator);
    IExpr p = fraction[0];
    IExpr constant = fraction[1];
    // a slot in the coefficients is the parameter of an enclosing pure function, not the root
    final boolean hasSlot = !q.isFree(e -> e.isAST(S.Slot), true)
        || !p.isFree(e -> e.isAST(S.Slot), true);
    final ISymbol r = F.Dummy("r");
    final IExpr root = hasSlot ? r : F.Slot1;
    IExpr log = F.Log(F.Subtract(x, root));
    IExpr body = engine.evaluate(
        F.Times(F.subst(p, x, root), log, F.Power(F.subst(dq, x, root), F.CN1)));
    IExpr polynomial = engine.evaluate(F.subst(q, x, root));
    IExpr rootSum = hasSlot //
        ? F.RootSum(F.Function(F.List(r), polynomial), F.Function(F.List(r), body))
        : F.RootSum(F.Function(polynomial), F.Function(body));
    return constant.isOne() ? rootSum : F.Divide(rootSum, constant);
  }

  /** The polynomial as a numerator, ordered by the powers of <code>x</code>, over a constant. */
  private IExpr[] overConstant(IAST coefficients) {
    IExpr polynomial = polynomial(coefficients, x);
    IExpr together = engine.evaluate(F.Together(polynomial));
    IExpr constant = engine.evaluate(F.Denominator(together));
    if (!constant.isFree(x, true)) {
      return new IExpr[] {polynomial, F.C1};
    }
    return new IExpr[] {engine.evaluate(F.Collect(F.Numerator(together), x)), constant};
  }
}
