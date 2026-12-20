package org.matheclipse.core.integrate;

import java.util.LinkedHashMap;
import java.util.Map;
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

/**
 * Integration of a rational function of <code>x</code> and <code>y = Sqrt(q)</code> with a
 * quadratic polynomial <code>q</code> over the rational numbers.
 *
 * <p>
 * The integrand is written as <code>A(x) + G(x)/y</code> with rational functions <code>A</code> and
 * <code>G</code>, by multiplying with the conjugate of the denominator and with
 * <code>y = q/y</code>. <code>A</code> is integrated as a rational function and <code>G/y</code>
 * partial fraction by partial fraction:
 * <ul>
 * <li>a simple pole of both at a zero of the conjugate or of the denominator itself gives one
 * logarithm, see {@link #combineSingleSheetPoles},</li>
 * <li>the polynomial part and the fractions over factors of degree 1 and 2 are integrals the rules
 * are written for,</li>
 * <li>a simple pole at the roots <code>r</code> of an irreducible factor <code>d</code> of degree 3
 * or more, with the numerator <code>c</code>, gives the logarithms
 *
 * <pre>
 * Sum over r of c(r)/(d'(r)*s) * Log((x-r)/(2*q(r)+q'(r)*(x-r)+2*s*y)),   s = Sqrt(q(r))
 * </pre>
 *
 * which are written as a <code>RootSum</code>.</li>
 * </ul>
 * Every such integrand has an elementary antiderivative, while the rules stop at a factor common to
 * <code>q</code> and the denominator, like in <code>Sqrt(x+x^2)/(4+7*x+3*x^2)</code>, and at a
 * denominator of degree 3.
 *
 * <p>
 * An integrand in <code>u^(1/n)</code> with a linear <code>u</code>, like
 * <code>1/(1+Sqrt(x+Sqrt(x)))</code>, is first written in <code>s = u^(1/n)</code>.
 */
public class QuadraticRadicalIntegration {

