package org.matheclipse.core.integrate;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import org.hipparchus.util.CombinatoricsUtils;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.polynomials.SparsePolynomials;

/**
 * Closed forms of definite integrals over <code>{0, c}</code>, <code>{c, Infinity}</code>,
 * <code>{0, Infinity}</code>, a period or a symmetric interval, for integrands whose antiderivative
 * isn't elementary or is much larger than the integral:
 *
 * <ul>
 * <li>powers of <code>x</code>, <code>Log(x)</code> and one binomial <code>a+b*x^n</code>, as values
 * and derivatives of the beta function,
 * <li>square roots of two binomials, as complete elliptic integrals,
 * <li>powers and logarithms of <code>Sin(x)</code> and <code>Cos(x)</code> over
 * <code>{0, Pi/2}</code>,
 * <li>products of sines and cosines over a power of <code>x</code>,
 * <li>rational functions of <code>Sin(x)</code> and <code>Cos(x)</code> over a period,
 * <li>Laplace integrals of special functions and Frullani integrals,
 * <li>integrands with <code>f(x)+f(a+b-x)</code> constant or
 * <code>f(x)+f(1/x)/x^2 == c/(1+x^2)</code>.
 * </ul>
 *
 * Signs of parameters must follow from the numbers or the assumptions; otherwise a formula isn't
 * used.
 */
public final class DefiniteIntegralFormulas {

  /** Time limit of an inner integral, in milliseconds. */
  private static final long INTEGRAL_MILLIS = 8000L;

  /** The largest power of a logarithm. */
  private static final int MAX_LOG_POWER = 12;

  /** The largest number of exponentials of a product of sines and cosines. */
  private static final int MAX_FREQUENCIES = 5000;

  private final IExpr f;
  private final IExpr x;
  private final IExpr lower;
  private final IExpr upper;
  private final EvalEngine engine;

  private DefiniteIntegralFormulas(IExpr f, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    this.f = f;
    this.x = x;
    this.lower = lower;
    this.upper = upper;
    this.engine = engine;
  }

  /**
   * The formulas for forms which are recognized at once, and for which other methods need long.
   *
   * @return {@link F#NIL} if the integrand has another form
   */
  public static @AllowNIL IExpr integrate(IExpr f, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (!x.isSymbol() || f.isFree(x) || !lower.isFree(x) || !upper.isFree(x)) {
      return F.NIL;
    }
    DefiniteIntegralFormulas formulas = new DefiniteIntegralFormulas(f, x, lower, upper, engine);
    IExpr value = formulas.singlePower();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.exponentialOfSymbolicPower();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.gaussian();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.powersOfBinomials();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.symbolicExponents();
    if (value.isPresent()
        && !(value.isConditionalExpression() && engine.getAssumptions() != null)) {
      // the residue theorem decides more conditions by the assumptions
      return value;
    }
    value = formulas.trigonometricProductOverPower();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.betweenZeros();
    if (value.isPresent()) {
      return value;
    }
    return formulas.logarithmOrArcTanOverQuadratic();
  }

  /**
   * Test if the integral doesn't converge, for two forms the other tests don't see: a rational
   * function with a pole on the straight path between two complex limits, and
   * <code>x^p*g(x)</code> over <code>{0, b}</code> with <code>p &lt;= -1</code> by the assumptions and
   * a finite <code>g(0) != 0</code>.
   */
  public static boolean isDivergent(IExpr f, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (!x.isSymbol() || f.isFree(x) || !lower.isFree(x) || !upper.isFree(x)) {
      return false;
    }
    DefiniteIntegralFormulas formulas = new DefiniteIntegralFormulas(f, x, lower, upper, engine);
    return formulas.hasPoleOnComplexPath() || formulas.hasSymbolicPoleAtZero()
        // x^p for every p
        || lower.isZero() && upper.isInfinity() && formulas.symbolicPower(null).isPresent();
  }

  /**
   * The formulas which are tried after the residue theorem.
   *
   * @return {@link F#NIL} if the integrand has another form
   */
  public static @AllowNIL IExpr integrateOther(IExpr f, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (!x.isSymbol() || f.isFree(x) || !lower.isFree(x) || !upper.isFree(x)) {
      return F.NIL;
    }
    DefiniteIntegralFormulas formulas = new DefiniteIntegralFormulas(f, x, lower, upper, engine);
    IExpr value = formulas.symbolicExponents();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.exponentialOverLinear();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.trigonometricLogarithms();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.scaledTrigonometricLogarithms();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.betaLogarithms();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.powerOverExponential();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.polynomialOverExponential();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.integerPartOfReciprocal();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.tangentOfDifference();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.exponentialLogarithm();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.laplaceIntegral();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.frullani();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.hyperbolicTangent();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.constantReflectedSum();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.constantInvertedSum();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.stepFunctionSum();
    if (value.isPresent()) {
      return value;
    }
    value = formulas.symbolicPowerOfQuadratic();
    if (value.isPresent()) {
      return value;
    }
    return formulas.rationalOverPeriod();
  }

  /**
   * The integral of an even function over a symmetric interval as twice the integral over its half,
   * after the other methods failed for the whole interval.
   *
   * @return {@link F#NIL} if the integrand isn't even or the half isn't found
   */
  public static @AllowNIL IExpr integrateEven(IExpr f, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (!x.isSymbol() || f.isFree(x) || !lower.isFree(x) || !upper.isFree(x)) {
      return F.NIL;
    }
    return new DefiniteIntegralFormulas(f, x, lower, upper, engine).evenIntegrand();
  }

  // ------------------------------------------------------------------------------- helpers

  private boolean isPositive(IExpr e) {
    return e.isPositiveResult() || !e.isNumber() && !e.isNegativeResult()
        && engine.evalTrue(F.Greater(e, F.C0));
  }

  private IExpr eval(IExpr e) {
    return engine.evaluate(e);
  }

  private static IAST factors(IExpr e) {
    return e.isTimes() ? (IAST) e : F.Times(e);
  }

  /** <code>base^exponent</code>. */
  private static final class RationalPower {
    final IExpr base;
    final IRational exponent;

    RationalPower(IExpr base, IRational exponent) {
      this.base = base;
      this.exponent = exponent;
    }
  }

  /**
   * The factors of the integrand which depend on <code>x</code>, as rational powers.
   *
   * @param constant the other factors are appended to this product
   */
  private List<RationalPower> rationalPowers(IASTAppendable constant) {
    final List<RationalPower> powers = new ArrayList<RationalPower>();
    for (IExpr factor : factors(f)) {
      if (factor.isFree(x)) {
        constant.append(factor);
      } else if (factor.isPower() && factor.exponent().isRational()) {
        powers.add(new RationalPower(factor.base(), (IRational) factor.exponent()));
      } else {
        powers.add(new RationalPower(factor, F.C1));
      }
    }
    return powers;
  }

  /** The integral of <code>g</code>, or {@link F#NIL} if it isn't found in a short time. */
  private @AllowNIL IExpr innerIntegral(IExpr g, IExpr variable, IExpr a, IExpr b) {
    IExpr value = TimeLimits.evaluateOrNil(F.Quiet(F.Integrate(g, F.List(variable, a, b))),
        MachineProfile.millis(INTEGRAL_MILLIS));
    return value.isPresent() && value.isFree(S.Integrate, true) && value.isSpecialsFree()
        && !value.isAST(S.ConditionalExpression) ? value : F.NIL;
  }

  // ------------------------------------------------------------ symbolic powers and Gaussians

  /**
   * <code>Integrate(c*x^p, {x,0,b}) == c*b^(p+1)/(p+1)</code> for <code>Re(p) &gt; -1</code> and
   * <code>Integrate(c*x^p, {x,a,Infinity}) == -c*a^(p+1)/(p+1)</code> for
   * <code>Re(p) &lt; -1</code>, with a symbolic <code>p</code> and positive limits.
   */
  private @AllowNIL IExpr singlePower() {
    final IASTAppendable c = F.TimesAlloc(3);
    final IExpr p = symbolicPower(c);
    if (p.isNIL()) {
      return F.NIL;
    }
    final IExpr q = eval(F.Plus(p, F.C1));
    if (lower.isZero() && !upper.isInfinity() && isPositive(upper)) {
      return withPositiveRealParts(F.Times(c, F.Power(upper, q), F.Power(q, F.CN1)), q);
    }
    if (upper.isInfinity() && isPositive(lower)) {
      return withPositiveRealParts(F.Times(F.CN1, c, F.Power(lower, q), F.Power(q, F.CN1)),
          eval(F.Expand(F.Negate(q))));
    }
    return F.NIL;
  }

  /**
   * The symbolic exponent <code>p</code> of an integrand <code>c*x^p</code>.
   *
   * @param c the factors without the variable are appended, may be <code>null</code>
   * @return {@link F#NIL} if the integrand has another form or <code>p</code> is a number
   */
  private @AllowNIL IExpr symbolicPower(IASTAppendable c) {
    IExpr p = F.NIL;
    for (IExpr factor : factors(f)) {
      if (factor.isFree(x)) {
        if (c != null) {
          c.append(factor);
        }
      } else if (factor.isPower() && factor.base().equals(x) && factor.exponent().isFree(x)
          && !factor.exponent().isNumericFunction(true)) {
        p = p.isNIL() ? factor.exponent() : F.Plus(p, factor.exponent());
      } else if (factor.equals(x)) {
        p = p.isNIL() ? F.C1 : F.Plus(p, F.C1);
      } else {
        return F.NIL;
      }
    }
    if (p.isNIL()) {
      return F.NIL;
    }
    p = eval(p);
    return p.isNumericFunction(true) ? F.NIL : p;
  }

  /**
   * <code>Integrate(c*x^p*E^(-a*x^n), {x,0,Infinity}) ==
   * c*Gamma((p+1)/n)/(n*a^((p+1)/n))</code> for a symbolic <code>n &gt; 0</code>,
   * <code>Re(a) &gt; 0</code> and <code>Re(p) &gt; -1</code>, by <code>u == x^n</code>.
   */
  private @AllowNIL IExpr exponentialOfSymbolicPower() {
    if (!lower.isZero() || !upper.isInfinity()) {
      return F.NIL;
    }
    final IASTAppendable c = F.TimesAlloc(3);
    final IASTAppendable p = F.PlusAlloc(2);
    p.append(F.C1);
    IExpr a = F.NIL;
    IExpr n = F.NIL;
    for (IExpr factor : factors(f)) {
      final IExpr power = factor.powerExponentOf(x);
      if (factor.isFree(x)) {
        c.append(factor);
      } else if (power.isPresent()) {
        p.append(power);
      } else if (a.isNIL() && factor.isExp()) {
        final IASTAppendable rate = F.TimesAlloc(2);
        rate.append(F.CN1);
        for (IExpr part : factors(factor.exponent())) {
          if (part.isFree(x)) {
            rate.append(part);
          } else if (n.isNIL() && part.isPower() && part.base().equals(x)
              && part.exponent().isFree(x) && !part.exponent().isNumericFunction(true)) {
            n = part.exponent();
          } else {
            return F.NIL;
          }
        }
        a = eval(rate);
      } else {
        return F.NIL;
      }
    }
    if (n.isNIL()) {
      return F.NIL;
    }
    final IExpr s = eval(p);
    final IExpr q = eval(F.Divide(s, n));
    final IExpr value = withPositiveRealParts(
        F.Times(c, F.Gamma(q), F.Power(n, F.CN1), F.Power(a, F.Negate(q))), a, s);
    if (value.isNIL() || isPositive(n)) {
      return value;
    }
    return withCondition(value, F.Greater(n, F.C0));
  }

  /**
   * The integrand with <code>(-1)^r*c^r*x^r</code> for a power <code>(-c*x)^r</code> with
   * <code>c &gt; 0</code> and a symbolic <code>r</code>, where <code>x</code> is not negative.
   *
   * @return {@link F#NIL} if the integrand has no such power or the lower limit may be negative
   */
  public static @AllowNIL IExpr onPositiveInterval(IExpr f, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (!x.isSymbol() || !(lower.isZero() || lower.isPositiveResult())
        || !(upper.isInfinity() || upper.isPositiveResult())) {
      return F.NIL;
    }
    final DefiniteIntegralFormulas formulas =
        new DefiniteIntegralFormulas(f, x, lower, upper, engine);
    final IExpr result = f.replaceAll(e -> {
      if (!e.isPower() || !e.base().isTimes() || !e.exponent().isFree(x)
          || e.exponent().isNumericFunction(true)) {
        return F.NIL;
      }
      final IExpr c = formulas.eval(F.Divide(F.Negate(e.base()), x));
      return c.isFree(x) && formulas.isPositive(c)
          ? F.Times(F.Power(F.CN1, e.exponent()), F.Power(c, e.exponent()),
              F.Power(x, e.exponent()))
          : F.NIL;
    });
    return result.isPresent() ? formulas.eval(result) : F.NIL;
  }

  /** The largest degree of the polynomial factor of a Gaussian function. */
  private static final int MAX_GAUSSIAN_DEGREE = 12;

  /**
   * <code>Integrate(p(x)*E^(-a*x^2+b*x+c), {x,-Infinity,Infinity})</code> for a polynomial
   * <code>p</code> and a symbolic <code>a</code> with <code>Re(a) &gt; 0</code>. With
   * <code>x == y+m</code> and <code>m == b/(2*a)</code> it is
   * <code>Sqrt(Pi/a)*E^(c+b^2/(4*a))</code> times the sum of
   * <code>Coefficient(p(y+m), y, 2*j)*(2*j-1)!!/(2*a)^j</code>.
   */
  private @AllowNIL IExpr gaussian() {
    if (!lower.isNegativeInfinity() || !upper.isInfinity()) {
      return F.NIL;
    }
    final IASTAppendable constant = F.TimesAlloc(3);
    final IASTAppendable polynomial = F.TimesAlloc(3);
    final IASTAppendable exponent = F.PlusAlloc(2);
    for (IExpr factor : factors(f)) {
      if (factor.isFree(x)) {
        constant.append(factor);
      } else if (factor.isExp()) {
        exponent.append(factor.exponent());
      } else {
        polynomial.append(factor);
      }
    }
    final IAST variable = F.list(x);
    final IExpr quadratic = eval(F.Expand(exponent));
    if (!quadratic.isPolynomial(variable) || !eval(F.Exponent(quadratic, x)).equals(F.C2)) {
      return F.NIL;
    }
    final IExpr a = eval(F.Negate(F.Together(F.Coefficient(quadratic, x, F.C2))));
    final IExpr b = eval(F.Together(F.Coefficient(quadratic, x, F.C1)));
    if (a.isNumericFunction(true) || b.isZero() && polynomial.isEmpty()) {
      return F.NIL;
    }
    final IExpr p = eval(polynomial.oneIdentity1());
    if (!p.isPolynomial(variable)) {
      return F.NIL;
    }
    final int degree = eval(F.Exponent(p, x)).toIntDefault();
    if (degree < 0 || degree > MAX_GAUSSIAN_DEGREE || degree > 0 && b.isZero()) {
      return F.NIL;
    }
    final IExpr mean = eval(F.Together(F.Divide(b, F.Times(F.C2, a))));
    final IExpr shifted = eval(F.Expand(F.subst(p, x, F.Plus(x, mean))));
    final IASTAppendable moments = F.PlusAlloc(degree / 2 + 1);
    for (int j = 0; 2 * j <= degree; j++) {
      moments.append(F.Times(F.Coefficient(shifted, x, F.ZZ(2 * j)), F.Factorial2(F.ZZ(2 * j - 1)),
          F.Power(F.Times(F.C2, a), F.ZZ(-j))));
    }
    final IExpr c = eval(F.Coefficient(quadratic, x, F.C0));
    final IExpr atMean = eval(F.Together(F.Plus(c, F.Divide(F.Sqr(b), F.Times(F.C4, a)))));
    return withPositiveRealParts(F.Times(constant, F.Together(moments), F.Exp(atMean),
        F.Sqrt(S.Pi), F.Power(a, F.CN1D2)), a);
  }

