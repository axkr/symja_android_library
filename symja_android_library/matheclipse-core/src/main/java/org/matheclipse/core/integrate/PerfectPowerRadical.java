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
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Integration of a function with the root of a perfect power in it, like
 * <code>1/(2+((1+x^2)^3)^(1/3))</code> or <code>1/(x+Sqrt((x-1)^2*(x^2+1)))</code>.
 *
 * <p>
 * The root of a product is the product of the roots only up to a locally constant factor
 * <code>k</code>:
 *
 * <pre>
 * (g^q*w)^(1/q) = k * g * w^(1/q),   k^q = 1
 * </pre>
 *
 * The factor has the derivative <code>0</code> wherever it is continuous, so the integrand is
 * integrated with a symbol in the place of <code>k</code>, and
 * <code>(g^q*w)^(1/q)/(g*w^(1/q))</code> is written back into the antiderivative. For a square root
 * the integrand is split into <code>a+b*k</code> first, with <code>k^2 == 1</code>, which leaves two
 * integrals without a parameter.
 */
public class PerfectPowerRadical {

  /** Maximum index of the root. */
  private static final int MAX_INDEX = 12;

  /** Maximum number of different radicands with a perfect power in them. */
  private static final int MAX_ROOTS = 8;

  /** The largest index for which an antiderivative is computed for each root of unity. */
  private static final int MAX_INTERPOLATED_INDEX = 4;

  private PerfectPowerRadical() {}

  /** The root <code>u^(1/index) == k*g*rest^(1/index)</code>. */
  private static final class Root {
    final IExpr radicand;
    final int index;
    final IExpr g;
    final IExpr rest;

    Root(IExpr radicand, int index, IExpr g, IExpr rest) {
      this.radicand = radicand;
      this.index = index;
      this.g = g;
      this.rest = rest;
    }

    /** <code>rest^(p/index)</code> */
    IExpr restPower(IExpr p) {
      return F.Power(rest, F.Times(p, F.QQ(1, index)));
    }

    /** The locally constant factor written with the root. */
    IExpr factor() {
      return F.Times(F.Power(radicand, F.QQ(1, index)), F.Power(g, F.CN1),
          restPower(F.CN1));
    }
  }

