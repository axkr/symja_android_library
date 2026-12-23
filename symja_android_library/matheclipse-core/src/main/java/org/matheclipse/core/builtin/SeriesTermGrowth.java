package org.matheclipse.core.builtin;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The growth of the term of a series, which decides whether the series converges: a product of
 * powers of polynomials, exponentials, logarithms, factorials and binomials of <code>n</code>
 * behaves for large <code>n</code> as a constant times
 *
 * <pre>
 * n^(k*n) * r^n * n^s * Log(n)^l * Log(Log(n))^m
 * </pre>
 *
 * The factors <code>Gamma(a*n+b)</code> are replaced by Stirling's formula.
 */
final class SeriesTermGrowth {

  private final EvalEngine engine;
  private final ISymbol n;

  /** The number <code>k</code>. */
  private IExpr factorialRate = F.C0;
  /** The numeric factor of <code>r</code>. */
  private IExpr ratio = F.C1;
  /** The factor <code>base^ratioPower</code> of <code>r</code> which contains a parameter. */
  private IExpr ratioBase = F.NIL;
  private IExpr ratioPower = F.C0;
  /** The exponent <code>s</code>. */
  private IExpr power = F.C0;
  /** The exponent <code>l</code>. */
  private IExpr logPower = F.C0;
  /** The exponent <code>m</code>. */
  private IExpr logLogPower = F.C0;
  /** The product of the factors with a parameter which are free of <code>n</code>. */
  private IExpr parameter = F.C1;

  /** The divisors of the term whose leading coefficient has a parameter. */
  private final List<IExpr> parametricDivisors = new ArrayList<IExpr>();
  /** Is there a factor which is only known to be bounded, as <code>Sin(n)</code>? */
  private boolean bounded = false;
  /** The slope <code>a</code> if the only such factor is <code>Sin(a*n+b)</code> or a cosine. */
  private IExpr waveNumber = F.NIL;
  /** Is there a factor which is 0 for every large <code>n</code>, as <code>Pochhammer(-2,n)</code>? */
  private boolean terminates = false;

  private SeriesTermGrowth(ISymbol n, EvalEngine engine) {
    this.n = n;
    this.engine = engine;
  }

  /**
   * Does the series of <code>f</code> over <code>n</code> converge?
   *
   * @return <code>True</code>, <code>False</code>, a condition on the parameter of a power series
   *         or of an exponent, or {@link F#NIL} if the growth of <code>f</code> isn't known
   */
  static @AllowNIL IExpr convergence(IExpr f, ISymbol n, EvalEngine engine) {
    IExpr result = productConvergence(f, n, engine);
    if (result.isPresent()) {
      return result;
    }
    if (!f.isPlus() && f.isFree(IExpr::isPlus, false)) {
      return F.NIL;
    }
    IExpr together = engine.evalQuiet(F.Together(f));
    result = productConvergence(together, n, engine);
    if (result.isPresent()) {
      return result;
    }
    IExpr expanded = engine.evalQuiet(F.Expand(f));
    return expanded.isPlus() ? sumConvergence((IAST) expanded, n, engine) : F.NIL;
  }

  private static @AllowNIL IExpr productConvergence(IExpr f, ISymbol n, EvalEngine engine) {
    SeriesTermGrowth growth = new SeriesTermGrowth(n, engine);
    if (!growth.multiply(f, F.C1)) {
      return F.NIL;
    }
    return growth.withDivisorConditions(f, growth.decide());
  }

  /**
   * The condition under which the series of <code>f</code> converges, if <code>converges</code> is
   * the one for divisors whose leading coefficients aren't 0: <code>c!=0</code> for
   * <code>1/(c*n^3+2)</code>, and <code>True</code> for <code>1/(c*n^3+n^2)</code>. A divisor of a
   * lower degree makes the terms larger, so the series doesn't converge for more values of the
   * other parameters then.
   */
  private @AllowNIL IExpr withDivisorConditions(IExpr f, IExpr converges) {
    if (parametricDivisors.isEmpty() || converges.isNIL() || converges.isFalse()) {
      return converges;
    }
    final IASTAppendable conditions = F.ast(S.And, parametricDivisors.size());
    for (IExpr divisor : parametricDivisors) {
      final IExpr degree = degree(divisor);
      final IExpr coefficient = engine.evalQuiet(F.Coefficient(divisor, n, degree));
      final IExpr rest = engine
          .evalQuiet(F.Expand(F.Subtract(divisor, F.Times(coefficient, F.Power(n, degree)))));
      if (!canVanish(coefficient)) {
        conditions.append(converges);
        continue;
      }
      final IExpr unequal = F.And(F.Unequal(coefficient, F.C0), converges);
      if (rest.isZero()) {
        conditions.append(unequal);
        continue;
      }
      final IExpr otherwise =
          convergence(engine.evalQuiet(F.subst(f, divisor, rest)), n, engine);
      if (otherwise.equals(converges)) {
        conditions.append(converges);
      } else {
        conditions.append(otherwise.isPresent() ? F.Or(unequal, otherwise) : unequal);
      }
    }
    return engine.evaluate(conditions);
  }

