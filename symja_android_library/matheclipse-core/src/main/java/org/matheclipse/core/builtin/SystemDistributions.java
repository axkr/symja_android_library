package org.matheclipse.core.builtin;

import java.util.Arrays;
import java.util.Random;
import java.util.function.Function;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.statistics.ICDF;
import org.matheclipse.core.interfaces.statistics.IContinuousDistribution;
import org.matheclipse.core.interfaces.statistics.IDistribution;
import org.matheclipse.core.interfaces.statistics.IPDF;
import org.matheclipse.core.interfaces.statistics.IRandomVariate;
import org.matheclipse.core.interfaces.statistics.IStatistics;

/**
 * Lifetime distributions of systems built from components with independent lifetimes:
 * <code>ReliabilityDistribution</code>, <code>FailureDistribution</code> and
 * <code>StandbyDistribution</code>.
 */
public final class SystemDistributions {

  private SystemDistributions() {}

  /** The time limit of the combination of the pieces and of an integral of a convolution. */
  private static final long EXPAND_MILLIS = 2000;

  private static final long INTEGRATE_MILLIS = 4000;

  /** The moments are computed by expanding the structure into at most this many components. */
  private static final int MAX_EXPANDED_COMPONENTS = 16;

  /** A system: its Boolean structure expression and its components. */
  static final class Structure {
    final IExpr expression;
    final IExpr[] variables;
    final IExpr[] distributions;

    Structure(IExpr expression, IExpr[] variables, IExpr[] distributions) {
      this.expression = expression;
      this.variables = variables;
      this.distributions = distributions;
    }

    int indexOf(IExpr variable) {
      for (int i = 0; i < variables.length; i++) {
        if (variables[i].equals(variable)) {
          return i;
        }
      }
      return -1;
    }
  }

  /** The structure of <code>head(bexpr, {{x1, dist1}, ...})</code>, or {@code null}. */
  static Structure structure(IAST dist) {
    if (!dist.isAST2() || !dist.arg2().isList() || dist.arg2().argSize() == 0) {
      return null;
    }
    IAST components = (IAST) dist.arg2();
    int n = components.argSize();
    IExpr[] variables = new IExpr[n];
    IExpr[] distributions = new IExpr[n];
    for (int i = 0; i < n; i++) {
      IExpr component = components.get(i + 1);
      if (!component.isList2() || !component.second().isContinuousDistribution()) {
        return null;
      }
      variables[i] = component.first();
      distributions[i] = component.second();
      for (int j = 0; j < i; j++) {
        if (variables[j].equals(variables[i])) {
          return null;
        }
      }
    }
    return new Structure(dist.arg1(), variables, distributions);
  }

  /**
   * Count the occurrences of the variables in an expression built from <code>And</code>,
   * <code>Or</code> and the variables.
   *
   * @return <code>false</code> if the expression contains anything else
   */
  private static boolean count(IExpr expression, Structure s, int[] counts) {
    int i = s.indexOf(expression);
    if (i >= 0) {
      counts[i]++;
      return true;
    }
    if (expression.isAnd() || expression.isOr()) {
      for (IExpr argument : (IAST) expression) {
        if (!count(argument, s, counts)) {
          return false;
        }
      }
      return true;
    }
    return false;
  }

  /** <code>1 - p</code>, which is <code>y</code> for <code>p == 1 - y</code>. */
  private static IExpr complement(IExpr p) {
    if (p.isPlus() && p.size() == 3 && p.first().isOne() && p.second().isTimes()
        && ((IAST) p.second()).size() == 3 && p.second().first().isMinusOne()) {
      return p.second().second();
    }
    return F.Subtract(F.C1, p);
  }

  /** The probability of a read-once expression: a product for And, a complement for Or. */
  private static IExpr readOnce(IExpr expression, Structure s, IExpr[] values) {
    int i = s.indexOf(expression);
    if (i >= 0) {
      return values[i];
    }
    IAST ast = (IAST) expression;
    if (ast.isAnd()) {
      return ast.map(S.Times, a -> readOnce(a, s, values));
    }
    return F.Subtract(F.C1, ast.map(S.Times, a -> F.Subtract(F.C1, readOnce(a, s, values))));
  }

