package org.matheclipse.core.integrate;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import edu.jas.arith.BigRational;
import edu.jas.poly.GenPolynomial;

/**
 * Integration by the substitution <code>t = p^(1/n)</code> for a polynomial <code>p(x)</code> of
 * degree 2 or more, whose derivative is a factor of the integrand.
 *
 * <p>
 * If all roots in the integrand are powers of one polynomial <code>p</code> and the integrand
 * divided by <code>p'</code> is a rational function of <code>p</code> and its root, the integral
 * becomes one of a rational function:
 *
 * <pre>
 * f(x) = p'(x) * h(p, p^(1/n)),   p = t^n,   f dx = h(t^n, t) * n * t^(n-1) dt
 * </pre>
 *
 * Examples are <code>(1+2*x)/((3+x+x^2)*(1+x+x^2)^(1/3))</code> and
 * <code>1/(x*(2+x^7)^(1/11))</code>, where <code>1/(x*p') == 1/(7*x^7)</code> is
 * <code>1/(7*(p-2))</code>. Whether a polynomial is one in <code>p</code> shows in its expansion in
 * powers of <code>p</code>: all digits have to be free of <code>x</code>.
 *
 * <p>
 * The definition of <code>t</code> holds for every branch of the root, so the answer is right
 * wherever the integrand is defined.
 */
public class PolynomialRadicalSubstitution {