  // ------------------------------------------------------------------- powers of binomials

  /** <code>a+b*x^n</code> to the power <code>q</code> with <code>n &gt; 0</code>. */
  private static final class Binomial {
    final IExpr a;
    final IExpr b;
    final IRational n;
    final IRational q;

    Binomial(IExpr a, IExpr b, IRational n, IRational q) {
      this.a = a;
      this.b = b;
      this.n = n;
      this.q = q;
    }
  }

  /** <code>c*x^p*Log(x)^k*Product(binomials)</code> for a positive <code>x</code>. */
  private final class PowerForm {
    IASTAppendable c = F.TimesAlloc(4);
    IRational p = F.C0;
    int k = 0;
    final List<Binomial> binomials = new ArrayList<Binomial>();

    /** Multiply by <code>e^q</code>. */
    boolean multiply(IExpr e, IRational q) {
      if (e.isFree(x)) {
        if (!q.isOne() && !q.isInteger() && !isPositive(e)) {
          return false;
        }
        c.append(F.Power(e, q));
        return true;
      }
      if (e.equals(x)) {
        p = p.add(q);
        return true;
      }
      if (e.isTimes()) {
        return ((IAST) e).forAll(factor -> multiply(factor, q));
      }
      if (e.isPower() && e.exponent().isRational()) {
        final IRational r = (IRational) e.exponent();
        if (!q.isInteger() && r.isInteger() && ((IInteger) r).isEven() && !e.base().equals(x)
            && !isNonNegativeInside(e.base())) {
          // Sqrt((x-1)^2) is Abs(x-1)
          return false;
        }
        return multiply(e.base(), r.multiply(q));
      }
      if (e.isLog()) {
        IExpr factor = e.first().equals(x) ? F.C1 : F.NIL;
        if (e.first().isPower() && e.first().base().equals(x)
            && e.first().exponent().isRational()) {
          factor = e.first().exponent();
        }
        final int m = q.toIntDefault();
        if (factor.isNIL() || m < 1 || k + m > MAX_LOG_POWER) {
          return false;
        }
        k += m;
        c.append(F.Power(factor, q));
        return true;
      }
      return e.isPlus() && multiplySum((IAST) e, q);
    }

    /** Multiply by the power <code>q</code> of a sum of two powers of <code>x</code>. */
    private boolean multiplySum(IAST sum, IRational q) {
      final TreeMap<IRational, IExpr> terms = new TreeMap<IRational, IExpr>();
      for (IExpr term : sum) {
        IASTAppendable coefficient = F.TimesAlloc(3);
        final IRational exponent = SparsePolynomials.monomialExponent(term, x, coefficient);
        if (exponent == null) {
          return false;
        }
        terms.merge(exponent, coefficient.oneIdentity1(), (u, v) -> eval(F.Plus(u, v)));
      }
      if (terms.size() != 2) {
        return false;
      }
      final IRational low = terms.firstKey();
      final IRational high = terms.lastKey();
      // x^low*(a+b*x^(high-low))
      p = p.add(low.multiply(q));
      binomials.add(new Binomial(eval(terms.get(low)), eval(terms.get(high)),
          high.subtract(low), q));
      return true;
    }
  }

  /** <code>true</code> if a binomial is known to be not negative between the limits. */
  private boolean isNonNegativeInside(IExpr e) {
    PowerForm form = new PowerForm();
    if (!form.multiply(e, F.C1) || form.binomials.size() != 1 || form.k != 0) {
      return e.isFree(x) && isPositive(e);
    }
    return isPositive(eval(form.c)) && isPositiveInside(form.binomials.get(0));
  }

  /** The value of the binomial at a limit <code>c &gt; 0</code>. */
  private IExpr valueAt(Binomial b, IExpr c) {
    return eval(F.Together(F.Plus(b.a, F.Times(b.b, F.Power(c, b.n)))));
  }

  /** <code>true</code> if the monotone binomial is positive between the limits. */
  private boolean isPositiveInside(Binomial b) {
    final boolean fromZero = lower.isZero();
    final IExpr first = fromZero ? b.a : valueAt(b, lower);
    if (upper.isInfinity()) {
      return (first.isZero() || isPositive(first)) && isPositive(b.b);
    }
    final IExpr last = valueAt(b, upper);
    return (first.isZero() || isPositive(first)) && (last.isZero() || isPositive(last))
        && !(first.isZero() && last.isZero());
  }

  private @AllowNIL IExpr powersOfBinomials() {
    final boolean wholeLine = lower.isNegativeInfinity() && upper.isInfinity();
    if (!wholeLine && !lower.isZero() && !isPositive(lower) || lower.isDirectedInfinity()
        && !wholeLine || !upper.isInfinity() && !isPositive(upper)) {
      return F.NIL;
    }
    if (wholeLine) {
      return evenRational();
    }
    final PowerForm form = new PowerForm();
    if (!form.multiply(f, F.C1) || form.binomials.isEmpty()) {
      return F.NIL;
    }
    final IExpr c = eval(form.c);
    if (form.binomials.size() > 1) {
      if (form.k != 0 || !lower.isZero() || upper.isInfinity()) {
        return F.NIL;
      }
      final IExpr elliptic = completeEllipticIntegral(form);
      return elliptic.isPresent() ? eval(F.Times(c, elliptic)) : F.NIL;
    }
    final Binomial b = form.binomials.get(0);
    if (!upper.isInfinity() && b.q.isInteger()) {
      // rational functions, or Log(x) times a rational function
      return F.NIL;
    }
    final IExpr value = betaIntegral(b, form.p, form.k);
    return value.isPresent() ? eval(F.Times(c, value)) : F.NIL;
  }

  /** An even rational integrand <code>c*x^p/(a+b*x^n)^m</code> over the real line. */
  private @AllowNIL IExpr evenRational() {
    final PowerForm form = new PowerForm();
    if (!form.multiply(f, F.C1) || form.binomials.size() != 1 || form.k != 0) {
      return F.NIL;
    }
    final Binomial b = form.binomials.get(0);
    if (!form.p.isInteger() || !((IInteger) form.p.normalize()).isEven() || !b.n.isInteger()
        || !((IInteger) b.n.normalize()).isEven() || !b.n.isGT(F.C4) || !b.q.isInteger()) {
      return F.NIL;
    }
    final IExpr half = new DefiniteIntegralFormulas(f, x, F.C0, F.CInfinity, engine)
        .betaIntegral(b, form.p, 0);
    return half.isPresent() ? eval(F.Times(F.C2, eval(form.c), half)) : F.NIL;
  }

  /**
   * <code>Integrate(x^p*Log(x)^k*(a+b*x^n)^q)</code> between two consecutive ones of the points
   * <code>0</code>, the positive zero <code>c</code> of the binomial, <code>Infinity</code>: with
   * <code>s = (p+1)/n</code>
   *
   * <pre>
   * {0, Infinity}: a^(s+q)*b^(-s)*Beta(s, -q-s)/n
   * {0, c}:        a^q*c^(n*s)*Beta(s, q+1)/n
   * {c, Infinity}: (-a)^q*c^(n*s)*Beta(-q-s, q+1)/n
   * </pre>
   *
   * and its derivatives with respect to <code>p</code>.
   */
  /**
   * <code>x^p*(a+b*x^n)^q</code> over <code>{0, Infinity}</code> or between two zeros, and
   * <code>x^p*Log(x)^k</code> over <code>{0, upper}</code>, where <code>p</code> or <code>q</code>
   * has parameters. The value has the condition for the convergence at the limits, unless the
   * assumptions decide it. Another finite lower limit is moved to <code>0</code>.
   */
  private @AllowNIL IExpr symbolicExponents() {
    if (!f.isTimes() && !f.isPower()) {
      return F.NIL;
    }
    if (!lower.isZero()) {
      if (!lower.isNumericFunction(true) || !f.exists(e -> !e.isNumber())
          || factors(f).forAll(e -> !e.isPower() || e.exponent().isNumber())) {
        return F.NIL;
      }
      final IAST moved = factors(f).map(e -> {
        final IExpr base = e.isPower() ? e.base() : e;
        final IExpr atLower = eval(F.Expand(F.subst(base, x, F.Plus(lower, x))));
        return e.isPower() ? F.Power(atLower, F.subst(e.exponent(), x, F.Plus(lower, x))) : atLower;
      }, 1);
      return new DefiniteIntegralFormulas(eval(moved), x, F.C0,
          upper.isInfinity() ? upper : eval(F.Subtract(upper, lower)), engine).symbolicExponents();
    }
    final IASTAppendable c = F.TimesAlloc(4);
    IExpr p = F.C0;
    IExpr q = F.NIL;
    Binomial b = null;
    int k = 0;
    for (IExpr factor : f.isTimes() ? (IAST) f : F.List(f)) {
      final IExpr base = factor.isPower() ? factor.base() : factor;
      final IExpr exponent = factor.isPower() ? factor.exponent() : F.C1;
      if (factor.isFree(x)) {
        c.append(factor);
      } else if (!exponent.isFree(x)) {
        return F.NIL;
      } else if (base.equals(x)) {
        p = eval(F.Plus(p, exponent));
      } else if (base.isLog() && base.first().equals(x) && k == 0 && exponent.isInteger()
          && exponent.isPositive() && exponent.toIntDefault() <= MAX_LOG_POWER) {
        k = exponent.toIntDefault();
      } else if (base.isTimes() && base.first().isRational()
          && ((IAST) base).rest().oneIdentity1().equals(x)) {
        // (r*x)^e == r^e*x^e for x > 0
        c.append(F.Power(base.first(), exponent));
        p = eval(F.Plus(p, exponent));
      } else if (base.isPlus() && b == null) {
        final PowerForm form = new PowerForm();
        if (!form.multiply(base, F.C1) || form.k != 0 || form.binomials.size() != 1
            || !form.p.isZero() || !eval(form.c).isOne()) {
          return F.NIL;
        }
        b = form.binomials.get(0);
        q = exponent;
      } else {
        return F.NIL;
      }
    }
    if (p.isNumber() && (b == null || q.isNumber())) {
      return F.NIL;
    }
    final IExpr p1 = eval(F.Plus(p, F.C1));
    if (b == null) {
      if (k == 0 || upper.isDirectedInfinity() || upper.isZero()) {
        return F.NIL;
      }
      // Integrate(x^t) == upper^(t+1)/(t+1), differentiated by t
      final ISymbol t = F.Dummy("t");
      final IExpr power = F.Divide(F.Power(upper, t), t);
      final IExpr value = eval(F.subst(eval(F.D(power, F.List(t, F.ZZ(k)))), t, p1));
      return withPositiveRealParts(F.Times(c, value), p1);
    }
    if (k > 0 || q.isInteger() && !q.isNegative()) {
      return F.NIL;
    }
    final IExpr s = eval(F.Expand(F.Divide(p1, b.n)));
    if (upper.isInfinity()) {
      if (!isPositive(b.a) || !isPositive(b.b)) {
        return F.NIL;
      }
      final IExpr m = eval(F.Negate(q));
      final IExpr difference = eval(F.Subtract(m, s));
      final IExpr beta = m.isOne() ? F.Times(S.Pi, cosecant(s))
          : s.isOne() ? F.Power(difference, F.CN1)
          : F.Times(F.Gamma(s), F.Gamma(difference), F.Power(F.Gamma(m), F.CN1));
      return withPositiveRealParts(F.Times(c, F.Power(b.n, F.CN1),
          F.Power(b.a, F.Negate(difference)), F.Power(b.b, F.Negate(s)), beta), s, difference);
    }
    if (!isPositive(upper) || !valueAt(b, upper).isZero()) {
      return F.NIL;
    }
    final IExpr a;
    if (isPositive(b.a)) {
      a = b.a;
    } else {
      // (-a-b*x^n)^q == (-1)^q*(a+b*x^n)^q for a+b*x^n > 0
      a = eval(F.Negate(b.a));
      if (!isPositive(a)) {
        return F.NIL;
      }
      c.append(F.Power(F.CN1, q));
    }
    final IExpr q1 = eval(F.Plus(q, F.C1));
    final IExpr beta = s.isOne() ? F.Power(q1, F.CN1)
        : F.Times(F.Gamma(s), F.Gamma(q1), F.Power(F.Gamma(F.Plus(s, q1)), F.CN1));
    return withPositiveRealParts(
        F.Times(c, F.Power(b.n, F.CN1), F.Power(a, q), F.Power(upper, p1), beta), p1, q1);
  }

  /**
   * <code>E^(-b*x)/(x+c)</code> over <code>{0, Infinity}</code> for a symbolic <code>b</code> whose
   * real part has no known sign: with <code>E1(z) = ExpIntegralE(1,z)</code> the value is
   * <code>E^(b*c)*(E1(b*c)+Log(b*c)-Log(b)-Log(c))</code> for <code>Re(b)&gt;0</code>, as
   * <code>E1(z)+Log(z)</code> has no branch cut. The logarithms cancel for <code>c&gt;0</code>.
   */
  private @AllowNIL IExpr exponentialOverLinear() {
    if (!lower.isZero() || !upper.isInfinity() || !f.isTimes()) {
      return F.NIL;
    }
    final IASTAppendable constant = F.TimesAlloc(4);
    IExpr[] exponent = null;
    IExpr[] linear = null;
    for (IExpr factor : (IAST) f) {
      if (factor.isFree(x)) {
        constant.append(factor);
      } else if (factor.isExp() && exponent == null) {
        exponent = eval(F.Expand(factor.exponent())).linear(x);
        if (exponent == null) {
          return F.NIL;
        }
      } else if (factor.isPower() && factor.exponent().isMinusOne() && linear == null) {
        linear = factor.base().linear(x);
        if (linear == null) {
          return F.NIL;
        }
      } else {
        return F.NIL;
      }
    }
    if (exponent == null || linear == null || linear[1].isZero()) {
      return F.NIL;
    }
    final IExpr b = eval(F.Negate(exponent[1]));
    final IExpr c = eval(F.Divide(linear[0], linear[1]));
    if (b.isNumericFunction(true) || c.isZero()
        || eval(F.Refine(F.Greater(F.Re(b), F.C0))).isTrue()
        || eval(F.Refine(F.Greater(b, F.C0))).isTrue()) {
      return F.NIL;
    }
    final IExpr bc = eval(F.Times(b, c));
    final IExpr logarithms = isPositive(c) ? F.C0
        : F.Subtract(F.Log(bc), F.Plus(F.Log(b), F.Log(c)));
    final IExpr pole = isPositive(c) || c.isNumericFunction(true) && !c.isRealResult() ? S.True
        : F.Or(F.NotElement(c, S.Reals), F.Greater(c, F.C0));
    return withCondition(
        F.Times(constant, F.Power(linear[1], F.CN1), F.Exp(F.Plus(exponent[0], bc)),
            F.Plus(F.ExpIntegralE(F.C1, bc), logarithms)),
        F.And(F.Greater(F.Re(b), F.C0), pole));
  }

