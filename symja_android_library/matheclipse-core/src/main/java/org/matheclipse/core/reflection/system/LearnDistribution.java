package org.matheclipse.core.reflection.system;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;

/**
 * <code>LearnDistribution({x1, x2, ...})</code> - a <code>LearnedDistribution</code> which is
 * fitted to the examples <code>xi</code>. The methods are:
 *
 * <ul>
 * <li><code>"Multinormal"</code> - the normal distribution with the largest likelihood: the mean of
 * the numbers or vectors and their covariance with the divisor <code>n</code>
 * <li><code>"GaussianMixture"</code> - a mixture of normal distributions; without the suboption
 * <code>"ComponentsNumber"</code> the Bayesian information criterion decides their number
 * <li><code>"KernelDensityEstimation"</code> - a normal distribution around each of the examples;
 * the automatic method for numbers and, if there are at most 2000, for vectors of numbers
 * <li><code>"ContingencyTable"</code> - the relative frequencies of the examples, which may be any
 * expressions, after the suboption <code>"AdditiveSmoothing"</code> (<code>0.001</code>) was added to
 * each of the counts; the automatic method for examples with strings or symbols
 * </ul>
 */
public class LearnDistribution extends AbstractEvaluator {

  static final String CONTINGENCY_TABLE = "ContingencyTable";

  private static final String GAUSSIAN_MIXTURE = "GaussianMixture";

  private static final String KERNEL_DENSITY = "KernelDensityEstimation";

  private static final String MULTINORMAL = "Multinormal";

  private static final List<String> KNOWN_METHODS = TrainingMethod.names(CONTINGENCY_TABLE,
      "DecisionTree", GAUSSIAN_MIXTURE, KERNEL_DENSITY, MULTINORMAL);

  private static final List<String> METHODS =
      TrainingMethod.names(CONTINGENCY_TABLE, GAUSSIAN_MIXTURE, KERNEL_DENSITY, MULTINORMAL);

  /** The number which is added to the counts of a table. */
  private static final double SMOOTHING = 0.001;

  /** The largest number of vectors for the kernel density estimation. */
  private static final int MAX_KERNELS = 2000;

  public LearnDistribution() {}

