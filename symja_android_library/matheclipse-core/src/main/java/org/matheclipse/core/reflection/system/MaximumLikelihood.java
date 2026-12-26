package org.matheclipse.core.reflection.system;

import java.util.Arrays;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.optim.InitialGuess;
import org.hipparchus.optim.MaxEval;
import org.hipparchus.optim.PointValuePair;
import org.hipparchus.optim.nonlinear.scalar.GoalType;
import org.hipparchus.optim.nonlinear.scalar.ObjectiveFunction;
import org.hipparchus.optim.nonlinear.scalar.noderiv.NelderMeadSimplex;
import org.hipparchus.optim.nonlinear.scalar.noderiv.SimplexOptimizer;
import org.hipparchus.util.FastMath;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.numerics.functions.GammaJS;

/**
 * Maximum likelihood estimates of the symbolic parameters of a distribution for
 * <code>FindDistributionParameters(data, dist)</code> and
 * <code>EstimatedDistribution(data, dist)</code>.
 *
 * <p>
 * Most of the distributions with one parameter and the normal, log-normal, Laplace and inverse
 * Gaussian distributions have closed forms, the gamma, Weibull, chi, chi square and extreme value
 * distributions reduce to one equation which is solved by Newton's method; every other distribution maximizes its log-likelihood
 * numerically, starting at the given start values (default <code>1</code>).
 *
 * <p>
 * The logarithms are taken with {@link FastMath#log(double)}: <code>Math.log(3.0)</code> for
 * example is one unit in the last place below the correctly rounded value.
 */
public final class MaximumLikelihood {

  private MaximumLikelihood() {}

  /**
   * The estimates <code>{p1 -&gt; v1, p2 -&gt; v2, ...}</code> for
   * <code>FindDistributionParameters(data, dist, {{p1, start1}, ...}, options)</code>.
   *
   * @return {@link F#NIL} if the call is not supported or no estimate was found
   */
  public static @AllowNIL IExpr estimate(IAST ast, EvalEngine engine) {
    int argSize = ast.argSize();
    while (argSize > 2 && ast.get(argSize).isRuleAST()) {
      // only the maximum likelihood method is available; ParameterEstimator is no built-in symbol,
      // in relaxed syntax its name is lower case
      IExpr option = ast.get(argSize);
      if (!option.first().isSymbol()
          || !option.first().toString().equalsIgnoreCase("ParameterEstimator")
          || !(option.second().isString("MaximumLikelihood")
              || option.second() == S.Automatic)) {
        return F.NIL;
      }
      argSize--;
    }
    if (argSize > 3) {
      return F.NIL;
    }
    if (!ast.arg2().isAST() || !ast.arg2().isDistribution()) {
      // The value `1` is not a recognized distribution.
      return Errors.printMessage(ast.topHead(), "ntdist", F.list(ast.arg2()), engine);
    }
    double[] data = ast.arg1().toDoubleVector();
    if (ast.arg1().isEmptyList() || data == null && !ast.arg1().isList()) {
      // There is insufficient data to proceed with the computation. The data must contain at least
      // `1` elements.
      return Errors.printMessage(ast.topHead(), "insffdt", F.CListC1, engine);
    }
    IAST dist = (IAST) ast.arg2();
    if (data == null || !isSupported(dist, data)) {
      // One or more data points are not in support of the process or distribution `1`.
      return Errors.printMessage(ast.topHead(), "ntsprt", F.list(dist), engine);
    }
    if (dist.isAST(S.UniformDistribution, 2) || dist.isAST(S.DiscreteUniformDistribution, 2)) {
      return interval(dist, data);
    }
    // the parameters to estimate are the arguments of dist which are variables
    IASTAppendable parameters = F.ListAlloc(dist.argSize());
    for (IExpr arg : dist) {
      if (arg.isVariable()) {
        parameters.append(arg);
      }
    }
    if (parameters.isEmpty()) {
      // all parameters are given
      return dist.forAll(x -> x.isNumericFunction(true)) ? F.CEmptyList : F.NIL;
    }
    double[] start = new double[parameters.argSize()];
    Arrays.fill(start, 1.0);
    if (argSize == 3 && !startValues(ast.arg3(), parameters, start)) {
      return F.NIL;
    }
    double[] values;
    try {
      values = closedForm(dist, data);
      if (values == null) {
        values = numeric(dist, parameters, data, start, engine);
      }
    } catch (MathRuntimeException mrex) {
      Errors.rethrowsInterruptException(mrex);
      return F.NIL;
    }
    if (values == null) {
      return F.NIL;
    }
    final double[] estimates = values;
    return F.mapRange(1, parameters.size(), i -> F.Rule(parameters.get(i), F.num(estimates[i - 1])));
  }