  /** <code>Csc(Pi*s)</code>, which is <code>Sec(Pi*w)</code> for <code>s == 1/2+w</code>. */
  private static IExpr cosecant(IExpr s) {
    return s.isPlus() && s.first().equals(F.C1D2)
        ? F.Sec(F.Times(S.Pi, ((IAST) s).rest().oneIdentity0()))
        : F.Csc(F.Times(S.Pi, s));
  }

  /**
   * The value if the real parts of the numbers are positive, else a
   * <code>ConditionalExpression</code>.
   *
   * @return {@link F#NIL} if a real part isn't positive
   */
  private @AllowNIL IExpr withPositiveRealParts(IExpr value, IExpr... numbers) {
    final IASTAppendable conditions = F.ast(S.And, numbers.length);
    for (int i = 0; i < numbers.length; i++) {
      final IExpr number = numbers[i];
      if (!isPositive(number) && !isImpliedByOther(numbers, i)) {
        // Re(1/z)>0 is Re(z)>0
        final IExpr z = number.isPower() && number.exponent().isNegative()
            ? eval(F.Power(number, F.CN1))
            : number;
        conditions.append(F.Greater(F.Re(z), F.C0));
      }
    }
    return withCondition(value, conditions.isEmpty() ? S.True : conditions);
  }

  /**
   * Whether <code>Re(numbers[i])&gt;0</code> follows from the condition for another number: both are
   * <code>r*n+s</code> of the same <code>n</code> with <code>r&gt;0</code>, and the bound
   * <code>-s/r</code> of the other one is larger. Of two equal bounds the first one is kept.
   */
  private boolean isImpliedByOther(IExpr[] numbers, int i) {
    final IASTAppendable variables =
        new org.matheclipse.core.convert.VariablesSet(numbers[i]).getVarList().copyAppendable();
    if (variables.argSize() != 1) {
      return false;
    }
    final IRational bound = lowerBound(numbers[i], variables.arg1());
    if (bound == null) {
      return false;
    }
    for (int j = 0; j < numbers.length; j++) {
      final IRational other = j == i ? null : lowerBound(numbers[j], variables.arg1());
      if (other != null && (other.isGT(bound) || j < i && other.equals(bound))) {
        return true;
      }
    }
    return false;
  }

  /** The <code>-s/r</code> of <code>r*n+s</code> with <code>r&gt;0</code>, else <code>null</code>. */
  private IRational lowerBound(IExpr number, IExpr n) {
    final IExpr[] linear = eval(F.Expand(number)).linear(n);
    return linear != null && linear[0].isRational() && linear[1].isRational()
        && linear[1].isPositive()
            ? ((IRational) linear[0]).divideBy((IRational) linear[1]).negate()
            : null;
  }

  /** The value under a condition, which the assumptions may decide. */
  private @AllowNIL IExpr withCondition(IExpr value, IExpr condition) {
    final IExpr refined = engine.evaluate(F.Refine(condition));
    return refined.isTrue() ? eval(value)
        : refined.isFalse() ? F.NIL : eval(F.ConditionalExpression(value, refined));
  }

  private @AllowNIL IExpr betaIntegral(Binomial b, IRational p, int k) {
    final IRational s = p.add(F.C1).divideBy(b.n);
    final IRational q = b.q;
    if (k == 0 && !q.isNegative() && q.isInteger() || k == 0 && s.isInteger()
        && !(lower.isZero() && upper.isInfinity())) {
      // elementary, by x^n == u
      return F.NIL;
    }
    final ISymbol t = F.Dummy("t");
    IExpr function;
    IExpr condition = S.True;
    if (lower.isZero() && upper.isInfinity()) {
      if (!isPositive(b.a) && k == 0 && !b.n.isLT(F.C4) && !b.a.isNumericFunction(true)
          && !b.a.isNegativeResult()) {
        // there is a pole for a negative number only
        condition = F.Or(F.Greater(F.Re(b.a), F.C0), F.NotElement(b.a, S.Reals));
      }
      if (condition.isTrue() && !isPositive(b.a) || !isPositive(b.b) || !s.isPositive()
          || !s.add(q).isNegative()) {
        return F.NIL;
      }
      final IRational m = q.negate();
      if (k == 0 && m.isOne()
          && !(b.n.isGT(F.C4) || b.n.equals(F.C4) && !(b.a.isNumber() && b.b.isNumber()))) {
        // the antiderivative gives the usual form
        return F.NIL;
      }
      IExpr beta;
      if (m.isInteger()) {
        // Gamma(t)*Gamma(m-t) == Pi*Csc(Pi*t)*(1-t)*(2-t)*...*(m-1-t)
        final int count = m.toIntDefault();
        if (count < 1 || count > 100) {
          return F.NIL;
        }
        IASTAppendable product = F.TimesAlloc(count + 1);
        product.append(F.Times(S.Pi, F.Csc(F.Times(S.Pi, t)),
            F.Power(F.Factorial(F.ZZ(count - 1)), F.CN1)));
        for (int j = 1; j < count; j++) {
          product.append(F.Subtract(F.ZZ(j), t));
        }
        beta = product;
      } else {
        if (k == 0) {
          return F.NIL;
        }
        beta = F.Times(F.Gamma(t), F.Gamma(F.Subtract(m, t)), F.Power(F.Gamma(m), F.CN1));
      }
      function = F.Times(F.Power(b.a, F.Subtract(t, m)), F.Power(b.b, F.Negate(t)), beta);
    } else if (lower.isZero()) {
      if (!isPositive(b.a) || !valueAt(b, upper).isZero() || !s.isPositive()
          || !q.isGT(F.CN1)) {
        return F.NIL;
      }
      function = F.Times(F.Power(b.a, q), F.Power(upper, F.Times(b.n, t)), F.Gamma(t),
          F.Gamma(q.add(F.C1)), F.Power(F.Gamma(F.Plus(t, q, F.C1)), F.CN1));
    } else if (upper.isInfinity()) {
      if (!isPositive(b.b) || !valueAt(b, lower).isZero() || !s.add(q).isNegative()
          || !q.isGT(F.CN1)) {
        return F.NIL;
      }
      function = F.Times(F.Power(F.Negate(b.a), q), F.Power(lower, F.Times(b.n, t)),
          F.Gamma(F.Subtract(q.negate(), t)), F.Gamma(q.add(F.C1)),
          F.Power(F.Gamma(F.Subtract(F.C1, t)), F.CN1));
    } else {
      return F.NIL;
    }
    // d/dp == 1/n*d/ds
    final IExpr derivative = k == 0 ? function : F.D(function, F.List(t, F.ZZ(k)));
    final IExpr value = valueOfDerivative(derivative, t, s, F.Power(b.n, F.ZZ(-k - 1)));
    return condition.isTrue() || value.isNIL() ? value : withCondition(value, condition);
  }

  /** <code>Log(b^k) == k*Log(b)</code> for an integer <code>b^k</code> with one prime factor. */
  private static @AllowNIL IExpr logOfPower(IExpr e) {
    if (!e.isLog() || !e.first().isInteger() || !((IInteger) e.first()).isGT(F.C1)) {
      return F.NIL;
    }
    final IAST factors = ((IInteger) e.first()).factorInteger();
    return factors.argSize() == 1 && !factors.arg1().second().isOne()
        ? F.Times(factors.arg1().second(), F.Log(factors.arg1().first()))
        : F.NIL;
  }

  /** <code>factor*derivative</code> at <code>t == s</code>, {@link F#NIL} if it isn't finite. */
  private @AllowNIL IExpr valueOfDerivative(IExpr derivative, IExpr t, IExpr s, IExpr factor) {
    IExpr value = engine.evalQuiet(F.subst(eval(derivative), t, s));
    if (!value.isSpecialsFree()) {
      return F.NIL;
    }
    if (!value.isFree(S.PolyGamma, true)) {
      value = eval(F.FunctionExpand(value));
    }
    // Log(4) from a value of PolyGamma is 2*Log(2)
    value = eval(F.subst(F.Times(factor, value), DefiniteIntegralFormulas::logOfPower));
    if (value.isPlus() || value.isTimes()) {
      final IExpr expanded = eval(F.Expand(value));
      final IExpr simplified = eval(F.Together(expanded));
      value = simplified.leafCount() < expanded.leafCount() ? simplified : expanded;
    }
    return value.isSpecialsFree() ? value : F.NIL;
  }

  /**
   * <code>Integrate(x^p*(1-(x/c)^e)^q1*(1-m*(x/c)^e)^q2, {x,0,c})</code> with the exponents
   * <code>1/2</code> or <code>-1/2</code>, which is a complete elliptic integral for an integer
   * <code>j = (p+1)/e-1/2</code>: with <code>(x/c)^e == y^2</code>
   *
   * <pre>
   * Integrate(1/Sqrt((1-y^2)*(1-m*y^2)), {y,0,1}) == EllipticK(m)
   * Integrate(Sqrt(1-m*y^2)/Sqrt(1-y^2), {y,0,1}) == EllipticE(m)
   * Integrate(y^2/Sqrt((1-y^2)*(1-m*y^2)), {y,0,1}) == (EllipticK(m)-EllipticE(m))/m
   * Integrate(Sqrt(1-y^2)/Sqrt(1-m*y^2), {y,0,1}) == (EllipticE(m)-(1-m)*EllipticK(m))/m
   * Integrate(1/((1-n*y^2)*Sqrt((1-y^2)*(1-m*y^2))), {y,0,1}) == EllipticPi(n, m)
   * </pre>
   */
  private @AllowNIL IExpr completeEllipticIntegral(PowerForm form) {
    if (form.binomials.size() > 3) {
      return F.NIL;
    }
    final IRational e = form.binomials.get(0).n;
    IASTAppendable constant = F.TimesAlloc(5);
    IRational q1 = null;
    IRational q2 = null;
    IExpr m = null;
    IExpr characteristic = null;
    for (Binomial b : form.binomials) {
      if (!b.n.equals(e) || !isPositive(b.a)) {
        return F.NIL;
      }
      constant.append(F.Power(b.a, b.q));
      final IExpr ratio = eval(F.Together(F.Times(F.CN1, b.b, F.Power(upper, e),
          F.Power(b.a, F.CN1))));
      if (ratio.isOne()) {
        if (q1 != null) {
          return F.NIL;
        }
        q1 = b.q;
      } else if (b.q.isMinusOne()) {
        if (characteristic != null || !isPositive(eval(F.Subtract(F.C1, ratio)))) {
          return F.NIL;
        }
        characteristic = ratio;
      } else {
        if (m != null || !isPositive(eval(F.Subtract(F.C1, ratio)))) {
          return F.NIL;
        }
        m = ratio;
        q2 = b.q;
      }
    }
    if (q1 == null || q2 == null || !q1.abs().equals(F.C1D2) || !q2.abs().equals(F.C1D2)) {
      return F.NIL;
    }
    final IRational s = form.p.add(F.C1).divideBy(e);
    final IExpr j = s.subtract(F.C1D2).normalize();
    IExpr value;
    if (characteristic != null) {
      if (!j.isZero() || q1.isPositive() || q2.isPositive()) {
        return F.NIL;
      }
      value = F.EllipticPi(characteristic, m);
    } else if (j.isZero()) {
      if (q1.isNegative()) {
        value = q2.isNegative() ? F.EllipticK(m) : F.EllipticE(m);
      } else if (q2.isNegative()) {
        value = F.Times(F.Power(m, F.CN1),
            F.Subtract(F.EllipticE(m), F.Times(F.Subtract(F.C1, m), F.EllipticK(m))));
      } else {
        return F.NIL;
      }
    } else if (j.isOne() && q1.isNegative() && q2.isNegative()) {
      value =
          F.Times(F.Power(m, F.CN1), F.Subtract(F.EllipticK(m), F.EllipticE(m)));
    } else {
      return F.NIL;
    }
    // dx == 2/e*c*y^(2/e-1) dy
    return eval(F.Times(F.C2, F.Power(e, F.CN1), F.Power(upper, form.p.add(F.C1)), constant,
        value));
  }

  /**
   * <code>Integrate((a+b*x^2)^(-r), {x,-Infinity,Infinity})
   *     == Sqrt(Pi/b)*a^(1/2-r)*Gamma(r-1/2)/Gamma(r)</code> for a symbolic <code>r</code> with
   * <code>Re(r) &gt; 1/2</code>, and its half over <code>{0, Infinity}</code>.
   */
  private @AllowNIL IExpr symbolicPowerOfQuadratic() {
    if (!f.isPower() || !f.base().isPlus() || !f.exponent().isFree(x) || f.exponent().isNumber()
        || !upper.isInfinity() || !lower.isZero() && !lower.isNegativeInfinity()) {
      return F.NIL;
    }
    final PowerForm form = new PowerForm();
    if (!form.multiply(f.base(), F.C1) || form.k != 0 || form.binomials.size() != 1
        || !form.p.isZero() || !form.binomials.get(0).n.equals(F.C2)) {
      return F.NIL;
    }
    final Binomial b = form.binomials.get(0);
    if (!isPositive(b.a) || !isPositive(b.b)) {
      return F.NIL;
    }
    final IExpr r = eval(F.Negate(f.exponent()));
    final IExpr shifted = F.Subtract(r, F.C1D2);
    final IExpr value = eval(F.Times(lower.isZero() ? F.C1D2 : F.C1, F.Sqrt(F.Divide(S.Pi, b.b)),
        F.Power(b.a, F.Negate(shifted)), F.Gamma(shifted), F.Power(F.Gamma(r), F.CN1)));
    if (isPositive(eval(shifted))) {
      return value;
    }
    final IExpr condition = eval(F.Greater(F.Re(r), F.C1D2));
    return condition.isTrue() ? value
        : condition.isFalse() ? F.NIL : F.ConditionalExpression(value, condition);
  }

  // ----------------------------------------------------------------------------- divergence

  /**
   * The value of an antiderivative between limits of which one isn't real, compared with the
   * integral along the straight path: an antiderivative like <code>Log(x)</code> jumps where the
   * path crosses its branch cut. For a rational integrand the jump is <code>2*Pi*I</code> times a
   * sum of residues.
   *
   * @return {@link F#NIL} if the value is wrong and the jump isn't known
   */
  public static @AllowNIL IExpr alongComplexPath(IExpr value, IExpr f, IExpr x, IExpr lower,
      IExpr upper, EvalEngine engine) {
    if (!lower.isNumericFunction(true) || !upper.isNumericFunction(true)
        || lower.isRealResult() && upper.isRealResult() || !value.isNumericFunction(true)) {
      return value;
    }
    final ISymbol t = F.Dummy("t");
    final IExpr width = engine.evaluate(F.Subtract(upper, lower));
    final IExpr g = F.Times(width, F.subst(f, x, F.Plus(lower, F.Times(width, t))));
    final IExpr reference = TimeLimits.evaluateOrNil(
        F.Quiet(F.binaryAST2(S.Check, F.NIntegrate(g, F.List(t, F.C0, F.C1)), S.$Failed)),
        MachineProfile.millis(3000L));
    final IExpr number = engine.evalQuiet(F.N(value));
    if (!reference.isNumber() || !number.isNumber()) {
      return value;
    }
    final org.hipparchus.complex.Complex difference =
        ((INumber) reference).evalfc().subtract(((INumber) number).evalfc());
    if (difference.norm() < 1.0e-5 * (1.0 + ((INumber) reference).evalfc().norm())) {
      return value;
    }
    if (f.isRationalFunctionShape(e -> e.equals(x) || e.isRational())) {
      // difference == 2*Pi*I*(re+I*im)
      final double re = difference.getImaginary() / (2.0 * Math.PI);
      final double im = -difference.getReal() / (2.0 * Math.PI);
      for (int denominator = 1; denominator <= 60; denominator++) {
        final long n1 = Math.round(re * denominator);
        final long n2 = Math.round(im * denominator);
        if (Math.abs(re * denominator - n1) < 1.0e-6 && Math.abs(im * denominator - n2) < 1.0e-6) {
          return engine.evaluate(F.Plus(value,
              F.Times(F.C2, S.Pi, F.QQ(n1, denominator), F.CI),
              F.Times(F.CN2, S.Pi, F.QQ(n2, denominator))));
        }
      }
    }
    return F.NIL;
  }

