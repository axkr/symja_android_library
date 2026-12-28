package org.matheclipse.core.builtin;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.statistics.IDistribution;

/**
 * The moments, cumulants and generating functions of
 * <code>TransformedDistribution(expr, {x1 \[Distributed] dist1, x2 \[Distributed] dist2, ...})</code>
 * for independent random variables.
 *
 * <p>
 * If <code>expr</code> is the linear combination <code>shift + c1*x1 + c2*x2 + ...</code>, the
 * cumulants add up and the generating functions multiply. The moments of every other expression are
 * expectations over the random variables.
 */
final class TransformedDistributionMoments {

  /** The time limit of an expectation or a cumulant in milliseconds. */
  private static final long EXPECTATION_MILLIS = 5000;

  /** The linear combination <code>shift + Sum(c(i)*x(i))</code> of random variables. */
  private static final class LinearCombination {
    final IExpr shift;
    /** The coefficients, in the order of the random variables. */
    final IExpr[] coefficients;
    /** The distributions of the random variables. */
    final IExpr[] distributions;

    LinearCombination(IExpr shift, IExpr[] coefficients, IExpr[] distributions) {
      this.shift = shift;
      this.coefficients = coefficients;
      this.distributions = distributions;
    }
  }

  /** <code>true</code> for <code>TransformedDistribution(expr, variables)</code>. */
  static boolean isTransformed(IExpr expr) {
    return expr.isAST(S.TransformedDistribution, 3);
  }

  /**
   * The list of the <code>x \[Distributed] dist</code> of a transformed distribution.
   *
   * @return {@link F#NIL} if a random variable isn't a symbol or is given twice, if a distribution
   *         depends on a random variable or if the parameters of a distribution are invalid
   */
  private static @AllowNIL IAST independentVariables(IExpr transformed) {
    if (!isTransformed(transformed)) {
      return F.NIL;
    }
    IExpr arg2 = transformed.second();
    IAST variables = arg2.isList() ? (IAST) arg2 : F.list(arg2);
    if (variables.isEmpty()) {
      return F.NIL;
    }
    Set<IExpr> symbols = new HashSet<>();
    for (IExpr distributed : variables) {
      if (!distributed.isAST(S.Distributed, 3) || !distributed.first().isSymbol()
          || !symbols.add(distributed.first())) {
        return F.NIL;
      }
    }
    for (IExpr distributed : variables) {
      if (!distributed.second().isFree(symbols::contains, true)
          || !isValidDistribution(distributed.second())) {
        return F.NIL;
      }
    }
    return variables;
  }

  /**
   * The parameters of the distribution aren't known to be invalid. An invalid one prints the
   * message of the distribution, if it has one.
   */
  private static boolean isValidDistribution(IExpr distribution) {
    if (!distribution.isDistribution()) {
      // a list of data or a transformed distribution
      return true;
    }
    IDistribution evaluator = ((IAST) distribution).headInstanceOf(IDistribution.class);
    return evaluator == null || (evaluator.checkParameters((IAST) distribution).isPresent()
        && !EvalEngine.get().evaluate(F.unaryAST1(S.DistributionParameterQ, distribution))
            .isFalse());
  }

  /** The expression is known to be a complex number or has one in it. */
  static boolean isComplexValued(IExpr expr, EvalEngine engine) {
    if (expr.isFree(x -> x.isNumber() && !x.isReal() || x.isPower(), false)) {
      return false;
    }
    if (expr.isNumericFunction(true)) {
      IExpr value = engine.evalN(expr);
      return value.isNumber() && !((INumber) value).im().isZero();
    }
    return !expr.isFree(x -> x.isNumber() && !x.isReal(), false);
  }

