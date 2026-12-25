package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.eval.util.DistributionRegion;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.statistics.IIntegerDistribution;
import org.matheclipse.core.interfaces.statistics.IDistribution;

/**
 * Probabilities of conditions on several independent random variables, and the distributions of
 * functions of a random variable.
 */
final class RandomVariables {

  /** The time limit in milliseconds for the integral or the sum of a joint probability. */
  private static final long JOINT_MILLIS = 10_000L;

  private RandomVariables() {}

  // --- joint probabilities ---------------------------------------------------------------------

  /**
   * The probability of a condition on independent random variables.
   *
   * @param distributed a list of <code>Distributed(x, dist)</code>
   */
  static @AllowNIL IExpr jointProbability(IExpr predicate, IAST distributed, EvalEngine engine) {
    final int n = distributed.argSize();
    final IASTAppendable variables = F.ListAlloc(n);
    for (IExpr d : distributed) {
      if (!d.first().isSymbol() || !d.second().isAST() || variables.contains(d.first())) {
        return F.NIL;
      }
      variables.append(d.first());
    }
    final IAST used = distributed.select(d -> !predicate.isFree(d.first()));
    if (used.isEmpty()) {
      return F.NIL;
    }
    if (used.argSize() == 1) {
      return known(F.Probability(predicate, used.arg1()), S.Probability, engine);
    }
    if (predicate.isAnd()) {
      final IExpr product = separated((IAST) predicate, used, engine);
      if (product.isPresent()) {
        return product;
      }
    }
    if (predicate.isAST2() && predicate.isRelational()) {
      final IExpr combined = ofCombination((IAST) predicate, used, engine);
      if (combined.isPresent()) {
        return combined;
      }
    }
    if (used.exists(d -> isOfData(d.second()))) {
      return F.NIL;
    }
    if (used.forAll(d -> d.second().isContinuousDistribution())) {
      return TimeLimits.callOrNil(engine, () -> continuous(predicate, used, engine),
          JOINT_MILLIS);
    }
    if (used.argSize() == 2 && predicate.isAST2()
        && used.forAll(d -> isIntegerValued(d.second()))) {
      return TimeLimits.callOrNil(engine, () -> discretePair((IAST) predicate, used, engine),
          JOINT_MILLIS);
    }
    return F.NIL;
  }

  private static @AllowNIL IExpr known(IExpr query, ISymbol head, EvalEngine engine) {
    final IExpr result = engine.evaluate(query);
    return result.isFree(head, true) ? result : F.NIL;
  }

  /** The product of the probabilities if every variable has its own conditions. */
  private static @AllowNIL IExpr separated(IAST conjunction, IAST distributed, EvalEngine engine) {
    final IASTAppendable product = F.TimesAlloc(distributed.argSize());
    int conditions = 0;
    for (IExpr d : distributed) {
      final IAST own = conjunction.select(c -> !c.isFree(d.first()));
      for (IExpr other : distributed) {
        if (other != d && !own.isFree(other.first())) {
          return F.NIL;
        }
      }
      conditions += own.argSize();
      final IExpr factor = known(F.Probability(own.oneIdentity(S.True), d), S.Probability, engine);
      if (factor.isNIL()) {
        return F.NIL;
      }
      product.append(factor);
    }
    return conditions == conjunction.argSize() ? engine.evaluate(product) : F.NIL;
  }

  /**
   * The probability of a relation between a linear combination of the variables and a constant, if
   * the combination has a distribution of a known family.
   */
  private static @AllowNIL IExpr ofCombination(IAST relation, IAST distributed,
      EvalEngine engine) {
    final IExpr difference =
        engine.evaluate(F.Expand(F.Subtract(relation.arg1(), relation.arg2())));
    if (!difference.isPlus()) {
      return F.NIL;
    }
    final IAST terms = (IAST) difference;
    final IExpr constant = terms.select(t -> isFreeOf(t, distributed)).oneIdentity0();
    final IExpr combination = terms.select(t -> !isFreeOf(t, distributed)).oneIdentity0();
    final IExpr distribution =
        engine.evaluate(F.binaryAST2(S.TransformedDistribution, combination, distributed));
    if (!distribution.isAST() || distribution.isAST(S.TransformedDistribution)) {
      return F.NIL;
    }
    final ISymbol z = F.Dummy("z");
    return known(F.Probability(F.binaryAST2(relation.head(), z, F.Negate(constant)),
        F.Distributed(z, (IAST) distribution)), S.Probability, engine);
  }

