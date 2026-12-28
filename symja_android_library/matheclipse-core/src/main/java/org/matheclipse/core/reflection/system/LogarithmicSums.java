package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Infinite series whose terms have logarithms of rational functions of the summation variable:
 * <code>Sum(Log(1+1/k)-1/k, {k,1,Infinity})</code> or
 * <code>Sum(k*Log((2*k+1)/(2*k-1))-1, {k,1,Infinity})</code>.
 *
 * <p>
 * The term is written as <code>R(m) + Sum(P(j,m)*Log(m+a(j)))</code> with a rational function
 * <code>R</code> and polynomials <code>P(j,m)</code>. Each part diverges, but its partial sum up to
 * <code>N</code> has an asymptotic expansion in the terms <code>N^e*Log(N)^s</code>. If the whole
 * series converges the growing terms cancel, and the series is the sum of the constant terms of the
 * parts:
 *
 * <pre>
 * Sum((m+a)^i*Log(m+a), {m,M,N}) == Zeta'(-i, N+1+a) - Zeta'(-i, M+a)
 * Zeta'(-i, x) ~ x^(i+1)*Log(x)/(i+1) - x^(i+1)/(i+1)^2 - x^i*Log(x)/2
 *                + Sum(BernoulliB(2*k)/(2*k)!*D(x^i*Log(x), {x,2*k-1}), {k,1,Infinity})
 * </pre>
 */
final class LogarithmicSums {

  /** The largest degree of a polynomial in front of a logarithm. */
  private static final int MAX_DEGREE = 12;

  /** The largest argument of a logarithm which is split off from <code>Zeta'(-i,q)</code>. */
  private static final int MAX_SHIFT = 256;

  private final ISymbol m;

  private final IExpr from;

  private final EvalEngine engine;

  /** The polynomial in front of <code>Log(m+a)</code> for every shift <code>a</code>. */
  private final Map<IExpr, IExpr> logarithms = new TreeMap<>();

  /** The part without a logarithm of <code>m</code>. */
  private IExpr rational = F.C0;

  private LogarithmicSums(ISymbol m, IExpr from, EvalEngine engine) {
    this.m = m;
    this.from = from;
    this.engine = engine;
  }

  /** Test for a logarithm or an inverse hyperbolic tangent of an expression in <code>x</code>. */
  static boolean hasLogarithm(IExpr expr, IExpr x) {
    return !expr.isFree(y -> isLogarithm(y, x), true);
  }

  private static boolean isLogarithm(IExpr y, IExpr x) {
    return (y.isLog() || y.isAST(S.ArcTanh, 2) || y.isAST(S.ArcCoth, 2)) && !y.first().isFree(x);
  }

  /**
   * <code>Sum(term, {m, from, Infinity})</code>.
   *
   * @return {@link F#NIL} if the term doesn't have the form described above, the series diverges or
   *         no closed form is known for one of its parts
   */
  static @AllowNIL IExpr infiniteSum(IExpr term, ISymbol m, IInteger from, EvalEngine engine) {
    if (!hasLogarithm(term, m)) {
      return F.NIL;
    }
    final IExpr alternating = engine.evaluate(F.Together(F.Divide(term, F.Power(F.CN1, m))));
    if (hasSign(term, m) && !hasSign(alternating, m)) {
      return alternatingSum(alternating, m, from, engine);
    }
    final LogarithmicSums sum = new LogarithmicSums(m, from, engine);
    if (sum.split(term)) {
      return sum.isSmall(-1) ? sum.value() : F.NIL;
    }
    return logarithmsOfProducts(term, m, from, engine);
  }

  private static boolean hasSign(IExpr expr, IExpr m) {
    return !expr.isFree(x -> x.isPower() && !x.exponent().isFree(m), true);
  }

