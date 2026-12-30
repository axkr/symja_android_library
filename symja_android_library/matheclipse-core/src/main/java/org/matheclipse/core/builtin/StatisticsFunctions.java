package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import jakarta.annotation.Nullable;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Random;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Function;
import java.util.function.LongPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.hipparchus.distribution.IntegerDistribution;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.FieldMatrix;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.stat.StatUtils;
import org.hipparchus.stat.correlation.PearsonsCorrelation;
import org.hipparchus.stat.descriptive.DescriptiveStatistics;
import org.hipparchus.stat.projection.PCA;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.Convert;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractMatrix1Expr;
import org.matheclipse.core.eval.interfaces.AbstractTrigArg1;
import org.matheclipse.core.eval.util.DistributionRegion;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.ASTRealMatrix;
import org.matheclipse.core.expression.ASTRealVector;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.DateObjectExpr;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTDataset;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IEvaluator;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInexactNumber;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.statistics.ICDF;
import org.matheclipse.core.interfaces.statistics.ICentralMoment;
import org.matheclipse.core.interfaces.statistics.ICovariance;
import org.matheclipse.core.interfaces.statistics.IDiscreteDistribution;
import org.matheclipse.core.interfaces.statistics.IDistribution;
import org.matheclipse.core.interfaces.statistics.IIntegerDistribution;
import org.matheclipse.core.interfaces.statistics.IPDF;
import org.matheclipse.core.interfaces.statistics.IRandomVariate;
import org.matheclipse.core.interfaces.statistics.IStatistics;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.reflection.system.BinLists;
import org.matheclipse.core.reflection.system.LearnedDistribution;
import org.matheclipse.core.reflection.system.NSum;
import org.matheclipse.core.reflection.system.TemporalData;
import org.matheclipse.external.fastutil.ints.IntArrayList;
import org.matheclipse.external.fastutil.ints.IntList;

public class StatisticsFunctions {

  /**
   * The fraction <code>Sum(Boole(test(e)), {e, data}) / Length(data)</code> of the
   * <code>data</code> elements which satisfy <code>test</code>.
   */
  private static IExpr dataProbability(IAST data, Predicate<IExpr> test) {
    int sum = 0;
    for (int i = 1; i < data.size(); i++) {
      if (test.test(data.get(i))) {
        sum++;
      }
    }
    return F.QQ(sum, data.argSize());
  }