  /**
   * The probability that a positive unate Boolean expression is true when its variables are
   * independently true with the probabilities <code>values</code>. A read-once expression gives a
   * product for <code>And</code> and the complement of the product of the complements for
   * <code>Or</code>. Otherwise the expression is minimized and, if a variable still occurs more
   * than once, expanded at its most frequent variable <code>x</code>:
   * <code>p(f) = p(x)*p(f(True)) + (1-p(x))*p(f(False))</code>.
   *
   * @return {@link F#NIL} if the expression is not positive unate in the variables
   */
  private static @AllowNIL IExpr probability(IExpr expression, Structure s, IExpr[] values,
      boolean minimized, EvalEngine engine) {
    if (expression.isTrue()) {
      return F.C1;
    }
    if (expression.isFalse()) {
      return F.C0;
    }
    int[] counts = new int[values.length];
    boolean positive = count(expression, s, counts);
    if (positive) {
      int most = 0;
      for (int i = 1; i < counts.length; i++) {
        if (counts[i] > counts[most]) {
          most = i;
        }
      }
      if (counts[most] <= 1) {
        return readOnce(expression, s, values);
      }
      if (minimized) {
        IExpr variable = s.variables[most];
        IExpr high = probability(
            engine.evaluate(F.BooleanMinimize(F.subst(expression, variable, S.True))), s, values,
            true, engine);
        IExpr low = probability(
            engine.evaluate(F.BooleanMinimize(F.subst(expression, variable, S.False))), s,
            values, true, engine);
        if (high.isNIL() || low.isNIL()) {
          return F.NIL;
        }
        IExpr present = F.Times(values[most], high);
        return low.isZero() ? present : F.Plus(present, F.Times(complement(values[most]), low));
      }
    } else if (minimized) {
      return F.NIL;
    }
    return probability(engine.evaluate(F.BooleanMinimize(expression)), s, values, true, engine);
  }

  /** The minimal path (or cut) sets: the terms of the minimized expression, or {@code null}. */
  private static int[][] terms(Structure s, EvalEngine engine) {
    IExpr dnf = engine.evaluate(F.BooleanMinimize(s.expression));
    IAST disjuncts = dnf.isOr() ? (IAST) dnf : F.list(dnf);
    int[][] terms = new int[disjuncts.argSize()][];
    for (int i = 0; i < terms.length; i++) {
      IExpr term = disjuncts.get(i + 1);
      IAST conjuncts = term.isAnd() ? (IAST) term : F.list(term);
      terms[i] = new int[conjuncts.argSize()];
      for (int j = 0; j < terms[i].length; j++) {
        terms[i][j] = s.indexOf(conjuncts.get(j + 1));
        if (terms[i][j] < 0) {
          return null;
        }
      }
    }
    return terms;
  }

  /** <code>{value, condition}</code> of <code>Piecewise({{value, condition}}, 0)</code>. */
  private static IExpr[] branch(IExpr piecewise) {
    if (piecewise.isAST(S.Piecewise, 3) && piecewise.second().isZero()
        && piecewise.first().isList1() && piecewise.first().first().isList2()) {
      IExpr pair = piecewise.first().first();
      return new IExpr[] {pair.first(), pair.second()};
    }
    return null;
  }