  /**
   * <code>Sum((-1)^m*f(m), {m, from, Infinity})</code> as the series of
   * <code>f(from+2*j)-f(from+2*j+1)</code>, if <code>f(m)</code> tends to <code>0</code>.
   */
  private static @AllowNIL IExpr alternatingSum(IExpr f, ISymbol m, IInteger from,
      EvalEngine engine) {
    final LogarithmicSums limit = new LogarithmicSums(m, from, engine);
    if (!limit.split(f) || !limit.isSmall(0)) {
      return F.NIL;
    }
    final IExpr even = F.subst(f, m, F.Plus(from, F.Times(F.C2, m)));
    final IExpr odd = F.subst(f, m, F.Plus(from, F.C1, F.Times(F.C2, m)));
    final LogarithmicSums pairs = new LogarithmicSums(m, F.C0, engine);
    if (!pairs.split(F.Subtract(even, odd)) || !pairs.isSmall(-1)) {
      return F.NIL;
    }
    final IExpr value = pairs.value();
    return value.isPresent() && from.isOdd() ? engine.evaluate(F.Expand(F.Negate(value))) : value;
  }

  /**
   * The series of a sum of logarithms <code>c*Log(f(m))</code> with constants <code>c</code>, whose
   * products <code>Product(f(m))</code> converge one by one.
   */
  private static @AllowNIL IExpr logarithmsOfProducts(IExpr term, ISymbol m, IInteger from,
      EvalEngine engine) {
    final IExpr expanded = engine.evaluate(F.Expand(term));
    final IASTAppendable result = F.PlusAlloc(4);
    for (IExpr summand : expanded.isPlus() ? (IAST) expanded : F.Plus(expanded)) {
      final IASTAppendable constants = F.TimesAlloc(4);
      IExpr logarithm = F.NIL;
      for (IExpr x : summand.isTimes() ? (IAST) summand : F.Times(summand)) {
        if (x.isFree(m)) {
          constants.append(x);
        } else if (logarithm.isNIL()) {
          logarithm = x;
        } else {
          return F.NIL;
        }
      }
      if (logarithm.isNIL() || !isLogarithm(logarithm, m)) {
        return F.NIL;
      }
      IExpr argument = logarithm.first();
      if (!logarithm.isLog()) {
        // ArcTanh(v) == Log((1+v)/(1-v))/2, ArcCoth(u) == Log((u+1)/(u-1))/2
        constants.append(F.C1D2);
        argument = logarithm.isAST(S.ArcCoth, 2)
            ? F.Divide(F.Plus(argument, F.C1), F.Subtract(argument, F.C1))
            : F.Divide(F.Plus(F.C1, argument), F.Subtract(F.C1, argument));
      }
      final IExpr product = positiveProduct(argument, m, from, engine);
      if (product.isNIL()) {
        return F.NIL;
      }
      result.append(F.Times(constants, F.Log(product)));
    }
    return engine.evaluate(result);
  }

  /**
   * The infinite product of a rational function <code>f(m)</code> which is positive for all
   * <code>m &gt;= from</code>. Its factors don't have to be linear.
   */
  private static @AllowNIL IExpr positiveProduct(IExpr argument, ISymbol m, IInteger from,
      EvalEngine engine) {
    final IExpr f = engine.evaluate(F.Together(argument));
    if (!f.isRationalFunctionShape(x -> x == m || x.isRational())
        || !engine.evalTrue(F.Greater(F.subst(f, m, from), F.C0))) {
      return F.NIL;
    }
    // no factor changes its sign beyond the first term
    final IExpr polynomial =
        engine.evaluate(F.Expand(F.Times(F.Numerator(f), F.Denominator(f))));
    if (!polynomial.isPolynomial(m)
        || !engine.evalQuiet(F.binaryAST2(S.CountRoots, polynomial,
            F.list(m, from, F.CInfinity))).isZero()) {
      return F.NIL;
    }
    final IExpr product = engine.evalQuiet(F.Product(f, F.list(m, from, F.CInfinity)));
    if (!product.isFree(x -> x == S.Product || x == m, true) || !product.isSpecialsFree()
        || product.isZero()) {
      return F.NIL;
    }
    return product;
  }