  private static boolean isFreeOf(IExpr expr, IAST distributed) {
    return distributed.forAll(d -> expr.isFree(d.first()));
  }

  /** The integral of the product of the densities over the condition. */
  private static @AllowNIL IExpr continuous(IExpr predicate, IAST distributed,
      EvalEngine engine) {
    final int n = distributed.argSize();
    final IASTAppendable variables = F.ListAlloc(n);
    final IASTAppendable conditions = F.And();
    final IASTAppendable product = F.TimesAlloc(n);
    final IASTAppendable assumptions = F.And();
    conditions.append(predicate);
    for (IExpr d : distributed) {
      final Density density = density((IAST) d.second(), d.first(), engine);
      if (density == null) {
        return F.NIL;
      }
      variables.append(d.first());
      product.append(density.value);
      conditions.append(density.condition);
      assumptions.append(parameterAssumptions((IAST) d.second(), engine));
    }
    final IExpr region = F.binaryAST2(S.ImplicitRegion, engine.evaluate(conditions), variables);
    final IExpr result = engine.evalQuiet(F.Integrate(product, F.Element(variables, region),
        F.Rule(S.Assumptions, engine.evaluate(assumptions))));
    return result.isFreeAST(S.Integrate) && result.isSpecialsFree() ? result : F.NIL;
  }

  private static IExpr parameterAssumptions(IAST distribution, EvalEngine engine) {
    final IExpr assumptions =
        engine.evalQuiet(F.unaryAST1(S.DistributionParameterAssumptions, distribution));
    return assumptions.isAST(S.DistributionParameterAssumptions) ? S.True : assumptions;
  }

  /** The sum over the values of the first of two integer valued variables. */
  private static @AllowNIL IExpr discretePair(IAST relation, IAST distributed,
      EvalEngine engine) {
    IExpr x = relation.arg1();
    IExpr y = relation.arg2();
    IExpr dx = distributed.arg1().second();
    IExpr dy = distributed.arg2().second();
    if (x.equals(distributed.arg2().first()) && y.equals(distributed.arg1().first())) {
      final IExpr swap = dx;
      dx = dy;
      dy = swap;
    } else if (!x.equals(distributed.arg1().first()) || !y.equals(distributed.arg2().first())) {
      return F.NIL;
    }
    IExpr head = relation.head();
    if (head == S.Greater || head == S.GreaterEqual) {
      head = head == S.Greater ? S.Less : S.LessEqual;
      final IExpr swap = dx;
      dx = dy;
      dy = swap;
    }
    final IExpr k = x;
    final IExpr factor;
    if (head == S.Equal || head == S.LessEqual || head == S.Less || head == S.Unequal) {
      // P(X==Y), or P(X<Y) == Sum(P(X==k)*P(Y>k))
      factor = head == S.Less || head == S.LessEqual ? F.binaryAST2(S.SurvivalFunction, dy, k)
          : F.PDF(dy, k);
    } else {
      return F.NIL;
    }
    final long from = Math.max(lowerBound(dx), lowerBound(dy));
    final long start = head == S.Equal || head == S.Unequal ? from : lowerBound(dx);
    // a larger value of the first variable is no longer less than the second one
    final long to = Math.min(upperBound(dx), upperBound(dy));
    if (start == Long.MIN_VALUE || from == Long.MIN_VALUE) {
      return F.NIL;
    }
    if (start > to) {
      return head == S.Unequal ? F.C1 : F.C0;
    }
    final IExpr equalOrLess = sum(F.PDF(dx, k), factor, k, start, to, engine);
    if (equalOrLess.isNIL()) {
      return F.NIL;
    }
    if (head == S.LessEqual) {
      final IExpr equal = sum(F.PDF(dx, k), F.PDF(dy, k), k, from, to, engine);
      return equal.isNIL() ? F.NIL : engine.evaluate(F.Together(F.Plus(equalOrLess, equal)));
    }
    return engine.evaluate(
        F.Together(head == S.Unequal ? F.Subtract(F.C1, equalOrLess) : equalOrLess));
  }

  /** Whether the distribution is one of single data values, which has no density. */
  private static boolean isOfData(IExpr dist) {
    return !dist.isFree(x -> x.isAST(S.DataDistribution) && x.first() == S.Empirical, false);
  }

  /** Whether all values are integers. */
  private static boolean isIntegerValued(IExpr dist) {
    return dist.isDiscreteDistribution()
        && StatisticsFunctions.getDiscreteDistribution(dist) instanceof IIntegerDistribution;
  }