  private boolean hasPoleOnComplexPath() {
    if (!lower.isNumericFunction(true) || !upper.isNumericFunction(true)
        || lower.isRealResult() && upper.isRealResult()
        || !f.isNumericFunction(e -> e.equals(x) ? "" : null)) {
      return false;
    }
    final IExpr together = engine.evalQuiet(F.Together(f));
    final IExpr numerator = eval(F.Numerator(together));
    final IExpr denominator = eval(F.Denominator(together));
    if (denominator.isFree(x) || !denominator.isPolynomial(x) || !numerator.isPolynomial(x)) {
      return false;
    }
    final IExpr a = engine.evalQuiet(F.N(lower));
    final IExpr width = engine.evalQuiet(F.N(F.Subtract(upper, lower)));
    final IExpr roots = engine.evalQuiet(
        F.binaryAST2(S.NSolve, F.Equal(eval(F.Cancel(F.Divide(denominator,
            F.PolynomialGCD(numerator, denominator)))), F.C0), x));
    if (!a.isNumber() || !width.isNumber() || !roots.isList()) {
      return false;
    }
    for (IExpr solution : (IAST) roots) {
      if (!solution.isList() || solution.argSize() != 1 || !solution.first().isRule()) {
        return false;
      }
      final IExpr t =
          engine.evalQuiet(F.Divide(F.Subtract(solution.first().second(), a), width));
      if (t.isNumber()) {
        final double re = ((INumber) t).evalfc().getReal();
        final double im = ((INumber) t).evalfc().getImaginary();
        if (Math.abs(im) < 1.0e-9 && re > -1.0e-9 && re < 1.0 + 1.0e-9) {
          return true;
        }
      }
    }
    return false;
  }

  private boolean hasSymbolicPoleAtZero() {
    final IASTAppendable rest = F.TimesAlloc(4);
    final IExpr p = symbolicPowerAtZero(rest);
    if (p.isNIL() || !engine.evalTrue(F.LessEqual(p, F.CN1))) {
      return false;
    }
    final IExpr atZero = engine.evalQuiet(F.subst(rest, x, F.C0));
    return atZero.isNumericFunction(true) && atZero.isSpecialsFree()
        && !atZero.isPossibleZero(true);
  }

  /**
   * The condition <code>p &gt; -1</code> for the integral of <code>x^p*g(x)</code> over
   * <code>{0, b}</code> with a symbolic <code>p</code>, a finite <code>b &gt; 0</code> and a finite
   * <code>g(0)</code>.
   *
   * @return {@link F#NIL} if the integral has another form
   */
  public static @AllowNIL IExpr convergenceAtZero(IExpr f, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (!x.isSymbol() || !upper.isFree(x) || upper.isDirectedInfinity()) {
      return F.NIL;
    }
    final DefiniteIntegralFormulas formulas =
        new DefiniteIntegralFormulas(f, x, lower, upper, engine);
    final IASTAppendable rest = F.TimesAlloc(4);
    final IExpr p = formulas.symbolicPowerAtZero(rest);
    if (p.isNIL()) {
      return F.NIL;
    }
    final IExpr atZero = engine.evalQuiet(F.subst(rest, x, F.C0));
    if (!atZero.isNumericFunction(true) || !atZero.isSpecialsFree()) {
      return F.NIL;
    }
    final IExpr condition = engine.evaluate(F.Greater(p, F.CN1));
    return condition.isTrue() || condition.isFalse() ? F.NIL : condition;
  }

  /**
   * The exponent <code>p</code> of an integrand <code>x^p*g(x)</code> over <code>{0, b}</code>, if
   * it isn't a number.
   *
   * @param rest the factors of <code>g(x)</code> are appended
   */
  private @AllowNIL IExpr symbolicPowerAtZero(IASTAppendable rest) {
    if (!lower.isZero() || !f.isTimes() || !upper.isInfinity() && !isPositive(upper)) {
      return F.NIL;
    }
    IExpr p = F.NIL;
    for (IExpr factor : (IAST) f) {
      if (p.isNIL() && factor.isPower() && factor.base().equals(x)
          && factor.exponent().isFree(x) && !factor.exponent().isNumber()) {
        p = factor.exponent();
      } else {
        rest.append(factor);
      }
    }
    return rest.isEmpty() ? F.NIL : p;
  }

  // ----------------------------------------------------------- quadratics between their zeros

  /**
   * <code>Integrate((x-a)^p*(b-x)^q, {x,a,b}) == (b-a)^(p+q+1)*Beta(p+1, q+1)</code> for symbolic
   * limits, also with the product of the factors, or its expanded form, under one root.
   */
  private @AllowNIL IExpr betweenZeros() {
    if (lower.isDirectedInfinity() || upper.isDirectedInfinity()
        || lower.isNumericFunction(true) && upper.isNumericFunction(true)) {
      return F.NIL;
    }
    final IRational[] powers = {F.C0, F.C0};
    final IASTAppendable constant = F.TimesAlloc(4);
    boolean root = false;
    for (RationalPower power : rationalPowers(constant)) {
      final IExpr base = power.base;
      final IRational q = power.exponent;
      root |= !q.isInteger();
      if (!collectZeros(base, q, powers, constant)) {
        return F.NIL;
      }
    }
    if (!root || !powers[0].isGT(F.CN1) || !powers[1].isGT(F.CN1)) {
      return F.NIL;
    }
    final IExpr width = eval(F.Subtract(upper, lower));
    final IRational p1 = powers[0].add(F.C1);
    final IRational q1 = powers[1].add(F.C1);
    final IExpr value = eval(F.Times(constant, F.Power(width, p1.add(q1).subtract(F.C1)),
        F.Gamma(p1), F.Gamma(q1), F.Power(F.Gamma(p1.add(q1)), F.CN1)));
    if (isPositive(width)) {
      return value;
    }
    if (new VariablesSet(width).getVarList().argSize() < 2) {
      // {x,-a,a} is rescaled to {-1,1}, which holds for both signs of a
      return F.NIL;
    }
    final IExpr condition = eval(F.Less(lower, upper));
    return condition.isFalse() ? F.NIL : F.ConditionalExpression(value, condition);
  }

  /** Add <code>q</code> to the powers of <code>x-a</code> and <code>b-x</code>. */
  private boolean collectZeros(IExpr base, IRational q, IRational[] powers,
      IASTAppendable constant) {
    if (base.isTimes()) {
      return ((IAST) base).forAll(factor -> collectZeros(factor, q, powers, constant));
    }
    if (base.isFree(x)) {
      if (!isPositive(base)) {
        return false;
      }
      constant.append(F.Power(base, q));
      return true;
    }
    final IExpr coefficients = base.isPolynomial(x) ? eval(F.CoefficientList(base, x)) : F.NIL;
    if (!coefficients.isList() || coefficients.argSize() > 3 || coefficients.argSize() < 2) {
      return false;
    }
    final IExpr leading = ((IAST) coefficients).last();
    final boolean atLower = eval(F.Expand(F.subst(base, x, lower))).isZero();
    final boolean atUpper = eval(F.Expand(F.subst(base, x, upper))).isZero();
    if (coefficients.argSize() == 3) {
      final IExpr negated = eval(F.Negate(leading));
      if (!atLower || !atUpper || !isPositive(negated)) {
        return false;
      }
      constant.append(F.Power(negated, q));
      powers[0] = powers[0].add(q);
      powers[1] = powers[1].add(q);
      return true;
    }
    final IExpr slope = atLower ? leading : eval(F.Negate(leading));
    if (atLower == atUpper || !isPositive(slope)) {
      return false;
    }
    constant.append(F.Power(slope, q));
    final int index = atLower ? 0 : 1;
    powers[index] = powers[index].add(q);
    return true;
  }

  // ---------------------------------------------------------- Log and ArcTan over a quadratic

  /**
   * With positive <code>a, b, c, d</code>
   *
   * <pre>
   * Integrate(Log(a+b*x^2)/(c+d*x^2), {x,0,Infinity})
   *     == Pi/Sqrt(c*d)*Log(Sqrt(a)+Sqrt(b*c/d))
   * Integrate(ArcTan(a*x)/(x*(c+d*x^2)), {x,0,Infinity}) == Pi/(2*c)*Log(1+a*Sqrt(c/d))
   * </pre>
   */
  private @AllowNIL IExpr logarithmOrArcTanOverQuadratic() {
    final boolean wholeLine = lower.isNegativeInfinity();
    if (!lower.isZero() && !wholeLine || !upper.isInfinity() || !f.isTimes()) {
      return F.NIL;
    }
    IExpr function = F.NIL;
    final PowerForm form = new PowerForm();
    for (IExpr factor : (IAST) f) {
      if (function.isNIL() && (factor.isLog() || factor.isArcTan()) && !factor.isFree(x)
          && !factor.first().equals(x)) {
        function = factor;
      } else if (!form.multiply(factor, F.C1)) {
        return F.NIL;
      }
    }
    if (function.isNIL() || form.k != 0 || form.binomials.size() != 1) {
      return F.NIL;
    }
    final Binomial quadratic = form.binomials.get(0);
    if (!quadratic.n.equals(F.C2) || !quadratic.q.isMinusOne() || !isPositive(quadratic.a)
        || !isPositive(quadratic.b)) {
      return F.NIL;
    }
    final IExpr root = F.Sqrt(F.Divide(quadratic.a, quadratic.b));
    IExpr value;
    if (function.isLog()) {
      final PowerForm argument = new PowerForm();
      if (!form.p.isZero() || !function.first().isPlus()
          || !argument.multiply(function.first(), F.C1) || !argument.p.isZero()) {
        return F.NIL;
      }
      final Binomial b = argument.binomials.get(0);
      if (!b.n.equals(F.C2) || !isPositive(b.a) || !isPositive(b.b)) {
        return F.NIL;
      }
      value = F.Times(S.Pi, F.Power(F.Times(quadratic.a, quadratic.b), F.CN1D2),
          F.Log(F.Plus(F.Sqrt(b.a), F.Times(F.Sqrt(b.b), root))));
    } else {
      final IExpr a = eval(F.Divide(function.first(), x));
      if (!form.p.isMinusOne() || !a.isFree(x) || !isPositive(a)) {
        return F.NIL;
      }
      value = F.Times(F.C1D2, S.Pi, F.Power(quadratic.a, F.CN1),
          F.Log(F.Plus(F.C1, F.Times(a, root))));
    }
    return eval(F.Times(wholeLine ? F.C2 : F.C1, form.c, value));
  }

  // ---------------------------------------------------------------------------- step functions

  /**
   * An integrand with <code>Floor(x)</code> or <code>FractionalPart(x)</code> over
   * <code>{n, Infinity}</code>, <code>n &gt;= 0</code>, as the sum of its integrals over
   * <code>{k, k+1}</code>.
   */
  private @AllowNIL IExpr stepFunctionSum() {
    if (!upper.isInfinity() || !lower.isInteger() || lower.isNegative()
        || f.isFree(S.Floor, true) && f.isFree(S.FractionalPart, true)) {
      return F.NIL;
    }
    final ISymbol k = F.Dummy("k");
    final IExpr g = eval(F.subst(F.subst(f, F.FractionalPart(x), F.Subtract(x, k)), F.Floor(x), k));
    if (!g.isFree(S.Floor, true) || !g.isFree(S.FractionalPart, true)) {
      return F.NIL;
    }
    if (!convergesInCells(g, k)) {
      return F.NIL;
    }
    final IExpr antiderivative = TimeLimits.evaluateOrNil(F.Quiet(F.Integrate(g, x)),
        MachineProfile.millis(INTEGRAL_MILLIS));
    if (antiderivative.isNIL() || !antiderivative.isFree(S.Integrate, true)) {
      return F.NIL;
    }
    final IExpr term = eval(F.Subtract(F.subst(antiderivative, x, F.Plus(k, F.C1)),
        F.subst(antiderivative, x, k)));
    if (!engine.evalQuiet(F.subst(term, k, lower)).isSpecialsFree()) {
      return F.NIL;
    }
    final IExpr sum =
        TimeLimits.evaluateOrNil(F.Quiet(F.Sum(term, F.List(k, lower, F.CInfinity))),
            MachineProfile.millis(INTEGRAL_MILLIS));
    return sum.isPresent() && sum.isFree(S.Sum, true) && sum.isSpecialsFree() && sum.isFree(k)
        ? eval(F.Together(sum))
        : F.NIL;
  }

  /** The number of the first cells which are searched for poles. */
  private static final int SAMPLED_CELLS = 6;

  /**
   * <code>true</code> if the integrals of <code>g</code> over the cells <code>{k, k+1}</code> exist
   * and those of <code>Abs(g)</code> go to <code>0</code>. Without that the sum of the integrals may
   * converge, but not the integral, like for <code>FractionalPart(x)-1/2</code>.
   */
  private boolean convergesInCells(IExpr g, ISymbol k) {
    // x == k+u with 0 < u < 1
    final ISymbol u = F.Dummy("u");
    final IExpr inCell = eval(F.subst(g, x, F.Plus(k, u)));
    if (!inCell.isNumericFunction(e -> e.equals(k) || e.equals(u) ? "" : null)) {
      // with parameters: an integrand without poles which isn't negative converges with the sum,
      // and that by the ratio test
      if (!isNonNegativeInCell(inCell, k, u)) {
        return false;
      }
      final IExpr ratio = eval(F.Simplify(F.Divide(F.subst(inCell, k, F.Plus(k, F.C1)), inCell)));
      final IExpr limit = engine.evalQuiet(F.Limit(ratio, F.Rule(k, F.CInfinity)));
      return limit.isFree(k) && limit.isFree(u)
          && isPositive(eval(F.Factor(F.Subtract(F.C1, limit))));
    }
    final IExpr cell = F.And(F.Element(k, S.Integers), F.GreaterEqual(k, lower),
        F.Greater(u, F.C0), F.Less(u, F.C1));
    if (inCell.has(e -> e.isPower() && !e.base().isFree(u) && !e.exponent().isNonNegativeResult()
        && !hasOneSign(e.base(), cell), false)) {
      return false;
    }
    for (int i = 0; i < SAMPLED_CELLS; i++) {
      final IExpr from = eval(F.Plus(lower, F.ZZ(i)));
      final IExpr to = eval(F.Plus(from, F.C1));
      final DefiniteIntegralFormulas sampled =
          new DefiniteIntegralFormulas(eval(F.subst(g, k, from)), x, from, to, engine);
      if (!sampled.isIntegrableAt(from, true) || !sampled.isIntegrableAt(to, false)
          || !sampled.isBounded(t -> F.Plus(from, F.num(t)))) {
        return false;
      }
    }
    final double near = meanMagnitude(inCell, k, F.Plus(lower, F.ZZ(100)), u);
    final double far = meanMagnitude(inCell, k, F.Plus(lower, F.ZZ(10000)), u);
    return Double.isFinite(near) && Double.isFinite(far) && (far == 0.0 || far * 2.0 < near);
  }