  /**
   * Split the term into {@link #logarithms} and {@link #rational}.
   *
   * @return <code>false</code> if it has another form or a logarithm of a number which isn't
   *         positive
   */
  private boolean split(IExpr term) {
    final List<IExpr> functions = new ArrayList<>();
    final List<ISymbol> names = new ArrayList<>();
    final IExpr replaced = term.replaceAll(x -> {
      if (!isLogarithm(x, m)) {
        return F.NIL;
      }
      int i = functions.indexOf(x);
      if (i < 0) {
        i = functions.size();
        functions.add(x);
        names.add(F.Dummy("log" + i));
      }
      return names.get(i);
    });
    if (replaced.isNIL() || functions.size() > 16) {
      return false;
    }
    IExpr rest = replaced;
    for (int i = 0; i < functions.size(); i++) {
      final IExpr factor = engine.evaluate(F.Together(F.D(replaced, names.get(i))));
      if (names.stream().anyMatch(name -> !factor.isFree(name))
          || !splitLogarithm(functions.get(i), factor)) {
        return false;
      }
      rest = F.subst(rest, names.get(i), F.C0);
    }
    rational = engine.evaluate(F.Together(F.Plus(rational, rest)));
    for (Map.Entry<IExpr, IExpr> entry : logarithms.entrySet()) {
      final IExpr polynomial = engine.evaluate(F.Expand(F.Together(entry.getValue())));
      if (!polynomial.isPolynomial(m) || degree(polynomial) > MAX_DEGREE) {
        return false;
      }
      entry.setValue(polynomial);
    }
    return true;
  }

  private boolean splitLogarithm(IExpr function, IExpr factor) {
    final IExpr u = function.first();
    if (function.isLog()) {
      return splitArgument(u, factor);
    }
    // ArcTanh(v) == (Log(1+v)-Log(1-v))/2 with v == 1/u for ArcCoth(u)
    final IExpr v = function.isAST(S.ArcCoth, 2) ? F.Power(u, F.CN1) : u;
    return splitArgument(F.Plus(F.C1, v), F.Times(F.C1D2, factor))
        && splitArgument(F.Subtract(F.C1, v), F.Times(F.CN1D2, factor));
  }

  /** Add <code>factor*Log(argument)</code>. */
  private boolean splitArgument(IExpr argument, IExpr factor) {
    final IExpr product = engine.evaluate(F.Factor(F.Together(argument)));
    IExpr constant = F.C1;
    for (IExpr x : product.isTimes() ? (IAST) product : F.Times(product)) {
      final IExpr base = x.isPower() ? x.base() : x;
      final IExpr exponent = x.isPower() ? x.exponent() : F.C1;
      if (x.isFree(m)) {
        constant = F.Times(constant, x);
        continue;
      }
      final IExpr[] linear = base.linear(m);
      if (linear == null || !exponent.isRational()) {
        return false;
      }
      final IExpr a = engine.evaluate(F.Together(F.Divide(linear[0], linear[1])));
      if (a.isNumericFunction(true)
          && !(a.isRational() && engine.evaluate(F.Plus(from, a)).isPositive())) {
        return false;
      }
      constant = F.Times(constant, F.Power(linear[1], exponent));
      logarithms.merge(a, F.Times(exponent, factor), F::Plus);
    }
    constant = engine.evaluate(F.Together(constant));
    if (!constant.isRational() || !constant.isPositive()) {
      return false;
    }
    rational = F.Plus(rational, F.Times(factor, logOfPrimes((IRational) constant)));
    return true;
  }

  private static IExpr logOfPrimes(IRational c) {
    if (c.isOne()) {
      return F.C0;
    }
    final IAST factors = c.factorInteger();
    final IASTAppendable sum = F.PlusAlloc(factors.argSize());
    for (IExpr factor : factors) {
      sum.append(F.Times(factor.second(), F.Log(factor.first())));
    }
    return sum;
  }

  private IAST coefficients(IExpr polynomial) {
    final IExpr list = engine.evaluate(F.CoefficientList(polynomial, m));
    return list.isList() ? (IAST) list : F.CEmptyList;
  }

  private int degree(IExpr polynomial) {
    return Math.max(coefficients(polynomial).argSize() - 1, 0);
  }

  /** The terms <code>c*(m+a)^p</code> of the rational part with <code>p &lt; 0</code>. */
  private static final class Pole {
    final IExpr c;
    final IExpr a;
    final int p;