  /**
   * The end points <code>{a, b}</code> of the smallest interval which holds the data: machine
   * numbers for a continuous uniform distribution, integers for a discrete one. A given end point
   * has to be outside of the data.
   */
  private static @AllowNIL IExpr interval(IAST dist, double[] data) {
    if (!dist.arg1().isList2() || dist.arg1().first().equals(dist.arg1().second())) {
      return F.NIL;
    }
    final double min = Arrays.stream(data).min().getAsDouble();
    final double max = Arrays.stream(data).max().getAsDouble();
    final boolean discrete = dist.isAST(S.DiscreteUniformDistribution, 2);
    final IASTAppendable rules = F.ListAlloc(2);
    for (int i = 1; i <= 2; i++) {
      final IExpr end = dist.arg1().getAt(i);
      final double value = i == 1 ? min : max;
      if (end.isVariable()) {
        rules.append(F.Rule(end, discrete ? F.ZZ((long) value) : F.num(value)));
      } else {
        final double given = end.evalfNaN();
        if (Double.isNaN(given)) {
          return F.NIL;
        }
      }
    }
    return rules;
  }

  /** Can all data points be values of the distribution for some of its parameters? */
  private static boolean isSupported(IAST dist, double[] data) {
    if (!(dist.head() instanceof IBuiltInSymbol)) {
      return true;
    }
    double min = Double.NEGATIVE_INFINITY;
    double max = Double.POSITIVE_INFINITY;
    boolean integers = false;
    switch (((IBuiltInSymbol) dist.head()).ordinal()) {
      case ID.UniformDistribution:
      case ID.DiscreteUniformDistribution:
        integers = dist.isAST(S.DiscreteUniformDistribution);
        if (dist.isAST1() && dist.arg1().isList2()) {
          final double from = dist.arg1().first().evalfNaN();
          final double to = dist.arg1().second().evalfNaN();
          min = Double.isNaN(from) ? min : from;
          max = Double.isNaN(to) ? max : to;
        }
        break;
      case ID.BernoulliDistribution:
        max = 1.0;
        min = 0.0;
        integers = true;
        break;
      case ID.BinomialDistribution:
        if (dist.isAST2()) {
          final double n = dist.arg1().evalfNaN();
          max = Double.isNaN(n) ? max : n;
        }
        min = 0.0;
        integers = true;
        break;
      case ID.GeometricDistribution:
      case ID.NegativeBinomialDistribution:
      case ID.PoissonDistribution:
        min = 0.0;
        integers = true;
        break;
      case ID.ChiDistribution:
      case ID.ChiSquareDistribution:
      case ID.ExponentialDistribution:
      case ID.HalfNormalDistribution:
      case ID.MaxwellDistribution:
      case ID.RayleighDistribution:
        min = 0.0;
        break;
      default:
        return true;
    }
    for (double x : data) {
      if (x < min || x > max || (integers && x != Math.rint(x))) {
        return false;
      }
    }
    return true;
  }

  /** Read <code>{{p1, start1}, ...}</code> or <code>{p, start}</code> into <code>start</code>. */
  private static boolean startValues(IExpr spec, IAST parameters, double[] start) {
    if (!spec.isList()) {
      return false;
    }
    IAST list = (IAST) spec;
    if (list.isList2() && !list.arg1().isList()) {
      list = F.list(list);
    }
    for (IExpr pair : list) {
      if (!pair.isList2()) {
        return false;
      }
      int index = parameters.indexOf(pair.first());
      double value = pair.second().evalfNaN();
      if (index < 1 || Double.isNaN(value)) {
        return false;
      }
      start[index - 1] = value;
    }
    return true;
  }