  /**
   * <code>true</code> if <code>e</code> is built from sums, products and powers which are finite and
   * not negative for every <code>k &gt;= lower &gt;= 0</code> and <code>0 &lt;= u &lt;= 1</code>.
   */
  private boolean isNonNegativeInCell(IExpr e, ISymbol k, ISymbol u) {
    if (e.equals(k) || e.equals(u)) {
      return true;
    }
    if (e.isFree(k) && e.isFree(u)) {
      return e.isZero() || isPositive(e);
    }
    if (e.isPlus() || e.isTimes()) {
      return ((IAST) e).forAll(arg -> isNonNegativeInCell(arg, k, u));
    }
    if (!e.isPower()) {
      return false;
    }
    final IExpr base = e.base();
    final IExpr exponent = e.exponent();
    if (base.isFree(k) && base.isFree(u)) {
      return isPositive(base)
          && exponent.isNumericFunction(y -> y.equals(k) || y.equals(u) ? "" : null)
          && exponent.isFree(y -> y.isNumber() && !y.isReal(), false);
    }
    if (!exponent.isReal() || !isNonNegativeInCell(base, k, u)) {
      return false;
    }
    // the base of a negative power isn't 0
    return !exponent.isNegative() || base.equals(k) && lower.isPositive()
        || base.isPlus() && ((IAST) base).exists(
            arg -> arg.isFree(k) && arg.isFree(u) || arg.equals(k) && lower.isPositive());
  }

  /** <code>true</code> if <code>e</code> is positive or negative everywhere under the condition. */
  private boolean hasOneSign(IExpr e, IExpr condition) {
    return engine.evalQuiet(F.Refine(F.Greater(e, F.C0), condition)).isTrue()
        || engine.evalQuiet(F.Refine(F.Less(e, F.C0), condition)).isTrue();
  }

  /** The mean of the absolute values in the cell with the number <code>index</code>. */
  private double meanMagnitude(IExpr inCell, ISymbol k, IExpr index, ISymbol u) {
    final IExpr g = F.subst(inCell, k, eval(index));
    double sum = 0.0;
    for (int sample : SAMPLES) {
      final IExpr value = numericValue(F.subst(g, u, F.QQ(sample, 997)));
      sum += value.isNumber() ? ((INumber) value).evalfc().norm() : Double.NaN;
    }
    return sum / SAMPLES.length;
  }

  // --------------------------------------------------------------- powers and logs of Sin, Cos

  /**
   * <code>Integrate(Sin(x)^a*Cos(x)^b*Log(Sin(x))^j*Log(Cos(x))^k, {x,0,Pi/2})</code>, with
   * <code>Tan(x)</code> and the reciprocal functions in it: a derivative of
   * <code>Beta((a+1)/2, (b+1)/2)/2</code>.
   */
  private @AllowNIL IExpr trigonometricLogarithms() {
    if (!lower.isZero() || !upper.equals(F.CPiHalf) || f.isFree(S.Log, true)) {
      return F.NIL;
    }
    final IRational[] powers = {F.C0, F.C0};
    final int[] logs = {0, 0, 0};
    IASTAppendable constant = F.TimesAlloc(3);
    for (RationalPower power : rationalPowers(constant)) {
      final IExpr base = power.base;
      final IRational q = power.exponent;
      if (base.isLog()) {
        final int m = q.toIntDefault();
        IExpr argument = base.first();
        if (m < 1 || m > MAX_LOG_POWER || !argument.isAST1() || !argument.first().equals(x)) {
          return F.NIL;
        }
        if (argument.isSin()) {
          logs[0] += m;
        } else if (argument.isCos()) {
          logs[1] += m;
        } else if (argument.isTan()) {
          logs[2] += m;
        } else {
          return F.NIL;
        }
      } else if (base.isAST1() && base.first().equals(x)) {
        if (base.isSin() || base.isAST(S.Csc)) {
          powers[0] = powers[0].add(base.isSin() ? q : q.negate());
        } else if (base.isCos() || base.isAST(S.Sec)) {
          powers[1] = powers[1].add(base.isCos() ? q : q.negate());
        } else if (base.isTan() || base.isAST(S.Cot)) {
          final IRational r = base.isTan() ? q : q.negate();
          powers[0] = powers[0].add(r);
          powers[1] = powers[1].subtract(r);
        } else {
          return F.NIL;
        }
      } else {
        return F.NIL;
      }
    }
    final int order = logs[0] + logs[1] + logs[2];
    final IRational a = powers[0].add(F.C1).multiply(F.C1D2);
    final IRational b = powers[1].add(F.C1).multiply(F.C1D2);
    if (order == 0 || order > MAX_LOG_POWER || !a.isPositive() || !b.isPositive()) {
      return F.NIL;
    }
    final ISymbol u = F.Dummy("u");
    final ISymbol v = F.Dummy("v");
    if (logs[0] == 0 && logs[1] == 0 && a.add(b).isOne()) {
      // Tan(x)^(2*u-1)*Log(Tan(x))^k: Beta(u, 1-u) == Pi*Csc(Pi*u)
      IExpr value = valueOfDerivative(
          F.D(F.Times(S.Pi, F.Csc(F.Times(S.Pi, u))), F.List(u, F.ZZ(order))), u, a,
          F.Power(F.C2, F.ZZ(-order - 1)));
      return value.isPresent() ? eval(F.Times(constant, value)) : F.NIL;
    }
    final IExpr beta = F.Times(F.Gamma(u), F.Gamma(v), F.Power(F.Gamma(F.Plus(u, v)), F.CN1));
    // Log(Tan(x))^m == (Log(Sin(x))-Log(Cos(x)))^m
    IASTAppendable sum = F.PlusAlloc(logs[2] + 1);
    for (int i = 0; i <= logs[2]; i++) {
      IExpr derivative = beta;
      final int du = logs[0] + logs[2] - i;
      final int dv = logs[1] + i;
      if (du > 0) {
        derivative = F.D(derivative, F.List(u, F.ZZ(du)));
      }
      if (dv > 0) {
        derivative = F.D(derivative, F.List(v, F.ZZ(dv)));
      }
      sum.append(F.Times(F.ZZ((i & 1) == 0 ? 1 : -1), F.Binomial(F.ZZ(logs[2]), F.ZZ(i)),
          derivative));
    }
    IExpr value = valueOfDerivative(F.subst(eval(sum), v, b), u, a,
        F.Power(F.C2, F.ZZ(-order - 1)));
    return value.isPresent() ? eval(F.Times(constant, value)) : F.NIL;
  }

  /**
   * {@link #trigonometricLogarithms()} for functions of <code>s*x</code> with a rational number
   * <code>s</code> over <code>{0, Pi/(2*s)}</code>, or over <code>{0, Pi/s}</code> if only sines
   * occur, and for logarithms like <code>Log(2*Sin(x))</code> or <code>Log(Sin(x)^2)</code>, which are
   * the sum of the logarithms of the factors.
   */
  private @AllowNIL IExpr scaledTrigonometricLogarithms() {
    if (!lower.isZero() || f.isFree(S.Log, true)) {
      return F.NIL;
    }
    final IExpr[] scale = {F.NIL};
    final boolean[] onlySines = {true};
    final boolean other = f.has(e -> {
      if (e.isAST1() && e.isTrigFunction() && !e.isFree(x, true)) {
        final IExpr s = eval(F.Divide(e.first(), x));
        onlySines[0] &= e.isSin() || e.isAST(S.Csc);
        if (scale[0].isNIL()) {
          scale[0] = s;
        }
        return !s.equals(scale[0]);
      }
      return false;
    }, false);
    if (other || !scale[0].isRational() || !scale[0].isPositive()) {
      return F.NIL;
    }
    final IExpr end = eval(F.Times(scale[0], upper));
    final boolean symmetric = end.equals(S.Pi);
    if (!end.equals(F.CPiHalf) && !(symmetric && onlySines[0])) {
      return F.NIL;
    }
    final ISymbol t = F.Dummy("t");
    final IExpr g = eval(F.subst(f, x, F.Divide(t, scale[0])));
    final IExpr separated = F.subst(g, e -> e.isLog() ? logarithmOfProduct(e.first(), t) : F.NIL);
    if (scale[0].isOne() && !symmetric && separated.equals(g)
        || !F.subst(separated, e -> e.isAST1() && (e.isTrigFunction() || e.isLog()) ? F.C1 : F.NIL)
            .isFree(t, true)) {
      return F.NIL;
    }
    final IExpr expanded = eval(F.Expand(separated));
    final IASTAppendable sum = F.PlusAlloc(8);
    for (IExpr term : expanded.isPlus() ? (IAST) expanded : F.List(expanded)) {
      engine.checkTimeLimit();
      final IExpr value = term.isFree(t, true) ? F.Times(term, F.CPiHalf)
          : term.isFree(S.Log, true) ? innerIntegral(term, t, F.C0, F.CPiHalf)
              : new DefiniteIntegralFormulas(term, t, F.C0, F.CPiHalf, engine)
                  .trigonometricLogarithms();
      if (value.isNIL()) {
        return F.NIL;
      }
      sum.append(value);
    }
    return eval(F.Expand(F.Times(symmetric ? F.C2 : F.C1, F.Power(scale[0], F.CN1), sum)));
  }

  /**
   * <code>Log(c*Sin(t)^p*...)</code> as <code>Log(c)+p*Log(Sin(t))+...</code> for positive numbers
   * <code>c</code> and functions which are positive for <code>0&lt;t&lt;Pi/2</code>.
   */
  private @AllowNIL IExpr logarithmOfProduct(IExpr argument, IExpr t) {
    final IASTAppendable sum = F.PlusAlloc(4);
    for (IExpr factor : factors(argument)) {
      if (factor.isFree(t, true)) {
        if (!isPositive(factor)) {
          return F.NIL;
        }
        sum.append(F.Log(factor));
        continue;
      }
      final boolean isPower = factor.isPower() && factor.exponent().isRational();
      final IExpr base = isPower ? factor.base() : factor;
      final IExpr exponent = isPower ? factor.exponent() : F.C1;
      if (!base.isAST1() || !base.first().equals(t)) {
        return F.NIL;
      }
      if (base.isSin() || base.isCos() || base.isTan()) {
        sum.append(F.Times(exponent, F.Log(base)));
      } else if (base.isAST(S.Csc)) {
        sum.append(F.Times(F.CN1, exponent, F.Log(F.Sin(t))));
      } else if (base.isAST(S.Sec)) {
        sum.append(F.Times(F.CN1, exponent, F.Log(F.Cos(t))));
      } else if (base.isAST(S.Cot)) {
        sum.append(F.Times(F.CN1, exponent, F.Log(F.Tan(t))));
      } else {
        return F.NIL;
      }
    }
    return sum.oneIdentity0();
  }

  /**
   * <code>Integrate(x^a*(1-x)^b*Log(x)^j*Log(1-x)^k, {x,0,1})</code> with integers
   * <code>a, b &gt;= -1</code>: <code>j!*k!</code> times the coefficient of <code>u^j*v^k</code> in
   *
   * <pre>
   * Beta(u+a+1, v+b+1) == E^s * (u+v)/(u*v) * Pochhammer(u, a+1)*Pochhammer(v, b+1)
   *                      / Pochhammer(u+v, a+b+2)
   * s == Sum((-1)^n*Zeta(n)*(u^n+v^n-(u+v)^n)/n, {n, 2, Infinity})
   * </pre>
   */
  private @AllowNIL IExpr betaLogarithms() {
    if (!lower.isZero() || !upper.isOne() || f.isFree(S.Log, true)) {
      return F.NIL;
    }
    final int[] exponents = new int[4];
    final IASTAppendable constant = F.TimesAlloc(3);
    for (RationalPower power : rationalPowers(constant)) {
      final int q = power.exponent.toIntDefault();
      final boolean isLog = power.base.isLog();
      final IExpr base = isLog ? power.base.first() : power.base;
      final IExpr reflected = eval(F.Plus(base, x));
      final boolean negated = !isLog && eval(F.Subtract(base, x)).isMinusOne();
      if (F.isNotPresent(q) || !(base.equals(x) || reflected.isOne() || negated)) {
        return F.NIL;
      }
      if (negated && q % 2 != 0) {
        constant.append(F.CN1);
      }
      exponents[(isLog ? 2 : 0) + (base.equals(x) ? 0 : 1)] += q;
    }
    final int a = exponents[0];
    final int b = exponents[1];
    final int j = exponents[2];
    final int k = exponents[3];
    if (a < -1 || b < -1 || a + b > MAX_BETA_EXPONENT || j < 0 || k < 0 || j + k > MAX_LOG_POWER
        || a == -1 && k == 0 || b == -1 && j == 0) {
      return F.NIL;
    }
    // the coefficients of u^p*v^q for p<=m, q<=n
    final int m = a < 0 ? j + 1 : j;
    final int n = b < 0 ? k + 1 : k;
    IExpr[][] c = new IExpr[m + 1][n + 1];
    for (int q = 0; q <= n; q++) {
      c[0][q] = q == 0 ? F.C1 : F.C0;
    }
    // u*D(E^s, u) == u*D(s, u)*E^s
    for (int p = 1; p <= m; p++) {
      for (int q = 0; q <= n; q++) {
        final IASTAppendable sum = F.PlusAlloc(p * q + 1);
        for (int i = 1; i <= p; i++) {
          for (int l = 1; l <= q; l++) {
            // the coefficient of u^i*v^l in u*D(s, u)
            final IRational s = F.QQ(((i + l) & 1) == 0 ? -i : i, i + l)
                .multiply(F.ZZ(CombinatoricsUtils.binomialCoefficient(i + l, i)));
            sum.append(F.Times(s, F.Zeta(F.ZZ(i + l)), c[p - i][q - l]));
          }
        }
        c[p][q] = eval(F.Expand(F.Times(F.QQ(1, p), sum)));
      }
    }
    for (int i = 1; i <= a; i++) {
      c = timesLinear(c, i, 1, 0);
    }
    for (int i = 1; i <= b; i++) {
      c = timesLinear(c, i, 0, 1);
    }
    if (a + b == -2) {
      c = timesLinear(c, 0, 1, 1);
    }
    for (int i = 1; i <= a + b + 1; i++) {
      // divide by u+v+i
      for (int p = 0; p <= m; p++) {
        for (int q = 0; q <= n; q++) {
          c[p][q] = eval(F.Expand(F.Times(F.QQ(1, i), F.Plus(c[p][q],
              p > 0 ? F.Negate(c[p - 1][q]) : F.C0, q > 0 ? F.Negate(c[p][q - 1]) : F.C0))));
        }
      }
    }
    return eval(F.Expand(
        F.Times(constant, F.Factorial(F.ZZ(j)), F.Factorial(F.ZZ(k)), c[m][n])));
  }