    Pole(IExpr c, IExpr a, int p) {
      this.c = c;
      this.a = a;
      this.p = p;
    }
  }

  private final List<Pole> poles = new ArrayList<>();

  private IExpr polynomialPart = F.C0;

  /** Partial fractions of the rational part with linear denominators. */
  private boolean partialFractions() {
    poles.clear();
    final IExpr apart = engine.evaluate(F.Expand(F.Apart(rational, m), m));
    final IASTAppendable polynomial = F.PlusAlloc(4);
    for (IExpr term : apart.isPlus() ? (IAST) apart : F.Plus(apart)) {
      if (term.isPolynomial(m)) {
        polynomial.append(term);
        continue;
      }
      final IASTAppendable constants = F.TimesAlloc(4);
      IExpr power = F.NIL;
      for (IExpr x : term.isTimes() ? (IAST) term : F.Times(term)) {
        if (x.isFree(m)) {
          constants.append(x);
        } else if (power.isNIL()) {
          power = x;
        } else {
          return false;
        }
      }
      if (power.isNIL() || !power.isPower()) {
        return false;
      }
      final int p = power.exponent().toIntDefault();
      final IExpr[] linear = power.base().linear(m);
      if (p >= 0 || p < -MAX_DEGREE || linear == null) {
        return false;
      }
      final IExpr a = engine.evaluate(F.Together(F.Divide(linear[0], linear[1])));
      if (a.isInteger() && !engine.evaluate(F.Plus(from, a)).isPositive()) {
        return false;
      }
      constants.append(F.Power(linear[1], F.ZZ(p)));
      poles.add(new Pole(engine.evaluate(constants), a, p));
    }
    polynomialPart = engine.evaluate(F.Expand(polynomial.oneIdentity0()));
    return polynomialPart.isPolynomial(m) && degree(polynomialPart) <= MAX_DEGREE;
  }

  /**
   * Test if the coefficients of all <code>m^e*Log(m)</code> and of the <code>m^e</code> with
   * <code>e &gt;= lowest</code> vanish in the expansion of the term at infinity. For
   * <code>lowest == -1</code> the series converges.
   */
  private boolean isSmall(int lowest) {
    if (!partialFractions()) {
      return false;
    }
    final IASTAppendable sum = F.PlusAlloc(logarithms.size());
    int degree = degree(polynomialPart);
    for (IExpr polynomial : logarithms.values()) {
      sum.append(polynomial);
      degree = Math.max(degree, degree(polynomial));
    }
    if (!isZero(sum.oneIdentity0())) {
      return false;
    }
    final IAST rationalCoefficients = coefficients(polynomialPart);
    for (int e = degree; e >= lowest; e--) {
      final IASTAppendable coefficient = F.PlusAlloc(8);
      if (e >= 0 && e < rationalCoefficients.argSize()) {
        coefficient.append(rationalCoefficients.get(e + 1));
      }
      if (e == -1) {
        for (Pole pole : poles) {
          if (pole.p == -1) {
            coefficient.append(pole.c);
          }
        }
      }
      // Log(m+a) == Log(m) + Sum((-1)^(k+1)*a^k/(k*m^k), {k,1,Infinity})
      for (Map.Entry<IExpr, IExpr> entry : logarithms.entrySet()) {
        final IAST polynomial = coefficients(entry.getValue());
        for (int i = Math.max(e + 1, 0); i < polynomial.argSize(); i++) {
          final int k = i - e;
          coefficient.append(F.Times(F.QQ((k & 1) == 1 ? 1 : -1, k), polynomial.get(i + 1),
              F.Power(entry.getKey(), F.ZZ(k))));
        }
      }
      if (!isZero(coefficient.oneIdentity0())) {
        return false;
      }
    }
    return true;
  }

  private boolean isZero(IExpr expr) {
    return engine.evaluate(F.Expand(F.Together(expr))).isZero();
  }