  /** Can a factor with a parameter be 0? It can't, if it is <code>1/a</code> or <code>E^a</code>. */
  private static boolean canVanish(IExpr factor) {
    if (factor.isTimes()) {
      return ((IAST) factor).exists(x -> canVanish(x));
    }
    if (factor.isPower()) {
      return !factor.exponent().isNegativeResult() && canVanish(factor.base());
    }
    return !factor.isNumericFunction(true);
  }

  /**
   * A sum of convergent series converges, and one with a single divergent series diverges. If only
   * one series needs a condition, it is the condition for the sum.
   */
  private static @AllowNIL IExpr sumConvergence(IAST sum, ISymbol n, EvalEngine engine) {
    int divergent = 0;
    int vanishing = 0;
    int constant = 0;
    IExpr condition = F.NIL;
    for (IExpr term : sum) {
      SeriesTermGrowth growth = new SeriesTermGrowth(n, engine);
      if (!growth.multiply(term, F.C1)) {
        return F.NIL;
      }
      IExpr converges = growth.withDivisorConditions(term, growth.decide());
      if (converges.isTrue() || growth.vanishes()) {
        vanishing++;
      } else if (converges.isFalse() && !growth.bounded) {
        constant++;
      }
      if (converges.isFalse()) {
        divergent++;
      } else if (!converges.isTrue()) {
        if (converges.isNIL() || condition.isPresent()) {
          return F.NIL;
        }
        condition = converges;
      }
    }
    if (condition.isPresent()) {
      return divergent == 0 ? condition : F.NIL;
    }
    if (constant == 1 && vanishing == sum.argSize() - 1) {
      // the terms of the series don't tend to 0
      return S.False;
    }
    if (divergent > 1) {
      return F.NIL;
    }
    return F.booleSymbol(divergent == 0);
  }