  /** Recursion guard: the partial fractions are integrated by <code>Integrate</code>. */
  private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> Boolean.FALSE);

  /** Maximum degree of the denominator free of the root. */
  private static final int MAX_DEGREE = 24;

  /** Maximum index of the root of a linear function in the radicand. */
  private static final int MAX_INDEX = 12;

  /** Generic points of the numeric diff-back check. */
  private static final double[] SAMPLE_POINTS = new double[] {0.37, 0.83, 1.31, 2.57, -0.61, -1.73};

  private QuadraticRadicalIntegration() {}

  /**
   * Integrate a rational function of <code>x</code> and the square root of a quadratic.
   *
   * @param integrand the integrand
   * @param x the integration variable
   * @param engine the evaluation engine
   * @return the antiderivative or {@link F#NIL}
   */
  public static @AllowNIL IExpr integrate(IExpr integrand, IExpr x, EvalEngine engine) {
    if (!Config.INTEGRATE_ALGORITHM_QUADRATIC_RADICALS || ACTIVE.get().booleanValue()) {
      return F.NIL;
    }
    ACTIVE.set(Boolean.TRUE);
    try {
      IExpr result = integrateInVariable(integrand, x, engine);
      if (result.isNIL()) {
        result = integrateInRoot(integrand, x, engine);
      }
      return result.isPresent() && AntiderivativeCheck.verifyWithNumericFallback(result, integrand,
          x, SAMPLE_POINTS, engine) ? result : F.NIL;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    } finally {
      ACTIVE.set(Boolean.FALSE);
    }
  }

  /**
   * Whether the integrand has a sum with a square root in its denominator: the rules search for
   * seconds before they give such an integrand up, if they don't know its form. They do know the
   * powers of {@link #isLinearWithSameGrowth}, whose antiderivative over the root is a difference
   * of two polynomials which cancel for a large <code>x</code>.
   */
  public static boolean hasRootInDenominatorSum(IExpr integrand, IExpr x) {
    return !integrand.isFree(e -> e.isPower() && e.exponent().isNegative() && e.base().isPlus()
        && !((IAST) e.base()).forAll(term -> isFreeOfRoots(term, x))
        && (e.exponent().isMinusOne() || !isLinearWithSameGrowth((IAST) e.base(), x)), false);
  }

  /**
   * Whether the sum is <code>a+b*x+c*Sqrt(q)</code> with <code>b^2*x^2</code> the leading term of
   * <code>c^2*q</code>, like <code>2+x+Sqrt(x^2-x)</code>: a new variable for <code>x+Sqrt(q)</code>
   * makes it linear.
   */
  private static boolean isLinearWithSameGrowth(IAST sum, IExpr x) {
    IExpr root = F.NIL;
    IASTAppendable rest = F.PlusAlloc(sum.argSize());
    for (IExpr term : sum) {
      if (isFreeOfRoots(term, x)) {
        rest.append(term);
      } else if (root.isPresent()) {
        return false;
      } else {
        root = term;
      }
    }
    final EvalEngine engine = EvalEngine.get();
    IExpr linear = engine.evaluate(rest);
    IExpr square = engine.evaluate(F.ExpandAll(F.Sqr(root)));
    return linear.linear(x) != null && square.isPolynomial(F.list(x))
        && engine.evaluate(F.Exponent(square, x)).isNumEqualInteger(F.C2)
        && engine.evaluate(F.Expand(F.Subtract(F.Coefficient(square, x, F.C2),
            F.Sqr(F.Coefficient(linear, x, F.C1))))).isZero();
  }

  private static boolean isFreeOfRoots(IExpr expr, IExpr x) {
    return expr.isFree(
        e -> e.isPower() && e.exponent().isFraction() && !e.base().isFree(x, true), false);
  }

  /**
   * Substitute <code>x = (s^n-a)/b</code> for the root <code>s = (a+b*x)^(1/n)</code> which a
   * square root in the integrand contains.
   */
  private static @AllowNIL IExpr integrateInRoot(IExpr integrand, IExpr x, EvalEngine engine) {
    final IExpr[] linear = new IExpr[1];
    final int[] index = {1};
    if (!collectLinearRoots(integrand, x, linear, index) || linear[0] == null) {
      return F.NIL;
    }
    final IExpr u = linear[0];
    final int n = index[0];
    final ISymbol s = F.Dummy("qr$s");
    final IExpr[] coefficients = u.equals(x) ? new IExpr[] {F.C0, F.C1} : u.linear(x);
    if (coefficients == null) {
      return F.NIL;
    }
    IExpr inRoot = F.subst(integrand, e -> {
      if (e.isPower() && e.exponent().isFraction() && e.base().equals(u)) {
        return F.Power(s, ((IRational) e.exponent()).multiply(F.ZZ(n)));
      }
      return F.NIL;
    });
    IExpr xOfS = F.Divide(F.Subtract(F.Power(s, F.ZZ(n)), coefficients[0]), coefficients[1]);
    IExpr inner = engine.evaluate(F.Times(F.QQ(n, 1), F.Power(coefficients[1], F.CN1),
        F.Power(s, F.ZZ(n - 1L)), F.subst(inRoot, x, xOfS)));
    IExpr result = integrateInVariable(inner, s, engine);
    return result.isPresent() ? engine.evaluate(F.subst(result, s, F.Power(u, F.QQ(1, n))))
        : F.NIL;
  }

  /**
   * Find the one linear function with roots in <code>expr</code> and the index of the common root.
   * Square roots of other expressions are passed over.
   *
   * @return <code>false</code> if there are roots of different linear functions
   */
  private static boolean collectLinearRoots(IExpr expr, IExpr x, IExpr[] linear, int[] index) {
    if (!expr.isAST() || expr.isFree(x, true)) {
      return true;
    }
    if (expr.isPower() && expr.exponent().isFraction()) {
      IExpr base = expr.base();
      if (base.equals(x) || base.linear(x) != null) {
        if (linear[0] != null && !linear[0].equals(base)) {
          return false;
        }
        linear[0] = base;
        index[0] = ((IFraction) expr.exponent()).denominator().lcm(F.ZZ(index[0])).toIntDefault();
        return index[0] > 1 && index[0] <= MAX_INDEX;
      }
    }
    return ((IAST) expr).forAll(e -> collectLinearRoots(e, x, linear, index));
  }

  private static @AllowNIL IExpr integrateInVariable(IExpr integrand, IExpr x, EvalEngine engine) {
    final IExpr radicand = quadraticRadicand(integrand, x);
    if (radicand.isNIL()) {
      return F.NIL;
    }
    final IExpr q = engine.evaluate(F.Expand(radicand));
    final IExpr y = engine.evaluate(F.Sqrt(q));
    if (!y.isSqrt()) {
      return F.NIL;
    }
    final ISymbol t = F.Dummy("qr$t");
    IExpr inT = F.subst(integrand, e -> {
      if (e.isPower() && e.exponent().isFraction() && e.base().equals(radicand)) {
        return F.Power(t, ((IRational) e.exponent()).multiply(F.C2));
      }
      return F.NIL;
    });
    if (!inT.isRationalFunctionShape(e -> e.isRational() || e.equals(x) || e.equals(t))) {
      return F.NIL;
    }
    IExpr together = engine.evaluate(F.Together(inT));
    // numerator = c+d*y, denominator = a+b*y
    IExpr[] cd = reduce(engine.evaluate(F.Numerator(together)), t, q, engine);
    IExpr[] ab = reduce(engine.evaluate(F.Denominator(together)), t, q, engine);
    if (cd == null || ab == null) {
      return F.NIL;
    }
    // a factor which a and b have in common is one of the denominator, not of the conjugate
    final IExpr factor = engine.evaluate(F.PolynomialGCD(ab[0], ab[1]));
    for (int i = 0; i < ab.length; i++) {
      ab[i] = engine.evaluate(F.PolynomialQuotient(ab[i], factor, x));
    }
    IExpr norm = engine.evaluate(F.Expand(
        F.Times(factor, F.Subtract(F.Sqr(ab[0]), F.Times(F.Sqr(ab[1]), q)))));
    if (norm.isZero() || engine.evaluate(F.Exponent(norm, x)).toIntDefault() > MAX_DEGREE) {
      return F.NIL;
    }
    IExpr rational = engine.evaluate(F.Cancel(F.Divide(
        F.Expand(F.Subtract(F.Times(cd[0], ab[0]), F.Times(cd[1], ab[1], q))), norm)));
    IExpr overRoot = engine.evaluate(F.Cancel(F.Divide(F.Expand(
        F.Times(q, F.Subtract(F.Times(cd[1], ab[0]), F.Times(cd[0], ab[1])))), norm)));
    if (overRoot.isZero()) {
      return F.NIL;
    }
    IASTAppendable rationalTerms = partialFractions(rational, x, engine);
    IASTAppendable rootTerms = partialFractions(overRoot, x, engine);
    IASTAppendable sum = F.PlusAlloc(8);
    if (rootTerms.exists(term -> !isSquareFree(poleFactor(term, x, engine), x, engine))) {
      IASTAppendable overOne = F.PlusAlloc(8);
      IASTAppendable overY = F.PlusAlloc(8);
      IASTAppendable simpleRational = reducePoles(rationalTerms, F.C1, x, overOne, engine);
      IASTAppendable simpleRoot = reducePoles(rootTerms, q, x, overY, engine);
      if (simpleRational.isPresent() && simpleRoot.isPresent()) {
        rationalTerms = simpleRational;
        rootTerms = simpleRoot;
        sum.append(overDenominator(engine.evaluate(F.Together(overOne)),
            engine.evaluate(F.Together(overY)),
            engine.evaluate(F.Denominator(together)), t, x, q, y, engine));
      } else if (rootTerms
          .exists(term -> isRepeatedHighDegree(poleFactor(term, x, engine), x, engine))) {
        return F.NIL;
      }
    }
    combineSingleSheetPoles(rationalTerms, rootTerms, ab, x, q, y, sum, engine);
    if (rationalTerms.argSize() > 0) {
      IExpr part = closedForm(engine.evaluate(F.Together(rationalTerms)), x, engine);
      if (part.isNIL()) {
        return F.NIL;
      }
      sum.append(part);
    }
    if (rootTerms.argSize() > 0) {
      IExpr part = integrateOverRoot(rootTerms, x, q, y, engine);
      if (part.isNIL()) {
        return F.NIL;
      }
      sum.append(part);
    }
    return engine.evaluate(sum);
  }

  private static IASTAppendable partialFractions(IExpr rational, IExpr x, EvalEngine engine) {
    IExpr apart = engine.evaluate(F.Apart(rational, x));
    IASTAppendable terms = F.PlusAlloc(8);
    if (apart.isPlus()) {
      terms.appendArgs((IAST) apart);
    } else if (!apart.isZero()) {
      terms.append(apart);
    }
    return terms;
  }

  /**
   * Hermite reduction of the repeated poles of partial fractions <code>c/d^m</code> (for
   * <code>q == 1</code>) or <code>c/(d^m*y)</code>: with <code>k = m-1</code> and
   * <code>u = -c/(k*d'*q)</code> modulo <code>d</code>
   *
   * <pre>
   * c/(d^m*y) == D(u*y/d^k, x) + ((c+k*u*d'*q)/d-u'*q-u*q'/2)/(d^k*y)
   * </pre>
   *
   * @param algebraic the factors <code>u/d^k</code> of <code>y</code> are appended here
   * @return the remaining fractions with simple poles, one for each <code>d</code>, and
   *         polynomials, or {@link F#NIL} if a repeated <code>d</code> has a root of
   *         <code>q</code>
   */
  private static @AllowNIL IASTAppendable reducePoles(IAST terms, IExpr q, IExpr x,
      IASTAppendable algebraic, EvalEngine engine) {
    final Map<IExpr, IASTAppendable> numerators = new LinkedHashMap<>();
    final IASTAppendable result = F.PlusAlloc(terms.argSize() + 1);
    for (IExpr term : terms) {
      engine.checkTimeLimit();
      final IExpr power = poleFactor(term, x, engine);
      if (power.isFree(x, true)) {
        result.append(term);
        continue;
      }
      final IExpr gcd = engine.evaluate(F.PolynomialGCD(power, F.D(power, x)));
      IExpr d = gcd.isFree(x, true) ? power
          : withoutContent(engine.evaluate(F.Expand(F.PolynomialQuotient(power, gcd, x))), engine);
      if (engine.evaluate(F.Coefficient(d, x, F.Exponent(d, x))).isNegative()) {
        d = engine.evaluate(F.Expand(F.Negate(d)));
      }
      int m = engine.evaluate(F.Divide(F.Exponent(power, x), F.Exponent(d, x))).toIntDefault();
      if (m < 1) {
        return F.NIL;
      }
      IExpr c = engine.evaluate(F.Expand(F.Cancel(F.Times(term, F.Power(d, F.ZZ(m))))));
      if (m > 1) {
        final IExpr dq = engine.evaluate(F.Expand(F.Times(F.D(d, x), q)));
        final IExpr inverse = inverseModulo(dq, d, x, engine);
        if (inverse.isNIL() || !c.isPolynomial(x)) {
          return F.NIL;
        }
        for (int k = m - 1; k >= 1; k--) {
          IExpr u = engine.evaluate(F.PolynomialRemainder(
              F.Expand(F.Times(F.QQ(-1, k), c, inverse)), d, x));
          algebraic.append(F.Divide(u, F.Power(d, F.ZZ(k))));
          IExpr quotient =
              engine.evaluate(F.PolynomialQuotient(F.Expand(F.Plus(c, F.Times(F.ZZ(k), u, dq))), d, x));
          c = engine.evaluate(F.Expand(F.Plus(quotient, F.Times(F.CN1, q, F.D(u, x)),
              F.Times(F.CN1D2, u, F.D(q, x)))));
        }
      }
      numerators.computeIfAbsent(d, key -> F.PlusAlloc(4)).append(c);
    }
    for (Map.Entry<IExpr, IASTAppendable> entry : numerators.entrySet()) {
      IExpr d = entry.getKey();
      IExpr division =
          engine.evaluate(F.PolynomialQuotientRemainder(F.Expand(entry.getValue()), d, x));
      if (!division.isList2()) {
        return F.NIL;
      }
      if (!division.first().isZero()) {
        result.append(division.first());
      }
      if (!division.second().isZero()) {
        result.append(engine.evaluate(F.Divide(division.second(), d)));
      }
    }
    return result;
  }

  /**
   * The algebraic part <code>f+g*y</code> of the integral. Both summands are singular where only
   * the conjugate <code>a-b*y</code> of a factor <code>a+b*y</code> of the integrand's denominator
   * vanishes, their sum isn't: it is written as <code>(u+v*y)/(a+b*y)^(m-1)</code> with polynomials
   * <code>u</code> and <code>v</code>, for the exponent <code>m</code> of the factor.
   *
   * @param denominator the denominator of the integrand with <code>t</code> for the root
   */
  private static IExpr overDenominator(IExpr f, IExpr g, IExpr denominator, ISymbol t, IExpr x,
      IExpr q, IExpr y, EvalEngine engine) {
    IASTAppendable powers = F.TimesAlloc(4);
    for (IExpr factor : denominator.isTimes() ? (IAST) denominator : F.Times(denominator)) {
      if (factor.isPower() && !(factor.isFree(x, true) && factor.isFree(t, true))) {
        int m = factor.exponent().toIntDefault();
        if (m > 1) {
          powers.append(F.Power(factor.base(), F.ZZ(m - 1)));
        }
      }
    }
    if (!powers.isFree(t, true)) {
      IExpr[] ab = reduce(powers, t, q, engine);
      if (ab != null) {
        IExpr u = engine.evaluate(
            F.Expand(F.Cancel(F.Together(F.Plus(F.Times(f, ab[0]), F.Times(g, ab[1], q))))));
        IExpr v = engine
            .evaluate(F.Expand(F.Cancel(F.Together(F.Plus(F.Times(f, ab[1]), F.Times(g, ab[0]))))));
        if (u.isPolynomial(x) && v.isPolynomial(x)) {
          return engine.evaluate(
              F.Divide(F.Together(F.Plus(u, F.Times(v, y))), F.subst(powers, t, y)));
        }
      }
    }
    return engine.evaluate(F.Plus(f, F.Times(g, y)));
  }

  /**
   * Integrate the poles where <code>a+b*y</code> vanishes for one of the two values of the root
   * only. At a root <code>r</code> of <code>a^2-b^2*q</code> that is the value
   * <code>s = -a(r)/b(r)</code>, and the partial fractions <code>c/(x-r)</code> and
   * <code>c*s/((x-r)*y)</code> belong together. Up to a polynomial over the root:
   *
   * <pre>
   * Integrate(c/(x-r)*(1+s/y), x) == c*Log(s^2+q'(r)*(x-r)/2-s*y)
   * </pre>
   *
   * The argument is the tangent of the conic <code>y^2 = q</code> at the point <code>(r,s)</code>
   * and vanishes there only. Integrated on their own both fractions are singular at <code>r</code>
   * also if the integrand isn't, like <code>x/(1+Sqrt(x+x^2))</code> at
   * <code>x+x^2 == 1</code>, where only <code>1-Sqrt(x+x^2)</code> is zero.
   *
   * @param rationalTerms the partial fractions free of the root; the integrated ones are removed
   * @param rootTerms the numerators over the root; the integrated ones are removed
   * @param ab the denominator <code>a+b*y</code> of the integrand
   * @param sum the logarithms are appended here
   */
  private static void combineSingleSheetPoles(IASTAppendable rationalTerms,
      IASTAppendable rootTerms, IExpr[] ab, IExpr x, IExpr q, IExpr y, IASTAppendable sum,
      EvalEngine engine) {
    if (ab[1].isZero()) {
      return;
    }
    for (int i = rationalTerms.argSize(); i >= 1; i--) {
      engine.checkTimeLimit();
      IExpr together = engine.evaluate(F.Together(rationalTerms.get(i)));
      IExpr d = poleFactor(together, x, engine);
      if (d.isFree(x, true) || isBiquadratic(d, x, engine) || !isIrreducible(d, x, engine)) {
        continue;
      }
      IExpr c = engine.evaluate(F.Cancel(F.Times(together, d)));
      for (int k = 1; k <= rootTerms.argSize(); k++) {
        // the numerator over the same denominator d
        IExpr g = engine.evaluate(F.Cancel(F.Times(rootTerms.get(k), d)));
        if (!g.isPolynomial(x) || engine.evaluate(F.PolynomialRemainder(g, d, x)).isZero()) {
          // a pole of higher order or of another factor, or no pole at the roots of d
          continue;
        }
        IExpr s = valueOfRoot(ab, d, x, engine);
        if (s.isPresent()
            && engine.evaluate(F.PolynomialRemainder(F.Subtract(g, F.Times(c, s)), d, x)).isZero()) {
          IExpr logarithm = singleSheetLogarithm(c, d, s, x, q, y, engine);
          if (logarithm.isPresent()) {
            sum.append(logarithm);
            rationalTerms.remove(i);
            rootTerms.remove(k);
          }
        }
        break;
      }
    }
  }

  /**
   * Whether <code>d</code> is <code>a*x^4+b*x^2+c</code>: its roots are square roots, and the rules
   * write the integral in real logarithms and arctangents instead of a <code>RootSum</code>.
   */
  private static boolean isBiquadratic(IExpr d, IExpr x, EvalEngine engine) {
    IExpr coefficients = engine.evaluate(F.CoefficientList(d, x));
    return coefficients.isList() && coefficients.argSize() == 5
        && ((IAST) coefficients).get(2).isZero() && ((IAST) coefficients).get(4).isZero();
  }

  /**
   * The denominator of a partial fraction as an expanded polynomial without its rational content:
   * <code>7+2*x+x^3</code> for <code>(14-x+x^2)/(7*(7+2*x+x^3))</code>.
   */
  private static IExpr poleFactor(IExpr term, IExpr x, EvalEngine engine) {
    return withoutContent(
        engine.evaluate(F.Expand(F.Denominator(engine.evaluate(F.Together(term))))), engine);
  }

  private static boolean isSquareFree(IExpr d, IExpr x, EvalEngine engine) {
    return engine.evaluate(F.PolynomialGCD(d, F.D(d, x))).isFree(x, true);
  }

  /**
   * Whether <code>d</code> is a power of a polynomial of degree 3 or more. There is no method for
   * its integral over the root.
   */
  private static boolean isRepeatedHighDegree(IExpr d, IExpr x, EvalEngine engine) {
    if (d.isFree(x, true)) {
      return false;
    }
    IExpr gcd = engine.evaluate(F.PolynomialGCD(d, F.D(d, x)));
    return !gcd.isFree(x, true)
        && engine.evaluate(F.Subtract(F.Exponent(d, x), F.Exponent(gcd, x))).toIntDefault() > 2;
  }

  private static boolean isIrreducible(IExpr d, IExpr x, EvalEngine engine) {
    return d.isPolynomial(x) && engine.evaluate(F.unaryAST1(S.IrreduciblePolynomialQ, d)).isTrue();
  }

  /**
   * The polynomial <code>s = -a/b</code> modulo <code>d</code>, the value of the root at which
   * <code>a+b*y</code> vanishes.
   *
   * @return {@link F#NIL} if <code>b</code> vanishes at the roots of <code>d</code>
   */
  private static @AllowNIL IExpr valueOfRoot(IExpr[] ab, IExpr d, IExpr x, EvalEngine engine) {
    IExpr inverse = inverseModulo(ab[1], d, x, engine);
    return inverse.isNIL() ? F.NIL
        : engine
            .evaluate(F.PolynomialRemainder(F.Expand(F.Times(F.CN1, ab[0], inverse)), d, x));
  }

  /** The polynomial <code>1/p</code> modulo <code>d</code>, or {@link F#NIL} without one. */
  private static @AllowNIL IExpr inverseModulo(IExpr p, IExpr d, IExpr x, EvalEngine engine) {
    IExpr b = engine.evaluate(F.PolynomialRemainder(p, d, x));
    if (b.isZero()) {
      return F.NIL;
    }
    if (b.isFree(x, true)) {
      return engine.evaluate(F.Power(b, F.CN1));
    }
    IExpr gcd = engine.evaluate(F.ternaryAST3(S.PolynomialExtendedGCD, b, d, x));
    if (!gcd.isList2() || !gcd.first().isFree(x, true) || !gcd.second().isList2()) {
      return F.NIL;
    }
    return engine.evaluate(F.Divide(gcd.second().first(), gcd.first()));
  }

  /**
   * The sum of <code>c(r)/d'(r)*Log(s(r)^2+q'(r)*(x-r)/2-s(r)*y)</code> over the roots
   * <code>r</code> of <code>d</code>: written out for real roots of degree 1 and 2.
   *
   * @return {@link F#NIL} for a quadratic without real roots
   */
  private static @AllowNIL IExpr singleSheetLogarithm(IExpr c, IExpr d, IExpr s, IExpr x, IExpr q,
      IExpr y, EvalEngine engine) {
    final int degree = engine.evaluate(F.Exponent(d, x)).toIntDefault();
    final ISymbol r = F.Dummy("qr$r");
    final IExpr slope = engine.evaluate(F.Times(F.C1D2, F.subst(engine.evaluate(F.D(q, x)), x, r)));
    final IExpr sr = F.subst(s, x, r);
    final IExpr residue =
        F.Divide(F.subst(c, x, r), F.subst(engine.evaluate(F.D(d, x)), x, r));
    // s^2 == q(r)
    final IExpr tangent = F.Plus(F.subst(q, x, r), F.Times(slope, F.Subtract(x, r)),
        F.Times(F.CN1, sr, y));
    if (degree > 2) {
      IExpr body = engine.evaluate(F.Times(residue, F.Log(tangent)));
      return F.RootSum(F.Function(F.subst(d, x, F.Slot1)),
          F.Function(engine.evaluate(F.subst(body, r, F.Slot1))));
    }
    IExpr roots = engine.evaluate(F.Solve(F.Equal(d, F.C0), x));
    if (!roots.isListOfLists() || roots.argSize() != degree) {
      return F.NIL;
    }
    final boolean concave = engine.evaluate(F.Discriminant(q, x)).isPositive();
    IASTAppendable sum = F.PlusAlloc(degree);
    for (IExpr rule : (IAST) roots) {
      IExpr root = rule.first().second();
      if (!root.isRealResult()) {
        return F.NIL;
      }
      // the tangent keeps its sign on each interval where y is real
      boolean negative = !concave && engine.evaluate(F.subst(sr, r, root)).isPositiveResult();
      IExpr argument = engine.evaluate(F.Expand(
          F.Times(negative ? F.CN1 : F.C1, F.subst(F.subst(tangent, y, F.Slot1), r, root))));
      argument = engine.evaluate(F.Collect(withoutContent(argument, engine), F.List(x, F.Slot1)));
      sum.append(F.Times(engine.evaluate(F.Simplify(F.subst(residue, r, root))),
          F.Log(F.subst(argument, F.Slot1, y))));
    }
    return engine.evaluate(sum);
  }

  /** Divide a sum with rational coefficients by the greatest common divisor of them. */
  private static IExpr withoutContent(IExpr sum, EvalEngine engine) {
    if (!sum.isPlus()) {
      return sum;
    }
    IRational content = F.C0;
    for (IExpr term : (IAST) sum) {
      IExpr factor = term.isTimes() ? term.first() : term;
      content = content.gcd(factor.isRational() ? (IRational) factor : F.C1);
    }
    return content.isZero() || content.isOne() ? sum
        : engine.evaluate(F.Expand(F.Divide(sum, content)));
  }

  /** Integrate <code>g/y</code> for the sum <code>g</code> of the partial fractions. */
  private static @AllowNIL IExpr integrateOverRoot(IAST terms, IExpr x, IExpr q, IExpr y,
      EvalEngine engine) {
    IASTAppendable polynomial = F.PlusAlloc(terms.argSize());
    IASTAppendable sum = F.PlusAlloc(terms.argSize());
    for (IExpr term : terms) {
      engine.checkTimeLimit();
      final IExpr d = poleFactor(term, x, engine);
      if (d.isFree(x, true)) {
        polynomial.append(term);
        continue;
      }
      final boolean highDegree = engine.evaluate(F.Exponent(d, x)).toIntDefault() > 2
          && isSquareFree(d, x, engine);
      IExpr part = highDegree && !isBiquadratic(d, x, engine) //
          ? F.NIL
          : closedForm(F.Times(term, F.Power(y, F.CN1)), x, engine);
      if (part.isNIL()) {
        if (!highDegree) {
          return F.NIL;
        }
        // c/d with a rational content of c in front of the sum over the roots
        IExpr c = engine.evaluate(F.Expand(F.Cancel(F.Times(term, d))));
        IExpr primitive = withoutContent(c, engine);
        part = F.Times(engine.evaluate(F.Cancel(F.Divide(c, primitive))),
            logarithmsAtRoots(primitive, d, x, q, y, engine));
      }
      sum.append(part);
    }
    if (polynomial.argSize() > 0) {
      IExpr part = closedForm(F.Times(engine.evaluate(F.Together(polynomial)),
          F.Power(y, F.CN1)), x, engine);
      if (part.isNIL()) {
        return F.NIL;
      }
      sum.append(part);
    }
    return engine.evaluate(sum);
  }

  /**
   * The integral of <code>c/(d*y)</code> for an irreducible polynomial <code>d</code> of degree 3 or
   * more. For a quadratic <code>q</code> whose leading coefficient is the square of <code>a</code>,
   * <code>v = a*x+y</code> is a real function and the quotient in the logarithm is the one of
   * <code>v-a*r-s</code> and <code>v-a*r+s</code>: for a root which isn't real the imaginary parts
   * of both keep their signs, so that their logarithms have no jumps on the real line.
   */
  private static IExpr logarithmsAtRoots(IExpr c, IExpr d, IExpr x, IExpr q, IExpr y,
      EvalEngine engine) {
    final IExpr r = F.Slot1;
    final IExpr qr = engine.evaluate(F.subst(q, x, r));
    final IExpr s = F.Sqrt(qr);
    final IExpr leading = engine.evaluate(F.Coefficient(q, x, F.C2));
    IExpr logarithm;
    if (leading.isPositive()) {
      IExpr a = F.Sqrt(leading);
      IExpr v = F.Plus(F.Times(a, x), y, F.Times(F.CN1, a, r));
      logarithm = F.Subtract(F.Log(F.Subtract(v, s)), F.Log(F.Plus(v, s)));
    } else {
      IExpr tangent = F.Plus(F.Times(F.C2, qr),
          F.Times(F.subst(engine.evaluate(F.D(q, x)), x, r), F.Subtract(x, r)));
      logarithm = F.Subtract(F.Log(F.Subtract(x, r)),
          F.Log(F.Plus(tangent, F.Times(F.C2, s, y))));
    }
    IExpr derivative = engine.evaluate(F.D(d, x));
    IExpr body = F.Times(F.subst(c, x, r), F.Power(F.Times(F.subst(derivative, x, r), s), F.CN1),
        logarithm);
    return F.RootSum(F.Function(F.subst(d, x, r)), F.Function(engine.evaluate(body)));
  }

  /** The integral, or {@link F#NIL} if a part of it stays unevaluated. */
  private static @AllowNIL IExpr closedForm(IExpr integrand, IExpr x, EvalEngine engine) {
    IExpr result = engine.evaluate(F.Integrate(integrand, x));
    return result.isFreeAST(S.Integrate) && result.isSpecialsFree() ? result : F.NIL;
  }

  /**
   * Write the polynomial in <code>t</code> as <code>a+b*t</code> with <code>t^2 == q</code>.
   *
   * @return <code>null</code> if <code>polynomial</code> isn't one in <code>t</code>
   */
  private static IExpr[] reduce(IExpr polynomial, ISymbol t, IExpr q, EvalEngine engine) {
    IExpr coefficients = engine.evaluate(F.CoefficientList(polynomial, t));
    if (!coefficients.isList()) {
      return null;
    }
    IASTAppendable even = F.PlusAlloc(coefficients.argSize());
    IASTAppendable odd = F.PlusAlloc(coefficients.argSize());
    for (int i = 1; i < coefficients.size(); i++) {
      int k = i - 1;
      (k % 2 == 0 ? even : odd)
          .append(F.Times(((IAST) coefficients).get(i), F.Power(q, F.ZZ(k / 2))));
    }
    return new IExpr[] {engine.evaluate(F.Expand(even)), engine.evaluate(F.Expand(odd))};
  }

  /**
   * The one quadratic whose square roots are the only roots in <code>expr</code>, or
   * {@link F#NIL}.
   */
  private static @AllowNIL IExpr quadraticRadicand(IExpr expr, IExpr x) {
    final IExpr[] radicand = new IExpr[1];
    boolean single = collectQuadratic(expr, x, radicand);
    return single && radicand[0] != null ? radicand[0] : F.NIL;
  }

  private static boolean collectQuadratic(IExpr expr, IExpr x, IExpr[] radicand) {
    if (!expr.isAST() || expr.isFree(x, true)) {
      return true;
    }
    if (expr.isPower() && expr.exponent().isFraction()) {
      IExpr base = expr.base();
      if (!((IFraction) expr.exponent()).denominator().equals(F.C2)
          || (radicand[0] != null && !radicand[0].equals(base))) {
        return false;
      }
      if (radicand[0] == null) {
        IExpr coefficients =
            base.isPolynomial(x) ? EvalEngine.get().evaluate(F.CoefficientList(base, x)) : F.NIL;
        if (!coefficients.isList3() || !((IAST) coefficients).forAll(c -> c.isRational())) {
          return false;
        }
        radicand[0] = base;
      }
      return true;
    }
    return ((IAST) expr).forAll(e -> collectQuadratic(e, x, radicand));
  }
}