  /** The sum of the constant terms of all parts. */
  private @AllowNIL IExpr value() {
    final IASTAppendable result = F.PlusAlloc(16);
    final IAST rationalCoefficients = coefficients(polynomialPart);
    for (int i = 0; i < rationalCoefficients.argSize(); i++) {
      // Sum(m^i, {m,M,N}) == (BernoulliB(i+1,N+1)-BernoulliB(i+1,M))/(i+1)
      result.append(F.Times(F.QQ(1, i + 1), rationalCoefficients.get(i + 1), F.Subtract(
          F.BernoulliB(F.ZZ(i + 1), F.C1), F.BernoulliB(F.ZZ(i + 1), from))));
    }
    for (Pole pole : poles) {
      final IExpr q = F.Plus(from, pole.a);
      result.append(pole.p == -1
          ? F.Times(F.CN1, pole.c, F.FunctionExpand(F.PolyGamma(F.C0, q)))
          : F.Times(pole.c, F.Zeta(F.ZZ(-pole.p), q)));
    }
    final Map<IExpr, IExpr> logGamma = new TreeMap<>();
    for (Map.Entry<IExpr, IExpr> entry : logarithms.entrySet()) {
      engine.checkTimeLimit();
      final IExpr a = entry.getKey();
      final IExpr q = engine.evaluate(F.Plus(from, a));
      final IAST taylor =
          coefficients(engine.evaluate(F.Expand(F.subst(entry.getValue(), m, F.Subtract(m, a)))));
      for (int i = 0; i < taylor.argSize(); i++) {
        final IExpr c = taylor.get(i + 1);
        if (c.isZero()) {
          continue;
        }
        result.append(F.Times(c, constantAtInfinity(i, F.Plus(F.C1, a))));
        if (i == 0) {
          // Zeta'(0,q) == LogGamma(q)-Log(2*Pi)/2
          result.append(F.Times(F.C1D2, c, F.Plus(F.Log(F.C2), F.Log(S.Pi))));
          logGamma.merge(q, F.Negate(c), F::Plus);
          continue;
        }
        final IExpr zeta = zetaDerivative(i, q);
        if (zeta.isNIL()) {
          return F.NIL;
        }
        result.append(F.Times(F.CN1, c, zeta));
      }
    }
    appendLogGamma(logGamma, result);
    final IExpr value = engine.evaluate(F.Expand(engine.evaluate(result)));
    return value.isSpecialsFree() && value.isFree(m, true) ? value : F.NIL;
  }

  /**
   * The constant term in <code>N</code> of the asymptotic expansion of
   * <code>Zeta'(-i, N+c)</code>. The constant term of <code>(N+c)^j*Log(N+c)</code> is
   * <code>c^j*HarmonicNumber(j)</code>.
   */
  private static IExpr constantAtInfinity(int i, IExpr c) {
    final IASTAppendable sum = F.PlusAlloc(i + 4);
    final IExpr top = F.Power(c, F.ZZ(i + 1));
    sum.append(F.Times(F.QQ(1, i + 1), top, F.HarmonicNumber(F.ZZ(i + 1))));
    sum.append(F.Times(F.QQ(-1, (long) (i + 1) * (i + 1)), top));
    if (i > 0) {
      sum.append(F.Times(F.CN1D2, F.Power(c, F.ZZ(i)), F.HarmonicNumber(F.ZZ(i))));
    }
    for (int k = 1; 2 * k - 1 <= i; k++) {
      // D(x^i*Log(x), {x,r}) == i!/(i-r)!*x^(i-r)*(Log(x)+H(i)-H(i-r)); its constant term has
      // H(i-r) for the logarithm
      final int r = 2 * k - 1;
      final IExpr power = i == r ? F.C1 : F.Power(c, F.ZZ(i - r));
      sum.append(F.Times(F.BernoulliB(F.ZZ(2 * k)), F.Power(F.Factorial(F.ZZ(2 * k)), F.CN1),
          F.Factorial(F.ZZ(i)), F.Power(F.Factorial(F.ZZ(i - r)), F.CN1), power,
          F.HarmonicNumber(F.ZZ(i))));
    }
    return sum;
  }

