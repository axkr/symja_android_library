package org.matheclipse.core.integrate;

import java.util.Map;
import java.util.TreeMap;
import org.hipparchus.util.ArithmeticUtils;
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
 * Integrate a sum of rational functions times powers of one radical <code>y = u^(1/n)</code>, or of
 * one real root <code>y = Surd(u, n)</code>, of a polynomial <code>u</code> of degree 2 or higher,
 * if the antiderivative is such a sum again.
 *
 * <p>
 * The terms of such a sum are often not integrable on their own: <code>(3+x^2)^(1/3)</code> and
 * <code>x^2/(3+x^2)^(2/3)</code> are elliptic integrals, while
 * <code>(3+x^2)^(1/3)+2/3*x^2/(3+x^2)^(2/3)</code> is the derivative of
 * <code>x*(3+x^2)^(1/3)</code>. The sum is written as <code>R0+R1*y+...+R(n-1)*y^(n-1)</code> with
 * <code>y^n == u</code>. The derivative of <code>Q*y^r</code> is
 *
 * <pre>
 * (Q' + r/n*u'/u*Q) * y^r
 * </pre>
 *
 * so every <code>Rr</code> gives a linear differential equation of its own for a rational function
 * <code>Q</code>, whose denominator and degree are known, and the coefficients of its numerator
 * solve linear equations.
 */
public class RadicalDerivative {

  private static final int MAX_INDEX = 12;

  /** The highest degree of the numerator of <code>Q</code>. */
  private static final int MAX_DEGREE = 24;

  private RadicalDerivative() {}

  /** The radical <code>y</code> of an integrand. */
  private static final class Radical {
    IExpr radicand = null;
    boolean surd = false;
    int index = 1;
    /** The number of the terms in which it occurs. */
    int terms = 0;

    /** Whether <code>e</code> is a root which fits to the ones before, or none at all. */
    boolean add(IExpr e, IExpr x) {
      final boolean isSurd = e.isAST(S.Surd, 3);
      final int n;
      if (isSurd) {
        n = e.second().toIntDefault();
      } else {
        n = ((IRational) e.exponent()).denominator().toIntDefault();
      }
      if (n < 2 || n > MAX_INDEX) {
        return false;
      }
      if (radicand == null) {
        radicand = e.first();
        surd = isSurd;
        index = n;
        return true;
      }
      if (surd != isSurd || !radicand.equals(e.first()) || (isSurd && n != index)) {
        return false;
      }
      index = index / ArithmeticUtils.gcd(index, n) * n;
      return index <= MAX_INDEX;
    }
  }

  private static boolean isRoot(IExpr e, IExpr x) {
    return (e.isAST(S.Surd, 3) || (e.isPower() && e.exponent().isFraction()))
        && !e.first().isFree(x);
  }