  /**
   * Multiply the term by <code>factor^exponent</code>.
   *
   * @param exponent a real number, or an expression with a parameter
   * @return <code>false</code> if the growth of the factor isn't known
   */
  private boolean multiply(IExpr factor, IExpr exponent) {
    if (factor.isFree(n)) {
      if (exponent.isPositive()) {
        for (IExpr x : factor.isTimes() ? (IAST) factor : F.Times(factor)) {
          if (canVanish(x)) {
            parameter = engine.evaluate(F.Times(parameter, x));
          }
        }
      }
      return !factor.isZero() && !factor.isDirectedInfinity() && !factor.isIndeterminate();
    }
    if (factor.isTimes()) {
      return ((IAST) factor).forAll(x -> multiply(x, exponent));
    }
    if (factor.isPower()) {
      return multiplyPower(factor.base(), factor.exponent(), exponent);
    }
    if (factor.isAST(S.Factorial, 2)) {
      return multiplyGamma(F.Plus(factor.first(), F.C1), exponent);
    }
    if (factor.isAST(S.Gamma, 2)) {
      return multiplyGamma(factor.first(), exponent);
    }
    if (factor.isAST(S.Pochhammer, 3)) {
      IExpr x = factor.first();
      if (isNonPositiveInteger(x)) {
        return multiplyVanishing(factor.second(), exponent);
      }
      return multiplyGamma(F.Plus(x, factor.second()), exponent)
          && multiplyGamma(x, F.Negate(exponent));
    }
    if (factor.isAST(S.Binomial, 3)) {
      IExpr upper = factor.first();
      IExpr lower = factor.second();
      if (upper.isInteger() && !upper.isNegative()) {
        return multiplyVanishing(lower, exponent);
      }
      return multiplyGamma(F.Plus(upper, F.C1), exponent)
          && multiplyGamma(F.Plus(lower, F.C1), F.Negate(exponent))
          && multiplyGamma(F.Plus(F.Subtract(upper, lower), F.C1), F.Negate(exponent));
    }
    if (factor.isAST1() && isIdentityAtZero(factor.head()) && multiplySmall(factor.first(), exponent)) {
      return true;
    }
    if (factor.isSin() || factor.isCos()) {
      IExpr[] line = exponent.isOne() && !bounded ? line(factor.first()) : null;
      waveNumber = line == null ? F.NIL : line[0];
      bounded = true;
      return exponent.isPositive() && isRealPolynomial(factor.first());
    }
    if (factor.isLog() && multiplySmall(F.Subtract(factor.first(), F.C1), exponent)) {
      return true;
    }
    if (factor.isLog() && factor.first().isLog()) {
      IExpr[] leading = leadingTerm(factor.first().first());
      if (leading == null || !leading[1].isPositive()) {
        return false;
      }
      logLogPower = add(logLogPower, exponent);
      return true;
    }
    if (factor.isLog() || factor.isAST(S.HarmonicNumber, 2)) {
      IExpr[] leading = leadingTerm(factor.first());
      if (leading == null || !leading[1].isPositive()) {
        return false;
      }
      logPower = add(logPower, exponent);
      return true;
    }
    // only the degree matters here, also with a parameter in the leading coefficient
    IExpr degree = degree(factor);
    if (degree.isNIL()) {
      return false;
    }
    if (exponent.isNegative() && leadingTerm(factor) == null) {
      parametricDivisors.add(factor);
    }
    power = add(power, F.Times(degree, exponent));
    return true;
  }

  private static boolean isNonPositiveInteger(IExpr x) {
    return x.isInteger() && !x.isPositive();
  }

  /**
   * Multiply the term by the power of a factor which is 0 as soon as <code>index</code> is large.
   */
  private boolean multiplyVanishing(IExpr index, IExpr exponent) {
    IExpr[] line = line(index);
    terminates = true;
    return exponent.isPositive() && line != null && line[0].isReal() && line[0].isPositive();
  }

  /** Is <code>f(x)/x</code> 1 in the limit for <code>x -&gt; 0</code>? */
  private static boolean isIdentityAtZero(IExpr f) {
    return f == S.Sin || f == S.Tan || f == S.ArcSin || f == S.ArcTan || f == S.Sinh
        || f == S.Tanh || f == S.ArcSinh || f == S.ArcTanh;
  }

  /**
   * Multiply the term by <code>x^exponent</code> if <code>x</code> tends to 0, otherwise return
   * <code>false</code> and leave the term as it is.
   */
  private boolean multiplySmall(IExpr x, IExpr exponent) {
    IExpr together = engine.evalQuiet(F.Together(x));
    SeriesTermGrowth growth = new SeriesTermGrowth(n, engine);
    return !together.isFree(n) && growth.multiply(together, F.C1) && growth.vanishes()
        && multiply(together, exponent);
  }

  /** Is it known that the term tends to 0? */
  private boolean vanishes() {
    if (bounded || terminates || ratioBase.isPresent() || !factorialRate.isReal() || !power.isReal()) {
      return false;
    }
    if (!factorialRate.isZero()) {
      return factorialRate.isNegative();
    }
    int size = compareToOne(engine.evaluate(F.Abs(ratio)));
    return size == 0 ? tendsToZero() : size == -1;
  }