  private static long lowerBound(IExpr dist) {
    return DistributionRegion
        .supportLowerBound(StatisticsFunctions.getDiscreteDistribution(dist), dist);
  }

  private static long upperBound(IExpr dist) {
    return DistributionRegion
        .supportUpperBound(StatisticsFunctions.getDiscreteDistribution(dist), dist);
  }

  private static @AllowNIL IExpr sum(IExpr f, IExpr g, IExpr k, long from, long to,
      EvalEngine engine) {
    if (from > to) {
      return F.C0;
    }
    if (to != Long.MAX_VALUE && to - from < DistributionRegion.SYMBOLIC_ENUMERATION_LIMIT) {
      return DistributionRegion.enumerateSymbolic(F.Times(f, g), k, new long[] {from, to}, F.NIL,
          engine);
    }
    final IExpr inSupport = F.GreaterEqual(k, F.ZZ(from));
    final IExpr term = engine.evaluate(F.Simplify(F.Times(f, g), inSupport));
    if (!term.isFree(S.PDF, true) || !term.isFree(S.SurvivalFunction, true)
        || !term.isFree(S.Piecewise, true)) {
      return F.NIL;
    }
    // the values of the variable are integers
    final IExpr result = engine.evalQuiet(F.Sum(term.replaceAll(F.Rule(F.Floor(k), k)).orElse(term),
        F.List(k, F.ZZ(from), to == Long.MAX_VALUE ? F.CInfinity : F.ZZ(to))));
    return result.isFreeAST(S.Sum) && result.isSpecialsFree() ? result : F.NIL;
  }

  // --- a single variable -----------------------------------------------------------------------

  /**
   * The probability of a relation between the variable and a bound with parameters, by the
   * distribution function.
   */
  static @AllowNIL IExpr symbolicBound(IExpr predicate, IExpr x, IExpr distribution,
      EvalEngine engine) {
    if (!predicate.isAST2() || !predicate.isRelational()) {
      return F.NIL;
    }
    IExpr head = ((IAST) predicate).head();
    IExpr bound = predicate.second();
    if (!predicate.first().equals(x)) {
      if (!bound.equals(x)) {
        return F.NIL;
      }
      bound = predicate.first();
      head = head == S.Less ? S.Greater
          : head == S.LessEqual ? S.GreaterEqual
              : head == S.Greater ? S.Less : head == S.GreaterEqual ? S.LessEqual : head;
    }
    if (!bound.isFree(x) || bound.isNumericFunction(true)) {
      return F.NIL;
    }
    final boolean continuous = distribution.isContinuousDistribution();
    if (isOfData(distribution) || !continuous && !isIntegerValued(distribution)) {
      return F.NIL;
    }
    if (head == S.Equal) {
      return continuous ? F.C0 : pointProbability(distribution, bound, engine);
    }
    if (head == S.Greater || continuous && head == S.GreaterEqual) {
      return known(F.binaryAST2(S.SurvivalFunction, distribution, bound), S.SurvivalFunction,
          engine);
    }
    if (head == S.LessEqual || continuous && head == S.Less) {
      return known(F.CDF(distribution, bound), S.CDF, engine);
    }
    // the largest integer which is less than the bound
    final IExpr previous = F.Subtract(F.Ceiling(bound), F.C1);
    if (head == S.Less) {
      return known(F.CDF(distribution, previous), S.CDF, engine);
    }
    if (head == S.GreaterEqual) {
      return known(F.binaryAST2(S.SurvivalFunction, distribution, previous), S.SurvivalFunction,
          engine);
    }
    return F.NIL;
  }