  /**
   * The integral of a function with the factor
   * <code>(a*Sin(x)+b*Cos(x))/(c*Sin(x)+d*Cos(x))</code>, whose numerator is a multiple of the
   * derivative of the denominator. The factor is a multiple of <code>Tan(x-t)</code> with
   * <code>t == ArcTan(d,c)</code>, which is used if <code>t/Pi</code> is a rational number.
   */
  private @AllowNIL IExpr tangentOfDifference() {
    if (!f.isTimes()) {
      return F.NIL;
    }
    IExpr[] numerator = null;
    IExpr[] denominator = null;
    final IASTAppendable rest = F.TimesAlloc(4);
    for (IExpr factor : (IAST) f) {
      if (numerator == null && factor.isPlus()) {
        numerator = sineAndCosine((IAST) factor);
      } else if (denominator == null && factor.isPower() && factor.exponent().isMinusOne()
          && factor.base().isPlus()) {
        denominator = sineAndCosine((IAST) factor.base());
        if (denominator == null) {
          return F.NIL;
        }
        continue;
      }
      if (numerator == null || !factor.isPlus()) {
        rest.append(factor);
      }
    }
    if (numerator == null || denominator == null || rest.isEmpty()
        || !eval(F.Plus(F.Times(numerator[0], denominator[0]),
            F.Times(numerator[1], denominator[1]))).isZero()) {
      return F.NIL;
    }
    final IExpr angle = eval(F.ArcTan(denominator[1], denominator[0]));
    if (!eval(F.Divide(angle, S.Pi)).isRational()) {
      return F.NIL;
    }
    final IExpr value = innerIntegral(
        eval(F.Times(rest, F.Tan(F.Subtract(x, angle)))), x, lower, upper);
    return value.isPresent()
        ? eval(F.Expand(F.Times(F.CN1, numerator[1], F.Power(denominator[0], F.CN1), value)))
        : F.NIL;
  }

  /** The numbers <code>{a, b}</code> of <code>a*Sin(x)+b*Cos(x)</code>, or <code>null</code>. */
  private IExpr[] sineAndCosine(IAST sum) {
    if (!sum.isPlus2()) {
      return null;
    }
    final IExpr[] result = {F.NIL, F.NIL};
    for (IExpr term : sum) {
      final IASTAppendable coefficient = F.TimesAlloc(2);
      int index = -1;
      for (IExpr factor : factors(term)) {
        if (factor.isFree(x, true)) {
          coefficient.append(factor);
        } else if (index < 0 && (factor.isSin() || factor.isCos()) && factor.first().equals(x)) {
          index = factor.isSin() ? 0 : 1;
        } else {
          return null;
        }
      }
      if (index < 0 || result[index].isPresent()) {
        return null;
      }
      result[index] = eval(coefficient);
      if (!result[index].isNumericFunction(true)) {
        return null;
      }
    }
    return result;
  }

  /** The largest sum of the exponents in {@link #betaLogarithms()}. */
  private static final int MAX_BETA_EXPONENT = 30;

  /** The product of a truncated series in <code>u, v</code> with <code>i+du*u+dv*v</code>. */
  private IExpr[][] timesLinear(IExpr[][] c, int i, int du, int dv) {
    final IExpr[][] result = new IExpr[c.length][c[0].length];
    for (int p = 0; p < c.length; p++) {
      for (int q = 0; q < c[0].length; q++) {
        result[p][q] = eval(F.Expand(F.Plus(F.Times(F.ZZ(i), c[p][q]),
            du != 0 && p > 0 ? c[p - 1][q] : F.C0, dv != 0 && q > 0 ? c[p][q - 1] : F.C0)));
      }
    }
    return result;
  }

  /** The largest number of summands of {@link #polynomialOverExponential()}. */
  private static final int MAX_POLYNOMIAL_TERMS = 30;

  /**
   * The integrand of {@link #powerOverExponential()} with a polynomial instead of the power, as the
   * sum over its powers.
   */
  private @AllowNIL IExpr polynomialOverExponential() {
    if (!lower.isZero() || !upper.isInfinity()) {
      return F.NIL;
    }
    final IASTAppendable polynomial = F.TimesAlloc(4);
    final IASTAppendable rest = F.TimesAlloc(4);
    for (IExpr factor : factors(f)) {
      (factor.isPolynomial(F.list(x)) ? polynomial : rest).append(factor);
    }
    if (rest.isEmpty() || rest.isFree(e -> e.isExp(), true)) {
      return F.NIL;
    }
    final IExpr expanded = eval(F.Expand(polynomial));
    if (!expanded.isPlus() || expanded.argSize() > MAX_POLYNOMIAL_TERMS) {
      return F.NIL;
    }
    final IASTAppendable sum = F.PlusAlloc(expanded.argSize());
    for (IExpr term : (IAST) expanded) {
      final IExpr value = new DefiniteIntegralFormulas(eval(F.Times(term, rest)), x, lower, upper,
          engine).powerOverExponential();
      if (value.isNIL()) {
        return F.NIL;
      }
      sum.append(value);
    }
    return eval(sum);
  }

  /**
   * <code>Integrate(x^p*Log(x)^k*Floor(1/x), {x,0,1})</code> and the same with
   * <code>FractionalPart(1/x)</code>: with <code>Floor(1/x) == Sum(UnitStep(1/n-x))</code> the first
   * one is a derivative of <code>Zeta(p+1)/(p+1)</code>, and the second one is that of
   * <code>1/p-Zeta(p+1)/(p+1)</code>, with <code>1-EulerGamma</code> for <code>p == 0</code>.
   */
  private @AllowNIL IExpr integerPartOfReciprocal() {
    if (!lower.isZero() || !upper.isOne()) {
      return F.NIL;
    }
    final PowerForm form = new PowerForm();
    IExpr step = F.NIL;
    for (IExpr factor : factors(f)) {
      if (step.isNIL() && (factor.isAST(S.Floor, 2) || factor.isAST(S.IntegerPart, 2)
          || factor.isAST(S.FractionalPart, 2)) && eval(F.Times(factor.first(), x)).isOne()) {
        step = factor;
      } else if (!form.multiply(factor, F.C1)) {
        return F.NIL;
      }
    }
    if (step.isNIL() || !form.binomials.isEmpty()) {
      return F.NIL;
    }
    final boolean fractional = step.isAST(S.FractionalPart, 2);
    final IExpr value;
    if (form.p.isZero()) {
      if (!fractional || form.k > 0) {
        return F.NIL;
      }
      value = F.Subtract(F.C1, S.EulerGamma);
    } else {
      if (fractional ? !form.p.isGT(F.CN1) : !form.p.isPositive()) {
        return F.NIL;
      }
      final ISymbol t = F.Dummy("t");
      final IExpr floor =
          F.Times(F.Zeta(F.Plus(t, F.C1)), F.Power(F.Plus(t, F.C1), F.CN1));
      final IExpr mellin = fractional ? F.Subtract(F.Power(t, F.CN1), floor) : floor;
      value = valueOfDerivative(form.k == 0 ? mellin : F.D(mellin, F.List(t, F.ZZ(form.k))), t,
          form.p, F.C1);
      if (value.isNIL()) {
        return F.NIL;
      }
    }
    return eval(F.Times(form.c, value));
  }

  /**
   * <code>Integrate(x^(s-1)*Log(x)^k/(E^(a*x)+e), {x,0,Infinity})</code> for <code>e == 1</code> and
   * <code>e == -1</code>, the derivatives of <code>a^(-s)*Gamma(s)*Zeta(s)</code>, with the factor
   * <code>1-2^(1-s)</code> for <code>e == 1</code>, and
   * <code>Integrate(x^s*E^(a*x)/(E^(a*x)+e)^2, {x,0,Infinity})</code>, which is <code>s/a</code> times
   * the integral with <code>k == 0</code>.
   */
  private @AllowNIL IExpr powerOverExponential() {
    if (!lower.isZero() || !upper.isInfinity()) {
      return F.NIL;
    }
    final PowerForm form = new PowerForm();
    IExpr a = F.NIL;
    IExpr numerator = F.NIL;
    IExpr sign = F.NIL;
    int order = 0;
    for (IExpr factor : factors(f)) {
      if (factor.isExp() && !factor.isFree(x, true)) {
        if (numerator.isPresent()) {
          return F.NIL;
        }
        numerator = eval(F.Divide(factor.exponent(), x));
      } else if (factor.isPower() && factor.base().isPlus2()
          && !factor.base().isFree(e -> e.isExp(), true)) {
        order = -factor.exponent().toIntDefault();
        final IAST sum = (IAST) factor.base();
        if (a.isPresent() || order < 1 || order > 2 || !sum.arg1().isFree(x, true)) {
          return F.NIL;
        }
        final IASTAppendable coefficient = F.TimesAlloc(2);
        for (IExpr part : factors(sum.arg2())) {
          if (part.isFree(x, true)) {
            coefficient.append(part);
          } else if (part.isExp() && a.isNIL()) {
            a = eval(F.Divide(part.exponent(), x));
          } else {
            return F.NIL;
          }
        }
        sign = eval(F.Divide(sum.arg1(), coefficient));
        form.c.append(F.Power(coefficient, F.ZZ(-order)));
      } else if (!form.multiply(factor, F.C1)) {
        return F.NIL;
      }
    }
    if (a.isNIL() || !a.isFree(x, true) || !isPositive(a) || !form.binomials.isEmpty()
        || !(sign.isOne() || sign.isMinusOne())
        || (order == 1 ? numerator.isPresent() : !numerator.equals(a) || form.k > 0)) {
      return F.NIL;
    }
    final IRational s = order == 1 ? form.p.add(F.C1) : form.p;
    if (!s.isPositive() || sign.isMinusOne() && !s.isGT(F.C1)) {
      return F.NIL;
    }
    final IExpr value;
    if (s.isOne()) {
      // the pole of Zeta(s) and the zero of 1-2^(1-s)
      if (form.k > 1) {
        return F.NIL;
      }
      value = form.k == 0 ? F.Divide(F.Log(F.C2), a)
          : F.Times(F.CN1, F.Log(F.C2), F.Power(a, F.CN1),
              F.Plus(F.Times(F.C1D2, F.Log(F.C2)), F.Log(a)));
    } else {
      final ISymbol t = F.Dummy("t");
      final IExpr mellin = F.Times(F.Power(a, F.Negate(t)), F.Gamma(t), F.Zeta(t),
          sign.isOne() ? F.Subtract(F.C1, F.Power(F.C2, F.Subtract(F.C1, t))) : F.C1);
      value = valueOfDerivative(
          form.k == 0 ? mellin : F.D(mellin, F.List(t, F.ZZ(form.k))), t, s, F.C1);
      if (value.isNIL()) {
        return F.NIL;
      }
    }
    return eval(F.Times(form.c, order == 1 ? F.C1 : F.Divide(s, a), value));
  }

  /**
   * <code>Integrate(x^p*E^(-a*x^n)*Log(x)^k, {x,0,Infinity})</code> for <code>k &gt; 0</code>, the
   * derivative of <code>a^(-s)*Gamma(s)/n</code>, <code>s = (p+1)/n</code>.
   */
  private @AllowNIL IExpr exponentialLogarithm() {
    if (!lower.isZero() || !upper.isInfinity() || f.isFree(S.Log, true)) {
      return F.NIL;
    }
    PowerForm form = new PowerForm();
    IExpr a = null;
    IRational n = null;
    for (IExpr factor : factors(f)) {
      if (factor.isExp() && !factor.isFree(x)) {
        if (a != null) {
          return F.NIL;
        }
        IASTAppendable coefficient = F.TimesAlloc(3);
        for (IExpr part : factors(factor.exponent())) {
          if (part.isFree(x)) {
            coefficient.append(part);
          } else if (n == null && part.equals(x)) {
            n = F.C1;
          } else if (n == null && part.isPower() && part.base().equals(x)
              && part.exponent().isRational() && part.exponent().isPositive()) {
            n = (IRational) part.exponent();
          } else {
            return F.NIL;
          }
        }
        a = eval(F.Negate(coefficient));
      } else if (!form.multiply(factor, F.C1)) {
        return F.NIL;
      }
    }
    if (a == null || n == null || form.k == 0 || !form.binomials.isEmpty() || !isPositive(a)) {
      return F.NIL;
    }
    final IRational s = form.p.add(F.C1).divideBy(n);
    if (!s.isPositive()) {
      return F.NIL;
    }
    final ISymbol t = F.Dummy("t");
    IExpr value = valueOfDerivative(
        F.D(F.Times(F.Power(a, F.Negate(t)), F.Gamma(t)), F.List(t, F.ZZ(form.k))), t, s,
        F.Power(n, F.ZZ(-form.k - 1)));
    return value.isPresent() ? eval(F.Times(form.c, value)) : F.NIL;
  }

  // -------------------------------------------------- products of sines over a power of x

  /**
   * <code>Integrate(g(x)/x^m, {x,0,Infinity})</code> for a product <code>g</code> of at least three
   * sines and cosines of rational multiples of <code>x</code> with <code>g(x)/x^m</code> bounded at
   * <code>0</code>. With <code>g(x) == Sum(c(w)*E^(I*w*x), w)</code> the terms which diverge at
   * <code>0</code> cancel, and the integral is
   * <code>-Sum(c(w)*(I*w)^(m-1)*Log(-I*w), w)/(m-1)!</code>, where
   * <code>Log(-I*w) == Log(Abs(w))-I*Pi/2*Sign(w)</code>.
   */
  private @AllowNIL IExpr trigonometricProductOverPower() {
    if (!upper.isInfinity() || !lower.isZero() && !lower.isNegativeInfinity() || !f.isTimes()) {
      return F.NIL;
    }
    int m = 0;
    int zeros = 0;
    int trig = 0;
    boolean odd = false;
    IASTAppendable constant = F.TimesAlloc(3);
    // the coefficients c(w) without the powers of I
    TreeMap<IRational, IRational> terms = new TreeMap<IRational, IRational>();
    terms.put(F.C0, F.C1);
    for (IExpr factor : (IAST) f) {
      if (factor.isFree(x)) {
        constant.append(factor);
        continue;
      }
      IExpr base = factor;
      int k = 1;
      if (factor.isPower()) {
        base = factor.base();
        k = factor.exponent().toIntDefault();
        if (F.isNotPresent(k)) {
          return F.NIL;
        }
      }
      if (base.equals(x)) {
        m -= k;
        continue;
      }
      if (k < 1 || k > 50 || !(base.isSin() || base.isCos())) {
        return F.NIL;
      }
      final IExpr w = eval(F.Divide(base.first(), x));
      if (!w.isRational() || w.isZero()) {
        return F.NIL;
      }
      trig += k;
      for (int i = 0; i < k; i++) {
        TreeMap<IRational, IRational> product = new TreeMap<IRational, IRational>();
        // Sin(w*x) == I*(E^(-I*w*x)-E^(I*w*x))/2
        final boolean sine = base.isSin();
        terms.forEach((v, c) -> {
          final IRational half = c.multiply(F.C1D2);
          product.merge(v.add((IRational) w), sine ? half.negate() : half, IRational::add);
          product.merge(v.subtract((IRational) w), half, IRational::add);
        });
        terms = product;
        if (sine) {
          zeros++;
          odd = !odd;
        }
        if (terms.size() > MAX_FREQUENCIES) {
          return F.NIL;
        }
        engine.checkTimeLimit();
      }
    }
    final boolean even = odd == ((m & 1) == 1);
    if (trig < 3 || m < 1 || m > 200 || zeros < m || lower.isNegativeInfinity() && !even
        || m == 1 && terms.getOrDefault(F.C0, F.C0).isZero() == false) {
      return F.NIL;
    }
    // I^zeros*c(w)*(I*w)^(m-1)*(Log(Abs(w))-I*Pi/2*Sign(w)) with a real sum
    final int unit = Math.floorMod(zeros + m - 1, 4);
    IRational rational = F.C0;
    IASTAppendable logs = F.PlusAlloc(terms.size());
    for (java.util.Map.Entry<IRational, IRational> term : terms.entrySet()) {
      final IRational w = term.getKey();
      if (w.isZero() || term.getValue().isZero()) {
        continue;
      }
      final IRational c = term.getValue().multiply(w.powerRational(m - 1));
      if ((unit & 1) == 1) {
        // I^unit*(-I) == I^(unit-1)
        final IRational signed = w.isNegative() ? c.negate() : c;
        rational = rational.add(unit == 1 ? signed : signed.negate());
      } else {
        logs.append(F.Times(unit == 0 ? c : c.negate(), F.Log(w.abs())));
      }
    }
    final IExpr factorial = F.Power(F.Factorial(F.ZZ(m - 1)), F.CN1);
    IExpr value = (unit & 1) == 1 ? F.Times(F.CN1D2, S.Pi, rational, factorial)
        : F.Times(F.CN1, logs, factorial);
    if (lower.isNegativeInfinity()) {
      value = F.Times(F.C2, value);
    }
    return eval(F.Expand(F.Times(constant, value)));
  }