  /** Multiply the term by <code>(base^x)^exponent</code>. */
  private boolean multiplyPower(IExpr base, IExpr x, IExpr exponent) {
    if (x.isFree(n)) {
      return multiply(base, engine.evaluate(F.Times(x, exponent)));
    }
    IExpr[] line = line(x);
    if (line == null || !exponent.isReal()) {
      return false;
    }
    IExpr slope = engine.evaluate(F.Times(line[0], exponent));
    if (base.isFree(n)) {
      if (base.isTimes() && exponent.isInteger() && line[0].isInteger()) {
        return ((IAST) base).forAll(b -> multiplyGeometric(b, slope, exponent));
      }
      return multiplyGeometric(base, slope, exponent);
    }
    if (!base.isPolynomial(F.list(n))) {
      // (p/q)^x = p^x*q^(-x) for polynomials which are positive for large n
      IExpr together = engine.evalQuiet(F.Together(base));
      IExpr numerator = engine.evaluate(F.Numerator(together));
      IExpr denominator = engine.evaluate(F.Denominator(together));
      return isPositiveQuotient(numerator, denominator) && multiplyPower(numerator, x, exponent)
          && multiplyPower(denominator, engine.evaluate(F.Negate(x)), exponent);
    }
    // (c*n^d + ...)^(a*n+b)
    IExpr[] leading = leadingTerm(base);
    if (leading == null || !leading[1].isPositive() || !line[0].isReal()) {
      return false;
    }
    factorialRate = add(factorialRate, F.Times(leading[0], slope));
    ratio = engine.evaluate(F.Times(ratio, F.Power(leading[1], slope)));
    power = add(power, F.Times(leading[0], line[1], exponent));
    return true;
  }

  /** Are both polynomials, at least one of them not constant, positive for large <code>n</code>? */
  private boolean isPositiveQuotient(IExpr numerator, IExpr denominator) {
    if (denominator.isFree(n)) {
      return false;
    }
    IExpr[] lower = leadingTerm(denominator);
    if (lower == null || !lower[1].isPositive()) {
      return false;
    }
    if (numerator.isFree(n)) {
      return numerator.isPositive();
    }
    IExpr[] upper = leadingTerm(numerator);
    return upper != null && upper[1].isPositive();
  }

  /** Multiply the term by <code>base^(slope*n)</code>. */
  private boolean multiplyGeometric(IExpr base, IExpr slope, IExpr exponent) {
    if (base.isZero() || !(base.isPositive() || exponent.isInteger())) {
      // (b^n)^(1/2) is only the power (b^(1/2))^n of a positive b
      return false;
    }
    if (base.isNumericFunction(true)) {
      if (!slope.isNumericFunction(true)) {
        return base.isPositive() && multiplyRatioBase(engine.evaluate(F.Power(base, slope)), F.C1);
      }
      ratio = engine.evaluate(F.Times(ratio, F.Power(base, slope)));
      return true;
    }
    return slope.isReal() && multiplyRatioBase(base, slope);
  }

  /** Multiply the term by <code>base^(slope*n)</code> for a <code>base</code> with a parameter. */
  private boolean multiplyRatioBase(IExpr base, IExpr slope) {
    if (ratioBase.isPresent() && !ratioBase.equals(base)) {
      if (!slope.equals(ratioPower) || !slope.isInteger()) {
        return false;
      }
      ratioBase = engine.evaluate(F.Times(ratioBase, base));
      return true;
    }
    ratioBase = base;
    ratioPower = add(ratioPower, slope);
    return true;
  }

  /**
   * Multiply the term by <code>Gamma(x)^exponent</code>: <code>Gamma(a*n+b)</code> grows as
   * <code>n^(a*n) * (a/E)^(a*n) * n^(b-1/2)</code>.
   */
  private boolean multiplyGamma(IExpr argument, IExpr exponent) {
    IExpr x = engine.evaluate(argument);
    if (x.isFree(n)) {
      return !isNonPositiveInteger(x);
    }
    IExpr[] line = line(x);
    if (line == null || !line[0].isReal() || !line[0].isPositive() || !exponent.isFree(n)) {
      return false;
    }
    IExpr slope = engine.evaluate(F.Times(line[0], exponent));
    if (!slope.isReal()) {
      return false;
    }
    factorialRate = add(factorialRate, slope);
    ratio = engine
        .evaluate(F.Times(ratio, F.Power(line[0], slope), F.Exp(F.Negate(slope))));
    power = add(power, F.Times(F.Subtract(line[1], F.C1D2), exponent));
    return true;
  }

  /** The numbers <code>{a, b}</code> of <code>x = a*n+b</code>, or <code>null</code>. */
  private IExpr[] line(IExpr x) {
    IExpr slope = engine.evalQuiet(F.D(x, n));
    if (!slope.isFree(n) || slope.isZero()) {
      return null;
    }
    IExpr constant = engine.evalQuiet(F.Expand(F.Subtract(x, F.Times(slope, n))));
    return constant.isFree(n) ? new IExpr[] {slope, constant} : null;
  }