  /**
   * The expectation of a power or the logarithm of a log-normal variable, of a sine or cosine of a
   * normal one, or of an expression with <code>Abs(x)</code>.
   */
  static @AllowNIL IExpr closedExpectation(IExpr expr, IExpr x, IAST dist, EvalEngine engine) {
    if (dist.isAST(S.LogNormalDistribution, 3)) {
      final IExpr m = dist.arg1();
      final IExpr s = dist.arg2();
      if (expr.isLog() && expr.first().equals(x)) {
        return m;
      }
      if (expr.isPower() && expr.base().equals(x) && expr.exponent().isFree(x)) {
        final IExpr k = expr.exponent();
        // E^(k*m+k^2*s^2/2)
        return F.Exp(F.Plus(F.Times(k, m), F.Times(F.C1D2, F.Sqr(k), F.Sqr(s))));
      }
      return F.NIL;
    }
    if (dist.isAST(S.NormalDistribution, 3) && expr.isAbs() && expr.first().equals(x)) {
      final IExpr m = dist.arg1();
      final IExpr s = dist.arg2();
      // Sqrt(2/Pi)*s*E^(-m^2/(2*s^2))+m*Erf(m/(Sqrt(2)*s))
      return F.Plus(//
          F.Times(F.Sqrt(F.Divide(F.C2, S.Pi)), s,
              F.Exp(F.Divide(F.Sqr(m), F.Times(F.CN2, F.Sqr(s))))),
          F.Times(m, F.Erf(F.Divide(m, F.Times(F.CSqrt2, s)))));
    }
    if (dist.isAST(S.LaplaceDistribution, 3) && expr.isExp()) {
      final IExpr slope = engine.evaluate(F.D(expr.exponent(), x));
      if (slope.isFree(x) && slope.isRealResult()) {
        // the exponential at the mean, if the tails of the density decrease faster than it grows
        final IExpr b = dist.arg2();
        final IExpr converges = engine.evaluate(F.Less(F.Times(F.Abs(slope), b), F.C1));
        final IExpr mean = F.Divide(F.subst(expr, x, dist.arg1()),
            F.Subtract(F.C1, F.Sqr(F.Times(b, slope))));
        return converges.isFalse() ? F.NIL : F.ConditionalExpression(mean, converges);
      }
      return F.NIL;
    }
    if (dist.isAST(S.NormalDistribution, 3) && (expr.isAST(S.Sin, 2) || expr.isAST(S.Cos, 2))) {
      final IExpr slope = engine.evaluate(F.D(expr.first(), x));
      if (slope.isFree(x) && slope.isRealResult()) {
        // the same function at the mean, damped by E^(-slope^2*s^2/2)
        return F.Times(F.subst(expr, x, dist.arg1()),
            F.Exp(F.Times(F.CN1D2, F.Sqr(slope), F.Sqr(dist.arg2()))));
      }
      return F.NIL;
    }
    if (x.isSymbol() && !expr.isFree(e -> e.isAbs() && e.first().equals(x), false)
        && dist.isContinuousDistribution()) {
      return TimeLimits.callOrNil(engine, () -> bySign(expr, x, dist, engine), JOINT_MILLIS);
    }
    return F.NIL;
  }

  /** The expectation as the integral over the negative and over the positive values. */
  private static @AllowNIL IExpr bySign(IExpr expr, IExpr x, IAST dist, EvalEngine engine) {
    final IExpr f = F.Times(expr, F.PDF(dist, x));
    final IExpr positive = F.Greater(x, F.C0);
    final IExpr sum = F.Plus(//
        F.Simplify(f, positive), F.Simplify(F.subst(f, x, F.Negate(x)), positive));
    final IExpr integrand = engine.evaluate(sum);
    if (!integrand.isFree(S.PDF, true)) {
      return F.NIL;
    }
    final IExpr result = engine.evalQuiet(F.Integrate(integrand, F.List(x, F.C0, F.CInfinity),
        F.Rule(S.Assumptions, parameterAssumptions(dist, engine))));
    return result.isFreeAST(S.Integrate) && result.isSpecialsFree() ? result : F.NIL;
  }

  /** The cumulant of the symbolic order <code>r</code>. */
  static @AllowNIL IExpr symbolicCumulant(IAST dist, IExpr r) {
    if (dist.isAST(S.PoissonDistribution, 2)) {
      return F.Piecewise(F.List(F.List(dist.arg1(), F.GreaterEqual(r, F.C1))), F.C0);
    }
    if (dist.isAST(S.NormalDistribution, 3)) {
      return F.Piecewise(F.List(F.List(dist.arg1(), F.Equal(r, F.C1)),
          F.List(F.Sqr(dist.arg2()), F.Equal(r, F.C2))), F.C0);
    }
    if (dist.isAST(S.ExponentialDistribution, 2)) {
      return F.Piecewise(
          F.List(F.List(F.Times(F.Factorial(F.Subtract(r, F.C1)),
              F.Power(dist.arg1(), F.Negate(r))), F.GreaterEqual(r, F.C1))),
          F.C0);
    }
    return F.NIL;
  }