  /**
   * <code>ReliabilityDistribution(bexpr, {{x1, dist1}, ...})</code>: the lifetime of a system which
   * works as long as <code>bexpr</code> is true, where <code>xi</code> is true while component
   * <code>i</code> works. <code>FailureDistribution(bexpr, {{x1, dist1}, ...})</code>: the
   * lifetime of a system which fails when <code>bexpr</code> becomes true, where <code>xi</code>
   * is true once component <code>i</code> has failed.
   *
   * <p>
   * The survival function of a reliability system and the CDF of a failure system are the
   * probabilities of the structure expression, with the survival functions and the CDFs of the
   * components as the probabilities of the variables. The PDF follows by the chain rule. The
   * moments of a system of components with lifetimes <code>&gt;= 0</code> are the integrals
   * <code>Integrate(t^k*SurvivalFunction(t), {t, 0, Infinity})</code> of the expanded survival
   * function.
   */
  private static final class SystemLifetime extends AbstractEvaluator
      implements IContinuousDistribution, IPDF, ICDF, IStatistics, IRandomVariate {

    /** <code>true</code> for <code>FailureDistribution</code>. */
    private final boolean failure;

    SystemLifetime(boolean failure) {
      this.failure = failure;
    }

    /** The probability of the structure with the given values of the components. */
    private static @AllowNIL IExpr structureValue(IAST dist, Structure s,
        Function<IExpr, IExpr> component, EvalEngine engine) {
      IExpr[] values = new IExpr[s.distributions.length];
      for (int i = 0; i < values.length; i++) {
        values[i] = component.apply(s.distributions[i]);
      }
      IExpr value = probability(s.expression, s, values, false, engine);
      if (value.isNIL()) {
        // The Boolean expression `1` is not positive unate.
        Errors.printMessage(dist.topHead(), "nonunate", F.list(s.expression), engine);
      }
      return value;
    }

    /** The probability of a component variable at time <code>t</code>. */
    private IExpr component(IExpr distribution, IExpr t, EvalEngine engine) {
      return engine.evaluate(
          failure ? F.CDF(distribution, t) : F.SurvivalFunction(distribution, t));
    }

    /** The structure as a polynomial in the symbols <code>y</code>. */
    private static @AllowNIL IExpr polynomial(IAST dist, Structure s, ISymbol[] y,
        EvalEngine engine) {
      int[] index = {0};
      return structureValue(dist, s, d -> y[index[0]++], engine);
    }

    private static ISymbol[] dummies(int n) {
      ISymbol[] y = new ISymbol[n];
      for (int i = 0; i < n; i++) {
        y[i] = F.Dummy("y" + (i + 1));
      }
      return y;
    }

    private static IExpr substitute(IExpr expression, ISymbol[] y, IExpr[] values) {
      IExpr result = expression;
      for (int i = 0; i < y.length; i++) {
        result = F.subst(result, y[i], values[i]);
      }
      return result;
    }

    /**
     * <code>{condition, values, densities}</code> if the CDF of every component is
     * <code>Piecewise({{value, t &gt;= l}}, 0)</code> or <code>Piecewise({{value, t &gt; l}},
     * 0)</code> with the same <code>l</code> and the PDF has a single branch, else {@code null}.
     */
    private static IExpr[][] merged(Structure s, IExpr t, EvalEngine engine) {
      int n = s.distributions.length;
      IExpr[] values = new IExpr[n];
      IExpr[] densities = new IExpr[n];
      IExpr lower = F.NIL;
      boolean strict = false;
      for (int i = 0; i < n; i++) {
        IExpr[] cdf = branch(engine.evaluate(F.CDF(s.distributions[i], t)));
        IExpr[] pdf = branch(engine.evaluate(F.PDF(s.distributions[i], t)));
        if (cdf == null || pdf == null) {
          return null;
        }
        IExpr condition = cdf[1];
        if (!(condition.isAST(S.GreaterEqual, 3) || condition.isAST(S.Greater, 3))
            || !condition.first().equals(t)
            || (lower.isPresent() && !lower.equals(condition.second()))) {
          return null;
        }
        lower = condition.second();
        strict |= condition.isAST(S.Greater, 3);
        values[i] = cdf[0];
        densities[i] = pdf[0];
      }
      IExpr condition = strict ? F.Greater(t, lower) : F.GreaterEqual(t, lower);
      return new IExpr[][] {{condition, lower, F.booleSymbol(strict)}, values, densities};
    }

    /**
     * Whether every component has a lifetime <code>&gt;= 0</code>; otherwise a message is printed.
     */
    private static boolean nonNegative(IAST dist, Structure s, EvalEngine engine) {
      for (IExpr distribution : s.distributions) {
        IExpr atZero = engine.evaluate(F.CDF(distribution, F.C0));
        if (!atZero.isZero() && atZero.isNumericFunction()
            && engine.evaluate(F.N(atZero)).evalfNaN() > 0.0) {
          // The lower domain boundary of `1` is negative.
          Errors.printMessage(dist.topHead(), "negdom", F.list(distribution), engine);
          return false;
        }
      }
      return true;
    }

    /**
     * The values of the components at <code>t</code>: their CDF for a failure system, their
     * survival function for a reliability system.
     */
    private IExpr[] values(IExpr[][] merged, Structure s, IExpr t, EvalEngine engine) {
      IExpr[] values = new IExpr[s.distributions.length];
      for (int i = 0; i < values.length; i++) {
        if (merged == null) {
          values[i] = component(s.distributions[i], t, engine);
        } else {
          values[i] = failure ? merged[1][i] : complement(merged[1][i]);
        }
      }
      return values;
    }

    /** The pieces of an expression of Piecewise functions, combined. */
    private static IExpr expanded(IExpr expression, EvalEngine engine) {
      return TimeLimits.evaluateOrNil(F.PiecewiseExpand(expression), EXPAND_MILLIS)
          .orElse(expression);
    }

    /** The CDF or the survival function of the system at <code>t</code>. */
    private @AllowNIL IExpr function(IAST dist, IExpr t, boolean cdf, EvalEngine engine) {
      Structure s = structure(dist);
      if (s == null || !nonNegative(dist, s, engine)) {
        return F.NIL;
      }
      IExpr[][] merged = merged(s, t, engine);
      IExpr[] values = values(merged, s, t, engine);
      int[] index = {0};
      IExpr value = structureValue(dist, s, d -> values[index[0]++], engine);
      if (value.isNIL()) {
        return F.NIL;
      }
      // the structure value is the CDF of a failure system, the survival function of a
      // reliability system
      IExpr result = cdf == failure ? value : complement(value);
      if (merged == null) {
        return expanded(engine.evaluate(result), engine);
      }
      if (cdf) {
        return F.Piecewise(F.list(F.list(result, merged[0][0])), F.C0);
      }
      IExpr lower = merged[0][1];
      IExpr before = merged[0][2].isTrue() ? F.LessEqual(t, lower) : F.Less(t, lower);
      return F.Piecewise(F.list(F.list(F.C1, before)), result);
    }

    @AllowNIL
    private IExpr apply(IExpr body, IExpr t, IExpr x) {
      return body.isNIL() ? F.NIL : callFunction(F.Function(F.subst(body, t, F.Slot1)), x);
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
      ISymbol t = F.Dummy("t");
      return apply(function(dist, t, true, engine), t, x);
    }

    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr x, EvalEngine engine) {
      ISymbol t = F.Dummy("t");
      return apply(function(dist, t, false, engine), t, x);
    }

