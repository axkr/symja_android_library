package org.matheclipse.core.builtin;

import java.util.Arrays;
import org.hipparchus.special.Beta;
import org.hipparchus.special.Erf;
import org.hipparchus.special.Gamma;
import org.hipparchus.stat.StatUtils;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.reflection.system.HypothesisTestData;

/**
 * The tests <code>ZTest</code>, <code>FisherRatioTest</code> and
 * <code>VarianceEquivalenceTest</code> in machine numbers.
 */
public final class HypothesisTestFunctions {

  private HypothesisTestFunctions() {}

  private static double median(double[] x) {
    double[] sorted = x.clone();
    Arrays.sort(sorted);
    int n = sorted.length;
    return 0.5 * (sorted[(n - 1) / 2] + sorted[n / 2]);
  }

  private static double normalCDF(double z) {
    return 0.5 * Erf.erfc(-z / Math.sqrt(2.0));
  }

  private static double chiSquareTail(double x, double degrees) {
    if (!Double.isFinite(x)) {
      return Double.NaN;
    }
    return x <= 0.0 ? 1.0 : Gamma.regularizedGammaQ(0.5 * degrees, 0.5 * x);
  }

  private static double fTail(double f, double d1, double d2) {
    if (!Double.isFinite(f)) {
      return Double.NaN;
    }
    return f <= 0.0 ? 1.0 : Beta.regularizedBeta(d2 / (d2 + d1 * f), 0.5 * d2, 0.5 * d1);
  }

  /** Twice the smaller of the two tails, given one of them. */
  private static double twoSided(double tail) {
    return Math.min(1.0, 2.0 * Math.min(tail, 1.0 - tail));
  }

  /** A vector of at least 2 finite numbers, or {@code null}. */
  private static double[] sample(IExpr data) {
    double[] d = ClosedFormDistributions.doubles(data);
    return d == null || d.length < 2 ? null : d;
  }

  /**
   * One sample, or the two samples of <code>{data1, data2}</code>, or {@code null}.
   */
  private static double[][] samples(IExpr data) {
    if (data.isList2() && data.first().isList()) {
      double[] x = sample(data.first());
      double[] y = sample(data.second());
      return x == null || y == null ? null : new double[][] {x, y};
    }
    double[] x = sample(data);
    return x == null ? null : new double[][] {x};
  }

  /**
   * A test of one or two samples: <code>(data, var0, mu0, property)</code> respectively
   * <code>(data, var0, property)</code>, the option <code>AlternativeHypothesis</code> and
   * <code>SignificanceLevel</code>.
   */
  private abstract static class SampleTest extends AbstractFunctionEvaluator {

    /** The name of the test in a table. */
    abstract String label();

    /** The number of positional arguments in front of the property. */
    abstract int parameters();

    /** <code>{statistic, P(statistic <= observed)}</code>, or {@code null}. */
    abstract double[] statistic(double[][] samples, IExpr[] parameters);

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int positional = ast.argSize();
      IExpr alternative = F.stringx("Unequal");
      IExpr level = F.QQ(1, 20);
      while (positional > 1 && ast.get(positional).isRuleAST()) {
        IExpr option = ast.get(positional--);
        if (option.first() == S.AlternativeHypothesis) {
          alternative = option.second();
        } else if (option.first() == S.SignificanceLevel) {
          level = option.second();
        } else {
          return F.NIL;
        }
      }
      if (positional > parameters() + 2) {
        return F.NIL;
      }
      double[][] samples = samples(ast.arg1());
      IExpr[] parameters = new IExpr[parameters()];
      for (int i = 0; i < parameters.length; i++) {
        parameters[i] = positional > i + 1 ? ast.get(i + 2) : S.Automatic;
      }
      double[] result = samples == null ? null : statistic(samples, parameters);
      if (result == null || !Double.isFinite(result[0])) {
        return F.NIL;
      }
      double p;
      if (alternative.isString("Less")) {
        p = result[1];
      } else if (alternative.isString("Greater")) {
        p = 1.0 - result[1];
      } else if (alternative.isString("Unequal") || alternative == S.Automatic) {
        p = twoSided(result[1]);
      } else {
        return F.NIL;
      }
      IExpr property = positional == parameters.length + 2 ? ast.get(positional)
          : F.stringx("PValue");
      if (property.isList()) {
        IASTAppendable values = F.ListAlloc(property.argSize());
        for (IExpr name : (IAST) property) {
          IExpr value = property(name, result[0], p, level.evalfNaN());
          if (value.isNIL()) {
            return F.NIL;
          }
          values.append(value);
        }
        return values;
      }
      return property(property, result[0], p, level.evalfNaN());
    }