  /** The probability of the value <code>k</code>, which may be no integer. */
  private static @AllowNIL IExpr pointProbability(IExpr distribution, IExpr k,
      EvalEngine engine) {
    final IExpr pdf = engine.evaluate(F.PDF(distribution, k));
    if (!pdf.isAST(S.Piecewise, 3) || !pdf.isFree(S.PDF, true) || !pdf.second().isZero()) {
      return F.NIL;
    }
    final IExpr integer = F.Equal(k, F.Floor(k));
    return F.Piecewise(
        ((IAST) pdf.first()).map(row -> F.List(row.first(), F.And(integer, row.second()))), F.C0);
  }

  /** A density on an interval: its value and the condition outside of which it is 0. */
  private static final class Density {
    final IExpr value;
    final IExpr condition;

    Density(IExpr value, IExpr condition) {
      this.value = value;
      this.condition = condition;
    }
  }

  private static Density density(IAST distribution, IExpr x, EvalEngine engine) {
    final IExpr pdf = engine.evaluate(F.PDF(distribution, x));
    if (!pdf.isFree(S.PDF, true)) {
      return null;
    }
    if (pdf.isAST(S.Piecewise)) {
      if (!pdf.first().isList1() || !pdf.first().first().isList2()
          || pdf.argSize() == 2 && !pdf.second().isZero()) {
        return null;
      }
      final IExpr row = pdf.first().first();
      return row.isFree(S.Piecewise, true) ? new Density(row.first(), row.second()) : null;
    }
    return pdf.isFree(S.Piecewise, true) ? new Density(pdf, S.True) : null;
  }

  // --- transformed distributions ----------------------------------------------------------------

  /** The known distribution of <code>expr</code> for a variable <code>x</code>. */
  static @AllowNIL IExpr namedTransformation(IExpr expr, IExpr x, IAST dist, EvalEngine engine) {
    if (expr.isExp() && expr.exponent().equals(x) && dist.isAST(S.NormalDistribution, 3)) {
      return F.LogNormalDistribution(dist.arg1(), dist.arg2());
    }
    if (expr.isLog() && expr.first().equals(x) && dist.isAST(S.LogNormalDistribution, 3)) {
      return F.NormalDistribution(dist.arg1(), dist.arg2());
    }
    if (expr.isPower() && expr.exponent().equals(F.C2) && expr.base().equals(x) && dist.isAST(S.NormalDistribution, 3)
        && dist.arg1().isZero() && dist.arg2().isOne()) {
      return F.unaryAST1(S.ChiSquareDistribution, F.C1);
    }
    if (expr.isPower() && expr.base().equals(x) && expr.exponent().isMinusOne()
        && dist.isAST(S.GammaDistribution, 3)) {
      return F.binaryAST2(S.InverseGammaDistribution, dist.arg1(), F.Power(dist.arg2(), F.CN1));
    }
    if (dist.isAST(S.UniformDistribution, 2) && dist.arg1().isList2()
        && dist.arg1().first().isZero() && dist.arg1().second().isOne() && expr.isTimes()
        && expr.argSize() == 2 && expr.second().isLog() && expr.second().first().equals(x)
        && expr.first().isNegativeResult()) {
      // -c*Log(x) for a uniform x
      return F.ExponentialDistribution(F.Divide(F.CN1, expr.first()));
    }
    return F.NIL;
  }

  /** The sum of two exponential or of two uniform variables. */
  static @AllowNIL IExpr namedSum(IExpr expr, IAST distributed) {
    if (distributed.argSize() != 2 || !expr.isPlus() || expr.argSize() != 2
        || !((IAST) expr).contains(distributed.arg1().first())
        || !((IAST) expr).contains(distributed.arg2().first())
        || distributed.arg1().first().equals(distributed.arg2().first())) {
      return F.NIL;
    }
    final IExpr a = distributed.arg1().second();
    final IExpr b = distributed.arg2().second();
    if (a.isAST(S.ExponentialDistribution, 2) && b.isAST(S.ExponentialDistribution, 2)
        && !a.equals(b)) {
      return F.unaryAST1(S.HypoexponentialDistribution, F.List(a.first(), b.first()));
    }
    if (a.isAST(S.UniformDistribution, 2) && a.equals(b) && a.first().isList2()) {
      return F.unaryAST1(S.TriangularDistribution,
          F.List(F.Times(F.C2, a.first().first()), F.Times(F.C2, a.first().second())));
    }
    return F.NIL;
  }

