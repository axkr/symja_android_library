package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.BiPredicate;
import org.hipparchus.special.Erf;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.statistics.ICDF;
import org.matheclipse.core.interfaces.statistics.IContinuousDistribution;
import org.matheclipse.core.interfaces.statistics.ICovariance;
import org.matheclipse.core.interfaces.statistics.IDistribution;
import org.matheclipse.core.interfaces.statistics.IPDF;
import org.matheclipse.core.interfaces.statistics.IRandomVariate;
import org.matheclipse.core.interfaces.statistics.IStatistics;

/**
 * The distribution <code>LearnedDistribution(&lt;|"Method" -&gt; ..., "ExampleNumber" -&gt; n,
 * "Distribution" -&gt; dist|&gt;)</code> which <code>LearnDistribution</code> gives. Here
 * <code>dist</code> is a normal distribution, a mixture of them, the distribution with kernels
 * around numbers, or for the method <code>"ContingencyTable"</code> the values, their frequencies
 * and optionally the frequency of each other combination of the components of these values.
 */
public class LearnedDistribution extends AbstractEvaluator implements IContinuousDistribution, ICDF,
    ICovariance, IPDF, IRandomVariate, IStatistics {

  /** The steps of the bisection of a quantile, enough for the last bit of a machine number. */
  private static final int QUANTILE_STEPS = 200;

  /** The largest number of values whose expectation is the sum over all of them. */
  private static final double MAX_VALUES = 100_000.0;

  public LearnedDistribution() {}

  @Override
  public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
    return F.NIL;
  }

  /** The value of a key of the learned distribution, or {@link F#NIL}. */
  private static @AllowNIL IExpr value(IAST dist, String key) {
    if (!dist.isAST1() || !dist.arg1().isAssociation()) {
      return F.NIL;
    }
    final IExpr value = ((IAssociation) dist.arg1()).getValue(F.stringx(key));
    return value.isAST(S.Missing) ? F.NIL : value;
  }

  /** The properties for <code>Information</code>. */
  public static @AllowNIL IExpr information(IAST dist, String name) {
    switch (name) {
      case "Method":
      case "ExampleNumber":
      case "Distribution":
        return value(dist, name);
      case "Properties":
        return TrainingMethod.strings(
            TrainingMethod.names("Distribution", "ExampleNumber", "Method", "Properties"));
      default:
        return F.NIL;
    }
  }

  /**
   * The values and frequencies, and possibly the frequency of the other combinations, or
   * <code>null</code> for the other methods.
   */
  private static IAST table(IAST dist) {
    if (value(dist, "Method").isString(LearnDistribution.CONTINGENCY_TABLE)) {
      final IExpr table = value(dist, "Distribution");
      if ((table.isList2() || table.isList3()) && table.first().isList() && table.second().isList()
          && table.first().argSize() == table.second().argSize()) {
        return (IAST) table;
      }
    }
    return null;
  }

  /** The distribution of numbers, or {@link F#NIL} if it is one of vectors or a table. */
  private static @AllowNIL IExpr univariate(IAST dist) {
    final IExpr inner = value(dist, "Distribution");
    if (inner.isAST(S.NormalDistribution, 3) || inner.isAST(S.DataDistribution)) {
      return inner;
    }
    return isMixture(inner) && inner.second().first().isAST(S.NormalDistribution, 3) ? inner
        : F.NIL;
  }

  private static boolean isMixture(IExpr inner) {
    return inner.isAST(S.MixtureDistribution, 3) && inner.first().isList()
        && inner.second().isList() && inner.first().argSize() == inner.second().argSize()
        && inner.first().argSize() > 0;
  }

  /** The weights and the normal distributions, or <code>null</code>. */
  private static IAST[] components(IAST dist) {
    final IExpr inner = value(dist, "Distribution");
    if (isMixture(inner)) {
      return new IAST[] {(IAST) inner.first(), (IAST) inner.second()};
    }
    return inner.isAST(S.MultinormalDistribution, 3) || inner.isAST(S.NormalDistribution, 3)
        ? new IAST[] {F.CListC1, F.list(inner)}
        : null;
  }

  @Override
  public int kind(IAST dist) {
    // a discrete distribution is one of integers, which the values of a table needn't be
    return table(dist) != null ? IDistribution.MIXED : IDistribution.CONTINUOUS;
  }

  /** Whether the distribution was learned as a table of values with their frequencies. */
  public static boolean isTable(IExpr dist) {
    return dist.isAST(S.LearnedDistribution, 2) && table((IAST) dist) != null;
  }

  /**
   * Take all values of a table with their frequencies until one isn't accepted.
   *
   * @return <code>false</code> if a value wasn't accepted or there are too many of them
   */
  private static boolean forAllValues(IAST table, BiPredicate<IExpr, IExpr> accept,
      EvalEngine engine) {
    final IAST values = (IAST) table.arg1();
    for (int i = 1; i < values.size(); i++) {
      engine.checkTimeLimit();
      if (!accept.test(values.get(i), table.arg2().getAt(i))) {
        return false;
      }
    }
    if (!table.isList3()) {
      return true;
    }
    // the combinations of the components which weren't learned
    final List<List<IExpr>> components = differentComponents(values);
    double count = 1.0;
    for (List<IExpr> component : components) {
      count *= component.size();
    }
    if (count > MAX_VALUES) {
      return false;
    }
    final Set<IExpr> known = new HashSet<>();
    values.forEach(x -> known.add(x));
    for (int i = 0; i < (int) count; i++) {
      engine.checkTimeLimit();
      final IASTAppendable x = F.ListAlloc(components.size());
      int rest = i;
      for (List<IExpr> component : components) {
        x.append(component.get(rest % component.size()));
        rest /= component.size();
      }
      if (!known.contains(x) && !accept.test(x, table.arg3())) {
        return false;
      }
    }
    return true;
  }

  /** The different components of the vectors for each position. */
  private static List<List<IExpr>> differentComponents(IAST values) {
    final List<List<IExpr>> components = new ArrayList<>();
    for (int j = 1; j <= values.arg1().argSize(); j++) {
      final Set<IExpr> component = new LinkedHashSet<>();
      for (IExpr value : values) {
        component.add(value.getAt(j));
      }
      components.add(new ArrayList<>(component));
    }
    return components;
  }

  /** The strings and symbols in the values. */
  private static Set<IExpr> names(IAST table) {
    final Set<IExpr> names = new HashSet<>();
    table.arg1().has(x -> {
      if (x.isString() || x.isVariable()) {
        names.add(x);
      }
      return false;
    }, false);
    return names;
  }

  /** The expression with the value for the variable, or its components for a list of variables. */
  private static @AllowNIL IExpr insert(IExpr expr, IExpr x, IExpr value, EvalEngine engine) {
    if (!x.isList()) {
      return engine.evaluate(F.subst(expr, x, value));
    }
    if (!value.isList() || value.argSize() != x.argSize()) {
      return F.NIL;
    }
    return engine.evaluate(F.subst(expr, y -> {
      final int position = ((IAST) x).indexOf(y);
      return position > 0 ? value.getAt(position) : F.NIL;
    }));
  }

  /**
   * The expectation of an expression for a table, see {@link #isTable(IExpr)}.
   *
   * @param x the variable, or the list of the variables for the components of a vector
   * @return {@link F#NIL} if the expression contains a name for one of the values, or if there are
   *         too many values
   */
  public static @AllowNIL IExpr expectation(IAST dist, IExpr expr, IExpr x, EvalEngine engine) {
    final IAST table = table(dist);
    final Set<IExpr> names = names(table);
    final IASTAppendable sum = F.PlusAlloc(table.arg1().argSize());
    return forAllValues(table, (value, frequency) -> {
      final IExpr term = insert(expr, x, value, engine);
      if (term.isNIL() || term.has(y -> names.contains(y), false)) {
        return false;
      }
      sum.append(F.Times(frequency, term));
      return true;
    }, engine) ? engine.evaluate(sum) : F.NIL;
  }

  /**
   * The probability of a predicate for a table, see {@link #isTable(IExpr)}.
   *
   * @param x the variable, or the list of the variables for the components of a vector
   * @return {@link F#NIL} if the predicate isn't decided for a value, or if there are too many
   *         values
   */
  public static @AllowNIL IExpr probability(IAST dist, IExpr predicate, IExpr x,
      EvalEngine engine) {
    final double[] sum = new double[1];
    return forAllValues(table(dist), (value, frequency) -> {
      final IExpr test = insert(predicate, x, value, engine);
      if (test.isTrue()) {
        sum[0] += frequency.evalf();
      }
      return test.isTrue() || test.isFalse();
    }, engine) ? F.num(Math.min(1.0, sum[0])) : F.NIL;
  }

  @Override
  public IExpr parameterAssumptions(IAST dist) {
    return S.True;
  }

  /** How deeply lists are nested in the expression. */
  private static int depth(IExpr x) {
    int depth = 0;
    if (x.isList()) {
      for (IExpr element : (IAST) x) {
        depth = Math.max(depth, depth(element));
      }
      depth++;
    }
    return depth;
  }

  /** Whether the table has a frequency for all combinations and each component of x occurs in it. */
  private static boolean isCombination(IExpr x, IAST table) {
    if (!table.isList3() || !x.isList() || x.argSize() != table.arg1().first().argSize()) {
      return false;
    }
    for (int j = 1; j <= x.argSize(); j++) {
      final int position = j;
      if (!((IAST) table.arg1())
          .exists(value -> value.getAt(position).equals(x.getAt(position)))) {
        return false;
      }
    }
    return true;
  }

  /** A random combination of the components of the values which isn't one of the values. */
  private static IExpr randomCombination(Set<IExpr> known, List<List<IExpr>> components,
      Random random) {
    while (true) {
      // known is smaller than the set of the combinations
      final IExpr x = F.mapRange(0, components.size(), j -> {
        final List<IExpr> component = components.get(j);
        return component.get(random.nextInt(component.size()));
      });
      if (!known.contains(x)) {
        return x;
      }
      EvalEngine.get().checkTimeLimit();
    }
  }

  @Override
  public @AllowNIL IExpr pdf(IAST dist, IExpr x, EvalEngine engine) {
    if (x.isPresent()) {
      x = TrainingMethod.dense(x);
    }
    final IAST table = table(dist);
    if (table != null) {
      if (x.isNIL()) {
        return F.NIL;
      }
      final IAST values = (IAST) table.arg1();
      final int index = values.indexOf(x);
      if (index > 0) {
        return table.arg2().getAt(index);
      }
      if (x.isList() && !x.isEmptyList() && depth(x) >= depth(values)) {
        // a list of examples is nested more deeply than an example
        return ((IAST) x).map(v -> F.PDF(dist, v), 1);
      }
      if (isCombination(x, table)) {
        return table.arg3();
      }
      // a variable may get one of the values later
      final Set<IExpr> names = names(table);
      return x.has(y -> y.isVariable() && !y.isBuiltInSymbol() && !names.contains(y), false)
          ? F.NIL
          : F.C0;
    }
    final IExpr univariate = univariate(dist);
    if (univariate.isPresent()) {
      return x.isPresent() ? F.PDF(univariate, x) : F.unaryAST1(S.PDF, univariate);
    }
    final IAST[] components = components(dist);
    if (components == null || !x.isList() || x.isEmptyList()) {
      return F.NIL;
    }
    final double[][] points = x.first().isList() ? TrainingMethod.rows(x)
        : TrainingMethod.row(x) == null ? null : new double[][] {TrainingMethod.row(x)};
    if (points != null && points[0].length == components[1].arg1().first().argSize()) {
      final double[] densities = densities(components, points, engine);
      if (densities != null) {
        return x.first().isList() ? TrainingMethod.vector(densities) : F.num(densities[0]);
      }
    }
    if (x.first().isList()) {
      return ((IAST) x).map(v -> F.PDF(dist, v), 1);
    }
    if (x.argSize() != components[1].arg1().first().argSize()) {
      return F.NIL;
    }
    final IASTAppendable sum = F.PlusAlloc(components[0].argSize());
    for (int i = 1; i < components[0].size(); i++) {
      engine.checkTimeLimit();
      sum.append(engine.evaluate(F.Times(components[0].get(i), F.PDF(components[1].get(i), x))));
    }
    return sum;
  }

  /**
   * The densities of a mixture of multinormal distributions at the points, or <code>null</code> if
   * a covariance matrix isn't positive definite.
   */
  private static double[] densities(IAST[] components, double[][] points, EvalEngine engine) {
    final double[] weights = components[0].toDoubleVector();
    final double[] result = new double[points.length];
    double[][] covariance = null;
    double[][] root = null;
    for (int c = 0; c < weights.length; c++) {
      engine.checkTimeLimit();
      final IExpr normal = components[1].get(c + 1);
      final double[] mean = normal.first().toDoubleVector();
      final double[][] next = normal.second().toDoubleMatrix();
      if (mean == null || next == null) {
        return null;
      }
      if (!Arrays.deepEquals(next, covariance)) {
        // the kernels of an estimated density have the same one
        covariance = next;
        root = GaussianMixtureFit.cholesky(covariance);
        if (root == null) {
          return null;
        }
      }
      for (int i = 0; i < points.length; i++) {
        result[i] += weights[c] * Math.exp(GaussianMixtureFit.logDensity(points[i], mean, root));
      }
    }
    return result;
  }

  @Override
  public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
    final IExpr univariate = univariate(dist);
    if (univariate.isNIL()) {
      return F.NIL;
    }
    return x.isPresent() ? F.CDF(univariate, x) : F.unaryAST1(S.CDF, univariate);
  }

  @Override
  public @AllowNIL IExpr inverseCDF(IAST dist, IExpr q, EvalEngine engine) {
    final IExpr univariate = univariate(dist);
    if (univariate.isNIL() || q.isNIL()) {
      return F.NIL;
    }
    if (!isMixture(univariate)) {
      return F.Quantile(univariate, q);
    }
    if (q.isList()) {
      return ((IAST) q).map(v -> F.InverseCDF(dist, v), 1);
    }
    final double p = q.evalfNaN();
    if (!(p >= 0.0 && p <= 1.0)) {
      return F.NIL;
    }
    if (p == 0.0 || p == 1.0) {
      return p == 0.0 ? F.CNInfinity : F.CInfinity;
    }
    final double[] weights = univariate.first().toDoubleVector();
    final int k = weights.length;
    final double[] means = new double[k];
    final double[] deviations = new double[k];
    double low = Double.POSITIVE_INFINITY;
    double high = Double.NEGATIVE_INFINITY;
    final double z = Math.abs(org.hipparchus.util.FastMath.sqrt(2.0) * Erf.erfcInv(2.0 * p));
    for (int i = 0; i < k; i++) {
      final IExpr normal = univariate.second().getAt(i + 1);
      means[i] = normal.first().evalf();
      deviations[i] = normal.second().evalf();
      low = Math.min(low, means[i] - z * deviations[i]);
      high = Math.max(high, means[i] + z * deviations[i]);
    }
    for (int step = 0; step < QUANTILE_STEPS && low < high; step++) {
      final double middle = low + 0.5 * (high - low);
      if (middle == low || middle == high) {
        break;
      }
      double sum = 0.0;
      for (int i = 0; i < k; i++) {
        sum += weights[i] * 0.5 * Erf.erfc((means[i] - middle) / (deviations[i] * Math.sqrt(2.0)));
      }
      if (sum < p) {
        low = middle;
      } else {
        high = middle;
      }
    }
    return F.num(high);
  }

  @Override
  public @AllowNIL IExpr mean(IAST dist) {
    final IExpr univariate = univariate(dist);
    if (univariate.isPresent()) {
      return F.Mean(univariate);
    }
    final IAST[] components = components(dist);
    return components == null ? F.NIL
        : F.Dot(components[0], components[1].map(x -> x.first(), 1));
  }

  @Override
  public @AllowNIL IExpr median(IAST dist) {
    return inverseCDF(dist, F.C1D2, EvalEngine.get());
  }

  @Override
  public @AllowNIL IExpr variance(IAST dist) {
    final IExpr univariate = univariate(dist);
    if (univariate.isPresent()) {
      return F.Variance(univariate);
    }
    final IExpr covariance = covariance(dist, EvalEngine.get());
    return covariance.isPresent() ? F.unaryAST1(S.Diagonal, covariance) : F.NIL;
  }

  @Override
  public @AllowNIL IExpr skewness(IAST dist) {
    final IExpr univariate = univariate(dist);
    return univariate.isPresent() ? F.Skewness(univariate) : F.NIL;
  }

  /** The mean of the covariances and the covariance of the means. */
  @Override
  public @AllowNIL IExpr covariance(IAST dist, EvalEngine engine) {
    final IAST[] components = components(dist);
    if (components == null || univariate(dist).isPresent()) {
      return F.NIL;
    }
    final double[] weights = components[0].toDoubleVector();
    final int d = components[1].arg1().first().argSize();
    final double[] mean = new double[d];
    final double[][] result = new double[d][d];
    final double[][] means = new double[weights.length][];
    for (int i = 0; i < weights.length; i++) {
      means[i] = components[1].get(i + 1).first().toDoubleVector();
      for (int a = 0; a < d; a++) {
        mean[a] += weights[i] * means[i][a];
      }
    }
    for (int i = 0; i < weights.length; i++) {
      final double[][] covariance = components[1].get(i + 1).second().toDoubleMatrix();
      for (int a = 0; a < d; a++) {
        for (int b = 0; b < d; b++) {
          result[a][b] += weights[i]
              * (covariance[a][b] + (means[i][a] - mean[a]) * (means[i][b] - mean[b]));
        }
      }
    }
    return TrainingMethod.matrix(result);
  }

  /** The first index at which the sum of the weights exceeds a random part of their sum. */
  private static int random(double[] weights, Random random) {
    double sum = 0.0;
    for (double weight : weights) {
      sum += weight;
    }
    double rest = random.nextDouble() * sum;
    for (int i = 0; i < weights.length - 1; i++) {
      rest -= weights[i];
      if (rest < 0.0) {
        return i;
      }
    }
    return weights.length - 1;
  }

  /** Random values of a table in which the other combinations are possible, too. */
  private static IAST randomVectors(Random random, IAST values, double[] frequencies, int size) {
    final Set<IExpr> known = new HashSet<>();
    values.forEach(x -> known.add(x));
    final List<List<IExpr>> components = differentComponents(values);
    // the last weight is the one of all other combinations
    final double[] weights = Arrays.copyOf(frequencies, frequencies.length + 1);
    weights[frequencies.length] = Math.max(0.0, 1.0 - Arrays.stream(frequencies).sum());
    return F.mapRange(0, size, i -> {
      final int index = random(weights, random);
      return index < frequencies.length ? values.get(index + 1)
          : randomCombination(known, components, random);
    });
  }

  @Override
  public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
    final IAST table = table(dist);
    if (table != null) {
      final double[] frequencies = table.arg2().toDoubleVector();
      if (table.isList3()) {
        return randomVectors(random, (IAST) table.arg1(), frequencies, size);
      }
      return F.mapRange(0, size,
          i -> table.arg1().getAt(random(frequencies, random) + 1));
    }
    final IAST[] components = components(dist);
    if (components == null) {
      final IExpr univariate = univariate(dist);
      return univariate.isPresent()
          ? EvalEngine.get().evaluate(F.RandomVariate(univariate, F.ZZ(size)))
          : F.NIL;
    }
    final double[] weights = components[0].toDoubleVector();
    final boolean scalar = univariate(dist).isPresent();
    final double[][] means = new double[weights.length][];
    final double[][][] roots = new double[weights.length][][];
    for (int c = 0; c < weights.length; c++) {
      final IExpr normal = components[1].get(c + 1);
      means[c] = scalar ? new double[] {normal.first().evalf()} : normal.first().toDoubleVector();
      roots[c] = scalar ? new double[][] {{normal.second().evalf()}}
          : GaussianMixtureFit.cholesky(normal.second().toDoubleMatrix());
      if (roots[c] == null) {
        return F.NIL;
      }
    }
    return F.mapRange(0, size, i -> {
      final int c = random(weights, random);
      final double[] z = new double[means[c].length];
      final double[] x = means[c].clone();
      for (int a = 0; a < z.length; a++) {
        z[a] = random.nextGaussian();
        for (int b = 0; b <= a; b++) {
          x[a] += roots[c][a][b] * z[b];
        }
      }
      return scalar ? F.num(x[0]) : TrainingMethod.vector(x);
    });
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }
}