  // avoid result -Infinity when reference is close to 1.0
  static final double NEXTDOWNONE = Math.nextDown(1.0);

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.AbsoluteCorrelation.setEvaluator(new AbsoluteCorrelation());
      S.ArithmeticGeometricMean.setEvaluator(new ArithmeticGeometricMean());
      S.CDF.setEvaluator(new CDF());
      S.PDF.setEvaluator(new PDF());
      S.BernoulliProcess.setEvaluator(new BernoulliProcess());
      S.BinCounts.setEvaluator(new BinCounts());
      S.HistogramList.setEvaluator(new HistogramList());
      S.BinomialProcess.setEvaluator(new BinomialProcess());
      S.BrownianBridgeProcess.setEvaluator(new BrownianBridgeProcess());
      S.Correlation.setEvaluator(new Correlation());
      S.Covariance.setEvaluator(new Covariance());
      S.DistributionParameterAssumptions.setEvaluator(new DistributionParameterAssumptions());
      S.DistributionParameterQ.setEvaluator(new DistributionParameterQ());
      S.DistributionDomain
          .setEvaluator(new org.matheclipse.core.reflection.system.DistributionDomain());
      S.EstimatedDistribution.setEvaluator(new EstimatedDistribution());
      S.FindDistributionParameters.setEvaluator(new FindDistributionParameters());
      S.DistributionFitTest
          .setEvaluator(new org.matheclipse.core.reflection.system.DistributionFitTest());
      S.AndersonDarlingTest.setEvaluator(
          new org.matheclipse.core.reflection.system.GoodnessOfFitTest("AndersonDarling"));
      S.CramerVonMisesTest.setEvaluator(
          new org.matheclipse.core.reflection.system.GoodnessOfFitTest("CramerVonMises"));
      S.KuiperTest
          .setEvaluator(new org.matheclipse.core.reflection.system.GoodnessOfFitTest("Kuiper"));
      S.PearsonChiSquareTest.setEvaluator(
          new org.matheclipse.core.reflection.system.GoodnessOfFitTest("PearsonChiSquare"));
      S.WatsonUSquareTest.setEvaluator(
          new org.matheclipse.core.reflection.system.GoodnessOfFitTest("WatsonUSquare"));
      S.HypothesisTestData
          .setEvaluator(new org.matheclipse.core.reflection.system.HypothesisTestData());
      S.Likelihood.setEvaluator(new org.matheclipse.core.reflection.system.Likelihood(false));
      S.LogLikelihood.setEvaluator(new org.matheclipse.core.reflection.system.Likelihood(true));
      S.RandomFunction
          .setEvaluator(new org.matheclipse.core.reflection.system.RandomFunction());
      S.TemporalData.setEvaluator(new org.matheclipse.core.reflection.system.TemporalData());
      S.TimeSeries.setEvaluator(new org.matheclipse.core.reflection.system.TimeSeries());
      S.EventSeries.setEvaluator(new org.matheclipse.core.reflection.system.EventSeries());
      org.matheclipse.core.reflection.system.TemporalOperations.initialize();
      S.WienerProcess.setEvaluator(
          new org.matheclipse.core.builtin.StochasticProcesses.WienerProcess());
      S.OrnsteinUhlenbeckProcess.setEvaluator(
          new org.matheclipse.core.builtin.StochasticProcesses.OrnsteinUhlenbeckProcess());
      S.ARMAProcess.setEvaluator(
          new org.matheclipse.core.builtin.StochasticProcesses.ARMAProcess());
      S.ARProcess.setEvaluator(
          new org.matheclipse.core.builtin.StochasticProcesses.ARMAProcess());
      S.MAProcess.setEvaluator(
          new org.matheclipse.core.builtin.StochasticProcesses.ARMAProcess());
      S.WeakStationarity.setEvaluator(
          new org.matheclipse.core.builtin.StochasticProcesses.WeakStationarity());
      S.CovarianceFunction
          .setEvaluator(new org.matheclipse.core.builtin.StochasticProcesses.CovarianceFunction());
      S.CorrelationFunction
          .setEvaluator(new org.matheclipse.core.builtin.StochasticProcesses.CorrelationFunction());
      S.AbsoluteCorrelationFunction.setEvaluator(
          new org.matheclipse.core.builtin.StochasticProcesses.AbsoluteCorrelationFunction());
      S.PartialCorrelationFunction.setEvaluator(
          new org.matheclipse.core.builtin.StochasticProcesses.PartialCorrelationFunction());
      S.LocationTest.setEvaluator(new org.matheclipse.core.reflection.system.LocationTest());
      S.MannWhitneyTest
          .setEvaluator(new org.matheclipse.core.reflection.system.MannWhitneyTest());
      S.Expectation.setEvaluator(new Expectation());
      S.HazardFunction.setEvaluator(new HazardFunction());
      S.InverseSurvivalFunction.setEvaluator(new InverseSurvivalFunction());
      S.MedianDeviation.setEvaluator(new MedianDeviation());
      S.FiveNum.setEvaluator(new FiveNum());
      S.GeometricMean.setEvaluator(new GeometricMean());
      S.HarmonicMean.setEvaluator(new HarmonicMean());
      S.InterquartileRange.setEvaluator(new InterquartileRange());
      S.InverseCDF.setEvaluator(new InverseCDF());
      S.KendallTau.setEvaluator(new KendallTau());
      S.KendallTauTest.setEvaluator(new KendallTauTest());
      S.KolmogorovSmirnovTest.setEvaluator(new KolmogorovSmirnovTest());
      S.Kurtosis.setEvaluator(new Kurtosis());
      S.Mean.setEvaluator(new Mean());
      S.MeanDeviation.setEvaluator(new MeanDeviation());
      S.Median.setEvaluator(new Median());
      S.NExpectation.setEvaluator(new NExpectation());
      S.NProbability.setEvaluator(new NProbability());
      S.PearsonCorrelationTest.setEvaluator(new PearsonCorrelationTest());
      S.PoissonProcess.setEvaluator(new PoissonProcess());
      S.PrincipalComponents.setEvaluator(new PrincipalComponents());
      S.Probability.setEvaluator(new Probability());
      S.Quantile.setEvaluator(new Quantile());
      S.QuartileDeviation.setEvaluator(new QuartileDeviation());
      S.Quartiles.setEvaluator(new Quartiles());
      S.QuartileSkewness.setEvaluator(new QuartileSkewness());
      S.RandomVariate.setEvaluator(new RandomVariate());
      S.Rescale.setEvaluator(new Rescale());
      S.RootMeanSquare.setEvaluator(new RootMeanSquare());
      S.Skewness.setEvaluator(new Skewness());
      S.StandardDeviation.setEvaluator(new StandardDeviation());
      S.Standardize.setEvaluator(new Standardize());
      S.SurvivalFunction.setEvaluator(new SurvivalFunction());
      S.TTest.setEvaluator(new TTest());
      S.Variance.setEvaluator(new Variance());
    }
  }

  public static IDistribution getDistribution(final IExpr arg1) {
    return (IDistribution) ((IBuiltInSymbol) arg1.head()).getEvaluator();
  }

  public static IDiscreteDistribution getDiscreteDistribution(final IExpr arg1) {
    return (IDiscreteDistribution) ((IBuiltInSymbol) arg1.head()).getEvaluator();
  }

  /** Test for a non-empty list whose elements are all <code>Distributed(x, dist)</code>. */
  private static boolean isDistributedList(IExpr expr) {
    if (expr.isList() && expr.argSize() > 0) {
      return ((IAST) expr).forAll(e -> e.isAST(S.Distributed, 3));
    }
    return false;
  }

  /**
   * Conditional expectation <code>E(expr | pred) == E(expr * Boole(pred)) / P(pred)</code>,
   * computed with the given expectation and probability heads (symbolic or numeric variants).
   */
  private static @AllowNIL IExpr conditionedExpectation(IBuiltInSymbol expectationHead,
      IBuiltInSymbol probabilityHead, IAST conditioned, IExpr distributed, EvalEngine engine) {
    IExpr expr = conditioned.arg1();
    IExpr predicate = conditioned.arg2();
    IExpr numerator = engine
        .evaluate(F.binaryAST2(expectationHead, F.Times(expr, F.Boole(predicate)), distributed));
    if (!numerator.isFree(expectationHead, true) || !numerator.isFree(S.Integrate, true)
        || !numerator.isFree(S.NIntegrate, true)) {
      return F.NIL;
    }
    IExpr denominator = engine.evaluate(F.binaryAST2(probabilityHead, predicate, distributed));
    if (!denominator.isFree(probabilityHead, true) || denominator.isZero()) {
      return F.NIL;
    }
    return F.Divide(numerator, denominator);
  }

  /**
   * If <code>expr</code> is a <code>Boole(pred)</code> factor (or contains one as a
   * <code>Times</code> factor) whose predicate converts into an interval region of <code>x</code>,
   * return <code>{remainingFactor, region}</code>, otherwise <code>{expr, F.NIL}</code>.
   */
  private static IExpr[] extractBooleFactor(IExpr expr, IExpr x) {
    if (expr.isAST(S.Boole, 2)) {
      IAST region = DistributionRegion.regionFromPredicate(expr.first(), x);
      if (region.isPresent()) {
        return new IExpr[] {F.C1, region};
      }
    } else if (expr.isTimes()) {
      IAST times = (IAST) expr;
      for (int i = 1; i < times.size(); i++) {
        IExpr factor = times.get(i);
        if (factor.isAST(S.Boole, 2)) {
          IAST region = DistributionRegion.regionFromPredicate(factor.first(), x);
          if (region.isPresent()) {
            IASTAppendable rest = F.TimesAlloc(times.argSize());
            for (int j = 1; j < times.size(); j++) {
              if (j != i) {
                rest.append(times.get(j));
              }
            }
            return new IExpr[] {rest.oneIdentity1(), region};
          }
        }
      }
    }
    return new IExpr[] {expr, F.NIL};
  }

  /**
   * <code>Integrate(integrand, {x, min_i, max_i})</code> summed over all pieces of the region.
   *
   * @param integrateHead {@link S#Integrate} or {@link S#NIntegrate}
   * @return {@link F#NIL} if an integral does not evaluate
   */
  private static @AllowNIL IExpr integrateOverRegion(IExpr integrand, IExpr x, IAST region,
      IBuiltInSymbol integrateHead, EvalEngine engine) {
    IASTAppendable sum = F.PlusAlloc(region.argSize() + 1);
    for (int i = 1; i < region.size(); i++) {
      IAST piece = (IAST) region.get(i);
      if (piece.arg1().equals(piece.arg4())) {
        // a point has measure zero
        continue;
      }
      sum.append(F.binaryAST2(integrateHead, integrand, F.list(x, piece.arg1(), piece.arg4())));
    }
    IExpr result = engine.evaluate(sum);
    return result.isFree(integrateHead, true) ? result : F.NIL;
  }

  /**
   * The branch list <code>{{value1, cond1}, {value2, cond2}, ...}</code> of a piecewise function
   * whose default value is <code>0</code>.
   *
   * @return <code>null</code> if <code>piecewise</code> has another structure
   */
  private static IAST piecewiseZeroDefaultBranches(IExpr piecewise) {
    if (!piecewise.isAST(S.Piecewise) || piecewise.size() < 2
        || !((IAST) piecewise).arg1().isListOfLists()) {
      return null;
    }
    IAST piecewiseAST = (IAST) piecewise;
    if (piecewiseAST.argSize() >= 2 && !piecewiseAST.arg2().isZero()) {
      return null;
    }
    return (IAST) piecewiseAST.arg1();
  }

  /**
   * <code>Sum(factor*branchValue, {x, lo, hi})</code> over the integer windows on which the
   * branches of a piecewise density are valid, intersected with <code>windows</code>. Unwrapping
   * the {@link S#Piecewise} enables closed form summation of exponential generating series like
   * <code>Expectation(E^(2*x), x \[Distributed] PoissonDistribution(l))</code>, which {@link S#Sum}
   * cannot see through the piecewise.
   *
   * @param windows the summation windows (usually the distribution support, possibly restricted by
   *        a <code>Boole</code> factor)
   * @return {@link F#NIL} if the piecewise cannot be decomposed or the sum does not evaluate to a
   *         closed form
   */
  private static @AllowNIL IExpr sumProductOverPiecewise(IExpr factor, IExpr piecewisePdf, IExpr x,
      long[] windows, EvalEngine engine) {
    // CPD-OFF piecewise sum and integral share only the branch walk
    IAST branches = piecewiseZeroDefaultBranches(piecewisePdf);
    if (branches == null) {
      return F.NIL;
    }
    IASTAppendable sum = F.PlusAlloc(branches.argSize() + 1);
    for (int i = 1; i < branches.size(); i++) {
      IAST branch = (IAST) branches.get(i);
      if (branch.size() != 3) {
        return F.NIL;
      }
      IAST region = DistributionRegion.regionFromPredicate(branch.arg2(), x);
      if (region.isNIL()) {
        return F.NIL;
      }
      // CPD-ON
      long[] branchWindows = DistributionRegion.integerWindows(region, engine);
      if (branchWindows == null) {
        return F.NIL;
      }
      branchWindows = DistributionRegion.intersectWindows(branchWindows, windows);
      // Sum does not thread over a Plus summand on an infinite range - expand and emit one
      // Sum per additive term
      IExpr expanded = engine.evaluate(F.Expand(F.Times(factor, branch.arg1())));
      IAST terms = expanded.isPlus() ? (IAST) expanded : F.List(expanded);
      for (int w = 0; w < branchWindows.length; w += 2) {
        IExpr lower = branchWindows[w] == Long.MIN_VALUE ? F.CNInfinity : F.ZZ(branchWindows[w]);
        IExpr upper =
            branchWindows[w + 1] == Long.MAX_VALUE ? F.CInfinity : F.ZZ(branchWindows[w + 1]);
        for (int t = 1; t < terms.size(); t++) {
          sum.append(F.Sum(terms.get(t), F.List(x, lower, upper)));
        }
      }
    }
    IExpr result = engine.evaluate(sum);
    if (result.isFree(S.Sum, true) && result.isFree(S.Boole, true)) {
      return result;
    }
    return F.NIL;
  }

  /** Evaluate <code>expr</code> with the numeric mode switched off. */
  private static IExpr evaluateNonNumeric(IExpr expr, EvalEngine engine) {
    boolean numericMode = engine.isNumericMode();
    try {
      engine.setNumericMode(false);
      return engine.evaluate(expr);
    } finally {
      engine.setNumericMode(numericMode);
    }
  }

  /**
   * The number of samples for <code>Method -&gt; "MonteCarlo"</code> or
   * <code>Method -&gt; {"MonteCarlo", n}</code>.
   *
   * @param options the options determined by the evaluator; <code>options[0]</code> is the
   *        <code>Method</code> value
   * @return <code>-1</code> if the monte carlo method was not requested
   */
  private static int monteCarloSamples(IExpr[] options) {
    if (options != null && options.length > 0 && options[0] != null && options[0].isPresent()) {
      IExpr method = options[0];
      if (method.isString() && method.toString().equals("MonteCarlo")) {
        return 10000;
      }
      if (method.isList() && method.argSize() >= 1 && method.first().isString()
          && method.first().toString().equals("MonteCarlo")) {
        if (method.argSize() >= 2) {
          int n = method.second().toIntDefault();
          if (n > 0) {
            return Math.min(n, 10_000_000);
          }
        }
        return 10000;
      }
    }
    return -1;
  }

  /** Monte carlo estimate of <code>E[function(x)]</code> based on {@link S#RandomVariate}. */
  private static @AllowNIL IExpr monteCarloExpectation(IExpr function, IExpr x, IExpr distribution,
      int samples, EvalEngine engine) {
    IExpr list = engine.evaluate(F.RandomVariate(distribution, F.ZZ(samples)));
    if (list.isList() && list.argSize() == samples) {
      DoubleUnaryOperator compiled = DistributionRegion.compile(function, x, engine);
      if (compiled == null) {
        return F.NIL;
      }
      IAST values = (IAST) list;
      double sum = 0.0;
      double compensation = 0.0;
      for (int i = 1; i < values.size(); i++) {
        double sample = values.get(i).evalfNaN();
        double term = compiled.applyAsDouble(sample);
        if (!Double.isFinite(term)) {
          return F.NIL;
        }
        double y = term - compensation;
        double t = sum + y;
        compensation = (t - sum) - y;
        sum = t;
      }
      return F.num(sum / samples);
    }
    return F.NIL;
  }

  /** Monte carlo estimate of <code>P(predicate)</code> based on {@link S#RandomVariate}. */
  private static @AllowNIL IExpr monteCarloProbability(IExpr predicate, IExpr x, IExpr distribution,
      int samples, EvalEngine engine) {
    IExpr list = engine.evaluate(F.RandomVariate(distribution, F.ZZ(samples)));
    if (list.isList() && list.argSize() == samples) {
      IAST values = (IAST) list;
      int trueCounter = 0;
      for (int i = 1; i < values.size(); i++) {
        if (engine.evalTrue(F.subst(predicate, x, values.get(i)))) {
          trueCounter++;
        }
      }
      return F.num(((double) trueCounter) / samples);
    }
    return F.NIL;
  }

  /**
   * Integrate <code>factor * piecewise</code> over the validity regions of the piecewise branches
   * (optionally intersected with an additional region from a <code>Boole</code> factor). The
   * default value of the piecewise function must be <code>0</code>.
   *
   * @param integrateHead {@link S#Integrate} or {@link S#NIntegrate}
   * @return {@link F#NIL} if the piecewise cannot be decomposed or an integral does not evaluate
   */
  private static @AllowNIL IExpr integrateProductOverPiecewise(IExpr factor, IExpr piecewise, IExpr x,
      IAST booleRegion, IBuiltInSymbol integrateHead, EvalEngine engine) {
    // CPD-OFF piecewise sum and integral share only the branch walk
    IAST branches = piecewiseZeroDefaultBranches(piecewise);
    if (branches == null) {
      return F.NIL;
    }
    IASTAppendable sum = F.PlusAlloc(branches.argSize() + 1);
    for (int i = 1; i < branches.size(); i++) {
      IAST branch = (IAST) branches.get(i);
      if (branch.size() != 3) {
        return F.NIL;
      }
      IAST region = DistributionRegion.regionFromPredicate(branch.arg2(), x);
      if (region.isNIL()) {
        return F.NIL;
      }
      // CPD-ON
      if (booleRegion != null && booleRegion.isPresent()) {
        region = IntervalDataSym.intersection(region, booleRegion);
        if (!region.isIntervalData()) {
          return F.NIL;
        }
      }
      for (int p = 1; p < region.size(); p++) {
        IAST piece = (IAST) region.get(p);
        if (piece.arg1().equals(piece.arg4())) {
          continue;
        }
        sum.append(F.binaryAST2(integrateHead, F.Times(factor, branch.arg1()),
            F.list(x, piece.arg1(), piece.arg4())));
      }
    }
    IExpr result = engine.evaluate(sum);
    return result.isFree(integrateHead, true) ? result : F.NIL;
  }

  /**
   * The covariance matrix of a distribution.
   *
   * @return {@link F#NIL} if <code>dist</code> is no distribution with a covariance matrix
   */
  private static @AllowNIL IExpr distributionCovariance(IExpr dist, EvalEngine engine) {
    if (dist.isAST() && dist.head() instanceof IBuiltInSymbol) {
      IEvaluator evaluator = ((IBuiltInSymbol) dist.head()).getEvaluator();
      if (evaluator instanceof ICovariance) {
        return ((ICovariance) evaluator).covariance((IAST) dist, engine);
      }
      if (dist.head() == S.UniformDistribution) {
        // the coordinates of a point of a box are independent
        final IExpr variance = engine.evaluate(F.Variance(dist));
        return variance.isList() ? F.DiagonalMatrix(variance) : F.NIL;
      }
    }
    return F.NIL;
  }

  /**
   * The moments of a pair of marginals of a distribution: the whole matrix for
   * <code>f(dist)</code>, the entry <code>{i,j}</code> for <code>f(dist,i,j)</code>.
   *
   * @return {@link F#NIL} if the matrix is unknown or an index is out of range
   */
  private static @AllowNIL IExpr matrixOrEntry(IAST ast, IExpr matrix, EvalEngine engine) {
    IExpr evaluated = engine.evaluate(matrix);
    if (!evaluated.isList() || ast.isAST1()) {
      return evaluated.isList() ? evaluated : F.NIL;
    }
    int i = ast.arg2().toIntDefault();
    int j = ast.arg3().toIntDefault();
    int size = evaluated.argSize();
    if (i < 1 || j < 1 || i > size || j > size) {
      return F.NIL;
    }
    return evaluated.getAt(i).getAt(j);
  }

  private static final class AbsoluteCorrelation extends AbstractFunctionEvaluator {

    /** The matrix of the expectations of the products of two marginals. */
    private static @AllowNIL IExpr momentMatrix(IExpr dist, EvalEngine engine) {
      IExpr covariance = engine.evaluate(distributionCovariance(dist, engine));
      IExpr mean = engine.evaluate(F.Mean(dist));
      if (!covariance.isList() || !mean.isList() || mean.argSize() != covariance.argSize()) {
        return F.NIL;
      }
      return F.Plus(covariance, F.ternaryAST3(S.Outer, S.Times, mean, mean));
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr a = ast.arg1();
      if (a.isDistribution() && !ast.isAST2()) {
        return matrixOrEntry(ast, momentMatrix(a, engine), engine);
      }
      if (!ast.isAST2()) {
        return F.NIL;
      }
      IExpr b = ast.arg2();
      int dim1 = a.isVector();
      int dim2 = b.isVector();
      if (dim1 >= 0 && dim1 == dim2) {
        return F.Divide(F.Dot(a, F.Conjugate(b)), F.Length(a));
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }

  private static class InverseCDF extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // 1 or 2 arguments
      // CPD-OFF sibling distribution functions with their own dispatch
      if (ast.size() == 2 || ast.size() == 3) {
        try {
          if (ast.arg1().isAST()) {
            IAST dist = (IAST) ast.arg1();
            if (TransformedDistributionMoments.isTransformed(dist)) {
              return ast.isAST2()
                  ? TransformedDistributionMoments.inverseCDF(dist, ast.arg2(), engine)
                  : F.NIL;
            }
            ICDF evaluator = dist.headInstanceOf(ICDF.class);
            if (evaluator != null) {
              if (hasInvalidParameters(dist, engine)) {
                return F.NIL;
              }
              IExpr xArg = F.NIL;
              if (ast.isAST2()) {
                xArg = ast.arg2();
              }
              return evaluator.inverseCDF(dist, xArg, engine);
              // CPD-ON
            }
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(S.InverseCDF, rex, engine);
        }
      }

      return F.NIL;
    }
  }

  /**
   *
   *
   * <pre>
   * ArithmeticGeometricMean(a, b)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the arithmetic geometric mean of <code>a</code> and <code>b</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Arithmetic%E2%80%93geometric_mean">Wikipedia -
   * Arithmetic-geometric mean)</a>
   * </ul>
   */
  private static class ArithmeticGeometricMean extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr a = ast.arg1();
      IExpr b = ast.arg2();
      if (a.isZero() || a.equals(b)) {
        return a;
      }
      if (b.isZero()) {
        return b;
      }
      return F.NIL;
    }

    // @Override
    // public IExpr e2ApcomplexArg(final ApcomplexNum a, final ApcomplexNum b) {
    // return F.complexNum(ApcomplexMath.agm(a.apcomplexValue(), b.apcomplexValue()));
    // }
    //
    // @Override
    // public IExpr e2ApfloatArg(final ApfloatNum a, final ApfloatNum b) {
    // return F.num(ApfloatMath.agm(a.apfloatValue(), b.apfloatValue()));
    // }

    // @Override
    // public IExpr e2DblComArg(final IComplexNum a, final IComplexNum b) {
    // ApcomplexNum a1 = a.apcomplexNumValue();
    // ApcomplexNum b1 = b.apcomplexNumValue();
    // Apcomplex agm = ApcomplexMath.agm(a1.apcomplexValue(), b1.apcomplexValue());
    // return F.complex(agm.real().doubleValue(), agm.imag().doubleValue());
    // // IComplexNum a1 = a;
    // // IComplexNum b1 = b;
    // // while (a1.subtract(b1).abs().evalDouble() >= Config.DOUBLE_TOLERANCE) {
    // // IComplexNum arith = a1.add(b1).multiply(F.complexNum(1 / 2.0));
    // // IComplexNum geom = a1.multiply(b1).pow(F.complexNum(1 / 2.0));
    // // a1 = arith;
    // // b1 = geom;
    // // }
    // // return a1;
    // }

    // @Override
    // public IExpr e2DblArg(final INum a, final INum b) {
    // return F.num(ApfloatMath.agm(new Apfloat(a.doubleValue()), new Apfloat(b.doubleValue()))
    // .doubleValue());
    // // double a1 = a.doubleValue();
    // // double b1 = b.doubleValue();
    // // while (Math.abs(a1 - b1) >= Config.DOUBLE_TOLERANCE) {
    // // double arith = (a1 + b1) / 2.0;
    // // double geom = Math.sqrt(a1 * b1);
    // // a1 = arith;
    // // b1 = geom;
    // // }
    // // return F.num(a1);
    // }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 2) {
        IInexactNumber a = (IInexactNumber) ast.arg1();
        IInexactNumber b = (IInexactNumber) ast.arg2();
        return a.agm(b);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    /** {@inheritDoc} */
    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.ORDERLESS, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  /**
   *
   *
   * <pre>
   * CDF(distribution, value)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the cumulative distribution function of <code>value</code>.
   *
   * </blockquote>
   *
   * <pre>
   * PDF(distribution, {list} )
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the cumulative distribution function of the values of list.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Cumulative_distribution_function">Wikipedia -
   * cumulative distribution function</a>
   * </ul>
   *
   * <p>
   * <code>CDF</code> can be applied to the following distributions:
   *
   * <blockquote>
   *
   * <p>
   * <a href="BernoulliDistribution.md">BernoulliDistribution</a>,
   * <a href="BinomialDistribution.md">BinomialDistribution</a>,
   * <a href="DiscreteUniformDistribution.md">DiscreteUniformDistribution</a>,
   * <a href="ErlangDistribution.md">ErlangDistribution</a>,
   * <a href="ExponentialDistribution.md">ExponentialDistribution</a>,
   * <a href="FrechetDistribution.md">FrechetDistribution</a>,
   * <a href="GammaDistribution.md">GammaDistribution</a>,
   * <a href="GeometricDistribution.md">GeometricDistribution</a>,
   * <a href="GumbelDistribution.md">GumbelDistribution</a>,
   * <a href="HypergeometricDistribution.md">HypergeometricDistribution</a>,
   * <a href="LogNormalDistribution.md">LogNormalDistribution</a>,
   * <a href="NakagamiDistribution.md">NakagamiDistribution</a>,
   * <a href="NormalDistribution.md">NormalDistribution</a>,
   * <a href="PoissonDistribution.md">PoissonDistribution</a>,
   * <a href="StudentTDistribution.md">StudentTDistribution</a>,
   * <a href="WeibullDistribution.md">WeibullDistribution</a>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; CDF(NormalDistribution(),-0.41)
   * 0.3409
   *
   * &gt;&gt; Table(CDF(NormalDistribution(0, s), x), {s, {.75, 1, 2}}, {x, -6,6}) // N
   * {{0.0,0.0,0.0,0.00003,0.00383,0.09121,0.5,0.90879,0.99617,0.99997,1.0,1.0,1.0},{0.0,0.0,0.00003,0.00135,0.02275,0.15866,0.5,0.84134,0.97725,0.99865,0.99997,1.0,1.0},{0.00135,0.00621,0.02275,0.06681,0.15866,0.30854,0.5,0.69146,0.84134,0.93319,0.97725,0.99379,0.99865}}
   * </pre>
   */
  private static class CDF extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // CPD-OFF sibling distribution functions with their own dispatch
      if (ast.isAST1() || ast.isAST2()) {
        // check because of pure function form ?
        try {
          if (ast.arg1().isAST()) {
            IAST dist = (IAST) ast.arg1();
            if (dist.isAST(S.TransformedDistribution, 3)) {
              final IExpr cdf = RandomVariables.transformedCDF(dist,
                  ast.isAST2() ? ast.arg2() : F.NIL, engine);
              return cdf.isNIL() && ast.isAST2()
                  ? TransformedDistributionMoments.cdf(dist, ast.arg2(), engine)
                  : cdf;
            }
            ICDF evaluator = dist.headInstanceOf(ICDF.class);
            if (evaluator != null) {
              if (hasInvalidParameters(dist, engine)) {
                return F.NIL;
              }
              IExpr xArg = F.NIL;
              if (ast.isAST2()) {
                xArg = ast.arg2();
                if (xArg.isString()) {
                  return F.NIL;
                }
                if ((xArg.isInfinity() || xArg.isNegativeInfinity())
                    && isValidUnivariate(evaluator, dist, engine)) {
                  return xArg.isInfinity() ? F.C1 : F.C0;
                }
              }
              // CPD-ON
              return evaluator.cdf(dist, xArg, engine);
            }
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(S.CDF, rex, engine);
        }
      }

      return F.NIL;
    }

    /**
     * Whether <code>dist</code> is the distribution of a single variable whose parameters aren't
     * known to be invalid, so that its CDF has the limits 0 and 1.
     */
    private static boolean isValidUnivariate(ICDF evaluator, IAST dist, EvalEngine engine) {
      if (dist.exists(x -> x.isListOfLists())) {
        return false;
      }
      IExpr assumptions = evaluator.parameterAssumptions(dist);
      if (!assumptions.isPresent() || engine.evaluate(assumptions).isFalse()) {
        return false;
      }
      return !isMultivariate(dist);
    }

    /** Whether <code>expr</code> is or contains a distribution of several variables with a CDF. */
    static boolean isMultivariate(IExpr expr) {
      return expr.has(x -> x.isAST(S.MultinomialDistribution)
          || x.isAST(S.NegativeMultinomialDistribution) || x.isAST(S.MultivariatePoissonDistribution)
          || x.isAST(S.MultivariateHypergeometricDistribution) || x.isAST(S.DirichletDistribution)
          || x.isAST(S.BinormalDistribution) || x.isAST(S.MultinormalDistribution)
          || x.isAST(S.MultivariateTDistribution) || x.isAST(S.ProductDistribution)
          || x.isAST(S.WishartMatrixDistribution), true);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static final class BernoulliProcess extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head().isAST() && ast.isAST1()) {
        // operator form
        IAST headAST = (IAST) ast.head();
        if (headAST.isAST1()) {
          return F.BernoulliDistribution(headAST.arg1());
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

  }

  /**
   *
   *
   * <pre>
   * BinCounts(list, width - of - bin)
   * </pre>
   *
   * <p>
   * or
   *
   * <pre>
   * BinCounts(list, {min, max, width-of-bin} )
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * count the number of elements, if <code>list</code>, is divided into successive bins with width
   * <code>width-of-bin</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; BinCounts({1,2,3,4,5},5)
   * {4,1}
   *
   * &gt;&gt; BinCounts({1,2,3,4,5},10)
   * {5}
   * </pre>
   */
  /**
   * The bin edges <code>HistogramList</code> uses for <code>data</code>.
   *
   * @param data the real values
   * @param bspec a number of bins, <code>{dx}</code>, <code>{min, max, dx}</code> or
   *        <code>{{b1, b2, ...}}</code>
   * @return {@link F#NIL} if <code>bspec</code> is no such specification
   */
  public static @AllowNIL IAST histogramEdges(IAST data, IExpr bspec, EvalEngine engine) {
    return HistogramList.edges(data, data.argSize(), bspec, engine);
  }

  /**
   * <code>HistogramList(data, bspec, hspec)</code> - the bin edges and the heights of the
   * histogram of <code>data</code>. The bins are <code>Automatic</code>, <code>n</code> bins of a
   * round width, <code>{dx}</code>, <code>{min, max, dx}</code> or the edges
   * <code>{{b1, b2, ...}}</code>; a bin contains its lower edge but not its upper one. The heights
   * are <code>"Count"</code>, <code>"Probability"</code>, <code>"PDF"</code> or <code>"CDF"</code>
   * of the data which falls into the bins.
   */
  private static final class HistogramList extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isList()) {
        return F.NIL;
      }
      // exact real constants such as Sqrt(5) or Pi are counted by their values; entries which
      // aren't real numbers, such as symbols or strings, are left out
      IAST data = ((IAST) ast.arg1())
          .select(v -> v.isReal() || (v.isNumericFunction(false) && v.isRealResult()));
      if (data.argSize() == 0) {
        // entries without a real value give no bins; the empty list stays as it is
        return ast.arg1().argSize() == 0 ? F.NIL : F.list(F.CEmptyList, F.CEmptyList);
      }
      IExpr bspec = ast.argSize() >= 2 ? ast.arg2() : S.Automatic;
      int binKind = org.matheclipse.core.builtin.graphics.Histogram
          .checkBinSpecification(S.HistogramList, bspec, engine);
      if (binKind == org.matheclipse.core.builtin.graphics.Histogram.BINS_UNEVALUATED) {
        return F.NIL;
      }
      if (binKind == org.matheclipse.core.builtin.graphics.Histogram.BINS_AUTOMATIC) {
        bspec = S.Automatic;
      } else if (bspec.isString("Sturges")) {
        // the widest round width which gives Sturges' number of bins
        double[] values = data.toDoubleVector();
        if (values == null) {
          return F.NIL;
        }
        double min = Arrays.stream(values).min().getAsDouble();
        double max = Arrays.stream(values).max().getAsDouble();
        if (max > min && Double.isFinite(max - min)) {
          double width = org.matheclipse.core.builtin.graphics.Histogram.sturgesWidth(values,
              min, max, ast.arg1().argSize());
          bspec = F.list(width == Math.rint(width) ? F.ZZ((long) width) : F.num(width));
        } else {
          bspec = S.Automatic;
        }
      } else if (bspec.isString()) {
        // the other bin width rules choose the automatic bins
        bspec = S.Automatic;
      }
      String hspec = "Count";
      if (ast.argSize() >= 3) {
        if (!ast.arg3().isString()) {
          return F.NIL;
        }
        hspec = ast.arg3().toString();
      }
      // the entries which aren't numbers still count towards the number of bins
      IAST edges = edges(data, ast.arg1().argSize(), bspec, engine);
      if (edges.isNIL() || edges.argSize() < 2) {
        return F.NIL;
      }
      int bins = edges.argSize() - 1;
      int[] counts = new int[bins];
      int inside = 0;
      double[] edgeValues = new double[edges.argSize()];
      for (int i = 0; i < edgeValues.length; i++) {
        edgeValues[i] = edges.get(i + 1).evalfNaN();
      }
      for (IExpr value : data) {
        // the last edge which is not above the value, found by bisection
        double v = value.evalfNaN();
        if (Double.isNaN(v) || v < edgeValues[0] || v >= edgeValues[bins]) {
          continue;
        }
        int lo = 0;
        int hi = bins;
        while (hi - lo > 1) {
          int mid = (lo + hi) >>> 1;
          if (edgeValues[mid] <= v) {
            lo = mid;
          } else {
            hi = mid;
          }
        }
        counts[lo]++;
        inside++;
      }
      IASTAppendable heights = F.ListAlloc(bins);
      int cumulative = 0;
      for (int i = 0; i < bins; i++) {
        IExpr count = F.ZZ(counts[i]);
        cumulative += counts[i];
        IExpr height;
        switch (hspec) {
          case "Count":
            height = count;
            break;
          case "Probability":
            height = inside == 0 ? F.C0 : F.QQ(counts[i], inside);
            break;
          case "PDF":
            height = inside == 0 ? F.C0
                : F.Divide(F.QQ(counts[i], inside), F.Subtract(edges.get(i + 2), edges.get(i + 1)));
            break;
          case "CDF":
            height = inside == 0 ? F.C0 : F.QQ(cumulative, inside);
            break;
          default:
            return F.NIL;
        }
        heights.append(height);
      }
      IExpr result = engine.evaluate(F.list(edges, heights));
      // the cumulative shares are numeric, and so are the shares of numeric data and the shares
      // and densities of numeric bins; counts stay integers
      return hspec.equals("CDF")
          || (hspec.equals("Probability") && data.exists(IExpr::isInexactNumber))
          || (!hspec.equals("Count") && edges.exists(IExpr::isInexactNumber))
          ? F.list(edges, engine.evalN(((IAST) result).arg2()))
          : result;
    }

    /** The bin edges of a specification, or {@link F#NIL} if it isn't one. */
    private static @AllowNIL IAST edges(IAST data, int entries, IExpr bspec, EvalEngine engine) {
      if (bspec.isList1() && bspec.first().isList()) {
        // the edges themselves
        IAST list = (IAST) bspec.first();
        return list.forAll(IExpr::isReal) ? list : F.NIL;
      }
      if (bspec.isList3()) {
        IExpr steps = engine.evaluate(F.Range(bspec.first(), bspec.second(), bspec.getAt(3)));
        if (!steps.isList() || steps.argSize() == 0) {
          return F.NIL;
        }
        IAST edges = (IAST) steps;
        if (engine.evaluate(F.Less(edges.last(), bspec.second())).isTrue()) {
          // the last bin is a whole one, reaching beyond max
          edges = edges.appendClone(engine.evaluate(F.Plus(edges.last(), bspec.getAt(3))));
        }
        return edges;
      }
      double[] values = new double[data.argSize()];
      double min = Double.MAX_VALUE;
      double max = -Double.MAX_VALUE;
      for (int i = 0; i < values.length; i++) {
        values[i] = data.get(i + 1).evalf();
        min = Math.min(min, values[i]);
        max = Math.max(max, values[i]);
      }
      double width;
      if (bspec.isList1() && bspec.first().isReal()) {
        width = bspec.first().evalf();
      } else if (bspec.isInteger() && bspec.toIntDefault() > 0) {
        width = org.matheclipse.core.builtin.graphics.Histogram
            .roundNumberAbove(max > min ? (max - min) / bspec.toIntDefault() : 1.0);
      } else if (bspec == S.Automatic) {
        width = org.matheclipse.core.builtin.graphics.Histogram.binWidth(values, min, max, entries);
      } else {
        return F.NIL;
      }
      if (!(width > 0)) {
        return F.NIL;
      }
      boolean integerData = data.forAll(IExpr::isInteger);
      IExpr exactWidth = bspec.isList()
          ? (bspec.first().isRational() ? bspec.first() : F.NIL)
          : org.matheclipse.core.builtin.graphics.Histogram.exactWidth(width);
      double start = bspec == S.Automatic
          ? org.matheclipse.core.builtin.graphics.Histogram.automaticBinOrigin(values, min, max,
              width, entries, integerData)
          : org.matheclipse.core.builtin.graphics.Histogram.binOrigin(min, width, integerData);
      double steps = start / width;
      // edges which are multiples of an exact width are exact, edges between them numeric, and so
      // are the edges of integers in bins one wide
      boolean onMultiples = Math.abs(steps - Math.rint(steps)) < 1.0e-9 * (1.0 + Math.abs(steps));
      if (exactWidth.isPresent() && onMultiples && !(integerData && width == 1.0)
          && Math.max(Math.abs(min), Math.abs(max)) / width < 1.0e15) {
        return exactEdges((IRational) exactWidth, width, min, max);
      }
      double bins = Math.floor((max - start) / width) + 1.0;
      if (bins > Config.MAX_AST_SIZE || bins > 100_000) {
        return F.NIL;
      }
      double halfSteps = 2.0 * steps;
      if (exactWidth.isPresent() && Math.max(Math.abs(min), Math.abs(max)) / width < 1.0e15
          && Math.abs(halfSteps - Math.rint(halfSteps)) < 1.0e-9 * (1.0 + Math.abs(halfSteps))) {
        // edges halfway between multiples of an exact width: the machine numbers nearest to them,
        // 4.35 rather than 4.15 + 2 * 0.1
        final IRational half = ((IRational) exactWidth).multiply(F.C1D2);
        final long first = Math.round(halfSteps);
        return F.mapRange(0, (int) bins + 1,
            i -> F.num(half.multiply(F.ZZ(first + 2L * i)).evalf()));
      }
      return F.mapRange(0, (int) bins + 1, i -> F.num(start + i * width));
    }

    /**
     * The exact multiples of a round width which enclose <code>min</code> and <code>max</code>. The
     * quotients of the machine numbers are rounded, so that the edges they give are checked against
     * the data.
     */
    private static IAST exactEdges(IRational width, double approximateWidth, double min,
        double max) {
      long first = (long) Math.floor(min / approximateWidth);
      while (width.multiply(F.ZZ(first)).evalf() > min) {
        first--;
      }
      while (width.multiply(F.ZZ(first + 1)).evalf() <= min) {
        first++;
      }
      long last = (long) Math.floor(max / approximateWidth) + 1;
      while (width.multiply(F.ZZ(last)).evalf() <= max) {
        last++;
      }
      while (width.multiply(F.ZZ(last - 1)).evalf() > max) {
        last--;
      }
      long bins = last - first;
      if (bins > Config.MAX_AST_SIZE || bins > 100_000) {
        return F.NIL;
      }
      final long start = first;
      return F.mapRange(0, (int) bins + 1, i -> width.multiply(F.ZZ(start + i)));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }

  private static final class BinCounts extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST dense = SparseArrayExpr.withDenseArguments(ast);
      if (dense.isPresent()) {
        return dense;
      }
      if (BinLists.isNonPositiveStep(ast, engine)) {
        return F.NIL;
      }
      try {
        if (ast.argSize() >= 3) {
          return binCountsND(ast);
        }
        if (ast.arg1().isList()) {
          IAST vector = (IAST) ast.arg1();
          vector = dropNonReals(engine, vector);
          if (vector.argSize() > 0 || ast.arg1().isListOfLists()) {
            if (ast.size() == 3) {
              return binCounts(ast, vector, ast.arg2(), engine);
            } else if (ast.size() == 2) {
              return binCounts(ast, vector, F.C1, engine);
            }
          }
        }
        // The first argument is expected to be a unit-compatible vector or a matrix with
        // unit-compatible columns.
        return Errors.printMessage(S.BinCounts, "vectmat", F.CEmptyList, engine);
      } catch (ArithmeticException aex) {
        return Errors.printMessage(S.BinCounts, aex, engine);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "step", F.stringx(BinLists.STEP_MESSAGE));
      newSymbol.putMessage(IPatternMatcher.SET, "vectmat", F.stringx(BinLists.VECTMAT_MESSAGE));
      super.setUp(newSymbol);
    }

    /**
     * <code>BinCounts({{x1, y1, ...}, ...}, {xmin, xmax, dx}, {ymin, ymax, dy}, ...)</code> - the
     * counts of the points in the bins of a grid, nested by the coordinates in their order. A bin
     * contains its lower bounds but not its upper bounds.
     */
    private static @AllowNIL IExpr binCountsND(IAST ast) {
      int dimension = ast.argSize() - 1;
      double[] min = new double[dimension];
      double[] step = new double[dimension];
      int[] bins = new int[dimension];
      long total = 1;
      for (int d = 0; d < dimension; d++) {
        IExpr spec = ast.get(d + 2);
        if (!spec.isList3()) {
          return F.NIL;
        }
        min[d] = spec.first().evalfNaN();
        double max = spec.second().evalfNaN();
        step[d] = spec.getAt(3).evalfNaN();
        if (Double.isNaN(min[d]) || Double.isNaN(max) || Double.isNaN(step[d])
            || step[d] <= 0.0) {
          return F.NIL;
        }
        bins[d] = max <= min[d] ? 0 : (int) Math.ceil((max - min[d]) / step[d]);
        total *= Math.max(bins[d], 1);
        if (total > Config.MAX_AST_SIZE) {
          ASTElementLimitExceeded.throwIt(total);
        }
      }
      if (!ast.arg1().isListOfLists()) {
        return F.NIL;
      }
      int[] counts = new int[(int) total];
      for (IExpr point : (IAST) ast.arg1()) {
        if (point.argSize() != dimension) {
          return F.NIL;
        }
        int index = 0;
        for (int d = 0; d < dimension; d++) {
          double x = point.getAt(d + 1).evalfNaN();
          if (Double.isNaN(x)) {
            // only real points are counted
            index = -1;
            break;
          }
          double bin = Math.floor((x - min[d]) / step[d]);
          if (bin < 0 || bin >= bins[d]) {
            index = -1;
            break;
          }
          index = index * bins[d] + (int) bin;
        }
        if (index >= 0) {
          counts[index]++;
        }
      }
      return nestedCounts(counts, bins, 0, 0);
    }

    private static IAST nestedCounts(int[] counts, int[] bins, int d, int offset) {
      IASTAppendable result = F.ListAlloc(bins[d]);
      for (int i = 0; i < bins[d]; i++) {
        int index = offset * bins[d] + i;
        result.append(d == bins.length - 1 ? F.ZZ(counts[index])
            : nestedCounts(counts, bins, d + 1, index));
      }
      return result;
    }

    /**
     * <code>BinCounts({x1, x2, ...}, {{b1, b2, ...}})</code> - the counts of the data in the bins
     * <code>[b1, b2), [b2, b3), ...</code>. Exact edges, which aren't rational numbers, are compared
     * by their numeric value.
     */
    private static @AllowNIL IExpr binCountsEdges(IAST vector, IAST edgeList, EvalEngine engine) {
      int n = edgeList.argSize();
      if (n < 1) {
        return F.NIL;
      }
      IReal[] edges = new IReal[n];
      for (int i = 0; i < n; i++) {
        IExpr edge = edgeList.get(i + 1);
        if (edge.isInfinity()) {
          edges[i] = F.num(Double.POSITIVE_INFINITY);
        } else if (edge.isNegativeInfinity()) {
          edges[i] = F.num(Double.NEGATIVE_INFINITY);
        } else if (edge.isReal()) {
          edges[i] = (IReal) edge;
        } else {
          IExpr value = engine.evalN(edge);
          if (!value.isReal()) {
            return F.NIL;
          }
          edges[i] = (IReal) value;
        }
        if (i > 0 && edges[i].isLT(edges[i - 1])) {
          return F.NIL;
        }
      }
      int[] counts = new int[n - 1];
      for (int i = 1; i < vector.size(); i++) {
        IReal x = (IReal) vector.get(i);
        if (x.isLT(edges[0]) || !x.isLT(edges[n - 1])) {
          continue;
        }
        // binary search for the last edge which is less than or equal to x
        int lo = 0;
        int hi = n - 1;
        while (hi - lo > 1) {
          int mid = (lo + hi) >>> 1;
          if (x.isLT(edges[mid])) {
            hi = mid;
          } else {
            lo = mid;
          }
        }
        counts[lo]++;
      }
      return F.mapRange(0, counts.length, i -> F.ZZ(counts[i]));
    }

    private static @AllowNIL IExpr binCounts(IAST ast, IAST vector, final IExpr arg2, EvalEngine engine) {
      if (arg2.isList1() && arg2.first().isList()) {
        return binCountsEdges(vector, (IAST) arg2.first(), engine);
      }
      if (arg2.isList()) {
        IAST list = (IAST) arg2;
        if (list.size() != 3 && list.size() != 4) {
          return F.NIL;
        }
        // {xmin, xmax} has bins of width 1
        IExpr step = list.isList3() ? list.arg3() : F.C1;
        int dx = step.toIntDefault();
        int xMin = list.arg1().toIntDefault();
        int xMax = list.arg2().toIntDefault();
        if (F.isNotPresent(dx) || dx <= 0 || F.isNotPresent(xMin) || F.isNotPresent(xMax)) {
          return binCountsRealSteps(vector, list.arg1(), list.arg2(), step);
        }
        if (xMax <= xMin) {
          return F.CEmptyList;
        }
        // the bins [xMin+k*dx, xMin+(k+1)*dx) which lie completely below xMax
        return binCountsSteps(vector, xMin, (int) (((long) xMax - xMin) / dx), dx);
      }
      return binCountsWidth(vector, arg2, engine);
    }

    /**
     * <code>Floor</code> or <code>Ceiling</code> of a quotient of the bin arithmetic. A machine
     * number is rounded as it is: <code>0.3/0.1</code> lies below <code>3</code>, so that
     * <code>0.3</code> belongs to the bin which ends at <code>3*0.1</code>.
     *
     * @return {@link Config#INVALID_LONG} if the result is no machine size integer
     */
    private static long roundedBin(IBuiltInSymbol round, IReal quotient, EvalEngine engine) {
      if (quotient.isMachineNumber()) {
        double value = quotient.doubleValue();
        value = round == S.Floor ? Math.floor(value) : Math.ceil(value);
        return Math.abs(value) < 1.0e15 ? (long) value : Config.INVALID_LONG;
      }
      return round.of(engine, quotient).toLongDefault();
    }

    /**
     * The counts of the data in the bins <code>[k*dx, (k+1)*dx)</code> which cover the data: from
     * <code>Ceiling(min-dx, dx)</code> to <code>Floor(max+dx, dx)</code>. An exact rational width
     * bins exact data exactly; with inexact data, or another real width, the width is taken in
     * machine precision.
     */
    private static @AllowNIL IExpr binCountsWidth(IAST vector, IExpr width, EvalEngine engine) {
      IExpr value = width.isReal() ? width : engine.evalN(width);
      if (!value.isReal()) {
        // The bin specification `1` is invalid for the given data.
        return Errors.printMessage(S.BinCounts, "bins", F.list(width), engine);
      }
      if (!((IReal) value).isPositive() || vector.argSize() < 1) {
        return F.NIL;
      }
      if (vector.exists(x -> x.isInexactNumber())) {
        value = F.num(((IReal) value).doubleValue());
      }
      final IReal dx = (IReal) value;
      IReal min = (IReal) vector.arg1();
      IReal max = min;
      for (int i = 2; i < vector.size(); i++) {
        IReal x = (IReal) vector.get(i);
        if (x.isLT(min)) {
          min = x;
        }
        if (max.isLT(x)) {
          max = x;
        }
      }
      // the bounds are rounded as written: with machine numbers min-dx is a little off a multiple
      long start = roundedBin(S.Ceiling, ((IReal) min.subtract(dx)).divideBy(dx), engine);
      long end = roundedBin(S.Floor, max.add(dx).divideBy(dx), engine);
      if (start == Config.INVALID_LONG || end == Config.INVALID_LONG) {
        return F.NIL;
      }
      final long capacity = end - start;
      if (capacity <= 0) {
        return F.NIL;
      }
      if (capacity > Config.MAX_AST_SIZE) {
        ASTElementLimitExceeded.throwIt(capacity);
      }
      int[] res = new int[(int) capacity];
      for (int i = 1; i < vector.size(); i++) {
        engine.checkTimeLimit();
        long index = roundedBin(S.Floor, ((IReal) vector.get(i)).divideBy(dx), engine);
        if (index == Config.INVALID_LONG) {
          return F.NIL;
        }
        index -= start;
        if (index >= 0 && index < res.length) {
          res[(int) index]++;
        }
      }
      return F.mapRange(0, res.length, i -> F.ZZ(res[i]));
    }

    /**
     * The counts of the real numbers of <code>vector</code> in the bins
     * <code>[xMin+k*dx, xMin+(k+1)*dx)</code> which end at or below <code>xMax</code>, for bounds
     * which aren't all machine integers.
     */
    private static @AllowNIL IExpr binCountsRealSteps(IAST vector, IExpr xMin, IExpr xMax, IExpr step) {
      double min = xMin.evalfNaN();
      double dx = step.evalfNaN();
      int bins = BinLists.wholeBins(min, xMax.evalfNaN(), dx);
      if (Double.isNaN(min) || Double.isNaN(dx) || bins < 0) {
        return F.NIL;
      }
      int[] res = new int[bins];
      for (int i = 1; i < vector.size(); i++) {
        double index = Math.floor((((IReal) vector.get(i)).doubleValue() - min) / dx);
        if (index >= 0 && index < bins) {
          res[(int) index]++;
        }
      }
      return F.mapRange(0, res.length, i -> F.ZZ(res[i]));
    }

    /**
     * The counts of the real numbers of <code>vector</code> in the <code>bins</code> bins
     * <code>[xMin+k*dx, xMin+(k+1)*dx)</code>.
     */
    private static IExpr binCountsSteps(IAST vector, int xMin, int bins, int dx) {
      if (bins > Config.MAX_AST_SIZE) {
        ASTElementLimitExceeded.throwIt(bins);
      }
      int[] res = new int[bins];
      final IInteger min = F.ZZ(xMin);
      for (int i = 1; i < vector.size(); i++) {
        // floor((x-xMin)/dx) is floor(floor(x-xMin)/dx) for an integer dx > 0
        IReal x = (IReal) ((IReal) vector.get(i)).subtract(min);
        long shifted = x.floorFraction().toLongDefault();
        if (shifted == Config.INVALID_LONG) {
          continue;
        }
        long index = Math.floorDiv(shifted, dx);
        if (index >= 0 && index < bins) {
          res[(int) index]++;
        }
      }
      return F.mapRange(0, res.length, i -> F.ZZ(res[i]));
    }

    /**
     * Drop non real expressions from this vecrtor
     *
     * @param engine
     * @param vector
     * @return
     */
    private static IAST dropNonReals(EvalEngine engine, IAST vector) {
      IAST[] filter = vector.filterNIL(x -> {
        if (x.isReal()) {
          return x;
        }
        IExpr d = engine.evalN(x);
        if (d.isReal()) {
          return d;
        }
        return F.NIL;
      });
      vector = filter[0];
      return vector;
    }
  }

  private static final class BinomialProcess extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head().isAST() && ast.isAST1()) {
        // operator form
        IAST headAST = (IAST) ast.head();
        if (headAST.isAST1()) {
          return F.BinomialDistribution(ast.arg1(), headAST.arg1());
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

  }

  private static final class BrownianBridgeProcess extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() == S.BrownianBridgeProcess) {
        if (ast.isAST2()) {
          if (ast.arg1().isList2() && ast.arg2().isList2()) {
            return F.BrownianBridgeProcess(F.C1, ast.arg1(), ast.arg2());
          }
          return F.BrownianBridgeProcess(F.C1, F.List(ast.arg1(), F.C0), F.List(ast.arg2(), F.C0));
        } else if (ast.isAST0()) {
          return F.BrownianBridgeProcess(F.C1, F.List(F.C0, F.C0), F.List(F.C1, F.C0));
        }
        return F.NIL;
      }
      if (ast.head().isAST() && ast.isAST1()) {
        IExpr t = ast.arg1();
        // operator form
        IAST headAST = (IAST) ast.head();
        if (headAST.isAST3() && headAST.arg2().isList2() && headAST.arg3().isList2()) {
          IExpr s = headAST.arg1();
          IAST list1 = (IAST) headAST.arg2();
          IExpr t1 = list1.arg1();
          IExpr a = list1.arg2();
          IAST list2 = (IAST) headAST.arg3();
          IExpr t2 = list2.arg1();
          IExpr b = list2.arg2();
          return brownianBridgeProcess(s, t1, a, t2, b, t);
        }
      }
      return F.NIL;
    }


    private IExpr brownianBridgeProcess(IExpr s, IExpr t1, IExpr a, IExpr t2, IExpr b, IExpr t) {
      IExpr function =
          // [$ NormalDistribution((b*(t - t1))/(-t1 + t2) + (a*(-t + t2))/(-t1 + t2),
          // s*Sqrt(((t - t1)*(-t + t2))/(-t1 + t2))) $]
          F.NormalDistribution(
              F.Plus(F.Times(b, F.Subtract(t, t1), F.Power(F.Plus(F.Negate(t1), t2), F.CN1)),
                  F.Times(a, F.Plus(F.Negate(t), t2), F.Power(F.Plus(F.Negate(t1), t2), F.CN1))),
              F.Times(s, F.Sqrt(F.Times(F.Subtract(t, t1), F.Plus(F.Negate(t), t2),
                  F.Power(F.Plus(F.Negate(t1), t2), F.CN1))))); // $$;
      return function;
    }


    @Override
    public void setUp(final ISymbol newSymbol) {}

  }

  /**
   *
   *
   * <pre>
   * <code>Correlation(a, b)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes Pearson's correlation of two equal-sized vectors <code>a</code> and <code>b</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Pearson_correlation_coefficient">Wikipedia - Pearson
   * correlation coefficient</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Correlation({a,b},{c,d})
   * ((a-b)*(Conjugate(c)-Conjugate(d)))/(Sqrt((a-b)*(Conjugate(a)-Conjugate(b)))*Sqrt((c-d)*(Conjugate(c)-Conjugate(d))))
   *
   * &gt;&gt; Correlation({10, 8, 13, 9, 11, 14, 6, 4, 12, 7, 5}, {8.04, 6.95, 7.58, 8.81, 8.33, 9.96, 7.24, 4.26, 10.84, 4.82, 5.68})
   * 0.81642
   * </code>
   * </pre>
   */
  /**
   * The matrix <code>f(x, y)</code> of the columns <code>x</code> and <code>y</code> of two
   * matrices with the same number of rows.
   *
   * @return {@link F#NIL} after a message if the arguments are neither two such matrices nor two
   *         vectors of the same length
   */
  private static @AllowNIL IExpr ofColumns(IBuiltInSymbol f, IExpr arg1, IExpr arg2,
      EvalEngine engine) {
    final int[] dim1 = arg1.isMatrix();
    final int[] dim2 = arg2.isMatrix();
    if (dim1 != null && dim2 != null && dim1[0] == dim2[0] && dim1[0] > 1) {
      final IExpr x = engine.evaluate(F.Transpose(arg1.normal(false)));
      final IExpr y = engine.evaluate(F.Transpose(arg2.normal(false)));
      if (x.isList() && y.isList()) {
        return F.matrix((i, j) -> F.binaryAST2(f, ((IAST) x).get(i + 1), ((IAST) y).get(j + 1)),
            dim1[1], dim2[1]);
      }
    }
    if (arg1.isVector() < 2 || arg1.isVector() != arg2.isVector()) {
      // The arguments to `1` are not a pair of vectors or a pair of matrices of equal length.
      return Errors.printMessage(f, "vctmat", F.List(f), engine);
    }
    return F.NIL;
  }

  private static final class Correlation extends AbstractFunctionEvaluator {

    /** The correlation matrix of a distribution. */
    private static @AllowNIL IExpr correlationMatrix(IExpr dist, EvalEngine engine) {
      if (dist.head() == S.BinormalDistribution) {
        IExpr rho = dist.argSize() > 0 ? ((IAST) dist).last() : F.C0;
        return F.list(F.list(F.C1, rho), F.list(rho, F.C1));
      }
      return correlationOfCovariance(engine.evaluate(distributionCovariance(dist, engine)));
    }

    /** The correlation matrix <code>c(i,j)/Sqrt(c(i,i)*c(j,j))</code> of a covariance matrix. */
    private static @AllowNIL IExpr correlationOfCovariance(IExpr covariance) {
      if (!covariance.isList()) {
        return F.NIL;
      }
      int size = covariance.argSize();
      return F.mapRange(1, size + 1, i -> F.mapRange(1, size + 1, j -> covariance.getAt(i).getAt(i)
          .isZero() || covariance.getAt(j).getAt(j).isZero() ? S.Indeterminate
              : i == j ? F.C1
                  : F.Times(covariance.getAt(i).getAt(j),
                      F.Power(covariance.getAt(i).getAt(i), F.CN1D2),
              F.Power(covariance.getAt(j).getAt(j), F.CN1D2))));
    }

    /** The correlation matrix of the columns, a constant column gives {@link S#Indeterminate}. */
    private static IExpr pearson(RealMatrix data) {
      final RealMatrix result = new PearsonsCorrelation(data).getCorrelationMatrix();
      final int n = result.getRowDimension();
      boolean undefined = false;
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          undefined |= Double.isNaN(result.getEntry(i, j));
        }
      }
      if (!undefined) {
        return new ASTRealMatrix(result, false);
      }
      final boolean[] constant = new boolean[n];
      for (int i = 0; i < n; i++) {
        final double[] column = data.getColumn(i);
        final double first = column[0];
        constant[i] = java.util.Arrays.stream(column).allMatch(x -> x == first);
      }
      return F.mapRange(1, n + 1, i -> F.mapRange(1, n + 1, j -> constant[i - 1] || constant[j - 1]
          || Double.isNaN(result.getEntry(i - 1, j - 1)) ? S.Indeterminate
              : F.num(result.getEntry(i - 1, j - 1))));
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        if (ast.arg1().isDistribution() && !ast.isAST2()) {
          return matrixOrEntry(ast, correlationMatrix(ast.arg1(), engine), engine);
        }
        if (ast.isAST3()) {
          return F.NIL;
        }
        if (ast.isAST1()) {
          final int[] dimensions = ast.arg1().isMatrix();
          if (dimensions != null && dimensions[0] > 1 && dimensions[1] == 1) {
            // a single column correlates with itself
            final boolean inexact =
                engine.isDoubleMode() || ast.arg1().has(IExpr::isInexactNumber, false);
            return F.list(F.list(inexact ? F.CD1 : F.C1));
          }
          if (ast.arg1() instanceof ASTRealMatrix) {
            return pearson(((ASTRealMatrix) ast.arg1()).getRealMatrix());
          }
          if (ast.arg1().isVector() >= 2 && ((IAST) ast.arg1().normal(false)).forAll(x -> x.isReal())) {
            return DescriptiveStatisticsFunctions.unitDependence((IAST) ast.arg1().normal(false));
          }
          int[] dim = ast.arg1().isMatrix();
          if (dim != null && ast.arg1().isSparseArray()) {
            return F.unaryAST1(S.Correlation, ast.arg1().normal(false));
          }
          if (dim != null && dim[0] > 1 && dim[1] > 1) {
            if (engine.isDoubleMode() || ast.arg1().has(IExpr::isInexactNumber, false)) {
              RealMatrix matrix = ast.arg1().toRealMatrix();
              if (matrix != null) {
                return pearson(matrix);
              }
            }
            // exact or symbolic data
            return correlationOfCovariance(
                engine.evaluate(F.unaryAST1(S.Covariance, ast.arg1())));
          }
          return F.NIL;
        }
        IExpr arg1 = ast.arg1();
        IExpr arg2 = ast.arg2();
        int dim1 = arg1.isVector();
        int dim2 = arg2.isVector();
        if (dim1 >= 0 && dim1 == dim2) {
          if (engine.isDoubleMode() || arg1.isNumericAST() || arg2.isNumericAST()) {
            double[] a = arg1.toDoubleVector();
            if (a != null) {
              double[] b = arg2.toDoubleVector();
              if (b != null) {
                PearsonsCorrelation pc = new PearsonsCorrelation();
                return F.num(pc.correlation(a, b));
              }
            }
          }
          return F.Divide(F.Covariance(arg1, arg2),
              F.Times(F.StandardDeviation(arg1), F.StandardDeviation(arg2)));
        }
        return ofColumns(S.Correlation, arg1, arg2, engine);
      } catch (MathRuntimeException mrex) {
        return Errors.printMessage(S.Correlation, mrex, engine);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "vctmat",
          F.stringx(Errors.COVARIANCE_VCTMAT));
    }
  }

  /**
   *
   *
   * <pre>
   * FiveNum({dataset})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * the Tuckey five-number summary is a set of descriptive statistics that provide information
   * about a <code>dataset</code>. It consists of the five most important sample percentiles:
   *
   * <ol>
   * <li>the sample minimum (smallest observation)
   * <li>the lower quartile or first quartile
   * <li>the median (the middle value)
   * <li>the upper quartile or third quartile
   * <li>the sample maximum (largest observation)
   * </ol>
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Five-number_summary">Wikipedia - Five-number
   * summary</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; FiveNum({0, 0, 1, 2, 63, 61, 27, 13})
   * {0,1/2,15/2,44,63}
   * </pre>
   */
  private static final class FiveNum extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int size = ast.arg1().isVector();
      if (size >= 0) {
        final IAST param = F.list(//
            F.list(F.C1D2, F.C0), //
            F.list(F.C0, F.C1) //
        );
        final IExpr list = ast.arg1();
        // if (engine.isDoubleMode()) {
        // RealVector doubleArray = list.toRealVector();
        // if (doubleArray != null) {
        // IASTAppendable result = F.ListAlloc(5);
        // result.append(doubleArray.getMinValue());
        // result.append(F.Quantile(list, F.C1D4, param));
        // result.append(F.Median(list));
        // result.append(F.Quantile(list, F.C3D4, param));
        // result.append(doubleArray.getMaxValue());
        //
        // return result;
        // }
        // }

        return F.List(//
            F.Min(list), //
            F.Quantile(list, F.C1D4, param), //
            F.Median(list), //
            F.Quantile(list, F.C3D4, param), //
            F.Max(list) //
        );
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  // CPD-OFF per-statistic evaluators with the same list and matrix threading
  private static class GeometricMean extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isNonEmptyList()) {
        IAST list = (IAST) arg1;

        int[] dim = list.isMatrix();
        if (dim == null && arg1.isListOfLists()) {
          return F.NIL;
        }
        if (dim != null) {
          return list.mapMatrixColumns(dim, x -> F.GeometricMean(x)).normal(false);
          // CPD-ON
        }
        if (arg1.isRealVector()) {
          double[] arg1DoubleArray = arg1.toDoubleVector();
          if (arg1DoubleArray == null) {
            return F.NIL;
          }
          return F.num(StatUtils.geometricMean(arg1DoubleArray));
        }
        return F.Power(list.apply(S.Times), F.QQ(1, arg1.argSize()));
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public @AllowNIL IExpr numericEval(final IAST ast, EvalEngine engine) {
      double[] values = ast.get(1).toDoubleVector();
      if (values == null) {
        return F.NIL;
      }
      return F.num(StatUtils.geometricMean(values));
    }
  }

  // CPD-OFF per-statistic evaluators with the same list and matrix threading
  private static class HarmonicMean extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isNonEmptyList()) {
        IAST list = (IAST) arg1;

        int[] dim = list.isMatrix();
        if (dim == null && arg1.isListOfLists()) {
          return F.NIL;
        }
        if (dim != null) {
          return list.mapMatrixColumns(dim, x -> F.HarmonicMean(x)).normal(false);
          // CPD-ON
        }

        IASTAppendable result = F.PlusAlloc(8);
        INumber number = F.C0;
        final int size = list.size();
        final int argSize = size - 1;
        for (int i = 1; i < size; i++) {
          IExpr x = list.get(i);
          if (x.isZero()) {
            return F.C0;
          }
          x = x.inverse();
          if (x.isNumber()) {
            number = number.plus((INumber) x);
          } else {
            result.append(x);
          }
        }
        // the reciprocals of {1,-1} cancel: the mean is ComplexInfinity
        if (result.argSize() == 0) {
          return F.Times(F.ZZ(argSize), F.Power(number, F.CN1));
        }
        result.append(number);
        return F.Times(F.ZZ(argSize), F.Power(result, F.CN1));
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>Covariance(a, b)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the covariance between the equal-sized vectors <code>a</code> and <code>b</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Covariance">Wikipedia - Covariance</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Covariance({10, 8, 13, 9, 11, 14, 6, 4, 12, 7, 5}, {8.04, 6.95, 7.58, 8.81, 8.33, 9.96, 7.24, 4.26, 10.84, 4.82, 5.68})
   * 5.501
   *
   * &gt;&gt; Covariance({0.2, 0.3, 0.1}, {0.3, 0.3, -0.2})
   * 0.025
   * </code>
   * </pre>
   */
  private static final class Covariance extends AbstractMatrix1Expr {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST3()) {
        return ast.arg1().isDistribution()
            ? matrixOrEntry(ast, distributionCovariance(ast.arg1(), engine), engine)
            : F.NIL;
      }
      if (ast.isAST1()) {
        try {
          IExpr covariance = distributionCovariance(ast.arg1(), engine);
          if (covariance.isPresent()) {
            return covariance;
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
        }
        int[] dimension = ast.arg1().isMatrix();
        if (dimension != null && dimension[0] > 1 && dimension[1] > 0
            && !ast.arg1().isRealMatrix()) {
          // exact or symbolic data. The numeric path stays with realMatrixEval below, which uses
          // Hipparchus and answers machine numbers; this one keeps 5/3 as 5/3.
          IExpr normal = ast.arg1().normal(false);
          if (normal.isList()) {
            return columnCovariances((IAST) normal, dimension, engine);
          }
        }
        final IExpr covariance = super.evaluate(ast, engine);
        if (covariance.isNIL() && ast.arg1().argSize() < 2 && !ast.arg1().isDistribution()
            && !ast.arg1().isVariable()) {
          // The argument `1` should have at least `2` elements.
          return Errors.printMessage(S.Covariance, "shlen",
              F.List(ast.arg1(), F.stringx("two")), engine);
        }
        return covariance;
      }

      if (ast.exists(IExpr::isSparseArray)) {
        return SparseArrayExpr.evalNormal(ast, false, engine);
      }
      try {
        if (ast.size() == 3 && ast.arg1().isAST() && ast.arg2().isAST()) {
          final IAST arg1 = (IAST) ast.arg1();
          final IAST arg2 = (IAST) ast.arg2();
          final IExpr covariance = evaluateArg2(arg1, arg2, engine);
          if (covariance.isPresent()) {
            return covariance;
          }
        }
        return ofColumns(S.Covariance, ast.arg1(), ast.arg2(), engine);
      } catch (final MathRuntimeException mrex) {
        // org.hipparchus.exception.MathIllegalArgumentException: inconsistent dimensions: 0 != 3
        return Errors.printMessage(S.Covariance, mrex, engine);
      } catch (final IndexOutOfBoundsException iobe) {
        return Errors.printMessage(S.Covariance, iobe, engine);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "vctmat",
          F.stringx(Errors.COVARIANCE_VCTMAT));
    }

    private static @AllowNIL IExpr evaluateArg2(final IAST arg1, final IAST arg2, EvalEngine engine) {
      int arg1Length = arg1.isVector();
      if (arg1Length > 1) {
        int arg2Length = arg2.isVector();
        if (arg1Length == arg2Length) {
          if (engine.isNumericMode() || (arg1.isRealVector() && arg2.isRealVector())) {
            // machine data: the double path, with the evaluator for an overflow
            double[] arg1DoubleArray = arg1.toDoubleVector();
            double[] arg2DoubleArray = arg2.toDoubleVector();
            if (arg1DoubleArray != null && arg2DoubleArray != null) {
              org.hipparchus.stat.correlation.Covariance cov =
                  new org.hipparchus.stat.correlation.Covariance();
              double covariance = cov.covariance(arg1DoubleArray, arg2DoubleArray, true);
              if (Double.isFinite(covariance)) {
                return F.num(covariance);
              }
              // the products overflowed
              return realCovarianceByEvaluator(arg1, arg2, engine);
            }
          }
          return vectorCovarianceSymbolic(arg1, arg2, arg1Length);
        }
      }
      return F.NIL;
    }

    /**
     * The covariance matrix of the columns of <code>matrix</code>: entry <code>(i,j)</code> is the
     * covariance of column <code>i</code> with column <code>j</code>, so the diagonal holds the
     * variances of the columns.
     *
     * <p>
     * Each entry is the two-vector <code>Covariance</code> that this class already computes, which
     * is the sample form dividing by <code>n-1</code> - matching <code>Variance</code> on the
     * diagonal.
     *
     * @return {@link F#NIL} if any pair of columns cannot be handled
     */
    private static @AllowNIL IExpr columnCovariances(IAST matrix, int[] dimension, EvalEngine engine) {
      int rows = dimension[0];
      int columns = dimension[1];
      IASTAppendable columnVectors = F.ListAlloc(columns);
      for (int c = 1; c <= columns; c++) {
        IASTAppendable column = F.ListAlloc(rows);
        for (int r = 1; r <= rows; r++) {
          column.append(matrix.get(r).getAt(c));
        }
        columnVectors.append(column);
      }

      IASTAppendable result = F.ListAlloc(columns);
      for (int i = 1; i <= columns; i++) {
        IASTAppendable row = F.ListAlloc(columns);
        for (int j = 1; j <= columns; j++) {
          IExpr entry =
              evaluateArg2((IAST) columnVectors.get(i), (IAST) columnVectors.get(j), engine);
          if (entry.isNIL()) {
            return F.NIL;
          }
          row.append(engine.evaluate(entry));
        }
        result.append(row);
      }
      return result;
    }

    /**
     * The sample covariance of two real vectors of the same length, evaluated as
     * <code>Total((x-Mean(x))*(y-Mean(y)))/(n-1)</code>. Where the doubles of the fast path
     * overflow, the evaluator's arithmetic carries the products over to arbitrary precision.
     */
    static IExpr realCovarianceByEvaluator(final IAST x, final IAST y, EvalEngine engine) {
      return engine.evaluate(F.Divide(
          F.Total(F.Times(F.Subtract(x, F.Mean(x)), F.Subtract(y, F.Mean(y)))),
          F.ZZ(x.argSize() - 1)));
    }

    private static IExpr vectorCovarianceSymbolic(final IAST arg1, final IAST arg2,
        int arg1Length) {
      if (arg1Length == 2) {
        return F.Times(F.C1D2, F.Subtract(arg1.arg1(), arg1.arg2()),
            F.Subtract(F.Conjugate(arg2.arg1()), F.Conjugate(arg2.arg2())));
      }
      if (arg1.forAll(IExpr::isRational) && arg2.forAll(IExpr::isRational)) {
        // (n*Sum(x*y) - Sum(x)*Sum(y)) / (n*(n-1)); most elements of sparse data are zero
        IRational sumX = F.C0;
        IRational sumY = F.C0;
        IRational sumXY = F.C0;
        for (int i = 1; i < arg1.size(); i++) {
          final IRational x = (IRational) arg1.get(i);
          final IRational y = (IRational) arg2.get(i);
          sumX = x.isZero() ? sumX : sumX.add(x);
          sumY = y.isZero() ? sumY : sumY.add(y);
          sumXY = x.isZero() || y.isZero() ? sumXY : sumXY.add(x.multiply(y));
        }
        final IInteger n = F.ZZ(arg1.argSize());
        return n.multiply(sumXY).subtract(sumX.multiply(sumY))
            .divideBy(n.multiply(F.ZZ(arg1.argSize() - 1)));
      }
      IAST num1 = arg1.apply(S.Plus);
      IInteger factor = F.ZZ(-1 * (arg1.size() - 2));
      IExpr v1 = F.sum(i -> F.Times(F.CN1, num1.setAtCopy(i.toInt(), factor.times(arg1.get(i))),
          F.Conjugate(arg2.get(i))), 1, arg1.argSize());
      return F.Divide(v1, F.ZZ((arg1.argSize()) * ((arg1.size()) - 2L)));
    }

    @Override
    public @AllowNIL IExpr matrixEval(FieldMatrix<IExpr> matrix, Predicate<IExpr> zeroChecker, IAST ast) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericEval(final IAST ast, EvalEngine engine) {
      if (ast.size() == 2) {
        return super.numericEval(ast, engine);
      }
      if (ast.size() == 3 && ast.arg1().isAST() && ast.arg2().isAST()) {
        final IAST arg1 = (IAST) ast.arg1();
        final IAST arg2 = (IAST) ast.arg2();
        return evaluateArg2(arg1, arg2, engine);
      }
      return F.NIL;
    }

    @Override
    public IExpr realMatrixEval(RealMatrix matrix, EvalEngine engine, IAST ast) {
      if (matrix.getRowDimension() <= 1) {
        // The argument `1` should have at least `2` elements.
        return Errors.printMessage(S.Covariance, "shlen",
            F.List(new ASTRealMatrix(matrix, false), F.stringx("two")), EvalEngine.get());
      }
      org.hipparchus.stat.correlation.Covariance cov =
          new org.hipparchus.stat.correlation.Covariance(matrix);
      return new ASTRealMatrix(cov.getCovarianceMatrix(), false);
    }
  }

  /**
   *
   *
   * <pre>
   * Expectation(pure - function, data - set)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the expected value of the <code>pure-function</code> for the given <code>data-set
   * </code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Expected_value">Wikipedia - Expected value</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Expectation((#^3)&amp;, {a,b,c})
   * 1/3*(a^3+b^3+c^3)
   *
   * &gt;&gt; Expectation(2*x+3,Distributed(x,{a,b,c,d}))
   * 1/4*(12+2*a+2*b+2*c+2*d)
   * </pre>
   */
  /**
   * The common part of <code>Expectation</code>, <code>NExpectation</code>,
   * <code>Probability</code> and <code>NProbability</code>: two arguments, an expression or
   * predicate and a distribution specification, and the options of the integration.
   */
  private abstract static class AbstractDistributionQuery extends AbstractFunctionOptionEvaluator {

    /** The value without the option <code>Assumptions</code>. */
    protected abstract @AllowNIL IExpr query(IAST ast, int argSize, IExpr[] options,
        EvalEngine engine);

    @Override
    public final @AllowNIL IExpr evaluate(final IAST ast, final int argSize,
        final IExpr[] options, final EvalEngine engine, IAST originalAST) {
      // the assumptions are about the parameters, not about the random variables
      return OptionArgs.refined(query(ast, argSize, options, engine), options[1], engine);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol,
          new IBuiltInSymbol[] {S.Method, S.Assumptions, S.GenerateConditions, S.WorkingPrecision,
              S.AccuracyGoal, S.PrecisionGoal},
          new IExpr[] {S.Automatic, S.Automatic, S.False, S.Automatic, S.Automatic, S.Automatic});
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /** The mean <code>(f(d1) + f(d2) + ...)/n</code> of the function <code>f</code> on the data. */
  private static IExpr dataMean(IExpr f, IAST data) {
    IASTAppendable sum = F.PlusAlloc(data.size());
    for (int i = 1; i < data.size(); i++) {
      sum.append(F.unaryAST1(f, data.get(i)));
    }
    return sum.divide(F.ZZ(data.argSize()));
  }

  private static class Expectation extends AbstractDistributionQuery {

    @Override
    // CPD-OFF sibling distribution functions with their own dispatch
    protected @AllowNIL IExpr query(final IAST ast, final int argSize,
        final IExpr[] options, final EvalEngine engine) {
      if (argSize != 2) {
        return F.NIL;
      }
      try {
        IExpr xExpr = ast.arg1();
        IExpr arg2 = ast.arg2();
        if (xExpr.isAST(S.Conditioned, 3)) {
          // E(expr | pred) == E(expr*Boole(pred)) / P(pred)
          return conditionedExpectation(S.Expectation, S.Probability, (IAST) xExpr, arg2, engine);
          // CPD-ON
        }
        if (xExpr.isFunction() && arg2.isList()) {
          return dataMean(xExpr, (IAST) arg2);
        }
        if (isDistributedList(arg2)) {
          // independent random variables: iterated expectation, the last variable is summed
          // (integrated) first
          IAST distributedList = (IAST) arg2;
          IExpr nested = xExpr;
          for (int i = distributedList.argSize(); i >= 1; i--) {
            nested = F.Expectation(nested, distributedList.get(i));
          }
          IExpr result = engine.evaluate(nested);
          return result.isFree(S.Expectation, true) ? result : F.NIL;
        }
        if (arg2.isAST(S.Distributed, 3)) {
          IExpr x = arg2.first();
          IExpr distribution = arg2.second();
          if (xExpr.isAST(S.Boole, 2)) {
            // Expectation(Boole(pred), x \[Distributed] dist) == Probability(pred, ...)
            return F.Probability(xExpr.first(), arg2);
          }
          if (distribution.isDistribution() && hasInvalidParameters(distribution, engine)) {
            return F.NIL;
          }
          if (distribution.isAST(S.ProbabilityDistribution)) {
            IExpr result = StatisticsDerivedDistributions.ProbabilityDistribution
                .expectation((IAST) distribution, xExpr, x, engine);
            if (result.isPresent()) {
              return result;
            }
          }
          if (distribution.isAST(S.DataDistribution, 5)) {
            IExpr result = StatisticsDerivedDistributions.DataDistribution
                .empiricalExpectation((IAST) distribution, xExpr, x, engine);
            if (result.isPresent()) {
              return result;
            }
          }
          if (LearnedDistribution.isTable(distribution)) {
            return LearnedDistribution.expectation((IAST) distribution, xExpr, x, engine);
          }
          if (TransformedDistributionMoments.isTransformed(distribution)) {
            return TransformedDistributionMoments.expectationOf(S.Expectation, xExpr, x,
                distribution);
          }
          if (distribution.isAST(S.CensoredDistribution)) {
            IExpr result = StatisticsDerivedDistributions.CensoredDistribution
                .expectation((IAST) distribution, xExpr, x, engine);
            if (result.isPresent()) {
              return result;
            }
          }
          if (distribution.isAST() && distribution.isDistribution() && x.isSymbol()) {
            IExpr result;
            if (xExpr.isFree(S.FactorialPower, true)) {
              result = polynomialExpectation(xExpr, (ISymbol) x, (IAST) distribution, engine);
            } else {
              result = StatisticalMomentFunctions.withExactNumbers(F.list(xExpr, distribution),
                  StatisticalMomentFunctions.factorialOrder(xExpr),
                  args -> factorialExpectation(args.first(), (ISymbol) x, args.second(), engine),
                  engine);
            }
            if (result.isPresent()) {
              return result;
            }
          }
          if (distribution.isAST()) {
            IExpr closed =
                RandomVariables.closedExpectation(xExpr, x, (IAST) distribution, engine);
            if (closed.isPresent()) {
              return closed;
            }
          }
          if (distribution.isList()) {
            IAST data = (IAST) distribution;
            // Sum( predicate , data ) / data.argSize()
            IASTAppendable sum = F.PlusAlloc(data.size());
            for (int i = 1; i < data.size(); i++) {
              sum.append(F.subst(xExpr, x, data.get(i)));
            }
            return sum.divide(F.ZZ(data.argSize()));
          } else if (distribution.isContinuousDistribution()) {
            IExpr result = expectationContinuous(xExpr, x, distribution, engine);
            if (result.isPresent()) {
              // an integral which stays unevaluated leaves the expectation unevaluated
              result = engine.evaluate(result);
              if (result.isFree(S.Integrate, true) || !xExpr.isFree(S.Integrate, true)) {
                return result;
              }
            }
          } else if (distribution.isDiscreteDistribution()) {
            IExpr result = expectationDiscrete(xExpr, x, distribution, engine);
            if (result.isPresent()) {
              return result;
            }
          } else {
            IExpr result = StatisticsDerivedDistributions.MixtureDistribution
                .mixedExpectation(S.Expectation, distribution, xExpr, x, engine);
            if (result.isPresent()) {
              return result;
            }
          }
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return Errors.printMessage(S.Expectation, rex, engine);
      }
      if (engine.isNumericMode() && ast.arg2().isAST(S.Distributed, 3)) {
        // N(Expectation(...)) falls back to NExpectation
        IExpr temp = engine.evaluate(F.binaryAST2(S.NExpectation, ast.arg1(), ast.arg2()));
        if (temp.isFree(S.NExpectation, true)) {
          return temp;
        }
      }
      return F.NIL;
    }

    /**
     * Expectation for a continuous distribution: integrate <code>expr*pdf</code>. A single
     * <code>Boole</code> factor restricts the integration region; a piecewise density restricts the
     * integration to the branch validity intervals.
     */
    // CPD-OFF piecewise sum and integral share only the branch walk
    private static @AllowNIL IExpr expectationContinuous(IExpr xExpr, IExpr x, IExpr distribution,
        EvalEngine engine) {
      IExpr pdf = S.PDF.ofNIL(engine, distribution, x);
      if (pdf.isNIL()) {
        return F.NIL;
      }
      IExpr[] extracted = extractBooleFactor(xExpr, x);
      IExpr remainder = extracted[0];
      IAST booleRegion = (IAST) extracted[1];
      if (pdf.isFree(S.Piecewise)) {
        if (booleRegion.isPresent()) {
        // CPD-ON
          return integrateOverRegion(F.Times(remainder, pdf), x, booleRegion, S.Integrate, engine);
        }
        return F.Integrate(F.Times(xExpr, pdf), F.list(x, F.CNInfinity, F.CInfinity));
      }
      if (booleRegion.isNIL() && pdf.isAST(S.Piecewise, 3) && pdf.first().isList1()
          && pdf.first().first().isList2() && x.isSymbol()) {
        // a density which is 0 outside a single interval: integrate over that interval only
        IAST branch = (IAST) pdf.first().first();
        IAST interval = IntervalDataSym.relationToIntervalSet((IAST) branch.arg2(), (ISymbol) x);
        if (interval.isIntervalData() && interval.argSize() == 1) {
          IAST bounds = (IAST) interval.arg1();
          return F.Integrate(F.Times(xExpr, branch.arg1()),
              F.list(x, bounds.arg1(), bounds.arg4()));
        }
      }
      return integrateProductOverPiecewise(remainder, pdf, x, booleRegion, S.Integrate, engine);
    }

    /**
     * Expectation for a discrete distribution: enumerate <code>Sum(expr*pmf)</code> exactly over a
     * small finite support, otherwise try the symbolic <code>Sum</code> over the support.
     */
    private static @AllowNIL IExpr expectationDiscrete(IExpr xExpr, IExpr x, IExpr distribution,
        EvalEngine engine) {
      if (!x.isSymbol()) {
        return F.NIL;
      }
      IExpr pdf = S.PDF.ofNIL(engine, distribution, x);
      if (pdf.isNIL()) {
        return F.NIL;
      }
      IDiscreteDistribution dist = getDiscreteDistribution(distribution);
      long supportLo = DistributionRegion.supportLowerBound(dist, distribution);
      long supportHi = DistributionRegion.supportUpperBound(dist, distribution);
      IExpr remainder = xExpr;
      long[] windows = new long[] {supportLo, supportHi};
      IExpr[] extracted = extractBooleFactor(xExpr, x);
      if (extracted[1].isPresent()) {
        long[] restricted = DistributionRegion.integerWindows((IAST) extracted[1], engine);
        if (restricted != null) {
          remainder = extracted[0];
          windows = DistributionRegion.clampWindows(restricted, supportLo, supportHi);
        }
      }
      if (DistributionRegion
          .countWindows(windows) <= DistributionRegion.SYMBOLIC_ENUMERATION_LIMIT) {
        IExpr result = DistributionRegion.enumerateSymbolic(F.Times(remainder, pdf), x, windows,
            F.NIL, engine);
        if (result.isPresent()) {
          return result;
        }
      }
      if (pdf.isAST(S.Piecewise)) {
        // unwrap the piecewise density, so that Sum can find closed forms for e.g. exponential
        // generating series
        IExpr result = sumProductOverPiecewise(remainder, pdf, x, windows, engine);
        if (result.isPresent()) {
          return result;
        }
      }
      IExpr lower = supportLo == Long.MIN_VALUE ? F.CNInfinity : F.ZZ(supportLo);
      IExpr upper = supportHi == Long.MAX_VALUE ? F.CInfinity : F.ZZ(supportHi);
      IExpr sum = engine.evaluate(F.Sum(F.Times(xExpr, pdf), F.List(x, lower, upper)));
      if (sum.isFree(S.Sum, true) && sum.isFree(S.Boole, true)) {
        return sum;
      }
      return F.NIL;
    }

    /**
     * If <code>expr</code> expands into a sum of terms <code>c * x^n * b^(a*x + d)</code>, replace
     * every power <code>x^n</code> by the raw moment <code>E[X^n]</code> of the distribution and
     * every exponential part by a value of the moment generating function
     * (<code>E[X^n*E^(s*X)]</code> is the <code>n</code>-th derivative of the moment generating
     * function at <code>s</code>). The generating function is only used for distributions where it
     * is an entire function, so that no divergent expectation can be turned into a finite formal
     * value.
     *
     * @return {@link F#NIL} if a term has another structure or the distribution has no closed form
     *         for one of the required moments or generating function values
     */
    private static @AllowNIL IExpr factorialExpectation(IExpr expr, ISymbol x, IExpr distribution,
        EvalEngine engine) {
      if (!distribution.isAST()) {
        return F.NIL;
      }
      IExpr result = polynomialExpectation(
          StatisticalMomentFunctions.expandFactorialPowers(expr, engine), x, (IAST) distribution,
          engine);
      return result.isPresent() ? engine.evaluate(F.Expand(result)) : F.NIL;
    }

    private static @AllowNIL IExpr polynomialExpectation(IExpr expr, ISymbol x, IAST distribution,
        EvalEngine engine) {
      IStatistics statistics = distribution.headInstanceOf(IStatistics.class);
      if (statistics == null) {
        return F.NIL;
      }
      IExpr expanded = engine.evaluate(F.Expand(expr));
      IAST terms = expanded.isPlus() ? (IAST) expanded : F.List(expanded);
      IASTAppendable sum = F.PlusAlloc(terms.size());
      for (int i = 1; i < terms.size(); i++) {
        IExpr term = terms.get(i);
        if (term.isFree(x)) {
          sum.append(term);
          continue;
        }
        // split the term into a coefficient, a power x^n and exponential factors b^(a*x+d)
        IAST factors = term.isTimes() ? (IAST) term : F.List(term);
        IASTAppendable coefficient = F.TimesAlloc(factors.size());
        IExpr power = F.NIL;
        IExpr exponentialRate = F.NIL;
        for (int j = 1; j < factors.size(); j++) {
          IExpr factor = factors.get(j);
          if (factor.isFree(x)) {
            coefficient.append(factor);
            continue;
          }
          if (factor.equals(x)
              || (factor.isPower() && factor.base().equals(x) && factor.exponent().isInteger())) {
            if (power.isPresent()) {
              return F.NIL;
            }
            power = factor;
            continue;
          }
          if (factor.isPower() && factor.base().isFree(x)) {
            // exponential factor b^e(x) with a linear exponent e(x) == a*x + d
            IExpr exponent = factor.exponent();
            IExpr a = engine.evaluate(F.D(exponent, x));
            if (a.isFree(x) && !a.isZero()) {
              IExpr d = engine.evaluate(F.subst(exponent, x, F.C0));
              IExpr nonLinearRest = engine.evaluate(F.Subtract(exponent, F.Plus(F.Times(a, x), d)));
              if (nonLinearRest.isZero()) {
                IExpr base = factor.base();
                // b^(a*x) == E^(a*Log(b)*x)
                IExpr rate = base == S.E ? a : F.Times(a, F.Log(base));
                exponentialRate = exponentialRate.isNIL() ? rate : F.Plus(exponentialRate, rate);
                if (!d.isZero()) {
                  coefficient.append(F.Power(base, d));
                }
                continue;
              }
            }
          }
          return F.NIL;
        }
        if (exponentialRate.isPresent()) {
          int derivativeOrder = 0;
          if (power.isPresent()) {
            derivativeOrder = power.equals(x) ? 1 : power.exponent().toIntDefault();
            if (derivativeOrder < 1 || derivativeOrder > 8) {
              return F.NIL;
            }
          }
          IExpr value = momentGeneratingFunctionValue(distribution,
              engine.evaluate(exponentialRate), derivativeOrder, engine);
          if (value.isNIL()) {
            return F.NIL;
          }
          sum.append(F.Times(coefficient, value));
        } else if (power.isPresent()) {
          IExpr exponent = power.equals(x) ? F.C1 : power.exponent();
          IExpr moment = statistics.moment(distribution, exponent);
          if (moment.isNIL()) {
            return F.NIL;
          }
          sum.append(F.Times(coefficient, moment));
        } else {
          return F.NIL;
        }
      }
      return engine.evaluate(sum);
    }

    /**
     * Test if the moment generating function of the distribution is an entire function (finite
     * support or e.g. Poisson, Normal, Beta): only for those every formal generating function value
     * is a correct expectation.
     */
    private static boolean hasEntireGeneratingFunction(IExpr distribution) {
      if (!distribution.isAST()) {
        return false;
      }
      switch (((IAST) distribution).headID()) {
        case ID.BenfordDistribution:
        case ID.BernoulliDistribution:
        case ID.BetaBinomialDistribution:
        case ID.BetaDistribution:
        case ID.BinomialDistribution:
        case ID.DiscreteUniformDistribution:
        case ID.HypergeometricDistribution:
        case ID.NormalDistribution:
        case ID.PoissonDistribution:
        case ID.UniformDistribution:
          return true;
        default:
          return false;
      }
    }

    /**
     * <code>E[X^n * E^(t*X)]</code> as the <code>n</code>-th derivative of the moment generating
     * function at <code>t</code>. Only distributions with an entire generating function are used -
     * see {@link #hasEntireGeneratingFunction(IExpr)}.
     *
     * @param derivativeOrder <code>n >= 0</code>
     */
    private static @AllowNIL IExpr momentGeneratingFunctionValue(IExpr distribution, IExpr t,
        int derivativeOrder, EvalEngine engine) {
      if (!hasEntireGeneratingFunction(distribution)) {
        return F.NIL;
      }
      if (derivativeOrder == 0) {
        IExpr value = engine.evaluate(F.binaryAST2(S.MomentGeneratingFunction, distribution, t));
        return value.isFree(S.MomentGeneratingFunction, true) ? value : F.NIL;
      }
      ISymbol dummy = F.Dummy("t");
      IExpr mgf = engine.evaluate(F.binaryAST2(S.MomentGeneratingFunction, distribution, dummy));
      if (!mgf.isFree(S.MomentGeneratingFunction, true)) {
        return F.NIL;
      }
      IExpr derivative = engine.evaluate(F.D(mgf, F.list(dummy, F.ZZ(derivativeOrder))));
      if (!derivative.isFree(S.D, true)) {
        return F.NIL;
      }
      return engine.evaluate(F.subst(derivative, dummy, t));
    }

  }

  private static class NExpectation extends AbstractDistributionQuery {
    /**
     * Tail probability which is cut off on each side when a numeric expectation falls back to the
     * effective support of the distribution.
     */
    private static final double EFFECTIVE_SUPPORT_TAIL = 1.0e-13;


    @Override
    // CPD-OFF sibling distribution functions with their own dispatch
    protected @AllowNIL IExpr query(final IAST ast, final int argSize,
        final IExpr[] options, final EvalEngine engine) {
      if (argSize != 2) {
        return F.NIL;
      }
      try {
        IExpr xExpr = ast.arg1();
        IExpr arg2 = ast.arg2();
        if (xExpr.isAST(S.Conditioned, 3)) {
          // E(expr | pred) == E(expr*Boole(pred)) / P(pred)
          return conditionedExpectation(S.NExpectation, S.NProbability, (IAST) xExpr, arg2, engine);
          // CPD-ON
        }
        if (xExpr.isFunction() && arg2.isList()) {
          return engine.evalN(dataMean(xExpr, (IAST) arg2));
        }
        if (isDistributedList(arg2)) {
          // iterated expectation over independent variables: compute symbolically and numericize
          IExpr temp = evaluateNonNumeric(F.Expectation(xExpr, arg2), engine);
          if (temp.isFree(S.Expectation, true)) {
            return engine.evalN(temp);
          }
          return F.NIL;
        }
        if (arg2.isAST(S.Distributed, 3)) {
          IExpr x = arg2.first();
          IExpr distribution = arg2.second();
          if (xExpr.isAST(S.Boole, 2)) {
            // NExpectation(Boole(pred), x \[Distributed] dist) == NProbability(pred, ...)
            return F.binaryAST2(S.NProbability, xExpr.first(), arg2);
          }
          int samples = monteCarloSamples(options);
          if (samples > 0) {
            IExpr result = monteCarloExpectation(xExpr, x, distribution, samples, engine);
            if (result.isPresent()) {
              return result;
            }
          }
          if (LearnedDistribution.isTable(distribution)) {
            return LearnedDistribution.expectation((IAST) distribution, xExpr, x, engine)
                .ifPresent(engine::evalN);
          }
          if (TransformedDistributionMoments.isTransformed(distribution)) {
            return TransformedDistributionMoments.expectationOf(S.NExpectation, xExpr, x,
                distribution);
          }
          if (distribution.isAST(S.ProbabilityDistribution)
              || distribution.isAST(S.CensoredDistribution)) {
            // numericize the symbolic expectation of the derived distribution: its plain PDF is
            // not limited to the distribution domain, so the generic integration is not usable
            IExpr temp = evaluateNonNumeric(F.Expectation(xExpr, arg2), engine);
            if (temp.isFree(S.Expectation, true) && temp.isNumericFunction(true)) {
              return engine.evalN(temp);
            }
            return F.NIL;
          }
          if (distribution.isList()) {
            IAST data = (IAST) distribution;
            // Sum( predicate , data ) / data.argSize()
            IASTAppendable sum = F.PlusAlloc(data.size());
            INumber sumValue = F.C0;
            sum.append(sumValue);
            for (int i = 1; i < data.size(); i++) {
              IExpr summand = engine.evaluate(F.subst(xExpr, x, data.get(i)));
              if (summand.isNumber()) {
                sumValue = sumValue.plus((INumber) summand);
              } else {
                sum.append(summand);
              }
            }
            sum.set(1, sumValue);
            return engine.evalN(sum.divide(F.ZZ(data.argSize())));
          } else if (distribution.isContinuousDistribution()) {
            IExpr result = nExpectationContinuous(xExpr, x, distribution, engine);
            if (result.isPresent()) {
              return result;
            }
          } else if (distribution.isDiscreteDistribution()) {
            IExpr result = nExpectationDiscrete(xExpr, x, distribution, engine);
            if (result.isPresent()) {
              return result;
            }
          } else {
            IExpr result = StatisticsDerivedDistributions.MixtureDistribution
                .mixedExpectation(S.NExpectation, distribution, xExpr, x, engine);
            if (result.isPresent()) {
              return engine.evalN(result);
            }
          }
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return Errors.printMessage(S.NExpectation, rex, engine);
      }
      return F.NIL;
    }

    /**
     * Numeric expectation for a continuous distribution: <code>NIntegrate(expr*pdf)</code>. A
     * single <code>Boole</code> factor restricts the integration region; a piecewise density
     * restricts the integration to the branch validity intervals - this avoids integrating a
     * discontinuous integrand over an infinite interval.
     */
    // CPD-OFF piecewise sum and integral share only the branch walk
    private static @AllowNIL IExpr nExpectationContinuous(IExpr xExpr, IExpr x, IExpr distribution,
        EvalEngine engine) {
      IExpr pdf = S.PDF.ofNIL(engine, distribution, x);
      if (pdf.isNIL()) {
        return F.NIL;
      }
      IExpr[] extracted = extractBooleFactor(xExpr, x);
      IExpr remainder = extracted[0];
      IAST booleRegion = (IAST) extracted[1];
      if (pdf.isFree(S.Piecewise)) {
        if (booleRegion.isPresent()) {
        // CPD-ON
          IExpr result =
              integrateOverRegion(F.Times(remainder, pdf), x, booleRegion, S.NIntegrate, engine);
          if (result.isPresent()) {
            return result;
          }
        } else {
          IExpr full = engine
              .evaluate(F.NIntegrate(F.Times(xExpr, pdf), F.list(x, F.CNInfinity, F.CInfinity)));
          if (full.isFree(S.NIntegrate, true)) {
            return full;
          }
          IExpr result = integrateOverEffectiveSupport(xExpr, x, distribution, pdf, engine);
          if (result.isPresent()) {
            return result;
          }
        }
        return F.NIntegrate(F.Times(xExpr, pdf), F.list(x, F.CNInfinity, F.CInfinity));
      }
      IExpr result =
          integrateProductOverPiecewise(remainder, pdf, x, booleRegion, S.NIntegrate, engine);
      if (result.isPresent()) {
        return result;
      }
      if (booleRegion.isNIL()) {
        result = integrateOverEffectiveSupport(xExpr, x, distribution, pdf, engine);
        if (result.isPresent()) {
          return result;
        }
      }
      return F.NIntegrate(F.Times(xExpr, pdf), F.list(x, F.CNInfinity, F.CInfinity));
    }

    /**
     * Integrate <code>expr*pdf</code> over the interval which carries the probability mass of the
     * distribution instead of over its full - possibly infinite - support.
     *
     * <p>
     * An infinite integration bound forces the quadrature to sample the far tail of the density,
     * where the density is numerically <code>0</code> but its evaluation can overflow. Replacing
     * the bounds by the {@code EFFECTIVE_SUPPORT_TAIL} and
     * <code>1-{@code EFFECTIVE_SUPPORT_TAIL}</code> quantiles avoids that. This is only used as a
     * fallback after the quadrature over the full support didn't return a number.
     *
     * @return {@link F#NIL} if the quantiles are not finite real numbers or the quadrature still
     *         doesn't return a number
     */
    private static @AllowNIL IExpr integrateOverEffectiveSupport(IExpr xExpr, IExpr x, IExpr distribution,
        IExpr pdf, EvalEngine engine) {
      IExpr min = numericQuantile(distribution, F.num(EFFECTIVE_SUPPORT_TAIL), engine);
      IExpr max = numericQuantile(distribution, F.num(1.0 - EFFECTIVE_SUPPORT_TAIL), engine);
      if (min.isNIL() || max.isNIL() || !engine.evalGreater(max, min)) {
        return F.NIL;
      }
      IExpr result = engine.evaluate(F.NIntegrate(F.Times(xExpr, pdf), F.list(x, min, max)));
      return result.isFree(S.NIntegrate, true) ? result : F.NIL;
    }

    /**
     * @return the numeric <code>InverseCDF(distribution, probability)</code> or {@link F#NIL} if it
     *         is not a finite real number
     */
    private static @AllowNIL IExpr numericQuantile(IExpr distribution, IExpr probability, EvalEngine engine) {
      IExpr quantile = S.InverseCDF.ofNIL(engine, distribution, probability);
      if (quantile.isNIL()) {
        return F.NIL;
      }
      quantile = engine.evalN(quantile);
      double value = quantile.evalfNaN();
      return Double.isFinite(value) ? F.num(value) : F.NIL;
    }

    /**
     * Numeric expectation for a discrete distribution. If the distribution maps onto a hipparchus
     * implementation, the sum runs over the quantile window with overflow safe probabilities and an
     * adaptively extended tail; otherwise a bounded support is enumerated or the computation falls
     * back to {@link NSum}.
     */
    private static @AllowNIL IExpr nExpectationDiscrete(IExpr xExpr, IExpr x, IExpr distribution,
        EvalEngine engine) {
      IDiscreteDistribution dist = getDiscreteDistribution(distribution);
      long supportLo = DistributionRegion.supportLowerBound(dist, distribution);
      long supportHi = DistributionRegion.supportUpperBound(dist, distribution);
      IExpr remainder = xExpr;
      long[] restriction = null;
      IExpr[] extracted = extractBooleFactor(xExpr, x);
      if (extracted[1].isPresent()) {
        long[] windows = DistributionRegion.integerWindows((IAST) extracted[1], engine);
        if (windows != null) {
          remainder = extracted[0];
          restriction = DistributionRegion.clampWindows(windows, supportLo, supportHi);
        }
      }
      IntegerDistribution hipparchus = DistributionRegion.hipparchusDiscrete(distribution);
      if (hipparchus != null && x.isSymbol()) {
        DoubleUnaryOperator function = DistributionRegion.compile(remainder, x, engine);
        if (function != null) {
          double result;
          if (restriction == null) {
            result =
                DistributionRegion.expectationNumeric(hipparchus, function, supportLo, supportHi);
          } else {
            long[] windows = DistributionRegion.clampWindows(restriction, Integer.MIN_VALUE + 2L,
                Integer.MAX_VALUE - 2L);
            long[] quantile = DistributionRegion.quantileWindow(hipparchus);
            if (quantile != null) {
              // avoid enumerating huge index ranges where the probability mass vanishes
              windows = DistributionRegion.clampWindows(windows, quantile[0] - 1, quantile[1] + 1);
            }
            result = DistributionRegion.kahanSum(
                j -> function.applyAsDouble(j) * hipparchus.probability((int) j), null, windows);
          }
          if (!Double.isNaN(result)) {
            return F.num(result);
          }
        }
      }
      IExpr pdf = S.PDF.ofNIL(engine, distribution, x);
      if (pdf.isNIL()) {
        return F.NIL;
      }
      if (x.isSymbol() && supportLo != Long.MIN_VALUE && supportHi != Long.MAX_VALUE) {
        long[] windows = restriction != null ? restriction : new long[] {supportLo, supportHi};
        if (DistributionRegion
            .countWindows(windows) <= DistributionRegion.NUMERIC_ENUMERATION_LIMIT) {
          DoubleUnaryOperator term = DistributionRegion.compile(F.Times(remainder, pdf), x, engine);
          if (term != null) {
            double result = DistributionRegion.kahanSum(term, null, windows);
            if (!Double.isNaN(result)) {
              return F.num(result);
            }
          }
        }
      }
      IExpr lower = supportLo == Long.MIN_VALUE ? F.CNInfinity : F.ZZ(supportLo);
      IExpr upper = supportHi == Long.MAX_VALUE ? F.CInfinity : F.ZZ(supportHi);
      return NSum.nsum(F.Times(xExpr, pdf), x, lower, upper);
    }

  }

  // CPD-OFF piecewise sum and integral share only the branch walk
  private static class NProbability extends AbstractDistributionQuery {

    @Override
    protected @AllowNIL IExpr query(final IAST ast, final int argSize,
        final IExpr[] options, final EvalEngine engine) {
      if (argSize != 2) {
        return F.NIL;
      }
      try {
        IExpr predicate = ast.arg1();
        IExpr arg2 = ast.arg2();
        if (arg2.isList() && !isDistributedList(arg2)) {
          if (predicate.isFunction()) {
            IAST data = (IAST) arg2;
            return engine.evalN(dataProbability(data, e -> engine.evalTrue(predicate, e)));
            // CPD-ON
          }
          return F.NIL;
        }
        if (isDistributedList(arg2)) {
          // independent random variables: compute symbolically and numericize
          IExpr temp = evaluateNonNumeric(F.Probability(predicate, arg2), engine);
          if (temp.isFree(S.Probability, true)) {
            return engine.evalN(temp);
          }
          return F.NIL;
        }
        if (arg2.isAST(S.Distributed, 3)) {
          IExpr x = arg2.first();
          IExpr distribution = arg2.second();
          if (predicate.isTrue()) {
            return F.CD1;
          }
          if (predicate.isFalse()) {
            return F.CD0;
          }
          if (predicate.isAST(S.Conditioned, 3)) {
            // P(a | b) == P(a && b)/P(b)
            IExpr joint = engine.evaluate(
                F.binaryAST2(S.NProbability, F.And(predicate.first(), predicate.second()), arg2));
            IExpr condition =
                engine.evaluate(F.binaryAST2(S.NProbability, predicate.second(), arg2));
            if (joint.isNumber() && condition.isNumber() && !condition.isZero()) {
              return F.Divide(joint, condition);
            }
            return F.NIL;
          }
          if (distribution.isList()) {
            IAST data = (IAST) distribution;
            return engine
                .evalN(dataProbability(data, e -> engine.evalTrue(F.subst(predicate, x, e))));
          }
          int samples = monteCarloSamples(options);
          if (samples > 0) {
            IExpr result = monteCarloProbability(predicate, x, distribution, samples, engine);
            if (result.isPresent()) {
              return result;
            }
          }
          if (LearnedDistribution.isTable(distribution)) {
            return LearnedDistribution.probability((IAST) distribution, predicate, x, engine);
          }
          IAST region = DistributionRegion.regionFromPredicate(predicate, x);
          if (region.isNIL()) {
            // Reduce may solve nonlinear predicates; the result is verified by sampling
            region = DistributionRegion.regionFromPredicateViaReduce(predicate, x, engine);
          }
          if (distribution.isDiscreteDistribution()) {
            IExpr result = nProbabilityDiscrete(predicate, x, distribution, region, engine);
            if (result.isPresent()) {
              return result;
            }
          } else if (distribution.isContinuousDistribution()) {
            IExpr result = nProbabilityContinuous(predicate, x, distribution, region, engine);
            if (result.isPresent()) {
              return result;
            }
          } else if (region.isPresent()) {
            return DistributionRegion.probabilityMixed(distribution, region, true, engine);
          }
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return Errors.printMessage(S.NProbability, rex, engine);
      }
      return F.NIL;
    }

    /**
     * Machine probability for a continuous distribution: numeric CDF differences over the region
     * pieces, numeric integration of the density over the pieces as first fallback and the
     * <code>Boole</code> integrand over the whole real axis as last resort.
     */
    private static @AllowNIL IExpr nProbabilityContinuous(IExpr predicate, IExpr x, IExpr distribution,
        IAST region, EvalEngine engine) {
      if (region.isPresent()) {
        double result =
            DistributionRegion.probabilityNumericContinuous(distribution, region, engine);
        if (!Double.isNaN(result)) {
          return F.num(Math.min(1.0, Math.max(0.0, result)));
        }
        IExpr pdf = S.PDF.ofNIL(engine, distribution, x);
        if (pdf.isPresent()) {
          IExpr integrated = integrateOverRegion(pdf, x, region, S.NIntegrate, engine);
          if (integrated.isPresent()) {
            return integrated;
          }
        }
      }
      IExpr pdf = S.PDF.ofNIL(engine, distribution, x);
      if (pdf.isPresent()) {
        IExpr result = engine.evaluate(
            F.NIntegrate(F.Times(F.Boole(predicate), pdf), F.List(x, F.CNInfinity, F.CInfinity)));
        // a predicate with a parameter can't be integrated numerically
        return result.isFree(S.NIntegrate, true) ? result : F.NIL;
      }
      return F.NIL;
    }

    /**
     * Machine probability for a discrete distribution: cumulative probability differences of the
     * hipparchus implementation over the integer windows, numeric CDF differences as first
     * fallback, then predicate filtered summation over the quantile window and finally
     * <code>NSum</code> over the support.
     */
    private static @AllowNIL IExpr nProbabilityDiscrete(IExpr predicate, IExpr x, IExpr distribution,
        IAST region, EvalEngine engine) {
      IDiscreteDistribution dist = getDiscreteDistribution(distribution);
      long supportLo = DistributionRegion.supportLowerBound(dist, distribution);
      long supportHi = DistributionRegion.supportUpperBound(dist, distribution);
      IntegerDistribution hipparchus = DistributionRegion.hipparchusDiscrete(distribution);
      if (region.isPresent()) {
        long[] windows = DistributionRegion.integerWindows(region, engine);
        if (windows != null) {
          windows = DistributionRegion.clampWindows(windows, supportLo, supportHi);
          if (windows.length == 0) {
            return F.CD0;
          }
          if (hipparchus != null) {
            double result = DistributionRegion.windowsProbability(hipparchus, windows);
            if (!Double.isNaN(result)) {
              return F.num(result);
            }
          }
          double result =
              DistributionRegion.probabilityNumericDiscrete(distribution, windows, engine);
          if (!Double.isNaN(result)) {
            return F.num(Math.min(1.0, Math.max(0.0, result)));
          }
          IExpr pdf = S.PDF.ofNIL(engine, distribution, x);
          if (pdf.isPresent() && x.isSymbol()) {
            DoubleUnaryOperator term = DistributionRegion.compile(pdf, x, engine);
            if (term != null) {
              double sum = DistributionRegion.kahanSum(term, null, windows);
              if (!Double.isNaN(sum)) {
                return F.num(Math.min(1.0, Math.max(0.0, sum)));
              }
            }
          }
        }
      }
      // arbitrary predicate: enumerate the quantile window and filter with the predicate
      if (hipparchus != null && x.isSymbol()) {
        long[] window = DistributionRegion.quantileWindow(hipparchus);
        if (window != null) {
          long[] windows = DistributionRegion.clampWindows(new long[] {window[0], window[1]},
              supportLo, supportHi);
          boolean[] undecidable = new boolean[] {false};
          LongPredicate filter = j -> {
            IExpr truth = DistributionRegion.definiteTruthValue(predicate, x, j, engine);
            if (truth.isNIL()) {
              undecidable[0] = true;
              return false;
            }
            return truth.isTrue();
          };
          double result =
              DistributionRegion.kahanSum(j -> hipparchus.probability((int) j), filter, windows);
          if (!undecidable[0] && !Double.isNaN(result)) {
            return F.num(Math.min(1.0, Math.max(0.0, result)));
          }
        }
      }
      IExpr pdf = S.PDF.ofNIL(engine, distribution, x);
      if (pdf.isPresent() && predicate.isNumericFunction(x)) {
        IExpr lower = supportLo == Long.MIN_VALUE ? F.CNInfinity : F.ZZ(supportLo);
        IExpr upper = supportHi == Long.MAX_VALUE ? F.CInfinity : F.ZZ(supportHi);
        return engine.evaluate(F.NSum(F.Times(F.Boole(predicate), pdf), F.List(x, lower, upper)));
      }
      return F.NIL;
    }

  }


  private static final class InterquartileRange extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = normalizeData(ast.arg1());
      if (isQuantityVector(arg1)) {
        // a message from here is the whole answer; do not fall through to the gate as well
        return quantityStatistic(ast.setAtCopy(1, arg1), engine);
      }
      // InterquartileRange(data, {{a,b},{c,d}}) uses that parameterization for both quartiles
      IExpr parameter = ast.isAST2() ? ast.arg2() : F.NIL;

      if (arg1.isAST(S.WeightedData, 3) && arg1.first().isList() && arg1.second().isList()) {
        // the empirical distribution, not the data list - see Median#weightedQuartile
        IExpr lower = Median.weightedQuantile((IAST) arg1, F.C1D4, engine);
        IExpr upper = Median.weightedQuantile((IAST) arg1, F.C3D4, engine);
        return lower.isPresent() && upper.isPresent() ? F.Subtract(upper, lower) : F.NIL;
      }

      final IntList dimensions =
          LinearAlgebraUtil.dimensions(arg1, S.List, Integer.MAX_VALUE, false);
      if (dimensions.size() >= 2) {
        // columnwise, like every other head in this family. This has to come before the vector
        // branch below: the quartiles of a 3-column matrix are themselves a 3-list, which that
        // branch would otherwise read as one vector's {q1,q2,q3}.
        return columnwise(ast, arg1, dimensions);
      }
      if (dimensions.size() == 1) {
        IExpr resultQuartiles = parameter.isNIL() //
            ? engine.evaluate(F.Quartiles(arg1))
            : engine.evaluate(F.binaryAST2(S.Quartiles, arg1, parameter));
        if (resultQuartiles.isList3()) {
          return F.Subtract(resultQuartiles.getAt(3), resultQuartiles.getAt(1));
        }
        return F.NIL;
      }
      if (arg1.isDistribution() && parameter.isNIL()) {
        return F.Subtract(F.Quantile(arg1, F.C3D4), F.Quantile(arg1, F.C1D4));
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      super.setUp(newSymbol);
    }
  }


  /**
   *
   *
   * <pre>
   * <code>KolmogorovSmirnovTest(data)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * Computes the <code>p-value</code>, or <i>observed significance level</i>, of a one-sample
   * <a href="http://en.wikipedia.org/wiki/Kolmogorov-Smirnov_test">Wikipedia:Kolmogorov-Smirnov
   * test</a> evaluating the null hypothesis that <code>data</code> conforms to the <code>
   * NormalDistribution()</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>KolmogorovSmirnovTest(data, distribution)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * Computes the <code>p-value</code>, or <i>observed significance level</i>, of a one-sample
   * <a href="http://en.wikipedia.org/wiki/Kolmogorov-Smirnov_test">Wikipedia:Kolmogorov-Smirnov
   * test</a> evaluating the null hypothesis that <code>data</code> conforms to the (continuous)
   * <code>distribution</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>KolmogorovSmirnovTest(data, distribution, &quot;TestData&quot;)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * Computes the <code>test statistic</code> and the <code>p-value</code>, or <i>observed
   * significance level</i>, of a one-sample
   * <a href="http://en.wikipedia.org/wiki/Kolmogorov-Smirnov_test">Wikipedia:Kolmogorov-Smirnov
   * test</a> evaluating the null hypothesis that <code>data</code> conforms to the (continuous)
   * <code>distribution</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; data = { 0.53236606, -1.36750258, -1.47239199, -0.12517888, -1.24040594, 1.90357309,
   *             -0.54429527, 2.22084140, -1.17209146, -0.68824211, -1.75068914, 0.48505896,
   *             2.75342248, -0.90675303, -1.05971929, 0.49922388, -1.23214498, 0.79284888,
   *             0.85309580, 0.17903487, 0.39894754, -0.52744720, 0.08516943, -1.93817962,
   *             0.25042913, -0.56311389, -1.08608388, 0.11912253, 2.87961007, -0.72674865,
   *             1.11510699, 0.39970074, 0.50060532, -0.82531807, 0.14715616, -0.96133601,
   *             -0.95699473, -0.71471097, -0.50443258, 0.31690224, 0.04325009, 0.85316056,
   *             0.83602606, 1.46678847, 0.46891827, 0.69968175, 0.97864326, 0.66985742, -0.20922486, -0.15265994}
   *
   * &gt;&gt; KolmogorovSmirnovTest(data)
   * 0.744855
   *
   * &gt;&gt; KolmogorovSmirnovTest(data, NormalDistribution(), &quot;TestData&quot;)
   * {0.0930213,0.744855}
   * </code>
   * </pre>
   */
  private static final class KolmogorovSmirnovTest extends AbstractFunctionEvaluator {

    /** The supported properties of the test. */
    private static final String[] PROPERTIES = {"PValue", "TestData", "TestStatistic"};

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        if (ast.isAST1()) {
          // KolmogorovSmirnovTest(data1)
          double[] data1 = ast.arg1().toDoubleVector();
          if (data1 != null && data1.length > 0) {
            org.hipparchus.stat.inference.KolmogorovSmirnovTest test =
                new org.hipparchus.stat.inference.KolmogorovSmirnovTest();
            double d = test.kolmogorovSmirnovTest(
                new org.hipparchus.distribution.continuous.NormalDistribution(), data1, false);
            return F.num(d);
          }
        } else if (ast.size() == 3 || ast.size() == 4) {
          IExpr properties = ast.size() == 4 ? ast.arg3() : F.stringx("PValue");
          if (!isPropertySpecification(properties)) {
            return F.NIL;
          }
          int len1 = ast.arg1().isVector();
          if (len1 > 0) {
            double[] data1 = ast.arg1().toDoubleVector();
            if (data1 != null) {
              int len2 = ast.arg2().isVector();
              if (len2 > 0) {
                double[] data2 = ast.arg2().toDoubleVector();
                if (data2 == null) {
                  return F.NIL;
                }
                // KolmogorovSmirnovTest(data1, data2)
                IExpr statistic = twoSampleStatistic(data1, data2,
                    ast.arg1().normal(false).isFree(x -> x.isInexactNumber(), false)
                        && ast.arg2().normal(false).isFree(x -> x.isInexactNumber(), false));
                double p = twoSamplePValue(data1, data2);
                return properties(properties, statistic, F.num(p));
              }
              // KolmogorovSmirnovTest(data1, dist): the data are read through the CDF of the
              // distribution with its parameters - IDistribution.dist() is the distribution with
              // default parameters, so NormalDistribution(5, 1/5) was tested as
              // NormalDistribution()
              double[] u = org.matheclipse.core.reflection.system.DistributionFitTest
                  .cdfValues(data1, ast.arg2(), engine);
              if (u != null) {
                double[] result =
                    org.matheclipse.core.reflection.system.DistributionFitTest.kolmogorovSmirnov(u);
                return properties(properties, F.num(result[0]), F.num(result[1]));
              }
            }
          }
        }
      } catch (MathRuntimeException mrex) {
        return Errors.printMessage(S.KolmogorovSmirnovTest, mrex, engine);
      }
      return F.NIL;
    }

    /** A property name or a list of property names. */
    private static boolean isPropertySpecification(IExpr properties) {
      if (properties.isList()) {
        return ((IAST) properties).forAll(p -> p.isString()
            && Arrays.asList(PROPERTIES).contains(p.toString()));
      }
      return properties.isString() && Arrays.asList(PROPERTIES).contains(properties.toString());
    }

    /** The value of a property name or the list of the values of a list of property names. */
    private static IExpr properties(IExpr properties, IExpr statistic, IExpr pValue) {
      if (properties.isList()) {
        return ((IAST) properties).map(p -> properties(p, statistic, pValue));
      }
      switch (properties.toString()) {
        case "TestStatistic":
          return statistic;
        case "TestData":
          return F.list(statistic, pValue);
        default:
          return pValue;
      }
    }

    /**
     * The sorted pooled sample: the values in <code>[0]</code> and <code>1</code> in
     * <code>[1]</code> for the elements of the first sample.
     */
    private static double[][] pooled(double[] data1, double[] data2) {
      int n = data1.length;
      int total = n + data2.length;
      Integer[] index = new Integer[total];
      for (int i = 0; i < total; i++) {
        index[i] = i;
      }
      Arrays.sort(index, Comparator
          .comparingDouble(i -> i < n ? data1[i] : data2[i - n]));
      double[][] result = new double[2][total];
      for (int k = 0; k < total; k++) {
        int i = index[k];
        result[0][k] = i < n ? data1[i] : data2[i - n];
        result[1][k] = i < n ? 1.0 : 0.0;
      }
      return result;
    }

    /**
     * <code>n*m</code> times the two sample statistic, the largest distance of the empirical
     * distribution functions, measured after each group of equal values.
     */
    private static long scaledStatistic(double[] data1, double[] data2) {
      double[][] pooled = pooled(data1, data2);
      int n = data1.length;
      int m = data2.length;
      long i = 0;
      long j = 0;
      long max = 0;
      for (int k = 0; k < pooled[0].length; k++) {
        if (pooled[1][k] > 0.0) {
          i++;
        } else {
          j++;
        }
        if (k + 1 == pooled[0].length || pooled[0][k + 1] != pooled[0][k]) {
          max = Math.max(max, Math.abs(i * m - j * n));
        }
      }
      return max;
    }

    private static IExpr twoSampleStatistic(double[] data1, double[] data2, boolean exact) {
      long scaled = scaledStatistic(data1, data2);
      long nm = (long) data1.length * data2.length;
      return exact ? F.QQ(scaled, nm) : F.num((double) scaled / nm);
    }

    /**
     * The probability that the statistic of a random split of the pooled sample into two samples
     * of the given sizes is at least the observed one. Equal values stay in one group, so ties are
     * handled exactly. Large samples use the asymptotic distribution.
     */
    private static double twoSamplePValue(double[] data1, double[] data2) {
      int n = data1.length;
      int m = data2.length;
      int total = n + m;
      if ((long) total * n > 20_000_000L) {
        return new org.hipparchus.stat.inference.KolmogorovSmirnovTest()
            .kolmogorovSmirnovTest(data1, data2, false);
      }
      long observed = scaledStatistic(data1, data2);
      if (observed == 0) {
        return 1.0;
      }
      double[] values = pooled(data1, data2)[0];
      // probability[i]: the first k pooled values hold i values of the first sample and the
      // statistic stayed below the observed one
      double[] probability = new double[n + 1];
      probability[0] = 1.0;
      double reached = 0.0;
      EvalEngine engine = EvalEngine.get();
      for (int k = 0; k < total; k++) {
        if ((k & 0xFF) == 0) {
          engine.checkTimeLimit();
        }
        int remaining = total - k;
        for (int i = Math.min(k, n); i >= 0; i--) {
          double p = probability[i];
          if (p != 0.0) {
            double first = (double) (n - i) / remaining;
            probability[i] = p * (1.0 - first);
            if (i < n) {
              probability[i + 1] += p * first;
            }
          }
        }
        if (k + 1 == total || values[k + 1] != values[k]) {
          long count = k + 1;
          for (int i = 0; i <= Math.min(count, n); i++) {
            long j = count - i;
            if (j <= m && probability[i] != 0.0 && Math.abs(i * (long) m - j * n) >= observed) {
              reached += probability[i];
              probability[i] = 0.0;
            }
          }
        }
      }
      return Math.min(1.0, reached);
    }
  }


  /**
   *
   *
   * <pre>
   * Kurtosis(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the Pearson measure of kurtosis for <code>list</code> (a measure of existing outliers).
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Kurtosis({1.1, 1.2, 1.4, 2.1, 2.4})
   * 1.42098
   * </pre>
   */
  private static final class Kurtosis extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isAST()) {
        if (arg1.isList()) {
          IAST list = (IAST) arg1;
          if (list.argSize() < 2) {
            // The argument `1` should have at least `2` elements.
            return Errors.printMessage(ast.topHead(), "shlen", F.List(list, F.stringx("two")), engine);
          }
          IAST scaledList = squareSafeVector(list);
          if (scaledList != null) {
            // the kurtosis doesn't depend on the scale of the data
            return F.unaryAST1(S.Kurtosis, scaledList);
          }
          IExpr centralMoment = engine.evaluate(F.CentralMoment(list, 2));
          if (isVanishingVariance(list, centralMoment, engine)) {
            return S.Indeterminate;
          }
          // TODO
          // if (engine.isNumericMode() || list.isNumericArgument(true)) {
          // double[] doubleVector = list.toDoubleVector();
          // if (doubleVector != null) {
          // DescriptiveStatistics descriptiveStatistics =
          // new org.hipparchus.stat.descriptive.DescriptiveStatistics(doubleVector);
          // return F.num(descriptiveStatistics.getKurtosis());
          // }
          // }
          return F.Divide(F.CentralMoment(list, 4), F.Power(centralMoment, F.C2));
        }

        IAST dist = (IAST) arg1;
        if (TransformedDistributionMoments.isTransformed(dist)) {
          return standardizedMoment(dist, 4, engine);
        }
        if (hasInvalidParameters(dist, engine)) {
          return F.NIL;
        }
        if (dist.isAST(S.DataDistribution)) {
          return StatisticsDerivedDistributions.DataDistribution.kurtosis(dist);
        }
        if (dist.head().isSymbol()) {
          ISymbol head = (ISymbol) dist.head();
          if (dist.head().isSymbol()) {
            if (head instanceof IBuiltInSymbol) {
              IEvaluator evaluator = ((IBuiltInSymbol) head).getEvaluator();
              if (evaluator instanceof ICentralMoment) {
                ICentralMoment centralMoment = (ICentralMoment) evaluator;
                dist = centralMoment.checkParameters(dist);
                if (dist.isPresent()) {
                  IExpr result = centralMoment.kurtosis(dist, engine);
                  if (result.isPresent()) {
                    return result;
                  }
                  return StandardizedMoments.kurtosis(dist);
                }
                return F.NIL;
              }
              if (evaluator instanceof IDistribution) {
                dist = ((IDistribution) evaluator).checkParameters(dist);
                return dist.isPresent() ? StandardizedMoments.kurtosis(dist) : F.NIL;
              }
            }
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  /** <code>WeightedData(data, weights)</code> with two lists. */
  private static boolean isWeightedDataOfLists(IExpr arg) {
    return arg.isAST(S.WeightedData, 3) && arg.first().isList() && arg.second().isList();
  }

  /**
   * The data and the weights of <code>WeightedData(data, weights)</code>, two lists of the same
   * length with at least one element.
   *
   * @return <code>null</code> if the lists differ in length (with the message
   *         <code>WeightedData::wtmsg</code>) or are empty
   */
  private static IAST[] weightedDataLists(IExpr weightedData, EvalEngine engine) {
    final IAST data = (IAST) weightedData.first();
    final IAST weights = (IAST) weightedData.second();
    if (data.argSize() != weights.argSize()) {
      // The argument `1` is not a valid weight specification.
      Errors.printMessage(S.WeightedData, "wtmsg", F.list(weights), engine);
      return null;
    }
    return data.argSize() > 0 ? new IAST[] {data, weights} : null;
  }

  /** The weighted mean <code>Total(w*x)/Total(w)</code>; the data points may be vectors. */
  private static IExpr weightedMean(IAST data, IAST weights) {
    IASTAppendable sum = F.PlusAlloc(data.argSize());
    data.forEach((x, i) -> sum.append(F.Times(weights.get(i), x)));
    return F.Divide(sum, weights.apply(S.Plus));
  }

  /**
   * The weighted variance <code>Total(w*(x-m)^2)/Total(w)</code> with the weighted mean
   * <code>m</code>. It doesn't change if all weights are multiplied by the same factor; a
   * deviation which is a complex number counts with its absolute value.
   *
   * @return {@link F#NIL} for fewer than two data points
   */
  private static @AllowNIL IExpr weightedVariance(IAST data, IAST weights, EvalEngine engine) {
    if (data.argSize() < 2) {
      return F.NIL;
    }
    final IExpr mean = engine.evaluate(weightedMean(data, weights));
    final boolean complex = !data.isFree(x -> x.isNumber() && !x.isReal(), false);
    IASTAppendable sum = F.PlusAlloc(data.argSize());
    data.forEach((x, i) -> {
      IExpr deviation = F.Subtract(x, mean);
      sum.append(F.Times(weights.get(i),
          complex ? F.Times(deviation, F.Conjugate(deviation)) : F.Sqr(deviation)));
    });
    return F.Together(F.Divide(sum, weights.apply(S.Plus)));
  }

  /**
   *
   *
   * <pre>
   * Mean(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the statistical mean of <code>list</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Mean">Wikipedia - Mean</a>
   * </ul>
   *
   * <p>
   * <code>Mean</code> can be applied to the following distributions:
   *
   * <blockquote>
   *
   * <p>
   * <a href="BernoulliDistribution.md">BernoulliDistribution</a>,
   * <a href="BinomialDistribution.md">BinomialDistribution</a>,
   * <a href="DiscreteUniformDistribution.md">DiscreteUniformDistribution</a>,
   * <a href="ErlangDistribution.md">ErlangDistribution</a>,
   * <a href="ExponentialDistribution.md">ExponentialDistribution</a>,
   * <a href="FrechetDistribution.md">FrechetDistribution</a>,
   * <a href="GammaDistribution.md">GammaDistribution</a>,
   * <a href="GeometricDistribution.md">GeometricDistribution</a>,
   * <a href="GumbelDistribution.md">GumbelDistribution</a>,
   * <a href="HypergeometricDistribution.md">HypergeometricDistribution</a>,
   * <a href="LogNormalDistribution.md">LogNormalDistribution</a>,
   * <a href="NakagamiDistribution.md">NakagamiDistribution</a>,
   * <a href="NormalDistribution.md">NormalDistribution</a>,
   * <a href="PoissonDistribution.md">PoissonDistribution</a>,
   * <a href="StudentTDistribution.md">StudentTDistribution</a>,
   * <a href="WeibullDistribution.md">WeibullDistribution</a>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Mean({26, 64, 36})
   * 42
   *
   * &gt;&gt; Mean({1, 1, 2, 3, 5, 8})
   * 10/3
   *
   * &gt;&gt; Mean({a, b})
   * 1/2*(a+b)
   * </pre>
   *
   * <p>
   * The <a href="https://en.wikipedia.org/wiki/Mean">mean</a> of the normal distribution is
   *
   * <pre>
   * &gt;&gt; Mean(NormalDistribution(m, s))
   * m
   * </pre>
   */
  private static final class Mean extends AbstractTrigArg1 {

    @Override
    public boolean evalIsReal(IAST ast) {
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr argument, EvalEngine engine) {
      // the mean of temporal data is the mean of the values of all its paths
      IAST temporalValues = TemporalData.allValues(argument, engine);
      if (temporalValues.isPresent()) {
        return F.Mean(temporalValues);
      }
      // the mean of a dataset is the mean of its rows - see IASTDataset#normalizeDataset
      final IExpr arg1 = IASTDataset.normalizeDataset(argument);
      if (isWeightedDataOfLists(arg1)) {
        final IAST[] weighted = weightedDataLists(arg1, engine);
        return weighted == null ? F.NIL : weightedMean(weighted[0], weighted[1]);
      }
      try {
        if (arg1.isRealVector()) {
          double[] values = arg1.toDoubleVector();
          if (values == null) {
            return F.NIL;
          }
          double mean = StatUtils.mean(values);
          if (Double.isFinite(mean)) {
            return F.num(mean);
          }
          // the sum overflowed: the arithmetic of the expressions continues in arbitrary precision
        }
        if (arg1.isListOrAssociation()) {
          final IAST list = (IAST) arg1;
          if (list.isEmptyList() || (list.isList() && list.exists(x -> x.isList())
              && LinearAlgebraUtil.dimensions(list, S.List, Integer.MAX_VALUE, false)
                  .size() < 2)) {
            // a ragged array like {{1,2},3} has the dimensions of a vector
            // Rectangular array expected at position `1` in `2`.
            return Errors.printMessage(S.Mean, "rectn", F.List(F.C1, F.Mean(list)), engine);
          }
          if (list.arg1().isDateOrTimeObject()) {
            final IExpr meanDate = DateObjectExpr.mean(list);
            if (meanDate.isPresent()) {
              return meanDate;
            }
          }
          return F.Times(list.apply(S.Plus), F.Power(F.ZZ(list.argSize()), F.CN1));
        }

        if (arg1.isDistribution()) {
          if (hasInvalidParameters(arg1, engine)) {
            return F.NIL;
          }
          return getDistribution(arg1).mean((IAST) arg1);
        }
        if (arg1.isAST(S.TransformedDistribution, 3)) {
          return TransformedDistributionMoments.mean(arg1, engine);
        }
        if (RandomVariables.isMixture(arg1)) {
          return RandomVariables.mixtureMean(arg1, engine);
        }
        final IntList dimensions =
            LinearAlgebraUtil.dimensions(arg1, S.List, Integer.MAX_VALUE, false);
        if (arg1.isSparseArray() && dimensions.size() >= 1 && dimensions.getInt(0) > 0) {
          return F.Times(F.QQ(1, dimensions.getInt(0)), F.Total(arg1));
        }
        if (dimensions.size() >= 2) {
          return F.ArrayReduce(S.Mean, arg1, F.C1);
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return Errors.printMessage(S.Mean, rex, engine);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.NOATTRIBUTE);
    }
  }


  /**
   * <code>CentralMoment(dist, r) / Variance(dist)^(r/2)</code> of a transformed distribution: the
   * skewness for <code>r == 3</code> and the kurtosis for <code>r == 4</code>.
   *
   * @return {@link F#NIL} if a moment stays unevaluated
   */
  private static @AllowNIL IExpr standardizedMoment(IExpr transformed, int r, EvalEngine engine) {
    IExpr variance = TransformedDistributionMoments.variance(transformed, engine);
    if (variance.isNIL()) {
      return F.NIL;
    }
    IExpr moment = TransformedDistributionMoments.centralMoment(transformed, F.ZZ(r), engine);
    return moment.isPresent() ? F.Divide(moment, F.Power(variance, F.QQ(r, 2))) : F.NIL;
  }

  /**
   * The {@link IDistribution} evaluator of the built-in head of <code>arg1</code>, or
   * <code>null</code> if <code>arg1</code> is no distribution expression.
   */
  private static IDistribution distributionEvaluator(IExpr arg1) {
    if (!arg1.isAST() || !arg1.head().isBuiltInSymbol()) {
      return null;
    }
    IEvaluator evaluator = ((IBuiltInSymbol) arg1.head()).getEvaluator();
    return evaluator instanceof IDistribution ? (IDistribution) evaluator : null;
  }

  /**
   * Whether the parameters of the distribution <code>dist</code> are known to be invalid, like
   * the scale <code>-1</code> of <code>GumbelDistribution(0,-1)</code>; then a message is printed.
   * The formulas of a distribution have values for such parameters, too.
   */
  private static boolean hasInvalidParameters(IExpr dist, EvalEngine engine) {
    final IDistribution distribution = distributionEvaluator(dist);
    if (distribution == null || dist.argSize() < 1 || !dist.has(x -> x.isNumber(), false)) {
      return false;
    }
    final IExpr assumptions = distribution.parameterAssumptions((IAST) dist);
    if (assumptions.isNIL() || !engine.evaluate(assumptions).isFalse()) {
      return false;
    }
    parameterMessage(distribution, (IAST) dist, assumptions, engine);
    return true;
  }

  /** The position of the covariance matrix in <code>dist</code>, or <code>-1</code>. */
  private static int covariancePosition(IAST dist) {
    if (dist.isAST(S.MultinormalDistribution)) {
      return dist.argSize();
    }
    if (dist.isAST(S.MultivariateTDistribution)) {
      return dist.argSize() - 1;
    }
    return dist.isAST(S.WishartMatrixDistribution, 3) ? 2 : -1;
  }

  /** Print which of the parameters of <code>dist</code> doesn't fulfill the assumptions. */
  private static void parameterMessage(IDistribution distribution, IAST dist, IExpr assumptions,
      EvalEngine engine) {
    final IAST conditions =
        assumptions.isAnd() ? (IAST) assumptions : F.unaryAST1(S.And, assumptions);
    for (IExpr condition : conditions) {
      final int position = condition.isAST2() ? dist.indexOf(condition.first()) : -1;
      if (position <= 0 || !engine.evaluate(condition).isFalse()) {
        continue;
      }
      String message = null;
      if (condition.isAST(S.Greater) && condition.second().isZero()) {
        // Parameter `1` at position `2` in `3` is expected to be positive.
        message = "posprm";
      } else if (condition.isAST(S.GreaterEqual) && condition.second().isZero()) {
        // Parameter `1` at position `2` in `3` is expected to be non-negative.
        message = "nnegprm";
      } else if (condition.isAST(S.Element) && condition.second() == S.Integers) {
        // Parameter `1` at position `2` in `3` is expected to be an integer.
        message = "intprm";
      } else if (condition.isAST(S.Element) && condition.second() == S.Reals) {
        // Parameter `1` at position `2` in `3` is expected to be real.
        message = "realprm";
      }
      if (message != null) {
        Errors.printMessage(dist.topHead(), message,
            F.list(condition.first(), F.ZZ(position), dist), engine);
        return;
      }
    }
    final int covariance = covariancePosition(dist);
    if (covariance > 0) {
      final IExpr matrix = dist.get(covariance);
      if (matrix.isMatrix() == null
          || engine.evalTrue(F.binaryAST2(S.MatrixQ, matrix, S.NumericQ))
              && !engine.evalTrue(F.And(F.SymmetricMatrixQ(matrix),
                  F.unaryAST1(S.PositiveDefiniteMatrixQ, matrix)))) {
        // The value `1` at position `2` in `3` is expected to be a symmetric positive definite
        // matrix
        Errors.printMessage(dist.topHead(), "posdefprm",
            F.list(matrix, F.ZZ(covariance), dist), engine);
        return;
      }
    }
    if (distribution.checkParameters(dist).isPresent()) {
      // The parameters of distribution `1` are not valid. Use DistributionParameterAssumptions to
      // obtain the parameter assumptions.
      Errors.printMessage(dist.topHead(), "bprm", F.list(dist), engine);
    }
  }

  /**
   * <code>DistributionParameterAssumptions(dist)</code> - the conditions the parameters of
   * <code>dist</code> have to fulfill, as <code>m \u2208 Reals &amp;&amp; s &gt; 0</code> for
   * <code>NormalDistribution(m, s)</code>.
   */
  private static final class DistributionParameterAssumptions extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IDistribution distribution = distributionEvaluator(arg1);
      if (distribution == null) {
        return F.NIL;
      }
      IExpr assumptions = distribution.parameterAssumptions((IAST) arg1);
      return assumptions.isPresent() ? engine.evaluate(assumptions) : F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.NOATTRIBUTE);
    }
  }

  /**
   * <code>DistributionParameterQ(dist)</code> - test whether the parameters of <code>dist</code>
   * are consistent.
   *
   * <p>
   * Symbolic parameters are assumed to be valid, so only an explicitly {@link S#False} assumption
   * makes the result {@link S#False}. For an argument which is not a distribution the expression
   * stays unevaluated.
   */
  private static final class DistributionParameterQ extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IDistribution distribution = distributionEvaluator(arg1);
      if (distribution == null) {
        return F.NIL;
      }
      IAST dist = (IAST) arg1;
      IExpr assumptions = distribution.parameterAssumptions(dist);
      if (assumptions.isNIL()) {
        // no assumptions known for this distribution: only the argument count can be checked
        return F.booleSymbol(distribution.checkParameters(dist).isPresent());
      }
      IExpr condition = engine.evaluate(assumptions);
      if (condition.isFalse()) {
        parameterMessage(distribution, dist, assumptions, engine);
        return S.False;
      }
      return S.True;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.NOATTRIBUTE);
    }
  }

  /**
   * <code>FindDistributionParameters(data, dist)</code> - maximum likelihood estimates for the
   * symbolic parameters of <code>dist</code>.
   */
  private static final class FindDistributionParameters extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return org.matheclipse.core.reflection.system.MaximumLikelihood.estimate(ast, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.NOATTRIBUTE);
    }
  }

  /**
   * <code>EstimatedDistribution(data, dist)</code> - <code>dist</code> with the maximum likelihood
   * estimates of its symbolic parameters.
   */
  private static final class EstimatedDistribution extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr rules = org.matheclipse.core.reflection.system.MaximumLikelihood.estimate(ast, engine);
      if (rules.isList()) {
        return F.subst(ast.arg2(), (IAST) rules);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.NOATTRIBUTE);
    }
  }

  /**
   * <code>HazardFunction(dist, x)</code> - the hazard function <code>PDF/SurvivalFunction</code>.
   */
  private static final class HazardFunction extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isAST()) {
        return F.NIL;
      }
      IAST dist = (IAST) ast.arg1();
      if (!dist.isContinuousDistribution() && !IDistribution.isMixed(dist)) {
        return ast.isAST2() ? discreteHazard(ast, dist, ast.arg2(), engine) : F.NIL;
      }
      if (ast.isAST1()) {
        return IPDF.operatorForm(F.HazardFunction(dist, F.Slot1));
      }
      IExpr x = ast.arg2();
      if (x.isList()) {
        return ((IAST) x).mapThread(ast, 2);
      }
      if (dist.isAST(S.ReliabilityDistribution)) {
        IExpr hazard = survivalPieceHazard(dist, x, engine);
        if (hazard.isPresent()) {
          return hazard;
        }
      }
      if (x.isInexactNumber() && x.isReal()) {
        IExpr hazard = underflowHazard(dist, x, engine);
        if (hazard.isPresent()) {
          return hazard;
        }
      }
      IExpr pdf = engine.evaluate(F.PDF(dist, x));
      if (pdf.isAST(S.PDF)) {
        return F.NIL;
      }
      if (pdf.isExactNumber() && pdf.isZero()) {
        // outside of the support, where the survival function may be 0 too
        return x.isInexactNumber() ? F.CD0 : F.C0;
      }
      IExpr survival = engine.evaluate(F.SurvivalFunction(dist, x));
      if (survival.isAST(S.SurvivalFunction)) {
        return F.NIL;
      }
      if (pdf.isAST(S.Piecewise, 3) && survival.isAST(S.Piecewise, 3)) {
        // divide the matching branches instead of dividing the two Piecewise expressions
        IExpr quotient = dividePiecewise((IAST) pdf, (IAST) survival, engine);
        if (quotient.isPresent()) {
          return quotient;
        }
      }
      return F.Divide(pdf, survival);
    }

    /**
     * The hazard of a discrete distribution, the probability of <code>x</code> among the values
     * which are not less than <code>x</code>: <code>PDF(x)/(PDF(x)+SurvivalFunction(x))</code>.
     *
     * @return {@link F#NIL} if a symbolic density isn't given by single points
     */
    private static @AllowNIL IExpr discreteHazard(IAST ast, IAST dist, IExpr x,
        EvalEngine engine) {
      if (x.isString() || x.isDirectedInfinity()) {
        return F.NIL;
      }
      if (x.isList() && !CDF.isMultivariate(dist)) {
        return ((IAST) x).mapThread(ast, 2);
      }
      IExpr pdf = engine.evaluate(F.PDF(dist, x));
      if (!pdf.isFree(S.PDF)) {
        return F.NIL;
      }
      if (pdf.isZero()) {
        return pdf;
      }
      if (dist.isAST(S.DiscreteUniformDistribution, 2) && dist.arg1().isList2()
          && !x.isNumber()) {
        IExpr a = dist.arg1().first();
        IExpr b = dist.arg1().second();
        return F.Piecewise(F.list(F.list(F.Power(F.Plus(F.C1, b, F.Negate(x)), F.CN1),
            F.And(F.LessEqual(a, x), F.LessEqual(x, b)))), F.C0);
      }
      if (x.isNumber()) {
        return hazardAt(pdf, dist, x, engine);
      }
      if (!pdf.isAST(S.Piecewise) || !pdf.first().isList()
          || pdf.argSize() == 2 && !pdf.second().isZero()) {
        return F.NIL;
      }
      IAST branches = (IAST) pdf.first();
      IASTAppendable result = F.ListAlloc(branches.argSize());
      for (IExpr branch : branches) {
        if (!branch.isList2() || !branch.second().isAST(S.Equal, 3)
            || !branch.second().first().equals(x) || !branch.second().second().isNumber()) {
          return F.NIL;
        }
        IExpr hazard = hazardAt(branch.first(), dist, branch.second().second(), engine);
        if (hazard.isNIL()) {
          return F.NIL;
        }
        result.append(F.list(hazard, branch.second()));
      }
      return F.Piecewise(result, F.C0);
    }

    private static @AllowNIL IExpr hazardAt(IExpr pdf, IAST dist, IExpr x, EvalEngine engine) {
      if (CDF.isMultivariate(dist)) {
        return F.NIL;
      }
      IExpr survival = engine.evaluate(F.SurvivalFunction(dist, F.Subtract(x, F.C1)));
      return survival.isFree(S.SurvivalFunction) && x.isNumIntValue()
          ? F.Simplify(F.Divide(pdf, survival))
          : F.NIL;
    }

    /**
     * The hazard at a machine number where the survival function is too small for a machine number:
     * the quotient of the exact values, calculated with more digits, has a usual magnitude.
     *
     * @return {@link F#NIL} if the survival function has a machine value
     */
    private static @AllowNIL IExpr underflowHazard(IAST dist, IExpr x, EvalEngine engine) {
      IExpr survival = engine.evalQuiet(F.SurvivalFunction(dist, x));
      if (!survival.isReal() || ((IReal) survival).doubleValue() > Double.MIN_NORMAL) {
        return F.NIL;
      }
      IExpr exactDist = engine.evalQuiet(F.binaryAST2(S.SetPrecision, dist, F.CInfinity));
      IExpr exactX = engine.evalQuiet(F.binaryAST2(S.SetPrecision, x, F.CInfinity));
      if (!exactDist.isAST() || !exactX.isRational()) {
        return F.NIL;
      }
      IExpr pdf = engine.evalQuiet(F.PDF(exactDist, exactX));
      if (pdf.isExactNumber() && pdf.isZero()) {
        return F.CD0;
      }
      IExpr quotient = engine
          .evalQuiet(F.N(F.Divide(pdf, F.SurvivalFunction(exactDist, exactX)), F.ZZ(20)));
      // a quotient 0 of a positive density is an underflow
      return quotient.isReal() && quotient.isPositive()
          ? F.num(((IReal) quotient).doubleValue())
          : F.NIL;
    }

    /** The time limit of the simplification of a hazard function in milliseconds. */
    private static final long HAZARD_SIMPLIFY_MILLIS = 2000;

    /**
     * The hazard <code>-S'(t)/S(t)</code> on the piece of a survival function
     * <code>Piecewise({{1, before}}, S(t))</code>, and 0 before it. The density of such a system is 0
     * at its breakpoint, but the hazard there is the value of the piece which holds at it.
     *
     * @return {@link F#NIL} if the survival function hasn't this form
     */
    private static @AllowNIL IExpr survivalPieceHazard(IAST dist, IExpr x, EvalEngine engine) {
      ISymbol t = F.Dummy("t");
      IExpr survival = engine.evaluate(F.SurvivalFunction(dist, t));
      if (!survival.isAST(S.Piecewise, 3) || !survival.first().isList1()
          || !survival.first().first().isList2() || !survival.first().first().first().isOne()) {
        return F.NIL;
      }
      IExpr before = survival.first().first().second();
      IExpr s = survival.second();
      IExpr quotient = engine.evaluate(F.Times(F.CN1, F.D(s, t), F.Power(s, F.CN1)));
      // the survival function of a large system has many terms: Simplify only for a while
      IExpr hazard = TimeLimits.callOrNil(engine, () -> engine.evaluate(F.Simplify(quotient)),
          HAZARD_SIMPLIFY_MILLIS).orElse(quotient);
      // -S'/S is continuous at the breakpoint, where its value is the one of the piece
      IExpr from = before.isAST(S.LessEqual, 3) && before.first().equals(t)
          ? F.GreaterEqual(t, before.second())
          : engine.evaluate(F.Not(before));
      IExpr function = F.Piecewise(F.list(F.list(hazard, from)), F.C0);
      return engine.evaluate(F.subst(function, t, x));
    }

    /**
     * Divide two {@link S#Piecewise} expressions which use the same conditions, by dividing the
     * values of the corresponding branches. The survival function may have more branches at the end,
     * if the density is 0 there: the quotient is 0 too.
     */
    private static @AllowNIL IExpr dividePiecewise(IAST pdf, IAST survival, EvalEngine engine) {
      IAST pdfBranches = (IAST) pdf.arg1();
      IAST survivalBranches = (IAST) survival.arg1();
      final boolean zeroRest = pdf.arg2().isZero();
      if (pdfBranches.size() != survivalBranches.size()
          && !(zeroRest && pdfBranches.size() < survivalBranches.size())) {
        return F.NIL;
      }
      IASTAppendable branches = F.ListAlloc(pdfBranches.argSize());
      for (int i = 1; i < pdfBranches.size(); i++) {
        IExpr p = pdfBranches.get(i);
        IExpr s = survivalBranches.get(i);
        if (!p.isList2() || !s.isList2() || !p.second().equals(s.second())) {
          return F.NIL;
        }
        branches.append(F.list(engine.evaluate(F.Divide(p.first(), s.first())), p.second()));
      }
      return F.Piecewise(branches,
          zeroRest ? F.C0 : engine.evaluate(F.Divide(pdf.arg2(), survival.arg2())));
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
   * <code>InverseSurvivalFunction(dist, q)</code> - the <code>(1-q)</code>th quantile of
   * <code>dist</code>.
   */
  private static final class InverseSurvivalFunction extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isAST()) {
        return F.NIL;
      }
      IAST dist = (IAST) ast.arg1();
      if (!dist.isDistribution()) {
        return F.NIL;
      }
      if (ast.isAST1()) {
        return IPDF.operatorForm(F.InverseSurvivalFunction(dist, F.Slot1));
      }
      IExpr q = ast.arg2();
      if (q.isList()) {
        return ((IAST) q).mapThread(ast, 2);
      }
      ICDF evaluator = dist.headInstanceOf(ICDF.class);
      if (evaluator != null) {
        IExpr quantile = evaluator.inverseSurvivalFunction(dist, q, engine);
        if (quantile.isPresent()) {
          return quantile;
        }
      }
      return F.Quantile(dist, F.Subtract(F.C1, q));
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
   * Frame of the deviation statistics: the data is normalized, a quantity vector is delegated, a
   * vector is measured by {@link #vectorDeviation(IAST, IExpr, int, EvalEngine)}, a matrix column
   * by column and a higher rank array by <code>ArrayReduce</code> over the first level.
   */
  private abstract static class AbstractDeviation extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // an Association contributes its values, a Dataset its rows - see #normalizeData
      IExpr arg1 = normalizeData(ast.arg1());
      if (isQuantityVector(arg1)) {
        // a message from here is the whole answer; do not fall through to the gate as well
        return quantityStatistic(ast.setAtCopy(1, arg1), engine);
      }

      final IntList dimensions =
          LinearAlgebraUtil.dimensions(arg1, S.List, Integer.MAX_VALUE, false);
      if (dimensions.size() != 0) {
        switch (dimensions.size()) {
          case 1:
            return vectorDeviation(ast, arg1, dimensions.getInt(0), engine);
          case 2:
            final IExpr head = ast.topHead();
            return arg1.mapMatrixColumns(dimensions.toIntArray(), x -> F.unaryAST1(head, x))
                .normal(false);
          default:
            return F.ArrayReduce(ast.topHead(), arg1, F.C1);
        }
      }
      if (arg1.isNumber()) {
        // Rectangular array expected at position `1` in `2`.
        return Errors.printMessage(ast.topHead(), "rectt", F.list(F.C1, ast), engine);
      }
      return F.NIL;
    }

    /**
     * The deviation of the normalized vector <code>arg1</code> of <code>length</code> elements, or
     * {@link F#NIL}.
     */
    protected abstract IExpr vectorDeviation(IAST ast, IExpr arg1, int length,
        EvalEngine engine);

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.NOATTRIBUTE);
    }
  }

  /**
   * <code>MedianDeviation(list)</code> - the median absolute deviation from the median of the
   * elements in <code>list</code>.
   */
  private static final class MedianDeviation extends AbstractDeviation {

    @Override
    protected @AllowNIL IExpr vectorDeviation(IAST ast, IExpr arg1, int length, EvalEngine engine) {
      arg1 = arg1.normal(false);
      if (arg1.isList()) {
        IAST vector = (IAST) arg1;
        IExpr median = engine.evaluate(F.Median(vector));
        if (median.isAST(S.Median)) {
          return F.NIL;
        }
        return F.Median(vector.map(x -> F.Abs(F.Subtract(x, median)), 1));
      }
      return F.NIL;
    }
  }

  private static final class MeanDeviation extends AbstractDeviation {

    @Override
    protected @AllowNIL IExpr vectorDeviation(IAST ast, IExpr arg1, int length, EvalEngine engine) {
      if (length == 0) {
        // Argument `1` is neither a nonempty vector nor a nonempty matrix.
        return Errors.printMessage(ast.topHead(), "vecmat1", F.list(ast.arg1()), engine);
      }
      if (arg1.isRealVector()) {
        double[] values = arg1.toDoubleVector();
        if (values == null) {
          return F.NIL;
        }
        double dataMean = StatisticsFunctions.mean(values);
        double[] newValues = new double[length];
        for (int i = 0; i < length; i++) {
          newValues[i] = Math.abs(values[i] - dataMean);
        }
        return F.num(StatisticsFunctions.mean(newValues));
      }
      arg1 = arg1.normal(false);
      if (arg1.isList()) {
        IAST vector = (IAST) arg1;
        int size = vector.size();
        IASTAppendable sum = F.PlusAlloc(size);
        final IExpr mean = S.Mean.of(engine, vector.negate());
        vector.forEach(x -> sum.append(F.Abs(F.Plus(x, mean))));
        return F.Times(F.Power(F.ZZ(size - 1), -1), sum);
      }
      return F.NIL;
    }
  }


  /**
   *
   *
   * <pre>
   * Median(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the median of <code>list</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Median">Wikipedia - Median</a>
   * </ul>
   *
   * <p>
   * <code>Median</code> can be applied to the following distributions:
   *
   * <blockquote>
   *
   * <p>
   * <a href="BernoulliDistribution.md">BernoulliDistribution</a>,
   * <a href="BinomialDistribution.md">BinomialDistribution</a>,
   * <a href="DiscreteUniformDistribution.md">DiscreteUniformDistribution</a>,
   * <a href="ErlangDistribution.md">ErlangDistribution</a>,
   * <a href="ExponentialDistribution.md">ExponentialDistribution</a>,
   * <a href="FrechetDistribution.md">FrechetDistribution</a>,
   * <a href="GammaDistribution.md">GammaDistribution</a>,
   * <a href="GeometricDistribution.md">GeometricDistribution</a>,
   * <a href="GumbelDistribution.md">GumbelDistribution</a>,
   * <a href="HypergeometricDistribution.md">HypergeometricDistribution</a>,
   * <a href="LogNormalDistribution.md">LogNormalDistribution</a>,
   * <a href="NakagamiDistribution.md">NakagamiDistribution</a>,
   * <a href="NormalDistribution.md">NormalDistribution</a>,
   * <a href="StudentTDistribution.md">StudentTDistribution</a>,
   * <a href="WeibullDistribution.md">WeibullDistribution</a>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Median({26, 64, 36})
   * 36
   * </pre>
   *
   * <p>
   * For lists with an even number of elements, Median returns the mean of the two middle values:
   *
   * <pre>
   * &gt;&gt; Median({-11, 38, 501, 1183})
   * 539/2
   * </pre>
   *
   * <p>
   * Passing a matrix returns the medians of the respective columns:
   *
   * <pre>
   * &gt;&gt; Median({{100, 1, 10, 50}, {-1, 1, -2, 2}})
   * {99/2,1,4,26}
   *
   * &gt;&gt; Median(LogNormalDistribution(m,s))
   * E^m
   * </pre>
   */
  public static class Median extends AbstractTrigArg1 {

    @Override
    public boolean evalIsReal(IAST ast) {
      return false;
    }

    /**
     * See <a href="https://stackoverflow.com/a/4859279/24819">Get the indices of an array after
     * sorting?</a>
     */
    private static final class ArrayIndexComparator implements Comparator<Integer> {
      protected final IAST ast;
      protected EvalEngine engine;

      public ArrayIndexComparator(IAST ast, EvalEngine engine) {
        this.ast = ast;
        this.engine = engine;
      }

      public Integer[] createIndexArray() {
        return ListFunctions.argumentIndexes(ast);
      }

      @Override
      public int compare(Integer index1, Integer index2) {
        IExpr arg1 = ast.get(index1);
        IExpr arg2 = ast.get(index2);
        if (arg1.isNumericFunction(true) && arg2.isNumericFunction(true)) {
          if (engine.evalGreater(arg1, arg2)) {
            return 1;
          }
          if (engine.evalLess(arg1, arg2)) {
            return -1;
          }
        }
        // fall back for symbolic values
        return arg1.compareTo(arg2);
      }
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr argument, EvalEngine engine) {
      // an Association contributes its values, a Dataset its rows - see #normalizeData
      final IExpr arg1 = normalizeData(argument);
      if (isQuantityVector(arg1)) {
        // a message from here is the whole answer; do not fall through to the gate as well
        return quantityStatistic(F.unaryAST1(S.Median, arg1), engine);
      }
      if (arg1.isRealVector()) {
        double[] values = arg1.toDoubleVector();
        if (values == null || values.length == 0) {
          return F.NIL;
        }
        return F.num(StatisticsFunctions.median(values));
      }
      if (arg1.isAST(S.WeightedData, 3) && arg1.first().isList() && arg1.second().isList()) {
        return weightedQuantile((IAST) arg1, F.C1D2, engine);
      }
      final IntList dimensions =
          LinearAlgebraUtil.dimensions(arg1, S.List, Integer.MAX_VALUE, false);
      if (dimensions.size() > 0) {
        // A rectangular array of real numbers is expected at position `1` in `2`.
        final boolean dates = arg1.isListOrAssociation() && arg1.argSize() > 0
            && ((IAST) arg1).forAll(x -> x.isDateOrTimeObject());
        if ((!dates && !isRealOrQuantityData(arg1))
            || (dimensions.size() == 1 && arg1.isList() && ((IAST) arg1).exists(x -> x.isList()))) {
          // a ragged array like {{1,2},3} has the dimensions of a vector
          return Errors.printMessage(S.Median, "rectn", F.List(F.C1, F.Median(arg1)), engine);
        }
        if (dimensions.size() >= 2) {
          IExpr result = engine.evaluate(F.ArrayReduce(S.Median, arg1, F.C1));
          return result.normal(false);
        }
        if (dimensions.size() == 1) {
          IExpr normal = dates && arg1.isList() ? arg1 : arg1.normal(false);
          if (normal.isList()) {
            IAST list = (IAST) normal;
            if (list.size() > 1) {
              return medianList(list);
            }
          }
        }
      }

      if (TransformedDistributionMoments.isTransformed(arg1)) {
        return TransformedDistributionMoments.median(arg1, engine);
      }
      if (arg1.isDistribution()) {
        if (hasInvalidParameters(arg1, engine)) {
          return F.NIL;
        }
        IExpr median = getDistribution(arg1).median((IAST) arg1);
        if (median.isNIL()) {
          // a distribution without a closed form, like the discrete ones with given parameters
          IExpr quantile = engine.evaluate(F.Quantile(arg1, F.C1D2));
          if (!quantile.isNumber() && arg1.isDiscreteDistribution()) {
            // an exact probability may be undecidable where the machine probability is not
            quantile = engine.evaluate(F.Quantile(arg1, F.num(0.5)));
          }
          if (quantile.isNumber() && (!quantile.isInexactNumber()
              || arg1.has(x -> x.isInexactNumber() && x.isMachineNumber(), false))) {
            // exact parameters or parameters with more digits get no machine number
            return quantile;
          }
          if (arg1.isContinuousDistribution() && quantile.isNumericFunction(true)
              && quantile.isFree(
                  x -> x == S.Quantile || x == S.InverseCDF || x.isInexactNumber(), true)) {
            // the closed form of an exact quantile, not a number which was found numerically
            return quantile;
          }
        }
        return median;
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr medianList(final IAST list) {
      final IAST sortedList = EvalAttributes.copySortLess(list);
      int size = sortedList.size();
      if ((size & 1) == 1 && list.forAll(x -> x.isDateOrTimeObject())) {
        // dates have no sum, but a mean
        return DateObjectExpr.mean(F.list(sortedList.get(size / 2), sortedList.get(size / 2 + 1)));
      }
      if ((size & 0x00000001) == 0x00000001) {
        // odd number of elements
        size = size / 2;
        return F.Times(F.Plus(sortedList.get(size), sortedList.get(size + 1)), F.C1D2);
      }
      return sortedList.get(size / 2);
    }

    /**
     * Evaluate the median value of the weighted data.
     *
     * @param weightedData
     * @param engine
     * @return <code>F.NIL</code> if the input <code>data, weight</code> lists aren't of the same
     *         length.
     */
    /**
     * The <code>q</code>-quantile of a <code>WeightedData</code>: the smallest data point whose
     * cumulative weight fraction reaches <code>q</code>, which is the inverse of the underlying
     * empirical CDF.
     *
     * <p>
     * A <code>WeightedData</code> quantile is NOT the quantile of its data list. Gives
     * <code>Quartiles[WeightedData[{1,2,3,4},{1,1,1,1}]]</code> as <code>{1,2,3}</code>, not the
     * <code>{3/2,5/2,7/2}</code> that the same numbers as a plain list produce, because the
     * parameterization never enters - the empirical distribution does.
     *
     * @param q the quantile, expected to lie in <code>[0,1]</code>
     */
    private static @AllowNIL IExpr weightedQuantile(final IAST weightedData, IExpr q, EvalEngine engine) {
      IAST data = (IAST) weightedData.arg1();
      IAST weights = (IAST) weightedData.arg2();
      final int size = data.size();
      if (size > 1 && size == weights.size()) {
        IASTAppendable[] res = sortWeightedData(data, weights, engine);
        data = res[0];
        weights = res[1];

        if (q.isZero()) {
          // no cumulative fraction is < 0, so the loop below would select nothing; the inverse
          // CDF at 0 is the smallest data point
          return data.arg1();
        }
        IExpr denominator = engine.evaluate(weights.apply(S.Plus));
        IASTAppendable result = F.PlusAlloc(size);
        for (int i = 1; i < size; i++) {
          IASTAppendable rhs = F.PlusAlloc(size);
          for (int j = 1; j <= i; j++) {
            rhs.append(F.Divide(weights.get(j), denominator));
          }
          IExpr lhs = rhs.splice(rhs.argSize());
          // Boole( Inequality(lhs < q <= rhs) );
          IExpr boole = engine.evaluate(F.Boole(F.Inequality(lhs, S.Less, q, S.LessEqual, rhs)));
          if (boole.isOne()) {
            result.append(data.get(i));
          } else if (!boole.isZero()) {
            result.append(F.Times(data.get(i), boole));
          }
        }
        return result;
      }
      return F.NIL;
    }

    /**
     * Sort <code>data</code> (and the associated <code>weights</code>) in order from smallest to
     * greatest.
     *
     * @param data
     * @param weights
     * @param engine the evaluation engine
     * @return the sorted data at offset <code>0</code> and the new associated weights in the same
     *         order at offset <code>1</code>
     */
    private static IASTAppendable[] sortWeightedData(IAST data, IAST weights, EvalEngine engine) {
      final int size = data.size();
      ArrayIndexComparator comparator = new ArrayIndexComparator(data, engine);
      Integer[] indexes = comparator.createIndexArray();
      Arrays.sort(indexes, comparator);
      IASTAppendable newData = data.copyHead(size);
      IASTAppendable newWeights = weights.copyHead(size);
      IASTAppendable[] result = new IASTAppendable[] {newData, newWeights};
      for (int i = 0; i < indexes.length; i++) {
        newData.append(data.get(indexes[i]));
        newWeights.append(weights.get(indexes[i]));
      }
      return result;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.NOATTRIBUTE);
    }
  }


  private static final class PrincipalComponents extends AbstractFunctionOptionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {
      int[] dimension = ast.arg1().isMatrix();
      if (dimension == null) {
        return F.NIL;
      }
      if (dimension[0] == 1) {
        if (dimension[1] == 0) {
          return F.CEmptyList;
        }
        return F.List(F.constantArray(F.CD0, dimension[1]));
      }

      if (dimension[0] < 1 || dimension[1] <= 0) {
        return F.NIL;
      }

      RealMatrix matrix = ast.arg1().toRealMatrix();
      if (matrix == null) {
        return F.NIL;
      }

      PCA pca = null;
      String method = option[0].toString();
      if (method.equals("Covariance")) {
        pca = new PCA(dimension[1]);
      } else if (method.equals("Correlation")) {
        pca = new PCA(dimension[1], true, true);
      } else {
        pca = new PCA(dimension[1]);
      }
      double[][] data = pca.fitAndTransform(matrix.getData());
      return Convert.matrix2List(new Array2DRowRealMatrix(data));
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Method, F.stringx("Covariance"));
    }
  }


  /**
   *
   *
   * <pre>
   * Probability(pure - function, data - set)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the probability of the <code>pure-function</code> for the given <code>data-set
   * </code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Probability">Wikipedia - Probability</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Probability(#^2 + 3*# &lt; 11 &amp;, {-0.21848,1.67503,0.78687,4.9887,7.06587,-1.27856,0.79225,-0.01164,2.48227,-0.07223})
   * 7/10
   *
   * &gt;&gt; Probability(x^2 + 3*x &lt; 11,Distributed(x,{-0.21848,1.67503,0.78687,0.9887,2.06587,-1.27856,0.79225,-0.01164,2.48227,-0.07223}))
   * 9/10
   * </pre>
   */
  // CPD-OFF piecewise sum and integral share only the branch walk
  private static class Probability extends AbstractDistributionQuery {

    /** The time limit in milliseconds for the iterated expectation of several variables. */
    private static final long JOINT_MILLIS = 10_000L;

    @Override
    protected @AllowNIL IExpr query(final IAST ast, final int argSize,
        final IExpr[] options, final EvalEngine engine) {
      if (argSize != 2) {
        return F.NIL;
      }
      try {
        IExpr predicate = ast.arg1();
        IExpr arg2 = ast.arg2();
        if (arg2.isList() && !isDistributedList(arg2)) {
          if (predicate.isFunction()) {
            IAST data = (IAST) arg2;
            return dataProbability(data, e -> engine.evalTrue(predicate, e));
            // CPD-ON
          }
          return F.NIL;
        }
        if (isDistributedList(arg2)) {
          IExpr joint = RandomVariables.jointProbability(predicate, (IAST) arg2, engine);
          if (joint.isPresent()) {
            return joint;
          }
          // independent random variables: P(pred) == E(Boole(pred))
          IExpr result =
              TimeLimits.evaluateOrNil(F.Expectation(F.Boole(predicate), arg2), JOINT_MILLIS);
          return result.isPresent() && result.isFree(S.Expectation, true)
              && result.isFree(S.Probability, true) ? result : F.NIL;
        }
        if (arg2.isAST(S.Distributed, 3)) {
          IExpr x = arg2.first();
          IExpr distribution = arg2.second();
          if (predicate.isTrue()) {
            return F.C1;
          }
          if (predicate.isFalse()) {
            return F.C0;
          }
          if (predicate.isAST(S.Conditioned, 3)) {
            // P(a | b) == P(a && b)/P(b)
            IExpr joint =
                engine.evaluate(F.Probability(F.And(predicate.first(), predicate.second()), arg2));
            IExpr condition = engine.evaluate(F.Probability(predicate.second(), arg2));
            if (!joint.isAST(S.Probability) && !condition.isAST(S.Probability)
                && !condition.isZero()) {
              return F.Divide(joint, condition);
            }
            return F.NIL;
          }
          if (LearnedDistribution.isTable(distribution)) {
            return LearnedDistribution.probability((IAST) distribution, predicate, x, engine);
          }
          IExpr byDistributionFunction =
              RandomVariables.symbolicBound(predicate, x, distribution, engine);
          if (byDistributionFunction.isPresent()) {
            return byDistributionFunction;
          }
          if (distribution.isAST(S.ProbabilityDistribution) && x.isSymbol()
              && (predicate.isRelational() || predicate.isAST(S.And))) {
            // for an explicit density the integration below can not handle the Boole() factor,
            // so use the CDF instead. Other distributions keep their existing (often simpler)
            // result.
            IExpr result = probabilityFromCDF(predicate, (ISymbol) x, distribution, engine);
            if (result.isPresent()) {
              return result;
            }
          }
          if (distribution.isList()) {
            IAST data = (IAST) distribution;
            return dataProbability(data, e -> engine.evalTrue(F.subst(predicate, x, e)));
          } else if (isEmpiricalDistribution(distribution)) {
            return empiricalProbability(predicate, x, (IAST) distribution, engine);
          } else if (distribution.isDiscreteDistribution()) {
            IExpr result = probabilityDiscrete(predicate, x, distribution, engine);
            if (result.isPresent()) {
              return result;
            }
          } else if (distribution.isContinuousDistribution()) {
            IAST region = DistributionRegion.regionFromPredicate(predicate, x);
            if (region.isPresent()) {
              // the probability is the sum of CDF differences over the region pieces
              IExpr result =
                  DistributionRegion.probabilityFromCDFContinuous(distribution, region, engine);
              if (result.isPresent()) {
                return result;
              }
            }
            IExpr pdf = S.PDF.ofNIL(engine, distribution, x);
            if (pdf.isPresent()) {
              IExpr result = engine.evaluate(F.Integrate(F.Times(F.Boole(predicate), pdf),
                  F.List(x, F.CNInfinity, F.CInfinity)));
              // an integral which can't be computed leaves the probability unevaluated
              return result.isFree(S.Integrate, true) ? result : F.NIL;
            }
          } else {
            IAST region = DistributionRegion.regionFromPredicate(predicate, x);
            if (region.isPresent()) {
              IExpr result =
                  DistributionRegion.probabilityMixed(distribution, region, false, engine);
              if (result.isPresent()) {
                return result;
              }
            }
          }
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return Errors.printMessage(S.Probability, rex, engine);
      }
      if (engine.isNumericMode() && ast.arg2().isAST(S.Distributed, 3)) {
        // N(Probability(...)) falls back to NProbability
        IExpr temp = engine.evaluate(F.binaryAST2(S.NProbability, ast.arg1(), ast.arg2()));
        if (temp.isFree(S.NProbability, true)) {
          return temp;
        }
      }
      return F.NIL;
    }

    /**
     * Test for the univariate <code>DataDistribution("Empirical", {weights, values, False}, 1, n)
     * </code> of an <code>EmpiricalDistribution</code>.
     */
    private static boolean isEmpiricalDistribution(IExpr distribution) {
      return distribution.isAST(S.DataDistribution, 5) && distribution.first() == S.Empirical
          && distribution.second().isList() && distribution.second().argSize() >= 2
          && distribution.second().first().isList() && distribution.second().second().isList()
          && distribution.second().first().argSize() == distribution.second().second().argSize()
          && ((IAST) distribution).arg3().isOne();
    }

    /**
     * The sum of the weights of the values of an empirical distribution which satisfy the
     * predicate.
     *
     * @return {@link F#NIL} if the predicate isn't decided for a value
     */
    private static @AllowNIL IExpr empiricalProbability(IExpr predicate, IExpr x, IAST distribution,
        EvalEngine engine) {
      IAST weights = (IAST) distribution.second().first();
      IAST values = (IAST) distribution.second().second();
      IASTAppendable sum = F.PlusAlloc(weights.argSize());
      for (int i = 1; i < values.size(); i++) {
        IExpr test = engine.evaluate(F.subst(predicate, x, values.get(i)));
        if (test.isTrue()) {
          sum.append(weights.get(i));
        } else if (!test.isFalse()) {
          return F.NIL;
        }
      }
      return engine.evaluate(sum.oneIdentity0());
    }

    /**
     * Exact probability for a discrete distribution. Strategy: enumerate the integer points of the
     * predicate region if there are only a few, otherwise enumerate the complement (
     * <code>P == 1 - P(complement)</code>), otherwise use CDF differences; the last resort is a
     * symbolic <code>Sum</code> over the support.
     */
    private static @AllowNIL IExpr probabilityDiscrete(IExpr predicate, IExpr x, IExpr distribution,
        EvalEngine engine) {
      IDiscreteDistribution dist = getDiscreteDistribution(distribution);
      long supportLo = DistributionRegion.supportLowerBound(dist, distribution);
      long supportHi = DistributionRegion.supportUpperBound(dist, distribution);
      IExpr pdf = S.PDF.ofNIL(engine, distribution, x);
      IAST region = DistributionRegion.regionFromPredicate(predicate, x);
      if (region.isPresent()) {
        long[] windows = DistributionRegion.integerWindows(region, engine);
        if (windows != null) {
          windows = DistributionRegion.clampWindows(windows, supportLo, supportHi);
          if (windows.length == 0) {
            return F.C0;
          }
          if (pdf.isPresent() && DistributionRegion
              .countWindows(windows) <= DistributionRegion.SYMBOLIC_ENUMERATION_LIMIT) {
            IExpr result = DistributionRegion.enumerateSymbolic(pdf, x, windows, predicate, engine);
            if (result.isPresent()) {
              return result;
            }
          }
          if (supportLo != Long.MIN_VALUE) {
            long[] complement = DistributionRegion.complementWindows(windows, supportLo, supportHi);
            if (pdf.isPresent() && DistributionRegion
                .countWindows(complement) <= DistributionRegion.SYMBOLIC_ENUMERATION_LIMIT) {
              // P(pred) == 1 - P(complement)
              IExpr sum = DistributionRegion.enumerateSymbolic(pdf, x, complement, F.NIL, engine);
              if (sum.isPresent()) {
                return engine.evaluate(F.Subtract(F.C1, sum));
              }
            }
          }
          IExpr result =
              DistributionRegion.probabilityFromCDFDiscrete(distribution, windows, engine);
          if (result.isPresent()) {
            return result;
          }
        }
      }
      if (pdf.isPresent() && x.isSymbol() && supportLo != Long.MIN_VALUE) {
        long[] windows = new long[] {supportLo, supportHi};
        if (DistributionRegion
            .countWindows(windows) <= DistributionRegion.SYMBOLIC_ENUMERATION_LIMIT) {
          // a small finite support can always be enumerated with the predicate as filter
          IExpr result = DistributionRegion.enumerateSymbolic(pdf, x, windows, predicate, engine);
          if (result.isPresent()) {
            return result;
          }
        } else if (predicateEventuallyFalse(predicate, x, supportLo, engine)) {
          // predicates like E^x < 3 hold only near the lower end of the support
          long hi =
              Math.min(supportHi, supportLo + DistributionRegion.SYMBOLIC_ENUMERATION_LIMIT - 1);
          IExpr result = DistributionRegion.enumerateSymbolic(pdf, x, new long[] {supportLo, hi},
              predicate, engine);
          if (result.isPresent()) {
            return result;
          }
        }
      }
      if (pdf.isPresent()) {
        IExpr lower = supportLo == Long.MIN_VALUE ? F.CNInfinity : F.ZZ(supportLo);
        IExpr upper = supportHi == Long.MAX_VALUE ? F.CInfinity : F.ZZ(supportHi);
        IExpr sum =
            engine.evaluate(F.Sum(F.Times(F.Boole(predicate), pdf), F.List(x, lower, upper)));
        if (sum.isFree(S.Sum, true) && sum.isFree(S.Boole, true)) {
          return sum;
        }
      }
      return F.NIL;
    }

    /**
     * Heuristic test whether the predicate is false everywhere except near the lower end of the
     * support: it must evaluate to <code>False</code> at the sampled magnitudes and to a definite
     * truth value at the support start.
     */
    private static boolean predicateEventuallyFalse(IExpr predicate, IExpr x, long supportLo,
        EvalEngine engine) {
      IExpr first = DistributionRegion.definiteTruthValue(predicate, x, supportLo, engine);
      if (first.isNIL()) {
        return false;
      }
      for (long offset : new long[] {1000L, 1000000L, 1000000000L}) {
        if (!DistributionRegion.definiteTruthValue(predicate, x, supportLo + offset, engine)
            .isFalse()) {
          return false;
        }
      }
      return true;
    }

    /**
     * Compute <code>P(predicate)</code> from the CDF of the distribution, by turning the relational
     * <code>predicate</code> into an interval of the random variable.
     */
    private static @AllowNIL IExpr probabilityFromCDF(IExpr predicate, ISymbol x, IExpr distribution,
        EvalEngine engine) {
      if (predicate.isAST(S.And)) {
        // combine the single relations into one relation, e.g. x > 1/2 && x > 1/4 -> x > 1/2
        IExpr reduced = engine.evaluate(F.Reduce(predicate, x));
        if (!reduced.isRelational()) {
          return F.NIL;
        }
        predicate = reduced;
      }
      IAST interval = IntervalDataSym.relationToIntervalSet((IAST) predicate, x);
      if (!interval.isIntervalData() || interval.argSize() != 1) {
        return F.NIL;
      }
      IAST bounds = (IAST) interval.arg1();
      IExpr min = bounds.arg1();
      IExpr max = bounds.arg4();
      IExpr upper = max.isInfinity() ? F.C1 : engine.evaluate(F.CDF(distribution, max));
      IExpr lower = min.isNegativeInfinity() ? F.C0 : engine.evaluate(F.CDF(distribution, min));
      if (upper.isAST(S.CDF) || lower.isAST(S.CDF)) {
        return F.NIL;
      }
      return engine.evaluate(F.Subtract(upper, lower));
    }

  }


  /**
   *
   *
   * <pre>
   * PDF(distribution, value)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the probability density function of <code>value</code>.
   *
   * </blockquote>
   *
   * <pre>
   * PDF(distribution, {list} )
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the probability density function of the values of list.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Probability_density_function">Wikipedia -
   * probability density function</a>
   * </ul>
   *
   * <p>
   * <code>PDF</code> can be applied to the following distributions:
   *
   * <blockquote>
   *
   * <p>
   * <a href="BernoulliDistribution.md">BernoulliDistribution</a>,
   * <a href="BinomialDistribution.md">BinomialDistribution</a>,
   * <a href="DiscreteUniformDistribution.md">DiscreteUniformDistribution</a>,
   * <a href="ErlangDistribution.md">ErlangDistribution</a>,
   * <a href="ExponentialDistribution.md">ExponentialDistribution</a>,
   * <a href="FrechetDistribution.md">FrechetDistribution</a>,
   * <a href="GammaDistribution.md">GammaDistribution</a>,
   * <a href="GeometricDistribution.md">GeometricDistribution</a>,
   * <a href="GumbelDistribution.md">GumbelDistribution</a>,
   * <a href="HypergeometricDistribution.md">HypergeometricDistribution</a>,
   * <a href="LogNormalDistribution.md">LogNormalDistribution</a>,
   * <a href="NakagamiDistribution.md">NakagamiDistribution</a>,
   * <a href="NormalDistribution.md">NormalDistribution</a>,
   * <a href="PoissonDistribution.md">PoissonDistribution</a>,
   * <a href="StudentTDistribution.md">StudentTDistribution</a>,
   * <a href="WeibullDistribution.md">WeibullDistribution</a>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; PDF(NormalDistribution(n, m))
   * 1/(Sqrt(2)*E^((-n+#1)^2/(2*m^2))*m*Sqrt(Pi))&amp;
   *
   * &gt;&gt; PDF(GumbelDistribution(n, m),k)
   * E^(-E^((k-n)/m)+(k-n)/m)/m
   *
   * &gt;&gt; Table(PDF(NormalDistribution( ), x), {m, {-1, 1, 2}},{x, {-1, 1, 2}})//N
   * {{0.24197,0.24197,0.05399},{0.24197,0.24197,0.05399},{0.24197,0.24197,0.05399}}
   * </pre>
   */
  private static class PDF extends AbstractFunctionEvaluator {

    /**
     * The density of an integer valued distribution at a list or at a number which is no integer,
     * or {@link F#NIL} if the distribution has no density, as for invalid parameters.
     */
    private static @AllowNIL IExpr offIntegers(IPDF pdf, IAST dist, IExpr x, EvalEngine engine) {
      if (pdf.pdf(dist, F.Dummy("k"), engine).isNIL()) {
        return F.NIL;
      }
      return x.isList() ? ((IAST) x).map(v -> F.PDF(dist, v), 1) : F.C0;
    }

    /** A number, also a symbolic one like <code>Pi</code>, which is no integer. */
    private static boolean isNoInteger(IExpr x) {
      if (x.isNumber()) {
        return !x.isNumIntValue();
      }
      if (!x.isNumericFunction(true) || !x.isRealResult()) {
        return false;
      }
      double value = x.evalfNaN();
      return Math.abs(value) < 1.0e12 && Math.abs(value - Math.rint(value)) > 1.0e-9;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1() || ast.isAST2()) {
        // check because of pure function form ?
        try {
          if (ast.arg1().isAST()) {
            IAST dist = (IAST) ast.arg1();
            IExpr xArg = F.NIL;
            if (ast.isAST2()) {
              xArg = ast.arg2();
            }
            if (dist.isAST(S.TransformedDistribution, 3)) {
              return RandomVariables.transformedPDF(dist, xArg, engine);
            }
            IPDF pdf = dist.headInstanceOf(IPDF.class);
            if (pdf != null) {
              if (hasInvalidParameters(dist, engine)) {
                return F.NIL;
              }
              dist = pdf.checkParameters(dist);
              if (dist.isPresent()) {
                if (xArg.isString() && !dist.isAST(S.LearnedDistribution)) {
                  // only a learned distribution may have strings as its values
                  return F.NIL;
                }
                if (pdf instanceof IIntegerDistribution && xArg.isPresent()
                    && (xArg.isList() || isNoInteger(xArg))) {
                  return offIntegers(pdf, dist, xArg, engine);
                }
                if ((xArg.isComplex() || xArg.isComplexNumeric()) && dist.isContinuousDistribution()
                    && !CDF.isMultivariate(dist) && pdf.pdf(dist, F.Dummy("x"), engine).isPresent()) {
                  // the density of real numbers
                  return F.C0;
                }
                return pdf.pdf(dist, xArg, engine);
              }
            }
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(S.PDF, rex, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  /**
   * The pair counts of Kendall's rank correlation of two samples of the same length
   * <code>n</code>.
   */
  private static final class KendallCounts {
    /** the number of observations */
    final long n;
    /** the number of concordant minus the number of discordant pairs */
    long s;
    /** the number of pairs which are tied in the first sample */
    long tiedX;
    /** the number of pairs which are tied in the second sample */
    long tiedY;
    /**
     * the sums <code>t*(t-1)*(2*t+5)</code>, <code>t*(t-1)</code> and <code>t*(t-1)*(t-2)</code>
     * over the groups of <code>t</code> equal values of the first sample
     */
    final double[] tiesX;
    /** the same sums for the second sample */
    final double[] tiesY;

    /**
     * @param x the first sample
     * @param y the second sample of the same length
     * @param comparator compares two elements of one sample
     */
    <T> KendallCounts(T[] x, T[] y, Comparator<T> comparator) {
      n = x.length;
      for (int i = 0; i < x.length; i++) {
        for (int j = i + 1; j < x.length; j++) {
          int cx = Integer.signum(comparator.compare(x[i], x[j]));
          int cy = Integer.signum(comparator.compare(y[i], y[j]));
          if (cx == 0) {
            tiedX++;
          }
          if (cy == 0) {
            tiedY++;
          }
          s += cx * cy;
        }
      }
      tiesX = tieSums(x, comparator);
      tiesY = tieSums(y, comparator);
    }

    /**
     * The sums <code>t*(t-1)*(2*t+5)</code>, <code>t*(t-1)</code> and <code>t*(t-1)*(t-2)</code>
     * over the groups of <code>t</code> equal values of <code>sample</code>.
     */
    private static <T> double[] tieSums(T[] sample, Comparator<T> comparator) {
      T[] sorted = sample.clone();
      Arrays.sort(sorted, comparator);
      double[] sums = new double[3];
      int start = 0;
      for (int i = 1; i <= sorted.length; i++) {
        if (i == sorted.length || comparator.compare(sorted[start], sorted[i]) != 0) {
          double t = i - start;
          sums[0] += t * (t - 1.0) * (2.0 * t + 5.0);
          sums[1] += t * (t - 1.0);
          sums[2] += t * (t - 1.0) * (t - 2.0);
          start = i;
        }
      }
      return sums;
    }

    /** The number of pairs <code>n*(n-1)/2</code>. */
    long pairs() {
      return n * (n - 1) / 2;
    }

    /** The variance of <code>s</code> for independent samples, with the correction for ties. */
    double variance() {
      double nd = n;
      double v = (nd * (nd - 1.0) * (2.0 * nd + 5.0) - tiesX[0] - tiesY[0]) / 18.0
          + tiesX[1] * tiesY[1] / (2.0 * nd * (nd - 1.0));
      if (n > 2) {
        v += tiesX[2] * tiesY[2] / (9.0 * nd * (nd - 1.0) * (nd - 2.0));
      }
      return v;
    }

    /** <code>true</code> if all elements of the vector <code>v</code> are rational numbers. */
    static boolean isRationalVector(IAST v) {
      return v.forAll(IExpr::isRational);
    }

    /**
     * The counts of two vectors of real numbers of the same length, compared exactly if all of
     * their elements are rational.
     *
     * @return <code>null</code> if the arguments are not two such vectors of at least two elements
     */
    static KendallCounts of(IExpr arg1, IExpr arg2) {
      int n = arg1.isVector();
      if (n < 2 || n != arg2.isVector()) {
        return null;
      }
      IAST v1 = (IAST) arg1.normal(false);
      IAST v2 = (IAST) arg2.normal(false);
      if (isRationalVector(v1) && isRationalVector(v2)) {
        IRational[] x = new IRational[n];
        IRational[] y = new IRational[n];
        for (int i = 0; i < n; i++) {
          x[i] = (IRational) v1.get(i + 1);
          y[i] = (IRational) v2.get(i + 1);
        }
        return new KendallCounts(x, y, (a, b) -> a.compareTo(b));
      }
      double[] dx = v1.toDoubleVector();
      double[] dy = v2.toDoubleVector();
      if (dx == null || dy == null) {
        return null;
      }
      Double[] x = new Double[n];
      Double[] y = new Double[n];
      for (int i = 0; i < n; i++) {
        if (Double.isNaN(dx[i]) || Double.isNaN(dy[i])) {
          return null;
        }
        x[i] = dx[i];
        y[i] = dy[i];
      }
      return new KendallCounts(x, y, Double::compare);
    }
  }

  /**
   * <pre>
   * <code>KendallTau(v1, v2)
   * </code>
   * </pre>
   *
   * <p>
   * Kendall's rank correlation coefficient tau-b of the vectors <code>v1</code> and
   * <code>v2</code>: the number of concordant minus the number of discordant pairs, divided by
   * <code>Sqrt((n0-n1)*(n0-n2))</code>, where <code>n0 == n*(n-1)/2</code> and <code>n1</code>,
   * <code>n2</code> are the numbers of pairs which are tied in <code>v1</code> and in
   * <code>v2</code>. Exact for rational elements. <code>KendallTau(m)</code> is the matrix of the
   * coefficients of the columns of the matrix <code>m</code>.
   * </p>
   */
  private static final class KendallTau extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        if (ast.arg1().isVector() >= 2 && KendallCounts.of(ast.arg1(), ast.arg1()) != null) {
          return DescriptiveStatisticsFunctions.unitDependence((IAST) ast.arg1().normal(false));
        }
        int[] dim = ast.arg1().isMatrix(false);
        if (dim == null || dim[0] < 2) {
          return F.NIL;
        }
        IExpr transposed = engine.evaluate(F.Transpose(ast.arg1()));
        if (!transposed.isList()) {
          return F.NIL;
        }
        IAST columns = (IAST) transposed;
        IASTAppendable result = F.ListAlloc(dim[1]);
        for (int i = 1; i <= dim[1]; i++) {
          IASTAppendable row = F.ListAlloc(dim[1]);
          for (int j = 1; j <= dim[1]; j++) {
            IExpr tau = tau(columns.get(i), columns.get(j), engine);
            if (tau.isNIL()) {
              return F.NIL;
            }
            row.append(tau);
          }
          result.append(row);
        }
        return result;
      }
      return tau(ast.arg1(), ast.arg2(), engine);
    }

    private static @AllowNIL IExpr tau(IExpr arg1, IExpr arg2, EvalEngine engine) {
      KendallCounts counts = KendallCounts.of(arg1, arg2);
      if (counts == null) {
        return F.NIL;
      }
      long n0 = counts.pairs();
      long a = n0 - counts.tiedX;
      long b = n0 - counts.tiedY;
      if (a == 0 || b == 0) {
        return S.Indeterminate;
      }
      if (KendallCounts.isRationalVector((IAST) arg1.normal(false))
          && KendallCounts.isRationalVector((IAST) arg2.normal(false))) {
        return engine.evaluate(
            F.Times(F.ZZ(counts.s), F.Power(F.Times(F.ZZ(a), F.ZZ(b)), F.CN1D2)));
      }
      return F.num(counts.s / Math.sqrt((double) a * (double) b));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <pre>
   * <code>KendallTauTest(v1, v2)
   * </code>
   * </pre>
   *
   * <p>
   * the two sided p-value of the test of the independence of <code>v1</code> and
   * <code>v2</code> by Kendall's tau: with the number <code>s</code> of concordant minus
   * discordant pairs, <code>Erfc(Abs(s)/Sqrt(2*var))</code> for the variance <code>var</code> of
   * <code>s</code> under independence, corrected for ties.
   * <code>KendallTauTest(v1, v2, "TestStatistic")</code> is tau-b and
   * <code>KendallTauTest(v1, v2, "TestData")</code> is <code>{tau-b, p-value}</code>.
   * </p>
   */
  private static final class KendallTauTest extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a property name or a list of them
      IExpr property = ast.isAST3() ? ast.arg3() : F.stringx("PValue");
      IAST propertyList = property.isList() ? (IAST) property : F.list(property);
      if (!propertyList.forAll(p -> p.isString() && (p.isString("PValue")
          || p.isString("TestStatistic") || p.isString("TestData")))) {
        return F.NIL;
      }
      KendallCounts counts = KendallCounts.of(ast.arg1(), ast.arg2());
      if (counts == null) {
        return F.NIL;
      }
      long a = counts.pairs() - counts.tiedX;
      long b = counts.pairs() - counts.tiedY;
      double variance = counts.variance();
      if (a == 0 || b == 0 || !(variance > 0.0)) {
        return F.NIL;
      }
      final double tau = counts.s / Math.sqrt((double) a * (double) b);
      final double z = Math.abs(counts.s) / Math.sqrt(variance);
      final double pValue = org.hipparchus.special.Erf.erfc(z / Math.sqrt(2.0));
      IAST values = propertyList.map(p -> {
        if (p.isString("TestStatistic")) {
          return F.num(tau);
        }
        return p.isString("TestData") ? F.list(F.num(tau), F.num(pValue)) : F.num(pValue);
      });
      return property.isList() ? values : values.arg1();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private static final class PearsonCorrelationTest extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      int dimension1 = arg1.isVector();
      int dimension2 = arg2.isVector();
      String property = "TestData";
      if (ast.isAST3()) {
        if (!ast.arg3().isString()) {
          return F.NIL;
        }
        property = ast.arg3().toString();
        if (!property.equals("TestData") //
            && !property.equals("TestStatistic") //
            && !property.equals("PValue") //
            && !property.equals("PValueTable")) {
          return F.NIL;
        }
      }
      if (dimension1 > 1 && dimension2 > 1) {
        if (dimension1 != dimension2) {
          // The argument `1` at position `2` should be a vector of real numbers with length equal
          // to the vector given at position `3`.
          return Errors.printMessage(S.PearsonCorrelationTest, "vctnln3", F.List(arg1, F.C1, F.C2),
              engine);
        }
        double[] vector1 = arg1.toDoubleVector();
        if (vector1 == null) {
          // The argument `1` at position `2` should be a vector of real numbers with length equal
          // to the vector given at position `3`.
          return Errors.printMessage(S.PearsonCorrelationTest, "vctnln3", F.List(arg1, F.C1, F.C2),
              engine);
        }
        double[] vector2 = arg2.toDoubleVector();
        if (vector2 == null) {
          // The argument `1` at position `2` should be a vector of real numbers with length equal
          // to the vector given at position `3`.
          return Errors.printMessage(S.PearsonCorrelationTest, "vctnln3", F.List(arg2, F.C2, F.C1),
              engine);
        }
        try {
          RealMatrix m = new Array2DRowRealMatrix(dimension1, dimension2);
          m.setColumn(0, vector1);
          m.setColumn(1, vector2);
          org.hipparchus.stat.correlation.PearsonsCorrelation test =
              new org.hipparchus.stat.correlation.PearsonsCorrelation(m);
          if (property.equals("TestData")) {
            return testData(vector1, vector2, test);
          }
          if (property.equals("TestStatistic")) {
            double value = test.correlation(vector1, vector2);
            return F.num(value);
          }
          if (property.equals("PValue")) {
            RealMatrix correlationPValues = test.getCorrelationPValues();
            if (correlationPValues != null) {
              double pValue = correlationPValues.getEntry(1, 0);
              return F.num(pValue);
            }
            return F.NIL;
          }
          // if (property.equals("PValueTable")) {
          // RealMatrix correlationPValues = test.getCorrelationPValues();
          // if (correlationPValues != null) {
          // return new ASTRealMatrix(correlationPValues, false);
          // // return Convert.matrix2List(correlationPValues);
          // }
          // return F.NIL;
          // }
          return testData(vector1, vector2, test);
        } catch (MathRuntimeException miae) {
          return Errors.printMessage(S.PearsonCorrelationTest, miae, engine);
        }
      }
      // The argument `1` at position `2` should be a vector of real numbers with length greater
      // than `3`
      return Errors.printMessage(S.PearsonCorrelationTest, "vctnln", F.List(arg1, F.C1, F.C1),
          engine);
    }

    private static @AllowNIL IExpr testData(double[] vector1, double[] vector2,
        org.hipparchus.stat.correlation.PearsonsCorrelation test) {
      RealMatrix correlationPValues = test.getCorrelationPValues();
      if (correlationPValues != null) {
        double value = test.correlation(vector1, vector2);
        double pValue = correlationPValues.getEntry(1, 0);
        return F.List(value, pValue);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  private static final class PoissonProcess extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head().isAST() && ast.isAST1()) {
        IExpr t = ast.arg1();
        // operator form
        IAST headAST = (IAST) ast.head();
        if (headAST.isAST1()) {
          IExpr m = headAST.arg1();
          return F.PoissonDistribution(F.Times(t, m));
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

  }


  /**
   *
   *
   * <pre>
   * Quantile(list, q)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the <code>q</code>-Quantile of <code>list</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Quantile(list, {q1, q2, ...})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a list of the <code>q</code>-Quantiles of <code>list</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Quantile">Wikipedia - Quantile</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Quantile({1,2}, 0.5)
   * 1
   * </pre>
   */
  private static final class Quantile extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = normalizeData(ast.arg1());
      if (isQuantityVector(arg1)) {
        // a message from here is the whole answer; do not fall through to the gate as well
        return quantityStatistic(ast.setAtCopy(1, arg1), engine);
      }
      if (ast.argSize() == 2 && arg1.isAST(S.WeightedData, 3) && arg1.first().isList()
          && arg1.second().isList()) {
        IExpr q = ast.arg2();
        if (q.isList()) {
          return ((IAST) q).mapThread(ast, 2);
        }
        if (q.isReal() && ((IReal) q).isRange(F.C0, F.C1)) {
          return Median.weightedQuantile((IAST) arg1, q, engine);
        }
        return F.NIL;
      }
      if (ast.argSize() > 1) {
        final IntList dimensions =
            LinearAlgebraUtil.dimensions(arg1, S.List, Integer.MAX_VALUE, false);
        if (dimensions.size() > 0) {
          // A rectangular array of real numbers is expected at position `1` in `2`.
          if (!isRealOrQuantityData(arg1)) {
            return Errors.printMessage(S.Quantile, "rectn", F.List(F.C1, ast), engine);
          }
          if (dimensions.size() > 2) {
            return F.ArrayReduce(F.Function(ast.setAtCopy(1, F.Slot1)), arg1, F.C1);
          }
        }

        int[] dim = arg1.isMatrix();
        if (dim == null && arg1.isListOfLists()) {
          return F.NIL;
        }
        if (dim != null) {
          return arg1.mapMatrixColumns(dim, (IExpr x) -> ast.setAtCopy(1, x)).normal(false);
        }

        int dimension = arg1.isVector();
        if (dimension >= 0 || arg1.isList()) {
          IExpr normal = arg1.normal(false);
          if (normal.isList()) {
            IAST list = (IAST) normal;
            IExpr a = F.C0;
            IExpr b = F.C0;
            IExpr c = F.C1;
            IExpr d = F.C0;
            if (ast.size() == 4) {
              IAST parameters = quantileParameters(ast.arg3());
              if (parameters.isNIL()) {
                // The parameters `1` in `2` should be given as a 2x2 matrix ...
                return Errors.printMessage(ast.topHead(), "parm", F.list(ast.arg3(), ast), engine);
              }
              a = parameters.arg1();
              b = parameters.arg2();
              c = parameters.arg3();
              d = parameters.arg4();
            }

            int dim1 = list.argSize();
            try {
              if (dim1 == 0) {
                // no message: an empty list leaves Median, Quartiles and InterquartileRange
                // unevaluated in silence too
                return F.NIL;
              }
              if (dim1 > 0 && ast.size() >= 3) {

                final IAST s = EvalAttributes.copySortLess(list);
                final IInteger length = F.ZZ(s.argSize());

                IExpr q = ast.arg2();
                int dim2 = q.isVector();
                if (dim2 >= 0 && q.isList()) {
                  final IAST vector = ((IAST) q);
                  if (vector.exists(x -> x.isReal() && !((IReal) x).isRange(F.C0, F.C1))) {
                    // The Quantile specification `1` should be a number or a list of numbers
                    // between `2` and `3`.
                    return Errors.printMessage(ast.topHead(), "nquan", F.list(q, F.C0, F.C1),
                        engine);
                  }
                  // all quantiles share the one sorted copy above; only a q this cannot compute
                  // - a symbolic one, say - falls back to re-entering Quantile per element
                  IAST points = quantilePoints(s, length, vector, a, b, c, d, engine);
                  return points.isPresent() ? points : vector.mapThread(ast, 2);
                } else {
                  if (q.isReal()) {
                    IReal qi = (IReal) q;
                    if (!qi.isRange(F.C0, F.C1)) {
                      // The Quantile specification `1` should be a number or a list of numbers
                      // between `2` and `3`.
                      return Errors.printMessage(ast.topHead(), "nquan", F.list(qi, F.C0, F.C1),
                          engine);
                    }
                    return quantilePoint(s, length, qi, a, b, c, d, engine);
                  }
                }
              }
            } catch (ArithmeticException ae) {
              return Errors.printMessage(S.Quantile, ae, engine);
            }
          }
        }
      }

      if (ast.isAST2() && TransformedDistributionMoments.isTransformed(arg1)) {
        return ast.arg2().isList() ? ((IAST) ast.arg2()).mapThread(ast, 2)
            : TransformedDistributionMoments.inverseCDF(arg1, ast.arg2(), engine);
      }
      if (arg1.isDistribution()) {
        if (hasInvalidParameters(arg1, engine)) {
          return F.NIL;
        }
        if (ast.argSize() == 1) {
          return F.Function(F.InverseCDF(arg1, F.Slot1));
        }
        if (ast.argSize() >= 2) {
          if (ast.arg2().isList()) {
            return ast.arg2().mapThread(ast, 2);
          }
          // a quantile which can't be computed stays unevaluated
          IExpr quantile = engine.evaluate(F.InverseCDF(arg1, ast.arg2()));
          return quantile.isAST(S.InverseCDF, 3) ? F.NIL : quantile;
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      super.setUp(newSymbol);
    }
  }


  /**
   * Apply the statistic <code>ast</code> to each column of the matrix <code>data</code>, or
   * reduce an array of higher rank across its first index. The other arguments of
   * <code>ast</code>, like a quantile parameterization, reach each column unchanged.
   *
   * @param ast the statistic, for example <code>InterquartileRange(data, {{a,b},{c,d}})</code>
   * @param data the array, which replaces the first argument of <code>ast</code>
   * @param dimensions the dimensions of <code>data</code>, at least two of them
   */
  private static IExpr columnwise(IAST ast, IExpr data, IntList dimensions) {
    if (dimensions.size() == 2) {
      return data.mapMatrixColumns(dimensions.toIntArray(), x -> ast.setAtCopy(1, x))
          .normal(false);
    }
    return F.ArrayReduce(F.Function(ast.setAtCopy(1, F.Slot1)), data, F.C1);
  }

  /**
   * Test if <code>expr</code> contains a <code>Quantile</code> or <code>InverseCDF</code> which
   * could not be computed, for example of a distribution without a closed-form quantile.
   */
  private static boolean hasUnevaluatedQuantile(IExpr expr) {
    return expr.has(x -> x.isAST(S.Quantile) || x.isAST(S.InverseCDF), true);
  }

  /**
   *
   *
   * <pre>
   * <code>QuartileDeviation(data)
   * </code>
   * </pre>
   *
   * <p>
   * returns half the interquartile range <code>(q3 - q1)/2</code> of the <code>data</code> or of a
   * distribution.
   * </p>
   */
  private static final class QuartileDeviation extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = normalizeData(ast.arg1());
      final IntList dimensions =
          LinearAlgebraUtil.dimensions(arg1, S.List, Integer.MAX_VALUE, false);
      if (dimensions.size() >= 2) {
        // columnwise, so that a column without a result stays QuartileDeviation(column)
        return columnwise(ast, arg1, dimensions);
      }
      // InterquartileRange takes the same arguments: a data list, WeightedData, quantities, a
      // distribution, and an optional quantile parameterization
      IExpr range = engine.evaluate(ast.setAtCopy(1, arg1).apply(S.InterquartileRange, 1));
      if (range.isAST(S.InterquartileRange) || hasUnevaluatedQuantile(range)) {
        return F.NIL;
      }
      return F.Times(F.C1D2, range);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  /**
   *
   *
   * <pre>
   * <code>QuartileSkewness(data)
   * </code>
   * </pre>
   *
   * <p>
   * returns the quartile skewness coefficient (Bowley skewness)
   * <code>(q1 - 2*q2 + q3)/(q3 - q1)</code> of the <code>data</code> or of a distribution, with
   * the quartiles <code>{q1, q2, q3}</code> from <code>Quartiles</code>.
   * </p>
   */
  private static final class QuartileSkewness extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = normalizeData(ast.arg1());
      // QuartileSkewness(data, {{a,b},{c,d}}) uses that parameterization for the quartiles
      IExpr parameter = ast.isAST2() ? ast.arg2() : F.NIL;

      final IntList dimensions =
          LinearAlgebraUtil.dimensions(arg1, S.List, Integer.MAX_VALUE, false);
      if (dimensions.size() >= 2) {
        // columnwise, like InterquartileRange. The quartiles of a 3-column matrix are a 3-list
        // themselves, which must not be read as one vector's {q1,q2,q3}.
        return columnwise(ast, arg1, dimensions);
      }
      if (arg1.isDistribution() && parameter.isPresent()) {
        // distributions take no parameterization
        return F.NIL;
      }
      IExpr quartiles = engine.evaluate(ast.setAtCopy(1, arg1).apply(S.Quartiles, 1));
      if (!quartiles.isList3() || hasUnevaluatedQuantile(quartiles)) {
        return F.NIL;
      }
      if (isQuantityVector(arg1)) {
        // the coefficient is dimensionless; Quartiles gives all three in the unit of the first
        // element
        quartiles = engine.evaluate(F.QuantityMagnitude(quartiles));
      }
      IExpr q1 = quartiles.first();
      IExpr q2 = quartiles.second();
      IExpr q3 = quartiles.getAt(3);
      IExpr range = engine.evaluate(F.Subtract(q3, q1));
      if (range.isZero()) {
        // q1 == q2 == q3: the coefficient is 0/0
        return S.Indeterminate;
      }
      return F.Divide(F.Plus(q1, F.Times(F.CN2, q2), q3), range);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  private static class Quartiles extends AbstractFunctionEvaluator {

    private static final IAST Q = F.list(F.C1D4, F.C1D2, F.C3D4);

    /** the default parameterization, in the form the user writes it */
    private static final IAST PARAMETER = F.list(F.list(F.C1D2, F.C0), F.list(F.C0, F.C1));

    /** the same defaults, flattened to <code>{a,b,c,d}</code> - see #quantileParameters */
    private static final IAST PARAMETERS = F.List(F.C1D2, F.C0, F.C0, F.C1);

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = normalizeData(ast.arg1());
      if (isQuantityVector(arg1)) {
        // a message from here is the whole answer; do not fall through to the gate as well
        return quantityStatistic(ast.setAtCopy(1, arg1), engine);
      }
      if (ast.isAST1() && arg1.isAST(S.WeightedData, 3) && arg1.first().isList()
          && arg1.second().isList()) {
        // the empirical distribution, not the data list - see Median#weightedQuantile
        return Q.map(q -> Median.weightedQuantile((IAST) arg1, q, engine), 1);
      }
      final IntList dimensions =
          LinearAlgebraUtil.dimensions(arg1, S.List, Integer.MAX_VALUE, false);
      if (dimensions.size() > 0) {
        // A rectangular array of real numbers is expected at position `1` in `2`.
        if (!isRealOrQuantityData(arg1)) {
          return Errors.printMessage(S.Quartiles, "rectn", F.List(F.C1, ast), engine);
        }
        if (dimensions.size() > 2) {
          return F.ArrayReduce(F.Function(ast.setAtCopy(1, F.Slot1)), arg1, F.C1);
        }
      }

      // FIX: Handle distributions separately without empirical interpolation parameters
      if (arg1.isDistribution()) {
        return engine.evaluate(F.Quantile(arg1, Q));
      }

      if (arg1.isNonEmptyList()) {
        IAST list = (IAST) arg1;
        IAST parameters = PARAMETERS;
        IExpr parameter = PARAMETER;
        if (ast.size() == 3) {
          parameter = ast.arg2();
          parameters = quantileParameters(parameter);
          if (parameters.isNIL()) {
            // The parameters `1` in `2` should be given as a 2x2 matrix ...
            return Errors.printMessage(ast.topHead(), "parm", F.list(parameter, ast), engine);
          }
        }
        if (dimensions.size() == 1) {
          // a flat list, already past the real-number gate above: sort it once and read all
          // three quartiles off that copy. Handing the job to Quantile instead would sort and
          // re-gate once per quartile. Anything else - a matrix, a ragged list - keeps the
          // Quantile path below, which is where the columnwise and threading rules live.
          final IAST s = EvalAttributes.copySortLess(list);
          IAST points = quantilePoints(s, F.ZZ(s.argSize()), Q, parameters.arg1(),
              parameters.arg2(), parameters.arg3(), parameters.arg4(), engine);
          if (points.isPresent()) {
            return points;
          }
        }
        return engine.evaluate(F.Quantile(list, Q, parameter));
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  private static final class RandomVariate extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.size() >= 3 && ast.last().isRuleAST() && ast.last().first() == S.WorkingPrecision) {
        // only the machine numbers of the samplers exist, they don't get more digits by a cast
        return RandomFunctions.workingPrecisionDigits(ast.last().second()) == 0
            ? ast.removeFromEnd(ast.size() - 1)
            : F.NIL;
      }
      if (ast.arg1().isAST()) {
        IAST dist = (IAST) ast.arg1();
        if (dist.head().isSymbol()) {
          try {
            ISymbol head = (ISymbol) dist.head();
            if (head instanceof IBuiltInSymbol) {
              IEvaluator evaluator = ((IBuiltInSymbol) head).getEvaluator();
              IRandomVariate variate = null;
              if (evaluator instanceof IRandomVariate) {
                variate = (IRandomVariate) evaluator;
              } else if (evaluator instanceof ICDF) {
                IExpr assumptions = ((ICDF) evaluator).parameterAssumptions(dist);
                if (assumptions.isPresent() && engine.evaluate(assumptions).isFalse()) {
                  // the quantile function has values for invalid parameters, too
                  return parameterMessage(evaluator, dist, engine);
                }
                variate = inverseTransform((ICDF) evaluator, dist, engine);
                if (variate == null) {
                  return parameterMessage(evaluator, dist, engine);
                }
              }
              if (variate != null) {
                Random random = engine.getRandom();
                if (ast.size() == 3 && !ast.arg2().isEmptyList()) {
                  IExpr arg2 = ast.arg2();
                  if (arg2.isList()) {
                    // n1 x n2 x n3 ... array
                    if (((IAST) arg2).exists(d -> d.toIntDefault() < 0)) {
                      return arraySizeMessage(ast, engine);
                    }
                    int[] dimension =
                        Validate.checkListOfInts(ast, arg2, 0, Integer.MAX_VALUE, engine);
                    if (dimension == null || dimension.length == 0) {
                      return F.NIL;
                    }
                    // the whole array, not each of its levels, has to stay within the limit
                    long total = 1;
                    for (int d : dimension) {
                      total *= d;
                      if (total >= Config.MAX_AST_SIZE) {
                        ASTElementLimitExceeded.throwIt(total);
                      }
                    }
                    if (dimension.length == 1) {
                      // create a list
                      return sampleList(variate, random, dist, dimension[0], evaluator, engine);
                    }
                    // create a tensor recursively
                    int sampleSize = dimension[dimension.length - 1];
                    System.arraycopy(dimension, 0, dimension, 1, dimension.length - 1);
                    IASTAppendable list = F.ListAlloc(dimension[0]);
                    final IRandomVariate sampler = variate;
                    try {
                      return createTensorRecursive(dimension, 1, list, () -> {
                        IExpr sample = sampler.randomVariate(random, dist, sampleSize);
                        if (sample.isNIL()) {
                          throw new NoSampleException();
                        }
                        return sample;
                      });
                    } catch (NoSampleException nse) {
                      return parameterMessage(evaluator, dist, engine);
                    }
                  } else {
                    int n = arg2.toIntDefault();
                    if (n >= 0) {
                      if (n >= Config.MAX_AST_SIZE) {
                        ASTElementLimitExceeded.throwIt(n);
                      }
                      return sampleList(variate, random, dist, n, evaluator, engine);
                    }
                  }
                  return arraySizeMessage(ast, engine);
                }
                // RandomVariate(dist) without a size specification.
                // Dimensions(RandomVariate(dist,spec)) == Join(spec,componentShape), with
                // componentShape {} for a univariate and {n} for a multivariate distribution. The
                // empty specification therefore drops the outermost axis of a 1 element sample:
                // a univariate distribution returns a number and a multivariate one a vector.
                IExpr sample = variate.randomVariate(random, dist, 1);
                if (sample.isNIL()) {
                  return parameterMessage(evaluator, dist, engine);
                }
                return sample.isList1() ? sample.first() : sample;
              } else if (!(evaluator instanceof IDistribution)) {
                return printMessageUdist(head, ast, dist, engine);
              }
            } else {
              return printMessageUdist(head, ast, dist, engine);
            }
          } catch (NoSampleException nse) {
            return F.NIL;
          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            return Errors.printMessage(S.RandomVariate, rex, engine);
          }
        }
      } else {
        // The first argument `1` is not a valid distribution.
        return Errors.printMessage(ast.topHead(), "unsdst", F.list(ast.arg1()), engine);
      }
      return F.NIL;
    }

    /**
     * Print a message for the first parameter of <code>dist</code> which is no number and so can't
     * be sampled, e.g. <code>RandomVariate::posprm</code> for the <code>s</code> of
     * <code>NormalDistribution(m, s)</code>. The scale is tested before the location. Some
     * distributions report the message under their own name.
     *
     * @return <code>true</code> if a message was printed
     */
    private static boolean isSymbolicParameter(IAST dist, EvalEngine engine) {
      // {position, kind} pairs in the order of the tests: kind 0 real, 1 positive,
      // 2 non-negative integer, 3 probability
      final int[] tests;
      ISymbol messageHead = S.RandomVariate;
      if (dist.isAST(S.NormalDistribution, 3)) {
        tests = new int[] {2, 1, 1, 0};
      } else if (dist.isAST(S.ExponentialDistribution, 2)
          || dist.isAST(S.PoissonDistribution, 2)) {
        tests = new int[] {1, 1};
      } else if (dist.isAST(S.GammaDistribution, 3)) {
        tests = new int[] {1, 1, 2, 1};
        messageHead = S.GammaDistribution;
      } else if (dist.isAST(S.BinomialDistribution, 3)) {
        tests = new int[] {1, 2, 2, 3};
        messageHead = S.BinomialDistribution;
      } else if (dist.isAST(S.BernoulliDistribution, 2)) {
        tests = new int[] {1, 3};
        messageHead = S.BernoulliDistribution;
      } else if (dist.isAST(S.UniformDistribution, 2) && dist.arg1().isList2()) {
        IAST bounds = (IAST) dist.arg1();
        if (isSymbolic(bounds.arg1(), engine) || isSymbolic(bounds.arg2(), engine)) {
          // The bounds of `1` are expected to be real numbers.
          Errors.printMessage(S.RandomVariate, "unifr", F.list(dist), engine);
          return true;
        }
        return false;
      } else {
        return false;
      }
      for (int i = 0; i < tests.length; i += 2) {
        IExpr parameter = dist.get(tests[i]);
        if (isSymbolic(parameter, engine)) {
          final String[] messages = {"realprm", "posprm", "nnintprm", "probprm"};
          Errors.printMessage(messageHead, messages[tests[i + 1]],
              F.list(parameter, F.ZZ(tests[i]), dist), engine);
          return true;
        }
      }
      return false;
    }

    /**
     * Print the message of the first numeric parameter of <code>dist</code> outside of its range,
     * with the message head Mathematica uses, for the distributions sampled by the gamma family of
     * generators: <code>pintprm</code> for the shape of <code>ErlangDistribution</code>, which is
     * an exact positive integer, else <code>posprm</code>.
     *
     * @return <code>true</code> if a message was printed
     */
    private static boolean numericParameterMessage(IAST dist, EvalEngine engine) {
      final ISymbol messageHead;
      final int[] positive;
      int integerPosition = 0;
      if (dist.isAST(S.HalfNormalDistribution, 2)) {
        messageHead = S.HalfNormalDistribution;
        positive = new int[] {1};
      } else if (dist.isAST(S.NakagamiDistribution, 3)) {
        messageHead = S.NakagamiDistribution;
        positive = new int[] {1, 2};
      } else if (dist.isAST(S.ErlangDistribution, 3)) {
        messageHead = S.ErlangDistribution;
        integerPosition = 1;
        positive = new int[] {2};
      } else if (dist.isAST(S.ChiSquareDistribution, 2)) {
        messageHead = S.RandomVariate;
        positive = new int[] {1};
      } else if (dist.isAST(S.GammaDistribution, 5)) {
        messageHead = S.GammaDistribution;
        positive = new int[] {1, 2, 3};
      } else {
        return false;
      }
      if (integerPosition > 0) {
        IExpr k = dist.get(integerPosition);
        if (k.isNumber() && !(k.isInteger() && k.isPositive())) {
          // Parameter `1` at position `2` in `3` is expected to be a positive integer.
          Errors.printMessage(messageHead, "pintprm", F.list(k, F.ZZ(integerPosition), dist),
              engine);
          return true;
        }
      }
      for (int i : positive) {
        IExpr parameter = dist.get(i);
        double value = parameter.evalfNaN();
        if (!Double.isNaN(value) && !(value > 0.0)) {
          // Parameter `1` at position `2` in `3` is expected to be positive.
          Errors.printMessage(messageHead, "posprm", F.list(parameter, F.ZZ(i), dist), engine);
          return true;
        }
      }
      return false;
    }

    /** <code>true</code> if <code>parameter</code> has no real numeric value. */
    private static boolean isSymbolic(IExpr parameter, EvalEngine engine) {
      if (parameter.isReal()) {
        return false;
      }
      return !parameter.isNumericFunction(true) || !engine.evalN(parameter).isReal();
    }

    private static IExpr arraySizeMessage(IAST ast, EvalEngine engine) {
      // The array dimensions `1` given in position 2 of `2` should be a list of non-negative
      // machine-sized integers giving the dimensions for the result.
      return Errors.printMessage(S.RandomVariate, "array", F.list(ast.arg2(), ast), engine);
    }

    /** A list of <code>n</code> samples, or {@link F#NIL} if the distribution has none. */
    private static IExpr sampleList(IRandomVariate variate, Random random, IAST dist, int n,
        IEvaluator evaluator, EvalEngine engine) {
      IExpr sample = variate.randomVariate(random, dist, n);
      return sample.isPresent() ? sample : parameterMessage(evaluator, dist, engine);
    }

    /**
     * Print the <code>posprm</code> message for the first parameter of <code>dist</code> which
     * isn't a number although the distribution requires it to be positive, or the message of
     * {@link #isSymbolicParameter}. A distribution with such a symbolic parameter has nothing to
     * sample.
     *
     * @return {@link F#NIL}
     */
    private static @AllowNIL IExpr parameterMessage(IEvaluator evaluator, IAST dist, EvalEngine engine) {
      if (isSymbolicParameter(dist, engine) || numericParameterMessage(dist, engine)) {
        return F.NIL;
      }
      if (dist.isAST(S.BinomialDistribution, 3)) {
        if (dist.arg1().toIntDefault() < 0) {
          // Parameter `1` at position `2` in `3` is expected to be a non-negative integer.
          return Errors.printMessage(S.BinomialDistribution, "nnintprm",
              F.list(dist.arg1(), F.C1, dist), engine);
        }
        double p = dist.arg2().evalfNaN();
        if (!(0.0 <= p && p <= 1.0)) {
          // Parameter `1` at position `2` in `3` is expected to be between 0 and 1 inclusive.
          return Errors.printMessage(S.BinomialDistribution, "probprm",
              F.list(dist.arg2(), F.C2, dist), engine);
        }
        return F.NIL;
      }
      if (evaluator instanceof IDistribution) {
        IExpr assumptions = ((IDistribution) evaluator).parameterAssumptions(dist);
        if (assumptions.isPresent()) {
          IAST conditions = assumptions.isAnd() ? (IAST) assumptions : F.list(assumptions);
          for (int i = 1; i < dist.size(); i++) {
            IExpr parameter = dist.get(i);
            if (!parameter.isNumericFunction(true)
                && conditions.exists(c -> c.equals(F.Greater(parameter, F.C0)))) {
              // Parameter `1` at position `2` in `3` is expected to be positive.
              return Errors.printMessage(S.RandomVariate, "posprm",
                  F.list(parameter, F.ZZ(i), dist), engine);
            }
          }
        }
      }
      return F.NIL;
    }

    /** Thrown if a quantile is not a real number or a sampler has no sample. */
    private static final class NoSampleException extends RuntimeException {
      private static final long serialVersionUID = 1L;

      NoSampleException() {
        super(null, null, false, false);
      }
    }

    /**
     * Inverse transform sampling for a distribution without a sampler of its own: the quantile of
     * a uniformly distributed probability is a sample of the distribution, an integer for a
     * discrete one.
     *
     * @return <code>null</code> if the quantile of the distribution is not a real number for a
     *         probability in <code>(0, 1)</code>, e.g. for symbolic parameters
     */
    private static IRandomVariate inverseTransform(ICDF evaluator, IAST dist, EvalEngine engine) {
      // the quantile as an expression of the probability, built once for all samples; a
      // distribution whose quantile is only computed for a number is asked for every sample
      final ISymbol probability = F.Dummy("u");
      IExpr quantileFunction = F.NIL;
      try {
        quantileFunction = evaluator.inverseCDF(dist, probability, engine);
        if (quantileFunction.isPresent()) {
          quantileFunction = engine.evaluate(quantileFunction);
          if (!quantileFunction.isFree(x -> x.isAST(S.InverseCDF) || x.isAST(S.Quantile),
              true)) {
            quantileFunction = F.NIL;
          }
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        quantileFunction = F.NIL;
      }
      final IExpr quantile = quantileFunction;
      IRandomVariate variate = (random, distribution, size) -> {
        IASTAppendable result = F.ListAlloc(size);
        for (int i = 0; i < size; i++) {
          result.append(
              inverseTransformSample(evaluator, distribution, quantile, probability, random, engine));
        }
        return result;
      };
      // a sample at the median decides if the quantile can be computed at all
      if (!quantileSample(evaluator, dist, F.num(0.5), engine).isPresent()) {
        return null;
      }
      return variate;
    }

    private static IExpr inverseTransformSample(ICDF evaluator, IAST dist, IExpr quantile,
        ISymbol probability, Random random, EvalEngine engine) {
      // a probability of exactly 0 may map to the infinite end of the support: draw again
      for (int attempt = 0; attempt < 8; attempt++) {
        IExpr u = F.num(random.nextDouble());
        IExpr sample = quantile.isPresent()
            ? realSample(engine.evaluate(F.subst(quantile, probability, u)), engine)
            : quantileSample(evaluator, dist, u, engine);
        if (sample.isPresent()) {
          return sample;
        }
      }
      throw new NoSampleException();
    }

    /** The quantile for the probability <code>u</code> or {@link F#NIL} if it isn't real. */
    private static @AllowNIL IExpr quantileSample(ICDF evaluator, IAST dist, IExpr u, EvalEngine engine) {
      IExpr quantile = evaluator.inverseCDF(dist, u, engine);
      if (quantile.isNIL()) {
        return F.NIL;
      }
      return realSample(engine.evaluate(quantile), engine);
    }

    /** The sample as a real number, or {@link F#NIL} if it isn't one. */
    private static @AllowNIL IExpr realSample(IExpr sample, EvalEngine engine) {
      if (!sample.isReal() && sample.isNumericFunction(true)) {
        sample = engine.evalN(sample);
      }
      return sample.isReal() ? sample : F.NIL;
    }

    /**
     * Print the <code>udist</code> message:
     *
     * <p>
     * <code>The specification `1` is not a random distribution recognized by the system.</code>
     *
     * @param head
     * @param ast
     * @param dist
     * @param engine
     * @return
     */
    private static IExpr printMessageUdist(ISymbol head, final IAST ast, IAST dist,
        EvalEngine engine) {
      // The specification `1` is not a random distribution recognized by the system.
      // if (head.getSymbolName().toLowerCase(Locale.US).endsWith("distribution")) {
      return Errors.printMessage(ast.topHead(), "udist", F.list(dist), engine);
      // }
      // return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    private static IAST createTensorRecursive(int[] indx, int offset, IASTAppendable list,
        Supplier<IExpr> s) {
      if (indx.length <= offset) {
        list.append(s.get());
        return list;
      }
      IASTAppendable subList = F.ListAlloc(indx[offset]);
      for (int i = 1; i <= indx[offset]; i++) {
        createTensorRecursive(indx, offset + 1, subList, s);
      }
      list.append(subList);
      return subList;
    }
  }


  /**
   *
   *
   * <pre>
   * Rescale(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>Rescale(list,{Min(list), Max(list)})</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Rescale(x,{xmin, xmax})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>x/(xmax-xmin)-xmin/(xmax-xmin)</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Rescale(x,{xmin, xmax},{ymin, ymax})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>(x*(ymax-ymin))/(xmax-xmin)-(xmin*ymax-xmax*ymin)/(xmax-xmin)</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Rescale({a,b})
   * {a/(Max(a,b)-Min(a,b))-Min(a,b)/(Max(a,b)-Min(a,b)),b/(Max(a,b)-Min(a,b))-Min(a,b)/(Max(a,b)-Min(a,b))}
   *
   * &gt;&gt; Rescale({1, 2, 3, 4, 5}, {-100, 100})
   * {101/200,51/100,103/200,13/25,21/40}
   *
   * &gt;&gt; Rescale(x,{xmin, xmax},{ymin, ymax})
   * (x*(ymax-ymin))/(xmax-xmin)-(xmin*ymax-xmax*ymin)/(xmax-xmin)
   * </pre>
   */
  private static final class Rescale extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST dense = SparseArrayExpr.withDenseArguments(ast);
      if (dense.isPresent()) {
        return dense;
      }
      IExpr x = ast.arg1();
      if (ast.size() == 2 && x.isList()) {
        IExpr min = S.Min.of(engine, x);
        IExpr max = S.Max.of(engine, x);
        return rescale(x, min, max, engine);
      }
      if (ast.size() >= 3) {
        if (ast.arg2().isList2()) {
          IAST list1 = (IAST) ast.arg2();
          IExpr min = list1.arg1();
          IExpr max = list1.arg2();
          if (ast.size() == 4) {
            if (ast.arg3().isList2()) {
              IAST list2 = (IAST) ast.arg3();
              IExpr ymin = list2.arg1();
              IExpr ymax = list2.arg2();
              if (engine.evaluate(F.Subtract(max, min)).isZero()) {
                return rescaleEmptyRange(x, min, ymin, engine);
              }
              // (x*(ymax - ymin))/(max - min) - (min*ymax - max*ymin)/(max - min)
              final IExpr inverseDifference = F.Power(F.Plus(max, F.Negate(min)), -1);
              return engine.evaluate(mapElements(x, min, max, ymin, ymax,
                  element -> F.Plus(
                      F.Times(element, inverseDifference, F.Plus(ymax, F.Negate(ymin))),
                      F.Times(F.CN1, inverseDifference,
                          F.Plus(F.Times(min, ymax), F.Times(F.CN1, max, ymin))))));
            }
            return F.NIL;
          }
          return rescale(x, min, max, engine);
        }
        return F.NIL;
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    private static IExpr rescale(IExpr x, IExpr min, IExpr max, EvalEngine engine) {
      IExpr difference = engine.evaluate(F.Subtract(max, min));
      if (difference.isZero()) {
        return rescaleEmptyRange(x, min, F.C0, engine);
      }
      IExpr inverseDifference = engine.evaluate(F.Power(difference, -1));
      // x/(max - min) - min/(max - min)
      return mapElements(x, min, max, F.C0, F.C1, element -> F.Plus(
          F.Times(element, inverseDifference), F.Times(F.CN1, min, inverseDifference)));
    }

    /**
     * Rescale for the range <code>{min, min}</code>: its only point becomes the lower end
     * <code>ymin</code> of the target range, for another number there is no value.
     */
    private static IExpr rescaleEmptyRange(IExpr x, IExpr min, IExpr ymin, EvalEngine engine) {
      if (x.isList()) {
        return ((IAST) x).map(element -> rescaleEmptyRange(element, min, ymin, engine));
      }
      final IExpr distance = engine.evaluate(F.Subtract(x, min));
      if (distance.isZero()) {
        return distance.isInexactNumber() ? engine.evalN(ymin) : ymin;
      }
      return distance.isNumericFunction(true) ? F.CComplexInfinity : S.Indeterminate;
    }

    /**
     * The rescaled value of each element of the (nested) list <code>x</code>, or of <code>x</code>
     * itself. An element which is the lower or the upper end of the range is rescaled to the lower or
     * upper end of the target range exactly, and not to an expression with that value which a
     * function like <code>Floor</code> would have to tell from it numerically. An inexact element
     * is rescaled to an inexact number.
     */
    private static IExpr mapElements(IExpr x, IExpr min, IExpr max, IExpr ymin, IExpr ymax,
        Function<IExpr, IExpr> rescaled) {
      if (x.isList()) {
        return ((IAST) x).map(element -> mapElements(element, min, max, ymin, ymax, rescaled));
      }
      if (x.isFree(e -> e.isInexactNumber(), false)) {
        if (x.equals(min)) {
          return ymin;
        }
        if (x.equals(max)) {
          return ymax;
        }
      }
      return rescaled.apply(x);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  private static final class RootMeanSquare extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1 instanceof SparseArrayExpr) {
        final SparseArrayExpr array = (SparseArrayExpr) arg1;
        final SparseArrayExpr columns = array.getDimension().length != 2 ? null
            : array.reduceLevels(new int[] {1},
                column -> engine.evaluate(rootMeanSquareVector((IAST) column.normal(false))));
        return columns != null ? columns.normal(false)
            : SparseArrayExpr.evalNormal(ast, false, engine);
      }
      if (arg1.isList()) {
        IAST list = (IAST) arg1;
        if (list.isEmpty()) {
          return F.NIL;
        }
        int[] matrix = list.isMatrix();
        if (matrix != null) {
          if (matrix[1] == 0) {
            return F.NIL;
          }
          IASTAppendable[] columnElements = new IASTAppendable[matrix[1]];
          for (int i = 0; i < matrix[1]; i++) {
            columnElements[i] = F.ast(S.List, matrix[0] * matrix[1]);
          }
          for (int j = 1; j <= matrix[1]; j++) {
            IASTAppendable rootMeanList = columnElements[j - 1];
            for (int i = 1; i <= matrix[0]; i++) {
              IAST row = (IAST) list.get(i);
              rootMeanList.append(row.get(j));
            }
          }
          IASTAppendable result = F.ListAlloc(matrix[1]);
          for (int i = 0; i < matrix[1]; i++) {
            result.append(rootMeanSquareVector(columnElements[i]));
          }
          return result;
        } else {
          return rootMeanSquareVector(list);
        }
      }
      return F.NIL;
    }

    private static IExpr rootMeanSquareVector(IAST list) {
      if (list.isRealVector()) {
        double[] doubleVector = list.toDoubleVector();
        int exponent = squareSafeExponent(doubleVector);
        if (exponent != 0) {
          // the squares would underflow or overflow
          double quadraticMean =
              new DescriptiveStatistics(scaled(doubleVector, exponent)).getQuadraticMean();
          return F.num(Math.scalb(quadraticMean, exponent));
        }
        DescriptiveStatistics descriptiveStatistics = new DescriptiveStatistics(doubleVector);
        double quadraticMean = descriptiveStatistics.getQuadraticMean();
        if (Double.isFinite(quadraticMean)) {
          return F.num(quadraticMean);
        }
        // the squares overflowed: Power carries them over to arbitrary precision
        return F.Times(F.Power(F.sum(i -> F.Power(list.get(i), F.C2), 1, list.argSize()), F.C1D2),
            F.Power(F.ZZ(list.argSize()), F.CN1D2));
      }
      IExpr sum = F.sum(i -> list.get(i).times(list.get(i)), 1, list.argSize());
      return F.Times(F.Power(sum, F.C1D2), F.Power(F.ZZ(list.argSize()), F.CN1D2));
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }


  /**
   *
   *
   * <pre>
   * Skewness(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives Pearson's moment coefficient of skewness for $list$ (a measure for estimating the
   * symmetry of a distribution).
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt;&gt; Skewness({1.1, 1.2, 1.4, 2.1, 2.4})
   * 0.40704
   * </pre>
   */
  private static final class Skewness extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isList()) {
        IAST list = (IAST) ast.arg1();
        IAST scaledList = squareSafeVector(list);
        if (scaledList != null) {
          // the skewness doesn't depend on the scale of the data
          return F.unaryAST1(S.Skewness, scaledList);
        }
        return F.Divide(F.CentralMoment(list, 3), F.Power(F.CentralMoment(list, 2), F.C3D2));
      }
      if (arg1.isAST()) {
        IAST dist = (IAST) arg1;
        if (TransformedDistributionMoments.isTransformed(dist)) {
          return standardizedMoment(dist, 3, engine);
        }
        if (hasInvalidParameters(dist, engine)) {
          return F.NIL;
        }
        IStatistics distribution = dist.headInstanceOf(IStatistics.class);
        if (distribution != null) {
          final IExpr skewness = distribution.skewness(dist);
          if (skewness.isPresent()) {
            return skewness;
          }
          final IAST checked = distribution instanceof IDistribution
              ? ((IDistribution) distribution).checkParameters(dist)
              : dist;
          return checked.isPresent() ? StandardizedMoments.skewness(checked) : F.NIL;
        }
        final IDistribution other = dist.headInstanceOf(IDistribution.class);
        if (other != null) {
          final IAST checked = other.checkParameters(dist);
          return checked.isPresent() ? StandardizedMoments.skewness(checked) : F.NIL;
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  /**
   *
   *
   * <pre>
   * StandardDeviation(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the standard deviation of <code>list</code>. <code>list</code> may consist of
   * numerical values or symbols. Numerical values may be real or complex.
   *
   * </blockquote>
   *
   * <p>
   * <code>StandardDeviation({{a1, a2, ...}, {b1, b2, ...}, ...})</code> will yield <code>
   * {StandardDeviation({a1, b1, ...}, StandardDeviation({a2, b2, ...}), ...}</code>.
   *
   * <p>
   * <code>StandardDeviation</code> can be applied to the following distributions:
   *
   * <blockquote>
   *
   * <p>
   * <a href="BernoulliDistribution.md">BernoulliDistribution</a>,
   * <a href="BinomialDistribution.md">BinomialDistribution</a>,
   * <a href="DiscreteUniformDistribution.md">DiscreteUniformDistribution</a>,
   * <a href="ErlangDistribution.md">ErlangDistribution</a>,
   * <a href="ExponentialDistribution.md">ExponentialDistribution</a>,
   * <a href="FrechetDistribution.md">FrechetDistribution</a>,
   * <a href="GammaDistribution.md">GammaDistribution</a>,
   * <a href="GeometricDistribution.md">GeometricDistribution</a>,
   * <a href="GumbelDistribution.md">GumbelDistribution</a>,
   * <a href="HypergeometricDistribution.md">HypergeometricDistribution</a>,
   * <a href="LogNormalDistribution.md">LogNormalDistribution</a>,
   * <a href="NakagamiDistribution.md">NakagamiDistribution</a>,
   * <a href="NormalDistribution.md">NormalDistribution</a>,
   * <a href="PoissonDistribution.md">PoissonDistribution</a>,
   * <a href="StudentTDistribution.md">StudentTDistribution</a>,
   * <a href="WeibullDistribution.md">WeibullDistribution</a>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; StandardDeviation({1, 2, 3})
   * 1
   *
   * &gt;&gt; StandardDeviation({7, -5, 101, 100})
   * Sqrt(13297)/2
   *
   * &gt;&gt; StandardDeviation({a, a})
   * 0
   *
   * &gt;&gt; StandardDeviation({{1, 10}, {-1, 20}})
   * {Sqrt(2),5*Sqrt(2)}
   *
   * &gt;&gt; StandardDeviation(LogNormalDistribution(0, 1))
   * Sqrt((-1+E)*E)
   * </pre>
   */
  private static final class StandardDeviation extends AbstractFunctionEvaluator {


    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (isWeightedDataOfLists(arg1)) {
        final IAST[] weighted = weightedDataLists(arg1, engine);
        if (weighted == null) {
          return F.NIL;
        }
        final IExpr variance = weightedVariance(weighted[0], weighted[1], engine);
        return variance.isPresent() ? F.Sqrt(variance) : F.NIL;
      }
      if (arg1.isSparseArray()) {
        arg1 = arg1.normal(false);
      }
      if (arg1.isList()) {
        IAST list = (IAST) arg1;
        int[] dim = list.isMatrix();
        if (dim == null) {
          int length = list.isVector();
          if (length > 1) {
            if (arg1.isRealVector()) {
              double[] values = list.toDoubleVector();
              if (values == null) {
                return F.NIL;
              }
              org.hipparchus.stat.descriptive.moment.StandardDeviation sd =
                  new org.hipparchus.stat.descriptive.moment.StandardDeviation();
              int exponent = squareSafeExponent(values);
              if (exponent != 0) {
                // squares of the deviations would underflow or overflow
                double deviation = sd.evaluate(scaled(values, exponent));
                return F.num(Math.scalb(deviation, exponent));
              }
              double deviation = sd.evaluate(values);
              if (Double.isFinite(deviation)) {
                return F.num(deviation);
              }
              // the squares overflowed
              return F.Sqrt(Covariance.realCovarianceByEvaluator(list, list, engine));
            }
            return standardDeviation(arg1);
          }
          IntArrayList dimensions = LinearAlgebraUtil.dimensions(list);
          if (dimensions.size() > 2) {
            return F.ArrayReduce(S.StandardDeviation, list, F.C1);
          }
          // The argument `1` should have at least `2` elements.
          return Errors.printMessage(S.StandardDeviation, "shlen", F.List(list, F.stringx("two")));
        }
        return arg1.mapMatrixColumns(dim, x -> F.StandardDeviation(x)).normal(false);
      } else if (arg1.isAssociation()) {
        IAssociation assoc = (IAssociation) arg1;
        int[] dim = assoc.isAssociationMatrix();
        if (dim == null) {
          int vectorLength = assoc.isAssociationVector();
          if (vectorLength > 0) {
            if (vectorLength > 1) {
              IAST list = Convert.assoc2List(assoc);
              return F.Sqrt(F.Variance(list));
            }
            // The argument `1` should have at least `2` elements.
            return Errors.printMessage(S.StandardDeviation, "shlen", F.List(assoc, F.stringx("two")));
          }
          // Rectangular array expected at position `1` in `2`.
          return Errors.printMessage(S.StandardDeviation, "rectt", F.List(F.C1, ast));
        }
        return arg1.mapMatrixColumns(dim, x -> F.StandardDeviation(x));
      } else if (arg1.isDistribution()) {
        IAST dist = (IAST) arg1;
        if (hasInvalidParameters(dist, engine)) {
          return F.NIL;
        }
        IStatistics stat = dist.headInstanceOf(IStatistics.class);
        if (stat != null) {
          IExpr result = stat.standardDeviation(dist);
          if (result.isPresent()) {
            return result;
          }
          result = Variance.numericVariance(dist, engine);
          if (result.isPresent()) {
            return F.Sqrt(result);
          }
        }
        return standardDeviation(arg1);
      } else if (arg1.isAST(S.TransformedDistribution, 3)) {
        IExpr variance = TransformedDistributionMoments.variance(arg1, engine);
        return variance.isPresent() ? F.Sqrt(variance) : F.NIL;
      } else if (arg1.isNumber()) {
        // Rectangular array expected at position `1` in `2`.
        return Errors.printMessage(S.StandardDeviation, "rectt", F.List(F.C1, ast));
      }
      return F.NIL;
    }

    private static IAST standardDeviation(IExpr expr) {
      return F.Sqrt(F.Variance(expr));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      super.setUp(newSymbol);
    }
  }


  private static final class Standardize extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      final IExpr f1 = ast.getArg(2, S.Mean);
      final IExpr f2 = ast.getArg(3, S.StandardDeviation);
      if (arg1.isSparseArray()) {
        arg1 = arg1.normal(false);
      }
      int[] dim = arg1.isMatrix();
      if (dim == null && (!arg1.isList() || ((IAST) arg1).exists(x -> x.isList()))) {
        return F.NIL;
      }
      // the columns of a matrix are standardized one by one
      final IExpr columnList = dim != null ? F.Transpose(arg1).eval(engine) : F.list(arg1);
      if (!columnList.isList()) {
        return F.NIL;
      }
      final IAST columns = (IAST) columnList;
      final boolean constantZeroScale = isConstantZero(f2, engine);
      final IExpr[] locations = new IExpr[columns.argSize()];
      final IExpr[] scales = new IExpr[columns.argSize()];
      boolean invalidLocation = false;
      boolean invalidScale = false;
      for (int i = 1; i < columns.size(); i++) {
        scales[i - 1] = engine.evaluateNIL(F.unaryAST1(f2, columns.get(i)));
        if (scales[i - 1].isNIL()) {
          // the scale function stays unevaluated
          return F.NIL;
        }
        locations[i - 1] = engine.evaluate(F.unaryAST1(f1, columns.get(i)));
        invalidLocation |= locations[i - 1].isList();
        invalidScale |= scales[i - 1].isList() //
            || (!constantZeroScale && scales[i - 1].isZero());
      }
      if (invalidLocation) {
        // The location function `1` evaluated to a list.
        return Errors.printMessage(S.Standardize, dim != null ? "loc2" : "loc", F.list(f1),
            engine);
      }
      if (invalidScale) {
        // The scale function `1` evaluated to a list or zero.
        return Errors.printMessage(S.Standardize, dim != null ? "scl2" : "scl", F.list(f2),
            engine);
      }
      final IASTAppendable result = F.ListAlloc(columns.argSize());
      for (int i = 1; i < columns.size(); i++) {
        // a zero scale gives its reciprocal ComplexInfinity once, which multiplies every element
        final IExpr reciprocal = engine.evaluate(F.Power(scales[i - 1], F.CN1));
        result.append(engine.evaluate(F.Times(F.Subtract(columns.get(i), locations[i - 1]), //
            reciprocal)));
      }
      return dim != null ? F.Transpose(result) : result.arg1();
    }

    /**
     * Whether <code>scaleFunction</code> is a pure function whose body is zero, like
     * <code>(0&amp;)</code>. Dividing by its value gives <code>ComplexInfinity</code>; a scale which
     * is zero for the data only is rejected.
     */
    private static boolean isConstantZero(IExpr scaleFunction, EvalEngine engine) {
      if (scaleFunction.isFunction() && scaleFunction.argSize() <= 2) {
        final IExpr body = scaleFunction.argSize() == 1 ? scaleFunction.first()
            : scaleFunction.second();
        return engine.evalQuiet(F.Expand(body)).isZero();
      }
      return false;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }


  private static final class SurvivalFunction extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1() && ast.first().isAST()) {
        IAST dist = (IAST) ast.arg1();
        if (dist.isDistribution()) {
          if (hasInvalidParameters(dist, engine)) {
            return F.NIL;
          }
          IExpr closedForm = closedForm(dist, F.Slot1, engine);
          if (closedForm.isPresent()) {
            return IPDF.operatorForm(closedForm);
          }
          return IPDF.operatorForm(complementOfCDF(dist, F.Slot1, engine));
        }
        return F.NIL;
      }
      if (ast.isAST2() && ast.first().isAST()) {
        IAST dist = (IAST) ast.arg1();
        if (dist.isDistribution()) {
          if (hasInvalidParameters(dist, engine)) {
            return F.NIL;
          }
          if (ast.arg2().isList()) {
            return ast.arg2().mapThread(ast, 2);
          }
          if (ast.arg2().isString()) {
            return F.NIL;
          }
          if (ast.arg2().isInfinity() || ast.arg2().isNegativeInfinity()) {
            final ICDF evaluator = dist.headInstanceOf(ICDF.class);
            if (evaluator != null && CDF.isValidUnivariate(evaluator, dist, engine)) {
              return ast.arg2().isInfinity() ? F.C0 : F.C1;
            }
          }
          IExpr closedForm = closedForm(dist, ast.arg2(), engine);
          if (closedForm.isPresent()) {
            return closedForm;
          }
          return complementOfCDF(dist, ast.arg2(), engine);
        }
        return F.NIL;
      }
      return F.NIL;
    }

    /**
     * <code>1 - CDF(dist, x)</code>, with the values of a piecewise defined distribution function
     * subtracted one by one and written without a difference where a complementary function exists:
     * the difference has no digits left where the distribution function is nearly 1.
     */
    private static IExpr complementOfCDF(IAST dist, IExpr x, EvalEngine engine) {
      ISymbol t = F.Dummy("t");
      // the exact value of a discrete distribution function at a number is a finite sum
      final IExpr difference = F.Expand(F.Subtract(F.C1, F.CDF(dist, x)));
      if (x.isDirectedInfinity()
          || x.isNumber() && x.isExactNumber() && !dist.isContinuousDistribution()) {
        return difference;
      }
      IExpr cdf = engine.evalQuiet(F.CDF(dist, t));
      if (!cdf.isFree(S.CDF)) {
        return difference;
      }
      IExpr survival;
      if ((cdf.isAST(S.Piecewise, 2) || cdf.isAST(S.Piecewise, 3)) && cdf.first().isList()
          && ((IAST) cdf.first()).forAll(b -> b.isList2())) {
        IAST branches = ((IAST) cdf.first())
            .map(b -> F.list(engine.evaluate(complement(b.first(), t, engine)), b.second()), 1);
        IExpr rest = cdf.isAST2() ? cdf.second() : F.C0;
        survival = F.Piecewise(branches, engine.evaluate(complement(rest, t, engine)));
      } else {
        survival = complement(cdf, t, engine);
      }
      IExpr result = F.subst(survival, t, x);
      if (x.isInexactNumber() || !dist.isFree(y -> y.isInexactNumber(), false)) {
        // the exact 1 or 0 outside of the support is an approximate number here
        result = engine.evaluate(result);
        return result.isExactNumber() && result.isReal() ? F.num(((IReal) result).doubleValue()) : result;
      }
      return result;
    }

    /** <code>1 - p</code> for a value <code>p</code> of a distribution function. */
    private static IExpr complement(IExpr p, IExpr t, EvalEngine engine) {
      IExpr difference = F.Subtract(F.C1, p);
      if (p.isAST(S.Erf, 2)) {
        return F.Erfc(p.first());
      }
      if (p.isAST(S.GammaRegularized, 4) && p.second().isZero()) {
        return F.GammaRegularized(p.first(), ((IAST) p).arg3());
      }
      if (p.isAST(S.BetaRegularized, 4)) {
        IAST beta = (IAST) p;
        return F.BetaRegularized(F.Together(F.Subtract(F.C1, beta.arg1())), beta.arg3(),
            beta.arg2());
      }
      if (p.isPower() && p.exponent().isMinusOne() && p.base().isPlus2() && p.base().first().isOne()
          && p.base().second().isPower() && p.base().second().base() == S.E) {
        // 1/(1+E^(-x)) is 1-1/(1+E^x)
        return F.Power(
            F.Plus(F.C1, F.Exp(F.Expand(F.Negate(p.base().second().exponent())))), F.CN1);
      }
      if (p.isTimes2() && p.first().equals(F.C1D2)) {
        IExpr factor = p.second();
        if (factor.isAST(S.Erfc, 2)) {
          return F.Times(F.C1D2, F.Erfc(F.Negate(factor.first())));
        }
        if (factor.isPlus2() && factor.first().isOne()) {
          return F.Times(F.C1D2, complement(factor.second(), t, engine));
        }
      }
      if (!p.isNumber() && p.isPolynomial(F.list(t)) && p.isFree(IExpr::isInexactNumber, false)) {
        return F.Factor(difference);
      }
      if (p.isPlus()) {
        int erf = ((IAST) p).indexOf(x -> x.isAST(S.Erf, 2));
        if (erf > 0) {
          // 1-(Erf(x)+r) is Erfc(x)-r
          return F.Expand(F.Subtract(F.Erfc(((IAST) p).get(erf).first()), ((IAST) p).splice(erf)));
        }
      }
      return F.Expand(difference);
    }

    /**
     * Ask the distribution for a dedicated closed form of the survival function, which is usually
     * much simpler than the literal <code>1 - CDF(dist, x)</code>.
     */
    private static @AllowNIL IExpr closedForm(IAST dist, IExpr x, EvalEngine engine) {
      ICDF cdf = dist.headInstanceOf(ICDF.class);
      if (cdf != null) {
        IAST checked = cdf.checkParameters(dist);
        if (checked.isPresent()) {
          return cdf.survivalFunction(checked, x, engine);
        }
      }
      return F.NIL;
    }
  }


  private static final class TTest extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // the mean, or the difference of the two means, of the null hypothesis
      double mu = 0.0;
      if (ast.isAST2() && ast.arg2() != S.Automatic) {
        IReal hypothesis = ast.arg2().evalReal();
        if (hypothesis == null) {
          return F.NIL;
        }
        mu = hypothesis.doubleValue();
      }
      IExpr arg1 = ast.arg1();
      if (arg1.isList2()) {
        IAST list = (IAST) arg1;
        int dimension1 = list.first().isVector();
        if (dimension1 > 0) {
          int dimension2 = list.second().isVector();
          if (dimension2 > 0) {
            double[] vector1 = list.first().toDoubleVector();
            if (vector1 != null) {
              double[] vector2 = list.second().toDoubleVector();
              if (vector2 != null) {
                if (vector1.length <= 1 || vector2.length <= 1) {
                  // The argument `1` at position `2` should be a rectangular array of real
                  // numbers with length greater than the dimension of the array or two such arrays
                  // with
                  // of equal dimension.
                  return Errors.printPositionMessage(ast.topHead(), "rctndm1", ast, 1, engine);
                }
                org.hipparchus.stat.inference.TTest tTest =
                    new org.hipparchus.stat.inference.TTest();
                if (mu != 0.0) {
                  vector1 = vector1.clone();
                  for (int i = 0; i < vector1.length; i++) {
                    vector1[i] -= mu;
                  }
                }
                double value = tTest.homoscedasticTTest(vector1, vector2);
                return F.num(value);
              }
            }
          }
        }
        return F.NIL;
      }
      int dimension = arg1.isVector();
      if (dimension > 0) {
        double[] vector = arg1.toDoubleVector();
        if (vector != null) {
          if (vector.length <= 1) {
            // The argument `1` at position `2` should be a rectangular array of real
            // numbers with length greater than the dimension of the array or two such arrays with
            // of equal dimension.
            return Errors.printPositionMessage(ast.topHead(), "rctndm1", ast, 1, engine);
          }

          org.hipparchus.stat.inference.TTest tTest = new org.hipparchus.stat.inference.TTest();
          double value = tTest.tTest(mu, vector);
          return F.num(value);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  /**
   *
   *
   * <pre>
   * Variance(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the variance of <code>list</code>. <code>list</code> may consist of numerical values
   * or symbols. Numerical values may be real or complex.
   *
   * </blockquote>
   *
   * <p>
   * <code>Variance({{a1, a2, ...}, {b1, b2, ...}, ...})</code> will yield <code>
   * {Variance({a1, b1, ...}, Variance({a2, b2, ...}), ...}</code>.
   *
   * <p>
   * <code>Variance</code> can be applied to the following distributions:
   *
   * <blockquote>
   *
   * <p>
   * <a href="BernoulliDistribution.md">BernoulliDistribution</a>,
   * <a href="BinomialDistribution.md">BinomialDistribution</a>,
   * <a href="DiscreteUniformDistribution.md">DiscreteUniformDistribution</a>,
   * <a href="ErlangDistribution.md">ErlangDistribution</a>,
   * <a href="ExponentialDistribution.md">ExponentialDistribution</a>,
   * <a href="FrechetDistribution.md">FrechetDistribution</a>,
   * <a href="GammaDistribution.md">GammaDistribution</a>,
   * <a href="GeometricDistribution.md">GeometricDistribution</a>,
   * <a href="GumbelDistribution.md">GumbelDistribution</a>,
   * <a href="HypergeometricDistribution.md">HypergeometricDistribution</a>,
   * <a href="LogNormalDistribution.md">LogNormalDistribution</a>,
   * <a href="NakagamiDistribution.md">NakagamiDistribution</a>,
   * <a href="NormalDistribution.md">NormalDistribution</a>,
   * <a href="PoissonDistribution.md">PoissonDistribution</a>,
   * <a href="StudentTDistribution.md">StudentTDistribution</a>,
   * <a href="WeibullDistribution.md">WeibullDistribution</a>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Variance({1, 2, 3})
   * 1
   *
   * &gt;&gt; Variance({7, -5, 101, 3})
   * 7475/3
   *
   * &gt;&gt; Variance({1 + 2*I, 3 - 10*I})
   * 74
   *
   * &gt;&gt; Variance({a, a})
   * 0
   *
   * &gt;&gt; Variance({{1, 3, 5}, {4, 10, 100}})
   * {9/2,49/2,9025/2}
   * </pre>
   */
  private static final class Variance extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (isWeightedDataOfLists(arg1)) {
        final IAST[] weighted = weightedDataLists(arg1, engine);
        return weighted == null ? F.NIL : weightedVariance(weighted[0], weighted[1], engine);
      }
      if (arg1.isSparseArray()) {
        // FieldVector<IExpr> vector = ((ISparseArray) arg1).toFieldVector(false);
        // if (vector != null) {
        // return ;
        // }
        // FieldMatrix<IExpr> matrix = ((ISparseArray) arg1).toFieldMatrix(false);
        arg1 = arg1.normal(false);
      }
      try {
        if (arg1.isList()) {
          IAST list1 = (IAST) arg1;
          int[] matrixDimensions = list1.isMatrix();
          if (matrixDimensions != null) {
            if (list1.isRealMatrix() && hasInexactColumns(list1, matrixDimensions[1])) {
              double[][] matrix = list1.toDoubleMatrix(true);
              if (matrix == null) {
                return F.NIL;
              }
              matrix = Convert.toDoubleTransposed(matrix);
              double[] result = new double[matrixDimensions[1]];
              for (int i = 0; i < matrix.length; i++) {
                result[i] = StatUtils.variance(matrix[i]);
              }
              return new ASTRealVector(result, false);
            }
            return F.mapRange(1, matrixDimensions[1] + 1, i -> {
              final int ii = i;
              IASTAppendable list = F.ListAlloc(matrixDimensions[1])
                  .appendArgs(matrixDimensions[0] + 1, j -> list1.getPart(j, ii));
              return F.Variance(list);
            });
          }

          int vectorLength = list1.isVector();
          if (vectorLength >= 0) {
            if (vectorLength > 1) {
              if (list1.isRealVector()) {
                double[] values = list1.toDoubleVector();
                if (values == null) {
                  return F.NIL;
                }
                double variance = StatUtils.variance(values);
                if (Double.isFinite(variance)) {
                  return F.num(variance);
                }
                // the squares overflowed
                return Covariance.realCovarianceByEvaluator(list1, list1, engine);
              }
              return complexVariance(list1, vectorLength, engine);
            }
            // The argument `1` should have at least `2` elements.
            return Errors.printMessage(S.Variance, "shlen", F.List(list1, F.stringx("two")));
          }
        } else if (arg1.isAssociation()) {
          IAssociation assoc = (IAssociation) arg1;
          int[] dim = assoc.isAssociationMatrix();
          if (dim == null) {
            int vectorLength = assoc.isAssociationVector();
            if (vectorLength > 0) {
              if (vectorLength > 1) {
                IAST list = Convert.assoc2List(assoc);
                return complexVariance(list, vectorLength, engine);
              }
              // The argument `1` should have at least `2` elements.
              return Errors.printMessage(S.Variance, "shlen", F.List(assoc, F.stringx("two")));
            }
            // Rectangular array expected at position `1` in `2`.
            return Errors.printMessage(S.Variance, "rectt", F.List(F.C1, ast));
          }
          return F.mapRange(1, dim[1] + 1, i -> {
            final int ii = i;
            IASTAppendable list =
                F.ListAlloc(dim[1] + dim[0]).appendArgs(dim[0] + 1, j -> assoc.getPart(j, ii));
            return F.Variance(list);
          });

        } else if (arg1.isAST(S.TransformedDistribution, 3)) {
          return TransformedDistributionMoments.variance(arg1, engine);
        } else if (RandomVariables.isMixture(arg1)) {
          return RandomVariables.mixtureVariance(arg1, engine);
        } else if (arg1.isAST()) {
          IAST dist = (IAST) arg1;
          if (hasInvalidParameters(dist, engine)) {
            return F.NIL;
          }
          if (dist.isAST(S.LandauDistribution)) {
            // the integral diverges
            return S.Indeterminate;
          }
          IStatistics distribution = dist.headInstanceOf(IStatistics.class);
          if (distribution != null) {
            IExpr variance = distribution.variance(dist);
            if (variance.isPresent()) {
              return variance;
            }
            return numericVariance(dist, engine);
          }
        } else if (arg1.isNumber()) {
          // Rectangular array expected at position `1` in `2`.
          return Errors.printMessage(S.Variance, "rectt", F.List(F.C1, ast));
        }
        final IntList dimensions =
            LinearAlgebraUtil.dimensions(arg1, S.List, Integer.MAX_VALUE, false);
        if (dimensions.size() >= 2) {
          return F.ArrayReduce(S.Variance, arg1, F.C1);
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return Errors.printMessage(S.Variance, rex, engine);
      }

      return F.NIL;
    }

    /**
     * Whether every column has an inexact number. The variance of a column with exact numbers only
     * is exact, whatever the other columns are.
     */
    private static boolean hasInexactColumns(IAST matrix, int columns) {
      if (matrix instanceof ASTRealMatrix) {
        return true;
      }
      for (int j = 1; j <= columns; j++) {
        final int column = j;
        if (!matrix.exists(row -> ((IAST) row).get(column).isInexactNumber())) {
          return false;
        }
      }
      return true;
    }

    /**
     * The variance of data which aren't all machine numbers. The variance of complex numbers is
     * real, the products of inexact ones leave an imaginary part of the size of the rounding error.
     */
    private static IExpr complexVariance(IAST data, int length, EvalEngine engine) {
      final IExpr variance = Covariance.vectorCovarianceSymbolic(data, data, length);
      if (!data.exists(IExpr::isInexactNumber)
          || !data.forAll(x -> x.isNumericFunction(true))) {
        return variance;
      }
      final IExpr value = engine.evaluate(variance);
      return value instanceof IComplexNum ? ((IComplexNum) value).re() : value;
    }

    /**
     * <code>NExpectation((x-Mean(dist))^2, x \[Distributed] dist)</code> for a distribution which
     * has no closed form variance.
     *
     * <p>
     * Only used in numeric mode, so a distribution with symbolic parameters keeps returning
     * unevaluated instead of a number which its parameters don't justify.
     *
     * @return {@link F#NIL} if the mean or the quadrature doesn't produce a real number
     */
    private static @AllowNIL IExpr numericVariance(IAST dist, EvalEngine engine) {
      if (!engine.isNumericMode()) {
        return F.NIL;
      }
      IExpr mean = engine.evalN(S.Mean.ofNIL(engine, dist));
      if (!mean.isReal()) {
        return F.NIL;
      }
      ISymbol x = F.Dummy("x");
      IExpr result = engine.evaluate(
          F.binaryAST2(S.NExpectation, F.Sqr(F.Subtract(x, mean)), F.Distributed(x, dist)));
      return result.isReal() ? result : F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

  }


  /**
   * Returns an array of random deviates from the given unary function.
   *
   * @param function the unary function to sample from
   * @param size the number of values to return
   * @return an array of {@code size} values following the given unary function distribution
   */
  // private static double[] nextDeviates(Random random, DoubleUnaryOperator function, int size) {
  // double[] out = new double[size];
  // for (int i = 0; i < size; i++) {
  // double p = random.nextDouble();
  // out[i] = function.applyAsDouble(p);
  // }
  // return out;
  // }

  /**
   * Interpolate between two neighbouring order statistics without forming a difference that can
   * overflow.
   *
   * <p>
   * The textbook form <code>lo + w*(hi-lo)</code> is an identity in exact arithmetic but not in
   * machine arithmetic. When <code>lo</code> and <code>hi</code> straddle zero near the top of the
   * <code>double</code> range, <code>hi-lo</code> rounds to <code>Infinity</code>, and that
   * infinity survives the multiply and the add: <code>Quantile({-1.0*10^308, 1.0*10^308}, 1/2,
   * {{1/2,0},{0,1}})</code> returned <code>Infinity</code> where the answer is <code>0.0</code>. At
   * <code>w == 0</code> the same expression produces <code>0*Infinity</code>, that is
   * <code>Indeterminate</code>, instead of the element it is supposed to select.
   *
   * <p>
   * For a weight in the unit interval this uses the convex combination
   * <code>(1-w)*lo + w*hi</code>, which never forms a quantity larger in magnitude than the two
   * values it interpolates between, and selects the named element outright at either endpoint.
   * Outside the unit interval - which a user supplied <code>{{a,b},{c,d}}</code> permits, though no
   * standard quantile type uses it - the convex form is the unsafe one, because <code>(1-w)</code>
   * and <code>w</code> then have opposite signs and the two products can overflow independently
   * into <code>Infinity + (-Infinity)</code>; the difference form is kept there. Neither form is
   * safe everywhere, so each is used only where it is.
   *
   * <p>
   * Symbolic <code>lo</code>, <code>hi</code> or <code>w</code> also keep the difference form: they
   * cannot overflow, and rewriting them would only churn the printed form of symbolic results.
   *
   * @param lo the lower order statistic
   * @param hi the upper order statistic
   * @param w the interpolation weight
   */
  public static IExpr interpolate(IExpr lo, IExpr hi, IExpr w) {
    if (w.isReal() && lo.isReal() && hi.isReal() && ((IReal) w).isRange(F.C0, F.C1)) {
      if (w.isZero()) {
        return lo;
      }
      if (w.isOne()) {
        return hi;
      }
      return F.Plus(F.Times(F.Subtract(F.C1, w), lo), F.Times(w, hi));
    }
    return F.Plus(lo, F.Times(F.Subtract(hi, lo), w));
  }

  /**
   * The values a statistics function should operate on, as an expression it can walk.
   *
   * <p>
   * An <code>Association</code> contributes its values and drops its keys, a
   * <code>SparseArray</code> its dense form, and a <code>Dataset</code> its rows. Anything else is
   * returned unchanged, so an evaluator can normalize once at its entry and then test for a list
   * without knowing which container it was handed.
   */
  public static IExpr normalizeData(IExpr arg) {
    if (arg.isAssociation()) {
      return ((IAssociation) arg).values();
    }
    if (arg.isSparseArray()) {
      return arg.normal(false);
    }
    if (arg.isAST(S.QuantityArray, 3)) {
      // an array of quantities, which is what the wrapper below and the columnwise branches
      // already know how to walk. A QuantityArray with one unit per column becomes a matrix whose
      // columns are each uniform, so the columnwise recursion handles the units for free.
      IExpr normal = QuantityFunctions.quantityArrayNormal((IAST) arg);
      if (normal.isPresent()) {
        return normal;
      }
    }
    return IASTDataset.normalizeDataset(arg);
  }

  /**
   * Whether every leaf is real-valued, or every leaf is a {@link S#Quantity}.
   *
   * <p>
   * Mixing the two is data this family cannot make sense of:
   * <code>Median({Quantity(1,"Meters"), 2})</code> reports <code>rectn</code>.
   */
  private static boolean isRealOrQuantityData(IExpr data) {
    return data.forAllLeaves(x -> x.isRealResult()) || isQuantityArray(data);
  }

  /**
   * Whether <code>data</code> is a (possibly nested) array whose elements are all quantities.
   *
   * <p>
   * This cannot use <code>forAllLeaves</code>: a <code>Quantity</code> is an AST, so that walk
   * descends past it and tests its magnitude and unit string instead. Here a quantity IS the leaf.
   */
  private static boolean isQuantityArray(IExpr data) {
    if (data.isQuantity()) {
      return true;
    }
    return data.isList() && ((IAST) data).forAll(x -> isQuantityArray(x));
  }

  /** Whether <code>data</code> is a non-empty flat list of quantities. */
  public static boolean isQuantityVector(IExpr data) {
    return data.isList() && data.argSize() > 0 && ((IAST) data).forAll(x -> x.isQuantity());
  }

  /**
   * Evaluate a statistics function on quantity data by converting to one common unit, computing on
   * the plain magnitudes, and re-attaching the unit to the result.
   *
   * <p>
   * Every head in this family answers in the unit of its data - unlike <code>Variance</code>, whose
   * result is squared - so re-attaching a single unit is enough. The magnitudes then travel the
   * ordinary real-number path, which is what keeps the overflow-safe interpolation and the shared
   * sort in play without any of them having to know about units. The result is reported in the unit
   * of the FIRST element, the convention <code>Plus</code> already uses here:
   * <code>Median({Quantity(1,"Meters"), Quantity(300,"Centimeters"), Quantity(2,"Meters")})</code>
   * is <code>Quantity(2,"Meters")</code>.
   *
   * <p>
   * Only a flat list of quantities is handled here. A matrix is left to the columnwise branch of
   * each evaluator, which re-enters this method once per column - which is also what makes a
   * <code>QuantityArray</code> carrying one unit per column come out right.
   *
   * @return {@link F#NIL} when <code>ast.arg1()</code> is not a non-empty flat list of quantities
   */
  public static @AllowNIL IExpr quantityStatistic(IAST ast, EvalEngine engine) {
    if (!isQuantityVector(ast.arg1())) {
      return F.NIL;
    }
    IAST data = (IAST) ast.arg1();
    IAST first = (IAST) data.arg1();
    IExpr unit = first.arg2();
    IASTAppendable magnitudes = F.ListAlloc(data.argSize());
    for (int i = 1; i < data.size(); i++) {
      IAST quantity = (IAST) data.get(i);
      IExpr magnitude =
          org.matheclipse.core.units.QuantityOps.magnitudeInFirstUnit(first, quantity, engine);
      if (magnitude.isNIL()) {
        // `1` and `2` are incompatible units
        return Errors.printMessage(S.Quantity, "compat", F.list(unit, quantity.arg2()), engine);
      }
      magnitudes.append(magnitude);
    }

    IExpr result = engine.evaluate(ast.setAtCopy(1, magnitudes));
    if (result.isList()) {
      IAST list = (IAST) result.normal(false);
      IASTAppendable quantities = F.ListAlloc(list.argSize());
      for (int i = 1; i < list.size(); i++) {
        quantities.append(F.Quantity(list.get(i), unit));
      }
      return quantities;
    }
    // anything else - an unevaluated head, say - is not a magnitude to re-attach a unit to
    return result.isNumber() ? F.Quantity(result, unit) : F.NIL;
  }

  /**
   * The four numbers of a quantile parameterization.
   *
   * <p>
   * Both spellings are accepted: the 2x2 matrix <code>{{a,b},{c,d}}</code>, and the two-element
   * "plot point" form <code>{a,b}</code>, which means <code>{{a,b},{0,1}}</code> - the
   * linear-interpolation family. The pair form is absent from the <code>Quantile</code> reference
   * page and named only in the message text for a malformed specification;
   * <code>Quantile[Range[10],3/10,{1,2}] == 23/5</code> and
   * <code>Quantile[Range[10],7/20,{0,0}] == 7/2</code>, which rule out reading <code>{a,b}</code>
   * as a constant weight - the other reading that fits <code>Quartiles[{1,2,3},{1,2}]</code>.
   *
   * @return <code>{a,b,c,d}</code>, or {@link F#NIL} if <code>spec</code> is neither form
   */
  private static IAST quantileParameters(IExpr spec) {
    int[] dimension = spec.isMatrix();
    if (dimension != null) {
      if (dimension[0] == 2 && dimension[1] == 2) {
        return F.List(spec.first().first(), spec.first().second(), spec.second().first(),
            spec.second().second());
      }
      return F.NIL;
    }
    if (spec.isList2()) {
      return F.List(spec.first(), spec.second(), F.C0, F.C1);
    }
    return F.NIL;
  }

  /**
   * The quantile of an ascending-sorted list under the parameterization <code>{{a,b},{c,d}}</code>:
   * with <code>h = a + (n+b)*q</code> and <code>w = c + d*FractionalPart(h)</code> the result is
   * <code>s[[Floor(h)]]</code> interpolated toward <code>s[[Ceiling(h)]]</code> by <code>w</code>,
   * both indices clamped to the list. At an integer <code>h</code> the two neighbours coincide and
   * the element is selected outright.
   *
   * <p>
   * The result is returned unevaluated, for the engine to evaluate as it does for any other
   * evaluator result.
   *
   * @param s the data, sorted ascending
   * @param length the number of data points
   * @param q the quantile, already checked to lie in <code>[0,1]</code>
   * @return {@link F#NIL} when the point is not computable, for instance when a symbolic parameter
   *         leaves <code>h</code> non-real
   */
  private static @AllowNIL IExpr quantilePoint(IAST s, IInteger length, IReal q, IExpr a, IExpr b, IExpr c,
      IExpr d, EvalEngine engine) {
    // x = a + (length + b) * q
    IExpr x = q.isZero() ? a : S.Plus.of(engine, a, F.Times(F.Plus(length, b), q));
    if (x.isNumIntValue()) {
      int index = x.toIntDefault();
      if (F.isPresent(index)) {
        if (index < 1) {
          index = 1;
        } else if (index > s.argSize()) {
          index = s.argSize();
        }
        return s.get(index);
      }
    }
    if (x.isReal()) {
      IReal xi = (IReal) x;
      int xFloor = xi.floorFraction().toIntDefault();
      int xCeiling = xi.ceilFraction().toIntDefault();
      if (F.isPresent(xFloor) && F.isPresent(xCeiling)) {
        if (xFloor < 1) {
          xFloor = 1;
        }
        if (xFloor > s.argSize()) {
          xFloor = s.argSize();
        }
        if (xCeiling < 1) {
          xCeiling = 1;
        }
        if (xCeiling > s.argSize()) {
          xCeiling = s.argSize();
        }
        // factor = c + d * FractionalPart(x);
        IExpr factor =
            d.isZero() || xi.isZero() ? c : S.Plus.of(engine, c, F.Times(d, xi.fractionalPart()));
        // s[[Floor(x)]] interpolated toward s[[Ceiling(x)]] by factor
        return interpolate(s.get(xFloor), s.get(xCeiling), factor);
      }
    }
    return F.NIL;
  }

  /**
   * The quantile points of one sorted list at every <code>q</code> in <code>qList</code>.
   *
   * <p>
   * Sorting the data and walking its real-number gate dominate the cost of a quantile, and both are
   * independent of <code>q</code>. Re-entering <code>Quantile</code> once per element repeats them:
   * <code>Quartiles</code> used to pay for three sorts and four gate walks to produce three
   * numbers, and <code>InterquartileRange</code> for a fifth gate walk on top of that.
   *
   * @return {@link F#NIL} unless every point is computable, so that a caller can fall back to its
   *         own per-element path without having to reason about a partial result
   */
  private static IAST quantilePoints(IAST s, IInteger length, IAST qList, IExpr a, IExpr b, IExpr c,
      IExpr d, EvalEngine engine) {
    IASTAppendable result = F.ListAlloc(qList.argSize());
    for (int i = 1; i < qList.size(); i++) {
      IExpr q = qList.get(i);
      if (!q.isReal()) {
        return F.NIL;
      }
      IExpr point = quantilePoint(s, length, (IReal) q, a, b, c, d, engine);
      if (point.isNIL()) {
        return F.NIL;
      }
      result.append(point);
    }
    return result;
  }

  /**
   * The median of <code>values</code>, which is sorted in place.
   *
   * <p>
   * Replaces Hipparchus <code>StatUtils#percentile(values, 50)</code>, which interpolates the
   * even-length case as <code>lo + 0.5*(hi-lo)</code> and so returned <code>Infinity</code> for
   * <code>Median({-1.0*10^308, 1.0*10^308})</code>. That also left the machine-precision path
   * disagreeing with the exact path through {@link #interpolate(IExpr, IExpr, IExpr)} on the same
   * data.
   *
   * @return the median, or <code>Double.NaN</code> for an empty array
   */
  public static double median(double[] values) {
    Arrays.sort(values);
    return medianOfSorted(values);
  }

  /**
   * The median of an already ascending-sorted array. See {@link #median(double[])}.
   *
   * @return the median, or <code>Double.NaN</code> for an empty array
   */
  public static double medianOfSorted(double[] sorted) {
    int n = sorted.length;
    if (n == 0) {
      return Double.NaN;
    }
    int half = n >> 1;
    if ((n & 1) == 1) {
      return sorted[half];
    }
    // the convex combination, not (sorted[half - 1] + sorted[half]) / 2.0, which overflows
    return 0.5 * sorted[half - 1] + 0.5 * sorted[half];
  }

  /**
   * The arithmetic mean of <code>values</code>, falling back to an incremental algorithm when
   * summation overflows.
   *
   * <p>
   * The Hipparchus corrected two-pass mean is the more accurate of the two and is used whenever it
   * works, but its first pass forms the plain sum. For
   * <code>MeanDeviation({-1.0*10^308, 1.0*10^308})</code> the deviations are both
   * <code>1.0*10^308</code>, their sum is <code>Infinity</code>, the correction term is then
   * <code>-Infinity</code>, and the result is <code>NaN</code> where the answer is
   * <code>1.0*10^308</code>. Overflow always shows up as a non-finite result, so the fallback runs
   * only on data the fast path has already failed on and accurate results are returned unchanged.
   * Data that is genuinely non-finite yields the same non-finite value from either algorithm.
   *
   * @return the mean, or <code>Double.NaN</code> for an empty array
   */
  public static double mean(double[] values) {
    double result = StatUtils.mean(values);
    if (Double.isFinite(result) || values.length == 0) {
      return result;
    }
    // no partial mean ever exceeds the range of the data, so this cannot overflow
    double incremental = 0.0;
    for (int i = 0; i < values.length; i++) {
      incremental += (values[i] - incremental) / (i + 1);
    }
    return incremental;
  }

  /**
   * The exponent <code>k</code> of a power of two which brings the largest magnitude of the values
   * near <code>1</code>, if it is outside of about <code>[10^-72, 10^72]</code>; inside that range
   * squares and fourth powers neither underflow nor overflow. <code>0</code> if the values are
   * already inside that range.
   */
  static int squareSafeExponent(double[] values) {
    double max = 0.0;
    for (double v : values) {
      max = Math.max(max, Math.abs(v));
    }
    if (max == 0.0 || !Double.isFinite(max)) {
      return 0;
    }
    int exponent = Math.getExponent(max);
    if (exponent > -240 && exponent < 240) {
      return 0;
    }
    if (exponent < Double.MIN_EXPONENT) {
      // subnormal: the exponent of the normalized value
      exponent = Math.getExponent(max * 0x1.0p64) - 64;
    }
    return exponent;
  }

  /** The values divided by <code>2^exponent</code>; the division by a power of two is exact. */
  static double[] scaled(double[] values, int exponent) {
    double[] result = new double[values.length];
    for (int i = 0; i < values.length; i++) {
      result[i] = Math.scalb(values[i], -exponent);
    }
    return result;
  }

  /**
   * The real machine values of <code>list</code> divided by a power of two that keeps their
   * squares in range, or <code>null</code> if <code>list</code> isn't a real machine vector or
   * needs no scaling. The statistics which don't depend on the scale give the same value for it.
   */
  static @Nullable IAST squareSafeVector(IAST list) {
    if (!list.isRealVector() || !list.forAll(x -> x.isInexactNumber())) {
      return null;
    }
    double[] values = list.toDoubleVector();
    if (values == null) {
      return null;
    }
    int exponent = squareSafeExponent(values);
    if (exponent == 0) {
      return null;
    }
    double[] scaledValues = scaled(values, exponent);
    return F.mapRange(0, scaledValues.length, i -> F.num(scaledValues[i]));
  }

  /**
   * Test if the second central moment of the data vanishes: exactly, or for machine data relative
   * to the square of its largest magnitude (equal machine numbers leave rounding noise in the
   * mean).
   */
  static boolean isVanishingVariance(IAST list, IExpr centralMoment, EvalEngine engine) {
    if (centralMoment.isZero()) {
      return true;
    }
    if (centralMoment.isReal() && centralMoment.isInexactNumber() && list.isRealVector()) {
      double[] values = list.toDoubleVector();
      if (values != null) {
        double max = 0.0;
        for (double v : values) {
          max = Math.max(max, Math.abs(v));
        }
        // divided by max twice, so that max^2 can't overflow
        return max > 0.0 && Math.abs(centralMoment.evalf()) / max / max <= 1.0e-28;
      }
    }
    return !centralMoment.isNumber()
        && centralMoment.isPossibleZero(true, Config.SPECIAL_FUNCTIONS_TOLERANCE);
  }

  public static void initialize() {
    Initializer.init();
  }

  private StatisticsFunctions() {}
}