  /**
   * The antiderivative of <code>integrand</code>.
   *
   * @return {@link F#NIL} if the integrand is no such sum or its antiderivative is none
   */
  public static @AllowNIL IExpr integrate(IExpr integrand, IExpr x, EvalEngine engine) {
    if (!Config.INTEGRATE_ALGORITHM_RADICAL_DERIVATIVE || !x.isSymbol()) {
      return F.NIL;
    }
    final Radical radical = radicalOf(integrand, x);
    if (radical == null) {
      return F.NIL;
    }
    try {
      final ISymbol y = F.Dummy("y");
      final int n = radical.index;
      IExpr inY = integrand.replaceAll(e -> {
        if (isRoot(e, x)) {
          return radical.surd ? y
              : F.Power(y, ((IRational) e.exponent()).multiply(F.ZZ(n)));
        }
        return F.NIL;
      }).orElse(integrand);
      inY = engine.evaluate(F.Expand(inY));
      final Map<Integer, IASTAppendable> parts = new TreeMap<Integer, IASTAppendable>();
      for (IExpr term : inY.isPlus() ? (IAST) inY : F.list(inY)) {
        if (!addTerm(term, x, y, radical, parts)) {
          return F.NIL;
        }
      }
      final IASTAppendable result = F.PlusAlloc(parts.size());
      final IExpr root =
          radical.surd ? F.Surd(radical.radicand, F.ZZ(n)) : F.Power(radical.radicand, F.QQ(1, n));
      for (Map.Entry<Integer, IASTAppendable> part : parts.entrySet()) {
        final int r = part.getKey();
        if (r == 0) {
          continue;
        }
        IExpr q = solve(engine.evaluate(F.Together(part.getValue())), F.QQ(r, n),
            radical.radicand, x, engine);
        if (q.isNIL()) {
          return F.NIL;
        }
        result.append(F.Times(q, radical.surd ? F.Power(root, F.ZZ(r))
            : F.Power(radical.radicand, F.QQ(r, n))));
      }
      if (parts.containsKey(0)) {
        IExpr rational = engine.evaluate(F.Integrate(parts.get(0), x));
        if (!rational.isFree(S.Integrate, true)) {
          return F.NIL;
        }
        result.append(rational);
      }
      return engine.evaluate(result);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * The one radical of a sum with two or more terms in it, or of an expression in one real root.
   *
   * @return <code>null</code> if there is no such radical
   */
  private static Radical radicalOf(IExpr integrand, IExpr x) {
    if (!integrand.isPlus() && integrand.isFree(S.Surd, true)) {
      return null;
    }
    final Radical radical = new Radical();
    for (IExpr term : integrand.isPlus() ? (IAST) integrand : F.list(integrand)) {
      final boolean[] state = {true, false};
      term.isFree(e -> {
        if (state[0] && isRoot(e, x)) {
          state[1] = true;
          state[0] = radical.add(e, x);
        }
        return !state[0];
      }, true);
      if (!state[0]) {
        return null;
      }
      if (state[1]) {
        radical.terms++;
      }
    }
    if (radical.radicand == null || (radical.terms < 2 && !radical.surd)
        || !radical.radicand.isPolynomial(x) || radical.radicand.isPolynomialOfMaxDegree(x, 1L)) {
      return null;
    }
    return radical;
  }

  /** Add <code>c*y^k</code> as <code>c*u^j</code> to the part <code>r</code> with <code>k == r+n*j</code>. */
  private static boolean addTerm(IExpr term, IExpr x, IExpr y, Radical radical,
      Map<Integer, IASTAppendable> parts) {
    int k = 0;
    final IASTAppendable coefficient = F.TimesAlloc(4);
    for (IExpr factor : term.isTimes() ? (IAST) term : F.list(term)) {
      if (factor.equals(y)) {
        k++;
      } else if (factor.isPower() && factor.base().equals(y)) {
        final int exponent = factor.exponent().toIntDefault(Integer.MIN_VALUE);
        if (exponent == Integer.MIN_VALUE) {
          return false;
        }
        k += exponent;
      } else if (!factor.isFree(y) || !RationalIntegration.isRationalFunction(factor, x)
          && !factor.isFree(x)) {
        return false;
      } else {
        coefficient.append(factor);
      }
    }
    final int r = Math.floorMod(k, radical.index);
    coefficient.append(F.Power(radical.radicand, F.ZZ((k - r) / radical.index)));
    parts.computeIfAbsent(r, key -> F.PlusAlloc(4)).append(coefficient);
    return true;
  }

  /**
   * The rational function <code>q</code> of <code>x</code> with
   * <code>q' + a*u'/u*q == rhs</code>.
   *
   * @param rhs a rational function in one fraction
   * @return {@link F#NIL} if there is none
   */
  private static @AllowNIL IExpr solve(IExpr rhs, IExpr a, IExpr u, IExpr x, EvalEngine engine) {
    if (rhs.isZero()) {
      return F.C0;
    }
    final IExpr num = engine.evaluate(F.Expand(F.Numerator(rhs)));
    final IExpr den = engine.evaluate(F.Expand(F.Denominator(rhs)));
    if (!num.isPolynomial(x) || !den.isPolynomial(x)) {
      return F.NIL;
    }
    // a pole of order m of the right side is one of order m-1 of q
    final IExpr qDen = engine.evaluate(F.PolynomialGCD(den, F.D(den, x)));
    final int degreeU = degree(u, x, engine);
    final int degreeDen = degree(den, x, engine);
    final int degreeNum = degree(num, x, engine);
    final int degreeQDen = degree(qDen, x, engine);
    if (degreeU < 0 || degreeDen < 0 || degreeNum < 0 || degreeQDen < 0) {
      return F.NIL;
    }
    int degree = degreeNum - degreeDen + 1;
    final IExpr cancelling = engine.evaluate(F.Times(a, F.ZZ(-degreeU)));
    if (cancelling.isInteger()) {
      // the leading terms of q' and a*u'/u*q cancel
      degree = Math.max(degree, cancelling.toIntDefault());
    }
    degree += degreeQDen;
    if (degree < 0 || degree > MAX_DEGREE) {
      return F.NIL;
    }
    engine.checkTimeLimit();
    // u*den*(p'*qDen - p*qDen') + a*u'*den*p*qDen == num*u*qDen^2 for the numerator p
    final IExpr qDenD = engine.evaluate(F.D(qDen, x));
    final IExpr uD = engine.evaluate(F.D(u, x));
    final IExpr right = engine.evaluate(F.Expand(F.Times(num, u, F.Sqr(qDen))));
    final IExpr[] columns = new IExpr[degree + 1];
    int rows = degree(right, x, engine) + 1;
    for (int i = 0; i <= degree; i++) {
      final IExpr p = F.Power(x, F.ZZ(i));
      final IExpr pD = i == 0 ? F.C0 : F.Times(F.ZZ(i), F.Power(x, F.ZZ(i - 1L)));
      columns[i] = engine.evaluate(F.Expand(F.Plus(
          F.Times(u, den, F.Subtract(F.Times(pD, qDen), F.Times(p, qDenD))),
          F.Times(a, uD, den, p, qDen))));
      rows = Math.max(rows, degree(columns[i], x, engine) + 1);
    }
    final IASTAppendable matrix = F.ListAlloc(rows);
    final IASTAppendable vector = F.ListAlloc(rows);
    for (int row = 0; row < rows; row++) {
      final IASTAppendable line = F.ListAlloc(degree + 1);
      for (IExpr column : columns) {
        line.append(F.Coefficient(column, x, F.ZZ(row)));
      }
      matrix.append(line);
      vector.append(F.Coefficient(right, x, F.ZZ(row)));
    }
    final IExpr solution = engine.evalQuiet(F.LinearSolve(matrix, vector));
    if (!solution.isList() || solution.argSize() != degree + 1) {
      return F.NIL;
    }
    final IASTAppendable numerator = F.PlusAlloc(degree + 1);
    for (int i = 0; i <= degree; i++) {
      numerator.append(F.Times(((IAST) solution).get(i + 1), F.Power(x, F.ZZ(i))));
    }
    return engine.evaluate(F.Factor(F.Divide(numerator, qDen)));
  }

  private static int degree(IExpr polynomial, IExpr x, EvalEngine engine) {
    if (polynomial.isZero()) {
      return 0;
    }
    return engine.evaluate(F.Exponent(polynomial, x)).toIntDefault(-1);
  }
}