  /** An inverse of a function which is monotone on the range of a variable. */
  private static final class Inverse {
    /** The value of the variable for the value <code>y</code> of the function. */
    IExpr value;
    /** Whether the function is increasing. */
    boolean increasing = true;
    /** The function at the ends of the range of the variable, in increasing order. */
    IExpr from;
    IExpr to;
    /**
     * The other value of the variable for the same value of the function, or <code>null</code>. The
     * function takes smaller values between the two.
     */
    IExpr second;
  }

  /**
   * The density of <code>TransformedDistribution(g(x), Distributed(x, dist))</code> at
   * <code>y</code> for a function <code>g</code> which can be inverted.
   */
  static @AllowNIL IExpr transformedPDF(IAST transformed, IExpr y, EvalEngine engine) {
    return transformed(transformed, y, true, engine);
  }

  /** The distribution function of <code>TransformedDistribution(g(x), Distributed(x, dist))</code>. */
  static @AllowNIL IExpr transformedCDF(IAST transformed, IExpr y, EvalEngine engine) {
    return transformed(transformed, y, false, engine);
  }

  private static @AllowNIL IExpr transformed(IAST transformed, IExpr at, boolean isDensity,
      EvalEngine engine) {
    if (!transformed.isAST(S.TransformedDistribution, 3)) {
      return F.NIL;
    }
    if (at.isNIL()) {
      final ISymbol v = F.Dummy("y");
      final IExpr body = transformed(transformed, v, isDensity, engine);
      return body.isNIL() ? F.NIL : F.Function(F.subst(body, v, F.Slot1));
    }
    if (at.isList()) {
      return ((IAST) at).map(v -> F.binaryAST2(isDensity ? S.PDF : S.CDF, transformed, v), 1);
    }
    final IExpr arg2 = transformed.arg2().isList1() ? transformed.arg2().first()
        : transformed.arg2();
    if (!arg2.isAST(S.Distributed, 3) || !arg2.first().isSymbol() || !arg2.second().isAST()
        || !arg2.second().isContinuousDistribution() || isOfData(arg2.second())) {
      return F.NIL;
    }
    final IExpr x = arg2.first();
    final IAST dist = (IAST) arg2.second();
    final Density density = density(dist, x, engine);
    if (density == null) {
      return F.NIL;
    }
    final IAST interval = range(density.condition, x);
    if (interval.isNIL()) {
      return F.NIL;
    }
    final IExpr[] range = {interval.arg1(), interval.arg4()};
    final ISymbol y = F.Dummy("y");
    final Inverse inverse = invert(transformed.arg1(), x, y, range[0], range[1], engine);
    if (inverse == null) {
      return F.NIL;
    }
    final IExpr inside = inRange(y, inverse.from, inverse.to);
    final IExpr positive = F.And(inside, parameterAssumptions(dist, engine));
    IExpr value;
    if (isDensity) {
      value = branchDensity(density, x, inverse.value, inverse.increasing, y, engine);
      if (inverse.second != null) {
        value = F.Plus(value,
            branchDensity(density, x, inverse.second, !inverse.increasing, y, engine));
      }
    } else {
      // the distribution function between the ends of the range has one case only
      final IExpr cdf =
          engine.evaluate(F.Simplify(F.CDF(dist, x), inRange(x, range[0], range[1])));
      if (!cdf.isFree(S.CDF, true)) {
        return F.NIL;
      }
      value = F.subst(cdf, x, inverse.value);
      if (inverse.second != null) {
        final IExpr other = F.subst(cdf, x, inverse.second);
        value = inverse.increasing ? F.Subtract(value, other) : F.Subtract(other, value);
      } else if (!inverse.increasing) {
        value = F.Subtract(F.C1, value);
      }
    }
    value = engine.evaluate(F.Simplify(value, positive));
    if (!value.isFree(S.Piecewise, true) || !value.isSpecialsFree()) {
      return F.NIL;
    }
    final IASTAppendable rows = F.ListAlloc(2);
    if (isDensity && inverse.second == null) {
      // a density with values at the ends of its range has them at the ends of the new range too
      final boolean hasFirst = interval.arg2() == S.LessEqual;
      final boolean hasLast = interval.arg3() == S.LessEqual;
      final boolean hasFrom = (inverse.increasing ? hasFirst : hasLast)
          && isFiniteAt(value, y, inverse.from, engine);
      final boolean hasTo = (inverse.increasing ? hasLast : hasFirst)
          && isFiniteAt(value, y, inverse.to, engine);
      rows.append(F.List(value, inRange(y, inverse.from, hasFrom, inverse.to, hasTo)));
    } else {
      rows.append(F.List(value, inside));
    }
    if (!isDensity && !inverse.to.isInfinity()) {
      rows.append(F.List(F.C1, F.GreaterEqual(y, inverse.to)));
    }
    return F.subst(F.Piecewise(rows, F.C0), y, at);
  }