    private @AllowNIL IExpr property(IExpr property, double statistic, double p, double level) {
      if (!property.isString()) {
        return F.NIL;
      }
      switch (property.toString()) {
        case "PValue":
          return F.num(p);
        case "TestStatistic":
          return F.num(statistic);
        case "TestData":
          return F.List(F.num(statistic), F.num(p));
        case "TestDataTable":
          return F.binaryAST2(S.Style,
              HypothesisTestData.grid(F.List(
                  F.List(F.stringx(""), F.stringx("Statistic"), F.stringx("P‐Value")),
                  F.List(F.stringx(label()), F.num(statistic), F.num(p)))),
              F.stringx("DialogStyle"));
        case "ShortTestConclusion":
          // only a number is a significance level
          return level > 0.0 && level < 1.0 ? F.stringx(p < level ? "Reject" : "Do not reject")
              : F.NIL;
        default:
          return F.NIL;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /** A positive number, the default for <code>Automatic</code>, or {@link Double#NaN}. */
  private static double positive(IExpr value, double automatic) {
    double d = value == S.Automatic ? automatic : value.evalfNaN();
    return d > 0.0 && Double.isFinite(d) ? d : Double.NaN;
  }

  /**
   * <code>ZTest(data, var, mu0)</code>: whether the mean is <code>mu0</code> (0 by default), or the
   * means of two samples differ by <code>mu0</code>, with the known variance <code>var</code>;
   * <code>Automatic</code> takes the sample variance.
   */
  private static final class ZTest extends SampleTest {
    @Override
    String label() {
      return "Z";
    }

    @Override
    int parameters() {
      return 2;
    }

    @Override
    double[] statistic(double[][] samples, IExpr[] parameters) {
      double mu0 = parameters[1] == S.Automatic ? 0.0 : parameters[1].evalfNaN();
      double difference = -mu0;
      double squaredError = 0.0;
      for (int i = 0; i < samples.length; i++) {
        double v = positive(parameters[0], StatUtils.variance(samples[i]));
        difference += (i == 0 ? 1.0 : -1.0) * StatUtils.mean(samples[i]);
        squaredError += v / samples[i].length;
      }
      double z = difference / Math.sqrt(squaredError);
      return Double.isNaN(z) ? null : new double[] {z, normalCDF(z)};
    }
  }

  /**
   * <code>FisherRatioTest(data, var0)</code>: whether the variance is <code>var0</code> (1 by
   * default) through <code>(n-1)*s^2/var0</code> with a chi-square distribution, or whether the
   * ratio of the variances of two samples is <code>var0</code> through an F distribution.
   */
  private static final class FisherRatioTest extends SampleTest {
    @Override
    String label() {
      return "Fisher Ratio";
    }

    @Override
    int parameters() {
      return 1;
    }

    @Override
    double[] statistic(double[][] samples, IExpr[] parameters) {
      double ratio = positive(parameters[0], 1.0);
      if (Double.isNaN(ratio)) {
        return null;
      }
      if (samples.length == 1) {
        double degrees = samples[0].length - 1.0;
        double x = degrees * StatUtils.variance(samples[0]) / ratio;
        return new double[] {x, 1.0 - chiSquareTail(x, degrees)};
      }
      double f = StatUtils.variance(samples[0]) / StatUtils.variance(samples[1]) / ratio;
      return new double[] {f,
          1.0 - fTail(f, samples[0].length - 1.0, samples[1].length - 1.0)};
    }
  }

  // ---------------------------------------------------------------- equal variances

  /** The ranks of the values, ties share their mean rank. */
  private static double[] ranks(double[] v) {
    int n = v.length;
    double[] sorted = v.clone();
    Arrays.sort(sorted);
    double[] r = new double[n];
    for (int i = 0; i < n; i++) {
      // the values below v[i] and those up to v[i]
      r[i] = 0.5 * (count(sorted, v[i], false) + count(sorted, v[i], true) + 1);
    }
    return r;
  }

  /** The number of the sorted values below <code>x</code>, or up to <code>x</code>. */
  private static int count(double[] sorted, double x, boolean inclusive) {
    int low = 0;
    int high = sorted.length;
    while (low < high) {
      int middle = (low + high) >>> 1;
      if (sorted[middle] < x || (inclusive && sorted[middle] == x)) {
        low = middle + 1;
      } else {
        high = middle;
      }
    }
    return low;
  }

  /** The absolute deviations of each sample from its mean or its median. */
  private static double[][] deviations(double[][] data, boolean median) {
    double[][] result = new double[data.length][];
    for (int i = 0; i < data.length; i++) {
      double center = median ? median(data[i]) : StatUtils.mean(data[i]);
      result[i] = new double[data[i].length];
      for (int j = 0; j < data[i].length; j++) {
        result[i][j] = Math.abs(data[i][j] - center);
      }
    }
    return result;
  }

  /** <code>{F, p}</code> of a one way analysis of variance. */
  private static double[] anova(double[][] groups) {
    int k = groups.length;
    int n = 0;
    double total = 0.0;
    for (double[] g : groups) {
      n += g.length;
      total += g.length * StatUtils.mean(g);
    }
    double grand = total / n;
    double between = 0.0;
    double within = 0.0;
    for (double[] g : groups) {
      between += g.length * (StatUtils.mean(g) - grand) * (StatUtils.mean(g) - grand);
      within += (g.length - 1.0) * StatUtils.variance(g);
    }
    double f = (n - k) / (k - 1.0) * between / within;
    return new double[] {f, fTail(f, k - 1.0, n - k)};
  }

  private static double[] bartlett(double[][] data) {
    int k = data.length;
    int n = 0;
    for (double[] g : data) {
      n += g.length;
    }
    double pooled = 0.0;
    double logs = 0.0;
    double inverses = 0.0;
    for (double[] g : data) {
      double v = StatUtils.variance(g);
      pooled += (g.length - 1.0) * v;
      logs += (g.length - 1.0) * Math.log(v);
      inverses += 1.0 / (g.length - 1.0);
    }
    pooled /= n - k;
    double statistic = ((n - k) * Math.log(pooled) - logs)
        / (1.0 + (inverses - 1.0 / (n - k)) / (3.0 * (k - 1.0)));
    return new double[] {statistic, chiSquareTail(statistic, k - 1.0)};
  }

  /** Conover's test of the squared ranks of the deviations from the medians. */
  private static double[] conover(double[][] data) {
    double[][] deviations = deviations(data, true);
    double[] all = Arrays.stream(deviations).flatMapToDouble(Arrays::stream).toArray();
    double[] squares = ranks(all);
    int n = all.length;
    double sum = 0.0;
    double sumOfSquares = 0.0;
    for (int i = 0; i < n; i++) {
      squares[i] *= squares[i];
      sum += squares[i];
      sumOfSquares += squares[i] * squares[i];
    }
    double average = sum / n;
    double[] groupSums = new double[data.length];
    for (int i = 0, start = 0; i < data.length; start += data[i].length, i++) {
      for (int j = 0; j < data[i].length; j++) {
        groupSums[i] += squares[start + j];
      }
    }
    double spread = sumOfSquares - n * average * average;
    if (data.length == 2) {
      int n1 = data[0].length;
      double variance = (double) n1 * data[1].length / ((double) n * (n - 1)) * spread;
      double z = (groupSums[0] - n1 * average) / Math.sqrt(variance);
      return new double[] {z, Erf.erfc(Math.abs(z) / Math.sqrt(2.0))};
    }
    double t = -n * average * average;
    for (int i = 0; i < data.length; i++) {
      t += groupSums[i] * groupSums[i] / data[i].length;
    }
    t /= spread / (n - 1.0);
    return new double[] {t, chiSquareTail(t, data.length - 1.0)};
  }

  /**
   * Whether the residuals from the sample means pass the Anderson-Darling test of normality with
   * estimated deviation at the level 0.05, with the p-value approximation of Stephens.
   */
  private static boolean looksNormal(double[][] data) {
    double[] residuals = new double[Arrays.stream(data).mapToInt(g -> g.length).sum()];
    int k = 0;
    for (double[] g : data) {
      double m = StatUtils.mean(g);
      for (double value : g) {
        residuals[k++] = value - m;
      }
    }
    int n = residuals.length;
    double squares = 0.0;
    for (double r : residuals) {
      squares += r * r;
    }
    double deviation = Math.sqrt(squares / (n - 1.0));
    if (!(deviation > 0.0)) {
      return true;
    }
    Arrays.sort(residuals);
    double sum = 0.0;
    for (int i = 0; i < n; i++) {
      double low = Math.min(Math.max(normalCDF(residuals[i] / deviation), 1.0e-300), 1.0 - 1.0e-16);
      double high = Math.min(Math.max(normalCDF(residuals[n - 1 - i] / deviation), 1.0e-300),
          1.0 - 1.0e-16);
      sum += (2.0 * i + 1.0) * (Math.log(low) + Math.log1p(-high));
    }
    double a = (-n - sum / n) * (1.0 + 0.75 / n + 2.25 / ((double) n * n));
    double p;
    if (a >= 0.6) {
      p = Math.exp(1.2937 - 5.709 * a + 0.0186 * a * a);
    } else if (a >= 0.34) {
      p = Math.exp(0.9177 - 4.279 * a - 1.38 * a * a);
    } else if (a >= 0.2) {
      p = 1.0 - Math.exp(-8.318 + 42.796 * a - 59.938 * a * a);
    } else {
      p = 1.0 - Math.exp(-13.436 + 101.14 * a - 223.73 * a * a);
    }
    return p >= 0.05;
  }

  /**
   * <code>VarianceEquivalenceTest({data1, data2, ...}, property)</code>: whether the samples have
   * the same variance, by the tests of Bartlett, Brown-Forsythe, Conover, Levene and, for two
   * samples, the Fisher ratio. The automatic test is the Fisher ratio test for two samples and
   * Levene's test for more if the residuals look normal, and Conover's test otherwise.
   */
  private static final class VarianceEquivalenceTest extends AbstractFunctionEvaluator {

    /** Append the result of a test, unless the test has no value for these samples. */
    private static void entry(IASTAppendable tests, String name, double[] result) {
      if (Double.isFinite(result[0]) && Double.isFinite(result[1])) {
        tests.append(F.Rule(F.stringx(name), F.List(F.num(result[0]), F.num(result[1]))));
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int positional = ast.argSize();
      IExpr level = F.QQ(1, 20);
      while (positional > 1 && ast.get(positional).isRuleAST()) {
        IExpr option = ast.get(positional--);
        if (option.first() != S.SignificanceLevel) {
          return F.NIL;
        }
        level = option.second();
      }
      if (positional > 2 || !ast.arg1().isList() || ast.arg1().argSize() < 2) {
        return F.NIL;
      }
      IAST list = (IAST) ast.arg1();
      double[][] data = new double[list.argSize()][];
      boolean constant = false;
      for (int i = 0; i < data.length; i++) {
        data[i] = sample(list.get(i + 1));
        if (data[i] == null) {
          return F.NIL;
        }
        constant |= !(StatUtils.variance(data[i]) > 0.0);
      }
      IASTAppendable tests = F.ListAlloc(5);
      entry(tests, "Bartlett", bartlett(data));
      entry(tests, "BrownForsythe", anova(deviations(data, true)));
      entry(tests, "Conover", conover(data));
      if (data.length == 2) {
        double f = StatUtils.variance(data[0]) / StatUtils.variance(data[1]);
        entry(tests, "FisherRatio",
            new double[] {f, twoSided(fTail(f, data[0].length - 1.0, data[1].length - 1.0))});
      }
      entry(tests, "Levene", anova(deviations(data, false)));
      // a constant sample is no sample of a normal distribution
      String automatic = constant || !looksNormal(data) ? "Conover"
          : data.length == 2 ? "FisherRatio" : "Levene";
      if (!tests.exists(t -> t.first().isString(automatic))) {
        return F.NIL;
      }
      IASTAppendable fields = F.ListAlloc(3);
      fields.append(F.Rule(F.stringx("AutomaticTest"), F.stringx(automatic)));
      fields.append(F.Rule(F.stringx("SignificanceLevel"), level));
      fields.append(F.Rule(F.stringx("TestData"), F.assoc(tests)));
      IExpr object = F.unaryAST1(S.HypothesisTestData, F.assoc(fields));

      IExpr property = positional == 2 ? ast.arg2() : F.stringx("PValue");
      if (property.isString("HypothesisTestData")) {
        return object;
      }
      if (property == S.All) {
        return F.binaryAST2(object, F.stringx("PValue"), S.All);
      }
      if (property.isString() && tests.exists(t -> t.first().equals(property))) {
        return F.binaryAST2(object, F.stringx("PValue"), property);
      }
      return property.isString() ? F.unaryAST1(object, property) : F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private static class Initializer {
    private static void init() {
      S.ZTest.setEvaluator(new ZTest());
      S.FisherRatioTest.setEvaluator(new FisherRatioTest());
      S.VarianceEquivalenceTest.setEvaluator(new VarianceEquivalenceTest());
    }
  }

  public static void initialize() {
    Initializer.init();
  }
}