  /**
   * The degree of a polynomial in <code>n</code> which isn't constant, otherwise {@link F#NIL}. A
   * leading coefficient with a parameter is assumed not to be 0.
   */
  private @AllowNIL IExpr degree(IExpr polynomial) {
    if (!polynomial.isPolynomial(F.list(n))) {
      return F.NIL;
    }
    IExpr degree = engine.evalQuiet(F.Exponent(polynomial, n));
    if (!degree.isInteger() || !degree.isPositive()) {
      return F.NIL;
    }
    IExpr coefficient = engine.evalQuiet(F.Together(F.Coefficient(polynomial, n, degree)));
    return coefficient.isZero() ? F.NIL : degree;
  }

  /**
   * The degree and the leading coefficient of a polynomial in <code>n</code> which isn't constant
   * and has a number for its leading coefficient, otherwise <code>null</code>.
   */
  private IExpr[] leadingTerm(IExpr polynomial) {
    IExpr degree = degree(polynomial);
    if (degree.isNIL()) {
      return null;
    }
    IExpr coefficient = engine.evalQuiet(F.Coefficient(polynomial, n, degree));
    return coefficient.isNumericFunction(true) && !coefficient.isZero()
        ? new IExpr[] {degree, coefficient}
        : null;
  }

  /** Is <code>x</code> a polynomial in <code>n</code> with real numbers as coefficients? */
  private boolean isRealPolynomial(IExpr x) {
    if (!x.isPolynomial(F.list(n))) {
      return false;
    }
    IExpr coefficients = engine.evalQuiet(F.CoefficientList(x, n));
    return coefficients.isList()
        && ((IAST) coefficients).forAll(c -> c.isNumericFunction(true) && c.isRealResult());
  }

  private IExpr add(IExpr x, IExpr y) {
    return engine.evaluate(F.Expand(F.Plus(x, y)));
  }

  private @AllowNIL IExpr decide() {
    if (terminates) {
      return S.True;
    }
    if (!factorialRate.isReal() || !logPower.isReal() || !logLogPower.isReal()) {
      return F.NIL;
    }
    final boolean parametric = ratioBase.isPresent() && !ratioPower.isZero();
    if (bounded && (parametric || !power.isReal())) {
      return F.NIL;
    }
    if (!factorialRate.isZero()) {
      if (factorialRate.isNegative()) {
        return S.True;
      }
      if (parametric) {
        // the series converges at its centre only
        return ratioPower.isPositive() ? compareBase(S.Equal, F.C0) : F.NIL;
      }
      return bounded ? F.NIL : S.False;
    }
    if (parametric) {
      return radiusOfConvergence();
    }
    int size = compareToOne(engine.evaluate(F.Abs(ratio)));
    if (size == UNDECIDED) {
      return F.NIL;
    }
    if (bounded) {
      return size < 0 || (size == 0 && (convergesAbsolutely() || isDampedWave())) ? S.True : F.NIL;
    }
    if (size != 0) {
      return size < 0 ? S.True : diverges();
    }
    final boolean oscillates = compareToOne(ratio) != 0;
    if (!power.isReal()) {
      if (oscillates || !logPower.isZero() || !logLogPower.isZero()) {
        return F.NIL;
      }
      return engine.evaluate(F.Greater(F.Re(F.Expand(F.Negate(power))), F.C1));
    }
    return (oscillates ? tendsToZero() : convergesAbsolutely()) ? S.True : diverges();
  }

  /** A divergent series converges only if its constant factor is 0. */
  private IExpr diverges() {
    return parameter.isOne() ? S.False : engine.evaluate(F.Equal(parameter, F.C0));
  }

  /**
   * Is the term <code>Sin(a*n+b)</code> or <code>Cos(a*n+b)</code> times a factor which finally
   * decreases to 0? The sums of such sines are bounded, if <code>a</code> isn't a multiple of
   * <code>2*Pi</code>, so that the series converges by the test of Dirichlet.
   */
  private boolean isDampedWave() {
    if (waveNumber.isNIL() || !tendsToZero()) {
      return false;
    }
    final IExpr turn = engine.evaluate(F.Simplify(ratio));
    final double wave = engine.evaluate(F.Times(turn, F.Cos(waveNumber))).evalfNaN();
    return (turn.isOne() || turn.isMinusOne()) && wave < 1.0 - 1.0e-12;
  }