  // ------------------------------------------------------------------------ Laplace integrals

  /**
   * The Laplace transform of a function of <code>x</code> from a table: exponential integrals,
   * <code>Sin(a*Sqrt(x))</code>, <code>BesselJ(0,a*Sqrt(x))</code>, <code>Erfc(a/Sqrt(x))</code> and
   * <code>1/(Sqrt(x)*(x+a))</code>.
   *
   * @param conditions the conditions <code>c &gt; 0</code> on the parameters are appended
   * @return {@link F#NIL} if the function isn't in the table
   */
  public static @AllowNIL IExpr laplaceTransform(IExpr g, IExpr x, IExpr s,
      IASTAppendable conditions, EvalEngine engine) {
    final IExpr sInverse = F.Power(s, F.CN1);
    if (g.isTimes() && g.argSize() == 2) {
      IExpr root = F.NIL;
      IExpr rest = F.NIL;
      for (IExpr factor : (IAST) g) {
        if (factor.equals(F.Power(x, F.CN1D2))) {
          root = factor;
        } else {
          rest = factor;
        }
      }
      if (root.isPresent() && rest.isPresent()) {
        if (rest.isPower() && rest.exponent().isMinusOne()) {
          final IExpr[] linear = rest.base().linear(x);
          if (linear != null && linear[1].isFree(x) && !linear[0].isZero()) {
            final IExpr a = engine.evaluate(F.Divide(linear[0], linear[1]));
            conditions.append(a);
            conditions.append(s);
            return F.Times(F.Power(linear[1], F.CN1), S.Pi, F.Power(a, F.CN1D2),
                F.Exp(F.Times(a, s)), F.Erfc(F.Sqrt(F.Times(a, s))));
          }
        }
        if (rest.isCos()) {
          final IExpr a = engine.evaluate(F.Divide(rest.first(), F.Sqrt(x)));
          if (a.isFree(x)) {
            conditions.append(s);
            return F.Times(F.Sqrt(F.Divide(S.Pi, s)), F.Exp(F.Times(F.CN1D4, F.Sqr(a), sInverse)));
          }
        }
        return F.NIL;
      }
    }
    if (!g.isAST() || g.argSize() < 1 || g.argSize() > 2) {
      return F.NIL;
    }
    final IExpr u = ((IAST) g).last();
    final IExpr a = engine.evaluate(F.Divide(u, x));
    if (a.isFree(x)) {
      if (g.isAST(S.ExpIntegralE, 3) && g.first().isOne()) {
        conditions.append(a);
        conditions.append(engine.evaluate(F.Plus(s, a)));
        return F.Times(sInverse, F.Log(F.Plus(F.C1, F.Divide(s, a))));
      }
      if (g.isAST(S.ExpIntegralEi, 2)) {
        final IExpr b = engine.evaluate(F.Negate(a));
        conditions.append(b);
        conditions.append(engine.evaluate(F.Plus(s, b)));
        return F.Times(F.CN1, sInverse, F.Log(F.Plus(F.C1, F.Divide(s, b))));
      }
      if (g.isAST(S.SinIntegral, 2)) {
        conditions.append(s);
        return F.Times(sInverse, F.ArcTan(F.Divide(a, s)));
      }
      if (g.isAST(S.CosIntegral, 2)) {
        conditions.append(a);
        conditions.append(s);
        return F.Times(F.CN1D2, sInverse, F.Log(F.Plus(F.C1, F.Divide(F.Sqr(s), F.Sqr(a)))));
      }
      if (g.isAST(S.BesselI, 3) && g.first().isZero()) {
        conditions.append(engine.evaluate(F.Subtract(s, F.Abs(a))));
        return F.Power(F.Subtract(F.Sqr(s), F.Sqr(a)), F.CN1D2);
      }
      return F.NIL;
    }
    final IExpr r = engine.evaluate(F.Divide(u, F.Sqrt(x)));
    if (r.isFree(x)) {
      final IExpr decay = F.Times(F.C1D4, F.Sqr(r), sInverse);
      if (g.isSin()) {
        conditions.append(s);
        return F.Times(F.C1D2, r, F.Sqrt(S.Pi), F.Power(s, F.QQ(-3, 2)), F.Exp(F.Negate(decay)));
      }
      if ((g.isAST(S.BesselJ, 3) || g.isAST(S.BesselI, 3)) && g.first().isZero()) {
        conditions.append(s);
        return F.Times(sInverse, F.Exp(g.isAST(S.BesselJ) ? F.Negate(decay) : decay));
      }
      return F.NIL;
    }
    final IExpr q = engine.evaluate(F.Times(u, F.Sqrt(x)));
    if (q.isFree(x) && g.isAST(S.Erfc, 2)) {
      conditions.append(q);
      conditions.append(s);
      return F.Times(sInverse, F.Exp(F.Times(F.CN2, q, F.Sqrt(s))));
    }
    return F.NIL;
  }

  /**
   * <code>Integrate(E^(-s*x)*g(x), {x,0,Infinity})</code> and, by <code>u == x^2</code>,
   * <code>Integrate(x*E^(-s*x^2)*g(x^2), {x,0,Infinity})</code> for a function <code>g</code> of
   * {@link #laplaceTransform(IExpr, IExpr, IExpr, IASTAppendable, EvalEngine)}.
   */
  private @AllowNIL IExpr laplaceIntegral() {
    if (!lower.isZero() || !upper.isInfinity() || !f.isTimes()) {
      return F.NIL;
    }
    IExpr s = F.NIL;
    IASTAppendable constant = F.TimesAlloc(3);
    IASTAppendable rest = F.TimesAlloc(3);
    boolean square = false;
    for (IExpr factor : (IAST) f) {
      if (factor.isFree(x)) {
        constant.append(factor);
      } else if (factor.isExp()) {
        if (s.isPresent()) {
          return F.NIL;
        }
        s = eval(F.Divide(factor.exponent(), F.Negate(x)));
        if (!s.isFree(x)) {
          s = eval(F.Divide(s, x));
          square = true;
        }
        if (!s.isFree(x)) {
          return F.NIL;
        }
      } else {
        rest.append(factor);
      }
    }
    if (s.isNIL() || rest.argSize() == 0) {
      return F.NIL;
    }
    IExpr g = eval(rest.oneIdentity1());
    if (square) {
      // x dx == du/2
      final ISymbol u = F.Dummy("u");
      g = eval(F.PowerExpand(F.subst(F.Divide(g, x), x, F.Sqrt(u))));
      g = F.subst(g, u, x);
      constant.append(F.C1D2);
    }
    final IASTAppendable conditions = F.ListAlloc(3);
    final IExpr transform = laplaceTransform(g, x, s, conditions, engine);
    if (transform.isNIL() || !conditions.forAll(this::isPositive)) {
      return F.NIL;
    }
    final IExpr value = engine.evalQuiet(F.Times(constant, transform));
    return value.isSpecialsFree() ? value : F.NIL;
  }

  // ------------------------------------------------------------------------ Frullani integrals

  /**
   * <code>Integrate((g(a*x)-g(b*x))/x, {x,0,Infinity}) == (g(0)-g(Infinity))*Log(b/a)</code>, and
   * sums <code>Sum(c_j*g_j(x))/x</code> of <code>E^(-a*x)</code>, <code>Cos(a*x)</code>,
   * <code>E^(-a*x^2)</code>, <code>1/(1+a*x)</code> and <code>1/(1+a*x^2)</code> with
   * <code>Sum(c_j) == 0</code>, from the constant terms of their Mellin transforms.
   */
  private @AllowNIL IExpr frullani() {
    if (!lower.isZero() || !upper.isInfinity()) {
      return F.NIL;
    }
    IExpr numerator = eval(F.Expand(F.Times(x, f)));
    if (numerator.isPlus() && !numerator.isFree(e -> e.isPower() && e.base().isPlus()
        && e.exponent().isMinusOne() && !e.isFree(x), true)) {
      // x/(1+x) == 1-1/(1+x)
      IASTAppendable apart = F.PlusAlloc(numerator.argSize());
      ((IAST) numerator).forEach(term -> {
        apart.append(term.isNumericFunction(e -> e.equals(x) ? "" : null)
            && term.isFree(e -> e.isAST1() || e.isExp(), true) ? F.Apart(term, x) : term);
      });
      numerator = eval(apart);
    }
    if (!numerator.isPlus()) {
      return F.NIL;
    }
    final IAST terms = (IAST) numerator;
    IASTAppendable coefficients = F.PlusAlloc(terms.argSize());
    IASTAppendable constants = F.PlusAlloc(terms.argSize());
    boolean known = true;
    for (IExpr term : terms) {
      IASTAppendable c = F.TimesAlloc(2);
      IExpr g = F.NIL;
      for (IExpr factor : factors(term)) {
        if (factor.isFree(x)) {
          c.append(factor);
        } else if (g.isNIL()) {
          g = factor;
        } else {
          known = false;
        }
      }
      final IExpr constant = known && g.isPresent() ? mellinConstant(g) : F.NIL;
      if (constant.isNIL()) {
        known = false;
        break;
      }
      coefficients.append(c);
      constants.append(F.Times(c, constant));
    }
    if (known) {
      if (!eval(F.Together(coefficients)).isZero()) {
        return F.NIL;
      }
      return eval(F.Expand(constants));
    }
    if (terms.argSize() != 2) {
      return F.NIL;
    }
    return frullaniOfTwoTerms(terms.arg1(), terms.arg2());
  }

  /**
   * The constant <code>m</code> of the Mellin transform <code>1/s+m+O(s)</code> of <code>g</code>.
   */
  private @AllowNIL IExpr mellinConstant(IExpr g) {
    if (g.isExp() || g.isCos()) {
      final IExpr u = g.isExp() ? eval(F.Negate(g.exponent())) : g.first();
      IExpr a = eval(F.Divide(u, x));
      if (a.isFree(x) && isPositive(a)) {
        return F.Subtract(F.Negate(S.EulerGamma), F.Log(a));
      }
      a = eval(F.Divide(a, x));
      if (g.isExp() && a.isFree(x) && isPositive(a)) {
        return F.Times(F.CN1D2, F.Plus(S.EulerGamma, F.Log(a)));
      }
      return F.NIL;
    }
    if (g.isPower() && g.exponent().isMinusOne() && g.base().isPlus()) {
      PowerForm form = new PowerForm();
      if (form.multiply(g.base(), F.C1) && form.binomials.size() == 1 && form.p.isZero()) {
        final Binomial b = form.binomials.get(0);
        if (b.a.isOne() && isPositive(b.b)) {
          return F.Times(F.CN1, F.Power(b.n, F.CN1), F.Log(b.b));
        }
      }
    }
    return F.NIL;
  }

  private @AllowNIL IExpr frullaniOfTwoTerms(IExpr t1, IExpr t2) {
    // the factors of x in the arguments
    final IExpr a = scaleOf(t1);
    final IExpr b = scaleOf(t2);
    if (a.isNIL() || b.isNIL() || a.equals(b) || !isPositive(a) || !isPositive(b)) {
      return F.NIL;
    }
    // t2(x) == -t1(b/a*x)
    final IExpr scaled = F.subst(t1, x, F.Times(F.Divide(b, a), x));
    if (!eval(F.Plus(scaled, t2)).isZero()) {
      return F.NIL;
    }
    final IExpr atZero = engine.evalQuiet(F.Limit(t1, F.Rule(x, F.C0)));
    final IExpr atInfinity = engine.evalQuiet(F.Limit(t1, F.Rule(x, F.CInfinity)));
    if (!atZero.isNumericFunction(true) || !atInfinity.isNumericFunction(true)
        || !atZero.isSpecialsFree() || !atInfinity.isSpecialsFree()) {
      return F.NIL;
    }
    if (!converges(eval(F.Subtract(t1, atInfinity)))) {
      return F.NIL;
    }
    // a pole between the limits
    final IExpr unscaled = eval(F.subst(t1, x, F.Divide(x, a)));
    if (!new DefiniteIntegralFormulas(unscaled, x, lower, upper, engine)
        .isBounded(t -> F.num(t / (1.0 - t)))) {
      return F.NIL;
    }
    return eval(F.Times(F.Subtract(atZero, atInfinity), F.Log(F.Divide(b, a))));
  }

  /** <code>true</code> if the numbers <code>g(10^k)</code> decrease faster than a power. */
  private boolean converges(IExpr g) {
    final double near = magnitude(g, F.ZZ(100));
    final double far = magnitude(g, F.ZZ(10000));
    return Double.isFinite(near) && Double.isFinite(far) && (far == 0.0 || far * 2.0 < near);
  }

  /** The common factor <code>a</code> of the arguments <code>a*x</code> in <code>e</code>. */
  private @AllowNIL IExpr scaleOf(IExpr e) {
    final IExpr[] scale = {F.NIL};
    final boolean[] failed = {false};
    collectScale(e, scale, failed);
    return failed[0] ? F.NIL : scale[0];
  }

  private void collectScale(IExpr e, IExpr[] scale, boolean[] failed) {
    if (failed[0] || e.isFree(x)) {
      return;
    }
    if (e.isAST1() && !e.first().isFree(x)) {
      final IExpr a = eval(F.Divide(e.first(), x));
      if (a.isFree(x) && (scale[0].isNIL() || scale[0].equals(a))) {
        scale[0] = a;
        return;
      }
      failed[0] = true;
      return;
    }
    if (e.isPlus() || e.isTimes() || e.isPower() && e.exponent().isFree(x)) {
      ((IAST) e).forEach(arg -> collectScale(arg, scale, failed));
      return;
    }
    failed[0] = true;
  }

  // -------------------------------------------------------------------------- substitutions

  /**
   * <code>Integrate(g(Tanh(x)), {x,0,Infinity}) == Integrate(g(t)/(1-t^2), {t,0,1})</code>.
   */
  private @AllowNIL IExpr hyperbolicTangent() {
    if (!lower.isZero() || !upper.isInfinity() || f.isFree(S.Tanh, true)) {
      return F.NIL;
    }
    final IExpr tanh = F.Tanh(x);
    final ISymbol t = F.Dummy("t");
    final IExpr g = F.subst(f, tanh, t);
    if (!g.isFree(x)) {
      return F.NIL;
    }
    return innerIntegral(eval(F.Divide(g, F.Subtract(F.C1, F.Sqr(t)))), t, F.C0, F.C1);
  }