  /** Recursion guard: the substituted integrand is integrated by <code>Integrate</code>. */
  private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> Boolean.FALSE);

  /** Maximum index of the root. */
  private static final int MAX_INDEX = 100;

  /** Maximum degree of the radicand. */
  private static final int MAX_RADICAND_DEGREE = 100;

  /** Largest degree in the root which a power of the integration variable is expanded to. */
  private static final int MAX_EXPANDED_DEGREE = 5000;

  /**
   * From this index of the root, or degree of a binomial denominator, on the real logarithms and
   * arctangents of the substituted integral are not written out.
   */
  static final int ROOT_SUM_INDEX = 7;

  private PolynomialRadicalSubstitution() {}

  /**
   * Try integration by substitution <code>t = p(x)^(1/n)</code>.
   *
   * @param integrand the integrand
   * @param x the integration variable
   * @param engine the evaluation engine
   * @return the antiderivative or {@link F#NIL}
   */
  public static @AllowNIL IExpr integrate(IExpr integrand, IExpr x, EvalEngine engine) {
    if (!Config.INTEGRATE_ALGORITHM_RADICAL_SUBSTITUTION || ACTIVE.get().booleanValue()) {
      return F.NIL;
    }
    final Root root = new Root(x);
    if (!root.collect(integrand) || root.radicand == null
        || hasLargePower(integrand, x, root.index)) {
      return F.NIL;
    }
    ACTIVE.set(Boolean.TRUE);
    try {
      return substitute(integrand, x, root.radicand, root.index, engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    } finally {
      ACTIVE.set(Boolean.FALSE);
    }
  }

  private static @AllowNIL IExpr substitute(IExpr integrand, IExpr x, IExpr radicand, int n,
      EvalEngine engine) {
    final IExpr p = engine.evaluate(F.Expand(radicand));
    final int degree = engine.evaluate(F.Exponent(p, x)).toIntDefault();
    if (degree < 2 || degree > MAX_RADICAND_DEGREE) {
      return F.NIL;
    }
    if (n < 5 && p.isPlus() && p.argSize() == 2 && p.exists(term -> term.isFree(x, true))) {
      // the rules are written for a+b*x^k, and roots of a low index have a short answer there
      return F.NIL;
    }
    if (p.isPlus() && p.argSize() == 2 && hasLargeFractionalPower(integrand, x, MAX_FRACTIONAL_EXPONENT)) {
      return F.NIL;
    }
    final ISymbol t = F.Dummy("pr$t");
    IExpr inRoot = F.subst(integrand, e -> {
      if (e.isPower() && e.exponent().isFraction() && e.base().equals(radicand)) {
        return F.Power(t, ((IRational) e.exponent()).multiply(F.ZZ(n)));
      }
      return F.NIL;
    });
    if (!inRoot.isRationalFunctionShape(e -> e.isFree(x, true) || e.equals(x))) {
      return F.NIL;
    }
    IExpr quotient = engine.evaluate(F.Together(F.Divide(inRoot, F.D(p, x))));
    IExpr numerator = inRadicand(engine.evaluate(F.Numerator(quotient)), p, x, t, n, engine);
    if (numerator.isNIL()) {
      return F.NIL;
    }
    IExpr denominator = inRadicand(engine.evaluate(F.Denominator(quotient)), p, x, t, n, engine);
    if (denominator.isNIL()) {
      return F.NIL;
    }
    IExpr inner = engine.evaluate(F.Times(F.ZZ(n), F.Power(t, F.ZZ(n - 1L)), numerator,
        F.Power(denominator, F.CN1)));
    IExpr antiderivative = integrateRational(inner, t, n, engine);
    return antiderivative.isPresent()
        ? engine.evaluate(F.subst(antiderivative, t, F.Power(radicand, F.QQ(1, n))))
        : F.NIL;
  }

  /**
   * Integrate a rational function of the new variable, which came from a root with the index
   * <code>n</code>.
   */
  static @AllowNIL IExpr integrateRational(IExpr integrand, ISymbol t, int n, EvalEngine engine) {
    final GenPolynomial<BigRational>[] quotient =
        RationalIntegration.quotient(integrand, t, engine);
    final IExpr inner;
    if (quotient == null) {
      if (n > RadicalSubstitution.MAX_WRITTEN_OUT) {
        return F.NIL;
      }
      inner = engine.evaluate(F.Together(integrand));
    } else {
      IExpr result =
          RationalIntegration.integrateOverBinomial(quotient, t, ROOT_SUM_INDEX, engine);
      if (result.isPresent()) {
        return result;
      }
      if (n > RadicalSubstitution.MAX_WRITTEN_OUT
          && quotient[1].degree() > RationalIntegration.MAX_DEGREE) {
        return F.NIL;
      }
      inner = engine.evaluate(RationalIntegration.toExpr(quotient, t));
    }
    IExpr result = RationalIntegration.integrate(inner, t, engine, n < ROOT_SUM_INDEX //
        ? RationalIntegration.RootSumMode.DEFER
        : RationalIntegration.RootSumMode.EMIT);
    if (result.isPresent() || n > RadicalSubstitution.MAX_WRITTEN_OUT) {
      // the real logarithms and arctangents of a root with a high index take thousands of terms
      return result;
    }
    result = engine.evaluateNIL(F.Integrate(inner, t));
    return result.isPresent() && result.isFreeAST(S.Integrate) && result.isSpecialsFree() ? result
        : F.NIL;
  }

  /**
   * Whether a power of a function of <code>x</code> in <code>expr</code> has an integer exponent
   * whose product with <code>n</code> is too large to expand the power after the substitution.
   */
  static boolean hasLargePower(IExpr expr, IExpr x, int n) {
    return !expr.isFree(e -> {
      if (!e.isPower() || !e.exponent().isInteger() || e.base().isFree(x, true)) {
        return false;
      }
      int exponent = e.exponent().toIntDefault();
      return F.isNotPresent(exponent) || Math.abs((long) exponent) * n > MAX_EXPANDED_DEGREE;
    }, false);
  }

  /** The largest absolute value of a fractional exponent whose power is written in the root. */
  static final int MAX_FRACTIONAL_EXPONENT = 10;

  /**
   * Whether a root in <code>expr</code> has an exponent whose absolute value is above
   * <code>max</code>. The antiderivative
   * of <code>(1+x)^(401/13)/(x-1)</code> in the root has a term for each of the 31 powers of
   * <code>1+x</code>, which cancel for a small <code>1+x</code>; the rules have a single
   * hypergeometric function for a linear or binomial radicand.
   */
  static boolean hasLargeFractionalPower(IExpr expr, IExpr x, int max) {
    return !expr.isFree(e -> e.isPower() && e.exponent().isFraction() && !e.base().isFree(x, true)
        && ((IFraction) e.exponent()).abs().isGT(F.ZZ(max)), false);
  }

  /**
   * Write a polynomial in <code>x</code>, whose coefficients may have the root <code>t</code>, as a
   * polynomial in <code>p = t^n</code>.
   *
   * @return {@link F#NIL} if it isn't one
   */
  private static @AllowNIL IExpr inRadicand(IExpr polynomial, IExpr p, IExpr x, ISymbol t, int n,
      EvalEngine engine) {
    IASTAppendable digits = F.PlusAlloc(8);
    IExpr rest = polynomial;
    for (int k = 0; !rest.isFree(x, true); k++) {
      engine.checkTimeLimit();
      IExpr division = engine.evaluate(F.PolynomialQuotientRemainder(rest, p, x));
      if (!division.isList2() || !division.second().isFree(x, true)
          || division.first().isZero()) {
        return F.NIL;
      }
      digits.append(F.Times(division.second(), F.Power(t, F.ZZ((long) k * n))));
      rest = division.first();
      if (rest.isFree(x, true)) {
        digits.append(F.Times(rest, F.Power(t, F.ZZ((k + 1L) * n))));
        return engine.evaluate(digits);
      }
    }
    return rest;
  }

  /** The one polynomial whose roots are in an integrand, and the index of the common root. */
  private static final class Root {
    final IExpr x;
    IExpr radicand = null;
    int index = 1;

    Root(IExpr x) {
      this.x = x;
    }

    /**
     * @return <code>false</code> if the integrand has roots of different expressions, of one which
     *         isn't a polynomial or of a linear one
     */
    boolean collect(IExpr expr) {
      if (!expr.isAST() || expr.isFree(x, true)) {
        return true;
      }
      if (expr.isPower() && expr.exponent().isFraction()) {
        IExpr base = expr.base();
        if (radicand == null) {
          if (!base.isPlus() || !base.isPolynomial(x) || base.linear(x) != null) {
            return false;
          }
          radicand = base;
        } else if (!radicand.equals(base)) {
          return false;
        }
        int denominator = ((IFraction) expr.exponent()).denominator().toIntDefault();
        if (denominator < 2 || denominator > MAX_INDEX) {
          return false;
        }
        index = F.ZZ(index).lcm(F.ZZ(denominator)).toIntDefault();
        return index > 1 && index <= MAX_INDEX;
      }
      return ((IAST) expr).forAll(this::collect);
    }
  }
}
