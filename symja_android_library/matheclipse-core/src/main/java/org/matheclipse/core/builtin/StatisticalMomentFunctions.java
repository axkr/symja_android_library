package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.util.DistributionRegion;
import org.matheclipse.core.expression.AbstractFractionSym;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IEvaluator;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.statistics.ICentralMoment;
import org.matheclipse.core.interfaces.statistics.IDistribution;
import org.matheclipse.core.interfaces.statistics.IDiscreteDistribution;
import org.matheclipse.core.interfaces.statistics.IGeneratingFunction;
import org.matheclipse.core.interfaces.statistics.IStatistics;
import org.matheclipse.external.fastutil.ints.IntArrayList;
import org.matheclipse.parser.client.ParserConfig;

public class StatisticalMomentFunctions {

  /** The factor of one matrix entry in a multivariate moment. */
  @FunctionalInterface
  private interface MomentFactor {
    /**
     * @param x the matrix entry
     * @param r the order of its column, not zero
     * @param column the 1-based column of the entry
     */
    IExpr apply(IExpr x, IExpr r, int column);
  }

  /**
   * The multivariate moment of the rows of <code>list</code> for the orders <code>rList</code>: the
   * mean over the rows of the product of <code>factor(x_j, r_j, j)</code>. A column of order 0
   * contributes the factor 1, so <code>0^0</code> is never formed.
   *
   * @param list a matrix with <code>rList.argSize()</code> columns
   */
  private static IExpr multivariateMoment(IAST list, IAST rList, MomentFactor factor,
      EvalEngine engine) {
    final int n = list.argSize();
    final int m = rList.argSize();
    IASTAppendable sum = F.PlusAlloc(n);
    for (int i = 1; i <= n; i++) {
      IAST row = (IAST) list.get(i);
      IASTAppendable prod = F.TimesAlloc(m);
      for (int j = 1; j <= m; j++) {
        IExpr r = rList.get(j);
        if (r.isZero()) {
          continue;
        }
        prod.append(factor.apply(row.get(j), r, j));
      }
      sum.append(prod.oneIdentity1());
    }
    return engine.evaluate(F.Divide(sum, F.ZZ(n)));
  }

  private static class Initializer {

    private static void init() {
      S.CentralMomentGeneratingFunction.setEvaluator(new CentralMomentGeneratingFunction());
      S.CharacteristicFunction.setEvaluator(new CharacteristicFunction());
      S.Cumulant.setEvaluator(new Cumulant());
      S.CumulantGeneratingFunction.setEvaluator(new CumulantGeneratingFunction());
      S.CentralMoment.setEvaluator(new CentralMoment());
      S.FactorialMoment.setEvaluator(new FactorialMoment());
      S.FactorialMomentGeneratingFunction.setEvaluator(new FactorialMomentGeneratingFunction());
      S.Moment.setEvaluator(new Moment());
      S.MomentEvaluate.setEvaluator(new MomentEvaluate());
      S.MomentGeneratingFunction.setEvaluator(new MomentGeneratingFunction());
    }
  }