  private @AllowNIL IExpr evenIntegrand() {
    if (upper.isZero() || !(lower.isNegativeInfinity() && upper.isInfinity())
        && !eval(F.Plus(lower, upper)).isZero()) {
      return F.NIL;
    }
    if (!isPositive(upper) && !upper.isInfinity()
        || !eval(F.subst(f, x, F.Negate(x))).equals(f)) {
      return F.NIL;
    }
    if (f.isFree(e -> e.isExp() || e.isTrigFunction() || e.isLog(), true)) {
      // rational and algebraic functions are left to their own methods
      return F.NIL;
    }
    final IExpr half = innerIntegral(f, x, F.C0, upper);
    return half.isPresent() ? eval(F.Times(F.C2, half)) : F.NIL;
  }

  /**
   * A rational function of <code>Sin(x)</code> and <code>Cos(x)</code>, both in it, with rational
   * coefficients over a period: with <code>t == Tan(x/2)</code> a rational function over the real
   * line.
   */
  private @AllowNIL IExpr rationalOverPeriod() {
    if (!eval(F.Subtract(upper, lower)).equals(F.C2Pi) || f.isFree(S.Sin, true)
        || f.isFree(S.Cos, true)
        // there may be poles between the real axis and a path beside it
        || !lower.isRealResult() && !engine.evalTrue(F.Element(lower, S.Reals))) {
      return F.NIL;
    }
    final ISymbol t = F.Dummy("t");
    final IExpr divisor = F.Power(F.Plus(F.C1, F.Sqr(t)), F.CN1);
    final IExpr rational = F.subst(f, e -> {
      if (e.isSin() && e.first().equals(x)) {
        return F.Times(F.C2, t, divisor);
      }
      if (e.isCos() && e.first().equals(x)) {
        return F.Times(F.Subtract(F.C1, F.Sqr(t)), divisor);
      }
      return F.NIL;
    });
    if (!rational.isFree(x) || !rational.isNumericFunction(e -> e.equals(t) ? "" : null)) {
      return F.NIL;
    }
    final IExpr g = eval(F.Factor(F.Together(F.Times(F.C2, divisor, rational))));
    final IExpr[] parts = {eval(F.Numerator(g)), eval(F.Denominator(g))};
    if (!parts[0].isPolynomial(t) || !parts[1].isPolynomial(t)
        || eval(F.Subtract(F.Exponent(parts[1], t), F.Exponent(parts[0], t)))
            .toIntDefault(0) < 2) {
      // a pole at x == Pi
      return F.NIL;
    }
    // no pole on the real line
    if (!engine.evalQuiet(F.binaryAST2(S.CountRoots, parts[1], t)).isZero()) {
      return F.NIL;
    }
    final IExpr byQuadratics = sumOverQuadratics(g, t);
    if (byQuadratics.isPresent()) {
      return byQuadratics;
    }
    final IExpr value = innerIntegral(g, t, F.CNInfinity, F.CInfinity);
    return value.isPresent() ? eval(F.Together(value)) : F.NIL;
  }

  /**
   * The integral over the real line of a rational function without real poles, which decreases like
   * <code>1/t^2</code>, from its partial fractions with quadratic denominators: the principal value
   * of <code>(p+q*t)/(a+b*t+c*t^2)</code> is <code>(2*p*c-q*b)*Pi/(c*Sqrt(4*a*c-b^2))</code>.
   *
   * @return {@link F#NIL} if there are other partial fractions
   */
  private @AllowNIL IExpr sumOverQuadratics(IExpr g, IExpr t) {
    final IExpr apart = eval(F.Apart(g, t));
    final IAST terms = apart.isPlus() ? (IAST) apart : F.Plus(apart);
    final IASTAppendable sum = F.PlusAlloc(terms.argSize());
    for (IExpr term : terms) {
      final IExpr together = eval(F.Together(term));
      final IExpr numerator = eval(F.CoefficientList(F.Numerator(together), t));
      final IExpr denominator = eval(F.CoefficientList(F.Denominator(together), t));
      if (!numerator.isList() || !denominator.isList() || denominator.argSize() != 3
          || numerator.argSize() < 1 || numerator.argSize() > 2) {
        return F.NIL;
      }
      final IAST d = (IAST) denominator;
      final IExpr p = numerator.first();
      final IExpr q = numerator.argSize() == 2 ? numerator.second() : F.C0;
      final IExpr discriminant =
          eval(F.Subtract(F.Times(F.C4, d.arg1(), d.arg3()), F.Sqr(d.arg2())));
      if (!d.arg3().isPositive() || !discriminant.isPositive()) {
        return F.NIL;
      }
      sum.append(F.Times(F.Subtract(F.Times(F.C2, p, d.arg3()), F.Times(q, d.arg2())), S.Pi,
          F.Power(d.arg3(), F.CN1), F.Power(discriminant, F.CN1D2)));
    }
    return eval(F.Factor(sum));
  }

  // ----------------------------------------------------------------------- symmetric sums

  /** The value of <code>g</code> at <code>x == point</code> with 30 digits. */
  private IExpr numericValue(IExpr g, IExpr point) {
    return numericValue(F.subst(g, x, point));
  }

  private IExpr numericValue(IExpr e) {
    return numericValue(e, 30);
  }

  /** The value with these digits; the digits which the caller's results are printed with stay. */
  private IExpr numericValue(IExpr e, int digits) {
    final int significantFigures = engine.getSignificantFigures();
    try {
      return engine.evalQuiet(F.N(e, F.ZZ(digits)));
    } finally {
      engine.setSignificantFigures(significantFigures);
    }
  }

  private double magnitude(IExpr g, IExpr point) {
    final IExpr value = numericValue(g, point);
    return value.isNumber() ? ((INumber) value).evalfc().norm() : Double.NaN;
  }

  /**
   * The digits which an identity is tested with at sample points: a few sort out most functions,
   * many show the terms which are tiny compared with the others, like <code>E^(-100)*x</code>, a
   * short interval or one with limits like <code>10^400</code>.
   */
  private static final int[] IDENTITY_DIGITS = {30, 200};

  /**
   * <code>true</code> if the numbers <code>u+v</code> and <code>w</code> are equal up to the last
   * digits of the largest one of the three. The comparison is relative: all of them may be tiny.
   */
  private boolean isSum(IExpr u, IExpr v, IExpr w, int digits) {
    if (!u.isNumber() || !v.isNumber() || !w.isNumber()) {
      return false;
    }
    final IExpr difference = F.Abs(F.Subtract(F.Plus(u, v), w));
    final IExpr bound =
        F.Times(F.Power(F.C10, F.ZZ(10 - digits)), F.Max(F.Abs(u), F.Abs(v), F.Abs(w)));
    return engine.evalQuiet(F.LessEqual(difference, bound)).isTrue();
  }

  /** Points which divide an interval in no simple ratio. */
  private static final int[] SAMPLES = {137, 291, 389, 53, 467, 11};

  /**
   * <code>true</code> if the function has no pole between the limits: a value which grows without
   * bound where a sampled function changes its sign or has a peak. The map gives the point of a
   * number between <code>0</code> and <code>1</code>.
   */
  private boolean isBounded(java.util.function.DoubleFunction<IExpr> map) {
    final int count = 160;
    final IExpr[] values = new IExpr[count];
    final double[] size = new double[count];
    for (int i = 0; i < count; i++) {
      final IExpr value =
          engine.evalQuiet(F.N(F.subst(f, x, map.apply((i + 0.4142135623) / count))));
      if (!value.isNumber()) {
        return false;
      }
      values[i] = value;
      size[i] = ((INumber) value).evalfc().norm();
      if (!Double.isFinite(size[i])) {
        return false;
      }
    }
    for (int i = 1; i < count - 1; i++) {
      if (size[i] < size[i - 1] || size[i] < size[i + 1] || size[i] == 0.0) {
        continue;
      }
      // a peak: narrow it down
      double a = (i - 1 + 0.4142135623) / count;
      double b = (i + 1 + 0.4142135623) / count;
      double peak = size[i];
      for (int step = 0; step < 40; step++) {
        final double m1 = a + 0.382 * (b - a);
        final double m2 = a + 0.618 * (b - a);
        final double v1 = machineMagnitude(map.apply(m1));
        final double v2 = machineMagnitude(map.apply(m2));
        if (!Double.isFinite(v1) || !Double.isFinite(v2)) {
          return false;
        }
        peak = Math.max(peak, Math.max(v1, v2));
        // relative to the values around it: all of them may be tiny
        if (peak > 1.0e5 * size[i]) {
          return false;
        }
        if (v1 > v2) {
          b = m2;
        } else {
          a = m1;
        }
      }
    }
    return true;
  }

  private double machineMagnitude(IExpr point) {
    final IExpr value = engine.evalQuiet(F.N(F.subst(f, x, point)));
    return value.isNumber() ? ((INumber) value).evalfc().norm() : Double.NaN;
  }

  /** <code>true</code> if <code>f</code> grows more slowly than <code>1/w</code> next to a limit. */
  private boolean isIntegrableAt(IExpr limit, boolean above) {
    final IExpr w1 = F.QQ(1, 100000000L);
    final IExpr w2 = F.Sqr(w1);
    final double near = magnitude(f, eval(above ? F.Plus(limit, w1) : F.Subtract(limit, w1)));
    final double nearer = magnitude(f, eval(above ? F.Plus(limit, w2) : F.Subtract(limit, w2)));
    return Double.isFinite(near) && Double.isFinite(nearer)
        && (nearer <= 1.0e3 || nearer * 1.0e-8 < near * 0.5);
  }

  /**
   * <code>Integrate(f(x), {x,a,b}) == (b-a)*f((a+b)/2)</code> if <code>f(x)+f(a+b-x)</code> is
   * constant, like for <code>1/(1+Tan(x)^r)</code> over <code>{0, Pi/2}</code>; and
   * <code>Integrate(x*h(x)) == (a+b)/2*Integrate(h(x))</code> if <code>h(x) == h(a+b-x)</code>.
   */
  private @AllowNIL IExpr constantReflectedSum() {
    if (!lower.isNumericFunction(true) || !upper.isNumericFunction(true)
        || lower.isDirectedInfinity() || upper.isDirectedInfinity()
        || !f.isNumericFunction(e -> e.equals(x) ? "" : null)
        || f.isPolynomial(x)) {
      return F.NIL;
    }
    final IExpr width = eval(F.Subtract(upper, lower));
    if (!isPositive(width)) {
      return F.NIL;
    }
    final IExpr sum = eval(F.Plus(lower, upper));
    final IExpr middle = eval(F.Times(F.C1D2, sum));
    IExpr value = engine.evalQuiet(F.subst(f, x, middle));
    if (!value.isSpecialsFree()) {
      // 1/(1+E^(1/x)) isn't defined in the middle: the sum of two other values
      final IExpr point = eval(F.Plus(lower, F.Times(F.C1D4, width)));
      value = TimeLimits.evaluateOrNil(
          F.Quiet(F.Simplify(F.Times(F.C1D2,
              F.Plus(F.subst(f, x, point), F.subst(f, x, F.Subtract(sum, point)))))),
          MachineProfile.millis(500));
      if (!value.isNumericFunction(true)) {
        return F.NIL;
      }
    }
    if (value.isSpecialsFree() && isReflected(f, F.Times(F.C2, value), sum, width, false)) {
      if (!isIntegrableAt(lower, true) || !isIntegrableAt(upper, false)
          || !isBounded(t -> F.Plus(lower, F.Times(F.num(t), width)))) {
        return F.NIL;
      }
      return eval(F.Times(width, value));
    }
    if (f.isTimes() && ((IAST) f).contains(x) && !middle.isZero()) {
      final IExpr h = eval(F.Divide(f, x));
      if (h.isFree(x) || !isReflected(h, F.C0, sum, width, true)) {
        return F.NIL;
      }
      final IExpr integral = innerIntegral(h, x, lower, upper);
      return integral.isPresent() ? eval(F.Times(middle, integral)) : F.NIL;
    }
    return F.NIL;
  }

  /**
   * Test <code>g(x)+g(a+b-x) == constant</code>, or <code>g(x) == g(a+b-x)</code>, at points of the
   * interval.
   */
  private boolean isReflected(IExpr g, IExpr constant, IExpr sum, IExpr width,
      boolean symmetric) {
    for (int digits : IDENTITY_DIGITS) {
      final IExpr target = symmetric ? F.C0 : numericValue(constant, digits);
      for (int sample : SAMPLES) {
        engine.checkTimeLimit();
        final IExpr point = F.Plus(lower, F.Times(F.QQ(sample, 997), width));
        final IExpr u = numericValue(F.subst(g, x, point), digits);
        if (!u.isNumber()) {
          return false;
        }
        final IExpr v = numericValue(F.subst(g, x, F.Subtract(sum, point)), digits);
        if (!isSum(u, symmetric ? v.negate() : v, target, digits)) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * <code>Integrate(f(x), {x,0,Infinity}) == Pi*f(1)</code> if
   * <code>f(x)+f(1/x)/x^2 == 4*f(1)/(1+x^2)</code>, like for <code>1/((1+x^2)*(1+x^r))</code> with
   * every real <code>r</code>.
   */
  private @AllowNIL IExpr constantInvertedSum() {
    if (!lower.isZero() || !upper.isInfinity()) {
      return F.NIL;
    }
    final IExpr value = engine.evalQuiet(F.subst(f, x, F.C1));
    if (!value.isSpecialsFree() || !value.isNumericFunction(true)) {
      return F.NIL;
    }
    // the exponents and other real parameters
    final IAST parameters = new VariablesSet(f).getVarList();
    final IASTAppendable rules = F.ListAlloc(parameters.argSize());
    for (IExpr parameter : parameters) {
      if (parameter.isFree(x)) {
        if (!parameter.isSymbol() || !engine.evalTrue(F.Element(parameter, S.Reals))) {
          return F.NIL;
        }
        rules.append(parameter);
      }
    }
    for (int k = 0; k < (rules.isEmpty() ? 1 : 3); k++) {
      final int index = k;
      final IAST sampleRules =
          rules.map(p -> F.Rule(p, F.QQ(new int[] {-7, 3, 11}[index], 5)));
      final IExpr g = rules.isEmpty() ? f : F.subst(f, sampleRules);
      if (!g.isNumericFunction(e -> e.equals(x) ? "" : null)) {
        return F.NIL;
      }
      for (int digits : IDENTITY_DIGITS) {
        for (int sample : SAMPLES) {
          engine.checkTimeLimit();
          final IExpr point = F.QQ(sample, 97);
          final IExpr u = numericValue(F.subst(g, x, point), digits);
          final IExpr v = numericValue(
              F.Divide(F.subst(g, x, point.inverse()), F.Sqr(point)), digits);
          final IExpr target = numericValue(
              F.Divide(F.Times(F.C4, value), F.Plus(F.C1, F.Sqr(point))), digits);
          if (!isSum(u, v, target, digits)) {
            return F.NIL;
          }
        }
      }
      final DefiniteIntegralFormulas sampled =
          new DefiniteIntegralFormulas(g, x, lower, upper, engine);
      final IExpr far = F.ZZ(100000000L);
      final double atFar = sampled.magnitude(F.Times(x, g), far);
      final double atFarther = sampled.magnitude(F.Times(x, g), F.Sqr(far));
      if (!Double.isFinite(atFar) || !Double.isFinite(atFarther)
          || atFarther != 0.0 && atFarther * 2.0 > atFar
          || !sampled.isIntegrableAt(F.C0, true)
          || !sampled.isBounded(t -> F.num(t / (1.0 - t)))) {
        return F.NIL;
      }
    }
    return eval(F.Times(S.Pi, value));
  }
}