  /**
   * The transformation as a linear combination of independent random variables.
   *
   * @return <code>null</code> if the transformation isn't linear, if it is a list or if a
   *         coefficient is a complex number
   */
  private static LinearCombination linearCombination(IExpr transformed, EvalEngine engine) {
    IAST variables = independentVariables(transformed);
    if (variables.isNIL()) {
      return null;
    }
    final int n = variables.argSize();
    IExpr expr = transformed.first();
    IExpr expanded = engine.evaluate(F.Expand(expr));
    if (!expanded.isFree(S.List)) {
      // a vector of random variables has a multivariate distribution
      return null;
    }
    IExpr[] coefficients = new IExpr[n];
    IExpr[] distributions = new IExpr[n];
    IASTAppendable rest = F.PlusAlloc(n + 1);
    rest.append(expanded);
    for (int i = 0; i < n; i++) {
      IExpr x = variables.get(i + 1).first();
      IExpr c = engine.evaluate(F.Coefficient(expanded, x));
      if (!isFreeOfVariables(c, variables) || isComplexValued(c, engine)) {
        return null;
      }
      coefficients[i] = c;
      distributions[i] = variables.get(i + 1).second();
      rest.append(F.Times(F.CN1, c, x));
    }
    IExpr shift = engine.evaluate(F.Expand(rest));
    if (!isFreeOfVariables(shift, variables) || isComplexValued(shift, engine)) {
      return null;
    }
    return new LinearCombination(shift, coefficients, distributions);
  }

  private static boolean isFreeOfVariables(IExpr expr, IAST variables) {
    for (IExpr distributed : variables) {
      if (!expr.isFree(distributed.first(), true)) {
        return false;
      }
    }
    return true;
  }

  /**
   * The distribution of a linear combination of independent random variables, if it stays in the
   * family of their distributions: a sum of normal variables is normal.
   *
   * @return {@link F#NIL} if the family isn't known to be closed under this combination
   */
  static @AllowNIL IExpr closedFamily(IAST transformed, EvalEngine engine) {
    IAST variables = independentVariables(transformed);
    if (variables.isNIL()) {
      return F.NIL;
    }
    IExpr family = variables.arg1().second().head();
    boolean stable = family == S.NormalDistribution || family == S.CauchyDistribution;
    boolean additive = family == S.PoissonDistribution || family == S.ChiSquareDistribution
        || family == S.GammaDistribution || COMMON_PARAMETER_FAMILIES.containsKey(family);
    if (!stable && !additive) {
      return F.NIL;
    }
    LinearCombination sum = linearCombination(transformed, engine);
    if (sum == null) {
      return F.NIL;
    }
    return stable ? stableFamily(sum, family) : additiveFamily(sum, family);
  }

  /**
   * The distribution of the sum of variables with the same second parameter, by the family of one
   * variable: the number of successes of Bernoulli variables is binomial, the number of failures
   * before the successes of geometric variables is negative binomial, and the time up to the events
   * of exponential variables has an Erlang distribution.
   */
  private static final Map<IExpr, IBuiltInSymbol> COMMON_PARAMETER_FAMILIES = Map.of( //
      S.BernoulliDistribution, S.BinomialDistribution, //
      S.BinomialDistribution, S.BinomialDistribution, //
      S.GeometricDistribution, S.NegativeBinomialDistribution, //
      S.NegativeBinomialDistribution, S.NegativeBinomialDistribution, //
      S.ExponentialDistribution, S.ErlangDistribution, //
      S.ErlangDistribution, S.ErlangDistribution);

  /** A linear combination of normal or of Cauchy variables has the same kind of distribution. */
  private static @AllowNIL IExpr stableFamily(LinearCombination sum, IExpr family) {
    final int n = sum.distributions.length;
    boolean normal = family == S.NormalDistribution;
    IASTAppendable location = F.PlusAlloc(n + 1);
    IASTAppendable scale = F.PlusAlloc(n);
    location.append(sum.shift);
    for (int i = 0; i < n; i++) {
      IExpr dist = sum.distributions[i];
      IExpr c = sum.coefficients[i];
      if (!dist.isAST(family, 3) || c.isZero()) {
        return F.NIL;
      }
      location.append(F.Times(c, dist.first()));
      scale.append(normal ? F.Sqr(F.Times(c, dist.second())) : F.Times(F.Abs(c), dist.second()));
    }
    return normal ? F.NormalDistribution(location, F.Sqrt(scale))
        : F.binaryAST2(S.CauchyDistribution, location, scale);
  }