  /**
   * The estimates of the distributions with a closed form or a single equation, if all their
   * parameters are free; for a normal distribution with a fixed parameter the other one.
   *
   * @return <code>null</code> if there is no such form
   */
  private static double[] closedForm(IAST dist, double[] data) {
    int n = data.length;
    double mean = mean(data);
    boolean allFree = dist.forAll(x -> x.isVariable());
    if (dist.isAST(S.NormalDistribution, 3)) {
      IExpr m = dist.arg1();
      IExpr s = dist.arg2();
      if (allFree) {
        return new double[] {mean, Math.sqrt(squares(data, mean) / n)};
      }
      if (m.isVariable() && s.isNumber()) {
        return new double[] {mean};
      }
      double fixedMean = m.evalfNaN();
      if (s.isVariable() && !Double.isNaN(fixedMean)) {
        return new double[] {Math.sqrt(squares(data, fixedMean) / n)};
      }
      return null;
    }
    if (dist.isAST(S.BinomialDistribution, 3) && dist.arg2().isVariable()) {
      final double trials = dist.arg1().evalfNaN();
      return trials > 0.0 ? new double[] {mean / trials} : null;
    }
    if (!allFree) {
      return null;
    }
    if (dist.isAST(S.GeometricDistribution, 2)) {
      return new double[] {1.0 / (1.0 + mean)};
    }
    if (dist.isAST(S.BernoulliDistribution, 2)) {
      return new double[] {mean};
    }
    if (dist.isAST(S.HalfNormalDistribution, 2)) {
      final double squares = squares(data, 0.0) / n;
      return squares > 0.0 ? new double[] {Math.sqrt(Math.PI / (2.0 * squares))} : null;
    }
    if (dist.isAST(S.RayleighDistribution, 2) || dist.isAST(S.MaxwellDistribution, 2)) {
      final double squares =
          squares(data, 0.0) / (dist.isAST(S.RayleighDistribution, 2) ? 2.0 * n : 3.0 * n);
      return squares > 0.0 ? new double[] {Math.sqrt(squares)} : null;
    }
    if (dist.isAST(S.ChiSquareDistribution, 2) || dist.isAST(S.ChiDistribution, 2)) {
      return chiSquare(data, dist.isAST(S.ChiDistribution, 2));
    }
    if (dist.isAST(S.ExtremeValueDistribution, 3)) {
      return extremeValue(data, 1.0);
    }
    if (dist.isAST(S.GumbelDistribution, 3)) {
      return extremeValue(data, -1.0);
    }
    if (dist.isAST(S.LogNormalDistribution, 3)) {
      double[] logs = new double[n];
      for (int i = 0; i < n; i++) {
        if (!(data[i] > 0.0)) {
          return null;
        }
        logs[i] = FastMath.log(data[i]);
      }
      double logMean = mean(logs);
      return new double[] {logMean, Math.sqrt(squares(logs, logMean) / n)};
    }
    if (dist.isAST(S.ExponentialDistribution, 2)) {
      return mean > 0.0 ? new double[] {1.0 / mean} : null;
    }
    if (dist.isAST(S.PoissonDistribution, 2)) {
      return mean >= 0.0 ? new double[] {mean} : null;
    }
    if (dist.isAST(S.LaplaceDistribution, 3)) {
      double[] sorted = data.clone();
      Arrays.sort(sorted);
      double median = (n & 1) != 0 ? sorted[n / 2] //
          : (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0;
      double meanAbsoluteDeviation = 0.0;
      for (int i = 0; i < n; i++) {
        meanAbsoluteDeviation += Math.abs(sorted[i] - median);
      }
      return new double[] {median, meanAbsoluteDeviation / n};
    }
    if (dist.isAST(S.GammaDistribution, 3)) {
      return gamma(data, mean);
    }
    if (dist.isAST(S.WeibullDistribution, 3)) {
      return weibull(data);
    }
    if (dist.isAST(S.InverseGaussianDistribution, 3)) {
      // the mean, and 1/l == mean(1/x - 1/mean)
      double sum = 0.0;
      for (double x : data) {
        if (!(x > 0.0)) {
          return null;
        }
        sum += 1.0 / x - 1.0 / mean;
      }
      return sum > 0.0 ? new double[] {mean, n / sum} : null;
    }
    return null;
  }

  /**
   * The degrees of freedom <code>k</code> solve <code>PolyGamma(k/2) == mean(Log(x/2))</code>.
   *
   * @param chi the data is distributed as the square root
   */
  private static double[] chiSquare(double[] data, boolean chi) {
    double logMean = 0.0;
    for (double x : data) {
      if (!(x > 0.0)) {
        return null;
      }
      logMean += (chi ? 2.0 * FastMath.log(x) : FastMath.log(x)) - FastMath.log(2.0);
    }
    logMean /= data.length;
    // the start value of Minka (2000)
    double y = logMean >= -2.22 ? FastMath.exp(logMean) + 0.5
        : -1.0 / (logMean - GammaJS.digamma(1.0));
    for (int i = 0; i < 100; i++) {
      double next = y - (GammaJS.digamma(y) - logMean) / trigamma(y);
      if (!(next > 0.0)) {
        next = y / 2.0;
      }
      final boolean isFixed = Math.abs(next - y) <= 1e-15 * y;
      y = next;
      if (isFixed) {
        break;
      }
    }
    return new double[] {2.0 * y};
  }

  /**
   * The scale <code>b</code> solves
   * <code>b == mean(x) - Sum(x*E^(-x/b))/Sum(E^(-x/b))</code>, the location is
   * <code>-b*Log(mean(E^(-x/b)))</code>.
   *
   * @param sign <code>-1.0</code> for the distribution of the smallest value, which is the one of
   *        the negated largest value
   */
  private static double[] extremeValue(double[] data, double sign) {
    final int n = data.length;
    final double[] x = new double[n];
    double min = Double.POSITIVE_INFINITY;
    for (int i = 0; i < n; i++) {
      x[i] = sign * data[i];
      min = Math.min(min, x[i]);
    }
    // relative to the minimum against overflow
    for (int i = 0; i < n; i++) {
      x[i] -= min;
    }
    final double mean = mean(x);
    double b = Math.sqrt(6.0 * squares(x, mean) / n) / Math.PI;
    if (!(b > 0.0)) {
      return null;
    }
    double s0 = 0.0;
    for (int iteration = 0; iteration < 200; iteration++) {
      s0 = 0.0;
      double s1 = 0.0;
      double s2 = 0.0;
      for (double v : x) {
        final double w = FastMath.exp(-v / b);
        s0 += w;
        s1 += w * v;
        s2 += w * v * v;
      }
      final double weighted = s1 / s0;
      final double f = b - mean + weighted;
      final double df = 1.0 + (s2 / s0 - weighted * weighted) / (b * b);
      double next = b - f / df;
      if (!(next > 0.0)) {
        next = b / 2.0;
      }
      final boolean isFixed = Math.abs(next - b) <= 1e-15 * b;
      b = next;
      if (isFixed) {
        break;
      }
    }
    return new double[] {sign * (min - b * FastMath.log(s0 / n)), b};
  }

  /**
   * The shape <code>a</code> solves <code>Log(a) - PolyGamma(a) == Log(mean) - mean(Log(x))</code>,
   * the scale is <code>mean/a</code>.
   */
  private static double[] gamma(double[] data, double mean) {
    double logMean = 0.0;
    for (double x : data) {
      if (!(x > 0.0)) {
        return null;
      }
      logMean += FastMath.log(x);
    }
    logMean /= data.length;
    double s = FastMath.log(mean) - logMean;
    if (!(s > 0.0)) {
      return null;
    }
    // the approximation of Minka (2002) as start value
    double a = (3.0 - s + Math.sqrt((s - 3.0) * (s - 3.0) + 24.0 * s)) / (12.0 * s);
    for (int i = 0; i < 100; i++) {
      double f = FastMath.log(a) - GammaJS.digamma(a) - s;
      double df = 1.0 / a - trigamma(a);
      double next = a - f / df;
      if (!(next > 0.0)) {
        next = a / 2.0;
      }
      if (Math.abs(next - a) <= 1e-15 * a) {
        a = next;
        break;
      }
      a = next;
    }
    return new double[] {a, mean / a};
  }

  /**
   * <code>PolyGamma(1, x)</code> for <code>x &gt; 0</code>, shifted up to 12 with the recurrence
   * and summed there with its asymptotic series.
   */
  private static double trigamma(double x) {
    double result = 0.0;
    final int shifts = x < 12.0 ? (int) Math.ceil(12.0 - x) : 0;
    for (int k = 0; k < shifts; k++) {
      final double y = x + k;
      result += 1.0 / (y * y);
    }
    x += shifts;
    double t = 1.0 / (x * x);
    return result + 1.0 / x
        + t * (0.5 + (1.0 / 6.0 - (1.0 / 30.0 - (1.0 / 42.0 - t / 30.0) * t) * t) / x);
  }

  /**
   * The shape <code>k</code> solves
   * <code>1/k + mean(Log(x)) - Sum(x^k*Log(x))/Sum(x^k) == 0</code>, the scale is
   * <code>mean(x^k)^(1/k)</code>.
   */
  private static double[] weibull(double[] data) {
    int n = data.length;
    double[] logs = new double[n];
    double logMean = 0.0;
    double logMax = Double.NEGATIVE_INFINITY;
    for (int i = 0; i < n; i++) {
      if (!(data[i] > 0.0)) {
        return null;
      }
      logs[i] = FastMath.log(data[i]);
      logMean += logs[i];
      logMax = Math.max(logMax, logs[i]);
    }
    logMean /= n;
    double k = 1.0;
    for (int iteration = 0; iteration < 200; iteration++) {
      // x^k scaled by max(x)^k against overflow
      double s0 = 0.0;
      double s1 = 0.0;
      double s2 = 0.0;
      for (int i = 0; i < n; i++) {
        double w = FastMath.exp(k * (logs[i] - logMax));
        s0 += w;
        s1 += w * logs[i];
        s2 += w * logs[i] * logs[i];
      }
      double f = 1.0 / k + logMean - s1 / s0;
      double df = -1.0 / (k * k) - (s2 * s0 - s1 * s1) / (s0 * s0);
      double next = k - f / df;
      if (!(next > 0.0)) {
        next = k / 2.0;
      }
      if (Math.abs(next - k) <= 1e-15 * k) {
        k = next;
        break;
      }
      k = next;
    }
    double s0 = 0.0;
    for (int i = 0; i < n; i++) {
      s0 += FastMath.exp(k * (logs[i] - logMax));
    }
    return new double[] {k, FastMath.exp(logMax + FastMath.log(s0 / n) / k)};
  }

  /** Maximize the log-likelihood with the simplex method of Nelder and Mead. */
  private static double[] numeric(IAST dist, IAST parameters, double[] data, double[] start,
      EvalEngine engine) {
    IAST dataList = F.mapRange(0, data.length, i -> F.num(data[i]));
    ObjectiveFunction negativeLogLikelihood = new ObjectiveFunction(point -> {
      IASTAppendable rules = F.ListAlloc(point.length);
      for (int i = 0; i < point.length; i++) {
        rules.append(F.Rule(parameters.get(i + 1), F.num(point[i])));
      }
      IExpr numericDist = F.subst(dist, rules);
      double value = engine.evalN(F.binaryAST2(S.LogLikelihood, numericDist, dataList)).evalfNaN();
      return Double.isFinite(value) ? -value : Double.MAX_VALUE;
    });
    double[] steps = new double[start.length];
    for (int i = 0; i < start.length; i++) {
      steps[i] = Math.max(0.1, 0.5 * Math.abs(start[i]));
    }
    // the simplex leaves the region of valid parameters now and then: no messages for that
    final boolean quiet = engine.isQuietMode();
    engine.setQuietMode(true);
    try {
      if (negativeLogLikelihood.getObjectiveFunction().value(start) == Double.MAX_VALUE) {
        return null;
      }
      double[] point = start;
      // restart from the optimum until it doesn't move any more
      for (int restart = 0; restart < 5; restart++) {
        SimplexOptimizer optimizer = new SimplexOptimizer(1e-15, 1e-15);
        PointValuePair optimum = optimizer.optimize(new MaxEval(20000), negativeLogLikelihood,
            GoalType.MINIMIZE, new InitialGuess(point), new NelderMeadSimplex(steps));
        double[] next = optimum.getPoint();
        double change = 0.0;
        for (int i = 0; i < next.length; i++) {
          change =
              Math.max(change, Math.abs(next[i] - point[i]) / Math.max(1.0, Math.abs(next[i])));
          steps[i] = Math.max(1e-6, 0.01 * Math.abs(next[i]));
        }
        point = next;
        if (change < 1e-12) {
          break;
        }
      }
      if (negativeLogLikelihood.getObjectiveFunction().value(point) == Double.MAX_VALUE) {
        return null;
      }
      return point;
    } finally {
      engine.setQuietMode(quiet);
    }
  }

  /** The mean as a left to right sum. */
  private static double mean(double[] data) {
    double sum = 0.0;
    for (double x : data) {
      sum += x;
    }
    return sum / data.length;
  }

  private static double squares(double[] data, double mean) {
    double sum = 0.0;
    for (double x : data) {
      sum += (x - mean) * (x - mean);
    }
    return sum;
  }
}