  /**
   * <code>Zeta'(-i, q)</code> for <code>i &gt; 0</code> and a positive integer or half-integer
   * <code>q</code>.
   */
  private static @AllowNIL IExpr zetaDerivative(int i, IExpr q) {
    if (!q.isRational()) {
      return F.NIL;
    }
    final IRational start = ((IRational) q).fractionalPart();
    final int steps = ((IRational) q).floor().toIntDefault();
    if (steps < 0 || steps > MAX_SHIFT || !(start.isZero() || start.equals(F.C1D2))) {
      return F.NIL;
    }
    final IExpr zeta;
    if ((i & 1) == 0) {
      // Zeta'(-2*n) == (-1)^n*(2*n)!*Zeta(2*n+1)/(2*(2*Pi)^(2*n))
      zeta = F.Times(F.QQ((i & 3) == 0 ? 1 : -1, 2), F.Factorial(F.ZZ(i)), F.Zeta(F.ZZ(i + 1)),
          F.Power(F.Times(F.C2, S.Pi), F.ZZ(-i)));
    } else if (i == 1) {
      zeta = F.Subtract(F.QQ(1, 12), F.Log(S.Glaisher));
    } else {
      zeta = F.unaryAST1(F.unaryAST1(F.unaryAST1(S.Derivative, F.C1), S.Zeta), F.ZZ(-i));
    }
    final IASTAppendable sum = F.PlusAlloc(steps + 2);
    if (start.isZero()) {
      sum.append(zeta);
    } else {
      // Zeta(s,1/2) == (2^s-1)*Zeta(s)
      sum.append(F.Times(F.QQ(1, 1L << i), F.Log(F.C2), F.Zeta(F.ZZ(-i))));
      sum.append(F.Times(F.Subtract(F.QQ(1, 1L << i), F.C1), zeta));
    }
    for (int n = 0; n < steps; n++) {
      final IRational x = start.add(F.ZZ(n));
      if (!x.isZero()) {
        sum.append(F.Times(F.Power(x, F.ZZ(i)), logOfPrimes(x)));
      }
    }
    return sum;
  }

  /**
   * Append the sum of <code>c*LogGamma(q)</code>. The rational arguments are moved into the interval
   * from <code>0</code> to <code>1</code>, where <code>LogGamma(f)</code> and
   * <code>LogGamma(1-f)</code> are combined by the reflection formula.
   */
  private void appendLogGamma(Map<IExpr, IExpr> logGamma, IASTAppendable result) {
    final Map<IExpr, IExpr> fractions = new TreeMap<>();
    for (Map.Entry<IExpr, IExpr> entry : logGamma.entrySet()) {
      final IExpr q = entry.getKey();
      final IExpr c = entry.getValue();
      final int steps = q.isRational() ? ((IRational) q).floor().toIntDefault() : -1;
      if (steps < 0 || steps > MAX_SHIFT) {
        result.append(F.Times(c, F.LogGamma(q)));
        continue;
      }
      final IRational f = ((IRational) q).fractionalPart();
      for (int n = 0; n < steps; n++) {
        final IRational x = f.add(F.ZZ(n));
        if (!x.isZero()) {
          result.append(F.Times(c, logOfPrimes(x)));
        }
      }
      if (f.equals(F.C1D2)) {
        result.append(F.Times(c, F.C1D2, F.Log(S.Pi)));
      } else if (!f.isZero()) {
        fractions.merge(f, c, F::Plus);
      }
    }
    for (Map.Entry<IExpr, IExpr> entry : fractions.entrySet()) {
      final IRational f = (IRational) entry.getKey();
      final IRational reflected = F.C1.subtract(f);
      final IExpr c = engine.evaluate(entry.getValue());
      final IExpr other = fractions.get(reflected);
      if (other == null) {
        result.append(F.Times(c, F.LogGamma(f)));
      } else if (f.isLT(F.C1D2)) {
        // LogGamma(f)+LogGamma(1-f) == Log(Pi/Sin(Pi*f))
        result.append(F.Times(F.Subtract(c, other), F.LogGamma(f)));
        final IExpr sine = engine.evaluate(F.Sin(F.Times(S.Pi, f)));
        result.append(F.Times(other,
            F.Subtract(F.Log(S.Pi), engine.evaluate(F.PowerExpand(F.Log(sine))))));
      }
    }
  }
}