  /**
   * The sum of Poisson or chi-square variables, of gamma variables with the same scale or of
   * variables of {@link #COMMON_PARAMETER_FAMILIES} with the same probability or rate, and the
   * difference of Poisson variables.
   */
  private static @AllowNIL IExpr additiveFamily(LinearCombination sum, IExpr family) {
    final int n = sum.distributions.length;
    if (!sum.shift.isZero()) {
      return F.NIL;
    }
    if (family == S.PoissonDistribution) {
      return poissonFamily(sum);
    }
    final IBuiltInSymbol sumFamily = COMMON_PARAMETER_FAMILIES.get(family);
    IExpr common = F.NIL;
    IASTAppendable total = F.PlusAlloc(n);
    for (int i = 0; i < n; i++) {
      IExpr dist = sum.distributions[i];
      if (!sum.coefficients[i].isOne()) {
        return F.NIL;
      }
      if (family == S.ChiSquareDistribution) {
        if (!dist.isAST(family, 2)) {
          return F.NIL;
        }
        total.append(dist.first());
        continue;
      }
      IExpr parameter;
      if (dist.isAST1() && sumFamily != null && dist.head() != sumFamily
          && COMMON_PARAMETER_FAMILIES.get(dist.head()) == sumFamily) {
        // a single trial or event
        total.append(F.C1);
        parameter = dist.first();
      } else if (dist.isAST(sumFamily == null ? family : sumFamily, 3)) {
        total.append(dist.first());
        parameter = dist.second();
      } else {
        return F.NIL;
      }
      if (common.isNIL()) {
        common = parameter;
      } else if (!common.equals(parameter)) {
        return F.NIL;
      }
    }
    return family == S.ChiSquareDistribution ? F.unaryAST1(family, total)
        : F.binaryAST2(sumFamily == null ? family : sumFamily, total, common);
  }

  /**
   * The sum of Poisson variables is a Poisson variable, the difference of two such sums has a
   * Skellam distribution.
   */
  private static @AllowNIL IExpr poissonFamily(LinearCombination sum) {
    final int n = sum.distributions.length;
    IASTAppendable positive = F.PlusAlloc(n);
    IASTAppendable negative = F.PlusAlloc(n);
    for (int i = 0; i < n; i++) {
      IExpr dist = sum.distributions[i];
      IExpr c = sum.coefficients[i];
      if (!dist.isAST(S.PoissonDistribution, 2) || !(c.isOne() || c.isMinusOne())) {
        return F.NIL;
      }
      (c.isOne() ? positive : negative).append(dist.first());
    }
    if (positive.isEmpty()) {
      return F.NIL;
    }
    return negative.isEmpty() ? F.unaryAST1(S.PoissonDistribution, positive)
        : F.binaryAST2(S.SkellamDistribution, positive, negative);
  }

  /**
   * <code>E(f(expr))</code> over the random variables.
   *
   * @return {@link F#NIL} if the expectation stays unevaluated or takes too long
   */
  private static @AllowNIL IExpr expectation(IExpr expr, IAST variables) {
    return expectation(S.Expectation, expr, variables);
  }

  private static @AllowNIL IExpr expectation(IBuiltInSymbol head, IExpr expr, IAST variables) {
    IExpr value = TimeLimits.evaluateOrNil(
        F.binaryAST2(head, expr, variables.isAST1() ? variables.arg1() : variables),
        EXPECTATION_MILLIS);
    return value.isPresent() && value.isFree(head) ? value : F.NIL;
  }