  /** The density at <code>x == branch(y)</code> times the absolute value of the slope there. */
  private static IExpr branchDensity(Density density, IExpr x, IExpr branch, boolean increasing,
      IExpr y, EvalEngine engine) {
    final IExpr slope = engine.evaluate(F.D(branch, y));
    return F.Times(F.subst(density.value, x, branch), increasing ? slope : F.Negate(slope));
  }

  private static boolean isFiniteAt(IExpr value, IExpr y, IExpr end, EvalEngine engine) {
    return !end.isDirectedInfinity()
        && engine.evalQuiet(F.subst(value, y, end)).isSpecialsFree();
  }

  private static IExpr inRange(IExpr y, IExpr from, IExpr to) {
    return inRange(y, from, false, to, false);
  }

  private static IExpr inRange(IExpr y, IExpr from, boolean hasFrom, IExpr to, boolean hasTo) {
    final IExpr below = hasTo ? F.LessEqual(y, to) : F.Less(y, to);
    if (from.isNegativeInfinity()) {
      return to.isInfinity() ? S.True : below;
    }
    final IExpr above = hasFrom ? F.GreaterEqual(y, from) : F.Greater(y, from);
    if (to.isInfinity()) {
      return above;
    }
    return hasFrom != hasTo ? F.And(above, below)
        : hasFrom ? F.LessEqual(from, y, to) : F.Less(from, y, to);
  }

  /**
   * The interval <code>{from, Less|LessEqual, Less|LessEqual, to}</code> which is described by the
   * condition of a density.
   */
  private static @AllowNIL IAST range(IExpr condition, IExpr x) {
    if (condition.isTrue()) {
      return F.List(F.CNInfinity, S.Less, S.Less, F.CInfinity);
    }
    final IAST interval = condition.isAST() ? IntervalDataSym
        .relationToIntervalSet((IAST) condition, (ISymbol) x) : F.NIL;
    if (!interval.isPresent() || !interval.isIntervalData() || interval.argSize() != 1) {
      return F.NIL;
    }
    return (IAST) interval.arg1();
  }

  /**
   * Inverts <code>g(x)</code> which is a composition of sums and products with constants, rational
   * powers, exponentials, logarithms, and sines, cosines and tangents of a monotone part, on the range <code>from..to</code> of <code>x</code>.
   */
  private static Inverse invert(IExpr g, IExpr x, IExpr y, IExpr from, IExpr to,
      EvalEngine engine) {
    if (g.equals(x)) {
      final Inverse identity = new Inverse();
      identity.value = y;
      identity.from = from;
      identity.to = to;
      return identity;
    }
    if (!g.isAST()) {
      return null;
    }
    final IAST ast = (IAST) g;
    final int index = ast.indexOf(a -> !a.isFree(x));
    if (index < 1 || ast.count(a -> !a.isFree(x)) != 1) {
      return null;
    }
    final Inverse inner = invert(ast.get(index), x, y, from, to, engine);
    if (inner == null || inner.second != null) {
      return null;
    }
    // solve outer(t) == y for t
    final IExpr t;
    boolean increasing = true;
    if (ast.isPlus() || ast.isTimes()) {
      final IExpr c = ast.removeAtCopy(index).oneIdentity1();
      if (!c.isNumericFunction(true) || !c.isRealResult()) {
        return null;
      }
      t = ast.isPlus() ? F.Subtract(y, c) : F.Divide(y, c);
      increasing = ast.isPlus() || c.isPositiveResult();
    } else if (ast.isExp()) {
      t = F.Log(y);
    } else if (ast.isLog()) {
      if (!isNonNegative(inner.from, engine)) {
        return null;
      }
      t = F.Exp(y);
    } else if (ast.isAST(S.Sin, 2) && isWithin(inner, F.CNPiHalf, F.CPiHalf, engine)) {
      t = F.ArcSin(y);
    } else if (ast.isAST(S.Sin, 2)
        && isWithin(inner, F.CPiHalf, F.Times(F.QQ(3, 2), S.Pi), engine)) {
      t = F.Subtract(S.Pi, F.ArcSin(y));
      increasing = false;
    } else if (ast.isAST(S.Cos, 2) && isWithin(inner, F.C0, S.Pi, engine)) {
      t = F.ArcCos(y);
      increasing = false;
    } else if (ast.isAST(S.Tan, 2) && isWithin(inner, F.CNPiHalf, F.CPiHalf, engine)) {
      t = F.ArcTan(y);
    } else if (ast.isPower() && index == 1 && ast.exponent().isRational()) {
      final IExpr exponent = ast.exponent();
      increasing = exponent.isPositive();
      t = F.Power(y, exponent.inverse());
      if (!isNonNegative(inner.from, engine)) {
        if (!exponent.isInteger() || !exponent.isEvenResult() || !increasing
            || !inner.from.isNegativeInfinity() || !inner.to.isInfinity()) {
          return null;
        }
        inner.second = engine.evaluate(F.subst(inner.value, y, F.Negate(t)));
        inner.from = F.C0;
      }
    } else {
      return null;
    }
    final IExpr first = limit(ast, index, inner.from, true, engine);
    final IExpr last = limit(ast, index, inner.to, false, engine);
    if (first.isNIL() || last.isNIL()) {
      return null;
    }
    inner.value = engine.evaluate(F.subst(inner.value, y, t));
    if (!increasing) {
      inner.increasing = !inner.increasing;
    }
    inner.from = increasing ? first : last;
    inner.to = increasing ? last : first;
    return inner;
  }

