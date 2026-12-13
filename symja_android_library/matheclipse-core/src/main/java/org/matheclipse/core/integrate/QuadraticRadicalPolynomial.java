package org.matheclipse.core.integrate;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;

/**
 * The integral of a polynomial of large degree times an odd power of the square root of a quadratic
 * with rational coefficients, <code>P(x)*R(x)^(k/2)</code> with <code>k &gt;= -1</code> odd.
 *
 * <p>
 * The integrand is written <code>P1(x)/Sqrt(R)</code> with <code>P1 = P*R^((k+1)/2)</code>, and
 *
 * <pre>
 * Integrate(P1/Sqrt(R), x) = Q(x)*Sqrt(R) + lambda*Integrate(1/Sqrt(R), x)
 * </pre>
 *
 * with <code>deg Q = deg P1 - 1</code>. Differentiating gives <code>P1 = Q'*R + Q*R'/2 +
 * lambda</code>; with <code>R = a + b*x + c*x^2</code> the coefficient of <code>x^n</code> is
 *
 * <pre>
 * p(n) = (n+1)*a*q(n+1) + (n+1/2)*b*q(n) + n*c*q(n-1)
 * </pre>
 *
 * so the coefficients <code>q</code> follow from the top one down in exact steps, and
 * <code>lambda</code> from <code>p(0)</code>. The table-driven reductions build one integral of
 * <code>x^n/Sqrt(R)</code> on top of the two before it and grow with the degree; this reduction is
 * linear in it. Small degrees are left to them, so their forms of the answers stay.
 */
public class QuadraticRadicalPolynomial {

  /** The smallest degree of <code>P1</code> the reduction answers. */
  static final int MIN_DEGREE = 13;

  /**
   * The largest degree of <code>P1</code> the reduction answers: the bit length of the coefficients
   * of <code>Q</code> grows with the degree, so the work grows with its square, and the answer has
   * a term for each power of <code>x</code>.
   */
  static final int MAX_DEGREE = 2000;

  private QuadraticRadicalPolynomial() {}

  /**
   * The antiderivative of <code>P(x)*R(x)^(k/2)</code>, or {@link F#NIL} for another integrand,
   * symbolic coefficients or a degree of <code>P*R^((k+1)/2)</code> below {@link #MIN_DEGREE} or
   * above {@link #MAX_DEGREE}.
   *
   * @param fx the integrand
   * @param x the integration variable
   * @param engine the evaluation engine
   * @return the antiderivative or {@link F#NIL}
   */
  @AllowNIL
  public static IExpr integrate(IExpr fx, IExpr x, EvalEngine engine) {
    if (!Config.INTEGRATE_ALGORITHM_QUADRATIC_RADICAL_POLYNOMIAL || !x.isSymbol()
        || !(fx.isPower() || fx.isTimes())) {
      return F.NIL;
    }
    IExpr radicand = F.NIL;
    IInteger exponentNumerator = null;
    IASTAppendable polynomialFactors = F.TimesAlloc(4);
    IAST factors = fx.isTimes() ? (IAST) fx : F.Times(fx);
    for (IExpr factor : factors) {
      if (factor.isPower() && factor.exponent().isFraction()
          && ((IFraction) factor.exponent()).denominator().equals(F.C2)
          && !factor.base().isFree(x)) {
        if (radicand.isPresent()) {
          return F.NIL;
        }
        radicand = factor.base();
        exponentNumerator = ((IFraction) factor.exponent()).numerator();
      } else if (factor.isFree(x) ? factor.isRational() : factor.isPolynomial(x)) {
        polynomialFactors.append(factor);
      } else {
        return F.NIL;
      }
    }
    final int k = radicand.isPresent() ? exponentNumerator.toIntDefault() : Integer.MIN_VALUE;
    if (k < -1) {
      return F.NIL;
    }
    // the degree of P, from the degrees of its factors: the product of nonzero polynomials has
    // their sum
    long polynomialDegree = 0L;
    for (IExpr factor : polynomialFactors) {
      if (!factor.isFree(x)) {
        final int factorDegree = engine.evaluate(F.Exponent(factor, x)).toIntDefault();
        if (factorDegree < 0) {
          return F.NIL;
        }
        polynomialDegree += factorDegree;
      }
    }
    // R has degree 2, so P1 = P*R^rPower has degree deg P + 2*rPower: the bounds are checked
    // before anything is expanded
    final long rPower = (k + 1L) / 2L;
    final long expectedDegree = polynomialDegree + 2L * rPower;
    if (expectedDegree < MIN_DEGREE || expectedDegree > maxDegree()) {
      return F.NIL;
    }
    IRational[] r = rationalCoefficients(radicand, x, engine);
    if (r == null || r.length != 3 || r[2].isZero()) {
      return F.NIL;
    }
    IExpr p1 = engine.evaluate(
        F.Expand(F.Times(polynomialFactors.oneIdentity1(), F.Power(radicand, F.ZZ(rPower)))));
    IRational[] p = rationalCoefficients(p1, x, engine);
    if (p == null || p.length - 1 < MIN_DEGREE || p.length - 1 > maxDegree()) {
      return F.NIL;
    }
    final int degree = p.length - 1;
    final IRational a = r[0];
    final IRational b = r[1];
    final IRational c = r[2];
    // q[j] for j = 0..degree, with q[degree] = q[degree+1] = 0
    IRational[] q = new IRational[degree + 2];
    q[degree] = F.C0;
    q[degree + 1] = F.C0;
    for (int n = degree; n >= 1; n--) {
      engine.checkTimeLimit();
      IRational rest = p[n].subtract(a.multiply(n + 1).multiply(q[n + 1]))
          .subtract(b.multiply(F.QQ(2 * n + 1, 2)).multiply(q[n]));
      q[n - 1] = rest.divideBy(c.multiply(n));
    }
    IRational lambda = p[0].subtract(a.multiply(q[1])).subtract(b.multiply(q[0]).divideBy(2));

    IExpr algebraicPart = F.Times(factoredQuotient(q, degree, x, engine), F.Sqrt(radicand));
    if (lambda.isZero()) {
      return engine.evaluate(algebraicPart);
    }
    IExpr reciprocalRoot = engine.evaluate(F.Integrate(F.Power(radicand, F.CN1D2), x));
    if (reciprocalRoot.isPresent() && reciprocalRoot.isFree(S.Integrate)) {
      return engine.evaluate(F.Plus(algebraicPart, F.Times(lambda, reciprocalRoot)));
    }
    return F.NIL;
  }

