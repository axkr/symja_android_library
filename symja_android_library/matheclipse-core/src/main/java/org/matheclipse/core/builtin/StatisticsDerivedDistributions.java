package org.matheclipse.core.builtin;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.util.DistributionRegion;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.statistics.ICDF;
import org.matheclipse.core.interfaces.statistics.ICentralMoment;
import org.matheclipse.core.interfaces.statistics.ICovariance;
import org.matheclipse.core.interfaces.statistics.IContinuousDistribution;
import org.matheclipse.core.interfaces.statistics.IDiscreteDistribution;
import org.matheclipse.core.interfaces.statistics.IDistribution;
import org.matheclipse.core.interfaces.statistics.IPDF;
import org.matheclipse.core.interfaces.statistics.IRandomVariate;
import org.matheclipse.core.interfaces.statistics.IStatistics;

/**
 * Distributions which are derived from other distributions or from an explicit density:
 * {@link S#ProbabilityDistribution}, {@link S#TransformedDistribution},
 * {@link S#MixtureDistribution}, {@link S#ParameterMixtureDistribution},
 * {@link S#ProductDistribution}, {@link S#CensoredDistribution},
 * {@link S#TruncatedDistribution}, {@link S#SplicedDistribution},
 * {@link S#MatrixPropertyDistribution} and {@link S#SmoothKernelDistribution}.
 */
public class StatisticsDerivedDistributions {

  private static class Initializer {

    private static void init() {
      S.CensoredDistribution.setEvaluator(new CensoredDistribution());
      S.MatrixPropertyDistribution.setEvaluator(new MatrixPropertyDistribution());
      S.MixtureDistribution.setEvaluator(new MixtureDistribution());
      S.ParameterMixtureDistribution.setEvaluator(new ParameterMixtureDistribution());
      S.ProbabilityDistribution.setEvaluator(new ProbabilityDistribution());
      S.ProductDistribution.setEvaluator(new ProductDistribution());
      S.TransformedDistribution.setEvaluator(new TransformedDistribution());
      S.TruncatedDistribution.setEvaluator(new TruncatedDistribution());
      S.DataDistribution.setEvaluator(new DataDistribution());
      S.EmpiricalDistribution.setEvaluator(new EmpiricalDistribution());
      S.HistogramDistribution.setEvaluator(new HistogramDistribution());
      S.KernelMixtureDistribution.setEvaluator(new KernelMixtureDistribution());
      S.SmoothKernelDistribution.setEvaluator(new SmoothKernelDistribution());
      S.SplicedDistribution.setEvaluator(new SplicedDistribution());
    }
  }

  /**
   * <code>ProbabilityDistribution(pdf, {x, xmin, xmax})</code> - a distribution defined by an
   * explicit probability density function.
   */
  public static final class ProbabilityDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics, IRandomVariate {

    /** The iterator specification <code>{x, xmin, xmax}</code> of the (first) variable. */
    private static IAST iterator(IAST dist) {
      if (dist.size() >= 3 && dist.arg2().isList3()) {
        return (IAST) dist.arg2();
      }
      return null;
    }

    /** The number of cells of the table of the numeric cumulative distribution function. */
    private static final int SAMPLER_CELLS = 8192;