  /**
   * <code>E(expr)</code> for a variable <code>y</code> with a transformed distribution: the
   * expectation of <code>expr</code> with the transformation in place of <code>y</code>.
   *
   * @param head <code>Expectation</code> or <code>NExpectation</code>
   * @return {@link F#NIL} if the expectation stays unevaluated or takes too long
   */
  static @AllowNIL IExpr expectationOf(IBuiltInSymbol head, IExpr expr, IExpr y,
      IExpr transformed) {
    IAST variables = independentVariables(transformed);
    if (variables.isNIL() || !y.isSymbol()) {
      return F.NIL;
    }
    IExpr transformation = transformed.first();
    IASTAppendable renamed = F.ListAlloc(variables.argSize());
    for (IExpr distributed : variables) {
      // a random variable is local, while the same symbol may be a parameter of the expression
      final IExpr x = F.Dummy("x");
      transformation = F.subst(transformation, distributed.first(), x);
      renamed.append(F.binaryAST2(S.Distributed, x, distributed.second()));
    }
    IExpr value = expectation(head, F.subst(expr, y, transformation), renamed);
    return value.isPresent() && isFreeOfVariables(value, renamed) ? value : F.NIL;
  }

  /**
   * The sum <code>initial + Sum(c(i)^r * head(dist(i)))</code>.
   *
   * @param head <code>Mean</code>, <code>Variance</code>, or <code>Cumulant</code> of order
   *        <code>r</code>
   * @return {@link F#NIL} if a term stays unevaluated
   */
  private static @AllowNIL IExpr weightedSum(LinearCombination sum, IExpr initial,
      IBuiltInSymbol head, int r, EvalEngine engine) {
    final int n = sum.distributions.length;
    IASTAppendable result = F.PlusAlloc(n + 1);
    result.append(initial);
    for (int i = 0; i < n; i++) {
      if (sum.coefficients[i].isZero()) {
        continue;
      }
      IExpr dist = sum.distributions[i];
      IExpr value;
      if (head == S.Cumulant) {
        value = cumulantOf(dist, r, engine);
      } else if (head == S.Variance && dist.isList()) {
        // the data are the distribution, and no sample of it
        value = engine.evaluate(F.CentralMoment(dist, F.C2));
      } else {
        value = engine.evaluate(F.unaryAST1(head, dist));
      }
      if (value.isNIL() || !value.isFree(head) || !value.isFree(S.Mean)
          || !value.isFree(S.CentralMoment)) {
        return F.NIL;
      }
      result.append(F.Times(F.Power(sum.coefficients[i], F.ZZ(r)), value));
    }
    return engine.evaluate(result);
  }

  /**
   * The cumulant of order <code>r</code> of a single distribution. With numeric parameters the
   * third and the fourth one come from the skewness and the kurtosis, where they have a closed
   * form.
   *
   * @return {@link F#NIL} if it takes too long; it can stay unevaluated
   */
  private static @AllowNIL IExpr cumulantOf(IExpr dist, int r, EvalEngine engine) {
    if ((r == 3 || r == 4) && dist.isDistribution()
        && ((IAST) dist).forAll(x -> x.isNumericFunction(true))) {
      IBuiltInSymbol head = r == 3 ? S.Skewness : S.Kurtosis;
      IExpr ratio = engine.evaluate(F.unaryAST1(head, dist));
      IExpr variance = engine.evaluate(F.Variance(dist));
      if (ratio.isFree(head) && variance.isFree(S.Variance) && !ratio.isIndeterminate()
          && ratio.isFree(S.CentralMoment)) {
        return engine.evaluate(r == 3 ? F.Times(ratio, F.Power(variance, F.QQ(3, 2)))
            : F.Times(F.Subtract(ratio, F.C3), F.Sqr(variance)));
      }
    }
    return TimeLimits.evaluateOrNil(F.binaryAST2(S.Cumulant, dist, F.ZZ(r)), EXPECTATION_MILLIS);
  }

  /** The mean, or {@link F#NIL} if it isn't found. */
  static @AllowNIL IExpr mean(IExpr transformed, EvalEngine engine) {
    IAST variables = independentVariables(transformed);
    if (variables.isNIL()) {
      return F.NIL;
    }
    if (variables.argSize() > 1) {
      LinearCombination sum = linearCombination(transformed, engine);
      if (sum != null) {
        IExpr mean = weightedSum(sum, sum.shift, S.Mean, 1, engine);
        if (mean.isPresent()) {
          return mean;
        }
      }
    }
    return expectation(transformed.first(), variables);
  }