  private static final class Moment extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        // Moment(r) represents the order r formal raw moment.
        return F.NIL;
      }

      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();

      if (arg1.isAST() && arg1.isDistribution()) {
        IStatistics statistics = ((IAST) arg1).headInstanceOf(IStatistics.class);
        if (statistics != null) {
          IExpr moment = statistics.moment((IAST) arg1, arg2);
          if (moment.isPresent()) {
            return engine.evaluate(moment);
          }
        }
        return F.NIL;
      }
      if (TransformedDistributionMoments.isTransformed(arg1)) {
        return TransformedDistributionMoments.moment(arg1, arg2, engine);
      }

      if (arg1.isList()) {
        IAST list = (IAST) arg1;
        IntArrayList dimensions = nonEmptyDimensions(list);
        if (dimensions == null) {
          return F.NIL;
        }
        int N = list.argSize();

        if (arg2.isList()) {
          // Multivariate
          IAST rList = (IAST) arg2;
          int m = rList.argSize();
          if (dimensions.size() == 2 && dimensions.getInt(1) == m) {
            return multivariateMoment(list, rList,
                (x, r, column) -> r.isOne() ? x : F.Power(x, r), engine);
          } else if (dimensions.size() > 2) {
            // Fallback layout reduction for higher dimensional arrays
            return engine.evaluate(
                F.ArrayReduce(F.Function(F.Moment(F.Slot1, arg2)), list, F.List(F.C1, F.C2)));
          }
        } else {
          // Scalar
          if (arg2.isZero()) {
            if (dimensions.size() == 1)
              return F.C1;
            if (dimensions.size() == 2)
              return F.constantArray(F.C1, dimensions.getInt(1));
          }

          if (dimensions.size() == 1) {
            return engine.evaluate(F.Divide(F.Total(F.Power(list, arg2)), F.ZZ(N)));
          } else if (dimensions.size() > 1) {
            return engine.evaluate(F.ArrayReduce(F.Function(F.Moment(F.Slot1, arg2)), list, F.C1));
          }
        }
        return F.NIL;
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   * The dimensions of a list of data for a moment function.
   *
   * @return <code>null</code> if the list is empty or has an empty dimension
   */
  private static IntArrayList nonEmptyDimensions(IAST list) {
    IntArrayList dimensions = LinearAlgebraUtil.dimensions(list);
    if (dimensions.size() == 0 || dimensions.contains(0) || list.argSize() == 0) {
      return null;
    }
    if (dimensions.size() == 1 && list.exists(x -> x.isList())) {
      // a ragged array like {{1,2},{3}} has the dimensions of a vector
      return null;
    }
    return dimensions;
  }

  private static final class CentralMoment extends AbstractEvaluator {

    // CPD-OFF moment evaluators share the argument checks, the per-element moments differ
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        // CentralMoment(r) represents the order r formal central moment.
        return F.NIL;
      }

      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();

      if (arg1.isList()) {
        IAST list = (IAST) arg1;
        IntArrayList dimensions = nonEmptyDimensions(list);
        if (dimensions == null) {
          return F.NIL;
        }
        int N = list.argSize();

        if (arg2.isList()) {
          // Multivariate
          IAST rList = (IAST) arg2;
          int m = rList.argSize();
          if (dimensions.size() == 2 && dimensions.getInt(1) == m) {
            IExpr meanVec = engine.evaluate(F.Mean(list));
            if (meanVec.isList() && ((IAST) meanVec).argSize() == m) {
              IAST means = (IAST) meanVec;
              return multivariateMoment(list, rList, (x, r, column) -> {
                IExpr diff = engine.evaluate(F.Subtract(x, means.get(column)));
                return r.isOne() ? diff : F.Power(diff, r);
              }, engine);
            }
          } else if (dimensions.size() > 2) {
            // Fallback layout reduction for higher dimensional arrays
            return engine.evaluate(F.ArrayReduce(F.Function(F.CentralMoment(F.Slot1, arg2)), list,
                F.List(F.C1, F.C2)));
          }
        } else {
          // Scalar
          if (arg2.isZero()) {
            if (dimensions.size() == 1)
              return F.C1;
            if (dimensions.size() == 2)
              return F.constantArray(F.C1, dimensions.getInt(1));
          }

          if (dimensions.size() == 1) {
            IExpr mean = engine.evaluate(F.Mean(list));
            return engine
                .evaluate(F.Divide(F.Total(F.Power(F.Subtract(list, mean), arg2)), F.ZZ(N)));
          } else if (dimensions.size() > 1) {
            return engine
                .evaluate(F.ArrayReduce(F.Function(F.CentralMoment(F.Slot1, arg2)), list, F.C1));
          }
        }
        return F.NIL;
      }

      try {
        if (arg1.isAST()) {
          IAST dist = (IAST) arg1;
          if (dist.head().isSymbol()) {
            ISymbol head = (ISymbol) dist.head();
            if (head instanceof IBuiltInSymbol) {
              IEvaluator evaluator = ((IBuiltInSymbol) head).getEvaluator();
              if (evaluator instanceof ICentralMoment) {
                ICentralMoment centralMoment = (ICentralMoment) evaluator;
                dist = centralMoment.checkParameters(dist);
                if (dist.isNIL()) {
                  // invalid parameters
                  return F.NIL;
                }
                IExpr result = centralMoment.centralMoment(dist, arg2, engine);
                if (result.isPresent()) {
                  return StandardizedMoments.mergePieces(result);
                }
              }
            }
          }
        }
        return centralMomentByExpectation(arg1, arg2, engine);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return Errors.printMessage(S.CentralMoment, rex, engine);
      }
    }
    // CPD-ON

    /** The milliseconds to find a central moment for the exact values of machine numbers. */
    private static final long EXACT_MOMENT_MILLIS = 5000L;

    /**
     * The central moment of a distribution with machine numbers as parameters, computed with their
     * exact values, if the mean is large compared with the standard deviation: the moments and the
     * integrals for <code>UniformDistribution({1000000.0,1000001.0})</code> cancel to the last digit
     * in machine arithmetic.
     *
     * @return {@link F#NIL} if the digits don't cancel or the exact central moment is not rational
     */
    private static @AllowNIL IExpr exactCentralMoment(IAST dist, IExpr r, IExpr mean,
        EvalEngine engine) {
      if (!mean.isReal() || dist.isFree(x -> x instanceof Num, false)) {
        return F.NIL;
      }
      final IExpr variance = engine.evaluate(F.Variance(dist));
      if (!variance.isReal() || !variance.isPositive()) {
        return F.NIL;
      }
      final double digits = r.evalf()
          * Math.log10(Math.abs(mean.evalf()) / Math.sqrt(variance.evalf()));
      if (!(digits > CANCELLED_DIGITS)) {
        return F.NIL;
      }
      final IExpr exact = dist.replaceAll(
          x -> x instanceof Num ? AbstractFractionSym.valueOfExact(((Num) x).doubleValue())
              : F.NIL);
      final IExpr moment = exact.isNIL() ? F.NIL
          : TimeLimits.evaluateOrNil(F.CentralMoment(exact, r), EXACT_MOMENT_MILLIS);
      return moment.isPresent() && moment.isRational() ? engine.evalN(moment) : F.NIL;
    }

    /** The number of digits which a central moment may lose without an exact calculation. */
    private static final double CANCELLED_DIGITS = 6.0;

    /** Whether the third moment is known; it is indeterminate for a distribution with one value. */
    private static boolean hasThirdMoment(IExpr dist, EvalEngine engine) {
      final IExpr moment = engine.evaluate(F.Moment(dist, F.C3));
      return moment.isFree(S.Moment) && !moment.isIndeterminate();
    }

    /** The highest order of a central moment computed from the moments. */
    private static final int MAX_MOMENT_ORDER = 32;

    /**
     * The central moment <code>Expectation((x-Mean(dist))^r, x \[Distributed] dist)</code> of order
     * <code>r</code>, a nonnegative integer, of a distribution without its own formula: from the
     * moments when they are known, else as an expectation.
     *
     * @return {@link F#NIL} if <code>r</code> isn't a nonnegative integer, <code>dist</code> no
     *         distribution or the mean or the expectation stay unevaluated
     */
    private static @AllowNIL IExpr centralMomentByExpectation(IExpr dist, IExpr r,
        EvalEngine engine) {
      if (TransformedDistributionMoments.isTransformed(dist)) {
        return TransformedDistributionMoments.centralMoment(dist, r, engine);
      }
      if (!r.isInteger() || r.isNegative() || !dist.isDistribution()) {
        return F.NIL;
      }
      IDistribution distribution = ((IAST) dist).headInstanceOf(IDistribution.class);
      if (distribution == null || distribution.checkParameters((IAST) dist).isNIL()) {
        // invalid parameters
        return F.NIL;
      }
      if (r.isZero()) {
        return F.C1;
      }
      if (dist.isAST(S.FrechetDistribution, 3)) {
        final int n = r.toIntDefault();
        if (n >= 3 && n <= MAX_MOMENT_ORDER) {
          return engine.evaluate(StandardizedMoments.frechetCentralMoment((IAST) dist, n));
        }
      }
      if ((dist.isAST(S.ParetoDistribution, 3) || dist.isAST(S.ParetoDistribution, 4))
          && r.equals(F.C3)) {
        return engine.evaluate(StandardizedMoments.paretoThirdCentralMoment((IAST) dist));
      }
      IExpr mean = engine.evaluate(F.Mean(dist));
      if (!mean.isFree(S.Mean)) {
        return F.NIL;
      }
      if (r.equals(F.C2) && mean.isDirectedInfinity()) {
        // no difference to the mean
        final IExpr variance = engine.evaluate(F.Variance(dist));
        return variance.isFree(S.Variance) ? variance : F.NIL;
      }
      if (r.equals(F.C4) || (r.equals(F.C3) && !hasThirdMoment(dist, engine))) {
        // from the closed form of the kurtosis or, if the moments aren't known, of the skewness
        final IBuiltInSymbol head = r.equals(F.C4) ? S.Kurtosis : S.Skewness;
        final IExpr variance = engine.evaluate(F.Variance(dist));
        if (variance.isZero() && variance.isExactNumber()) {
          // a distribution with a single value has no such ratio
          return F.C0;
        }
        final IExpr ratio = engine.evaluate(F.unaryAST1(head, dist));
        if (ratio.isFree(head) && variance.isFree(S.Variance) && ratio.isFree(S.CentralMoment)
            && !variance.isDirectedInfinity() && !variance.isIndeterminate()
            && !ratio.isIndeterminate() && !ratio.isComplexInfinity()) {
          return engine.evaluate(F.Together(
              StandardizedMoments.scaled(ratio, variance, r.equals(F.C4) ? F.C2 : F.C3D2)));
        }
      }
      final IExpr exact = exactCentralMoment((IAST) dist, r, mean, engine);
      if (exact.isPresent()) {
        return exact;
      }
      // from the moments: Sum(Binomial(r,k)*Moment(dist,k)*(-mean)^(r-k), {k,0,r})
      int order = r.toIntDefault();
      if (order > 0 && order <= MAX_MOMENT_ORDER) {
        IASTAppendable sum = F.PlusAlloc(order + 1);
        boolean moments = true;
        for (int k = 0; k <= order; k++) {
          IExpr moment = k == 0 ? F.C1 : engine.evaluate(F.Moment(dist, F.ZZ(k)));
          if (!moment.isFree(S.Moment)) {
            moments = false;
            break;
          }
          // (-mean)^0 is 1, also for a zero mean
          sum.append(F.Times(F.Binomial(F.ZZ(order), F.ZZ(k)), moment,
              k == order ? F.C1 : F.Power(F.Negate(mean), F.ZZ(order - k))));
        }
        if (moments) {
          return engine.evaluate(F.Together(sum));
        }
      }
      ISymbol x = F.Dummy("x");
      IExpr value = engine.evaluate(
          F.Expectation(F.Power(F.Subtract(x, mean), r), F.Distributed(x, (IAST) dist)));
      return value.isFree(S.Expectation) ? value : F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static class Cumulant extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        // Cumulant(r) represents the formal cumulant.
        return F.NIL;
      }

      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();

      int m;
      int[] R;
      if (arg2.isList()) {
        IAST rList = (IAST) arg2;
        m = rList.argSize();
        R = new int[m];
        for (int i = 1; i <= m; i++) {
          int r = rList.get(i).toMachineInt();
          if (r < 0) {
            return F.NIL;
          }
          R[i - 1] = r;
        }
      } else {
        int r = arg2.toMachineInt();
        if (r < 0) {
          return arg2.isVariable() && arg1.isAST()
              ? RandomVariables.symbolicCumulant((IAST) arg1, arg2)
              : F.NIL;
        }
        m = 1;
        R = new int[] {r};
      }

      int totalR = 0;
      for (int i = 0; i < m; i++) {
        totalR += R[i];
      }

      if (totalR == 0) {
        return F.C0;
      }

      if (m == 1 && TransformedDistributionMoments.isTransformed(arg1)) {
        IExpr cumulant = TransformedDistributionMoments.cumulant(arg1, totalR, engine);
        if (cumulant.isPresent()) {
          return cumulant;
        }
        if (totalR == 1) {
          return TransformedDistributionMoments.mean(arg1, engine);
        }
        if (TransformedDistributionMoments.centralMoment(arg1, F.ZZ(totalR), engine).isNIL()) {
          return F.NIL;
        }
      }

      if (totalR == 1) {
        int k = 0;
        for (int i = 0; i < m; i++) {
          if (R[i] == 1) {
            k = i;
            break;
          }
        }
        if (arg1.isVector() <= 0 && arg1.isMatrix(false) == null && !arg1.isDistribution()) {
          // The first argument `1` is expected to be `1`.
          return Errors.printMessage(S.Cumulant, "arg1",
              F.List(arg1, F.stringx("a vector, matrix or a distribution")), engine);
        }
        if (arg1.isList()) {
          IAST data = (IAST) arg1;
          int[] dims = data.isMatrix();
          if (dims != null && dims[1] == m) {
            IASTAppendable col = F.ListAlloc(dims[0]);
            for (int i = 1; i <= dims[0]; i++) {
              col.append(((IAST) data.get(i)).get(k + 1));
            }
            return engine.evaluate(F.Mean(col));
          } else if (m == 1) {
            return engine.evaluate(F.Mean(arg1));
          }
        }
        // Fallback for distributions
        if (m == 1) {
          return engine.evaluate(F.Mean(arg1));
        }
        IExpr meanVec = engine.evaluate(F.Mean(arg1));
        if (meanVec.isList() && ((IAST) meanVec).argSize() >= k + 1) {
          return ((IAST) meanVec).get(k + 1);
        }
        return F.NIL;
      }

      // totalR >= 2
      int[] strides = new int[m];
      strides[m - 1] = 1;
      for (int j = m - 2; j >= 0; j--) {
        strides[j] = strides[j + 1] * (R[j + 1] + 1);
      }
      long totalSize = strides[0] * (R[0] + 1);

      if (totalSize > Config.MAX_AST_SIZE || totalSize < 0) {
        ASTElementLimitExceeded.throwIt(totalSize);
      }
      IExpr[] kArr = new IExpr[(int) totalSize];
      IExpr[] cArr = new IExpr[(int) totalSize];

      boolean isList = arg1.isList();
      int N = 0;
      IExpr[] means = null;
      boolean isMatrix = false;
      if (isList) {
        IAST data = (IAST) arg1;
        N = data.argSize();
        if (N == 0)
          return F.NIL;
        int[] dims = data.isMatrix();
        if (dims != null && dims[1] == m) {
          isMatrix = true;
          means = new IExpr[m];
          for (int j = 0; j < m; j++) {
            IASTAppendable col = F.ListAlloc(N);
            for (int i = 1; i <= N; i++) {
              col.append(((IAST) data.get(i)).get(j + 1));
            }
            means[j] = engine.evaluate(F.Mean(col));
          }
        } else if (m == 1) {
          means = new IExpr[1];
          means[0] = engine.evaluate(F.Mean(arg1));
        } else {
          return F.NIL;
        }
      }

      for (int idx = 0; idx < totalSize; idx++) {
        int[] gamma = new int[m];
        int temp = idx;
        int sumGamma = 0;
        for (int j = 0; j < m; j++) {
          gamma[j] = temp / strides[j];
          temp = temp % strides[j];
          sumGamma += gamma[j];
        }

        if (sumGamma < 2) {
          continue;
        }

        IExpr c_gamma = F.NIL;
        if (isList) {
          IASTAppendable sum = F.PlusAlloc(N);
          IAST data = (IAST) arg1;
          for (int i = 1; i <= N; i++) {
            IASTAppendable prod = F.TimesAlloc(m);
            for (int j = 0; j < m; j++) {
              if (gamma[j] == 0)
                continue;
              IExpr elem = isMatrix ? ((IAST) data.get(i)).get(j + 1) : data.get(i);
              IExpr diff = engine.evaluate(F.Subtract(elem, means[j]));
              if (gamma[j] == 1) {
                prod.append(diff);
              } else {
                prod.append(F.Power(diff, F.ZZ(gamma[j])));
              }
            }
            sum.append(prod.argSize() == 1 ? prod.arg1() : prod);
          }
          c_gamma = engine.evaluate(F.Divide(sum, F.ZZ(N)));
        } else {
          IExpr orderArg;
          if (m == 1) {
            orderArg = F.ZZ(gamma[0]);
          } else {
            IASTAppendable gammaList = F.ListAlloc(m);
            for (int g : gamma) {
              gammaList.append(F.ZZ(g));
            }
            orderArg = gammaList;
          }
          // For distributions/symbolic evaluation, fallback to CentralMoment evaluator
          c_gamma = engine.evaluate(F.CentralMoment(arg1, orderArg));
        }
        cArr[idx] = c_gamma;

        int i_choice = 0;
        for (int j = 0; j < m; j++) {
          if (gamma[j] >= 1) {
            i_choice = j;
            break;
          }
        }

        IASTAppendable sum = F.PlusAlloc(16);
        for (int betaIdx = 0; betaIdx < idx; betaIdx++) {
          if (kArr[betaIdx] == null)
            continue;
          int[] beta = new int[m];
          int t2 = betaIdx;
          int sumBeta = 0;
          boolean lessEqual = true;
          for (int j = 0; j < m; j++) {
            beta[j] = t2 / strides[j];
            t2 = t2 % strides[j];
            sumBeta += beta[j];
            if (beta[j] > gamma[j]) {
              lessEqual = false;
              break;
            }
          }

          if (!lessEqual || beta[i_choice] < 1 || sumBeta < 2) {
            continue;
          }

          int diffIdx = 0;
          for (int j = 0; j < m; j++) {
            diffIdx += (gamma[j] - beta[j]) * strides[j];
          }

          IExpr c_diff = cArr[diffIdx];
          if (c_diff == null || c_diff.isZero())
            continue;

          IExpr binomProduct = F.C1;
          for (int j = 0; j < m; j++) {
            int n_val = gamma[j] - (j == i_choice ? 1 : 0);
            int k_val = beta[j] - (j == i_choice ? 1 : 0);
            if (n_val > 0 && k_val > 0 && n_val != k_val) {
              binomProduct =
                  engine.evaluate(F.Times(binomProduct, F.Binomial(F.ZZ(n_val), F.ZZ(k_val))));
            }
          }

          sum.append(F.Times(binomProduct, kArr[betaIdx], c_diff));
        }

        if (sum.argSize() == 0) {
          kArr[idx] = c_gamma;
        } else {
          kArr[idx] = engine.evaluate(F.Subtract(c_gamma, sum));
        }
      }
      return kArr[(int) (totalSize - 1)];
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /** The largest order of a factorial power which is expanded into a polynomial. */
  private static final int MAX_FACTORIAL_ORDER = 100;

  /**
   * Write every <code>FactorialPower(x, n)</code> with a small non-negative integer <code>n</code>
   * as the polynomial <code>x*(x-1)*...*(x-n+1)</code>.
   */
  static IExpr expandFactorialPowers(IExpr expr, EvalEngine engine) {
    if (expr.isFree(S.FactorialPower, true)) {
      return expr;
    }
    IExpr expanded = expr.replaceAll(x -> expandFactorialPower(x));
    return expanded.isPresent() ? engine.evaluate(F.Expand(expanded)) : expr;
  }

  /**
   * @return {@link F#NIL} if <code>x</code> is no <code>FactorialPower</code> with a small
   *         non-negative integer exponent
   */
  @AllowNIL
  private static IExpr expandFactorialPower(IExpr x) {
    if (x.isAST(S.FactorialPower, 3)) {
      final int n = x.second().toIntDefault();
      if (n >= 0 && n <= MAX_FACTORIAL_ORDER) {
        return F.mapRange(S.Times, 0, n, i -> F.Subtract(x.first(), F.ZZ(i)));
      }
    }
    return F.NIL;
  }

  /** The largest order of a factorial power in <code>expr</code>, which isn't expanded there. */
  static int factorialOrder(IExpr expr) {
    final int[] order = new int[1];
    expr.has(x -> {
      if (x.isAST(S.FactorialPower, 3)) {
        order[0] = Math.max(order[0], x.second().toIntDefault());
      }
      return false;
    }, true);
    return order[0];
  }

  /** Up to this order the terms of a factorial moment are too small to cancel each other. */
  private static final int MAX_INEXACT_FACTORIAL_ORDER = 4;

  /**
   * Compute a sum of raw moments, whose coefficients are the ones of a factorial power. They grow
   * like <code>(order-1)!</code> with alternating signs, so inexact numbers are replaced by rational
   * ones and only the result is rounded.
   *
   * @param arguments the arguments of <code>function</code>
   * @param order the order of the factorial power
   * @return {@link F#NIL} if <code>function</code> gives no result
   */
  static @AllowNIL IExpr withExactNumbers(IAST arguments, int order,
      java.util.function.Function<IAST, IExpr> function, EvalEngine engine) {
    if (arguments.isFree(x -> x.isInexactNumber(), true)) {
      return function.apply(arguments);
    }
    IExpr result = F.NIL;
    final boolean numericMode = engine.isNumericMode();
    try {
      engine.setNumericMode(false);
      IExpr rational = engine.evaluate(F.Rationalize(arguments, F.C0));
      if (rational.isList() && rational.argSize() == arguments.argSize()) {
        result = function.apply((IAST) rational);
      }
    } finally {
      engine.setNumericMode(numericMode);
    }
    if (result.isNIL()) {
      return order <= MAX_INEXACT_FACTORIAL_ORDER ? function.apply(arguments) : F.NIL;
    }
    return roundExact(result, arguments, order, engine);
  }

  /** Round an exact result to the precision of the inexact numbers in <code>arguments</code>. */
  private static IExpr roundExact(IExpr exact, IAST arguments, int order, EvalEngine engine) {
    final boolean machine = !arguments.isFree(x -> x.isMachineNumber(), true);
    final long precision =
        machine ? ParserConfig.MACHINE_PRECISION : arguments.determinePrecision(false);
    if (!exact.isNumericFunction(true)) {
      return machine ? engine.evalN(exact) : engine.evalN(exact, precision);
    }
    // the digits which the terms of the sum lose
    final long lost = (long) Math.ceil(2.0 * org.hipparchus.special.Gamma.logGamma(order + 1.0) / Math.log(10.0)) + 20L;
    final IExpr value =
        exact.isRational() ? exact : engine.evalN(exact, precision + lost);
    if (machine) {
      return value.isReal() ? F.num(value.evalf()) : engine.evalN(value);
    }
    return engine.evalN(value, precision);
  }

  private static final class FactorialMoment extends AbstractEvaluator {

    // CPD-OFF moment evaluators share the argument checks, the per-element moments differ
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        // FactorialMoment(r) represents the order r formal factorial moment.
        return F.NIL;
      }

      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();

      if (arg1.isList()) {
        IAST list = (IAST) arg1;
        IntArrayList dimensions = nonEmptyDimensions(list);
        if (dimensions == null) {
          return F.NIL;
        }
        int N = list.argSize();

        if (arg2.isList()) {
          // Multivariate
          IAST rList = (IAST) arg2;
          int m = rList.argSize();
          if (dimensions.size() == 2 && dimensions.getInt(1) == m) {
            return multivariateMoment(list, rList,
                (x, r, column) -> factorialPower2(x, r), engine);
          } else if (dimensions.size() > 2) {
            // Fallback layout reduction for higher dimensional arrays
            return engine.evaluate(F.ArrayReduce(F.Function(F.FactorialMoment(F.Slot1, arg2)), list,
                F.List(F.C1, F.C2)));
          }
        } else {
          // Scalar
          if (arg2.isZero()) {
            if (dimensions.size() == 1)
              return F.C1;
            if (dimensions.size() == 2)
              return F.constantArray(F.C1, dimensions.getInt(1));
          }

          if (dimensions.size() == 1) {
            IASTAppendable sum = F.PlusAlloc(N);
            for (int i = 1; i <= N; i++) {
              sum.append(factorialPower2(list.get(i), arg2));
            }
            return engine.evaluate(F.Divide(sum, F.ZZ(N)));
          } else if (dimensions.size() > 1) {
            return engine
                .evaluate(F.ArrayReduce(F.Function(F.FactorialMoment(F.Slot1, arg2)), list, F.C1));
          }
        }
        return F.NIL;
      }
      if (arg1.isAST() && arg1.isDistribution()) {
        return distributionMoment(arg1, arg2, engine);
      }
      return F.NIL;
    }
    // CPD-ON

    /**
     * The factorial moment of order <code>r</code> of a distribution from its raw moments:
     * <code>Sum(StirlingS1(r,k)*Moment(dist,k), {k,0,r})</code>.
     *
     * @return {@link F#NIL} if one of the moments isn't known
     */
    private static @AllowNIL IExpr distributionMoment(IExpr dist, IExpr order, EvalEngine engine) {
      if (dist.isAST(S.PoissonDistribution, 2) && !order.isList()
          && (order.isInteger() || !order.isNumber())
          && order.isFree(x -> x.isDirectedInfinity() || x.isIndeterminate(), true)) {
        return engine.evaluate(F.Piecewise(
            F.list(F.list(F.Power(dist.first(), order), F.GreaterEqual(order, F.C0))), F.C0));
      }
      final int r = order.toIntDefault();
      if (r < 0 || r > MAX_FACTORIAL_ORDER) {
        return F.NIL;
      }
      if (r == 0) {
        return F.C1;
      }
      return withExactNumbers(F.list(dist), r, x -> stirlingSum(x.first(), r, engine), engine);
    }

    /** @return {@link F#NIL} if one of the moments isn't known */
    private static @AllowNIL IExpr stirlingSum(IExpr dist, int r, EvalEngine engine) {
      IASTAppendable sum = F.PlusAlloc(r);
      for (int k = 1; k <= r; k++) {
        engine.checkTimeLimit();
        IExpr moment = engine.evaluate(F.Moment(dist, F.ZZ(k)));
        if (moment.isList() || moment.isIndeterminate() || !moment.isFree(S.Moment, true)) {
          return F.NIL;
        }
        sum.append(F.Times(F.StirlingS1(F.ZZ(r), F.ZZ(k)), moment));
      }
      return engine.evaluate(F.Expand(sum));
    }

    private IAST factorialPower2(IExpr arg1, IExpr arg2) {
      if (arg2.isInteger() && arg2.isPositive() && arg2.isPositive()
          && ((IInteger) arg2).isLE(F.C4)) {
        return F.FunctionExpand(F.FactorialPower(arg1, arg2));
      }
      return F.FactorialPower(arg1, arg2);
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  /** The {@link IGeneratingFunction} implementation of the distribution head or null. */
  private static IGeneratingFunction generatingFunction(IExpr distribution) {
    if (distribution.isAST() && distribution.isDistribution()) {
      return ((IAST) distribution).headInstanceOf(IGeneratingFunction.class);
    }
    return null;
  }

  /**
   * The probability (factorial moment) generating function <code>E[z^X]</code>: the distributions
   * {@link IGeneratingFunction#pgf(IAST, IExpr, EvalEngine)} implementation or - for a discrete
   * distribution with a small finite support - the exact enumeration <code>Sum(z^k*pmf(k))</code>.
   */
  private static @AllowNIL IExpr probabilityGeneratingFunction(IExpr distribution, IExpr z,
      EvalEngine engine) {
    if (TransformedDistributionMoments.isTransformed(distribution)) {
      return TransformedDistributionMoments.generatingFunction(distribution,
          S.FactorialMomentGeneratingFunction, z, engine);
    }
    IGeneratingFunction gf = generatingFunction(distribution);
    if (gf != null) {
      IExpr pgf = gf.pgf((IAST) distribution, z, engine);
      if (pgf.isPresent()) {
        return pgf;
      }
    }
    if (distribution.isDiscreteDistribution()) {
      IDiscreteDistribution dist = StatisticsFunctions.getDiscreteDistribution(distribution);
      long lo = DistributionRegion.supportLowerBound(dist, distribution);
      long hi = DistributionRegion.supportUpperBound(dist, distribution);
      long[] windows = new long[] {lo, hi};
      if (DistributionRegion
          .countWindows(windows) <= DistributionRegion.SYMBOLIC_ENUMERATION_LIMIT) {
        ISymbol x = F.Dummy("x");
        IExpr pdf = S.PDF.ofNIL(engine, distribution, x);
        if (pdf.isPresent()) {
          return DistributionRegion.enumerateSymbolic(F.Times(F.Power(z, x), pdf), x, windows,
              F.NIL, engine);
        }
      }
    }
    return F.NIL;
  }

  /**
   * The value of the generating function <code>E[E^(t*X)]</code>, which is <code>1</code> at
   * <code>t == 0</code>, where a closed form can have a removable singularity.
   *
   * @param value the closed form for <code>t</code>, which can be {@link F#NIL}
   */
  private static @AllowNIL IExpr atZero(IExpr value, IExpr t) {
    if (value.isPresent() && t.isZero() && !value.isIndeterminate()) {
      return t.isInexactNumber() ? F.CD1 : F.C1;
    }
    return value;
  }

  /**
   * The moment generating function <code>E[E^(t*X)]</code>: the distributions
   * {@link IGeneratingFunction#mgf(IAST, IExpr, EvalEngine)} implementation or the probability
   * generating function at <code>E^t</code>.
   */
  private static @AllowNIL IExpr momentGeneratingFunction(IExpr distribution, IExpr t,
      EvalEngine engine) {
    if (TransformedDistributionMoments.isTransformed(distribution)) {
      return TransformedDistributionMoments.generatingFunction(distribution,
          S.MomentGeneratingFunction, t, engine);
    }
    IGeneratingFunction gf = generatingFunction(distribution);
    if (gf != null) {
      IExpr mgf = gf.mgf((IAST) distribution, t, engine);
      if (mgf.isPresent()) {
        return atZero(mgf, t);
      }
    }
    return atZero(probabilityGeneratingFunction(distribution, F.Exp(t), engine), t);
  }

  /** <code>Mean(termMap(x_k))</code> for the empirical distribution of a data list. */
  private static IExpr dataGeneratingFunction(IAST data,
      java.util.function.Function<IExpr, IExpr> termMap) {
    IASTAppendable sum = F.PlusAlloc(data.size());
    for (int i = 1; i < data.size(); i++) {
      sum.append(termMap.apply(data.get(i)));
    }
    return F.Divide(sum, F.ZZ(data.argSize()));
  }

  /**
   * Formal logarithm of a generating function: <code>Log(E^f) == f</code> and the logarithm of a
   * product is expanded into a sum, so that e.g. the cumulant generating function of the normal
   * distribution is returned as <code>t*m+t^2*s^2/2</code> and not as
   * <code>Log(E^(t*m+t^2*s^2/2))</code>.
   */
  private static IExpr logGeneratingFunction(IExpr mgf) {
    if (mgf.isPower() && mgf.base() == S.E) {
      return mgf.exponent();
    }
    if (mgf.isTimes()) {
      IAST times = (IAST) mgf;
      IASTAppendable sum = F.PlusAlloc(times.size());
      for (int i = 1; i < times.size(); i++) {
        sum.append(logGeneratingFunction(times.get(i)));
      }
      return sum;
    }
    return F.Log(mgf);
  }

  /**
   * <code>MomentEvaluate(expr, data)</code>, <code>MomentEvaluate(expr, dist)</code>: replaces the
   * formal moments <code>Moment(r)</code>, <code>CentralMoment(r)</code>, <code>Cumulant(r)</code>
   * and <code>FactorialMoment(r)</code> in <code>expr</code> by their values for the data or the
   * distribution. For a matrix of data with only univariate formal moments the result is the list of
   * the values for each column.
   */
  private static class MomentEvaluate extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr expr = ast.arg1();
      IExpr data = ast.arg2();
      if (data.isList()) {
        if (((IAST) data).isEmpty()) {
          return F.NIL;
        }
        int[] dimensions = data.isMatrix(false);
        if (dimensions != null && !hasMultivariateMoment(expr)) {
          IExpr columns = engine.evaluate(F.Transpose(data));
          if (!columns.isList()) {
            return F.NIL;
          }
          return ((IAST) columns)
              .mapThread(column -> engine.evaluate(F.binaryAST2(S.MomentEvaluate, expr, column)));
        }
      } else if (!(data.isAST() && data.isDistribution())) {
        return F.NIL;
      }
      return engine.evaluate(expr.replaceAll(x -> isFormalMoment(x) //
          ? F.binaryAST2(x.head(), data, x.first())
          : F.NIL).orElse(expr));
    }

    /** <code>Moment(r)</code>, <code>CentralMoment(r)</code>, ... with one argument. */
    private static boolean isFormalMoment(IExpr x) {
      return x.isAST1() && (x.isAST(S.Moment) || x.isAST(S.CentralMoment)
          || x.isAST(S.Cumulant) || x.isAST(S.FactorialMoment));
    }

    private static boolean hasMultivariateMoment(IExpr expr) {
      return !expr.isFree(x -> isFormalMoment(x) && x.first().isList(), false);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.PROTECTED, Attribute.READPROTECTED);
    }
  }

  /**
   * <code>MomentGeneratingFunction(dist, t)</code> - the moment generating function
   * <code>E[E^(t*X)]</code> of the distribution or of a data list. The result is a formal closed
   * form without convergence conditions.
   */
  private static class MomentGeneratingFunction extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      final IExpr t = ast.arg2();
      if (arg1.isList()) {
        // the empirical moment generating function of a data list
        return dataGeneratingFunction((IAST) arg1, x -> F.Exp(F.Times(t, x)));
      }
      return momentGeneratingFunction(arg1, t, engine);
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

  /**
   * <code>CharacteristicFunction(dist, t)</code> - the characteristic function
   * <code>E[E^(I*t*X)]</code> of the distribution or of a data list.
   */
  private static class CharacteristicFunction extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      final IExpr t = ast.arg2();
      if (arg1.isList()) {
        return dataGeneratingFunction((IAST) arg1, x -> F.Exp(F.Times(F.CI, t, x)));
      }
      if (TransformedDistributionMoments.isTransformed(arg1)) {
        return TransformedDistributionMoments.generatingFunction(arg1, S.CharacteristicFunction, t,
            engine);
      }
      IGeneratingFunction gf = generatingFunction(arg1);
      if (gf != null) {
        IExpr cf = gf.cf((IAST) arg1, t, engine);
        if (cf.isPresent()) {
          return atZero(cf, t);
        }
      }
      return momentGeneratingFunction(arg1, t.isZero() ? t : F.Times(F.CI, t), engine);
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

  /**
   * <code>FactorialMomentGeneratingFunction(dist, z)</code> - the probability generating function
   * <code>E[z^X]</code> of the distribution or of a data list.
   */
  private static class FactorialMomentGeneratingFunction extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      final IExpr z = ast.arg2();
      if (arg1.isList()) {
        return dataGeneratingFunction((IAST) arg1, x -> F.Power(z, x));
      }
      IExpr pgf = probabilityGeneratingFunction(arg1, z, engine);
      if (pgf.isPresent()) {
        return pgf;
      }
      IGeneratingFunction gf = generatingFunction(arg1);
      if (gf != null) {
        IExpr mgf = gf.mgf((IAST) arg1, F.Log(z), engine);
        if (mgf.isPresent()) {
          if (z.isOne() && !mgf.isIndeterminate()) {
            // the closed form can have a removable singularity where Log(z) is 0
            return F.C1;
          }
          return mgf;
        }
      }
      return F.NIL;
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

  /**
   * <code>CentralMomentGeneratingFunction(dist, t)</code> -
   * <code>E[E^(t*(X - mean))] == E^(-t*mean) * MomentGeneratingFunction(dist, t)</code>.
   */
  private static class CentralMomentGeneratingFunction extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      final IExpr t = ast.arg2();
      if (arg1.isList()) {
        IExpr mean = engine.evaluate(F.Mean(arg1));
        return dataGeneratingFunction((IAST) arg1, x -> F.Exp(F.Times(t, F.Subtract(x, mean))));
      }
      IExpr mgf = momentGeneratingFunction(arg1, t, engine);
      if (mgf.isPresent() && t.isZero()) {
        return mgf;
      }
      if (mgf.isPresent() && TransformedDistributionMoments.isTransformed(arg1)) {
        IExpr mean = TransformedDistributionMoments.mean(arg1, engine);
        return mean.isPresent() ? F.Times(F.Exp(F.Times(F.CN1, t, mean)), mgf) : F.NIL;
      }
      if (mgf.isPresent()) {
        IStatistics statistics = ((IAST) arg1).headInstanceOf(IStatistics.class);
        if (statistics != null) {
          IExpr mean = statistics.mean((IAST) arg1);
          if (mean.isPresent()) {
            return F.Times(F.Exp(F.Times(F.CN1, t, mean)), mgf);
          }
        }
      }
      return F.NIL;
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

  /**
   * <code>CumulantGeneratingFunction(dist, t)</code> -
   * <code>Log(MomentGeneratingFunction(dist, t))</code>.
   */
  private static class CumulantGeneratingFunction extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      final IExpr t = ast.arg2();
      if (arg1.isList()) {
        return F.Log(dataGeneratingFunction((IAST) arg1, x -> F.Exp(F.Times(t, x))));
      }
      IExpr mgf = momentGeneratingFunction(arg1, t, engine);
      if (mgf.isPresent()) {
        return logGeneratingFunction(engine.evaluate(mgf));
      }
      return F.NIL;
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

  public static void initialize() {
    Initializer.init();
  }

  private StatisticalMomentFunctions() {}
}