    /**
     * Samples of a univariate density by inverse transform sampling on a table of its numeric
     * cumulative distribution function. An infinite range is mapped onto a bounded one with
     * <code>x = c + s*t/(1-t^2)</code> (or <code>x = c + s*t/(1-t)</code> for a half-infinite
     * range), centered at the largest value of the density found on a coarse search and scaled by
     * the width of that peak.
     */
    @Override
    public @AllowNIL IExpr randomVariate(java.util.Random random, IAST dist, int size) {
      IAST iterator = iterator(dist);
      if (iterator == null || !dist.isAST2() || !iterator.arg1().isSymbol()) {
        return F.NIL;
      }
      EvalEngine engine = EvalEngine.get();
      final ISymbol x = (ISymbol) iterator.arg1();
      double lo = iterator.arg2().isNegativeInfinity() ? Double.NEGATIVE_INFINITY
          : iterator.arg2().evalfNaN();
      double hi = iterator.arg3().isInfinity() ? Double.POSITIVE_INFINITY
          : iterator.arg3().evalfNaN();
      if (Double.isNaN(lo) || Double.isNaN(hi) || !(lo < hi)) {
        return F.NIL;
      }
      final org.matheclipse.core.generic.UnaryNumerical pdf;
      try {
        pdf = new org.matheclipse.core.generic.UnaryNumerical(dist.arg1(), x, Double.NaN, engine);
      } catch (RuntimeException rex) {
        return F.NIL;
      }
      java.util.function.DoubleUnaryOperator density = value -> {
        double d = pdf.value(value);
        return Double.isFinite(d) && d > 0.0 ? d : 0.0;
      };
      // a coarse search for the peak of the density
      double center = Double.isFinite(lo) ? (Double.isFinite(hi) ? 0.5 * (lo + hi) : lo) : hi;
      if (!Double.isFinite(center)) {
        center = 0.0;
      }
      double peakX = center;
      double peak = density.applyAsDouble(center);
      if (!Double.isFinite(lo) || !Double.isFinite(hi)) {
        for (int k = -6; k <= 12; k++) {
          for (double mantissa : new double[] {1.0, 2.0, 5.0}) {
            double offset = mantissa * Math.pow(10.0, k);
            for (double candidate : new double[] {center + offset, center - offset}) {
              if (candidate > lo && candidate < hi) {
                double d = density.applyAsDouble(candidate);
                if (d > peak) {
                  peak = d;
                  peakX = candidate;
                }
              }
            }
          }
        }
        if (!(peak > 0.0)) {
          return F.NIL;
        }
      }
      final double c;
      final double t0;
      final double t1;
      final int mapping;
      // the width of the peak, or its distance from a finite end of the range
      double width = 1.0 / peak;
      if (Double.isFinite(lo) != Double.isFinite(hi)) {
        width = Math.max(width, Math.abs(peakX - center));
      }
      final double scale = Double.isFinite(lo) && Double.isFinite(hi) ? 1.0 : width;
      if (Double.isFinite(lo) && Double.isFinite(hi)) {
        mapping = 0;
        c = 0.0;
        t0 = lo;
        t1 = hi;
      } else if (Double.isFinite(lo)) {
        mapping = 1;
        c = lo;
        t0 = 0.0;
        t1 = 1.0;
      } else if (Double.isFinite(hi)) {
        mapping = -1;
        c = hi;
        t0 = 0.0;
        t1 = 1.0;
      } else {
        mapping = 2;
        c = peakX;
        t0 = -1.0;
        t1 = 1.0;
      }
      final int n = SAMPLER_CELLS;
      double[] ts = new double[n + 1];
      double[] xs = new double[n + 1];
      double[] weights = new double[n + 1];
      double h = (t1 - t0) / n;
      for (int i = 0; i <= n; i++) {
        double t = t0 + i * h;
        ts[i] = t;
        double value;
        double derivative;
        switch (mapping) {
          case 1:
          case -1:
            if (t >= 1.0) {
              xs[i] = mapping * Double.POSITIVE_INFINITY;
              weights[i] = 0.0;
              continue;
            }
            value = c + mapping * scale * t / (1.0 - t);
            derivative = scale / ((1.0 - t) * (1.0 - t));
            break;
          case 2:
            if (Math.abs(t) >= 1.0) {
              xs[i] = t * Double.POSITIVE_INFINITY;
              weights[i] = 0.0;
              continue;
            }
            value = c + scale * t / (1.0 - t * t);
            derivative = scale * (1.0 + t * t) / ((1.0 - t * t) * (1.0 - t * t));
            break;
          default:
            value = t;
            derivative = 1.0;
        }
        xs[i] = value;
        weights[i] = density.applyAsDouble(value) * derivative;
        if (!Double.isFinite(weights[i])) {
          weights[i] = 0.0;
        }
      }
      // the cumulative probabilities by the trapezoidal rule
      double[] cdf = new double[n + 1];
      for (int i = 1; i <= n; i++) {
        cdf[i] = cdf[i - 1] + 0.5 * h * (weights[i - 1] + weights[i]);
      }
      double total = cdf[n];
      if (!(total > 0.0) || !Double.isFinite(total)) {
        return F.NIL;
      }
      IASTAppendable result = F.ListAlloc(size);
      for (int s = 0; s < size; s++) {
        double u = random.nextDouble() * total;
        int index = java.util.Arrays.binarySearch(cdf, u);
        if (index < 0) {
          index = -index - 2;
        }
        index = Math.max(0, Math.min(n - 1, index));
        double cell = cdf[index + 1] - cdf[index];
        double fraction = cell > 0.0 ? (u - cdf[index]) / cell : 0.5;
        double t = ts[index] + fraction * h;
        double sample;
        switch (mapping) {
          case 1:
          case -1:
            sample = c + mapping * scale * t / (1.0 - t);
            break;
          case 2:
            sample = c + scale * t / (1.0 - t * t);
            break;
          default:
            sample = t;
        }
        if (!Double.isFinite(sample)) {
          sample = xs[index];
        }
        result.append(F.num(sample));
      }
      return result;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      IAST iterator = iterator(dist);
      if (iterator != null && dist.isAST2()) {
        IExpr x = iterator.arg1();
        IExpr min = iterator.arg2();
        // Integrate(pdf, {x, xmin, #}) &
        return callFunction(F.Function(F.Integrate(dist.arg1(), F.list(x, min, F.Slot1))), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      return expectation(dist, F.NIL, EvalEngine.get());
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      IAST iterator = iterator(dist);
      if (iterator != null && dist.isAST2()) {
        IExpr x = iterator.arg1();
        return callFunction(F.Function(F.subst(dist.arg1(), F.Rule(x, F.Slot1))), k);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      IAST iterator = iterator(dist);
      if (iterator != null && dist.isAST2()) {
        IExpr x = iterator.arg1();
        IExpr max = iterator.arg3();
        // Integrate(pdf, {x, #, xmax}) &
        return callFunction(F.Function(F.Integrate(dist.arg1(), F.list(x, F.Slot1, max))), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      EvalEngine engine = EvalEngine.get();
      IExpr mean = expectation(dist, F.NIL, engine);
      if (mean.isPresent()) {
        IAST iterator = iterator(dist);
        if (iterator != null) {
          IExpr secondMoment = expectation(dist, F.Sqr(iterator.arg1()), engine);
          if (secondMoment.isPresent()) {
            return engine.evaluate(F.Subtract(secondMoment, F.Sqr(mean)));
          }
        }
      }
      return F.NIL;
    }

    /**
     * <code>Integrate(expr*pdf, {x, xmin, xmax}, ...)</code> over all variables of the
     * distribution. If <code>expr</code> is {@link F#NIL} the mean, i.e. the expectation of the
     * first variable, is computed.
     */
    public static @AllowNIL IExpr expectation(IAST dist, IExpr expr, EvalEngine engine) {
      return expectation(dist, expr, F.NIL, engine);
    }

    /**
     * @param variable the random variable used in <code>expr</code>; it is replaced by the variable
     *        of the density if the two differ
     */
    public static @AllowNIL IExpr expectation(IAST dist, IExpr expr, IExpr variable, EvalEngine engine) {
      IAST iterator = iterator(dist);
      if (iterator == null) {
        return F.NIL;
      }
      IExpr function = expr.isPresent() ? expr : iterator.arg1();
      if (expr.isPresent() && variable.isSymbol() && !variable.equals(iterator.arg1())) {
        function = F.subst(function, F.Rule(variable, iterator.arg1()));
      }
      IASTAppendable integrate = F.ast(S.Integrate, dist.size());
      integrate.append(F.Times(function, dist.arg1()));
      for (int i = 2; i < dist.size(); i++) {
        if (!dist.get(i).isList3()) {
          return F.NIL;
        }
        integrate.append(dist.get(i));
      }
      IExpr result = engine.evaluate(integrate);
      return result.isAST(S.Integrate) ? F.NIL : result;
    }
  }

  /**
   * <code>ProductDistribution(dist1, dist2, ...)</code> - the joint distribution of independent
   * components.
   */
  public static final class ProductDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics, ICovariance {

    /**
     * The component distributions, where a component <code>{dist, n}</code> stands for
     * <code>n</code> copies of <code>dist</code>.
     *
     * @return {@link F#NIL} if a repetition count is not a small positive integer
     */
    private static @AllowNIL IAST components(IAST dist) {
      IASTAppendable result = F.ListAlloc(dist.argSize());
      for (int i = 1; i < dist.size(); i++) {
        IExpr component = dist.get(i);
        if (component.isList()) {
          if (!component.isList2() || !component.second().isInteger()) {
            return F.NIL;
          }
          int n = component.second().toIntDefault();
          if (n <= 0 || n > 1000) {
            return F.NIL;
          }
          for (int j = 0; j < n; j++) {
            result.append(component.first());
          }
        } else {
          result.append(component);
        }
      }
      return result;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      dist = components(dist);
      if (dist.isPresent() && k.isPresent() && k.isList() && k.size() == dist.size()) {
        IASTAppendable product = F.TimesAlloc(dist.argSize());
        for (int i = 1; i < dist.size(); i++) {
          product.append(F.CDF(dist.get(i), ((IAST) k).get(i)));
        }
        return product;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IAST components = components(dist);
      return components.isPresent() ? components.map(x -> F.Mean(x)) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      IAST components = components(dist);
      return components.isPresent() ? components.map(x -> F.Median(x)) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      dist = components(dist);
      if (dist.isPresent() && k.isPresent() && k.isList() && k.size() == dist.size()) {
        IAST arguments = (IAST) k;
        IASTAppendable conditions = F.ListAlloc(dist.argSize());
        IASTAppendable product = F.TimesAlloc(dist.argSize());
        for (int i = 1; i < dist.size(); i++) {
          IExpr density = engine.evaluate(F.PDF(dist.get(i), arguments.get(i)));
          if (density.isAST(S.PDF)) {
            return F.NIL;
          }
          if (density.isAST(S.Piecewise, 3) && density.first().isList1()
              && density.first().first().isList2()) {
            // collect the conditions of all single component densities
            IAST branch = (IAST) density.first().first();
            product.append(branch.arg1());
            conditions.append(branch.arg2());
          } else {
            product.append(density);
          }
        }
        if (conditions.isEmpty()) {
          return product;
        }
        return F.Piecewise(
            F.list(
                F.list(product, conditions.isAST1() ? conditions.arg1() : conditions.apply(S.And))),
            F.C0);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IAST components = components(dist);
      return components.isPresent() ? components.map(x -> F.Variance(x)) : F.NIL;
    }

    /**
     * The independent components give a matrix with their variances, or the covariance matrices of
     * multivariate components, on the diagonal.
     */
    @Override
    public @AllowNIL IExpr covariance(IAST dist, EvalEngine engine) {
      IAST components = components(dist);
      if (components.isNIL()) {
        return F.NIL;
      }
      IASTAppendable blocks = F.ListAlloc(components.argSize());
      int size = 0;
      for (IExpr component : components) {
        IExpr block = engine.evaluate(F.Variance(component));
        if (block.isList() || isMultivariate(component, engine)) {
          block = engine.evaluate(F.unaryAST1(S.Covariance, component));
          int[] dimension = block.isMatrix();
          if (dimension == null || dimension[0] == 0 || dimension[0] != dimension[1]) {
            return F.NIL;
          }
          size += dimension[0];
        } else if (!block.isFree(S.Variance, true)) {
          return F.NIL;
        } else {
          block = F.list(F.list(block));
          size++;
        }
        blocks.append(block);
      }
      IASTAppendable matrix = F.ListAlloc(size);
      int before = 0;
      for (IExpr block : blocks) {
        final int offset = before;
        final int n = block.argSize();
        for (IExpr row : (IAST) block) {
          matrix.append(F.mapRange(1, size + 1,
              j -> j > offset && j <= offset + n ? ((IAST) row).get(j - offset) : F.C0));
        }
        before += n;
      }
      // mark the list as a matrix for the output
      matrix.isMatrix(true);
      return matrix;
    }

    /**
     * Whether <code>dist</code> has more than one variable, also if its variance isn't a list of
     * the variances of the variables.
     */
    private static boolean isMultivariate(IExpr dist, EvalEngine engine) {
      if (dist.isAST(S.ProbabilityDistribution)) {
        // ProbabilityDistribution(density, {x, xmin, xmax}, {y, ymin, ymax}, ...)
        return ((IAST) dist).count(IExpr::isList) > 1;
      }
      if (dist.isAST(S.MixtureDistribution, 3) && dist.second().isList()) {
        return ((IAST) dist.second()).exists(x -> isMultivariate(x, engine));
      }
      return dist.isAST(S.MultivariateTDistribution)
          || engine.evaluate(F.Mean(dist)).isList();
    }

    /** A product of discrete components isn't continuous. */
    @Override
    public int kind(IAST dist) {
      IAST components = components(dist);
      return components.isPresent() && components.forAll(IExpr::isContinuousDistribution)
          ? CONTINUOUS
          : MIXED;
    }
  }

  /**
   * <code>MixtureDistribution({w1,...}, {dist1,...})</code> - a weighted mixture of distributions.
   */
  public static final class MixtureDistribution extends AbstractEvaluator implements ICDF,
      ICentralMoment, IContinuousDistribution, IDiscreteDistribution, IPDF, IStatistics {

    @Override
    public int kind(IAST dist) {
      return dist.isAST2() && dist.arg2().isList()
          ? IDistribution.commonKind((IAST) dist.arg2())
          : MIXED;
    }

    @Override
    public int getSupportLowerBound(IExpr dist) {
      int bound = Integer.MAX_VALUE;
      for (IExpr component : (IAST) dist.second()) {
        bound = Math.min(bound, StatisticsFunctions.getDiscreteDistribution(component)
            .getSupportLowerBound(component));
      }
      return bound;
    }

    @Override
    public int getSupportUpperBound(IExpr dist) {
      int bound = Integer.MIN_VALUE;
      for (IExpr component : (IAST) dist.second()) {
        bound = Math.max(bound, StatisticsFunctions.getDiscreteDistribution(component)
            .getSupportUpperBound(component));
      }
      return bound;
    }

    @Override
    public @AllowNIL IExpr cdfBelow(IAST dist, IExpr x, EvalEngine engine) {
      if (!dist.isAST2() || !dist.arg2().isList()
          || ((IAST) dist.arg2()).exists(d -> ICDF.below(d, x, engine).isNIL())) {
        return F.NIL;
      }
      return weightedSum(dist, d -> ICDF.below(d, x, engine));
    }

    /** The weights normalized to total 1, or <code>null</code> if the arguments don't match. */
    private static IAST normalizedWeights(IAST dist) {
      if (dist.isAST2() && dist.arg1().isList() && dist.arg2().isList()
          && dist.arg1().size() == dist.arg2().size() && dist.arg1().size() > 1) {
        IAST weights = (IAST) dist.arg1();
        IExpr total = EvalEngine.get().evaluate(weights.apply(S.Plus));
        return (IAST) weights.map(w -> F.Divide(w, total), 1);
      }
      return null;
    }

    /**
     * The expectation of a distribution which is a mixture of discrete and continuous ones, the
     * weighted sum of the expectations of its components: no single sum or integral has both the
     * probabilities of values and the density.
     *
     * @param dist a mixture, a spliced distribution, or a truncation of one of them
     * @param head {@link S#Expectation} or {@link S#NExpectation}
     * @return {@link F#NIL} if <code>dist</code> isn't such a mixture or the expectation of a
     *         component doesn't evaluate
     */
    public static @AllowNIL IExpr mixedExpectation(IBuiltInSymbol head, IExpr dist, IExpr expr,
        IExpr x, EvalEngine engine) {
      if (!IDistribution.isMixed(dist)) {
        return F.NIL;
      }
      IAST mixture = dist.isAST(S.TruncatedDistribution, 3)
          ? TruncatedDistribution.mixtureOfTruncations((IAST) dist, engine)
          : SplicedDistribution.asMixture((IAST) dist, engine);
      IAST weights = mixture.isAST(S.MixtureDistribution) ? normalizedWeights(mixture) : null;
      if (weights == null) {
        return F.NIL;
      }
      IAST distributions = (IAST) mixture.arg2();
      IASTAppendable sum = F.PlusAlloc(weights.argSize());
      for (int i = 1; i < weights.size(); i++) {
        IExpr value = engine.evaluate(F.binaryAST2(head, expr,
            F.binaryAST2(S.Distributed, x, distributions.get(i))));
        if (!value.isFree(head, true)) {
          return F.NIL;
        }
        sum.append(F.Times(weights.get(i), value));
      }
      return engine.evaluate(sum);
    }

    /** The weighted sum <code>Sum(w_i*f(dist_i))</code>. */
    private static @AllowNIL IExpr weightedSum(IAST dist, java.util.function.Function<IExpr, IExpr> f) {
      IAST weights = normalizedWeights(dist);
      if (weights == null) {
        return F.NIL;
      }
      IAST distributions = (IAST) dist.arg2();
      IASTAppendable sum = F.PlusAlloc(weights.argSize());
      for (int i = 1; i < weights.size(); i++) {
        sum.append(F.Times(weights.get(i), f.apply(distributions.get(i))));
      }
      return sum;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (k.isPresent() && !k.isList()) {
        return weightedSum(dist, d -> F.CDF(d, k));
      }
      return F.NIL;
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
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public IExpr mean(IAST dist) {
      return weightedSum(dist, d -> F.Mean(d));
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (k.isPresent() && !k.isList()) {
        return weightedSum(dist, d -> F.PDF(d, k));
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    /**
     * The moment of a mixture is the weighted sum of the moments of its components, for an integer
     * order.
     */
    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr n) {
      if (!n.isInteger() || !n.isPositive() || n.toIntDefault(100) > 32) {
        return F.NIL;
      }
      final EvalEngine engine = EvalEngine.get();
      final IExpr moment = weightedSum(dist, d -> componentMoment(d, n.toIntDefault(), engine));
      if (moment.isNIL()) {
        return F.NIL;
      }
      final IExpr result = engine.evaluate(moment);
      return result.isFree(S.Moment) && result.isFree(S.CentralMoment) && result.isFree(S.Mean)
          ? result
          : F.NIL;
    }

    /** The moment of one component, from its central moments if there is no other closed form. */
    private static IExpr componentMoment(IExpr dist, int n, EvalEngine engine) {
      final IExpr moment = engine.evaluate(F.Moment(dist, F.ZZ(n)));
      if (moment.isFree(S.Moment)) {
        return moment;
      }
      final IExpr mean = engine.evaluate(F.Mean(dist));
      final IASTAppendable sum = F.PlusAlloc(n + 1);
      for (int k = 0; k <= n; k++) {
        sum.append(F.Times(F.Binomial(F.ZZ(n), F.ZZ(k)),
            k == 0 ? F.C1 : k == 1 ? F.C0 : F.CentralMoment(dist, F.ZZ(k)),
            k == n ? F.C1 : F.Power(mean, F.ZZ(n - k))));
      }
      return sum;
    }

    /**
     * The central moment of the integer order <code>n</code> from the central moments of the
     * components and the differences between their means and the mean of the mixture. The moments
     * about <code>0</code> would cancel for means which are large compared with the spread.
     */
    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr n, EvalEngine engine) {
      final int order = n.isInteger() ? n.toIntDefault() : -1;
      final IAST weights = normalizedWeights(dist);
      if (order < 0 || order > 32 || weights == null) {
        return F.NIL;
      }
      final IAST distributions = (IAST) dist.arg2();
      final IAST means = (IAST) engine.evaluate(distributions.map(d -> F.Mean(d), 1));
      if (!means.isList() || !means.isFree(S.Mean)) {
        return F.NIL;
      }
      final IASTAppendable sum = F.PlusAlloc(weights.argSize());
      for (int i = 1; i < weights.size(); i++) {
        final IExpr moment = momentAbout(distributions.get(i), order,
            meanDifference(weights, means, i, engine), engine);
        if (moment.isNIL()) {
          return F.NIL;
        }
        sum.append(F.Times(weights.get(i), moment));
      }
      return engine.evaluate(F.Together(sum));
    }

    /**
     * The mean of the component <code>i</code> minus the mean of the mixture, the weighted sum of
     * the differences between the means.
     */
    private static IExpr meanDifference(IAST weights, IAST means, int i, EvalEngine engine) {
      final IASTAppendable sum = F.PlusAlloc(weights.argSize());
      for (int j = 1; j < weights.size(); j++) {
        if (j != i) {
          sum.append(F.Times(weights.get(j), F.Subtract(means.get(i), means.get(j))));
        }
      }
      return engine.evaluate(sum);
    }

    /** The expectation of <code>(x - Mean(dist) + shift)^order</code>. */
    private static @AllowNIL IExpr momentAbout(IExpr dist, int order, IExpr shift,
        EvalEngine engine) {
      final IASTAppendable sum = F.PlusAlloc(order + 1);
      for (int k = shift.isZero() ? order : 0; k <= order; k++) {
        if (k == 1) {
          // the central moment of the order 1 is 0
          continue;
        }
        final IExpr moment = k == 0 ? F.C1 : componentCentralMoment(dist, k, engine);
        if (moment.isNIL()) {
          return F.NIL;
        }
        // shift^0 is 1, also for a zero shift
        sum.append(F.Times(F.Binomial(F.ZZ(order), F.ZZ(k)), moment,
            k == order ? F.C1 : F.Power(shift, F.ZZ(order - k))));
      }
      return sum;
    }

    /** The central moment of one component, from its moments if there is no other closed form. */
    private static @AllowNIL IExpr componentCentralMoment(IExpr dist, int k, EvalEngine engine) {
      final IExpr central =
          engine.evaluate(k == 2 ? F.Variance(dist) : F.CentralMoment(dist, F.ZZ(k)));
      if (isMomentFree(central)) {
        return central;
      }
      final IExpr negated = engine.evaluate(F.Negate(F.Mean(dist)));
      final IASTAppendable sum = F.PlusAlloc(k + 1);
      for (int j = 0; j <= k; j++) {
        sum.append(F.Times(F.Binomial(F.ZZ(k), F.ZZ(j)),
            j == 0 ? F.C1 : F.Moment(dist, F.ZZ(j)),
            j == k ? F.C1 : F.Power(negated, F.ZZ(k - j))));
      }
      final IExpr result = engine.evaluate(sum);
      return isMomentFree(result) ? result : F.NIL;
    }

    private static boolean isMomentFree(IExpr expr) {
      return expr.isFree(x -> x == S.Moment || x == S.CentralMoment || x == S.Variance
          || x == S.Mean, true);
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      return standardized(dist, F.C4, F.CN2, engine);
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return standardized(dist, F.C3, F.QQ(-3, 2), EvalEngine.get());
    }

    /** The central moment of the order <code>n</code> times a power of the variance. */
    private @AllowNIL IExpr standardized(IAST dist, IExpr n, IExpr exponent, EvalEngine engine) {
      final IExpr moment = centralMoment(dist, n, engine);
      if (moment.isNIL()) {
        return F.NIL;
      }
      final IExpr variance = centralMoment(dist, F.C2, engine);
      return variance.isNIL() ? F.NIL
          : engine.evaluate(F.Times(moment, F.Power(variance, exponent)));
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      // law of total variance: Sum(w_i*(Var_i + Mean_i^2)) - Mean^2
      IExpr mean = mean(dist);
      if (mean.isNIL()) {
        return F.NIL;
      }
      IExpr secondMoment = weightedSum(dist, d -> F.Plus(F.Variance(d), F.Sqr(F.Mean(d))));
      if (secondMoment.isNIL()) {
        return F.NIL;
      }
      return EvalEngine.get().evaluate(F.Subtract(secondMoment, F.Sqr(mean)));
    }
  }

  /**
   * <code>ParameterMixtureDistribution(dist, Distributed(p, weightDist))</code> - a distribution
   * whose parameter is itself distributed. Only the closed forms which reduce to a standard
   * distribution are evaluated.
   */
  public static final class ParameterMixtureDistribution extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST2() && ast.arg1().isAST() && ast.arg2().isAST(S.Distributed, 3)) {
        IAST dist = (IAST) ast.arg1();
        IAST distributed = (IAST) ast.arg2();
        IExpr parameter = distributed.arg1();
        IExpr weightDistribution = distributed.arg2();
        // BinomialDistribution(n, p) with p ~ BetaDistribution(a, b) == BetaBinomialDistribution
        if (dist.isAST(S.BinomialDistribution, 3) && dist.arg2().equals(parameter)
            && weightDistribution.isAST(S.BetaDistribution, 3)) {
          IAST beta = (IAST) weightDistribution;
          return F.ternaryAST3(S.BetaBinomialDistribution, beta.arg1(), beta.arg2(), dist.arg1());
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.NOATTRIBUTE);
    }
  }

  /**
   * <code>TransformedDistribution(expr, x \[Distributed] dist)</code> - the distribution of
   * <code>expr</code>. Only affine transformations which stay inside the same distribution family
   * and sums of a list of independent random variables which do so are evaluated.
   */
  public static final class TransformedDistribution extends AbstractFunctionEvaluator {

    /**
     * Decompose <code>expr</code> into <code>{scale, shift}</code> such that
     * <code>expr == scale*x + shift</code>, or <code>null</code>.
     */
    private static IExpr[] affine(IExpr expr, IExpr x, EvalEngine engine) {
      IExpr shift = engine.evalQuiet(F.subst(expr, F.Rule(x, F.C0)));
      if (!shift.isSpecialsFree()) {
        return null;
      }
      // expanded, so that 1/4*(1-m)+m/4 is 1/4
      IExpr scale =
          engine.evaluate(F.Expand(F.Subtract(F.subst(expr, F.Rule(x, F.C1)), shift)));
      if (!shift.isFree(x) || !scale.isFree(x) || scale.isZero()
          || TransformedDistributionMoments.isComplexValued(scale, engine)
          || TransformedDistributionMoments.isComplexValued(shift, engine)) {
        return null;
      }
      // verify linearity
      IExpr check = engine.evaluate(F.Simplify(F.Subtract(expr, F.Plus(F.Times(scale, x), shift))));
      if (!check.isZero()) {
        return null;
      }
      return new IExpr[] {scale, shift};
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST2() && ast.arg2().isList() && ast.arg2().argSize() > 1) {
        IExpr closed = TransformedDistributionMoments.closedFamily(ast, engine);
        return closed.isPresent() || !((IAST) ast.arg2()).forAll(d -> d.isAST(S.Distributed, 3))
            ? closed
            : RandomVariables.namedSum(ast.arg1(), (IAST) ast.arg2());
      }
      IExpr arg2 = ast.isAST2() && ast.arg2().isList1() ? ast.arg2().first() : ast.second();
      if (ast.isAST2() && arg2.isAST(S.Distributed, 3)) {
        IAST distributed = (IAST) arg2;
        IExpr x = distributed.arg1();
        IExpr distribution = distributed.arg2();
        if (!x.isSymbol() || !distribution.isAST()) {
          return F.NIL;
        }
        IExpr named =
            RandomVariables.namedTransformation(ast.arg1(), x, (IAST) distribution, engine);
        if (named.isPresent()) {
          return named;
        }
        IExpr[] affine = affine(ast.arg1(), x, engine);
        if (affine == null) {
          return F.NIL;
        }
        IExpr scale = affine[0];
        IExpr shift = affine[1];
        IAST dist = (IAST) distribution;
        if (dist.isAST(S.NormalDistribution, 3)) {
          // NormalDistribution(scale*m + shift, Abs(scale)*s) with the assumption s > 0 of the
          // distribution, so that (x-m)/s has the standard deviation 1
          IExpr s = dist.arg2();
          IExpr deviation = F.Times(F.Abs(scale), s);
          return F.NormalDistribution(F.Plus(F.Times(scale, dist.arg1()), shift),
              s.isNumericFunction(true) ? deviation
                  : engine.evaluate(F.Refine(deviation, F.Greater(s, F.C0))));
        }
        if (dist.isAST(S.UniformDistribution, 2) && dist.arg1().isList2()) {
          IAST minMax = (IAST) dist.arg1();
          IExpr a = F.Plus(F.Times(scale, minMax.arg1()), shift);
          IExpr b = F.Plus(F.Times(scale, minMax.arg2()), shift);
          IExpr ordered = engine.evaluate(F.Less(a, b));
          if (ordered.isFalse()) {
            return F.UniformDistribution(F.list(b, a));
          }
          return F.UniformDistribution(F.list(a, b));
        }
        if (shift.isZero() && dist.isAST(S.ExponentialDistribution, 2)) {
          IExpr positive = engine.evaluate(F.Greater(scale, F.C0));
          if (positive.isTrue()) {
            // ExponentialDistribution(a/scale)
            return F.ExponentialDistribution(F.Divide(dist.arg1(), scale));
          }
        }
        if (shift.isZero() && dist.isAST(S.GammaDistribution, 3)) {
          IExpr positive = engine.evaluate(F.Greater(scale, F.C0));
          if (positive.isTrue()) {
            // GammaDistribution(a, scale*b)
            return F.GammaDistribution(dist.arg1(), F.Times(scale, dist.arg2()));
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.NOATTRIBUTE);
    }
  }

  /**
   * Canonicalizes the inner distribution of <code>head({xmin, xmax}, dist)</code>, e.g.
   * <code>NormalDistribution()</code> to <code>NormalDistribution(0,1)</code>.
   *
   * @return {@link F#NIL} if the inner distribution is unchanged or not a known distribution
   */
  private static @AllowNIL IExpr canonicalizeInner(final IAST ast, ISymbol head, EvalEngine engine) {
    if (ast.isAST2() && ast.arg1().isList2() && ast.arg2().isAST()) {
      IExpr distribution = engine.evaluate(ast.arg2());
      IDistribution evaluator =
          distribution.isAST() ? ((IAST) distribution).headInstanceOf(IDistribution.class) : null;
      if (evaluator != null) {
        IAST checked = evaluator.checkParameters((IAST) distribution);
        if (checked.isPresent() && !checked.equals(ast.arg2())) {
          return F.binaryAST2(head, ast.arg1(), checked);
        }
      }
    }
    return F.NIL;
  }

  /**
   * <code>CensoredDistribution({xmin, xmax}, dist)</code> - the values of <code>dist</code>
   * censored to lie between <code>xmin</code> and <code>xmax</code>.
   */
  public static final class CensoredDistribution extends AbstractEvaluator implements ICDF,
      IContinuousDistribution, IDiscreteDistribution, IStatistics, IRandomVariate {

    /** The time limit in milliseconds for an expectation. */
    private static final long EXPECTATION_TIME_LIMIT = 10_000L;

    @Override
    public int kind(IAST dist) {
      if (!dist.isAST2() || !dist.arg1().isList2()) {
        return MIXED;
      }
      int kind = IDistribution.commonKind(F.list(dist.arg2()));
      if (kind == DISCRETE && ((IAST) dist.arg1())
          .exists(x -> !x.isDirectedInfinity() && F.isNotPresent(integerBound(x)))) {
        // the values at such a bound are no integers
        return MIXED;
      }
      return kind;
    }

    /** The integer censoring bound, or {@link Integer#MIN_VALUE} if it is no integer. */
    private static int integerBound(IExpr bound) {
      return bound.isInteger() ? bound.toIntDefault() : Integer.MIN_VALUE;
    }

    @Override
    public int getSupportLowerBound(IExpr dist) {
      return clip(StatisticsFunctions.getDiscreteDistribution(dist.second())
          .getSupportLowerBound(dist.second()), dist.first());
    }

    @Override
    public int getSupportUpperBound(IExpr dist) {
      return clip(StatisticsFunctions.getDiscreteDistribution(dist.second())
          .getSupportUpperBound(dist.second()), dist.first());
    }

    /** The end of the support of the inner distribution, moved into the censoring interval. */
    private static int clip(int support, IExpr bounds) {
      if (!bounds.second().isInfinity()) {
        support = Math.min(support, integerBound(bounds.second()));
      }
      return bounds.first().isNegativeInfinity() ? support
          : Math.max(support, integerBound(bounds.first()));
    }

    /**
     * <code>0</code> up to <code>xmin</code>, the probability of the values of <code>dist</code>
     * below <code>x</code> up to <code>xmax</code> and <code>1</code> above it.
     */
    @Override
    public @AllowNIL IExpr cdfBelow(IAST dist, IExpr x, EvalEngine engine) {
      if (!dist.isAST2() || !dist.arg1().isList2()) {
        return F.NIL;
      }
      IExpr below = ICDF.below(dist.arg2(), x, engine);
      if (below.isNIL()) {
        return F.NIL;
      }
      IExpr min = dist.arg1().first();
      IExpr max = dist.arg1().second();
      IASTAppendable rows = F.ListAlloc(2);
      if (!max.isInfinity()) {
        rows.append(F.list(F.C1, F.Greater(x, max)));
      }
      rows.append(F.list(below, min.isNegativeInfinity() ? S.True : F.Greater(x, min)));
      return F.Piecewise(rows, F.C0);
    }

    /**
     * The samples of the inner distribution, clipped to the censoring bounds.
     */
    @Override
    public @AllowNIL IExpr randomVariate(java.util.Random random, IAST dist, int size) {
      if (!dist.isAST2() || !dist.arg1().isList2() || !dist.arg2().isAST()) {
        return F.NIL;
      }
      IAST bounds = (IAST) dist.arg1();
      if (!bounds.arg1().isReal() && !bounds.arg1().isNegativeInfinity()
          || !bounds.arg2().isReal() && !bounds.arg2().isInfinity()) {
        return F.NIL;
      }
      EvalEngine engine = EvalEngine.get();
      IAST inner = (IAST) dist.arg2();
      if (!(inner.head() instanceof IBuiltInSymbol)
          || !(((IBuiltInSymbol) inner.head()).getEvaluator() instanceof IRandomVariate)) {
        return F.NIL;
      }
      IExpr samples = ((IRandomVariate) ((IBuiltInSymbol) inner.head()).getEvaluator())
          .randomVariate(random, inner, size);
      if (!samples.isList()) {
        return F.NIL;
      }
      if (inner.isContinuousDistribution()) {
        // the samples are machine numbers, also the ones at a bound
        bounds = bounds.map(x -> x.isReal() ? F.num(x.evalf()) : x);
      }
      return engine.evaluate(F.Clip(samples, bounds));
    }

    /**
     * The distribution function: <code>0</code> below <code>xmin</code>, the distribution function
     * of <code>dist</code> from <code>xmin</code> up to <code>xmax</code> and <code>1</code> from
     * <code>xmax</code> on.
     */
    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
      if (x.isNIL() || !dist.isAST2() || !dist.arg1().isList2()) {
        return F.NIL;
      }
      if (x.isList()) {
        return ((IAST) x).mapThread(F.CDF(dist, F.Slot1), 2);
      }
      IExpr min = dist.arg1().first();
      IExpr max = dist.arg1().second();
      if (min.isList() || max.isList()) {
        return F.NIL;
      }
      IExpr inner = engine.evaluate(F.CDF(dist.arg2(), x));
      if (inner.isAST(S.CDF)) {
        return F.NIL;
      }
      IASTAppendable rows = F.ListAlloc(2);
      if (!min.equals(max)) {
        IExpr condition = min.isNegativeInfinity() ? F.Less(x, max)
            : max.isInfinity() ? F.LessEqual(min, x)
                : F.And(F.LessEqual(min, x), F.Less(x, max));
        rows.append(F.list(inner, condition));
      }
      if (!max.isInfinity()) {
        rows.append(F.list(F.C1, F.GreaterEqual(x, max)));
      }
      return F.Piecewise(rows, F.C0);
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr q, EvalEngine engine) {
      if (q.isNIL() || q.isList() || !dist.isAST2() || !dist.arg1().isList2()
          || !dist.arg1().first().isRealResult() && !dist.arg1().first().isDirectedInfinity()
          || !dist.arg1().second().isRealResult() && !dist.arg1().second().isDirectedInfinity()) {
        return F.NIL;
      }
      // the quantile of the inner distribution moved into the censoring interval
      final IExpr inner = engine.evaluate(F.InverseCDF(dist.arg2(), q));
      return inner.isNumericFunction(true) || inner.isDirectedInfinity()
          ? F.Clip(inner, dist.arg1())
          : F.NIL;
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return canonicalizeInner(ast, S.CensoredDistribution, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      ISymbol x = F.Dummy("x");
      return expectation(dist, x, x, EvalEngine.get());
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return inverseCDF(dist, F.C1D2, EvalEngine.get());
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      return F.NIL;
    }

    /**
     * The expectation of <code>expr</code> for the censored variable <code>x</code>: the values
     * <code>expr(xmin)*P(X &lt;= xmin)</code> and <code>expr(xmax)*P(X &gt; xmax)</code> at the
     * bounds, where an infinite bound has no term of its own, and the expectation over
     * <code>xmin &lt; x &lt;= xmax</code>.
     */
    public static @AllowNIL IExpr expectation(IAST dist, IExpr expr, IExpr x, EvalEngine engine) {
      if (!dist.isAST2() || !dist.arg1().isList2() || !dist.arg2().isAST() || !x.isSymbol()) {
        return F.NIL;
      }
      if (expr.isFree(x)) {
        return expr;
      }
      return TimeLimits.callOrNil(engine,
          () -> censoredExpectation((IAST) dist.arg2(), dist.arg1().first(),
              dist.arg1().second(), expr, (ISymbol) x, engine),
          EXPECTATION_TIME_LIMIT);
    }

    private static @AllowNIL IExpr censoredExpectation(IAST inner, IExpr min, IExpr max,
        IExpr expr, ISymbol x, EvalEngine engine) {
      IExpr from = min;
      IExpr to = max;
      if (inner.isAST(S.ProbabilityDistribution, 3) && inner.arg2().isList3()) {
        // the density isn't 0 outside of the domain
        from = inDomain(min, (IAST) inner.arg2(), engine);
        to = inDomain(max, (IAST) inner.arg2(), engine);
      }
      IASTAppendable sum = F.PlusAlloc(3);
      if (!min.isNegativeInfinity()) {
        IExpr below = engine.evaluate(F.CDF(inner, from));
        if (!below.isFree(S.CDF, true)) {
          return F.NIL;
        }
        if (!below.isZero()) {
          // expr can have a pole at a bound which isn't reached
          sum.append(F.Times(F.subst(expr, x, min), below));
        }
      }
      if (!max.isInfinity()) {
        IExpr above = engine.evaluate(F.SurvivalFunction(inner, to));
        if (!above.isFree(S.SurvivalFunction, true) || !above.isFree(S.CDF, true)) {
          return F.NIL;
        }
        if (!above.isZero()) {
          sum.append(F.Times(F.subst(expr, x, max), above));
        }
      }
      if (!from.equals(to)) {
        IExpr middle = between(inner, from, to, expr, x, engine);
        if (middle.isNIL()) {
          return F.NIL;
        }
        sum.append(middle);
      }
      return engine.evaluate(sum);
    }

    /** The expectation of <code>expr</code> over <code>min &lt; x &lt;= max</code>. */
    private static @AllowNIL IExpr between(IAST inner, IExpr min, IExpr max, IExpr expr,
        ISymbol x, EvalEngine engine) {
      if (inner.isContinuousDistribution()) {
        IExpr density = S.PDF.ofNIL(engine, inner, x);
        if (density.isPresent() && density.isFree(S.PDF, true)) {
          IExpr integral =
              engine.evaluate(F.Integrate(F.Times(expr, density), F.list(x, min, max)));
          return integral.isFree(S.Integrate, true) ? integral : F.NIL;
        }
      }
      IExpr condition = min.isNegativeInfinity() ? F.LessEqual(x, max)
          : max.isInfinity() ? F.Greater(x, min)
              : F.And(F.Greater(x, min), F.LessEqual(x, max));
      IExpr expectation = engine.evaluate(
          F.Expectation(F.Times(expr, F.Boole(condition)), F.Distributed(x, inner)));
      return expectation.isFree(S.Expectation, true) ? expectation : F.NIL;
    }

    /**
     * The number of the domain <code>{x, xmin, xmax}</code> next to the censoring bound; the
     * censoring bound itself if they can't be compared.
     */
    private static IExpr inDomain(IExpr bound, IAST domain, EvalEngine engine) {
      IExpr result = engine.evaluate(F.Min(F.Max(bound, domain.arg2()), domain.arg3()));
      return result.isFree(S.Min, true) && result.isFree(S.Max, true) ? result : bound;
    }
  }


  /**
   * <code>TruncatedDistribution({min, max}, dist)</code> - <code>dist</code> conditioned on the
   * interval <code>min &lt;= x &lt;= max</code>, i.e. its density restricted to that interval and
   * renormalized by <code>CDF(dist,max) - CDF(dist,min)</code>.
   *
   * <p>
   * A discrete <code>dist</code> keeps the values <code>min &lt; x &lt;= max</code> - the lower end
   * is left out, so that the normalization is <code>CDF(dist,max) - CDF(dist,min)</code> as for a
   * continuous one. Each truncation is continuous, discrete or mixed as <code>dist</code> is.
   */
  public static final class TruncatedDistribution extends AbstractEvaluator implements
      IContinuousDistribution, IDiscreteDistribution, ICDF, IPDF, IStatistics, IRandomVariate {

    @Override
    public int kind(IAST distribution) {
      if (distribution.isAST2()) {
        if (distribution.arg2().isDiscreteDistribution()) {
          return DISCRETE;
        }
        if (distribution.arg2().isContinuousDistribution()) {
          return CONTINUOUS;
        }
        if (distribution.arg2().isDistribution()) {
          return MIXED;
        }
      }
      return 0;
    }

    /**
     * The truncation of a mixture or of a spliced distribution as the mixture of the truncated
     * components, whose weights are multiplied by the probabilities of the interval.
     *
     * @return {@link F#NIL} if <code>dist</code> isn't such a truncation or one of the
     *         probabilities is unknown
     */
    private static @AllowNIL IAST mixtureOfTruncations(IAST dist, EvalEngine engine) {
      if (!dist.isAST2() || !dist.arg1().isList2()) {
        return F.NIL;
      }
      IExpr inner = dist.arg2();
      if (inner.isAST(S.TruncatedDistribution, 3)) {
        inner = mixtureOfTruncations((IAST) inner, engine);
      } else if (inner.isAST()) {
        inner = SplicedDistribution.asMixture((IAST) inner, engine);
      }
      IAST weights =
          inner.isAST(S.MixtureDistribution) ? MixtureDistribution.normalizedWeights((IAST) inner)
              : null;
      if (weights == null) {
        return F.NIL;
      }
      IAST components = (IAST) inner.second();
      IASTAppendable newWeights = F.ListAlloc(weights.argSize());
      IASTAppendable truncations = F.ListAlloc(weights.argSize());
      for (int i = 1; i < weights.size(); i++) {
        IExpr probability = normalization(components.get(i), dist.arg1().first(),
            dist.arg1().second(), engine);
        if (probability.isNIL()) {
          return F.NIL;
        }
        if (!probability.isPossibleZero(true)) {
          newWeights.append(engine.evaluate(F.Times(weights.get(i), probability)));
          // a component within the interval isn't truncated
          truncations.append(probability.isOne() ? components.get(i)
              : F.binaryAST2(S.TruncatedDistribution, dist.arg1(), components.get(i)));
        }
      }
      return newWeights.isEmpty() ? F.NIL
          : F.binaryAST2(S.MixtureDistribution, newWeights, truncations);
    }

    /** A function of the {@link #mixtureOfTruncations(IAST, EvalEngine)}, or {@link F#NIL} */
    private static @AllowNIL IExpr ofMixture(IAST dist, IBuiltInSymbol head, EvalEngine engine) {
      IAST mixture = mixtureOfTruncations(dist, engine);
      return mixture.isPresent() ? head.ofNIL(engine, mixture) : F.NIL;
    }

    /** Like a discrete truncation, a mixed one leaves the lower end of the interval out. */
    @Override
    public @AllowNIL IExpr cdfBelow(IAST dist, IExpr x, EvalEngine engine) {
      return kind(dist) == MIXED ? mixedCDF(dist, x, ICDF.below(dist.arg2(), x, engine), engine)
          : ICDF.super.cdfBelow(dist, x, engine);
    }

    /**
     * <code>Piecewise({{1, x &gt; max}, {(cumulative-CDF(dist,min))/z, min &lt; x &lt;= max}},
     * 0)</code> for the probability <code>cumulative</code> of the inner distribution at
     * <code>x</code>.
     */
    private static @AllowNIL IExpr mixedCDF(IAST dist, IExpr x, IExpr cumulative,
        EvalEngine engine) {
      if (cumulative.isNIL() || !dist.arg1().isList2()) {
        return F.NIL;
      }
      IExpr min = dist.arg1().first();
      IExpr max = dist.arg1().second();
      IExpr lower = cdfAt(dist.arg2(), min, false, engine);
      IExpr z = normalization(dist.arg2(), min, max, engine);
      if (lower.isNIL() || z.isNIL() || z.isZero()) {
        return F.NIL;
      }
      IASTAppendable rows = F.ListAlloc(2);
      if (!max.isInfinity()) {
        rows.append(F.list(F.C1, F.Greater(x, max)));
      }
      rows.append(F.list(F.Divide(F.Subtract(cumulative, lower), z),
          min.isNegativeInfinity() ? S.True : F.Greater(x, min)));
      return F.Piecewise(rows, F.C0);
    }

    @Override
    public int getSupportLowerBound(IExpr distribution) {
      DiscreteWindow window =
          distribution.isAST() ? DiscreteWindow.of((IAST) distribution, EvalEngine.get()) : null;
      if (window == null || !window.first.isInteger()) {
        return Integer.MIN_VALUE;
      }
      int first = window.first.toIntDefault();
      return F.isPresent(first) ? first : Integer.MIN_VALUE;
    }

    @Override
    public int getSupportUpperBound(IExpr distribution) {
      DiscreteWindow window =
          distribution.isAST() ? DiscreteWindow.of((IAST) distribution, EvalEngine.get()) : null;
      if (window == null || !window.last.isInteger()) {
        return Integer.MAX_VALUE;
      }
      int last = window.last.toIntDefault();
      return F.isPresent(last) ? last : Integer.MAX_VALUE;
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return canonicalizeInner(ast, S.TruncatedDistribution, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    /**
     * @return <code>{min, max, dist}</code> or <code>null</code> if this isn't a truncation of a
     *         continuous distribution
     */
    private static IExpr[] parts(IAST dist) {
      if (dist.isAST2() && dist.arg1().isList2() && dist.arg2().isContinuousDistribution()) {
        IAST bounds = (IAST) dist.arg1();
        return new IExpr[] {bounds.arg1(), bounds.arg2(), dist.arg2()};
      }
      return null;
    }

    /**
     * @return <code>CDF(dist, bound)</code>, shortcut to <code>0</code> or <code>1</code> for an
     *         infinite bound, or {@link F#NIL}
     */
    private static @AllowNIL IExpr cdfAt(IExpr distribution, IExpr bound, boolean upper, EvalEngine engine) {
      if (bound.isNegativeInfinity()) {
        return upper ? F.NIL : F.C0;
      }
      if (bound.isInfinity()) {
        return upper ? F.C1 : F.NIL;
      }
      return S.CDF.ofNIL(engine, distribution, bound);
    }

    /** Whether a truncation of a normal distribution begins above the mean. */
    private static boolean isNormalTail(IExpr distribution, IExpr min, EvalEngine engine) {
      return distribution.isAST(S.NormalDistribution, 3)
          && engine.evalTrue(F.Greater(min, distribution.first()));
    }

    /** The probability above <code>x</code>. */
    private static IExpr normalSurvival(IExpr normal, IExpr x) {
      return F.Times(F.C1D2, F.Erfc(F.Divide(F.Subtract(x, normal.first()),
          F.Times(F.CSqrt2, normal.second()))));
    }

    /**
     * The probability <code>CDF(dist,x) - CDF(dist,min)</code> between <code>min</code> and
     * <code>x &gt;= min</code>, or {@link F#NIL}.
     */
    private static @AllowNIL IExpr probabilityUpTo(IExpr distribution, IExpr min, IExpr x,
        EvalEngine engine) {
      if (x.isNIL()) {
        return F.NIL;
      }
      if (isNormalTail(distribution, min, engine)) {
        // the difference of two values next to 1 has no digits left far above the mean
        return F.Subtract(normalSurvival(distribution, min), normalSurvival(distribution, x));
      }
      final IExpr lower = cdfAt(distribution, min, false, engine);
      final IExpr cumulative = S.CDF.ofNIL(engine, distribution, x);
      return lower.isNIL() || cumulative.isNIL() ? F.NIL : F.Subtract(cumulative, lower);
    }

    /**
     * The value of a normal distribution with the probability <code>p</code> between
     * <code>min</code> and it, for a <code>min</code> above the mean.
     */
    private static IExpr normalTailQuantile(IExpr normal, IExpr min, IExpr p) {
      final IExpr above = F.Subtract(normalSurvival(normal, min), p);
      return F.Plus(normal.first(),
          F.Times(F.CSqrt2, normal.second(), F.InverseErfc(F.Times(F.C2, above))));
    }

    /**
     * The raw moment <code>m(n)</code> of a truncated normal distribution with the density
     * <code>f</code> of the normal one and the mass <code>z</code>: <code>m(n) == mu*m(n-1) +
     * (n-1)*s^2*m(n-2) + s^2*(min^(n-1)*f(min)-max^(n-1)*f(max))/z</code>.
     */
    private static IExpr normalMoment(IExpr normal, IExpr min, IExpr max, IExpr z, int n,
        EvalEngine engine) {
      if (n == 0) {
        return F.C1;
      }
      final IExpr variance = F.Sqr(normal.second());
      final IExpr atMin = F.Times(F.Power(min, F.ZZ(n - 1)), F.PDF(normal, min));
      final IExpr atMax =
          max.isInfinity() ? F.C0 : F.Times(F.Power(max, F.ZZ(n - 1)), F.PDF(normal, max));
      return engine.evaluate(F.Plus(
          F.Times(normal.first(), normalMoment(normal, min, max, z, n - 1, engine)),
          n == 1 ? F.C0
              : F.Times(F.ZZ(n - 1), variance,
                  normalMoment(normal, min, max, z, n - 2, engine)),
          F.Divide(F.Times(variance, F.Subtract(atMin, atMax)), z)));
    }

    /**
     * @return the probability mass <code>CDF(dist,max) - CDF(dist,min)</code> which the truncation
     *         renormalizes by, or {@link F#NIL}
     */
    private static @AllowNIL IExpr normalization(IExpr distribution, IExpr min, IExpr max,
        EvalEngine engine) {
      if (isNormalTail(distribution, min, engine)) {
        // the difference of two values next to 1 has no digits left far above the mean
        return engine.evaluate(F.Subtract(normalSurvival(distribution, min),
            max.isInfinity() ? F.C0 : normalSurvival(distribution, max)));
      }
      IExpr lower = cdfAt(distribution, min, false, engine);
      IExpr upper = cdfAt(distribution, max, true, engine);
      if (lower.isNIL() || upper.isNIL()) {
        return F.NIL;
      }
      return engine.evaluate(F.Subtract(upper, lower));
    }

    /**
     * The truncation of a discrete distribution to <code>min &lt; x &lt;= max</code>: the integers
     * <code>first .. last</code> in it, the probability below them and their probability.
     */
    private static final class DiscreteWindow {
      final IExpr inner;
      final IExpr min;
      final IExpr max;
      final IExpr first;
      final IExpr last;
      final IExpr below;
      final IExpr mass;

      private DiscreteWindow(IExpr inner, IExpr min, IExpr max, IExpr first, IExpr last,
          IExpr below, IExpr mass) {
        this.inner = inner;
        this.min = min;
        this.max = max;
        this.first = first;
        this.last = last;
        this.below = below;
        this.mass = mass;
      }

      /** @return {@code null} if this isn't a truncation of a discrete distribution */
      static DiscreteWindow of(IAST dist, EvalEngine engine) {
        if (!dist.isAST2() || !dist.arg1().isList2() || !dist.arg2().isDiscreteDistribution()) {
          return null;
        }
        IExpr inner = dist.arg2();
        IExpr min = dist.arg1().first();
        IExpr max = dist.arg1().second();
        IExpr first =
            min.isNegativeInfinity() ? min : engine.evaluate(F.Plus(F.Floor(min), F.C1));
        IExpr last = max.isInfinity() ? max : engine.evaluate(F.Floor(max));
        if (!(first.isInteger() || first.isNegativeInfinity())
            || !(last.isInteger() || last.isInfinity())) {
          return null;
        }
        IExpr below = min.isNegativeInfinity() ? F.C0 : S.CDF.ofNIL(engine, inner, min);
        IExpr upTo = max.isInfinity() ? F.C1 : S.CDF.ofNIL(engine, inner, max);
        if (below.isNIL() || upTo.isNIL()) {
          return null;
        }
        IExpr mass = engine.evaluate(F.Subtract(upTo, below));
        if (mass.isZero()) {
          return null;
        }
        return new DiscreteWindow(inner, min, max, first, last, below, mass);
      }

      /** <code>min &lt; k &lt;= max</code>, without an infinite end */
      IExpr condition(IExpr k) {
        if (min.isNegativeInfinity()) {
          return F.LessEqual(k, max);
        }
        if (max.isInfinity()) {
          return F.Greater(k, min);
        }
        return F.function(S.Inequality, min, S.Less, k, S.LessEqual, max);
      }

      /** <code>Sum(k^n*PDF(dist,k), {k,first,last})/mass</code>, or {@link F#NIL} */
      @AllowNIL IExpr rawMoment(int n, EvalEngine engine) {
        ISymbol k = F.Dummy("k");
        IExpr density = S.PDF.ofNIL(engine, inner, k);
        if (density.isNIL()) {
          return F.NIL;
        }
        if (density.isAST(S.Piecewise)) {
          // the cases of the density outside of the window don't take part in the sum
          density =
              engine.evaluate(F.Refine(density, F.And(condition(k), F.Element(k, S.Integers))));
        }
        IExpr sum = engine.evaluate(
            F.Sum(F.Times(F.Power(k, F.ZZ(n)), density), F.list(k, first, last)));
        if (!sum.isFree(S.Sum, true) || !sum.isFree(k, true)) {
          return F.NIL;
        }
        return engine.evaluate(F.Divide(sum, mass));
      }
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (kind(dist) == MIXED) {
        if (k.isList()) {
          return ((IAST) k).map(v -> F.PDF(dist, v));
        }
        IExpr density = k.isPresent() ? S.PDF.ofNIL(engine, dist.arg2(), k) : F.NIL;
        return density.isPresent() ? mixedPDF(dist, k, density, engine) : F.NIL;
      }
      IExpr[] parts = parts(dist);
      if (parts == null) {
        DiscreteWindow window = DiscreteWindow.of(dist, engine);
        if (window == null) {
          return F.NIL;
        }
        IExpr innerDensity = S.PDF.ofNIL(engine, window.inner, k);
        if (innerDensity.isNIL()) {
          return F.NIL;
        }
        if (innerDensity.isAST(S.Piecewise)) {
          // the cases of the density outside of the window are cut off anyway
          innerDensity = engine.evaluate(F.Refine(innerDensity, window.condition(k)));
        }
        // Piecewise({{PDF(dist,k)/z, min < k <= max}}, 0)
        return F.Piecewise(
            F.list(F.list(F.Divide(innerDensity, window.mass), window.condition(k))), F.C0);
      }
      IExpr density = S.PDF.ofNIL(engine, parts[2], k);
      IExpr z = normalization(parts[2], parts[0], parts[1], engine);
      if (density.isNIL() || z.isNIL()) {
        return F.NIL;
      }
      // Piecewise({{PDF(dist,k)/z, min <= k <= max}}, 0)
      return F.Piecewise(
          F.list(F.list(F.Divide(density, z), F.LessEqual(parts[0], k, parts[1]))), F.C0);
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (kind(dist) == MIXED) {
        return ICDF.below(dist.arg2(), k, engine).isPresent()
            ? mixedCDF(dist, k, F.CDF(dist.arg2(), k), engine)
            : F.NIL;
      }
      IExpr[] parts = parts(dist);
      if (parts == null) {
        DiscreteWindow window = DiscreteWindow.of(dist, engine);
        if (window == null) {
          return F.NIL;
        }
        IExpr cumulative = S.CDF.ofNIL(engine, window.inner, k);
        if (cumulative.isNIL()) {
          return F.NIL;
        }
        if (cumulative.isAST(S.Piecewise)) {
          cumulative = engine.evaluate(F.Refine(cumulative, window.condition(k)));
        }
        IAST inside = F.list(F.Divide(F.Subtract(cumulative, window.below), window.mass),
            window.condition(k));
        if (window.max.isInfinity()) {
          return F.Piecewise(F.list(inside), F.C0);
        }
        // Piecewise({{1, k > max}, {(CDF(dist,k)-below)/z, min < k <= max}}, 0)
        return F.Piecewise(F.list(F.list(F.C1, F.Greater(k, window.max)), inside), F.C0);
      }
      IExpr z = normalization(parts[2], parts[0], parts[1], engine);
      IExpr upToK = probabilityUpTo(parts[2], parts[0], k, engine);
      if (z.isNIL() || upToK.isNIL()) {
        return F.NIL;
      }
      // Piecewise({{0, k < min}, {(CDF(dist,k)-CDF(dist,min))/z, min <= k < max}}, 1)
      return F.Piecewise(F.list(//
          F.list(F.C0, F.Less(k, parts[0])), //
          F.list(F.Divide(upToK, z), F.And(F.LessEqual(parts[0], k), F.Less(k, parts[1])))), //
          F.C1);
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] parts = parts(dist);
      if (parts == null) {
        DiscreteWindow window = DiscreteWindow.of(dist, engine);
        if (window == null) {
          return F.NIL;
        }
        // the smallest k whose probability reaches below + p*z; for p = 0 that is min itself
        return S.InverseCDF.ofNIL(engine, window.inner,
            F.Plus(window.below, F.Times(k, window.mass)));
      }
      IExpr lower = cdfAt(parts[2], parts[0], false, engine);
      IExpr z = normalization(parts[2], parts[0], parts[1], engine);
      if (lower.isNIL() || z.isNIL()) {
        return F.NIL;
      }
      if (isNormalTail(parts[2], parts[0], engine)) {
        return engine.evaluate(normalTailQuantile(parts[2], parts[0], F.Times(k, z)));
      }
      // InverseCDF(dist, CDF(dist,min) + k*z)
      return S.InverseCDF.ofNIL(engine, parts[2], F.Plus(lower, F.Times(k, z)));
    }

    /**
     * <code>Integrate(x^n*PDF(dist,x), {x,min,max})/z</code>
     *
     * @return {@link F#NIL} if the integral doesn't evaluate
     */
    private static @AllowNIL IExpr rawMoment(IAST dist, int n, EvalEngine engine) {
      IExpr[] parts = parts(dist);
      if (parts == null) {
        return F.NIL;
      }
      ISymbol x = F.Dummy("x");
      IExpr density = S.PDF.ofNIL(engine, parts[2], x);
      IExpr z = normalization(parts[2], parts[0], parts[1], engine);
      if (density.isNIL() || z.isNIL() || z.isZero()) {
        return F.NIL;
      }
      if (n <= 8 && isNormalTail(parts[2], parts[0], engine)) {
        return normalMoment(parts[2], parts[0], parts[1], z, n, engine);
      }
      IExpr integral = engine.evaluate(F.Integrate(F.Times(F.Power(x, F.ZZ(n)), density),
          F.list(x, parts[0], parts[1])));
      if (!integral.isFree(S.Integrate, true) || !integral.isFree(x, true)) {
        return F.NIL;
      }
      return engine.evaluate(F.Divide(integral, z));
    }

    /**
     * <code>Piecewise({{density/z, min &lt; x &lt;= max}}, 0)</code> for the value
     * <code>density</code> of the <code>PDF</code> of the inner distribution at <code>x</code>.
     */
    private static @AllowNIL IExpr mixedPDF(IAST dist, IExpr x, IExpr density, EvalEngine engine) {
      if (!dist.arg1().isList2()) {
        return F.NIL;
      }
      IExpr min = dist.arg1().first();
      IExpr max = dist.arg1().second();
      IExpr z = normalization(dist.arg2(), min, max, engine);
      if (z.isNIL() || z.isZero()) {
        return F.NIL;
      }
      return F.Piecewise(F.list(
          F.list(F.Divide(density, z), F.And(F.Less(min, x), F.LessEqual(x, max)))), F.C0);
    }

    /** The raw moment of a continuous or of a discrete truncation. */
    private static @AllowNIL IExpr moment(IAST dist, int n, EvalEngine engine) {
      if (parts(dist) == null) {
        DiscreteWindow window = DiscreteWindow.of(dist, engine);
        return window == null ? F.NIL : window.rawMoment(n, engine);
      }
      return rawMoment(dist, n, engine);
    }

    @Override
    public IExpr mean(IAST dist) {
      EvalEngine engine = EvalEngine.get();
      return kind(dist) == MIXED ? ofMixture(dist, S.Mean, engine) : moment(dist, 1, engine);
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      EvalEngine engine = EvalEngine.get();
      if (kind(dist) == MIXED) {
        return ofMixture(dist, S.Variance, engine);
      }
      IExpr firstMoment;
      IExpr secondMoment;
      if (parts(dist) == null) {
        // one window for both moments
        DiscreteWindow window = DiscreteWindow.of(dist, engine);
        if (window == null) {
          return F.NIL;
        }
        firstMoment = window.rawMoment(1, engine);
        secondMoment = window.rawMoment(2, engine);
      } else {
        firstMoment = rawMoment(dist, 1, engine);
        secondMoment = rawMoment(dist, 2, engine);
      }
      if (firstMoment.isNIL() || secondMoment.isNIL()) {
        return F.NIL;
      }
      return engine.evaluate(F.Subtract(secondMoment, F.Sqr(firstMoment)));
    }

    @Override
    public IExpr median(IAST dist) {
      return inverseCDF(dist, F.C1D2, EvalEngine.get());
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(java.util.Random random, IAST dist, int size) {
      EvalEngine engine = EvalEngine.get();
      IExpr[] parts = parts(dist);
      if (parts == null) {
        DiscreteWindow window = DiscreteWindow.of(dist, engine);
        return window == null ? F.NIL : discreteVariates(random, window, size, engine);
      }
      IExpr lower = cdfAt(parts[2], parts[0], false, engine);
      IExpr z = normalization(parts[2], parts[0], parts[1], engine);
      if (lower.isNIL() || z.isNIL()) {
        return F.NIL;
      }
      double lowerDouble = engine.evalN(lower).evalfNaN();
      double zDouble = engine.evalN(z).evalfNaN();
      if (!Double.isFinite(lowerDouble) || !Double.isFinite(zDouble) || zDouble <= 0.0) {
        return F.NIL;
      }
      final boolean normalTail = isNormalTail(parts[2], parts[0], engine);
      IASTAppendable result = F.ListAlloc(size);
      for (int i = 0; i < size; i++) {
        // inverse transform sampling on the truncated probability window
        final double p = random.nextDouble() * zDouble;
        IExpr variate = engine.evalN(normalTail //
            ? normalTailQuantile(parts[2], parts[0], F.num(p))
            : S.InverseCDF.ofNIL(engine, parts[2], F.num(lowerDouble + p)));
        if (!variate.isReal()) {
          return F.NIL;
        }
        result.append(variate);
      }
      return result;
    }

    /** The most values of a window whose cumulative probabilities a sample tabulates. */
    private static final int MAX_TABULATED = 100_000;

    /**
     * Inverse transform sampling on the window of a discrete truncation: the smallest value whose
     * cumulative probability within the window reaches a uniform number. Starting at the first
     * value of the window, the cumulative probabilities are tabulated once, as far as the samples
     * need them, and searched for each sample; a window without a first value asks
     * <code>InverseCDF</code> for every sample.
     */
    private static @AllowNIL IExpr discreteVariates(java.util.Random random, DiscreteWindow window,
        int size, EvalEngine engine) {
      double below = engine.evalN(window.below).evalfNaN();
      double mass = engine.evalN(window.mass).evalfNaN();
      if (!Double.isFinite(below) || !Double.isFinite(mass) || mass <= 0.0) {
        return F.NIL;
      }
      IASTAppendable result = F.ListAlloc(size);
      if (!window.first.isInteger()) {
        for (int i = 0; i < size; i++) {
          // within (below, below + mass], and never above 1 through rounding
          double probability = Math.min(1.0, below + (1.0 - random.nextDouble()) * mass);
          IExpr variate = S.InverseCDF.ofNIL(engine, window.inner, F.num(probability));
          if (!variate.isInteger()) {
            return F.NIL;
          }
          if (window.last.isInteger() && ((IInteger) variate).isGT((IInteger) window.last)) {
            variate = window.last;
          }
          result.append(variate);
        }
        return result;
      }
      int first = window.first.toIntDefault();
      if (F.isNotPresent(first)) {
        return F.NIL;
      }
      long last = window.last.isInteger() ? window.last.toLongDefault() : Long.MAX_VALUE;
      // cumulative[i]: the probability of first .. first + i within the window
      double[] cumulative = new double[64];
      int count = 0;
      double total = 0.0;
      for (int i = 0; i < size; i++) {
        double u = 1.0 - random.nextDouble();
        while ((count == 0 || cumulative[count - 1] < u) && first + (long) count <= last
            && count < MAX_TABULATED) {
          double p = engine.evalN(F.PDF(window.inner, F.ZZ(first + count))).evalfNaN();
          if (!Double.isFinite(p)) {
            return F.NIL;
          }
          total += p / mass;
          if (count == cumulative.length) {
            cumulative = java.util.Arrays.copyOf(cumulative, 2 * count);
          }
          cumulative[count++] = total;
        }
        int index = java.util.Arrays.binarySearch(cumulative, 0, count, u);
        if (index < 0) {
          index = -index - 1;
        }
        // a u which the rounded total doesn't reach takes the last tabulated value
        result.append(F.ZZ(first + Math.min(index, count - 1)));
      }
      return result;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  /**
   * <code>SplicedDistribution({w1, ..., wn}, {c0, c1, ..., cn}, {dist1, ..., distn})</code> - the
   * distribution which has the probability <code>wi/(w1+...+wn)</code> on the interval
   * <code>c(i-1) &lt; x &lt;= ci</code> and is distributed there as <code>disti</code>, i.e. a
   * mixture of the truncations <code>TruncatedDistribution({c(i-1), ci}, disti)</code>.
   *
   * <p>
   * The components are all continuous or all discrete.
   */
  public static final class SplicedDistribution extends AbstractEvaluator
      implements IContinuousDistribution, IDiscreteDistribution, ICDF, IPDF, IStatistics,
      ICentralMoment, IRandomVariate {

    /** The time limit in milliseconds for a moment of one component. */
    private static final long MOMENT_TIME_LIMIT = 10_000L;

    /** The component <code>dist</code> on the interval <code>min &lt; x &lt;= max</code>. */
    private static final class Piece {
      final IExpr dist;
      final IExpr min;
      final IExpr max;
      /** The probability of the interval. */
      final IExpr weight;
      /** The probability of all the intervals before this one. */
      final IExpr before;
      /** <code>CDF(dist, min)</code> */
      final IExpr below;
      /** <code>CDF(dist, max) - CDF(dist, min)</code> */
      final IExpr mass;

      private Piece(IExpr dist, IExpr min, IExpr max, IExpr weight, IExpr before, IExpr below,
          IExpr mass) {
        this.dist = dist;
        this.min = min;
        this.max = max;
        this.weight = weight;
        this.before = before;
        this.below = below;
        this.mass = mass;
      }

      /** <code>min &lt; x &lt;= max</code>, without an infinite end */
      IExpr condition(IExpr x) {
        return between(min, x, max);
      }

      /**
       * Whether the number <code>x</code> is outside of the interval, where the functions of the
       * component aren't needed and can have a pole.
       */
      boolean excludes(IExpr x, EvalEngine engine) {
        return x.isReal() && engine.evaluate(condition(x)).isFalse();
      }

      IAST truncated() {
        return F.binaryAST2(S.TruncatedDistribution, F.list(min, max), dist);
      }

      /**
       * <code>expr</code>, which holds for <code>x</code> in the interval of this piece, without
       * the cases outside of it.
       */
      IExpr restrict(IExpr expr, IExpr x, EvalEngine engine) {
        return expr.isAST(S.Piecewise) ? engine.evaluate(F.Refine(expr, condition(x))) : expr;
      }

      /**
       * The smallest value of the component in the interval: the lower end of the interval, or of
       * the support of <code>dist</code> if that is larger.
       */
      IExpr smallest(EvalEngine engine) {
        if (dist.isDiscreteDistribution()) {
          long support = DistributionRegion
              .supportLowerBound(StatisticsFunctions.getDiscreteDistribution(dist), dist);
          IExpr start = support == Long.MIN_VALUE ? min : F.Max(min, F.ZZ(support));
          return engine.evaluate(start.isNegativeInfinity() ? start : F.Ceiling(start));
        }
        if (!below.isZero()) {
          return min;
        }
        IExpr start = engine.evaluate(F.Max(min, F.InverseCDF(dist, F.C0)));
        return start.isFree(S.InverseCDF, true) ? start : min;
      }

      /** The probability <code>before + weight*(CDF(dist, x) - below)/mass</code>, or NIL. */
      @AllowNIL IExpr cumulative(IExpr x, EvalEngine engine) {
        if (TruncatedDistribution.isNormalTail(dist, min, engine)) {
          final IExpr upToX = TruncatedDistribution.probabilityUpTo(dist, min, x, engine);
          return upToX.isNIL() ? F.NIL
              : F.Plus(before, F.Times(weight, F.Divide(upToX, mass)));
        }
        IExpr cumulative = S.CDF.ofNIL(engine, dist, x);
        if (cumulative.isNIL()) {
          return F.NIL;
        }
        return F.Plus(before, F.Times(weight,
            F.Divide(F.Subtract(restrict(cumulative, x, engine), below), mass)));
      }

      /**
       * The quantile <code>InverseCDF(dist, below + (q - before)*mass/weight)</code> of a
       * probability <code>before &lt; q &lt;= before + weight</code>, or NIL.
       */
      @AllowNIL IExpr quantile(IExpr q, EvalEngine engine) {
        if (TruncatedDistribution.isNormalTail(dist, min, engine)) {
          return engine.evaluate(TruncatedDistribution.normalTailQuantile(dist, min,
              F.Times(F.Subtract(q, before), F.Divide(mass, weight))));
        }
        IExpr quantile = S.InverseCDF.ofNIL(engine, dist,
            F.Plus(below, F.Times(F.Subtract(q, before), F.Divide(mass, weight))));
        if (quantile.isAST(S.ConditionalExpression, 3)) {
          // the probability is always one between 0 and 1 here
          quantile = quantile.first();
        }
        if (quantile.isAST(S.Piecewise)) {
          return engine.evaluate(F.Refine(quantile,
              F.And(F.Less(before, q), F.Less(q, F.Plus(before, weight)))));
        }
        return quantile;
      }
    }

    /** <code>lower &lt; x &lt;= upper</code>, without an infinite end */
    private static IExpr between(IExpr lower, IExpr x, IExpr upper) {
      if (lower.isNegativeInfinity()) {
        return upper.isInfinity() ? S.True : F.LessEqual(x, upper);
      }
      if (upper.isInfinity()) {
        return F.Greater(x, lower);
      }
      return F.function(S.Inequality, lower, S.Less, x, S.LessEqual, upper);
    }

    /**
     * A spliced distribution as the mixture of its components, each truncated to the interval of
     * its thresholds. Another distribution is returned unchanged.
     *
     * @return {@link F#NIL} if the weights or the thresholds are no ones of a distribution
     */
    private static @AllowNIL IAST asMixture(IAST dist, EvalEngine engine) {
      if (!dist.isAST(S.SplicedDistribution)) {
        return dist;
      }
      if (!isSpliced(dist) || engine.evaluate(assumptions(dist)).isFalse()) {
        return F.NIL;
      }
      IAST thresholds = (IAST) dist.arg2();
      IAST components = (IAST) dist.arg3();
      IASTAppendable truncated = F.ListAlloc(components.argSize());
      for (int i = 1; i < components.size(); i++) {
        truncated.append(F.binaryAST2(S.TruncatedDistribution,
            F.list(thresholds.get(i), thresholds.get(i + 1)), components.get(i)));
      }
      return F.binaryAST2(S.MixtureDistribution, dist.arg1(), truncated);
    }

    /**
     * Whether there are <code>n</code> weights, <code>n+1</code> thresholds and <code>n</code>
     * distributions.
     */
    private static boolean isSpliced(IAST dist) {
      if (!dist.isAST3() || !dist.arg1().isList() || !dist.arg2().isList()
          || !dist.arg3().isList()) {
        return false;
      }
      final int n = dist.arg1().argSize();
      return n > 0 && dist.arg2().argSize() == n + 1 && dist.arg3().argSize() == n;
    }

    /**
     * The components with a positive weight.
     *
     * @return <code>null</code> if the arguments don't describe a distribution, or if a component
     *         has no probability on its interval
     */
    private static List<Piece> pieces(IAST dist, EvalEngine engine) {
      if (!isSpliced(dist) || new SplicedDistribution().kind(dist) == MIXED
          || engine.evaluate(assumptions(dist)).isFalse()) {
        return null;
      }
      IAST weights = (IAST) dist.arg1();
      IAST thresholds = (IAST) dist.arg2();
      IAST distributions = (IAST) dist.arg3();
      IExpr total = engine.evaluate(weights.apply(S.Plus));
      List<Piece> pieces = new ArrayList<>(weights.argSize());
      IExpr before = F.C0;
      for (int i = 1; i < weights.size(); i++) {
        IExpr weight = engine.evaluate(F.Divide(weights.get(i), total));
        if (weight.isZero()) {
          continue;
        }
        IExpr inner = distributions.get(i);
        IExpr min = thresholds.get(i);
        IExpr max = thresholds.get(i + 1);
        IExpr below = TruncatedDistribution.cdfAt(inner, min, false, engine);
        IExpr mass = TruncatedDistribution.normalization(inner, min, max, engine);
        if (below.isNIL() || mass.isNIL() || mass.isZero()) {
          return null;
        }
        pieces.add(new Piece(inner, min, max, weight, before, below, mass));
        before = engine.evaluate(F.Plus(before, weight));
      }
      return pieces.isEmpty() ? null : pieces;
    }

    /** No weight is negative, their sum is positive, and the thresholds increase. */
    private static IAST assumptions(IAST dist) {
      IASTAppendable and = F.ast(S.And, 3);
      for (IExpr weight : (IAST) dist.arg1()) {
        and.append(F.GreaterEqual(weight, F.C0));
      }
      and.append(F.Greater(((IAST) dist.arg1()).apply(S.Plus), F.C0));
      and.append(((IAST) dist.arg2()).apply(S.Less));
      return and;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      return isSpliced(dist) ? assumptions(dist) : F.NIL;
    }

    @Override
    public int kind(IAST dist) {
      return isSpliced(dist) ? IDistribution.commonKind((IAST) dist.arg3()) : MIXED;
    }

    @Override
    public int getSupportLowerBound(IExpr distribution) {
      List<Piece> pieces =
          distribution.isAST() ? pieces((IAST) distribution, EvalEngine.get()) : null;
      return pieces == null ? Integer.MIN_VALUE
          : new TruncatedDistribution().getSupportLowerBound(pieces.get(0).truncated());
    }

    @Override
    public int getSupportUpperBound(IExpr distribution) {
      List<Piece> pieces =
          distribution.isAST() ? pieces((IAST) distribution, EvalEngine.get()) : null;
      return pieces == null ? Integer.MAX_VALUE
          : new TruncatedDistribution()
              .getSupportUpperBound(pieces.get(pieces.size() - 1).truncated());
    }

    /** The components in their canonical form, like <code>NormalDistribution(0,1)</code>. */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!isSpliced(ast)) {
        return F.NIL;
      }
      IAST distributions = (IAST) ast.arg3();
      IAST checked = distributions.map(x -> {
        IDistribution evaluator =
            x.isAST() ? ((IAST) x).headInstanceOf(IDistribution.class) : null;
        IAST canonical = evaluator == null ? F.NIL : evaluator.checkParameters((IAST) x);
        return canonical.isPresent() ? canonical : x;
      });
      return checked.equals(distributions) ? F.NIL : ast.setAtCopy(3, checked);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (k.isList()) {
        return ((IAST) k).map(x -> F.PDF(dist, x));
      }
      List<Piece> pieces = k.isPresent() ? pieces(dist, engine) : null;
      if (pieces == null) {
        return F.NIL;
      }
      IASTAppendable cases = F.ListAlloc(pieces.size());
      for (Piece piece : pieces) {
        if (piece.excludes(k, engine)) {
          continue;
        }
        IExpr density = S.PDF.ofNIL(engine, piece.dist, k);
        if (density.isNIL()) {
          return F.NIL;
        }
        cases.append(F.list(F.Times(piece.weight,
            F.Divide(piece.restrict(density, k, engine), piece.mass)), piece.condition(k)));
      }
      return F.Piecewise(cases, F.C0);
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (k.isList()) {
        return ((IAST) k).map(x -> F.CDF(dist, x));
      }
      List<Piece> pieces = k.isPresent() ? pieces(dist, engine) : null;
      if (pieces == null) {
        return F.NIL;
      }
      IASTAppendable cases = F.ListAlloc(2 * pieces.size() + 1);
      IExpr end = F.NIL;
      for (Piece piece : pieces) {
        if (end.isPresent() && !end.equals(piece.min)) {
          // the interval of a component without weight
          cases.append(F.list(piece.before, between(end, k, piece.min)));
        }
        end = piece.max;
        if (piece.excludes(k, engine)) {
          continue;
        }
        IExpr cumulative = piece.cumulative(k, engine);
        if (cumulative.isNIL()) {
          return F.NIL;
        }
        cases.append(F.list(cumulative, piece.condition(k)));
      }
      if (!end.isInfinity()) {
        cases.append(F.list(F.C1, F.Greater(k, end)));
      }
      return F.Piecewise(cases, F.C0);
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (k.isList()) {
        return ((IAST) k).map(x -> F.InverseCDF(dist, x));
      }
      List<Piece> pieces = k.isPresent() ? pieces(dist, engine) : null;
      if (pieces == null) {
        return F.NIL;
      }
      IASTAppendable cases = F.ListAlloc(pieces.size() + 1);
      cases.append(F.list(pieces.get(0).smallest(engine), F.LessEqual(k, F.C0)));
      for (Piece piece : pieces) {
        IExpr condition = between(piece.before, k,
            engine.evaluate(F.Plus(piece.before, piece.weight)));
        if (k.isReal() && engine.evaluate(condition).isFalse()) {
          // the quantile function of another component can't take this probability
          continue;
        }
        IExpr quantile = piece.quantile(k, engine);
        if (quantile.isNIL()) {
          return F.NIL;
        }
        cases.append(F.list(quantile, condition));
      }
      return F.ConditionalExpression(
          F.Piecewise(cases, pieces.get(pieces.size() - 1).max),
          F.LessEqual(F.C0, k, F.C1));
    }

    /** The raw moment <code>Sum(wi*moment(truncation i, n))</code>, or NIL. */
    private static @AllowNIL IExpr rawMoment(List<Piece> pieces, int n, EvalEngine engine) {
      IASTAppendable sum = F.PlusAlloc(pieces.size());
      for (Piece piece : pieces) {
        IExpr moment = TimeLimits.callOrNil(engine,
            () -> TruncatedDistribution.moment(piece.truncated(), n, engine), MOMENT_TIME_LIMIT);
        if (moment.isNIL()) {
          return F.NIL;
        }
        sum.append(F.Times(piece.weight, moment));
      }
      return engine.evaluate(sum);
    }

    /**
     * The raw moments <code>0, 1, ..., n</code>, or <code>null</code> if one of them is unknown.
     */
    private static IExpr[] rawMoments(IAST dist, int n) {
      EvalEngine engine = EvalEngine.get();
      List<Piece> pieces = pieces(dist, engine);
      if (pieces == null) {
        return null;
      }
      IExpr[] moments = new IExpr[n + 1];
      moments[0] = F.C1;
      for (int i = 1; i <= n; i++) {
        moments[i] = rawMoment(pieces, i, engine);
        if (moments[i].isNIL()) {
          return null;
        }
      }
      return moments;
    }

    /**
     * The central moment <code>Sum(Binomial(n,i)*m(i)*(-m(1))^(n-i), {i,0,n})</code> for the raw
     * moments <code>m</code>.
     */
    private static IExpr central(IExpr[] m, int n) {
      IASTAppendable sum = F.PlusAlloc(n + 1);
      for (int i = 0; i <= n; i++) {
        IExpr binomial = F.Binomial(F.ZZ(n), F.ZZ(i));
        // the power 0 of a mean which is 0 is 1
        IExpr power = i == n ? F.C1 : F.Power(m[1], F.ZZ(n - i));
        sum.append(F.Times((n - i) % 2 == 0 ? F.C1 : F.CN1, binomial, m[i], power));
      }
      return sum;
    }

    /** The central moment <code>n</code>, divided by the power n of the standard deviation. */
    private static @AllowNIL IExpr standardized(IAST dist, int n) {
      IExpr[] m = rawMoments(dist, n);
      return m == null ? F.NIL : F.Divide(central(m, n), F.Power(central(m, 2), F.QQ(n, 2)));
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IExpr[] m = rawMoments(dist, 1);
      return m == null ? F.NIL : m[1];
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IExpr[] m = rawMoments(dist, 2);
      return m == null ? F.NIL : F.Subtract(m[2], F.Sqr(m[1]));
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return standardized(dist, 3);
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      return standardized(dist, 4);
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      final int n = m.toIntDefault();
      if (n < 1) {
        return n == 0 ? F.C1 : F.NIL;
      }
      IExpr[] moments = rawMoments(dist, n);
      return moments == null ? F.NIL : central(moments, n);
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return inverseCDF(dist, F.C1D2, EvalEngine.get());
    }

    /**
     * The number of samples of each component is drawn first, sample by sample, so that the
     * components take turns in the result.
     */
    @Override
    public @AllowNIL IExpr randomVariate(java.util.Random random, IAST dist, int size) {
      EvalEngine engine = EvalEngine.get();
      List<Piece> pieces = pieces(dist, engine);
      if (pieces == null) {
        return F.NIL;
      }
      double[] upTo = new double[pieces.size()];
      for (int i = 0; i < upTo.length; i++) {
        Piece piece = pieces.get(i);
        upTo[i] = engine.evalN(F.Plus(piece.before, piece.weight)).evalfNaN();
        if (Double.isNaN(upTo[i])) {
          return F.NIL;
        }
      }
      int[] component = new int[size];
      int[] count = new int[upTo.length];
      for (int i = 0; i < size; i++) {
        double u = random.nextDouble();
        while (component[i] < upTo.length - 1 && u >= upTo[component[i]]) {
          component[i]++;
        }
        count[component[i]]++;
      }
      TruncatedDistribution sampler = new TruncatedDistribution();
      IAST[] samples = new IAST[upTo.length];
      for (int i = 0; i < upTo.length; i++) {
        IExpr drawn = sampler.randomVariate(random, pieces.get(i).truncated(), count[i]);
        if (!drawn.isList()) {
          return F.NIL;
        }
        samples[i] = (IAST) drawn;
      }
      int[] next = new int[upTo.length];
      return F.mapRange(0, size, i -> samples[component[i]].get(++next[component[i]]));
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   * <code>EmpiricalDistribution({x1, x2, ...})</code> - the discrete distribution which assigns
   * each distinct data value its relative frequency. It evaluates to a {@link S#DataDistribution}.
   */
  public static final class EmpiricalDistribution extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.isAST1()) {
        return F.NIL;
      }
      IAST data;
      IAST weights = F.NIL;
      if (ast.arg1().isRuleAST() && ast.arg1().first().isList() && ast.arg1().second().isList()) {
        // EmpiricalDistribution({w1, w2, ...} -> {x1, x2, ...})
        weights = (IAST) ast.arg1().first();
        data = (IAST) ast.arg1().second();
        if (weights.size() != data.size()) {
          return F.NIL;
        }
        for (int i = 1; i < weights.size(); i++) {
          if (!weights.get(i).isReal() || weights.get(i).isNegative()) {
            return F.NIL;
          }
        }
      } else if (ast.arg1().isList()) {
        data = (IAST) ast.arg1();
      } else {
        return F.NIL;
      }
      if (data.size() < 2) {
        return F.NIL;
      }
      int n = data.argSize();
      Integer[] order = new Integer[n];
      boolean inexact = false;
      // the probabilities get the least precision of the inexact numbers: machine numbers, or
      // the fewest digits of the arbitrary precision ones
      boolean machine = false;
      long leastDigits = Long.MAX_VALUE;
      for (int i = 1; i < data.size(); i++) {
        if (!data.get(i).isReal()) {
          return F.NIL;
        }
        for (IExpr z : new IExpr[] {data.get(i), weights.isPresent() ? weights.get(i) : F.C0}) {
          if (z.isInexactNumber()) {
            inexact = true;
            if (z instanceof org.matheclipse.core.expression.ApfloatNum) {
              leastDigits =
                  Math.min(leastDigits, ((org.matheclipse.core.expression.ApfloatNum) z).precision());
            } else {
              machine = true;
            }
          }
        }
        order[i - 1] = i;
      }
      final IAST values = data;
      Arrays.sort(order, (a, b) -> values.get(a).compareTo(values.get(b)));

      IASTAppendable distinct = F.ListAlloc(n);
      IASTAppendable sums = F.ListAlloc(n);
      IASTAppendable total = F.PlusAlloc(n);
      int i = 0;
      while (i < n) {
        IExpr value = values.get(order[i]);
        IASTAppendable sum = F.PlusAlloc(4);
        int count = 0;
        while (i + count < n && values.get(order[i + count]).equals(value)) {
          sum.append(weights.isPresent() ? weights.get(order[i + count]) : F.C1);
          count++;
        }
        distinct.append(value);
        sums.append(sum.oneIdentity0());
        total.append(sum.oneIdentity0());
        i += count;
      }
      IExpr totalWeight = engine.evaluate(total.oneIdentity0());
      if (totalWeight.isZero()) {
        return F.NIL;
      }
      // the probabilities are machine numbers for inexact values or weights; the CDF at or above
      // the largest value is still the exact 1
      final boolean numeric = inexact;
      final boolean machineProbabilities = machine || leastDigits == Long.MAX_VALUE;
      final long digits = leastDigits;
      IASTAppendable probabilities = F.mapRange(1, sums.size(), j -> {
        IExpr probability = engine.evaluate(F.Divide(sums.get(j), totalWeight));
        if (!numeric) {
          return probability;
        }
        return machineProbabilities ? engine.evalN(probability)
            : engine.evaluate(F.N(probability, F.ZZ(digits)));
      });
      return F.quaternary(S.DataDistribution, S.Empirical, F.list(probabilities, distinct, S.False),
          F.C1, F.ZZ(n));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.NOATTRIBUTE);
    }
  }

  /**
   * <code>HistogramDistribution(data)</code> or <code>HistogramDistribution(data, {w})</code> - the
   * piecewise constant distribution of a histogram of <code>data</code>. It evaluates to a
   * {@link S#DataDistribution}.
   */
  public static final class HistogramDistribution extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() < 1 || ast.argSize() > 2 || !ast.arg1().isList() || ast.arg1().size() < 2) {
        return F.NIL;
      }
      IAST data = (IAST) ast.arg1();
      double[] numeric = new double[data.argSize()];
      IExpr[] values = new IExpr[data.argSize()];
      for (int i = 1; i < data.size(); i++) {
        if (!data.get(i).isReal()) {
          return F.NIL;
        }
        values[i - 1] = data.get(i);
        numeric[i - 1] = data.get(i).evalfNaN();
        if (Double.isNaN(numeric[i - 1])) {
          return F.NIL;
        }
      }
      IExpr width = F.NIL;
      if (ast.isAST2()) {
        if (ast.arg2().isList1()) {
          width = ast.arg2().first();
        } else {
          return F.NIL;
        }
      }
      Arrays.sort(values, (a, b) -> a.compareTo(b));
      Arrays.sort(numeric);
      IExpr min = values[0];
      IExpr max = values[values.length - 1];
      if (width.isNIL()) {
        width = F.num(org.matheclipse.core.builtin.graphics.Histogram.binWidth(numeric,
            numeric[0], numeric[numeric.length - 1]));
      }
      IExpr origin = origin(min, width);
      if (origin.isInexactNumber() && !width.isInexactNumber()) {
        // the centered fallback is computed numerically, so the whole histogram becomes numeric
        width = engine.evaluate(F.N(width));
      }
      double widthDouble = width.evalfNaN();
      double originDouble = origin.evalfNaN();
      if (Double.isNaN(widthDouble) || Double.isNaN(originDouble) || widthDouble <= 0.0) {
        return F.NIL;
      }
      int binCount =
          (int) Math.floor((numeric[numeric.length - 1] - originDouble) / widthDouble) + 1;
      if (binCount < 1 || binCount > Config.MAX_AST_SIZE) {
        return F.NIL;
      }
      IASTAppendable bins = F.ListAlloc(binCount + 1);
      for (int i = 0; i <= binCount; i++) {
        bins.append(engine.evaluate(F.Plus(origin, F.Times(F.ZZ(i), width))));
      }
      int[] counts = new int[binCount];
      for (int i = 0; i < numeric.length; i++) {
        int bin = (int) Math.floor((numeric[i] - originDouble) / widthDouble);
        if (bin < 0) {
          bin = 0;
        } else if (bin >= binCount) {
          bin = binCount - 1;
        }
        counts[bin]++;
      }
      int n = numeric.length;
      IASTAppendable densities = F.ListAlloc(binCount);
      for (int i = 0; i < binCount; i++) {
        // count/(n*width)
        densities.append(engine.evaluate(F.Divide(F.ZZ(counts[i]), F.Times(F.ZZ(n), width))));
      }
      return F.quaternary(S.DataDistribution, S.Histogram, F.list(densities, bins), F.C1, F.ZZ(n));
    }

    /**
     * The left edge of the first bin: the largest multiple of <code>width</code> not greater than
     * <code>min</code>. If <code>min</code> is itself such a multiple the bins are centered on the
     * data instead, which is computed numerically.
     */
    private static IExpr origin(IExpr min, IExpr width) {
      EvalEngine engine = EvalEngine.get();
      IExpr multiple = engine.evaluate(F.Floor(F.Divide(min, width)));
      IExpr candidate = engine.evaluate(F.Times(multiple, width));
      if (engine.evaluate(F.Equal(candidate, min)).isTrue()) {
        return engine.evaluate(F.N(F.Subtract(min, F.Divide(width, F.C2))));
      }
      return candidate;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.NOATTRIBUTE);
    }
  }

  /**
   * <code>DataDistribution(Empirical|Histogram, payload, 1, n)</code> - the distribution derived
   * from a data set by {@link S#EmpiricalDistribution} or {@link S#HistogramDistribution}.
   */
  public static final class DataDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics, IRandomVariate {

    /** <code>{probabilities, values}</code> of an empirical distribution. */
    private static IAST[] empirical(IAST dist) {
      if (dist.argSize() == 4 && dist.arg1() == S.Empirical && dist.arg2().isList()
          && dist.arg2().size() >= 3 && dist.arg2().first().isList()
          && dist.arg2().second().isList()) {
        return new IAST[] {(IAST) dist.arg2().first(), (IAST) dist.arg2().second()};
      }
      return null;
    }

    /**
     * <code>Expectation(expr, Distributed(x, dist))</code> of an empirical distribution: the sum of
     * the values of <code>expr</code> at the data values, weighted with their probabilities.
     *
     * @return {@link F#NIL} if <code>dist</code> isn't an empirical distribution
     */
    public static @AllowNIL IExpr empiricalExpectation(IAST dist, IExpr expr, IExpr x, EvalEngine engine) {
      IAST[] e = empirical(dist);
      if (e == null || e[0].size() != e[1].size()) {
        return F.NIL;
      }
      IAST probabilities = e[0];
      IAST values = e[1];
      IASTAppendable sum = F.PlusAlloc(values.argSize());
      for (int i = 1; i < values.size(); i++) {
        sum.append(F.Times(probabilities.get(i), F.subst(expr, x, values.get(i))));
      }
      return engine.evaluate(sum);
    }

    /** The density of an empirical distribution is the probability of the value. */
    @Override
    public @AllowNIL IExpr cdfBelow(IAST dist, IExpr x, EvalEngine engine) {
      return empirical(dist) == null ? F.CDF(dist, x) : F.Subtract(F.CDF(dist, x), F.PDF(dist, x));
    }

    /** <code>{densities, binBoundaries}</code> of a histogram distribution. */
    private static IAST[] histogram(IAST dist) {
      if (dist.argSize() == 4 && dist.arg1() == S.Histogram && dist.arg2().isList2()
          && dist.arg2().first().isList() && dist.arg2().second().isList()) {
        return new IAST[] {(IAST) dist.arg2().first(), (IAST) dist.arg2().second()};
      }
      return null;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (KernelMixtureDistribution.isKernelMixture(dist)) {
        return KernelMixtureDistribution.cdf(dist, k, engine);
      }
      IAST[] e = empirical(dist);
      if (e != null) {
        if (k.isNIL()) {
          return F.NIL;
        }
        IAST probabilities = e[0];
        IAST values = e[1];
        IASTAppendable sum = F.PlusAlloc(values.argSize());
        for (int i = 1; i < values.size(); i++) {
          IExpr lessEqual = engine.evaluate(F.LessEqual(values.get(i), k));
          if (!lessEqual.isTrue() && !lessEqual.isFalse()) {
            return F.NIL;
          }
          if (lessEqual.isTrue()) {
            sum.append(probabilities.get(i));
          }
        }
        if (sum.argSize() == values.argSize()) {
          // at or above the largest value: the sum of inexact probabilities may miss 1 by an ulp
          return F.C1;
        }
        return sum;
      }
      IAST[] h = histogram(dist);
      if (h != null && k.isPresent()) {
        IAST densities = h[0];
        IAST bins = h[1];
        IExpr cumulative = F.C0;
        IASTAppendable sum = F.PlusAlloc(densities.argSize() + 1);
        sum.append(F.Boole(F.GreaterEqual(k, bins.get(bins.size() - 1))));
        for (int i = 1; i < densities.size(); i++) {
          IExpr left = bins.get(i);
          IExpr inside = F.Boole(F.Inequality(left, S.LessEqual, k, S.Less, bins.get(i + 1)));
          sum.append(
              F.Times(F.Plus(cumulative, F.Times(densities.get(i), F.Subtract(k, left))), inside));
          cumulative = engine.evaluate(
              F.Plus(cumulative, F.Times(densities.get(i), F.Subtract(bins.get(i + 1), left))));
        }
        return sum;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_4_4;
    }

    @Override
    public IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      return quantile(dist, k, engine);
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      EvalEngine engine = EvalEngine.get();
      if (KernelMixtureDistribution.isKernelMixture(dist)) {
        return KernelMixtureDistribution.mean(dist, engine);
      }
      IAST[] e = empirical(dist);
      if (e != null) {
        return engine.evaluate(weightedSum(e[0], e[1], 1));
      }
      IAST[] h = histogram(dist);
      if (h != null) {
        return engine.evaluate(histogramMoment(h[0], h[1], 1));
      }
      return F.NIL;
    }

    @Override
    public IExpr median(IAST dist) {
      return quantile(dist, F.C1D2, EvalEngine.get());
    }

    /** <code>Sum(p_i*v_i^exponent)</code> */
    private static IExpr weightedSum(IAST probabilities, IAST values, int exponent) {
      IASTAppendable sum = F.PlusAlloc(values.argSize());
      for (int i = 1; i < values.size(); i++) {
        sum.append(F.Times(probabilities.get(i), F.Power(values.get(i), F.ZZ(exponent))));
      }
      return sum;
    }

    /**
     * <code>Integrate(x^exponent*density)</code> over all bins, i.e.
     * <code>Sum(d_i*(b_(i+1)^(e+1) - b_i^(e+1))/(e+1))</code>.
     */
    private static IExpr histogramMoment(IAST densities, IAST bins, int exponent) {
      IExpr power = F.ZZ(exponent + 1);
      IASTAppendable sum = F.PlusAlloc(densities.argSize());
      for (int i = 1; i < densities.size(); i++) {
        sum.append(F.Times(densities.get(i), F.Divide(
            F.Subtract(F.Power(bins.get(i + 1), power), F.Power(bins.get(i), power)), power)));
      }
      return sum;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (KernelMixtureDistribution.isKernelMixture(dist)) {
        return KernelMixtureDistribution.pdf(dist, k, engine);
      }
      IAST[] e = empirical(dist);
      if (e != null) {
        if (k.isNIL()) {
          return F.NIL;
        }
        IAST probabilities = e[0];
        IAST values = e[1];
        for (int i = 1; i < values.size(); i++) {
          IExpr equal = engine.evaluate(F.Equal(values.get(i), k));
          if (!equal.isTrue() && !equal.isFalse()) {
            return F.NIL;
          }
          if (equal.isTrue()) {
            return probabilities.get(i);
          }
        }
        return F.C0;
      }
      IAST[] h = histogram(dist);
      if (h != null && k.isPresent()) {
        IAST densities = h[0];
        IAST bins = h[1];
        IASTAppendable sum = F.PlusAlloc(densities.argSize());
        for (int i = 1; i < densities.size(); i++) {
          sum.append(F.Times(densities.get(i),
              F.Boole(F.Inequality(bins.get(i), S.LessEqual, k, S.Less, bins.get(i + 1)))));
        }
        return sum;
      }
      return F.NIL;
    }

    /** The smallest value whose cumulative probability reaches <code>q</code>. */
    private static @AllowNIL IExpr quantile(IAST dist, IExpr q, EvalEngine engine) {
      if (q.isNIL()) {
        return F.NIL;
      }
      if (KernelMixtureDistribution.isKernelMixture(dist)) {
        return KernelMixtureDistribution.quantile(dist, q, engine);
      }
      IAST[] h = histogram(dist);
      if (h != null) {
        return histogramQuantile(h[0], h[1], q, engine);
      }
      IAST[] e = empirical(dist);
      if (e == null) {
        return F.NIL;
      }
      IAST probabilities = e[0];
      IAST values = e[1];
      IExpr cumulative = F.C0;
      for (int i = 1; i < values.size(); i++) {
        cumulative = engine.evaluate(F.Plus(cumulative, probabilities.get(i)));
        IExpr reached = engine.evaluate(F.GreaterEqual(cumulative, q));
        if (!reached.isTrue() && !reached.isFalse()) {
          return F.NIL;
        }
        if (reached.isTrue()) {
          return values.get(i);
        }
      }
      return values.get(values.argSize());
    }

    /**
     * The inverse of the piecewise linear CDF of a histogram: the point of the first bin with
     * positive mass at which the accumulated mass reaches <code>q</code>.
     */
    private static @AllowNIL IExpr histogramQuantile(IAST densities, IAST bins, IExpr q,
        EvalEngine engine) {
      if (!q.isReal()) {
        return F.NIL;
      }
      if (((IReal) q).isLT(F.C0) || ((IReal) q).isGT(F.C1)) {
        return S.Undefined;
      }
      IExpr cumulative = F.C0;
      for (int i = 1; i < densities.size(); i++) {
        IExpr density = densities.get(i);
        IExpr left = bins.get(i);
        IExpr mass = engine.evaluate(F.Times(density, F.Subtract(bins.get(i + 1), left)));
        if (!mass.isReal()) {
          return F.NIL;
        }
        if (!((IReal) mass).isPositive()) {
          continue;
        }
        IExpr next = engine.evaluate(F.Plus(cumulative, mass));
        if (!next.isReal()) {
          return F.NIL;
        }
        if (!((IReal) next).isLT((IReal) q)) {
          // left + (q - cumulative)/density
          return engine.evaluate(F.Plus(left, F.Divide(F.Subtract(q, cumulative), density)));
        }
        cumulative = next;
      }
      return bins.last();
    }

    @Override
    public @AllowNIL IExpr randomVariate(java.util.Random random, IAST dist, int size) {
      if (KernelMixtureDistribution.isKernelMixture(dist)) {
        return KernelMixtureDistribution.randomVariate(random, dist, size);
      }
      IAST[] h = histogram(dist);
      if (h != null) {
        EvalEngine engine = EvalEngine.get();
        IASTAppendable result = F.ListAlloc(size);
        for (int s = 0; s < size; s++) {
          IExpr sample = histogramQuantile(h[0], h[1], F.num(random.nextDouble()), engine);
          if (!sample.isReal()) {
            return F.NIL;
          }
          result.append(sample);
        }
        return result;
      }
      IAST[] e = empirical(dist);
      if (e == null) {
        return F.NIL;
      }
      IAST probabilities = e[0];
      IAST values = e[1];
      IASTAppendable result = F.ListAlloc(size);
      for (int s = 0; s < size; s++) {
        double u = random.nextDouble();
        double cumulative = 0.0;
        IExpr sample = values.get(values.argSize());
        for (int i = 1; i < values.size(); i++) {
          cumulative += probabilities.get(i).evalfNaN();
          if (u < cumulative) {
            sample = values.get(i);
            break;
          }
        }
        result.append(sample);
      }
      return size == 1 ? result.arg1() : result;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return standardizedMoment(dist, 3);
    }

    /** The kurtosis of the distribution of a data set. */
    static @AllowNIL IExpr kurtosis(IAST dist) {
      return standardizedMoment(dist, 4);
    }

    /**
     * The central moment of order <code>r</code> divided by the power <code>r/2</code> of the
     * variance.
     */
    private static @AllowNIL IExpr standardizedMoment(IAST dist, int r) {
      final IExpr moment = centralMoment(dist, r);
      if (moment.isNIL()) {
        return F.NIL;
      }
      final IExpr variance = EvalEngine.get().evaluate(centralMoment(dist, 2));
      return variance.isZero() ? S.Indeterminate
          : F.Divide(moment, F.Power(variance, F.QQ(r, 2)));
    }

    /** The highest order of a moment of a data distribution. */
    private static final int MAX_MOMENT_ORDER = 1000;

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr r) {
      final int order = r.toIntDefault();
      if (order >= 0 && order <= MAX_MOMENT_ORDER) {
        IAST[] e = empirical(dist);
        if (e != null) {
          return order == 0 ? F.C1 : weightedSum(e[0], e[1], order);
        }
        IAST[] h = histogram(dist);
        if (h != null) {
          return order == 0 ? F.C1 : histogramMoment(h[0], h[1], order);
        }
      }
      return IStatistics.super.moment(dist, r);
    }

    /**
     * The central moment of order <code>r</code>, from the values themselves, shifted by the mean.
     *
     * @return {@link F#NIL} for a kernel mixture
     */
    private static @AllowNIL IExpr centralMoment(IAST dist, int r) {
      IAST[] e = empirical(dist);
      IAST[] h = e == null ? histogram(dist) : null;
      if (e == null && h == null) {
        return F.NIL;
      }
      EvalEngine engine = EvalEngine.get();
      IExpr mean = engine.evaluate(
          e != null ? weightedSum(e[0], e[1], 1) : histogramMoment(h[0], h[1], 1));
      IAST values = e != null ? e[1] : h[1];
      IAST shifted = values.map(v -> engine.evaluate(F.Subtract(v, mean)), 1);
      return e != null ? weightedSum(e[0], shifted, r) : histogramMoment(h[0], shifted, r);
    }

    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      IExpr cdf = cdf(dist, k, engine);
      return cdf.isPresent() ? engine.evaluate(F.Subtract(F.C1, cdf)) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      EvalEngine engine = EvalEngine.get();
      if (KernelMixtureDistribution.isKernelMixture(dist)) {
        return KernelMixtureDistribution.variance(dist, engine);
      }
      IAST[] e = empirical(dist);
      if (e != null) {
        IExpr mean = engine.evaluate(weightedSum(e[0], e[1], 1));
        return engine.evaluate(F.Subtract(weightedSum(e[0], e[1], 2), F.Sqr(mean)));
      }
      IAST[] h = histogram(dist);
      if (h != null) {
        IExpr mean = engine.evaluate(histogramMoment(h[0], h[1], 1));
        return engine.evaluate(F.Subtract(histogramMoment(h[0], h[1], 2), F.Sqr(mean)));
      }
      return F.NIL;
    }
  }

  /**
   * <code>SmoothKernelDistribution(data)</code>, <code>SmoothKernelDistribution(data, bw)</code>
   * or <code>SmoothKernelDistribution(data, bw, kernel)</code> - the kernel density estimate of the
   * one dimensional <code>data</code>: the mixture with equal weights of the kernel, scaled to the
   * standard deviation <code>bw</code>, centered at each data point.
   *
   * <p>
   * The kernel is <code>"Gaussian"</code> (default), <code>"Epanechnikov"</code>,
   * <code>"Biweight"</code>, <code>"Triweight"</code>, <code>"Triangular"</code>,
   * <code>"Rectangular"</code>, <code>"Cosine"</code> or <code>"SemiCircle"</code>. The bandwidth
   * <code>Automatic</code> or <code>"Silverman"</code> is Silverman's rule
   * <code>0.9*Min(sigma, IQR/1.34)*n^(-1/5)</code>, with the sample standard deviation and the
   * interquartile range of the linearly interpolated quartiles. The distribution functions are
   * computed numerically.
   */
  public static final class SmoothKernelDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics, IRandomVariate {

    /**
     * A kernel: the Gaussian, Epanechnikov and rectangular kernels have variance <code>1</code>,
     * the biweight, triweight, triangular, cosine and semicircle kernels live on
     * <code>[-1, 1]</code>.
     */
    private enum Kernel {
      GAUSSIAN(Double.POSITIVE_INFINITY), //
      EPANECHNIKOV(Math.sqrt(5.0)), //
      BIWEIGHT(1.0), //
      TRIWEIGHT(1.0), //
      TRIANGULAR(1.0), //
      RECTANGULAR(Math.sqrt(3.0)), //
      COSINE(1.0), //
      SEMICIRCLE(1.0);

      /** the half width <code>a</code> of the support <code>[-a, a]</code> */
      final double radius;

      Kernel(double radius) {
        this.radius = radius;
      }

      /** The density at <code>u</code>. */
      double pdf(double u) {
        if (this == GAUSSIAN) {
          return Math.exp(-0.5 * u * u) / Math.sqrt(2.0 * Math.PI);
        }
        double t = u / radius;
        if (t <= -1.0 || t >= 1.0) {
          return 0.0;
        }
        double s = 1.0 - t * t;
        double density;
        switch (this) {
          case EPANECHNIKOV:
            density = 0.75 * s;
            break;
          case BIWEIGHT:
            density = 15.0 / 16.0 * s * s;
            break;
          case TRIWEIGHT:
            density = 35.0 / 32.0 * s * s * s;
            break;
          case TRIANGULAR:
            density = 1.0 - Math.abs(t);
            break;
          case RECTANGULAR:
            density = 0.5;
            break;
          case COSINE:
            density = Math.PI / 4.0 * Math.cos(Math.PI * t / 2.0);
            break;
          default:
            // SEMICIRCLE
            density = 2.0 / Math.PI * Math.sqrt(s);
            break;
        }
        return density / radius;
      }

      /** The distribution function at <code>u</code>. */
      double cdf(double u) {
        if (this == GAUSSIAN) {
          return 0.5 * org.hipparchus.special.Erf.erfc(-u / Math.sqrt(2.0));
        }
        double t = u / radius;
        if (t <= -1.0) {
          return 0.0;
        }
        if (t >= 1.0) {
          return 1.0;
        }
        double t2 = t * t;
        switch (this) {
          case EPANECHNIKOV:
            return (2.0 + 3.0 * t - t * t2) / 4.0;
          case BIWEIGHT:
            return 0.5 + 15.0 / 16.0 * t * (1.0 - 2.0 * t2 / 3.0 + t2 * t2 / 5.0);
          case TRIWEIGHT:
            return 0.5 + 35.0 / 32.0 * t * (1.0 - t2 + 3.0 * t2 * t2 / 5.0 - t2 * t2 * t2 / 7.0);
          case TRIANGULAR:
            return t < 0.0 ? 0.5 * (1.0 + t) * (1.0 + t) : 1.0 - 0.5 * (1.0 - t) * (1.0 - t);
          case RECTANGULAR:
            return 0.5 * (1.0 + t);
          case COSINE:
            return 0.5 * (1.0 + Math.sin(Math.PI * t / 2.0));
          default:
            // SEMICIRCLE
            return 0.5 + (t * Math.sqrt(1.0 - t2) + Math.asin(t)) / Math.PI;
        }
      }

      /** A sample of the kernel. */
      double sample(java.util.Random random) {
        if (this == GAUSSIAN) {
          return random.nextGaussian();
        }
        // invert the distribution function by bisection
        double p = random.nextDouble();
        double low = -radius;
        double high = radius;
        for (int i = 0; i < 60; i++) {
          double middle = 0.5 * (low + high);
          if (cdf(middle) < p) {
            low = middle;
          } else {
            high = middle;
          }
        }
        return 0.5 * (low + high);
      }

      static Kernel of(IExpr name) {
        if (!name.isString()) {
          return null;
        }
        for (Kernel kernel : values()) {
          if (kernel.name().equalsIgnoreCase(name.toString())) {
            return kernel;
          }
        }
        return null;
      }
    }

    /** The number of points of the grid that holds the density. */
    private static final int GRID_POINTS = 512;

    /**
     * The data, the bandwidth and the kernel of a smooth kernel distribution. The density is held
     * on an even grid of {@link #GRID_POINTS} points from <code>min - 5*bw</code> to
     * <code>max + 5*bw</code>: the data are linearly binned onto the grid, the bins are convolved
     * with the kernel (cut off beyond <code>5*bw</code>) and the result is scaled so that the
     * trapezoidal rule integrates to <code>1</code>. Between the grid points the density is
     * linear and outside the grid it is <code>0</code>.
     */
    private static final class Estimate {
      final double[] data;
      final double bandwidth;
      final Kernel kernel;
      /** the first grid point */
      final double low;
      /** the distance of the grid points */
      final double delta;
      /** the density at the grid points */
      final double[] grid;

      Estimate(double[] data, double bandwidth, Kernel kernel) {
        this.data = data;
        this.bandwidth = bandwidth;
        this.kernel = kernel;
        final int m = GRID_POINTS;
        this.low = data[0] - 5.0 * bandwidth;
        double high = data[data.length - 1] + 5.0 * bandwidth;
        this.delta = (high - low) / (m - 1);
        // linear binning: each data point splits its weight between the two grid points around it
        double[] weights = new double[m];
        for (double v : data) {
          double position = (v - low) / delta;
          int j = Math.min((int) Math.floor(position), m - 1);
          double fraction = position - j;
          weights[j] += 1.0 - fraction;
          if (j + 1 < m) {
            weights[j + 1] += fraction;
          }
        }
        int reach = (int) Math.floor(5.0 * bandwidth / delta);
        this.grid = new double[m];
        for (int j = 0; j < m; j++) {
          if (weights[j] != 0.0) {
            for (int i = Math.max(0, j - reach); i <= Math.min(m - 1, j + reach); i++) {
              grid[i] += weights[j] * kernel.pdf((i - j) * delta / bandwidth);
            }
          }
        }
        double total = 0.0;
        for (double v : grid) {
          total += v;
        }
        total = (total - 0.5 * (grid[0] + grid[m - 1])) * delta;
        for (int i = 0; i < m; i++) {
          grid[i] /= total;
        }
      }

      double high() {
        return low + (grid.length - 1) * delta;
      }

      /** The index of the grid cell that holds <code>x</code>. */
      int cell(double x) {
        int i = (int) Math.floor((x - low) / delta);
        return Math.min(Math.max(i, 0), grid.length - 2);
      }

      double pdf(double x) {
        if (!(x >= low && x <= high())) {
          return 0.0;
        }
        int i = cell(x);
        double t = (x - low) / delta - i;
        return grid[i] + t * (grid[i + 1] - grid[i]);
      }

      double cdf(double x) {
        if (x <= low) {
          return 0.0;
        }
        if (x >= high()) {
          return 1.0;
        }
        int i = cell(x);
        double t = (x - low) / delta - i;
        double sum = 0.0;
        for (int k = 0; k < i; k++) {
          sum += 0.5 * (grid[k] + grid[k + 1]) * delta;
        }
        double atX = grid[i] + t * (grid[i + 1] - grid[i]);
        return sum + 0.5 * (grid[i] + atX) * t * delta;
      }

      /** The trapezoidal weight of the grid point <code>i</code>. */
      private double weight(int i) {
        return i == 0 || i == grid.length - 1 ? 0.5 * delta : delta;
      }

      double mean() {
        double sum = 0.0;
        for (int i = 0; i < grid.length; i++) {
          sum += weight(i) * (low + i * delta) * grid[i];
        }
        return sum;
      }

      /** The central moment of the data points of the given order. */
      double dataMoment(int order) {
        double mean = 0.0;
        for (double v : data) {
          mean += v;
        }
        mean /= data.length;
        double sum = 0.0;
        for (double v : data) {
          sum += Math.pow(v - mean, order);
        }
        return sum / data.length;
      }

      /** The variance of the grid density, with <code>delta^2/3</code> for the linear pieces. */
      double variance() {
        double mean = mean();
        double sum = 0.0;
        for (int i = 0; i < grid.length; i++) {
          double d = low + i * delta - mean;
          sum += weight(i) * d * d * grid[i];
        }
        return sum + delta * delta / 3.0;
      }

      /** The inverse of the distribution function, by bisection. */
      double quantile(double q) {
        double low = this.low;
        double high = high();
        for (int i = 0; i < 200; i++) {
          double middle = 0.5 * (low + high);
          if (middle <= low || middle >= high) {
            break;
          }
          if (cdf(middle) < q) {
            low = middle;
          } else {
            high = middle;
          }
        }
        return 0.5 * (low + high);
      }
    }

    /**
     * The estimate of a distribution <code>SmoothKernelDistribution(data, bw, kernel)</code>.
     *
     * @return <code>null</code> if the arguments are not supported
     */
    private static Estimate estimate(IAST dist) {
      if (dist.argSize() < 1 || dist.argSize() > 3 || !dist.arg1().isList()
          || dist.arg1().argSize() < 1) {
        return null;
      }
      IAST list = (IAST) dist.arg1();
      double[] data = new double[list.argSize()];
      for (int i = 1; i < list.size(); i++) {
        if (!list.get(i).isReal()) {
          return null;
        }
        data[i - 1] = list.get(i).evalf();
        if (!Double.isFinite(data[i - 1])) {
          return null;
        }
      }
      Arrays.sort(data);
      Kernel kernel = Kernel.GAUSSIAN;
      if (dist.argSize() == 3) {
        kernel = Kernel.of(dist.arg3());
        if (kernel == null) {
          return null;
        }
      }
      double bandwidth;
      IExpr bw = dist.argSize() >= 2 ? dist.arg2() : S.Automatic;
      if (bw == S.Automatic || bw.isString("Silverman")) {
        bandwidth = silverman(data);
      } else if (bw.isReal()) {
        bandwidth = bw.evalf();
      } else {
        return null;
      }
      if (!(bandwidth > 0.0) || !Double.isFinite(bandwidth)) {
        return null;
      }
      return new Estimate(data, bandwidth, kernel);
    }

    /**
     * Silverman's rule <code>0.9*Min(sigma, IQR/1.34)*n^(-1/5)</code> for the sorted
     * <code>data</code>; a vanishing interquartile range falls back to <code>sigma</code>.
     */
    private static double silverman(double[] data) {
      int n = data.length;
      if (n < 2) {
        return Double.NaN;
      }
      double mean = 0.0;
      for (double v : data) {
        mean += v;
      }
      mean /= n;
      double squares = 0.0;
      for (double v : data) {
        squares += (v - mean) * (v - mean);
      }
      double sigma = Math.sqrt(squares / (n - 1));
      double iqr = (quartile(data, 0.75) - quartile(data, 0.25)) / 1.34;
      double spread = iqr > 0.0 ? Math.min(sigma, iqr) : sigma;
      return 0.9 * spread * Math.pow(n, -0.2);
    }

    /** The quantile with linear interpolation between the order statistics of sorted data. */
    private static double quartile(double[] data, double p) {
      double position = p * (data.length - 1);
      int below = (int) Math.floor(position);
      int above = Math.min(below + 1, data.length - 1);
      return data[below] + (position - below) * (data[above] - data[below]);
    }

    /** Apply <code>function</code> to a real number <code>x</code> or to the elements of a list. */
    private static @AllowNIL IExpr map(IExpr x, java.util.function.DoubleUnaryOperator function) {
      if (x.isList()) {
        IAST list = (IAST) x;
        IASTAppendable result = F.ListAlloc(list.argSize());
        for (int i = 1; i < list.size(); i++) {
          IExpr value = map(list.get(i), function);
          if (value.isNIL()) {
            return F.NIL;
          }
          result.append(value);
        }
        return result;
      }
      if (x.isReal()) {
        return F.num(function.applyAsDouble(x.evalf()));
      }
      if (x.isInfinity()) {
        return F.num(function.applyAsDouble(Double.POSITIVE_INFINITY));
      }
      if (x.isNegativeInfinity()) {
        return F.num(function.applyAsDouble(Double.NEGATIVE_INFINITY));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
      Estimate estimate = estimate(dist);
      if (estimate == null || x.isNIL()) {
        return F.NIL;
      }
      return map(x, estimate::cdf);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr q, EvalEngine engine) {
      Estimate estimate = estimate(dist);
      if (estimate == null || !q.isReal()) {
        return F.NIL;
      }
      double p = q.evalf();
      if (p < 0.0 || p > 1.0) {
        return F.NIL;
      }
      if (p == 0.0) {
        return estimate.kernel == Kernel.GAUSSIAN ? F.CNInfinity
            : F.num(estimate.data[0] - estimate.kernel.radius * estimate.bandwidth);
      }
      if (p == 1.0) {
        return estimate.kernel == Kernel.GAUSSIAN ? F.CInfinity
            : F.num(estimate.data[estimate.data.length - 1]
                + estimate.kernel.radius * estimate.bandwidth);
      }
      return F.num(estimate.quantile(p));
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      Estimate estimate = estimate(dist);
      return estimate == null ? F.NIL : F.num(estimate.mean());
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      Estimate estimate = estimate(dist);
      return estimate == null ? F.NIL : F.num(estimate.quantile(0.5));
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr x, EvalEngine engine) {
      Estimate estimate = estimate(dist);
      if (estimate == null || x.isNIL()) {
        return F.NIL;
      }
      return map(x, estimate::pdf);
    }

    @Override
    public @AllowNIL IExpr randomVariate(java.util.Random random, IAST dist, int size) {
      Estimate estimate = estimate(dist);
      if (estimate == null) {
        return F.NIL;
      }
      IASTAppendable result = F.ListAlloc(size);
      for (int i = 0; i < size; i++) {
        double center = estimate.data[random.nextInt(estimate.data.length)];
        result.append(F.num(center + estimate.bandwidth * estimate.kernel.sample(random)));
      }
      return result;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      Estimate estimate = estimate(dist);
      if (estimate == null) {
        return F.NIL;
      }
      // a symmetric kernel adds nothing to the third central moment of the data points
      return F.num(estimate.dataMoment(3) / Math.pow(estimate.variance(), 1.5));
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      Estimate estimate = estimate(dist);
      return estimate == null ? F.NIL : F.num(estimate.variance());
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  /**
   * <code>MatrixPropertyDistribution(expr, x \[Distributed] mdist)</code> - the distribution of
   * the property <code>expr</code> of a random matrix <code>x</code> drawn from
   * <code>mdist</code>, e.g. of <code>Eigenvalues(x)</code>.
   *
   * <p>
   * Several random variables are given as a list of <code>Distributed(x, dist)</code>
   * specifications. The property is held and evaluated for each sample only, after the random
   * variables have been replaced by their sampled values.
   */
  public static final class MatrixPropertyDistribution extends AbstractEvaluator
      implements IDistribution, IRandomVariate {

    /**
     * The <code>Distributed(x, dist)</code> specifications of the distribution, or
     * <code>null</code> if the second argument isn't one or a list of them with symbols as
     * random variables.
     */
    private static IAST specifications(IAST dist) {
      if (!dist.isAST2()) {
        return null;
      }
      IExpr arg2 = dist.arg2();
      IAST specs;
      if (arg2.isAST(S.Distributed, 3)) {
        specs = F.list(arg2);
      } else if (arg2.isList() && arg2.argSize() > 0) {
        specs = (IAST) arg2;
      } else {
        return null;
      }
      if (!specs.forAll(spec -> spec.isAST(S.Distributed, 3) && spec.first().isSymbol()
          && spec.second().isAST())) {
        return null;
      }
      return specs;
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
    public @AllowNIL IExpr mean(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      IAST specs = specifications(dist);
      if (specs == null) {
        return F.NIL;
      }
      EvalEngine engine = EvalEngine.get();
      // draw all samples of each random variable at once
      IAST[] samples = new IAST[specs.size()];
      for (int i = 1; i < specs.size(); i++) {
        IExpr sample = engine.evaluate(F.RandomVariate(specs.get(i).second(), F.ZZ(size)));
        if (!sample.isList() || sample.argSize() != size) {
          return F.NIL;
        }
        samples[i] = (IAST) sample;
      }
      IExpr property = dist.arg1();
      IASTAppendable result = F.ListAlloc(size);
      Map<IExpr, IExpr> values = new HashMap<IExpr, IExpr>();
      for (int k = 1; k <= size; k++) {
        for (int i = 1; i < specs.size(); i++) {
          values.put(specs.get(i).first(), samples[i].get(k));
        }
        result.append(engine.evaluate(F.subst(property, values)));
      }
      return result;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // the property is evaluated for the sampled values only, and the random variables stay
      // symbols even if they have a value
      newSymbol.setAttributes(ISymbol.HOLDALL);
    }
  }

  private StatisticsDerivedDistributions() {}

}