  /** The variance, or {@link F#NIL} if it isn't found. */
  static @AllowNIL IExpr variance(IExpr transformed, EvalEngine engine) {
    IAST variables = independentVariables(transformed);
    if (variables.isNIL()) {
      return F.NIL;
    }
    if (variables.argSize() > 1) {
      LinearCombination sum = linearCombination(transformed, engine);
      if (sum != null) {
        IExpr variance = weightedSum(sum, F.C0, S.Variance, 2, engine);
        if (variance.isPresent()) {
          return variance;
        }
      }
    }
    return centralMoment(transformed, F.C2, engine);
  }

  /** <code>E(expr^r)</code>, or {@link F#NIL} if it isn't found. */
  static @AllowNIL IExpr moment(IExpr transformed, IExpr r, EvalEngine engine) {
    IAST variables = independentVariables(transformed);
    if (variables.isNIL() || !r.isInteger() || r.isNegative()) {
      return F.NIL;
    }
    return r.isZero() ? F.C1 : expectation(F.Power(transformed.first(), r), variables);
  }

  /** <code>E((expr-mean)^r)</code>, or {@link F#NIL} if it isn't found. */
  static @AllowNIL IExpr centralMoment(IExpr transformed, IExpr r, EvalEngine engine) {
    IAST variables = independentVariables(transformed);
    if (variables.isNIL() || !r.isInteger() || r.isNegative()) {
      return F.NIL;
    }
    if (r.isZero()) {
      return F.C1;
    }
    if (isComplexValued(transformed.first(), engine)) {
      // E((z-mean)^r) isn't the central moment of a complex random variable
      return F.NIL;
    }
    final int order = r.toIntDefault();
    if (variables.argSize() > 1 && (order == 3 || order == 4)
        && linearCombination(transformed, engine) != null) {
      // the expectation of the expanded power has the same integrals
      return centralMomentOfCumulants(transformed, order, engine);
    }
    IExpr mean = mean(transformed, engine);
    return mean.isPresent()
        ? expectation(F.Power(F.Subtract(transformed.first(), mean), r), variables)
        : F.NIL;
  }

  /**
   * The third or the fourth central moment of a linear combination from its cumulants,
   * <code>k3</code> and <code>k4+3*k2^2</code>.
   *
   * @return {@link F#NIL} if a cumulant isn't found
   */
  private static @AllowNIL IExpr centralMomentOfCumulants(IExpr transformed, int r,
      EvalEngine engine) {
    IExpr cumulant = cumulant(transformed, r, engine);
    if (cumulant.isNIL() || r == 3) {
      return cumulant;
    }
    IExpr variance = variance(transformed, engine);
    return variance.isPresent()
        ? engine.evaluate(F.Plus(cumulant, F.Times(F.C3, F.Sqr(variance))))
        : F.NIL;
  }

  /**
   * The cumulant of order <code>r &gt; 0</code> of a linear combination of independent random
   * variables, <code>Sum(c(i)^r * Cumulant(dist(i), r))</code>.
   *
   * @return {@link F#NIL} for another transformation or if a cumulant stays unevaluated
   */
  static @AllowNIL IExpr cumulant(IExpr transformed, int r, EvalEngine engine) {
    LinearCombination sum = linearCombination(transformed, engine);
    return sum == null ? F.NIL
        : weightedSum(sum, r == 1 ? sum.shift : F.C0, S.Cumulant, r, engine);
  }