    /**
     * The PDF <code>Sum(D(p, yi)*PDF(disti, t), i)</code> of the structure polynomial
     * <code>p</code>, with the component values for <code>yi</code>.
     */
    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr x, EvalEngine engine) {
      Structure s = structure(dist);
      if (s == null || !nonNegative(dist, s, engine)) {
        return F.NIL;
      }
      int n = s.distributions.length;
      ISymbol t = F.Dummy("t");
      ISymbol[] y = dummies(n);
      IExpr polynomial = polynomial(dist, s, y, engine);
      if (polynomial.isNIL()) {
        return F.NIL;
      }
      IExpr[][] merged = merged(s, t, engine);
      IExpr[] values = values(merged, s, t, engine);
      IASTAppendable sum = F.PlusAlloc(n);
      for (int i = 0; i < n; i++) {
        IExpr derivative = engine.evaluate(F.D(polynomial, y[i]));
        if (!derivative.isZero()) {
          IExpr density = merged != null ? merged[2][i] : F.PDF(s.distributions[i], t);
          sum.append(F.Times(substitute(derivative, y, values), density));
        }
      }
      IExpr density = sum.oneIdentity0();
      density = merged != null
          ? F.Piecewise(F.list(F.list(density, F.Greater(t, merged[0][1]))), F.C0)
          : expanded(engine.evaluate(density), engine);
      return apply(density, t, x);
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr q, EvalEngine engine) {
      if (!q.isReal() || structure(dist) == null) {
        return F.NIL;
      }
      double probability = ((IReal) q).doubleValue();
      if (!(probability > 0.0 && probability < 1.0)) {
        return F.NIL;
      }
      ISymbol t = F.Dummy("t");
      IExpr cdf = function(dist, t, true, engine);
      if (cdf.isNIL()) {
        return F.NIL;
      }
      double quantile = ClosedFormDistributions.bisectQuantile(
          v -> engine.evaluate(F.N(F.subst(cdf, t, F.num(v)))).evalfNaN(), probability, engine);
      return Double.isNaN(quantile) ? F.NIL : F.num(quantile);
    }

    /**
     * The terms of the expanded survival function at <code>t &gt; 0</code> of a system of
     * components with lifetimes <code>&gt;= 0</code>, or <code>null</code>.
     */
    private IExpr[] survivalTerms(IAST dist, ISymbol t, EvalEngine engine) {
      Structure s = structure(dist);
      if (s == null || s.distributions.length > MAX_EXPANDED_COMPONENTS
          || !nonNegative(dist, s, engine)) {
        return null;
      }
      int n = s.distributions.length;
      IExpr[] survival = new IExpr[n];
      for (int i = 0; i < n; i++) {
        if (!engine.evaluate(F.CDF(s.distributions[i], F.C0)).isZero()) {
          return null;
        }
        survival[i] = engine.evaluate(
            F.Refine(F.SurvivalFunction(s.distributions[i], t), F.Greater(t, F.C0)));
      }
      ISymbol[] y = dummies(n);
      IExpr polynomial = polynomial(dist, s, y, engine);
      if (polynomial.isNIL()) {
        return null;
      }
      if (failure) {
        // the survival function 1 - Q(1 - y) of the failure structure Q
        IExpr[] complements = new IExpr[n];
        for (int i = 0; i < n; i++) {
          complements[i] = F.Subtract(F.C1, y[i]);
        }
        polynomial = F.Subtract(F.C1, substitute(polynomial, y, complements));
      }
      IExpr expanded = engine.evaluate(F.Expand(polynomial));
      IAST terms = expanded.isPlus() ? (IAST) expanded : F.list(expanded);
      IExpr[] result = new IExpr[terms.argSize()];
      for (int i = 0; i < result.length; i++) {
        result[i] = engine.evaluate(substitute(terms.get(i + 1), y, survival));
        engine.checkTimeLimit();
      }
      return result;
    }

    /**
     * <code>Integrate(t^k*SurvivalFunction(t), {t, 0, Infinity})</code>, for components with
     * lifetimes <code>&gt;= 0</code>.
     */
    private @AllowNIL IExpr survivalIntegral(IAST dist, int k, EvalEngine engine) {
      ISymbol t = F.Dummy("t");
      IExpr[] terms = survivalTerms(dist, t, engine);
      if (terms == null) {
        return F.NIL;
      }
      IExpr assumptions = assumptions(structure(dist));
      IASTAppendable sum = F.PlusAlloc(terms.length);
      for (IExpr term : terms) {
        IExpr integral = laplaceMoment(term, t, k, assumptions, engine);
        if (integral.isNIL()) {
          return F.NIL;
        }
        sum.append(integral);
        engine.checkTimeLimit();
      }
      return engine.evaluate(sum.oneIdentity0());
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      return survivalIntegral(dist, 0, EvalEngine.get());
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      EvalEngine engine = EvalEngine.get();
      IExpr mean = survivalIntegral(dist, 0, engine);
      if (mean.isNIL()) {
        return F.NIL;
      }
      IExpr second = survivalIntegral(dist, 1, engine);
      if (second.isNIL()) {
        return F.NIL;
      }
      return engine.evaluate(F.Together(F.Subtract(F.Times(F.C2, second), F.Sqr(mean))));
    }

    /** <code>Log(2)/c</code> for a survival function <code>E^(-c*t)</code>. */
    @Override
    public @AllowNIL IExpr median(IAST dist) {
      EvalEngine engine = EvalEngine.get();
      ISymbol t = F.Dummy("t");
      IExpr[] terms = survivalTerms(dist, t, engine);
      if (terms == null || terms.length != 1) {
        return F.NIL;
      }
      IExpr rate = exponentialRate(terms[0], t, engine);
      return rate.isNIL() ? F.NIL : engine.evaluate(F.Divide(F.Log(F.C2), rate));
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      Structure s = structure(dist);
      return s == null ? F.NIL : assumptions(s);
    }

    /**
     * The lifetimes of the components are sampled. The lifetime of a reliability system is the
     * largest over its minimal path sets of the smallest lifetime in the set, of a failure system
     * the smallest over its minimal cut sets of the largest lifetime in the set.
     */
    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      Structure s = structure(dist);
      if (s == null) {
        return F.NIL;
      }
      EvalEngine engine = EvalEngine.get();
      int[][] terms = terms(s, engine);
      if (terms == null) {
        return F.NIL;
      }
      int n = s.distributions.length;
      double[][] lifetimes = new double[n][];
      for (int i = 0; i < n; i++) {
        lifetimes[i] = ClosedFormDistributions
            .doubles(engine.evaluate(F.RandomVariate(s.distributions[i], F.ZZ(size))));
        if (lifetimes[i] == null) {
          return F.NIL;
        }
      }
      double[] samples = new double[size];
      for (int j = 0; j < size; j++) {
        double outer = failure ? Double.POSITIVE_INFINITY : Double.NEGATIVE_INFINITY;
        for (int[] term : terms) {
          double inner = failure ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
          for (int i : term) {
            inner = failure ? Math.max(inner, lifetimes[i][j]) : Math.min(inner, lifetimes[i][j]);
          }
          outer = failure ? Math.min(outer, inner) : Math.max(outer, inner);
        }
        samples[j] = outer;
      }
      return ClosedFormDistributions.reals(samples);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /** The parameter assumptions of all components. */
  private static IExpr assumptions(Structure s) {
    IASTAppendable and = F.ast(S.And, s.distributions.length);
    for (IExpr distribution : s.distributions) {
      IDistribution d = ((IAST) distribution).headInstanceOf(IDistribution.class);
      if (d != null) {
        IExpr assumption = d.parameterAssumptions((IAST) distribution);
        if (assumption.isPresent()) {
          and.append(assumption);
        }
      }
    }
    return and.argSize() == 0 ? S.True : and.oneIdentity1();
  }

  /** <code>lambda</code> of <code>g == E^(-lambda*t)</code>, or {@link F#NIL}. */
  private static @AllowNIL IExpr exponentialRate(IExpr g, ISymbol t, EvalEngine engine) {
    if (g.isPower() && g.base().isE()) {
      IExpr exponent = g.exponent();
      IExpr slope = engine.evaluate(F.D(exponent, t));
      if (slope.isFree(t) && engine.evaluate(F.subst(exponent, t, F.C0)).isZero()) {
        return engine.evaluate(F.Negate(slope));
      }
    }
    return F.NIL;
  }

  /**
   * <code>Integrate(t^k*g, {t, 0, Infinity})</code>. For <code>g == E^(-lambda*t)</code> it is
   * <code>k!/lambda^(k+1)</code>.
   */
  private static @AllowNIL IExpr laplaceMoment(IExpr g, ISymbol t, int k, IExpr assumptions,
      EvalEngine engine) {
    IExpr coefficient = F.C1;
    IExpr exponential = g;
    if (g.isTimes()) {
      // a factor free of t
      IAST times = (IAST) g;
      IASTAppendable constant = F.TimesAlloc(times.argSize());
      IASTAppendable rest = F.TimesAlloc(times.argSize());
      for (IExpr factor : times) {
        (factor.isFree(t) ? constant : rest).append(factor);
      }
      coefficient = constant.oneIdentity1();
      exponential = rest.oneIdentity1();
    }
    IExpr lambda = exponentialRate(exponential, t, engine);
    if (lambda.isPresent()) {
      return engine.evaluate(F.Times(coefficient, F.Factorial(F.ZZ(k)),
          F.Power(lambda, F.ZZ(-(k + 1)))));
    }
    IExpr integral = engine.evaluate(F.Integrate(F.Times(F.Power(t, F.ZZ(k)), g),
        F.list(t, F.C0, F.CInfinity), F.Rule(S.Assumptions, assumptions)));
    if (integral.isAST(S.ConditionalExpression, 3)) {
      integral = integral.first();
    }
    return integral.isFree(S.Integrate) && integral.isFree(t) ? integral : F.NIL;
  }

  /**
   * <code>StandbyDistribution(dist0, {dist1, ...})</code>: the lifetime of a component which is
   * replaced by the cold standby components one after the other, the sum of the lifetimes. With
   * exponential lifetimes it is a <code>HypoexponentialDistribution</code>.
   */
  private static final class Standby extends AbstractEvaluator
      implements IContinuousDistribution, IPDF, ICDF, IStatistics, IRandomVariate {

    /** <code>{dist0, dist1, ...}</code>, or {@code null}. */
    private static IExpr[] components(IAST dist) {
      if (!dist.isAST2() || !dist.arg1().isContinuousDistribution() || !dist.arg2().isList()
          || dist.arg2().argSize() == 0) {
        return null;
      }
      IAST standby = (IAST) dist.arg2();
      IExpr[] components = new IExpr[standby.argSize() + 1];
      components[0] = dist.arg1();
      for (int i = 1; i < components.length; i++) {
        components[i] = standby.get(i);
        if (!components[i].isContinuousDistribution()) {
          return null;
        }
      }
      return components;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr[] components = components(ast);
      if (components == null) {
        return F.NIL;
      }
      IASTAppendable rates = F.ListAlloc(components.length);
      for (IExpr component : components) {
        if (!component.isAST(S.ExponentialDistribution, 2)) {
          return F.NIL;
        }
        rates.append(component.first());
      }
      return F.unaryAST1(S.HypoexponentialDistribution, rates);
    }

    /**
     * The density of the sum at <code>x &gt; 0</code>, the convolution of the densities of
     * components with lifetimes <code>&gt;= 0</code>, or {@link F#NIL}.
     */
    private static @AllowNIL IExpr convolution(IAST dist, ISymbol x, EvalEngine engine) {
      IExpr[] components = components(dist);
      if (components == null) {
        return F.NIL;
      }
      ISymbol u = F.Dummy("u");
      IExpr density = F.NIL;
      for (IExpr component : components) {
        IExpr[] piece = branch(engine.evaluate(F.PDF(component, x)));
        if (piece == null || !(piece[1].isAST(S.Greater, 3) || piece[1].isAST(S.GreaterEqual, 3))
            || !piece[1].first().equals(x) || !piece[1].second().isZero()) {
          return F.NIL;
        }
        if (density.isNIL()) {
          density = piece[0];
          continue;
        }
        density = integral(F.Times(F.subst(density, x, u),
            F.subst(piece[0], x, F.Subtract(x, u))), u, x, engine);
        if (density.isNIL()) {
          return F.NIL;
        }
      }
      return density;
    }

    /** <code>Integrate(f, {u, 0, x})</code>, or {@link F#NIL}. */
    private static @AllowNIL IExpr integral(IExpr f, ISymbol u, IExpr x, EvalEngine engine) {
      IExpr result = TimeLimits.evaluateOrNil(F.Integrate(f, F.list(u, F.C0, x)),
          INTEGRATE_MILLIS);
      if (result.isAST(S.ConditionalExpression, 3)) {
        result = result.first();
      }
      return result.isPresent() && result.isFree(S.Integrate) && result.isFree(u) ? result
          : F.NIL;
    }

    private IExpr apply(IExpr body, ISymbol t, IExpr x) {
      return callFunction(F.Function(
          F.subst(F.Piecewise(F.list(F.list(body, F.Greater(t, F.C0))), F.C0), t, F.Slot1)), x);
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr x, EvalEngine engine) {
      ISymbol t = F.Dummy("t");
      IExpr density = convolution(dist, t, engine);
      return density.isNIL() ? F.NIL : apply(density, t, x);
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
      ISymbol t = F.Dummy("t");
      IExpr density = convolution(dist, t, engine);
      if (density.isNIL()) {
        return F.NIL;
      }
      ISymbol u = F.Dummy("u");
      IExpr distribution = integral(F.subst(density, t, u), u, t, engine);
      return distribution.isNIL() ? F.NIL : apply(distribution, t, x);
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr q, EvalEngine engine) {
      return F.NIL;
    }

    private static @AllowNIL IExpr sum(IAST dist, Function<IExpr, IExpr> moment) {
      IExpr[] components = components(dist);
      if (components == null) {
        return F.NIL;
      }
      IASTAppendable sum = F.PlusAlloc(components.length);
      for (IExpr component : components) {
        sum.append(moment.apply(component));
      }
      return sum;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      return sum(dist, F::Mean);
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      return sum(dist, F::Variance);
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      IExpr[] components = components(dist);
      if (components == null) {
        return F.NIL;
      }
      IExpr[] variables = new IExpr[components.length];
      for (int i = 0; i < variables.length; i++) {
        variables[i] = F.ZZ(i + 1);
      }
      return assumptions(new Structure(S.True, variables, components));
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      IExpr[] components = components(dist);
      if (components == null) {
        return F.NIL;
      }
      EvalEngine engine = EvalEngine.get();
      double[] samples = new double[size];
      for (IExpr component : components) {
        double[] lifetimes = ClosedFormDistributions
            .doubles(engine.evaluate(F.RandomVariate(component, F.ZZ(size))));
        if (lifetimes == null) {
          return F.NIL;
        }
        for (int j = 0; j < size; j++) {
          samples[j] += lifetimes[j];
        }
      }
      return ClosedFormDistributions.reals(samples);
    }

    /** A third argument, the probability to switch to the standby components, stays inert. */
    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public int status() {
      // the switching probability is not supported
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>BirnbaumImportance(dist, t)</code> and <code>StructuralImportance(dist)</code> of a
   * <code>ReliabilityDistribution</code> or <code>FailureDistribution</code>: a list with the
   * probability for each component that the system works if and only if this component works. The
   * other components work with their probability at the time <code>t</code>, or with the probability
   * <code>1/2</code>.
   */
  private static final class Importance extends AbstractFunctionEvaluator {
    /** Whether the time is given. */
    private final boolean atTime;

    Importance(boolean atTime) {
      this.atTime = atTime;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr system = ast.arg1();
      boolean isFailure = system.isAST(S.FailureDistribution);
      Structure s = isFailure || system.isAST(S.ReliabilityDistribution)
          ? structure((IAST) system)
          : null;
      if (s == null) {
        return F.NIL;
      }
      IAST dist = (IAST) system;
      IExpr[] values = new IExpr[s.distributions.length];
      if (!atTime) {
        Arrays.fill(values, F.C1D2);
        return importances(dist, s, values, engine);
      }
      if (!SystemLifetime.nonNegative(dist, s, engine)) {
        return F.NIL;
      }
      IExpr t = ast.arg2();
      SystemLifetime lifetime = new SystemLifetime(isFailure);
      IExpr[][] merged = SystemLifetime.merged(s, t, engine);
      IExpr result = importances(dist, s, lifetime.values(merged, s, t, engine), engine);
      if (result.isNIL() || merged == null) {
        return result.isNIL() ? F.NIL
            : ((IAST) result).map(x -> SystemLifetime.expanded(x, engine));
      }
      // before the first failure is possible
      Arrays.fill(values, isFailure ? F.C0 : F.C1);
      IAST before = (IAST) importances(dist, s, values, engine);
      return F.mapList((IAST) result, (x, i) -> engine.evaluate(
          F.Piecewise(F.list(F.list(x, merged[0][0])), before.get(i))));
    }

    private static @AllowNIL IExpr importances(IAST dist, Structure s, IExpr[] values,
        EvalEngine engine) {
      IASTAppendable result = F.ListAlloc(values.length);
      for (IExpr variable : s.variables) {
        IExpr high = probability(F.subst(s.expression, variable, S.True), s, values, engine);
        IExpr low = probability(F.subst(s.expression, variable, S.False), s, values, engine);
        if (high.isNIL() || low.isNIL()) {
          // The Boolean expression `1` is not positive unate.
          return Errors.printMessage(dist.topHead(), "nonunate", F.list(s.expression), engine);
        }
        result.append(engine.evaluate(F.Subtract(high, low)));
      }
      return result;
    }

    private static @AllowNIL IExpr probability(IExpr expression, Structure s, IExpr[] values,
        EvalEngine engine) {
      return SystemDistributions.probability(engine.evaluate(expression), s, values, false,
          engine);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return atTime ? ARGS_2_2 : ARGS_1_1;
    }
  }

  private static class Initializer {
    private static void init() {
      S.BirnbaumImportance.setEvaluator(new Importance(true));
      S.StructuralImportance.setEvaluator(new Importance(false));
      S.ReliabilityDistribution.setEvaluator(new SystemLifetime(false));
      S.FailureDistribution.setEvaluator(new SystemLifetime(true));
      S.StandbyDistribution.setEvaluator(new Standby());
    }
  }

  public static void initialize() {
    Initializer.init();
  }
}