  @Override
  public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
    if (ast.argSize() < 1) {
      return F.NIL;
    }
    ast = ast.setAtCopy(1, TrainingMethod.dense(ast.arg1()));
    final TrainingMethod method = TrainingMethod.of(ast, KNOWN_METHODS, METHODS, engine);
    if (method == null || method.argSize != 1 || !ast.arg1().isList()
        || ast.arg1().isEmptyList()) {
      return F.NIL;
    }
    final boolean smoothing = CONTINGENCY_TABLE.equals(method.name);
    final int components = smoothing ? 0
        : method.positiveInteger(S.LearnDistribution,
            GAUSSIAN_MIXTURE.equals(method.name) ? "ComponentsNumber" : "", engine);
    final double added = smoothing
        ? method.nonNegative(S.LearnDistribution, "AdditiveSmoothing", SMOOTHING, engine)
        : SMOOTHING;
    if (components < 0 || Double.isNaN(added)) {
      return F.NIL;
    }
    final IAST examples = (IAST) ast.arg1();
    String name = method.name;
    if (name == null) {
      name = isNominal(examples) ? CONTINGENCY_TABLE
          : examples.argSize() > MAX_KERNELS && examples.arg1().isList() ? MULTINORMAL
              : KERNEL_DENSITY;
    }
    if (name.equals(CONTINGENCY_TABLE)) {
      final IAST table = table(examples, added);
      if (table.isNIL()) {
        // The components of the examples have too many combinations for a smoothing of their
        // frequencies; use "AdditiveSmoothing"->0.
        return Errors.printMessage(S.LearnDistribution, "comb", F.CEmptyList, engine);
      }
      return learned(name, table, examples.argSize());
    }
    final double[][] x = TrainingMethod.rows(examples);
    if (x == null) {
      // The examples `1` should be numbers or vectors of numbers.
      return Errors.printMessage(S.LearnDistribution, "exnum", F.list(examples), engine);
    }
    final IExpr distribution = distribution(name, examples, x, components, engine);
    if (distribution.isNIL()) {
      // The examples don't determine a distribution with the method `1`.
      return Errors.printMessage(S.LearnDistribution, "sing", F.list(F.stringx(name)), engine);
    }
    return learned(name, distribution, x.length);
  }

  private static IAST learned(String method, IExpr distribution, int count) {
    return F.unaryAST1(S.LearnedDistribution,
        F.assoc(F.list(F.Rule(F.stringx("Method"), F.stringx(method)),
            F.Rule(F.stringx("ExampleNumber"), F.ZZ(count)),
            F.Rule(F.stringx("Distribution"), distribution))));
  }

  /**
   * Whether there is no number in the examples, or besides numbers there are strings and symbols.
   */
  private static boolean isNominal(IAST examples) {
    if (examples.exists(x -> isName(x))
        && examples.forAll(x -> x.isNumericFunction(true) || isName(x))) {
      return true;
    }
    return examples.forAll(example -> example.isList()
        ? ((IAST) example).forAll(x -> !x.isNumericFunction(true) && !x.isList())
        : !example.isNumericFunction(true));
  }

  private static boolean isName(IExpr x) {
    return x.isString() || (x.isSymbol() && !x.isNumericFunction(true) && !x.isIndeterminate());
  }

  /**
   * <code>{{example, ...}, {frequency, ...}}</code>. For vectors of the same length also the other
   * combinations of their components are possible, whose frequency is the third element.
   *
   * @return {@link F#NIL} if the number of the combinations is too large for a machine number
   */
  private static @AllowNIL IAST table(IAST examples, double added) {
    final Map<IExpr, Integer> counts = new LinkedHashMap<>();
    examples.forEach(x -> counts.merge(x, 1, Integer::sum));
    final IASTAppendable values = F.ListAlloc(counts.size());
    final IASTAppendable frequencies = F.ListAlloc(counts.size());
    // without smoothing the other combinations are impossible
    final double others = added > 0.0 ? combinations(counts.keySet()) - counts.size() : 0.0;
    if (!Double.isFinite(others)) {
      return F.NIL;
    }
    final double total = examples.argSize() + added * (counts.size() + others);
    counts.forEach((value, count) -> {
      values.append(value);
      frequencies.append(F.num((count + added) / total));
    });
    return others > 0.0 ? F.list(values, frequencies, F.num(added / total))
        : F.list(values, frequencies);
  }

  /**
   * The number of the vectors whose components occur at the same position in the examples, or the
   * number of the examples if they aren't vectors of the same length.
   */
  private static double combinations(Set<IExpr> examples) {
    final int length = examples.iterator().next().argSize();
    if (!examples.stream().allMatch(x -> x.isList() && x.argSize() == length)) {
      return examples.size();
    }
    double product = 1.0;
    for (int j = 1; j <= length; j++) {
      final int position = j;
      product *= examples.stream().map(x -> x.getAt(position)).distinct().count();
    }
    return product;
  }

  private static IAST normal(double[] mean, double[][] covariance, boolean scalar) {
    return scalar ? F.NormalDistribution(F.num(mean[0]), F.num(Math.sqrt(covariance[0][0])))
        : F.binaryAST2(S.MultinormalDistribution, TrainingMethod.vector(mean),
            TrainingMethod.matrix(covariance));
  }

  private static @AllowNIL IExpr distribution(String method, IAST examples, double[][] x,
      int components, EvalEngine engine) {
    final boolean scalar = !examples.arg1().isList();
    final int n = x.length;
    final int d = x[0].length;
    if (n < 2) {
      return F.NIL;
    }
    switch (method) {
      case MULTINORMAL: {
        final double[] mean = GaussianMixtureFit.mean(x);
        final double[][] covariance = GaussianMixtureFit.covariance(x, mean, n, engine);
        return n <= d || GaussianMixtureFit.cholesky(covariance) == null ? F.NIL
            : normal(mean, covariance, scalar);
      }
      case GAUSSIAN_MIXTURE: {
        final GaussianMixtureFit fit = GaussianMixtureFit.of(x, components, engine);
        if (fit == null) {
          return F.NIL;
        }
        return F.binaryAST2(S.MixtureDistribution, TrainingMethod.vector(fit.weights),
            F.mapRange(0, fit.weights.length,
                c -> normal(fit.means[c], fit.covariances[c], scalar)));
      }
      default: {
        if (scalar) {
          final IExpr kernels =
              engine.evaluate(F.unaryAST1(S.KernelMixtureDistribution, engine.evalN(examples)));
          return kernels.isAST(S.DataDistribution) ? kernels : F.NIL;
        }
        if (n > MAX_KERNELS) {
          return F.NIL;
        }
        final double[][] covariance =
            GaussianMixtureFit.covariance(x, GaussianMixtureFit.mean(x), n - 1.0, engine);
        // independent kernels with the bandwidths of Silverman's rule
        final double factor = Math.pow(4.0 / ((d + 2.0) * n), 2.0 / (d + 4.0));
        final double[][] kernel = new double[d][d];
        for (int j = 0; j < d; j++) {
          kernel[j][j] = factor * covariance[j][j];
          if (!(kernel[j][j] > 0.0)) {
            return F.NIL;
          }
        }
        return F.binaryAST2(S.MixtureDistribution, F.constantArray(F.num(1.0 / n), n),
            F.mapRange(0, n, i -> normal(x[i], kernel, false)));
      }
    }
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    TrainingMethod.putMessages(newSymbol);
    newSymbol.putMessage(IPatternMatcher.SET, "exnum",
        F.stringx("The examples `1` should be numbers or vectors of numbers."));
    newSymbol.putMessage(IPatternMatcher.SET, "comb",
        F.stringx("The components of the examples have too many combinations for a smoothing of "
            + "their frequencies; use \"AdditiveSmoothing\"->0."));
    newSymbol.putMessage(IPatternMatcher.SET, "sing",
        F.stringx("The examples don't determine a distribution with the method `1`."));
  }
}