  /**
   * The generating function of a linear combination of independent random variables: the product of
   * the generating functions of the variables. The moment generating function of another sum of
   * functions of one variable each is the product of the expectations of
   * <code>E^(t*f(x))</code>.
   *
   * @param head <code>MomentGeneratingFunction</code> or <code>CharacteristicFunction</code>, with
   *        the arguments <code>c(i)*t</code>, or <code>FactorialMomentGeneratingFunction</code>
   *        with the arguments <code>t^c(i)</code>
   * @return {@link F#NIL} for another transformation or if a generating function stays unevaluated
   */
  static @AllowNIL IExpr generatingFunction(IExpr transformed, IBuiltInSymbol head, IExpr t,
      EvalEngine engine) {
    LinearCombination sum = linearCombination(transformed, engine);
    if (sum == null) {
      return head == S.MomentGeneratingFunction ? separatedGeneratingFunction(transformed, t, engine)
          : F.NIL;
    }
    boolean factorial = head == S.FactorialMomentGeneratingFunction;
    final int n = sum.distributions.length;
    IASTAppendable product = F.TimesAlloc(n + 1);
    if (!sum.shift.isZero()) {
      product.append(factorial ? F.Power(t, sum.shift)
          : F.Exp(F.Times(head == S.CharacteristicFunction ? F.CI : F.C1, t, sum.shift)));
    }
    for (int i = 0; i < n; i++) {
      if (sum.coefficients[i].isZero()) {
        continue;
      }
      IExpr argument =
          factorial ? F.Power(t, sum.coefficients[i]) : F.Times(sum.coefficients[i], t);
      IExpr value = engine.evaluate(F.binaryAST2(head, sum.distributions[i], argument));
      if (!value.isFree(head)) {
        return F.NIL;
      }
      product.append(value);
    }
    return product.oneIdentity1();
  }

  /**
   * The moment generating function of <code>f1(x1)+f2(x2)+...</code>. It is the formal closed form
   * without the condition for <code>t</code>.
   *
   * @return {@link F#NIL} if a term depends on more than one variable or if an expectation isn't
   *         found
   */
  private static @AllowNIL IExpr separatedGeneratingFunction(IExpr transformed, IExpr t,
      EvalEngine engine) {
    IAST variables = independentVariables(transformed);
    if (variables.isNIL() || !isFreeOfVariables(t, variables)) {
      return F.NIL;
    }
    IExpr expanded = engine.evaluate(F.Expand(transformed.first()));
    if (!expanded.isFree(S.List) || isComplexValued(expanded, engine)) {
      return F.NIL;
    }
    if (t.isZero()) {
      return t.isInexactNumber() ? F.CD1 : F.C1;
    }
    final int n = variables.argSize();
    IASTAppendable[] parts = new IASTAppendable[n + 1];
    for (int i = 0; i <= n; i++) {
      parts[i] = F.PlusAlloc(4);
    }
    for (IExpr term : expanded.isPlus() ? (IAST) expanded : F.list(expanded)) {
      int owner = 0;
      for (int i = 1; i <= n; i++) {
        if (!term.isFree(variables.get(i).first(), true)) {
          if (owner != 0) {
            return F.NIL;
          }
          owner = i;
        }
      }
      parts[owner].append(term);
    }
    IASTAppendable product = F.TimesAlloc(n + 1);
    product.append(F.Exp(F.Times(t, parts[0].oneIdentity0())));
    for (int i = 1; i <= n; i++) {
      if (parts[i].isEmpty()) {
        continue;
      }
      IAST distributed = (IAST) variables.get(i);
      IExpr part = parts[i].oneIdentity0();
      IExpr value;
      if (n > 1) {
        // a linear part has the generating function of its distribution
        value = engine.evaluate(F.binaryAST2(S.MomentGeneratingFunction,
            F.binaryAST2(S.TransformedDistribution, part, distributed), t));
        if (!value.isFree(S.MomentGeneratingFunction)) {
          return F.NIL;
        }
      } else {
        value = expectation(F.Exp(F.Times(t, part)), F.list(distributed));
        if (value.isNIL()) {
          return F.NIL;
        }
        if (value.isConditionalExpression()) {
          value = value.first();
        }
        if (!value.isFree(S.ConditionalExpression) || !value.isFree(S.Piecewise)
            || !value.isFree(x -> x.isDirectedInfinity() || x.isIndeterminate(), true)) {
          return F.NIL;
        }
      }
      product.append(value);
    }
    return product.oneIdentity1();
  }

  private TransformedDistributionMoments() {}