  /** The condition on the parameter <code>x</code> of a power series, with its boundary. */
  private @AllowNIL IExpr radiusOfConvergence() {
    IExpr size = engine.evaluate(F.Simplify(F.Abs(ratio)));
    if (!size.isPositive()) {
      return F.NIL;
    }
    if (!power.isReal()) {
      return ratio.isOne() && ratioPower.isOne() && logPower.isZero() && logLogPower.isZero()
          ? symbolicPowerOnCircle()
          : F.NIL;
    }
    IExpr radius = engine.evaluate(F.Power(size, F.Divide(F.CN1, ratioPower)));
    IExpr distance = F.Abs(ratioBase);
    final boolean outside = ratioPower.isNegative();
    if (!tendsToZero()) {
      return engine
          .evaluate(outside ? F.Greater(distance, radius) : F.Less(distance, radius));
    }
    IExpr closed = outside ? F.GreaterEqual(distance, radius) : F.LessEqual(distance, radius);
    if (convergesAbsolutely()) {
      return engine.evaluate(closed);
    }
    // all terms have the same direction where r is 1
    IExpr excluded;
    if (ratioPower.isMinusOne()) {
      excluded = compareBase(S.Unequal, ratio);
    } else {
      IExpr inverse = engine.evaluate(F.Simplify(F.Power(ratio, F.CN1)));
      excluded = ratioPower.isOne() ? compareBase(S.Unequal, inverse)
          : F.Unequal(F.Power(ratioBase, ratioPower), inverse);
    }
    return engine.evaluate(F.And(closed, excluded));
  }

  /**
   * The condition for <code>n^s*x^n</code>: on the circle <code>Abs(x)==1</code> the series
   * converges for <code>Re(s)&lt;0</code>, and for <code>Re(s)&lt;-1</code> at <code>x==1</code>.
   */
  private IExpr symbolicPowerOnCircle() {
    IExpr distance = F.Abs(ratioBase);
    return engine.evaluate(F.Or(F.Less(distance, F.C1), F.And(F.Equal(distance, F.C1),
        F.Less(F.Plus(F.Boole(F.Equal(ratioBase, F.C1)), F.Re(power)), F.C0))));
  }

  /** <code>relation(ratioBase, value)</code>, solved for the variable of <code>x+number</code>. */
  private IExpr compareBase(ISymbol relation, IExpr value) {
    if (ratioBase.isPlus2()) {
      IExpr shift = ratioBase.first();
      IExpr rest = ratioBase.second();
      if (shift.isNumericFunction(true) && rest.isSymbol()) {
        return engine.evaluate(F.binaryAST2(relation, rest, F.Subtract(value, shift)));
      }
    }
    return engine.evaluate(F.binaryAST2(relation, ratioBase, value));
  }

  /** Does <code>n^s*Log(n)^l*Log(Log(n))^m</code> tend to 0? */
  private boolean tendsToZero() {
    return power.isNegative() || (power.isZero()
        && (logPower.isNegative() || (logPower.isZero() && logLogPower.isNegative())));
  }

  /** Does the series of <code>n^s*Log(n)^l*Log(Log(n))^m</code> converge? */
  private boolean convergesAbsolutely() {
    if (engine.evalTrue(F.Less(power, F.CN1))) {
      return true;
    }
    if (!engine.evalTrue(F.Equal(power, F.CN1))) {
      return false;
    }
    return engine.evalTrue(F.Less(logPower, F.CN1))
        || (engine.evalTrue(F.Equal(logPower, F.CN1)) && engine.evalTrue(F.Less(logLogPower, F.CN1)));
  }

  private static final int UNDECIDED = Integer.MIN_VALUE;

  /**
   * The sign of <code>x - 1</code> for a real number, 1 for a number which isn't real, or
   * {@link #UNDECIDED} if <code>x</code> is too close to 1 to tell.
   */
  private int compareToOne(IExpr x) {
    if (x.isOne() || engine.evaluate(F.Simplify(x)).isOne()) {
      return 0;
    }
    double value = x.evalfNaN();
    if (Double.isNaN(value)) {
      return 1;
    }
    return Math.abs(value - 1.0) < 1.0e-12 ? UNDECIDED : value < 1.0 ? -1 : 1;
  }
}