  /**
   * Try to integrate with the root of a perfect power written as a locally constant factor times a
   * function of a lower degree.
   *
   * @param integrand the integrand
   * @param x the integration variable
   * @param engine the evaluation engine
   * @return the antiderivative or {@link F#NIL}
   */
  public static @AllowNIL IExpr integrate(IExpr integrand, IExpr x, EvalEngine engine) {
    if (!Config.INTEGRATE_ALGORITHM_RADICAL_SUBSTITUTION) {
      return F.NIL;
    }
    try {
      final Root root = findRoot(integrand, x, false, engine);
      if (root == null) {
        return F.NIL;
      }
      final ISymbol k = F.Dummy("pp$k");
      final IExpr inFactor = engine.evaluate(F.subst(integrand, e -> {
        if (isRootOf(e, root.radicand)) {
          IExpr p = ((IRational) e.exponent()).multiply(F.ZZ(root.index));
          return F.Times(F.Power(k, p), F.Power(root.g, p), root.restPower(p));
        }
        return F.NIL;
      }));
      IExpr antiderivative = root.index == 2 ? integrateSplit(inFactor, k, x, engine) : F.NIL;
      if (antiderivative.isNIL()) {
        antiderivative = integrateClosed(inFactor, x, engine);
      }
      if (antiderivative.isPresent() && isDegenerate(antiderivative, k, root.index, x, engine)) {
        antiderivative = F.NIL;
      }
      if (antiderivative.isNIL()) {
        antiderivative = interpolated(inFactor, k, root.index, x, engine);
      }
      if (antiderivative.isNIL()) {
        return F.NIL;
      }
      IExpr result = engine.evaluate(F.subst(antiderivative, k, root.factor()));
      return result.isSpecialsFree()
          && !AntiderivativeCheck.contradicts(result, integrand, x, engine) ? result : F.NIL;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * Write the roots of an even index for real <code>x</code>:
   * <code>(g^n*w)^(1/n) == Abs(g)*w^(1/n)</code>. A definite integral is split at the zeros of
   * <code>g</code> then, where an antiderivative with a locally constant factor jumps.
   *
   * @param parameters the parameters in the factors <code>g</code>, for whose real values the
   *        rewrite holds, are appended to this list
   * @return the integrand with <code>Abs</code> or {@link F#NIL} if there is no such root
   */
  public static @AllowNIL IExpr realForm(IExpr integrand, IExpr x, IASTAppendable parameters,
      EvalEngine engine) {
    if (!Config.INTEGRATE_ALGORITHM_RADICAL_SUBSTITUTION
        || integrand.isFree(e -> e.isPower() && e.exponent().isFraction(), true)) {
      return F.NIL;
    }
    IExpr result = integrand;
    for (int i = 0; i < MAX_ROOTS; i++) {
      final Root even = findRoot(result, x, true, engine);
      if (even == null || !isRealFunction(even.g, x, parameters)) {
        break;
      }
      final IExpr magnitude = magnitude(engine.evaluate(F.Factor(even.g)));
      result = engine.evaluate(F.subst(result, e -> {
        if (isRootOf(e, even.radicand)) {
          IExpr p = ((IRational) e.exponent()).multiply(F.ZZ(even.index));
          return F.Times(F.Power(magnitude, p), even.restPower(p));
        }
        return F.NIL;
      }));
    }
    return result == integrand ? F.NIL : result;
  }

  /** <code>Abs(g)</code> factor by factor, so that each factor is split at its own zeros. */
  private static IExpr magnitude(IExpr g) {
    if (g.isTimes()) {
      return ((IAST) g).map(S.Times, PerfectPowerRadical::magnitude);
    }
    if (g.isPower() && g.exponent().isInteger()) {
      return F.Power(magnitude(g.base()), g.exponent());
    }
    return F.Abs(g);
  }

  /**
   * Whether a function of <code>x</code> is real for real <code>x</code> and real parameters.
   *
   * @param parameters the parameters are appended to this list
   */
  private static boolean isRealFunction(IExpr g, IExpr x, IASTAppendable parameters) {
    if (g.equals(x)) {
      return true;
    }
    if (g.isNumericFunction()) {
      return g.isRealResult();
    }
    if (g.isVariable()) {
      if (!parameters.contains(g)) {
        parameters.append(g);
      }
      return true;
    }
    if (g.isPlus() || g.isTimes()) {
      return ((IAST) g).forAll(part -> isRealFunction(part, x, parameters));
    }
    return g.isPower() && g.exponent().isInteger() && isRealFunction(g.base(), x, parameters);
  }

  /**
   * Whether a coefficient of the antiderivative is undefined for one of the values which
   * <code>k</code> has: <code>1/(1-k^3)</code> is, for a factor with <code>k^3 == 1</code>.
   */
  private static boolean isDegenerate(IExpr antiderivative, ISymbol k, int index, IExpr x,
      EvalEngine engine) {
    final IASTAppendable zeros = F.ListAlloc(4);
    antiderivative.has(e -> {
      IExpr part = e.isPower() ? e.base() : e.isLog() ? e.first() : F.NIL;
      if (part.isPresent() && part.isFree(x, true) && !part.isFree(k, true)
          && !part.equals(k) && !zeros.contains(part)) {
        zeros.append(part);
      }
      return false;
    }, true);
    for (int i = 1; i < zeros.size(); i++) {
      for (int j = 0; j < index; j++) {
        IExpr root = engine.evaluate(F.Power(F.CN1, F.QQ(2 * j, index)));
        if (engine.evalTrue(F.PossibleZeroQ(F.subst(zeros.get(i), k, root)))) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * The antiderivative for each value <code>k_j</code> of the locally constant factor, a root of
   * unity of the given index, joined by the polynomials <code>L_j(k)</code> which are 1 at
   * <code>k_j</code> and 0 at the other roots: <code>1/n*Sum((k/k_j)^i, {i,0,n-1})</code>. It
   * also holds where the antiderivative with a symbolic <code>k</code> divides by zero at a root.
   *
   * @return {@link F#NIL} if one of the integrals has no closed form
   */
  private static @AllowNIL IExpr interpolated(IExpr integrand, ISymbol k, int index, IExpr x,
      EvalEngine engine) {
    if (index > MAX_INTERPOLATED_INDEX) {
      return F.NIL;
    }
    IASTAppendable sum = F.PlusAlloc(index);
    for (int j = 0; j < index; j++) {
      IExpr kj = engine.evaluate(F.Power(F.CN1, F.QQ(2 * j, index)));
      IExpr antiderivative = integrateClosed(engine.evaluate(F.subst(integrand, k, kj)), x, engine);
      if (antiderivative.isNIL()) {
        return F.NIL;
      }
      IASTAppendable basis = F.PlusAlloc(index);
      for (int i = 0; i < index; i++) {
        basis.append(F.Power(F.Divide(k, kj), F.ZZ(i)));
      }
      sum.append(F.Times(F.QQ(1, index), basis, antiderivative));
    }
    return engine.evaluate(sum);
  }

  private static boolean isRootOf(IExpr e, IExpr radicand) {
    return e.isPower() && e.exponent().isFraction() && e.base().equals(radicand);
  }

  /**
   * The first root in the integrand whose radicand has a factor with a power of its index.
   *
   * @param even look only for the roots of an even index
   */
  private static Root findRoot(IExpr integrand, IExpr x, boolean even, EvalEngine engine) {
    final IASTAppendable radicands = F.ListAlloc(4);
    integrand.has(e -> {
      if (e.isPower() && e.exponent().isFraction() && !e.base().isFree(x, true)
          && !radicands.contains(e.base()) && e.base()
              .isRationalFunctionShape(part -> part.isFree(x, true) || part.equals(x))) {
        radicands.append(e.base());
      }
      return false;
    }, true);
    for (int i = 1; i < radicands.size(); i++) {
      engine.checkTimeLimit();
      final IExpr radicand = radicands.get(i);
      final int[] index = {1};
      integrand.has(e -> {
        if (isRootOf(e, radicand) && index[0] <= MAX_INDEX) {
          int denominator = ((IRational) e.exponent()).denominator().toIntDefault();
          index[0] = denominator > 0 && denominator <= MAX_INDEX
              ? index[0] / greatestCommonDivisor(index[0], denominator) * denominator
              : Integer.MAX_VALUE;
        }
        return false;
      }, true);
      if (index[0] > 1 && index[0] <= MAX_INDEX && (!even || (index[0] & 1) == 0)) {
        Root root = split(radicand, index[0], x, engine);
        if (root != null) {
          return root;
        }
      }
    }
    return null;
  }

  private static int greatestCommonDivisor(int a, int b) {
    return b == 0 ? a : greatestCommonDivisor(b, a % b);
  }

  /**
   * Take the powers of the index out of the radicand.
   *
   * @return <code>null</code> if there are none
   */
  private static Root split(IExpr radicand, int index, IExpr x, EvalEngine engine) {
    final IExpr quotient = engine.evaluate(F.Together(radicand));
    final IASTAppendable g = F.TimesAlloc(4);
    final IASTAppendable rest = F.TimesAlloc(4);
    for (int sign = 1; sign >= -1; sign -= 2) {
      IExpr part = engine.evaluate(sign > 0 ? F.Numerator(quotient) : F.Denominator(quotient));
      if (part.isFree(x, true)) {
        rest.append(F.Power(part, F.ZZ(sign)));
        continue;
      }
      IExpr factors = engine.evaluate(F.FactorSquareFreeList(part));
      if (!factors.isListOfLists()) {
        return null;
      }
      for (IExpr factor : (IAST) factors) {
        int exponent = factor.second().toIntDefault();
        if (exponent <= 0) {
          return null;
        }
        int whole = factor.first().isFree(x, true) ? 0 : exponent / index;
        if (whole > 0) {
          g.append(F.Power(factor.first(), F.ZZ(sign * whole)));
        }
        if (exponent > whole * index) {
          rest.append(F.Power(factor.first(), F.ZZ(sign * (exponent - whole * index))));
        }
      }
    }
    return g.isEmpty() ? null
        : new Root(radicand, index, engine.evaluate(g), engine.evaluate(rest));
  }

  /**
   * Integrate <code>a+b*k</code> with <code>k^2 == 1</code>, where <code>a</code> and
   * <code>b</code> are free of <code>k</code>.
   */
  private static @AllowNIL IExpr integrateSplit(IExpr integrand, ISymbol k, IExpr x,
      EvalEngine engine) {
    final IExpr quotient = engine.evaluate(F.Together(integrand));
    final IExpr[] n = modulo(engine.evaluate(F.Numerator(quotient)), k, engine);
    final IExpr[] d = modulo(engine.evaluate(F.Denominator(quotient)), k, engine);
    if (n == null || d == null) {
      return F.NIL;
    }
    // (n0+n1*k)/(d0+d1*k) == (n0+n1*k)*(d0-d1*k)/(d0^2-d1^2)
    final IExpr norm = engine.evaluate(F.Expand(F.Subtract(F.Sqr(d[0]), F.Sqr(d[1]))));
    if (norm.isZero()) {
      return F.NIL;
    }
    final IExpr a = engine.evaluate(F.Together(F.Divide(
        F.Expand(F.Subtract(F.Times(n[0], d[0]), F.Times(n[1], d[1]))), norm)));
    final IExpr b = engine.evaluate(F.Together(F.Divide(
        F.Expand(F.Subtract(F.Times(n[1], d[0]), F.Times(n[0], d[1]))), norm)));
    final IExpr even = integrateClosed(a, x, engine);
    if (even.isNIL()) {
      return F.NIL;
    }
    final IExpr odd = integrateClosed(b, x, engine);
    return odd.isPresent() ? F.Plus(even, F.Times(k, odd)) : F.NIL;
  }

  /**
   * The sums of the even and of the odd coefficients of a polynomial in <code>k</code>.
   *
   * @return <code>null</code> if <code>polynomial</code> isn't a polynomial in <code>k</code>
   */
  private static IExpr[] modulo(IExpr polynomial, ISymbol k, EvalEngine engine) {
    IExpr expanded = engine.evaluate(F.Expand(polynomial));
    if (!engine.evaluate(F.PolynomialQ(expanded, k)).isTrue()) {
      return null;
    }
    IExpr list = engine.evaluate(F.CoefficientList(expanded, k));
    if (!list.isList()) {
      return null;
    }
    IAST coefficients = (IAST) list;
    IASTAppendable even = F.PlusAlloc(coefficients.size());
    IASTAppendable odd = F.PlusAlloc(coefficients.size());
    for (int i = 1; i < coefficients.size(); i++) {
      ((i & 1) == 1 ? even : odd).append(coefficients.get(i));
    }
    return new IExpr[] {engine.evaluate(even), engine.evaluate(odd)};
  }

  private static @AllowNIL IExpr integrateClosed(IExpr integrand, IExpr x, EvalEngine engine) {
    if (integrand.isZero()) {
      return F.C0;
    }
    IExpr result = engine.evaluate(F.Integrate(integrand, x));
    if (!result.isFree(S.Integrate)) {
      // the rules split a sum over the root of a quadratic into terms which they don't finish
      result = QuadraticRadicalIntegration.integrate(integrand, x, engine);
    }
    return result.isPresent() && result.isFree(S.Integrate) ? result : F.NIL;
  }
}