  /**
   * The <code>q</code>-quantile of <code>shift + c*x</code> for a random variable <code>x</code>:
   * <code>shift + c*InverseCDF(dist, q)</code> for a positive <code>c</code> and
   * <code>shift + c*InverseCDF(dist, 1-q)</code> for a negative one, whose distribution function is
   * reversed.
   *
   * @return {@link F#NIL} if the transformation isn't linear in one random variable, if the sign of
   *         the coefficient isn't known, if a distribution which isn't continuous is reversed or if
   *         the quantile of <code>x</code> isn't found
   */
  static @AllowNIL IExpr inverseCDF(IExpr transformed, IExpr q, EvalEngine engine) {
    if (q.isReal() && (((IReal) q).isLT(F.C0) || ((IReal) q).isGT(F.C1))) {
      return F.NIL;
    }
    return scaled(transformed, engine, (dist, increasing) -> engine
        .evaluate(F.InverseCDF(dist, increasing ? q : F.Subtract(F.C1, q))));
  }

  /**
   * The distribution function of <code>shift + c*x</code> for a random variable <code>x</code> at
   * <code>y</code>: the one of <code>x</code> at <code>(y-shift)/c</code> for a positive
   * <code>c</code>, and what is left of 1 for a negative one and a continuous distribution.
   *
   * @return {@link F#NIL} if the transformation isn't linear in one random variable, if the sign of
   *         the coefficient isn't known, if a distribution which isn't continuous is reversed or if
   *         the distribution function of <code>x</code> isn't found
   */
  static @AllowNIL IExpr cdf(IExpr transformed, IExpr y, EvalEngine engine) {
    final LinearCombination linear = linearCombination(transformed, engine);
    final int direction = direction(linear, engine);
    if (direction == 0 || y.isList()) {
      return F.NIL;
    }
    final IExpr x = engine.evaluate(F.Divide(F.Subtract(y, linear.shift), linear.coefficients[0]));
    final IExpr value = engine.evaluate(F.CDF(linear.distributions[0], x));
    if (!value.isFree(S.CDF, true) || !value.isSpecialsFree()) {
      return F.NIL;
    }
    return direction > 0 ? value : engine.evaluate(F.Subtract(F.C1, value));
  }

  /**
   * <code>1</code> if <code>shift + c*x</code> increases with its random variable <code>x</code>,
   * <code>-1</code> if it decreases with a continuous one, and <code>0</code> if the sign of
   * <code>c</code> isn't known or if there isn't exactly one random variable.
   */
  private static int direction(LinearCombination linear, EvalEngine engine) {
    if (linear == null || linear.coefficients.length != 1) {
      return 0;
    }
    final IExpr c = linear.coefficients[0];
    if (engine.evaluate(F.Greater(c, F.C0)).isTrue()) {
      return 1;
    }
    return linear.distributions[0].isContinuousDistribution()
        && engine.evaluate(F.Less(c, F.C0)).isTrue() ? -1 : 0;
  }

  /** The median of <code>shift + c*x</code> for a random variable <code>x</code>. */
  static @AllowNIL IExpr median(IExpr transformed, EvalEngine engine) {
    return scaled(transformed, engine, (dist, increasing) -> engine.evaluate(F.Median(dist)));
  }

  /**
   * <code>shift + c*quantile(dist, c > 0)</code> for the transformation <code>shift + c*x</code> of
   * one random variable with the distribution <code>dist</code>.
   */
  private static @AllowNIL IExpr scaled(IExpr transformed, EvalEngine engine,
      BiFunction<IExpr, Boolean, IExpr> quantile) {
    final LinearCombination linear = linearCombination(transformed, engine);
    final int direction = direction(linear, engine);
    if (direction == 0) {
      return F.NIL;
    }
    final IExpr value = quantile.apply(linear.distributions[0], direction > 0);
    return value.isFree(x -> x == S.InverseCDF || x == S.Quantile || x == S.Median, true)
        && value.isSpecialsFree() || value.isDirectedInfinity()
            ? engine.evaluate(F.Plus(linear.shift, F.Times(linear.coefficients[0], value)))
            : F.NIL;
  }
}