  /** Whether the values of the inner function lie between <code>lower</code> and <code>upper</code>. */
  private static boolean isWithin(Inverse inner, IExpr lower, IExpr upper, EvalEngine engine) {
    return engine.evalTrue(F.LessEqual(lower, inner.from))
        && engine.evalTrue(F.LessEqual(inner.to, upper));
  }

  private static boolean isNonNegative(IExpr expr, EvalEngine engine) {
    return engine.evalTrue(F.GreaterEqual(expr, F.C0));
  }

  /** The value of the outer function at an end of the range of its argument. */
  private static @AllowNIL IExpr limit(IAST outer, int index, IExpr end, boolean lower,
      EvalEngine engine) {
    if (end.isZero() && (outer.isLog() || outer.isPower() && index == 1
        && outer.exponent().isNegative())) {
      // the argument is positive
      return outer.isLog() ? F.CNInfinity : F.CInfinity;
    }
    final IExpr value = engine.evalQuiet(outer.setAtCopy(index, end));
    return value.isDirectedInfinity() || value.isRealResult() ? value : F.NIL;
  }

  // --- parameter mixtures -----------------------------------------------------------------------

  /** The mean of a distribution whose parameter is a random variable. */
  static @AllowNIL IExpr mixtureMean(IExpr mixture, EvalEngine engine) {
    final IExpr mean = engine.evaluate(F.Mean(mixture.first()));
    final IExpr parameter = mixture.second().second();
    if (parameter.isAST(S.GammaDistribution, 3) && mean.isPower() && mean.exponent().isMinusOne()
        && mean.base().equals(mixture.second().first())
        && engine.evalTrue(F.LessEqual(parameter.first(), F.C1))) {
      // the mean of the reciprocal of the parameter diverges at 0
      return S.Indeterminate;
    }
    return mean.isFree(S.Mean, true)
        ? known(F.Expectation(mean, mixture.second()), S.Expectation, engine)
        : F.NIL;
  }

  /** The variance <code>E(Var+Mean^2)-E(Mean)^2</code> of a parameter mixture. */
  static @AllowNIL IExpr mixtureVariance(IExpr mixture, EvalEngine engine) {
    final IExpr mean = engine.evaluate(F.Mean(mixture.first()));
    final IExpr variance = engine.evaluate(F.Variance(mixture.first()));
    if (!mean.isFree(S.Mean, true) || !variance.isFree(S.Variance, true)) {
      return F.NIL;
    }
    final IExpr first = known(F.Expectation(mean, mixture.second()), S.Expectation, engine);
    final IExpr second = known(F.Expectation(F.Plus(variance, F.Sqr(mean)), mixture.second()),
        S.Expectation, engine);
    return first.isNIL() || second.isNIL() || !first.isSpecialsFree() || !second.isSpecialsFree()
        ? F.NIL
        : engine.evaluate(F.Together(F.Subtract(second, F.Sqr(first))));
  }

  static boolean isMixture(IExpr expr) {
    return expr.isAST(S.ParameterMixtureDistribution, 3) && expr.first().isAST()
        && expr.second().isAST(S.Distributed, 3)
        && ((IAST) expr.first()).headInstanceOf(IDistribution.class) != null;
  }
}