  /**
   * <code>Q = c*x^m*Q1</code> with the positive rational content <code>c</code>, the lowest power
   * <code>x^m</code> of <code>Q</code> and a primitive <code>Q1</code> with integer coefficients:
   * the common denominator of the coefficients of <code>Q</code> is written once. The sign stays in
   * <code>Q1</code>; a negative <code>c</code> would be multiplied into the sum by the evaluation
   * of the product anyway.
   *
   * @param q the coefficients of <code>Q</code>, lowest first, not all zero
   * @param degree the number of coefficients
   */
  private static IExpr factoredQuotient(IRational[] q, int degree, IExpr x, EvalEngine engine) {
    int lowest = 0;
    while (q[lowest].isZero()) {
      lowest++;
    }
    int highest = degree - 1;
    while (q[highest].isZero()) {
      highest--;
    }
    IInteger numeratorGcd = F.C0;
    IInteger denominatorLcm = F.C1;
    for (int j = lowest; j <= highest; j++) {
      if (!q[j].isZero()) {
        numeratorGcd = numeratorGcd.gcd(q[j].numerator().abs());
        denominatorLcm = denominatorLcm.lcm(q[j].denominator());
      }
    }
    final IRational content = F.QQ(numeratorGcd, denominatorLcm);
    IASTAppendable primitive = F.PlusAlloc(highest - lowest + 1);
    for (int j = lowest; j <= highest; j++) {
      if (!q[j].isZero()) {
        primitive.append(F.Times(q[j].divideBy(content), F.Power(x, F.ZZ(j - lowest))));
      }
    }
    return F.Times(content, F.Power(x, F.ZZ(lowest)), engine.evaluate(primitive.oneIdentity0()));
  }

  /** {@link #MAX_DEGREE}, or a smaller limit of the polynomial degree of the engine. */
  private static int maxDegree() {
    return Math.min(MAX_DEGREE, Config.MAX_POLYNOMIAL_DEGREE);
  }

  /**
   * The rational coefficients of the polynomial <code>poly</code> in <code>x</code>, lowest first,
   * or <code>null</code> if a coefficient is not rational.
   */
  private static IRational[] rationalCoefficients(IExpr poly, IExpr x, EvalEngine engine) {
    if (!poly.isPolynomial(x)) {
      return null;
    }
    IExpr list = engine.evaluate(F.CoefficientList(poly, x));
    if (!list.isList() || list.argSize() == 0) {
      return null;
    }
    IAST coefficients = (IAST) list;
    IRational[] result = new IRational[coefficients.argSize()];
    for (int i = 1; i < coefficients.size(); i++) {
      if (!coefficients.get(i).isRational()) {
        return null;
      }
      result[i - 1] = (IRational) coefficients.get(i);
    }
    return result;
  }
}
