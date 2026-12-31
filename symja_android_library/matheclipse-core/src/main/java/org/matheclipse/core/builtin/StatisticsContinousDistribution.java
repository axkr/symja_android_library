package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import jakarta.annotation.Nullable;
import java.util.Random;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleUnaryOperator;
import org.matheclipse.core.basic.Config;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.hipparchus.analysis.UnivariateFunction;
import org.hipparchus.analysis.solvers.BrentSolver;
import org.hipparchus.distribution.RealDistribution;
import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalArgumentException;
import org.hipparchus.random.RandomDataGenerator;
import org.hipparchus.special.Gamma;
import org.hipparchus.stat.descriptive.StreamingStatistics;
import org.hipparchus.util.MathUtils;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.TimeoutException;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.ASTRealVector;
import org.matheclipse.core.expression.AbstractFractionSym;
import org.matheclipse.core.expression.DMath;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.numerics.functions.HurwitzZetaKernel;
import org.matheclipse.core.numerics.functions.OwenTFunction;
import org.matheclipse.core.numerics.functions.ZetaJS;
import org.matheclipse.parser.client.ParserConfig;
import org.matheclipse.core.interfaces.IAST.PROPERTY;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.statistics.ICDF;
import org.matheclipse.core.interfaces.statistics.ICentralMoment;
import org.matheclipse.core.interfaces.statistics.IContinuousDistribution;
import org.matheclipse.core.interfaces.statistics.IDistribution;
import org.matheclipse.core.interfaces.statistics.ICovariance;
import org.matheclipse.core.interfaces.statistics.IGeneratingFunction;
import org.matheclipse.core.interfaces.statistics.IPDF;
import org.matheclipse.core.interfaces.statistics.IRandomVariate;
import org.matheclipse.core.interfaces.statistics.IStatistics;
import org.matheclipse.core.interfaces.statistics.ParameterConditions;

public class StatisticsContinousDistribution {

  /**
   * Test if one of the arguments contains a number of more than machine precision, whose digits a
   * machine evaluation would drop.
   */
  private static boolean hasArbitraryPrecisionNumber(IExpr... args) {
    for (IExpr arg : args) {
      if (arg.has(x -> x.isInexactNumber() && !x.isMachineNumber(), false)) {
        return true;
      }
    }
    return false;
  }

  /** A function of two distribution parameters and a variate in machine precision. */
  @FunctionalInterface
  private interface DoubleTernaryOperator {
    double applyAsDouble(double p1, double p2, double x);
  }

  /**
   * Evaluates <code>function</code> in machine precision if one of <code>p1, p2, x</code> is a
   * numeric argument and all of them have a double value.
   *
   * @return {@link F#NIL} in arbitrary precision mode, for non-numeric arguments or if
   *         <code>function</code> throws
   */
  private static @AllowNIL IExpr machineValue(IExpr p1, IExpr p2, IExpr x, EvalEngine engine,
      DoubleTernaryOperator function) {
    if (!engine.isArbitraryMode() //
        && (p1.isNumericArgument(true) || p2.isNumericArgument(true)
            || x.isNumericArgument(true))
        && !hasArbitraryPrecisionNumber(p1, p2, x)) {
      double p1Double = p1.evalfNaN();
      double p2Double = p2.evalfNaN();
      double xDouble = x.evalfNaN();
      if (!Double.isNaN(p1Double) && !Double.isNaN(p2Double) && !Double.isNaN(xDouble)) {
        try {
          return F.num(function.applyAsDouble(p1Double, p2Double, xDouble));
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
        }
      }
    }
    return F.NIL;
  }

  /**
   * {@link #machineValue(IExpr, IExpr, IExpr, EvalEngine, DoubleTernaryOperator)} for a
   * distribution with one parameter <code>p</code>.
   */
  private static IExpr machineValue(IExpr p, IExpr x, EvalEngine engine,
      DoubleBinaryOperator function) {
    return machineValue(p, p, x, engine,
        (pDouble, unused, xDouble) -> function.applyAsDouble(pDouble, xDouble));
  }

  /**
   * The quantile <code>loc + scale * q(p)</code> of a location-scale distribution in machine
   * precision, with <code>-Infinity</code> for <code>p = 0</code> and <code>Infinity</code> for
   * <code>p = 1</code>.
   *
   * @param q the quantile of the standard distribution for <code>0 &lt; p &lt; 1</code>
   * @return {@link F#NIL} in arbitrary precision mode, for non-numeric arguments or for
   *         <code>p</code> outside <code>[0, 1]</code>
   */
  private static @AllowNIL IExpr locationScaleQuantile(IExpr loc, IExpr scale, IExpr k, EvalEngine engine,
      DoubleUnaryOperator q) {
    if (!engine.isArbitraryMode() //
        && (loc.isNumericArgument(true) || scale.isNumericArgument(true)
            || k.isNumericArgument(true))
        && !hasArbitraryPrecisionNumber(loc, scale, k)) {
      double p = k.evalfNaN();
      double locDouble = loc.evalfNaN();
      double scaleDouble = scale.evalfNaN();
      if (!Double.isNaN(p) && !Double.isNaN(locDouble) && !Double.isNaN(scaleDouble)) {
        try {
          MathUtils.checkRangeInclusive(p, 0, 1);
          if (F.isZero(p)) {
            return F.CNInfinity;
          } else if (F.isEqual(p, 1.0)) {
            return F.CInfinity;
          }
          return F.num(locDouble + scaleDouble * q.applyAsDouble(p));
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
        }
      }
    }
    return F.NIL;
  }

  /**
   * The quantile function of a distribution whose support is bounded below by <code>lower</code>
   * and unbounded above:
   * <code>ConditionalExpression(Piecewise({{quantile, 0 &lt; # &lt; 1}, {lower, # &lt;= 0}},
   * Infinity), 0 &lt;= # &lt;= 1) &amp;</code>.
   *
   * @param quantile the quantile for <code>0 &lt; # &lt; 1</code> in terms of {@link F#Slot1}
   */
  private static IAST quantileFunction(IExpr quantile, IExpr lower) {
    return F.Function(F.ConditionalExpression(
        F.Piecewise(F.list(F.list(quantile, F.Less(F.C0, F.Slot1, F.C1)),
            F.list(lower, F.LessEqual(F.Slot1, F.C0))), F.oo),
        F.LessEqual(F.C0, F.Slot1, F.C1)));
  }

  /** A distribution of two parameters in machine precision. */
  @FunctionalInterface
  private interface MachineDistribution {
    RealDistribution of(double p1, double p2);
  }

  /**
   * <code>size</code> random deviates of the distribution <code>distribution</code> of the
   * parameters <code>p1, p2</code> in machine precision.
   *
   * @return {@link F#NIL} if a parameter has no double value
   */
  private static @AllowNIL IExpr randomVariate2(Random random, IExpr p1, IExpr p2, int size,
      MachineDistribution distribution) {
    // see exception handling in RandomVariate() function
    double p1Double = p1.evalfNaN();
    double p2Double = p2.evalfNaN();
    if (Double.isNaN(p1Double) || Double.isNaN(p2Double)) {
      return F.NIL;
    }
    RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
    double[] vector = rdg.nextDeviates(distribution.of(p1Double, p2Double), size);
    return new ASTRealVector(vector, false);
  }

  /**
   * <code>size</code> deviates of the gamma distribution with the shape <code>alpha</code> and the
   * scale <code>theta</code> (the mean is <code>alpha*theta</code>), drawn by the Marsaglia-Tsang
   * rejection method from <code>random</code>. For a small shape a variate below the smallest
   * positive machine number underflows to <code>0.0</code>, as in Mathematica.
   *
   * @return <code>null</code> if a parameter isn't a positive finite number
   */
  private static double[] gammaVariates(Random random, double alpha, double theta, int size) {
    if (!(alpha > 0.0 && theta > 0.0 && Double.isFinite(alpha) && Double.isFinite(theta))) {
      return null;
    }
    org.hipparchus.random.GammaGenerator generator = new org.hipparchus.random.GammaGenerator(
        RandomFunctions.hipparchusGenerator(random), alpha, theta);
    double[] vector = new double[size];
    for (int i = 0; i < size; i++) {
      vector[i] = generator.nextVariate();
    }
    return vector;
  }

  /**
   * <code>size</code> deviates of the gamma distribution with the shape <code>alpha</code> and the
   * scale <code>theta</code>, as a vector of machine numbers.
   *
   * @return {@link F#NIL} if a parameter isn't a positive finite number
   */
  private static @AllowNIL IExpr gammaVariateVector(Random random, double alpha, double theta,
      int size) {
    double[] vector = gammaVariates(random, alpha, theta, size);
    return vector == null ? F.NIL : new ASTRealVector(vector, false);
  }

  /**
   * The diagonal of the square matrix <code>matrix</code>, for example the variances of a
   * covariance matrix.
   *
   * @return {@link F#NIL} if <code>matrix</code> is not a square matrix
   */
  public static @AllowNIL IExpr diagonalOfSquareMatrix(IExpr matrix) {
    if (matrix.isSparseArray()) {
      matrix = matrix.normal(false);
    }
    int[] dimensions = matrix.isMatrix();
    if (dimensions == null || dimensions[0] != dimensions[1]) {
      return F.NIL;
    }
    IAST rows = (IAST) matrix;
    IASTAppendable diagonal = F.ListAlloc(rows.argSize());
    for (int i = 1; i < rows.size(); i++) {
      diagonal.append(((IAST) rows.get(i)).get(i));
    }
    return diagonal;
  }

  private static final class BetaDistribution extends AbstractEvaluator implements
      IContinuousDistribution, IRandomVariate, IStatistics, IPDF, ICDF, IGeneratingFunction {

    @Override
    public @AllowNIL IExpr mgf(IAST dist, IExpr t, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // Hypergeometric1F1(a, a + b, t)
        // CPD-OFF generated distribution formulas with matching boilerplate
        return F.Hypergeometric1F1(a, F.Plus(a, b), t);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        //
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr value = machineValue(a, b, k, engine, //
            (aDouble, bDouble, kDouble) -> //
            new org.hipparchus.distribution.continuous.BetaDistribution(aDouble, bDouble) //
                .cumulativeProbability(kDouble));
                // CPD-ON
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ (Piecewise({{BetaRegularized(#, a, b), 0 < # < 1}, {1, # >= 1}}, 0)&) $]
            F.Function(F.Piecewise(
                F.list(F.list(F.BetaRegularized(F.Slot1, a, b), F.Less(F.C0, F.Slot1, F.C1)),
                    // CPD-OFF generated distribution formulas with matching boilerplate
                    F.list(F.C1, F.GreaterEqual(F.Slot1, F.C1))),
                F.C0)); // $$;
        return callFunction(function, k);
      }

      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // 2 arguments
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        //
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // CPD-ON
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{InverseBetaRegularized(#, a, b), 0 < # < 1},
            // {0, # <=
            // 0}}, 1), 0 <= # <= 1)& ) $]
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(
                        F.list(
                            F.list(F.InverseBetaRegularized(F.Slot1, a, b),
                                F.Less(F.C0, F.Slot1, F.C1)),
                            F.list(F.C0, F.LessEqual(F.Slot1, F.C0))),
                        F.C1),
                    F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // a / (a+b)
        return F.Divide(a, F.Plus(a, b));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // (a,b) => InverseBetaRegularized(1/2, a, b)
        // CPD-OFF generated distribution formulas with matching boilerplate
        return F.InverseBetaRegularized(F.C1D2, a, b);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        //
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr value = machineValue(a, b, k, engine, //
            (aDouble, bDouble, kDouble) -> //
            new org.hipparchus.distribution.continuous.BetaDistribution(aDouble, bDouble) //
                .density(kDouble));
                // CPD-ON
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ ( Piecewise({{((1 - #)^(-1 + b)*#^(-1 + a))/Beta(a, b), 0 < #< 1}}, 0)&) $]
            F.Function(F.Piecewise(F.list(F.list(F.Times(F.Power(F.Beta(a, b), F.CN1),
                F.Power(F.Subtract(F.C1, F.Slot1), F.Plus(F.CN1, b)),
                F.Power(F.Slot1, F.Plus(F.CN1, a))), F.Less(F.C0, F.Slot1, F.C1))), F.C0)); // $$;
        return callFunction(function, k);
      }

      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST2()) {
        // exception handling in RandonmVariate() function
        IReal a = dist.arg1().evalReal();
        IReal b = dist.arg2().evalReal();
        if (a != null && b != null) {
          RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
          double[] vector =
              rdg.nextDeviates(new org.hipparchus.distribution.continuous.BetaDistribution(
                  a.doubleValue(), b.doubleValue()), size);
          return new ASTRealVector(vector, false);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // 2*(b - a)*Sqrt(1 + a + b)/((2 + a + b)*Sqrt(a*b))
        return F.Divide(F.Times(F.C2, F.Subtract(b, a), F.Sqrt(F.Plus(F.C1, a, b))),
            F.Times(F.Plus(F.C2, a, b), F.Sqrt(F.Times(a, b))));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        return
        // [$ ( (a*b)/((a + b)^2*(1 + a + b)) ) $]
        F.Times(a, b, F.Power(F.Times(F.Sqr(F.Plus(a, b)), F.Plus(F.C1, a, b)), F.CN1)); // $$;
      }
      return F.NIL;
    }
  }

  private static final class BinormalDistribution extends AbstractEvaluator
      implements IContinuousDistribution, ICDF, ICovariance, IPDF, IStatistics, IRandomVariate,
      ICentralMoment {

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr covariance(IAST dist, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr p = dist.arg1();
        return F.list(F.list(F.C1, p), F.list(p, F.C1));
      }
      if (dist.isAST2() && dist.first().isList2()) {
        return covarianceMatrix((IAST) dist.first(), dist.arg2());
      }
      if (dist.isAST3() && dist.first().isList2() && dist.second().isList2()) {
        return covarianceMatrix((IAST) dist.second(), dist.arg3());
      }
      return F.NIL;
    }

    /**
     * The covariance matrix of the standard deviations <code>sigma = {s1, s2}</code> and the
     * correlation <code>rho</code>.
     */
    private static IExpr covarianceMatrix(IAST sigma, IExpr rho) {
      IExpr s1 = sigma.arg1();
      IExpr s2 = sigma.arg2();
      IExpr v1 = F.Times(rho, s1, s2);
      return F.list(F.list(F.Sqr(s1), v1), F.list(v1, F.Sqr(s2)));
    }

    /**
     * {@link #covarianceMatrix(IAST, IExpr)} in machine precision.
     *
     * @return <code>null</code> if <code>sigma</code> is no list of two values or a value has no
     *         double value
     */
    private static double[][] machineCovarianceMatrix(IExpr sigma, IExpr rho) {
      if (!sigma.isList2()) {
        return null;
      }
      double s1 = sigma.first().evalfNaN();
      double s2 = sigma.second().evalfNaN();
      double p = rho.evalfNaN();
      if (Double.isNaN(s1) || Double.isNaN(s2) || Double.isNaN(p)) {
        return null;
      }
      double cov12 = p * s1 * s2;
      return new double[][] {{s1 * s1, cov12}, {cov12, s2 * s2}};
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
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public IExpr kurtosis(IAST dist, EvalEngine engine) {
      // {3, 3}
      return F.List(F.C3, F.C3);
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST1()) {
        return F.CListC0C0;
      }
      if (dist.isAST2()) {
        return F.CListC0C0;
      }
      if (dist.isAST3()) {
        return dist.arg1();
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr X, EvalEngine engine) {
      if (dist.isAST1() || dist.isAST2()) {
        // the means 0 and the standard deviations 1 are the defaults
        final IAST sigma =
            dist.isAST1() ? F.List(F.C1, F.C1) : dist.arg1().isList2() ? (IAST) dist.arg1() : F.NIL;
        return sigma.isNIL() ? F.NIL
            : pdf(F.BinormalDistribution(F.List(F.C0, F.C0), sigma, dist.last()), X, engine);
      }
      if (dist.isAST3()) {
        if (X.isList2()) {
          IExpr mu = dist.arg1();
          IExpr sigma = dist.arg2();
          IExpr rho = dist.arg3();
          if (mu.isList2() && sigma.isList2()) {
            IExpr mu1 = mu.first();
            IExpr mu2 = mu.second();
            IExpr sigma1 = sigma.first();
            IExpr sigma2 = sigma.second();
            IExpr x = X.first();
            IExpr y = X.second();

            // z = (x-mu1)^2/sigma1^2 - (2*rho*(x-mu1)*(y-mu2))/(sigma1*sigma2) + (y-mu2)^2/sigma2^2
            IExpr xTerm = F.Divide(F.Subtract(x, mu1), sigma1);
            IExpr yTerm = F.Divide(F.Subtract(y, mu2), sigma2);

            IExpr z = F.Plus(F.Sqr(xTerm), F.Times(F.CN2, rho, xTerm, yTerm), F.Sqr(yTerm));

            // 1 / (2*Pi*sigma1*sigma2*Sqrt(1-rho^2)) * Exp( -z / (2*(1-rho^2)) )
            IExpr oneMinusRhoSq = F.Subtract(F.C1, F.Sqr(rho));

            IExpr factor = F.Power(F.Times(F.C2Pi, sigma1, sigma2, F.Sqrt(oneMinusRhoSq)), F.CN1);
            IExpr exponent = F.Times(F.CN1, z, F.Power(F.Times(F.C2, oneMinusRhoSq), F.CN1));

            return F.Times(factor, F.Exp(exponent));
          }
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      double[] means = new double[] {0.0, 0.0};
      double[][] covariances;
      if (dist.isAST1()) {
        covariances = machineCovarianceMatrix(F.List(F.C1, F.C1), dist.arg1());
      } else if (dist.isAST2()) {
        covariances = machineCovarianceMatrix(dist.arg1(), dist.arg2());
      } else if (dist.isAST3()) {
        IExpr mu = dist.arg1();
        if (!mu.isList2()) {
          return F.NIL;
        }
        double mu1 = mu.first().evalfNaN();
        double mu2 = mu.second().evalfNaN();
        if (Double.isNaN(mu1) || Double.isNaN(mu2)) {
          return F.NIL;
        }
        means = new double[] {mu1, mu2};
        covariances = machineCovarianceMatrix(dist.arg2(), dist.arg3());
      } else {
        return F.NIL;
      }
      if (covariances == null) {
        return F.NIL;
      }
      try {
        org.hipparchus.distribution.multivariate.MultivariateNormalDistribution mnd =
            new org.hipparchus.distribution.multivariate.MultivariateNormalDistribution(
                RandomFunctions.hipparchusGenerator(random), means, covariances);

        IASTAppendable list = F.ListAlloc(size);
        for (int i = 0; i < size; i++) {
          double[] sample = mnd.sample();
          list.append(F.List(F.num(sample[0]), F.num(sample[1])));
        }
        return list;

      } catch (RuntimeException rex) {
        // Fallback or NIL if evalf fails
      }

      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public IExpr skewness(IAST dist) {
      // {0, 0}
      return F.List(F.C0, F.C0);
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST1()) {
        return F.List(F.C1, F.C1);
      }
      IExpr sigma = F.NIL;
      if (dist.isAST2()) {
        sigma = dist.arg1();
      }
      if (dist.isAST3()) {
        sigma = dist.arg2();
      }
      if (sigma.isList2()) {
        return F.List(F.Sqr(sigma.first()), F.Sqr(sigma.second()));
      }
      return F.NIL;
    }

  }

  private static final class CauchyDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics, IRandomVariate, ICentralMoment,
      IGeneratingFunction {

    /** The moment generating function of the Cauchy distribution doesn't exist. */
    @Override
    public @AllowNIL IExpr mgf(IAST dist, IExpr t, EvalEngine engine) {
      return dist.isAST0() || dist.isAST2() ? S.Indeterminate : F.NIL;
    }

    @Override
    public @AllowNIL IExpr cf(IAST dist, IExpr t, EvalEngine engine) {
      if (dist.isAST0()) {
        // E^(-Abs(t))
        return F.Exp(F.Negate(F.Abs(t)));
      }
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // E^(I*a*t - b*Abs(t))
        return F.Exp(F.Plus(F.Times(F.CI, a, t), F.Times(F.CN1, b, F.Abs(t))));
      }
      return F.NIL;
    }

    @Override
    // CPD-OFF generated distribution formulas with matching boilerplate
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST0() || dist.isAST2()) {
        IExpr a = F.C0;
        IExpr b = F.C1;
        if (dist.isAST2()) {
          a = dist.arg1();
          b = dist.arg2();
        }
        IExpr function =
            // [$ 1/2+ArcTan((-a+#)/b)/Pi & $]
            F.Function(F.Plus(F.C1D2, F.Times(F.Power(F.Pi, F.CN1),
            // CPD-ON
                F.ArcTan(F.Times(F.Power(b, F.CN1), F.Plus(F.Negate(a), F.Slot1)))))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      if (dist.isAST0() || dist.isAST2()) {
        // Piecewise({{1,m==0}},Indeterminate);
        return F.Piecewise(F.list(F.list(F.C1, F.Equal(m, F.C0))), S.Indeterminate);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        // the standard form of the distribution, location 0 and scale 1
        return F.binaryAST2(ast.topHead(), F.C0, F.C1);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }

    @Override
    // CPD-OFF generated distribution formulas with matching boilerplate
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST0() || dist.isAST2()) {
        IExpr a = F.C0;
        IExpr b = F.C1;
        if (dist.isAST2()) {
          a = dist.arg1();
          b = dist.arg2();
        }
        IExpr function =
            // [$ ( ConditionalExpression( Piecewise({{a+b*Tan((-(1/2)+#)*Pi), 0 <#< 1},
            // {-Infinity,#<= 0}}, Infinity), 0 <=#<= 1) & ) $]
            // CPD-ON
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(
                        F.list(
                            F.list(
                                F.Plus(a,
                                    // CPD-OFF generated distribution formulas
                                    F.Times(b, F.Tan(F.Times(F.Plus(F.CN1D2, F.Slot1), F.Pi)))),
                                F.Less(F.C0, F.Slot1, F.C1)),
                            F.list(F.Negate(F.oo), F.LessEqual(F.Slot1, F.C0))),
                        F.oo),
                    F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public IExpr kurtosis(IAST dist, EvalEngine engine) {
    // CPD-ON
      return S.Indeterminate;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST0() || dist.isAST2()) {
        return S.Indeterminate;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST0() || dist.isAST2()) {
        IExpr a = F.C0;
        if (dist.isAST2()) {
          a = dist.arg1();
        }
        return a;
      }
      return F.NIL;
    }

    @Override
    // CPD-OFF generated distribution formulas with matching boilerplate
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST0() || dist.isAST2()) {
        IExpr a = F.C0;
        IExpr b = F.C1;
        if (dist.isAST2()) {
          a = dist.arg1();
          b = dist.arg2();
        }
        IExpr function =
            // [$ 1/(b*Pi*(1+(-a+#)^2/b^2))& $]
            F.Function(
            // CPD-ON
                F.Power(
                    F.Times(b, F.Pi,
                        F.Plus(F.C1,
                            F.Times(F.Power(b, F.CN2), F.Sqr(F.Plus(F.Negate(a), F.Slot1))))),
                    F.CN1)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST0() || dist.isAST2()) {
        IExpr a = F.C0;
        IExpr b = F.C1;
        if (dist.isAST2()) {
          a = dist.arg1();
          b = dist.arg2();
        }
        return randomVariate2(random, a, b, size,
            org.hipparchus.distribution.continuous.CauchyDistribution::new);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST0() || dist.isAST2()) {
        return S.Indeterminate;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST0() || dist.isAST2()) {
        return S.Indeterminate;
      }
      return F.NIL;
    }

  }


  private static final class ChiSquareDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics, IRandomVariate, ICentralMoment,
      IGeneratingFunction {

    @Override
    public @AllowNIL IExpr mgf(IAST dist, IExpr t, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr k = dist.arg1();
        // (1 - 2*t)^(-k/2)
        return F.Power(F.Subtract(F.C1, F.Times(F.C2, t)), F.Times(F.CN1D2, k));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr v = dist.arg1();
        IExpr value = machineValue(v, k, engine, (vDouble, kDouble) -> //
        new org.hipparchus.distribution.continuous.ChiSquaredDistribution(vDouble) //
            .cumulativeProbability(kDouble));
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ Piecewise({{GammaRegularized(v/2, 0, #/2), # > 0}}, 0) & $]
            F.Function(F.Piecewise(F
                .list(F.list(F.GammaRegularized(F.Times(F.C1D2, v), F.C0, F.Times(F.C1D2, F.Slot1)),
                    F.Greater(F.Slot1, F.C0))),
                F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr v = dist.arg1();
        // the upper tail from its own continued fraction, not as 1 - CDF
        IExpr value = machineValue(v, k, engine,
            (vDouble, kDouble) -> kDouble <= 0.0 ? 1.0
                : Gamma.regularizedGammaQ(0.5 * vDouble, 0.5 * kDouble));
        if (value.isPresent()) {
          return value;
        }
        // Piecewise({{GammaRegularized(v/2, #/2), # > 0}}, 1) &
        return callFunction(F.Function(F.Piecewise(
            F.list(F.list(F.GammaRegularized(F.Times(F.C1D2, v), F.Times(F.C1D2, F.Slot1)),
                F.Greater(F.Slot1, F.C0))),
            F.C1)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      // 2^m*HypergeometricU(-m,1-m-n/2,(-1)*1/2*n)
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        IExpr v1 = F.Negate(m);
        return F.Times(F.Power(F.C2, m),
            F.HypergeometricU(v1, F.Plus(F.C1, F.Times(F.CN1D2, n), v1), F.Times(F.CN1D2, n)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // 1 or 3 args
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr v = dist.arg1();
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{2*InverseGammaRegularized(v/2, 0, #), 0 < # <
            // 1}, {0,
            // # <= 0}}, Infinity), 0 <= # <= 1)& ) $]
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(
                        F.list(
                            F.list(
                                F.Times(F.C2,
                                    // CPD-OFF generated distribution formulas
                                    F.InverseGammaRegularized(F.Times(F.C1D2, v), F.C0, F.Slot1)),
                                F.Less(F.C0, F.Slot1, F.C1)),
                            F.list(F.C0, F.LessEqual(F.Slot1, F.C0))),
                        F.oo),
                    F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      if (dist.isAST1()) {
      // CPD-ON
        // 3+12/n
        IExpr n = dist.arg1();
        return F.Plus(F.C3, F.Times(F.ZZ(12L), F.Power(n, F.CN1)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST1()) {
        return dist.arg1();
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST1()) {
        IExpr v = dist.arg1();
        // [$ 2*InverseGammaRegularized(v/2, 0, 1/2) $]
        return F.Times(F.C2, F.InverseGammaRegularized(F.Times(F.C1D2, v), F.C0, F.C1D2)); // $$;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr v = dist.arg1();
        IExpr value = machineValue(v, k, engine, (vDouble, kDouble) -> //
        new org.hipparchus.distribution.continuous.ChiSquaredDistribution(vDouble) //
            .density(kDouble));
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ Piecewise({{#^(-1 + v/2)/(2^(v/2)*E^(#/2)*Gamma(v/2)), # > 0}}, 0) & $]
            F.Function(F.Piecewise(F.list(F.list(
                F.Times(
                    F.Power(F.Times(F.Power(F.C2, F.Times(F.C1D2, v)),
                        F.Exp(F.Times(F.C1D2, F.Slot1)), F.Gamma(F.Times(F.C1D2, v))), F.CN1),
                    F.Power(F.Slot1, F.Plus(F.CN1, F.Times(F.C1D2, v)))),
                F.Greater(F.Slot1, F.C0))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST1()) {
        // ChiSquareDistribution(v) is GammaDistribution(v/2, 2)
        double v = dist.arg1().evalfNaN();
        return gammaVariateVector(random, 0.5 * v, 2.0, size);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST1()) {
        IExpr s = dist.arg1();
        // 2*Sqrt(2)*Sqrt(1/s)
        return F.Times(F.C2, F.CSqrt2, F.Sqrt(F.Power(s, F.CN1)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST1()) {
        IExpr v = dist.arg1();
        // 2*v
        return F.Times(F.C2, v);
      }
      return F.NIL;
    }

  }


  private static final class EmpiricalDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics, IRandomVariate, ICentralMoment {

    @Override
    // CPD-OFF generated distribution formulas with matching boilerplate
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        org.hipparchus.stat.fitting.EmpiricalDistribution empiricalDistribution =
            (org.hipparchus.stat.fitting.EmpiricalDistribution) dist
                .getProperty(PROPERTY.EMPIRICAL_DISTRIBUTION);
        if (empiricalDistribution != null) {
          // if (!engine.isArbitraryMode()) {
          double x = k.evalfNaN();
          if (!Double.isNaN(x)) {
            try {
              return F.num(empiricalDistribution.cumulativeProbability(x));
              // CPD-ON
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
              //
            }
          }
          // }
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      if (dist.isAST1()) {
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      org.hipparchus.stat.fitting.EmpiricalDistribution empiricalDistribution =
          (org.hipparchus.stat.fitting.EmpiricalDistribution) ast
              .getProperty(PROPERTY.EMPIRICAL_DISTRIBUTION);
      if (empiricalDistribution == null) {
        int size = arg1.isVector();
        if (size > 0) {
          double[] sourceData = arg1.toDoubleVector();
          if (sourceData != null) {
            org.hipparchus.stat.fitting.EmpiricalDistribution dist =
                new org.hipparchus.stat.fitting.EmpiricalDistribution();
            dist.load(sourceData);
            ast.putProperty(PROPERTY.EMPIRICAL_DISTRIBUTION, dist);
          }
        }
      }
      // ast.builtinEvaled();
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      if (dist.isAST1()) {
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST1()) {
        org.hipparchus.stat.fitting.EmpiricalDistribution empiricalDistribution =
            (org.hipparchus.stat.fitting.EmpiricalDistribution) dist
                .getProperty(PROPERTY.EMPIRICAL_DISTRIBUTION);
        if (empiricalDistribution != null) {
          return F.num(empiricalDistribution.getNumericalMean());
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST1()) {
      }
      return F.NIL;
    }

    @Override
    // CPD-OFF generated distribution formulas with matching boilerplate
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        org.hipparchus.stat.fitting.EmpiricalDistribution empiricalDistribution =
            (org.hipparchus.stat.fitting.EmpiricalDistribution) dist
                .getProperty(PROPERTY.EMPIRICAL_DISTRIBUTION);
        if (empiricalDistribution != null) {
          // if (!engine.isArbitraryMode()) {
          double x = k.evalfNaN();
          if (!Double.isNaN(x)) {
            try {
              return F.num(empiricalDistribution.density(x));
              // CPD-ON
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
              //
            }
          }
          // }
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST1()) {
        org.hipparchus.stat.fitting.EmpiricalDistribution empiricalDistribution =
            (org.hipparchus.stat.fitting.EmpiricalDistribution) dist
                .getProperty(PROPERTY.EMPIRICAL_DISTRIBUTION);
        if (empiricalDistribution != null) {
          return F.num(empiricalDistribution.getNextValue());
        }
        // see exception handling in RandonmVariate() function
        // double rate = dist.arg1().evalf();
        // if (rate > 0.0) {
        // // return F.num(new ExponentialGenerator(rate, random).nextValue());
        // RandomDataGenerator rdg = new RandomDataGenerator();
        // double[] vector = rdg.nextDeviates(
        // new org.hipparchus.distribution.continuous.ExponentialDistribution(rate), size);
        // return new ASTRealVector(vector, false);
        // }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST1()) {
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST1()) {
        org.hipparchus.stat.fitting.EmpiricalDistribution empiricalDistribution =
            (org.hipparchus.stat.fitting.EmpiricalDistribution) dist
                .getProperty(PROPERTY.EMPIRICAL_DISTRIBUTION);
        if (empiricalDistribution != null) {
          StreamingStatistics sampleStats =
              (StreamingStatistics) empiricalDistribution.getSampleStats();
          return F.num(sampleStats.getPopulationVariance());
        }
      }
      return F.NIL;
    }

  }


  /**
   *
   *
   * <pre>
   * ErlangDistribution({k, lambda})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a Erlang distribution.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Erlang_distribution">Wikipedia - Erlang
   * distribution</a>
   * </ul>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="CDF.md">CDF</a>, <a href="Mean.md">Mean</a>, <a href="Mean.md">Median</a>,
   * <a href="PDF.md">PDF</a>, <a href="Quantile.md">Quantile</a>,
   * <a href="StandardDeviation.md">StandardDeviation</a>, <a href="Variance.md">Variance</a>
   */
  private static final class ErlangDistribution extends AbstractEvaluator implements ICDF,
      ICentralMoment, IContinuousDistribution, IPDF, IStatistics, IGeneratingFunction,
      IRandomVariate {

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      if (dist.isAST2()) {
        // ErlangDistribution(n, rate) is GammaDistribution(n, 1/rate)
        return F.CentralMoment(
            F.GammaDistribution(dist.arg1(), F.Power(dist.arg2(), F.CN1)), m);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      if (dist.isAST2()) {
        // 3+6/n
        return F.Plus(F.C3, F.Divide(F.C6, dist.arg1()));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST2()) {
        // ErlangDistribution(k, rate) is GammaDistribution(k, 1/rate) for an exact positive
        // integer k; 3.0 isn't one
        if (!dist.arg1().isInteger() || !dist.arg1().isPositive()) {
          return F.NIL;
        }
        double k = dist.arg1().evalfNaN();
        double rate = dist.arg2().evalfNaN();
        return gammaVariateVector(random, k, 1.0 / rate, size);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mgf(IAST dist, IExpr t, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // (1 - t/m)^(-n)
        return F.Power(F.Subtract(F.C1, F.Divide(t, m)), F.Negate(n));
      }
      return F.NIL;
    }

    // CPD-OFF generated distribution formulas with matching boilerplate
    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr function =
            // [$ (Piecewise({{GammaRegularized(n, 0, #*m), # > 0}}, 0)) & $]
            F.Function(F.Piecewise(F.list(
                F.list(F.GammaRegularized(n, F.C0, F.Times(F.Slot1, m)), F.Greater(F.Slot1, F.C0))),
                F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // the upper tail from its own continued fraction, not as 1 - CDF
        IExpr value = machineValue(n, m, k, engine, (nDouble, mDouble,
            kDouble) -> kDouble <= 0.0 ? 1.0 : Gamma.regularizedGammaQ(nDouble, kDouble * mDouble));
        if (value.isPresent()) {
          return value;
        }
        // Piecewise({{GammaRegularized(n, #*m), # > 0}}, 1) &
        return callFunction(F.Function(F.Piecewise(
            F.list(F.list(F.GammaRegularized(n, F.Times(F.Slot1, m)), F.Greater(F.Slot1, F.C0))),
            F.C1)), k);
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
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{InverseGammaRegularized(n, 0, #)/m, 0 < # <
            // 1}, {0, #
            // <= 0}}, Infinity), 0 <= # <= 1)& ) $]
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(
                        F.list(
                            F.list(
                                F.Times(F.Power(m, F.CN1),
                                    F.InverseGammaRegularized(n, F.C0, F.Slot1)),
                                F.Less(F.C0, F.Slot1, F.C1)),
                            F.list(F.C0, F.LessEqual(F.Slot1, F.C0))),
                        F.oo),
                    F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }
    // CPD-ON

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        // n/m
        return F.Divide(dist.arg1(), dist.arg2());
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // (n,m) => InverseGammaRegularized(n, 0, 1/2)/m
        // CPD-OFF generated distribution formulas with matching boilerplate
        return F.Times(F.Power(m, -1), F.InverseGammaRegularized(n, F.C0, F.C1D2));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        //
        IExpr function =
            // [$ Piecewise({{(#^(-1 + n)*m^n)/(E^(#*m)*Gamma(n)), # > 0}}, 0) & $]
            F.Function(F.Piecewise(F.list(F.list(F.Times(F.Power(m, n),
                F.Power(F.Times(F.Exp(F.Times(F.Slot1, m)), F.Gamma(n)), F.CN1),
                F.Power(F.Slot1, F.Plus(F.CN1, n))), F.Greater(F.Slot1, F.C0))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        // IExpr m = dist.arg2();
        // 2/Sqrt(n)
        return F.Divide(F.C2, F.Sqrt(n));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST2()) {
      // CPD-ON
        // n/(m^2)
        return F.Divide(dist.arg1(), F.Sqr(dist.arg2()));
      }
      return F.NIL;
    }
  }


  private static final class ExponentialDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics, IRandomVariate, ICentralMoment,
      IGeneratingFunction {

    @Override
    public @AllowNIL IExpr mgf(IAST dist, IExpr t, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr lambda = dist.arg1();
        // lambda/(lambda - t)
        return F.Divide(lambda, F.Subtract(lambda, t));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr n) {
      if (dist.isAST1() && n.isInteger() && !n.isNegative()) {
        // n!/a^n
        return F.Divide(F.Factorial(n), F.Power(dist.arg1(), n));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST1()) {
        return F.Greater(dist.arg1(), F.C0);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        // Piecewise({{E^(-n*#), # >= 0}}, 1) &
        return callFunction(F.Function(F.Piecewise(
            F.list(F.list(F.Exp(F.Times(F.CN1, n, F.Slot1)), F.GreaterEqual(F.Slot1, F.C0))),
            F.C1)), k);
      }
      return F.NIL;
    }

    @Override
    // CPD-OFF generated distribution formulas with matching boilerplate
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        if (!engine.isArbitraryMode() && //
            (n.isNumericArgument(true) || k.isNumericArgument(true))) {
          double x = k.evalfNaN();
          double nDouble = n.evalfNaN();
          if (!Double.isNaN(x) && !Double.isNaN(nDouble)) {
            try {
              if (x <= 0.0) {
              // CPD-ON
                return F.CD0;
              }
              return F.num(1.0 - Math.exp(-x * nDouble));

              // return F.num(new
              // org.hipparchus.distribution.continuous.ExponentialDistribution(n.evalDouble()) //
              // .cumulativeProbability(k.evalDouble()));
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
              //
            }
          }
        }
        IExpr function =
            // [$ (Piecewise({{1 - E^((-#)*n), # >= 0}}, 0)) & $]
            F.Function(
                // CPD-OFF generated distribution formulas with matching boilerplate
                F.Piecewise(F.list(F.list(F.Subtract(F.C1, F.Exp(F.Times(F.CN1, F.Slot1, n))),
                    F.GreaterEqual(F.Slot1, F.C0))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        // Subfactorial(m)/n^m;
        return F.Times(F.Power(F.Power(n, m), F.CN1), F.Subfactorial(m));
      }
      // CPD-ON
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    // CPD-OFF generated distribution formulas with matching boilerplate
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        // a number of higher precision is computed with the formula
        if (!engine.isArbitraryMode() && //
            (n.isNumericArgument(true) || k.isNumericArgument(true))
            && !isArbitraryPrecision(n) && !isArbitraryPrecision(k)) {
          double x = k.evalfNaN();
          double nDouble = n.evalfNaN();
          if (!Double.isNaN(x) && !Double.isNaN(nDouble)) {
            try {
              if (F.isEqual(x, 1.0)) {
              // CPD-ON
                return F.CInfinity;
              }
              // log1p keeps the digits of a small probability
              return F.num(-Math.log1p(-x) / nDouble);
              // return F.num(new
              // org.hipparchus.distribution.continuous.ExponentialDistribution(n.evalDouble()) //
              // .inverseCumulativeProbability(k.evalDouble()));
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
              //
            }
          }
        }
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{-(Log(1 - #)/n), # < 1}}, Infinity), 0 <= # <=
            // 1)& )
            // $]
            F.Function(F.ConditionalExpression(F.Piecewise(
                F.list(F.list(F.Times(F.CN1, F.Power(n, F.CN1), F.Log(F.Subtract(F.C1, F.Slot1))),
                    F.Less(F.Slot1, F.C1))),
                F.oo), F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      if (dist.isAST1()) {
        return F.C9;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST1()) {
        // 1/x
        return F.Power(dist.arg1(), F.CN1);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST1()) {
        // Log(2)/x
        return F.Times(F.Log(F.C2), F.Power(dist.arg1(), F.CN1));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        //
        IExpr function =
            // [$ Piecewise({{n/E^(#*n), # >= 0}}, 0) & $]
            F.Function(
                F.Piecewise(F.list(F.list(F.Times(F.Power(F.Exp(F.Times(F.Slot1, n)), F.CN1), n),
                    F.GreaterEqual(F.Slot1, F.C0))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST1()) {
        // see exception handling in RandonmVariate() function
        double rate = dist.arg1().evalfNaN();
        if (rate > 0.0 && Double.isFinite(rate)) {
          // the Hipparchus distribution takes the mean 1/rate, not the rate
          RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
          double[] vector = rdg.nextDeviates(
              new org.hipparchus.distribution.continuous.ExponentialDistribution(1.0 / rate),
              size);
          return new ASTRealVector(vector, false);
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST1()) {
        // 2
        return F.C2;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST1()) {
        return F.Power(dist.arg1(), F.CN2);
      }
      return F.NIL;
    }

  }


  private static final class FRatioDistribution extends AbstractEvaluator
      // CPD-OFF generated distribution formulas with matching boilerplate
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      return dist.isAST2()
          ? F.And(F.Greater(dist.arg1(), F.C0), F.Greater(dist.arg2(), F.C0))
          : F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr value = machineValue(n, m, k, engine, //
            (nDouble, mDouble, kDouble) -> //
            new org.hipparchus.distribution.continuous.FDistribution(nDouble, mDouble) //
                .cumulativeProbability(kDouble));
                // CPD-ON
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ Piecewise({{BetaRegularized((#*n)/(m + #*n), n/2, m/2), # > 0}}, 0) & $]
            F.Function(F.Piecewise(F.list(F.list(F.BetaRegularized(
                F.Times(n, F.Power(F.Plus(m, F.Times(F.Slot1, n)), F.CN1), F.Slot1),
                // CPD-OFF generated distribution formulas with matching boilerplate
                F.Times(F.C1D2, n), F.Times(F.C1D2, m)), F.Greater(F.Slot1, F.C0))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        if (k.isReal() && k.isInexactNumber() && !k.isPositive()) {
          return F.CD1;
        }
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // Piecewise({{BetaRegularized(m/(m + #*n), m/2, n/2), # > 0}}, 1) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(
            F.BetaRegularized(F.Divide(m, F.Plus(m, F.Times(F.Slot1, n))), F.Times(F.C1D2, m),
                F.Times(F.C1D2, n)),
            F.Greater(F.Slot1, F.C0))), F.C1)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{(m*(-1 + 1/InverseBetaRegularized(1, -#, m/2,
            // n/2)))/n, 0 < # < 1}, {0, # <= 0}}, Infinity), 0 <= # <= 1)& ) $]
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(
                        F.list(
                            F.list(
                                F.Times(m, F.Power(n, F.CN1),
                                // CPD-ON
                                    F.Plus(F.CN1,
                                        F.Power(F.InverseBetaRegularized(F.C1, F.Negate(F.Slot1),
                                            // CPD-OFF generated distribution formulas
                                            F.Times(F.C1D2, m), F.Times(F.C1D2, n)), F.CN1))),
                                F.Less(F.C0, F.Slot1, F.C1)),
                            F.list(F.C0, F.LessEqual(F.Slot1, F.C0))),
                        F.oo),
                    F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        // IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // CPD-ON
        return
        // [$ Piecewise({{m/(-2 + m), m > 2}}, Indeterminate) $]
        F.Piecewise(
            F.list(F.list(F.Times(F.Power(F.Plus(F.CN2, m), F.CN1), m), F.Greater(m, F.C2))),
            F.Indeterminate); // $$;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // [$ (m*(-1 + 1/InverseBetaRegularized(1, -(1/2), m/2, n/2)))/n $]
        return F.Times(m, F.Power(n, F.CN1),
            F.Plus(F.CN1,
                F.Power(
                    F.InverseBetaRegularized(F.C1, F.CN1D2, F.Times(F.C1D2, m), F.Times(F.C1D2, n)),
                    // CPD-OFF generated distribution formulas with matching boilerplate
                    F.CN1))); // $$;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr value = machineValue(n, m, k, engine, //
            (nDouble, mDouble, kDouble) -> kDouble <= 0.0 ? 0.0 : //
            new org.hipparchus.distribution.continuous.FDistribution(nDouble, mDouble) //
                .density(kDouble));
                // CPD-ON
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ Piecewise({{(#^(-1 + n/2)*m^(m/2)*n^(n/2)*(m + #*n)^((1/2)*(-m - n)))/Beta(n/2,
            // m/2), # >
            // 0}}, 0) & $]
            F.Function(F.Piecewise(F.list(F.list(
                F.Times(F.Power(m, F.Times(F.C1D2, m)), F.Power(n, F.Times(F.C1D2, n)),
                    F.Power(F.Plus(m, F.Times(F.Slot1, n)),
                        F.Times(F.C1D2, F.Subtract(F.Negate(m), n))),
                    F.Power(F.Beta(F.Times(F.C1D2, n), F.Times(F.C1D2, m)), F.CN1),
                    F.Power(F.Slot1, F.Plus(F.CN1, F.Times(F.C1D2, n)))),
                F.Greater(F.Slot1, F.C0))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        return
        // [$ Piecewise({{(2*Sqrt(2)*Sqrt(-4 + m)*(-2 + m + 2*n))/((-6 + m)*Sqrt(n)*Sqrt(-2 + m +
        // n)), m > 6}},
        // Indeterminate) $]
        F.Piecewise(
            F.list(F.list(
                F.Times(F.C2, F.CSqrt2, F.Sqrt(F.Plus(F.CN4, m)),
                    F.Plus(F.CN2, m, F.Times(F.C2, n)), F.Power(
                        F.Times(F.Plus(F.CN6, m), F.Sqrt(n), F.Sqrt(F.Plus(F.CN2, m, n))), F.CN1)),
                F.Greater(m, F.C6))),
            F.Indeterminate); // $$;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        return
        // [$ Piecewise({{(2*m^2*(-2 + m + n))/((-4 + m)*(-2 + m)^2*n), m > 4}}, Indeterminate) $]
        F.Piecewise(F.list(F.list(
            F.Times(F.C2, F.Sqr(m), F.Plus(F.CN2, m, n),
                F.Power(F.Times(F.Plus(F.CN4, m), F.Sqr(F.Plus(F.CN2, m)), n), F.CN1)),
            F.Greater(m, F.C4))), F.Indeterminate); // $$;
      }
      return F.NIL;
    }
  }


  /**
   * <code>FisherZDistribution(n, m)</code> - the Fisher z-distribution with <code>n</code>
   * numerator and <code>m</code> denominator degrees of freedom: the distribution of
   * <code>Log(u)/2</code> for <code>u</code> distributed as <code>FRatioDistribution(n, m)</code>.
   *
   * <p>
   * See: <a href="https://en.wikipedia.org/wiki/Fisher%27s_z-distribution">Wikipedia - Fisher's
   * z-distribution</a>
   */
  private static final class FisherZDistribution extends AbstractEvaluator implements ICDF,
      ICentralMoment, IContinuousDistribution, IGeneratingFunction, IPDF, IRandomVariate,
      IStatistics {

    /**
     * Throws a {@link MathIllegalArgumentException} like the Hipparchus
     * <code>FDistribution</code>, if <code>n</code> or <code>m</code> isn't positive, so that no
     * machine value is returned for invalid degrees of freedom.
     */
    private static void checkDegreesOfFreedom(double n, double m) {
      if (!(n > 0.0)) {
        throw new MathIllegalArgumentException(LocalizedCoreFormats.DEGREES_OF_FREEDOM, n);
      }
      if (!(m > 0.0)) {
        throw new MathIllegalArgumentException(LocalizedCoreFormats.DEGREES_OF_FREEDOM, m);
      }
    }

    /**
     * The natural logarithm of the density
     * <code>2*m^(m/2)*n^(n/2)*E^(n*x)*(m + n*E^(2*x))^(-(m + n)/2)/Beta(n/2, m/2)</code> in machine
     * precision, without overflow of <code>E^(2*x)</code> for large <code>|x|</code>.
     */
    private static double logDensity(double n, double m, double x) {
      checkDegreesOfFreedom(n, m);
      // Log(m + n*E^(2*x))
      double logSum = x > 0.0 //
          ? Math.log(n) + 2.0 * x + Math.log1p(m / n * Math.exp(-2.0 * x)) //
          : Math.log(m) + Math.log1p(n / m * Math.exp(2.0 * x));
      return Math.log(2.0) + 0.5 * n * Math.log(n) + 0.5 * m * Math.log(m) + n * x
          - 0.5 * (n + m) * logSum - org.hipparchus.special.Beta.logBeta(0.5 * n, 0.5 * m);
    }

    /**
     * The distribution function <code>BetaRegularized((n*E^(2*x))/(m + n*E^(2*x)), n/2, m/2)</code>
     * in machine precision. For <code>x &gt; 0</code> it is calculated as
     * <code>1 - BetaRegularized(m/(m + n*E^(2*x)), m/2, n/2)</code>, so that <code>E^(2*x)</code>
     * doesn't overflow.
     */
    private static double cumulativeProbability(double n, double m, double x) {
      checkDegreesOfFreedom(n, m);
      if (x > 0.0) {
        double complement = 1.0 / (1.0 + n / m * Math.exp(2.0 * x));
        return 1.0 - org.hipparchus.special.Beta.regularizedBeta(complement, 0.5 * m, 0.5 * n);
      }
      double z = 1.0 / (1.0 + m / n * Math.exp(-2.0 * x));
      return org.hipparchus.special.Beta.regularizedBeta(z, 0.5 * n, 0.5 * m);
    }

    /**
     * The quantile <code>(m*(-1 + 1/InverseBetaRegularized(1, -p, m/2, n/2)))/n</code> of
     * <code>FRatioDistribution(n, m)</code>.
     */
    private static IExpr fRatioQuantile(IExpr n, IExpr m, IExpr p) {
      return F.Times(m, F.Power(n, F.CN1), F.Plus(F.CN1, F.Power(
          F.InverseBetaRegularized(F.C1, F.Negate(p), F.Times(F.C1D2, m), F.Times(F.C1D2, n)),
          F.CN1)));
    }

    /** <code>PolyGamma(k, n/2) + (-1)^(k+1)*PolyGamma(k, m/2)</code> */
    private static IExpr polyGammaSum(int k, IExpr n, IExpr m) {
      IExpr nTerm = F.PolyGamma(F.ZZ(k), F.Times(F.C1D2, n));
      IExpr mTerm = F.PolyGamma(F.ZZ(k), F.Times(F.C1D2, m));
      return k % 2 == 0 ? F.Subtract(nTerm, mTerm) : F.Plus(nTerm, mTerm);
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr value = machineValue(n, m, k, engine, FisherZDistribution::cumulativeProbability);
        if (value.isPresent()) {
          return value;
        }
        // BetaRegularized((n*E^(2*#))/(m + n*E^(2*#)), n/2, m/2) &
        IExpr nExp = F.Times(n, F.Exp(F.Times(F.C2, F.Slot1)));
        return callFunction(F.Function(F.BetaRegularized(F.Divide(nExp, F.Plus(m, nExp)),
            F.Times(F.C1D2, n), F.Times(F.C1D2, m))), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr order, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        switch (order.toIntDefault()) {
          case 0:
            return F.C1;
          case 1:
            return F.C0;
          case 2:
            return variance(dist);
          case 3:
            // (PolyGamma(2, n/2) - PolyGamma(2, m/2))/8
            return F.Times(F.QQ(1, 8), polyGammaSum(2, n, m));
          case 4:
            // 3*Variance^2 + (PolyGamma(3, n/2) + PolyGamma(3, m/2))/16
            return F.Plus(F.Times(F.C3, F.Sqr(F.Times(F.C1D4, polyGammaSum(1, n, m)))),
                F.Times(F.QQ(1, 16), polyGammaSum(3, n, m)));
          default:
            break;
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cf(IAST dist, IExpr t, EvalEngine engine) {
      return mgf(dist, F.Times(F.CI, t), engine);
    }

    @Override
    public IAST checkParameters(IAST dist) {
      if (dist.isAST2()) {
        for (int i = 1; i <= 2; i++) {
          IExpr degrees = dist.get(i);
          if (degrees.isReal() && !degrees.isPositive()) {
            // Parameter `1` at position `2` in `3` is expected to be positive.
            Errors.printMessage(S.FisherZDistribution, "posprm", F.list(degrees, F.ZZ(i), dist),
                EvalEngine.get());
            return F.NIL;
          }
        }
        return dist;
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
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // ConditionalExpression(Piecewise({{Log((m*(-1 + 1/InverseBetaRegularized(1, -#, m/2,
        // n/2)))/n)/2, 0 < # < 1}, {-Infinity, # <= 0}}, Infinity), 0 <= # <= 1) &
        return callFunction(F.Function(F.ConditionalExpression(
            F.Piecewise(F.list(
                F.list(F.Times(F.C1D2, F.Log(fRatioQuantile(n, m, F.Slot1))),
                    F.Less(F.C0, F.Slot1, F.C1)),
                F.list(F.CNInfinity, F.LessEqual(F.Slot1, F.C0))), F.CInfinity),
            F.LessEqual(F.C0, F.Slot1, F.C1))), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // 3 + (PolyGamma(3, n/2) + PolyGamma(3, m/2))/(PolyGamma(1, n/2) + PolyGamma(1, m/2))^2
        return F.Plus(F.C3,
            F.Times(polyGammaSum(3, n, m), F.Power(polyGammaSum(1, n, m), F.CN2)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // (Log(m/n) + PolyGamma(0, n/2) - PolyGamma(0, m/2))/2
        return F.Times(F.C1D2, F.Plus(F.Log(F.Divide(m, n)), polyGammaSum(0, n, m)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST2()) {
        // Log((m*(-1 + 1/InverseBetaRegularized(1, -1/2, m/2, n/2)))/n)/2
        return F.Times(F.C1D2, F.Log(fRatioQuantile(dist.arg1(), dist.arg2(), F.C1D2)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mgf(IAST dist, IExpr t, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // E[E^(t*X)] == E[u^(t/2)] for u from FRatioDistribution(n, m):
        // ((m/n)^(t/2)*Gamma((n + t)/2)*Gamma((m - t)/2))/(Gamma(n/2)*Gamma(m/2))
        return F.Times(F.Power(F.Divide(m, n), F.Times(F.C1D2, t)),
            F.Gamma(F.Times(F.C1D2, F.Plus(n, t))), F.Gamma(F.Times(F.C1D2, F.Subtract(m, t))),
            F.Power(F.Times(F.Gamma(F.Times(F.C1D2, n)), F.Gamma(F.Times(F.C1D2, m))), F.CN1));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST2()) {
        return F.And(F.Greater(dist.arg1(), F.C0), F.Greater(dist.arg2(), F.C0));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr value = machineValue(n, m, k, engine, //
            (nDouble, mDouble, kDouble) -> Math.exp(logDensity(nDouble, mDouble, kDouble)));
        if (value.isPresent()) {
          return value;
        }
        // (2*m^(m/2)*n^(n/2)*E^(n*#)*(m + n*E^(2*#))^(-(m + n)/2))/Beta(n/2, m/2) &
        return callFunction(F.Function(F.Times(F.C2, F.Power(m, F.Times(F.C1D2, m)),
            F.Power(n, F.Times(F.C1D2, n)), F.Exp(F.Times(n, F.Slot1)),
            F.Power(F.Plus(m, F.Times(n, F.Exp(F.Times(F.C2, F.Slot1)))),
                F.Times(F.CN1D2, F.Plus(m, n))),
            F.Power(F.Beta(F.Times(F.C1D2, n), F.Times(F.C1D2, m)), F.CN1))), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST2()) {
        // see exception handling in RandomVariate() function
        double n = dist.arg1().evalfNaN();
        double m = dist.arg2().evalfNaN();
        // Log((x1/n)/(x2/m))/2 for x1, x2 from ChiSquareDistribution(n), ChiSquareDistribution(m)
        double[] numerator = gammaVariates(random, 0.5 * n, 2.0, size);
        double[] denominator = gammaVariates(random, 0.5 * m, 2.0, size);
        if (numerator != null && denominator != null) {
          double[] vector = new double[size];
          for (int i = 0; i < size; i++) {
            vector[i] = 0.5 * (Math.log(numerator[i] / n) - Math.log(denominator[i] / m));
          }
          return new ASTRealVector(vector, false);
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // (PolyGamma(2, n/2) - PolyGamma(2, m/2))/(PolyGamma(1, n/2) + PolyGamma(1, m/2))^(3/2)
        return F.Times(polyGammaSum(2, n, m), F.Power(polyGammaSum(1, n, m), F.QQ(-3, 2)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // -X is distributed as FisherZDistribution(m, n); this keeps the relative precision of
        // small upper tail probabilities
        IExpr value = machineValue(n, m, k, engine,
            (nDouble, mDouble, kDouble) -> cumulativeProbability(mDouble, nDouble, -kDouble));
        if (value.isPresent()) {
          return value;
        }
        // BetaRegularized(m/(m + n*E^(2*#)), m/2, n/2) &
        return callFunction(F.Function(F.BetaRegularized(
            F.Divide(m, F.Plus(m, F.Times(n, F.Exp(F.Times(F.C2, F.Slot1))))), F.Times(F.C1D2, m),
            F.Times(F.C1D2, n))), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST2()) {
        // (PolyGamma(1, n/2) + PolyGamma(1, m/2))/4
        return F.Times(F.C1D4, polyGammaSum(1, dist.arg1(), dist.arg2()));
      }
      return F.NIL;
    }
  }


  /**
   *
   *
   * <pre>
   * FrechetDistribution(a, b)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a Frechet distribution.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Fr%C3%A9chet_distribution">Wikipedia - Frechet
   * distribution</a>
   * </ul>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="CDF.md">CDF</a>, <a href="Mean.md">Mean</a>, <a href="Mean.md">Median</a>,
   * <a href="PDF.md">PDF</a>, <a href="Quantile.md">Quantile</a>,
   * <a href="StandardDeviation.md">StandardDeviation</a>, <a href="Variance.md">Variance</a>
   */
  private static final class FrechetDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics, IRandomVariate {

    // CPD-OFF generated distribution formulas with matching boilerplate
    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr function =
            // [$ (Piecewise({{E^(-(#/m)^(-n)), # > 0}}, 0)) & $]
            F.Function(F.Piecewise(F.list(
                F.list(F.Exp(F.Negate(F.Power(F.Times(F.Power(m, F.CN1), F.Slot1), F.Negate(n)))),
                    F.Greater(F.Slot1, F.C0))),
                F.C0)); // $$;
        return callFunction(function, k);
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
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{m/(-Log[#])^n^(-1), 0 < # < 1}, {0, # <= 0}},
            // Infinity), 0 <= # <= 1)& ) $]
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(
                        F.list(
                            F.list(F.Times(m,
                                F.Power(F.Power(F.Negate(F.Log(F.Slot1)), F.Power(n, F.CN1)),
                                    F.CN1)),
                                F.Less(F.C0, F.Slot1, F.C1)),
                            F.list(F.C0, F.LessEqual(F.Slot1, F.C0))),
                        F.oo),
                    F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }
    // CPD-ON

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // Piecewise({{m*Gamma(1 - 1/n), 1 < n}}, Infinity)
        return F.Piecewise(
            F.list(
                F.list(F.Times(m, F.Gamma(F.Subtract(F.C1, F.Power(n, F.CN1)))), F.Less(F.C1, n))),
            F.CInfinity);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // (n,m) => m/Log(2)^n^(-1)
        // CPD-OFF generated distribution formulas with matching boilerplate
        return F.Times(m, F.Power(F.Log(F.C2), F.Negate(F.Power(n, -1))));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr order) {
      if (dist.isAST2() && order.toIntDefault() >= 2) {
        // Piecewise({{m^k*Gamma(1 - k/n), k < n}}, Infinity)
        return F.Piecewise(
            F.list(F.list(
                F.Times(F.Power(dist.arg2(), order),
                    F.Gamma(F.Subtract(F.C1, F.Divide(order, dist.arg1())))),
                F.Less(order, dist.arg1()))),
            F.CInfinity);
      }
      return IStatistics.super.moment(dist, order);
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        //
        IExpr function =
            // [$ Piecewise({{((#/m)^(-1 - n)*n)/(E^(#/m)^(-n)*m), # > 0}}, 0) & $]
            F.Function(
                F.Piecewise(
                    F.list(
                    // CPD-ON
                        F.list(
                            F.Times(
                                F.Power(F.Times(
                                    F.Exp(
                                        F.Power(F.Times(F.Power(m, F.CN1), F.Slot1), F.Negate(n))),
                                    m), F.CN1),
                                n,
                                F.Power(F.Times(F.Power(m, F.CN1), F.Slot1), F.Subtract(F.CN1, n))),
                            F.Greater(F.Slot1, F.C0))),
                    F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        if (n.isReal() && m.isReal()) {
          IASTAppendable list = F.ListAlloc(size);
          for (int i = 0; i < size; i++) {
            double reference = random.nextDouble();
            double uniform =
                reference >= StatisticsFunctions.NEXTDOWNONE ? StatisticsFunctions.NEXTDOWNONE
                    : Math.nextUp(reference);
            uniform = -Math.log(uniform);
            list.append(m.times(S.Power.of(F.num(uniform), n.reciprocal().negate())));
          }
          return list;
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        // IExpr m = dist.arg2();
        return
        // [$ Piecewise({{(Gamma(1 - 3/n) - 3*Gamma(1 - 2/n)*Gamma(1 - 1/n) +
        // 2*Gamma(1 - 1/n)^3)/(Gamma(1 - 2/n) - Gamma(1 - 1/n)^2)^(3/2), n > 3}},
        // Infinity) $]
        F.Piecewise(
            F.list(
                F.list(
                    F.Times(
                        F.Plus(
                            F.Gamma(F.Plus(F.C1,
                                F.Times(F.CN3, F.Power(n, F.CN1)))),
                            F.Times(
                                F.CN3, F.Gamma(F.Plus(F.C1,
                                    F.Times(F.CN2, F.Power(n, F.CN1)))),
                                F.Gamma(F.Subtract(F.C1, F.Power(n, F.CN1)))),
                            F.Times(F.C2,
                                F.Power(F.Gamma(F.Subtract(F.C1, F.Power(n, F.CN1))), F.C3))),
                        F.Power(
                            F.Subtract(F.Gamma(F.Plus(F.C1, F.Times(F.CN2, F.Power(n, F.CN1)))),
                                F.Sqr(F.Gamma(F.Subtract(F.C1, F.Power(n, F.CN1))))),
                            F.QQ(-3L, 2L))),
                    F.Greater(n, F.C3))),
            F.oo); // $$;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // Piecewise({{m^2*(Gamma(1 - 2/n) - Gamma(1 - 1/n)^2), n > 2}}, Infinity)
        return F.Piecewise(F.list(F.list(
            F.Times(F.Sqr(m),
                F.Plus(F.Gamma(F.Plus(F.C1, F.Times(F.CN2, F.Power(n, -1)))),
                    F.Negate(F.Sqr(F.Gamma(F.Plus(F.C1, F.Negate(F.Power(n, -1)))))))),
            F.Greater(n, F.C2))), F.CInfinity);
      }
      return F.NIL;
    }
  }


  /**
   * <code>{Mean, Variance, Skewness, Kurtosis}</code> of the 4 argument
   * <code>GammaDistribution(a, b, g, m)</code> (<code>sign == 1</code>) or
   * <code>InverseGammaDistribution(a, b, g, m)</code> (<code>sign == -1</code>) for machine number
   * parameters, <code>NaN</code> where the moment does not exist.
   *
   * <p>
   * The exact forms are built from <code>Gamma(a + sign*k/g)/Gamma(a)</code>, the moments of
   * <code>Y^(sign/g)</code> for <code>Y ~ GammaDistribution(a, 1)</code>. As doubles the
   * <code>Gamma</code> values overflow from <code>a > 171</code> on, and the central moments
   * cancel about <code>2*Log10(a*g^2)</code> digits of the raw ones, because the distribution
   * concentrates as <code>a</code> grows. So the ratios are taken in logarithms, with that many
   * extra digits. For the inverse form the <code>k</code>-th moment exists only for
   * <code>a*g > k</code>.
   *
   * @param dist a distribution with the 4 arguments <code>a, b, g, m</code>
   * @return <code>null</code> unless all parameters are numbers, one of them inexact, and the
   *         shapes and scale positive
   */
  private static double[] generalizedGammaMachineMoments(IAST dist, int sign) {
    if (dist.argSize() != 4 || EvalEngine.get().isArbitraryMode()) {
      return null;
    }
    boolean inexact = false;
    double[] v = new double[4];
    for (int i = 0; i < 4; i++) {
      IExpr arg = dist.get(i + 1);
      inexact |= arg.isInexactNumber();
      v[i] = arg.evalfNaN();
      if (!Double.isFinite(v[i])) {
        return null;
      }
    }
    double a = v[0];
    double b = v[1];
    double g = v[2];
    double m = v[3];
    if (!inexact || !(a > 0.0 && b > 0.0 && g > 0.0)) {
      return null;
    }
    // the largest Gamma argument decides how many digits LogGamma needs before the point
    double largest = sign > 0 ? a + 4.0 / g : a;
    long precision = 30 + (long) Math.ceil(2.0 * Math.log10(Math.max(1.0, a * g * g)))
        + (long) Math.ceil(Math.log10(Math.max(10.0, largest * Math.abs(Math.log(largest)))));
    FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(precision);
    Apfloat shape = new Apfloat(a, precision);
    Apfloat inverseG = h.divide(Apfloat.ONE, new Apfloat(g, precision));
    Apfloat logGamma0 = h.logGamma(shape);
    // r[k] = Gamma(a + sign*k/g)/Gamma(a)
    Apfloat[] r = new Apfloat[5];
    r[0] = Apfloat.ONE;
    for (int k = 1; k <= 4; k++) {
      if (sign > 0 || a * g > k) {
        Apfloat argument = h.add(shape, h.multiply(new Apfloat(sign * k), inverseG));
        r[k] = h.exp(h.subtract(h.logGamma(argument), logGamma0));
      }
    }
    double[] result = {Double.NaN, Double.NaN, Double.NaN, Double.NaN};
    if (r[1] == null) {
      return result;
    }
    result[0] = m + b * r[1].doubleValue();
    if (r[2] == null) {
      return result;
    }
    Apfloat r1Squared = h.multiply(r[1], r[1]);
    Apfloat c2 = h.subtract(r[2], r1Squared);
    result[1] = b * b * c2.doubleValue();
    if (r[3] == null) {
      return result;
    }
    // r3 - 3*r1*r2 + 2*r1^3
    Apfloat c3 = h.add(h.subtract(r[3], h.multiply(new Apfloat(3), h.multiply(r[1], r[2]))),
        h.multiply(new Apfloat(2), h.multiply(r1Squared, r[1])));
    result[2] = h.divide(c3, h.multiply(c2, h.sqrt(c2))).doubleValue();
    if (r[4] == null) {
      return result;
    }
    // r4 - 4*r1*r3 + 6*r1^2*r2 - 3*r1^4
    Apfloat c4 = h.subtract(
        h.add(h.subtract(r[4], h.multiply(new Apfloat(4), h.multiply(r[1], r[3]))),
            h.multiply(new Apfloat(6), h.multiply(r1Squared, r[2]))),
        h.multiply(new Apfloat(3), h.multiply(r1Squared, r1Squared)));
    result[3] = h.divide(c4, h.multiply(c2, c2)).doubleValue();
    return result;
  }

  /** A machine moment, or <code>Indeterminate</code> where it does not exist. */
  private static IExpr machineMoment(double[] moments, int index) {
    double value = moments[index];
    return Double.isNaN(value) ? S.Indeterminate : F.num(value);
  }

  /**
   * The parameters <code>{a, b, g, m}</code> of a <code>GammaDistribution</code> or
   * <code>InverseGammaDistribution</code> as doubles for a machine precision evaluation at
   * <code>x</code>: all of them numbers, at least one of them inexact, and the shapes and scale
   * positive.
   *
   * @return <code>{a, b, g, m, x}</code> or <code>null</code>
   */
  private static double[] generalizedGammaMachineArguments(IExpr[] parameters, IExpr x,
      EvalEngine engine) {
    if (engine.isArbitraryMode()) {
      return null;
    }
    boolean inexact = x.isInexactNumber();
    double[] values = new double[5];
    for (int i = 0; i < 4; i++) {
      inexact |= parameters[i].isInexactNumber();
      values[i] = parameters[i].evalfNaN();
    }
    values[4] = x.evalfNaN();
    if (!inexact) {
      return null;
    }
    for (double value : values) {
      if (!Double.isFinite(value)) {
        return null;
      }
    }
    if (!(values[0] > 0.0 && values[1] > 0.0 && values[2] > 0.0)) {
      return null;
    }
    return values;
  }

  private static final class GammaDistribution extends AbstractEvaluator implements ICentralMoment,
      IContinuousDistribution, IRandomVariate, IStatistics, IPDF, ICDF, IGeneratingFunction {

    /**
     * The machine arguments <code>{a, b, g, d, x}</code> of a four parameter
     * <code>GammaDistribution(a, b, g, d)</code> at an <code>x</code> inside its support
     * <code>x &gt; d</code>.
     *
     * @return <code>null</code> if there are no machine arguments or <code>x</code> is outside the
     *         support
     */
    private static double[] supportArguments(IAST dist, IExpr x, EvalEngine engine) {
      double[] v = generalizedGammaMachineArguments(
          new IExpr[] {dist.arg1(), dist.arg2(), dist.arg3(), dist.arg4()}, x, engine);
      return v != null && v[4] > v[3] ? v : null;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST2()) {
        return F.And(F.Greater(dist.arg1(), F.C0), F.Greater(dist.arg2(), F.C0));
      }
      return ParameterConditions.of(dist);
    }

    @Override
    public @AllowNIL IExpr mgf(IAST dist, IExpr t, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // (1 - b*t)^(-a)
        return F.Power(F.Subtract(F.C1, F.Times(b, t)), F.Negate(a));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr n) {
      if (dist.isAST2() && n.isInteger() && !n.isNegative()) {
        // b^n*Pochhammer(a, n)
        // CPD-OFF generated distribution formulas with matching boilerplate
        return F.Times(F.Power(dist.arg2(), n), F.Pochhammer(dist.arg1(), n));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        //
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr value = machineValue(a, b, k, engine, //
            (aDouble, bDouble, kDouble) -> //
            new org.hipparchus.distribution.continuous.GammaDistribution(aDouble, bDouble) //
                .cumulativeProbability(kDouble));
                // CPD-ON
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ (Piecewise({{GammaRegularized(a, 0, #/b), # > 0}}, 0)&) $]
            F.Function(F.Piecewise(
                // CPD-OFF generated distribution formulas with matching boilerplate
                F.list(F.list(F.GammaRegularized(a, F.C0, F.Times(F.Power(b, F.CN1), F.Slot1)),
                    F.Greater(F.Slot1, F.C0))),
                F.C0)); // $$;
        return callFunction(function, k);
      } else if (dist.isAST(S.GammaDistribution, 5)) {
        //
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr g = dist.arg3();
        IExpr d = dist.arg4();
        double[] v = supportArguments(dist, k, engine);
        if (v != null) {
          // GammaRegularized(a, 0, ((x - d)/b)^g), which the symbolic form cannot evaluate for a
          // large machine shape
          double z = Math.exp(v[2] * Math.log((v[4] - v[3]) / v[1]));
          // CPD-ON
          return F.num(z == Double.POSITIVE_INFINITY ? 1.0 : Gamma.regularizedGammaP(v[0], z));
        }
        IExpr function =
            // [$ (Piecewise({{GammaRegularized(a, 0, ((# - d)/b)^g), # > d}}, 0)&) $]
            F.Function(F.Piecewise(F.list(F.list(
                F.GammaRegularized(a, F.C0,
                    F.Power(F.Times(F.Power(b, F.CN1), F.Plus(F.Negate(d), F.Slot1)), g)),
                F.Greater(F.Slot1, d))), F.C0)); // $$;
        return callFunction(function, k);
      }

      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // the upper tail from its own continued fraction, not as 1 - CDF
        IExpr value = machineValue(a, b, k, engine, (aDouble, bDouble,
            kDouble) -> kDouble <= 0.0 ? 1.0 : Gamma.regularizedGammaQ(aDouble, kDouble / bDouble));
        if (value.isPresent()) {
          return value;
        }
        // Piecewise({{GammaRegularized(a, #/b), # > 0}}, 1) &
        return callFunction(F.Function(F.Piecewise(
            F.list(F.list(F.GammaRegularized(a, F.Times(F.Power(b, F.CN1), F.Slot1)),
                F.Greater(F.Slot1, F.C0))),
            F.C1)), k);
      } else if (dist.isAST(S.GammaDistribution, 5)) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr g = dist.arg3();
        IExpr d = dist.arg4();
        double[] v = supportArguments(dist, k, engine);
        if (v != null) {
          double z = Math.exp(v[2] * Math.log((v[4] - v[3]) / v[1]));
          return F.num(z == Double.POSITIVE_INFINITY ? 0.0 : Gamma.regularizedGammaQ(v[0], z));
        }
        // Piecewise({{GammaRegularized(a, ((# - d)/b)^g), # > d}}, 1) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(
            F.GammaRegularized(a,
                F.Power(F.Times(F.Power(b, F.CN1), F.Plus(F.Negate(d), F.Slot1)), g)),
            F.Greater(F.Slot1, d))), F.C1)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr n, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr aMinus = a.negate();
        IExpr nMinus = n.negate();
        // b^n*Hypergeometric1F1(-n, 1 - a - n, -a)*Pochhammer(a, n)
        return F.Together(F.Times(//
            F.Power(b, n), //
            F.Hypergeometric1F1(nMinus, F.Plus(F.C1, aMinus, nMinus), aMinus), //
            F.Pochhammer(a, n)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // 2 or 4 arguments
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        //
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{b*InverseGammaRegularized(a, 0, #), 0 < # <
            // 1}, {0, #
            // <= 0}}, Infinity), 0 <= # <= 1)& ) $]
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(
                        F.list(
                            // CPD-OFF generated distribution formulas with matching boilerplate
                            F.list(F.Times(b, F.InverseGammaRegularized(a, F.C0, F.Slot1)),
                                F.Less(F.C0, F.Slot1, F.C1)),
                            F.list(F.C0, F.LessEqual(F.Slot1, F.C0))),
                        F.oo),
                    F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      } else if (dist.isAST(S.GammaDistribution, 5)) {
      // CPD-ON
        //
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr g = dist.arg3();
        IExpr d = dist.arg4();
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{d + b*InverseGammaRegularized(a, 0, #)^(1/g),
            // 0 < # <
            // 1}, {d, # <= 0}}, Infinity), 0 <= # <= 1)& ) $]
            F.Function(F.ConditionalExpression(
                F.Piecewise(F.list(
                    F.list(F.Plus(d,
                        F.Times(b,
                            F.Power(F.InverseGammaRegularized(a, F.C0, F.Slot1),
                                F.Power(g, F.CN1)))),
                        F.Less(F.C0, F.Slot1, F.C1)),
                    F.list(d, F.LessEqual(F.Slot1, F.C0))), F.oo),
                F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        // 3+6/a
        return F.Plus(F.C3, F.Times(F.C6, F.Power(a, F.CN1)));
      } else if (dist.isAST(S.GammaDistribution, 5)) {
        double[] moments = generalizedGammaMachineMoments(dist, 1);
        if (moments != null) {
          return machineMoment(moments, 3);
        }
        // (-3*Gamma(a+1/g)^4+6*Gamma(a)*Gamma(a+1/g)^2*Gamma(a+2/g)-4*Gamma(a)^2*Gamma(a+1/g)*Gamma(a+3/g)+Gamma(a)^3*Gamma(a+4/g))/(Gamma(a+1/g)^2-Gamma(a)*Gamma(a+2/g))^2
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr g = dist.arg3();
        IExpr d = dist.arg4();
        IExpr v1 = F.Power(g, F.CN1);
        IExpr v2 = F.Gamma(a);
        IExpr v3 = F.Gamma(F.Plus(a, v1));
        IExpr v4 = F.Sqr(v3);
        IExpr v5 = F.Gamma(F.Plus(a, F.Times(F.C2, v1)));
        return F.Times(F.Power(F.Plus(v4, F.Times(F.CN1, v2, v5)), F.CN2),
            F.Plus(F.Times(F.CN3, F.Power(v3, F.C4)), F.Times(F.C6, v2, v4, v5),
                F.Times(F.CN4, F.Sqr(v2), v3, F.Gamma(F.Plus(a, F.Times(F.C3, v1)))),
                F.Times(F.Power(v2, F.C3), F.Gamma(F.Plus(a, F.Times(F.C4, v1))))));

      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // m*n
        return F.Times(m, n);
      }
      if (dist.size() == 5) {
        double[] moments = generalizedGammaMachineMoments(dist, 1);
        if (moments != null) {
          return machineMoment(moments, 0);
        }
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr g = dist.arg3();
        IExpr d = dist.arg4();
        return // [$ d + (b*Gamma(a + 1/g))/Gamma(a) $]
        F.Plus(d, F.Times(b, F.Power(F.Gamma(a), F.CN1), F.Gamma(F.Plus(a, F.Power(g, F.CN1))))); // $$;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // (n,m) => m*InverseGammaRegularized(n, 0, 1/2)
        return F.Times(m, F.InverseGammaRegularized(n, F.C0, F.C1D2));
      }
      if (dist.size() == 5) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr g = dist.arg3();
        IExpr d = dist.arg4();
        // (a,b,g,d) => d + b*InverseGammaRegularized(a, 1/2)^(1/g)
        // CPD-OFF generated distribution formulas with matching boilerplate
        return F.Plus(d, F.Times(b, F.Power(F.InverseGammaRegularized(a, F.C1D2), F.Power(g, -1))));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        //
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr value = machineValue(a, b, k, engine, //
            (aDouble, bDouble, kDouble) -> //
            new org.hipparchus.distribution.continuous.GammaDistribution(aDouble, bDouble) //
                .density(kDouble));
                // CPD-ON
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ ( Piecewise({{#^(-1 + a)/(b^a*E^(#/b)*Gamma(a)), # > 0}}, 0) & ) $]
            F.Function(
                F.Piecewise(
                    F.list(
                        F.list(
                            F.Times(
                                F.Power(
                                    F.Times(F.Power(b, a),
                                        F.Exp(F.Times(F.Power(b, F.CN1), F.Slot1)), F.Gamma(a)),
                                    F.CN1),
                                // CPD-OFF generated distribution formulas with matching boilerplate
                                F.Power(F.Slot1, F.Plus(F.CN1, a))),
                            F.Greater(F.Slot1, F.C0))),
                    F.C0)); // $$;
        return callFunction(function, k);
      } else if (dist.isAST(S.GammaDistribution, 5)) {
        //
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr g = dist.arg3();
        IExpr d = dist.arg4();
        double[] v = supportArguments(dist, k, engine);
        if (v != null) {
          // in logarithms, because Gamma(a) overflows a double from a > 171 on:
          // Log(g) - Log(b) - LogGamma(a) + (a*g - 1)*Log(z) - z^g with z = (x - d)/b
          double logZ = Math.log((v[4] - v[3]) / v[1]);
          // CPD-ON
          double logDensity = Math.log(v[2]) - Math.log(v[1]) - Gamma.logGamma(v[0])
              + (v[0] * v[2] - 1.0) * logZ - Math.exp(v[2] * logZ);
          return F.num(Math.exp(logDensity));
        }
        IExpr function =
            // [$ ( Piecewise( {{(((# - d)/b)^(-1 + a*g)*g)/(E^((# - d)/b)^g*(b*Gamma(a))), # > d}},
            // 0) & )
            // $]
            F.Function(F.Piecewise(F.list(F.list(F.Times(g,
                F.Power(F.Times(
                    F.Exp(F.Power(F.Times(F.Power(b, F.CN1), F.Plus(F.Negate(d), F.Slot1)), g)), b,
                    F.Gamma(a)), F.CN1),
                F.Power(F.Times(F.Power(b, F.CN1), F.Plus(F.Negate(d), F.Slot1)),
                    F.Plus(F.CN1, F.Times(a, g)))),
                F.Greater(F.Slot1, d))), F.C0)); // $$;
        return callFunction(function, k);
      }

      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST2()) {
        return randomVariate2(random, dist.arg1(), dist.arg2(), size,
            // CPD-OFF generated distribution formulas with matching boilerplate
            org.hipparchus.distribution.continuous.GammaDistribution::new);
      }
      if (dist.size() == 5) {
        // GammaDistribution(a, b, g, d) is d + b*Y^(1/g) for Y from GammaDistribution(a, 1)
        double a = dist.arg1().evalfNaN();
        double b = dist.arg2().evalfNaN();
        double g = dist.arg3().evalfNaN();
        double d = dist.arg4().evalfNaN();
        if (!(b > 0.0 && g > 0.0 && Double.isFinite(b) && Double.isFinite(g)
            && Double.isFinite(d))) {
          return F.NIL;
        }
        double[] vector = gammaVariates(random, a, 1.0, size);
        if (vector == null) {
          return F.NIL;
        }
        for (int i = 0; i < size; i++) {
          vector[i] = d + b * Math.pow(vector[i], 1.0 / g);
        }
        return new ASTRealVector(vector, false);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        return F.Divide(F.C2, F.Sqrt(n));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // CPD-ON
        // m^2*n
        return F.Times(F.Sqr(m), n);
      }
      if (dist.size() == 5) {
        double[] moments = generalizedGammaMachineMoments(dist, 1);
        if (moments != null) {
          return machineMoment(moments, 1);
        }
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr g = dist.arg3();
        // (b^2*(-Gamma(a + 1/g)^2 + Gamma(a)*Gamma(a + 2/g)))/Gamma(a)^2
        return F.Times(F.Sqr(b), F.Power(F.Gamma(a), F.CN2),
            F.Plus(F.Negate(F.Sqr(F.Gamma(F.Plus(a, F.Power(g, F.CN1))))),
                F.Times(F.Gamma(a), F.Gamma(F.Plus(a, F.Times(F.C2, F.Power(g, F.CN1)))))));
      }
      return F.NIL;
    }
  }


  private static final class GompertzMakehamDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics, IRandomVariate {

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr m = dist.arg1();
        IExpr n = dist.arg2();
        IExpr function =
            // [$ Piecewise({{1 - E^((1 - E^(#*m))*n), # >= 0}}, 0) & $]
            F.Function(F.Piecewise(F.list(F.list(
                F.Subtract(F.C1, F.Exp(F.Times(F.Subtract(F.C1, F.Exp(F.Times(F.Slot1, m))), n))),
                // CPD-OFF generated distribution formulas with matching boilerplate
                F.GreaterEqual(F.Slot1, F.C0))), F.C0)); // $$;
        return callFunction(function, k);
      }
      if (dist.argSize() == 4) {
        // Piecewise({{1 - E^(-hazard(#)), # >= 0}}, 0) & with the cumulative hazard of the four
        // parameter form
        return onNonNegativeAxis(
            F.Subtract(F.C1, F.Exp(F.Negate(cumulativeHazard(dist, F.Slot1)))), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // 0 or 2 args
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }

    /** <code>Piecewise({{value, # &gt;= 0}}, 0) &amp;</code> applied to <code>k</code>. */
    private IExpr onNonNegativeAxis(IExpr value, IExpr k) {
      return callFunction(
          F.Function(F.Piecewise(F.list(F.list(value, F.GreaterEqual(F.Slot1, F.C0))), F.C0)), k);
    }

    /**
     * The cumulative hazard <code>xi*(E^(lambda*t) - 1 + theta*lambda*t + alpha*lambda^2*t^2)</code>
     * of <code>GompertzMakehamDistribution(lambda, xi, theta, alpha)</code>.
     */
    private static IExpr cumulativeHazard(IAST dist, IExpr t) {
      IExpr lambda = dist.arg1();
      IExpr lambdaT = F.Times(t, lambda);
      return F.Times(F.Plus(F.CN1, F.Exp(lambdaT), F.Times(dist.arg3(), lambdaT),
          F.Times(dist.arg4(), F.Sqr(lambdaT))), dist.arg2());
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr m = dist.arg1();
        IExpr n = dist.arg2();
        IExpr function =
            // [$ ConditionalExpression( Piecewise({{Log(1 - Log(1 - #)/n)/m, 0 < # < 1}, {0, # <=
            // CPD-ON
            // 0}},
            // Infinity), 0 <= # <= 1) & $]
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(
                        F.list(
                            F.list(
                                F.Times(F.Power(m, F.CN1),
                                    F.Log(F.Plus(F.C1,
                                        F.Times(F.CN1, F.Power(n, F.CN1),
                                            // CPD-OFF generated distribution formulas
                                            F.Log(F.Subtract(F.C1, F.Slot1)))))),
                                F.Less(F.C0, F.Slot1, F.C1)),
                            F.list(F.C0, F.LessEqual(F.Slot1, F.C0))),
                        F.oo),
                    F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        IExpr m = dist.arg1();
        IExpr n = dist.arg2();
        // CPD-ON
        return
        // [$ (E^n*Gamma(0, n))/m $]
        F.Times(F.Exp(n), F.Power(m, F.CN1), F.Gamma(F.C0, n)); // $$;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST2()) {
        IExpr m = dist.arg1();
        IExpr n = dist.arg2();
        return
        // [$ Log(1 + Log(2)/n)/m $]
        F.Times(F.Power(m, F.CN1), F.Log(F.Plus(F.C1, F.Times(F.Power(n, F.CN1), F.Log(F.C2))))); // $$;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr m = dist.arg1();
        IExpr n = dist.arg2();
        IExpr function =
            // [$ Piecewise({{E^(#*m + (1 - E^(#*m))*n)*m*n, # >= 0}}, 0) & $]
            F.Function(F.Piecewise(F.list(F.list(
                F.Times(F.Exp(F.Plus(F.Times(F.Slot1, m),
                    F.Times(F.Subtract(F.C1, F.Exp(F.Times(F.Slot1, m))), n))), m, n),
                F.GreaterEqual(F.Slot1, F.C0))), F.C0)); // $$;
        return callFunction(function, k);
      }
      if (dist.argSize() == 4) {
        // Piecewise({{(l*(E^(#*l) + t + 2*#*a*l)*x)/E^((-1 + E^(#*l) + #*t*l + #^2*a*l^2)*x),
        // # >= 0}}, 0) &
        IExpr l = dist.arg1();
        IExpr hazardRate = F.Times(l, dist.arg2(), F.Plus(F.Exp(F.Times(F.Slot1, l)), dist.arg3(),
            F.Times(F.C2, F.Slot1, dist.arg4(), l)));
        return onNonNegativeAxis(
            F.Times(hazardRate, F.Exp(F.Negate(cumulativeHazard(dist, F.Slot1)))), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.argSize() == 4) {
        double lambda = dist.arg1().evalfNaN();
        double xi = dist.arg2().evalfNaN();
        double theta = dist.arg3().evalfNaN();
        double alpha = dist.arg4().evalfNaN();
        if (!(lambda > 0.0 && xi > 0.0 && theta >= 0.0 && alpha >= 0.0)) {
          return F.NIL;
        }
        // invert the increasing cumulative hazard at -Log(uniform) by bisection
        double[] vector = new double[size];
        for (int i = 0; i < size; i++) {
          double target = -Math.log(Math.nextUp(random.nextDouble())) / xi;
          double low = 0.0;
          double high = 1.0 / lambda;
          while (hazard(high, lambda, theta, alpha) < target && high < 1.0e300) {
            high *= 2.0;
          }
          for (int k = 0; k < 200 && high - low > 1.0e-15 * high; k++) {
            double middle = 0.5 * (low + high);
            if (hazard(middle, lambda, theta, alpha) < target) {
              low = middle;
            } else {
              high = middle;
            }
          }
          vector[i] = 0.5 * (low + high);
        }
        return new ASTRealVector(vector, false);
      }
      if (dist.isAST2()) {
        // see exception handling in RandonmVariate() function
        double lambda = dist.arg1().evalfNaN();
        double xi = dist.arg2().evalfNaN();
        if (Double.isNaN(lambda) || Double.isNaN(xi)) {
          return F.NIL;
        }
        // inverse transform sampling with the quantile function
        // Log(1 - Log(1 - #)/xi)/lambda, where 1 - # is uniform on (0, 1] as well
        double[] vector = new double[size];
        for (int i = 0; i < size; i++) {
          double reference = random.nextDouble();
          double uniform = Math.nextUp(reference);
          vector[i] = Math.log((xi - Math.log(uniform)) / xi) / lambda;
        }
        return new ASTRealVector(vector, false);
      }
      return F.NIL;
    }

    /** The cumulative hazard divided by <code>xi</code> in machine precision. */
    private static double hazard(double t, double lambda, double theta, double alpha) {
      double lambdaT = lambda * t;
      return Math.expm1(lambdaT) + theta * lambdaT + alpha * lambdaT * lambdaT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST2()) {
        // The rate parameter dist.arg1() is a pure scale parameter, so it cancels in the
        // skewness and only the shape parameter n is left.
        //
        // With W exponentially distributed the quantile function gives X == Log(1 + W/n)/m, so the
        // raw moments are Moment(k) == E^n*d(k)/m^k where
        // d(1) == Gamma(0,n)
        // d(2) == g^2 + Pi^2/6 - 2*n*HypergeometricPFQ({1,1,1},{2,2,2},-n)
        // d(3) == -g^3 - (Pi^2*g)/2 - 2*Zeta(3) + 6*n*HypergeometricPFQ({1,1,1,1},{2,2,2,2},-n)
        // for g == EulerGamma + Log(n). d(2) is the form already used in variance() below.
        IExpr n = dist.arg2();
        IExpr g = F.Plus(F.EulerGamma, F.Log(n));
        IExpr d1 = F.Gamma(F.C0, n);
        IExpr d2 = F.Plus(F.Sqr(g), F.Times(F.QQ(1L, 6L), F.Sqr(F.Pi)),
            F.Times(F.CN2, n, F.HypergeometricPFQ(F.list(F.C1, F.C1, F.C1),
                F.list(F.C2, F.C2, F.C2), F.Negate(n))));
        IExpr d3 = F.Plus(F.Negate(F.Power(g, F.C3)), F.Times(F.CN1D2, F.Sqr(F.Pi), g),
            F.Times(F.CN2, F.Zeta(F.C3)),
            F.Times(F.C6, n, F.HypergeometricPFQ(F.List(F.C1, F.C1, F.C1, F.C1),
                F.List(F.C2, F.C2, F.C2, F.C2), F.Negate(n))));
        IExpr e1 = F.Exp(n);
        IExpr e2 = F.Exp(F.Times(F.C2, n));
        IExpr e3 = F.Exp(F.Times(F.C3, n));
        // CentralMoment(3)/Variance^(3/2), with the m^(-3) of both parts cancelled
        return F.Divide(
            F.Plus(F.Times(e1, d3), F.Times(F.CN3, e2, d1, d2),
                F.Times(F.C2, e3, F.Power(d1, F.C3))),
            F.Power(F.Subtract(F.Times(e1, d2), F.Times(e2, F.Sqr(d1))), F.QQ(3L, 2L)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST2()) {
        IExpr m = dist.arg1();
        IExpr n = dist.arg2();
        return
        // [$ -((E^n*(-6*EulerGamma^2 - Pi^2 + 6*E^n*ExpIntegralEi(-n)^2 +
        // 12*n*HypergeometricPFQ({1, 1, 1}, {2,
        // 2, 2}, -n) - 12*EulerGamma*Log(n) - 6*Log(n)^2))/(6*m^2)) $]
        F.Times(F.CN1, F.Exp(n), F.Power(F.Times(F.C6, F.Sqr(m)), F.CN1),
            F.Plus(F.Times(F.CN6, F.Sqr(F.EulerGamma)), F.Negate(F.Sqr(F.Pi)),
                F.Times(F.C6, F.Exp(n), F.Sqr(F.ExpIntegralEi(F.Negate(n)))),
                F.Times(F.ZZ(12L), n,
                    F.HypergeometricPFQ(F.list(F.C1, F.C1, F.C1), F.list(F.C2, F.C2, F.C2),
                        F.Negate(n))),
                F.Times(F.ZZ(-12L), F.EulerGamma, F.Log(n)), F.Times(F.CN6, F.Sqr(F.Log(n))))); // $$;
      }
      return F.NIL;
    }
  }


  /**
   *
   *
   * <pre>
   * <code>GumbelDistribution(a, b)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a Gumbel distribution.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Gumbel_distribution">Wikipedia - Gumbel
   * distribution</a>
   * </ul>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="CDF.md">CDF</a>, <a href="Mean.md">Mean</a>, <a href="Mean.md">Median</a>,
   * <a href="PDF.md">PDF</a>, <a href="Quantile.md">Quantile</a>,
   * <a href="StandardDeviation.md">StandardDeviation</a>, <a href="Variance.md">Variance</a>
   */
  private static final class GumbelDistribution extends AbstractEvaluator
      implements ICDF, ICentralMoment, IContinuousDistribution, IPDF, IStatistics, IRandomVariate,
      IGeneratingFunction {

    /** Only the order 4 has a closed form here, the other ones are expectations. */
    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      if (m.toIntDefault() == 4 && (dist.isAST0() || dist.isAST2())) {
        // 3/20*b^4*Pi^4
        IExpr b = dist.isAST2() ? dist.arg2() : F.C1;
        return F.Times(F.QQ(3, 20), F.Power(b, F.C4), F.Power(S.Pi, F.C4));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      return dist.isAST0() || dist.isAST2() ? F.QQ(27, 5) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr mgf(IAST dist, IExpr t, EvalEngine engine) {
      // minimum convention: Mean(GumbelDistribution(n,m)) == n - EulerGamma*m
      if (dist.isAST0()) {
        // Gamma(1 + t)
        return F.Gamma(F.Plus(F.C1, t));
      }
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // E^(n*t)*Gamma(1 + m*t)
        return F.Times(F.Exp(F.Times(n, t)), F.Gamma(F.Plus(F.C1, F.Times(m, t))));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST0()) {
        if (!engine.isArbitraryMode() && k.isNumericArgument(true)) {
          double kDouble = k.evalfNaN();
          if (!Double.isNaN(kDouble)) {
            try {
              return F.num(1.0 - Math.exp(-Math.exp(kDouble)));
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
            }
          }
        }
        IExpr function =
            // [$ (1 - E^(-E^#)) & $]
            F.Function(F.Subtract(F.C1, F.Exp(F.Negate(F.Exp(F.Slot1))))); // $$;
        return callFunction(function, k);
      } else if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr value = machineValue(n, m, k, engine,
            (nDouble, mDouble, kDouble) -> 1.0
                - Math.exp(-Math.exp((kDouble - nDouble) / mDouble)));
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ (1 - E^(-E^((# - n)/m))) & $]
            F.Function(F.Subtract(F.C1,
                F.Exp(F.Negate(F.Exp(F.Times(F.Power(m, F.CN1), F.Plus(F.Negate(n), F.Slot1))))))); // $$;
        return callFunction(function, k);
      // CPD-OFF generated distribution formulas with matching boilerplate
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // 0 or 2 args
      if (ast.isAST0()) {
        // the standard form of the distribution, location 0 and scale 1
        return F.binaryAST2(ast.topHead(), F.C0, F.C1);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST0()) {
        IExpr value = locationScaleQuantile(F.C0, F.C1, k, engine,
            p -> Math.log(-Math.log(1.0 - p)));
            // CPD-ON
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{Log(-Log(1 - #)), 0 < # < 1}, {-Infinity, # <=
            // 0}}, Infinity), 0 <= # <= 1)& ) $]
            F.Function(F.ConditionalExpression(
                F.Piecewise(F.list(
                    // CPD-OFF generated distribution formulas with matching boilerplate
                    F.list(F.Log(F.Negate(F.Log(F.Subtract(F.C1, F.Slot1)))),
                        F.Less(F.C0, F.Slot1, F.C1)),
                    F.list(F.Negate(F.oo), F.LessEqual(F.Slot1, F.C0))), F.oo),
                F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      } else if (dist.isAST2()) {
        IExpr n = dist.arg1();
        // CPD-ON
        IExpr m = dist.arg2();
        IExpr value = locationScaleQuantile(n, m, k, engine, p -> Math.log(-Math.log(1.0 - p)));
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{n + m*Log(-Log(1 - #)), 0 < # < 1},
            // {-Infinity, # <= 0}}, Infinity), 0 <= # <= 1)& ) $]
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(F.list(
                        F.list(
                            F.Plus(n,
                                // CPD-OFF generated distribution formulas with matching boilerplate
                                F.Times(m, F.Log(F.Negate(F.Log(F.Subtract(F.C1, F.Slot1)))))),
                            F.Less(F.C0, F.Slot1, F.C1)),
                        F.list(F.Negate(F.oo), F.LessEqual(F.Slot1, F.C0))), F.oo),
                    F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST0()) {
      // CPD-ON
        // -EulerGamma
        return S.EulerGamma.negate();
      }
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // -EulerGamma*m + n
        return F.Plus(F.Times(F.CN1, S.EulerGamma, m), n);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST0()) {
        // ( ) => Log(Log(2))
        return F.Log(F.Log(F.C2));
      }
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // (n, m) => n + m*Log(Log(2))
        return F.Plus(n, F.Times(m, F.Log(F.Log(F.C2))));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST0()) {
        if (!engine.isArbitraryMode() && k.isNumericArgument(true)) {
          double z = k.evalfNaN();
          if (!Double.isNaN(z)) {
            try {
              return F.num(Math.exp(-Math.exp(z) + z));
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
            }
          }
        }
        IExpr function =
            // [$ (E^(-E^# + #)) & $]
            F.Function(F.Exp(F.Plus(F.Negate(F.Exp(F.Slot1)), F.Slot1))); // $$;
        return callFunction(function, k);
      } else if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr function =
            // [$ (E^(-E^((# - n)/m) + (# - n)/m)/m) & $]
            F.Function(
                F.Times(
                    F.Exp(F.Plus(
                        F.Negate(F.Exp(F.Times(F.Power(m, F.CN1), F.Plus(F.Negate(n), F.Slot1)))),
                        F.Times(F.Power(m, F.CN1), F.Plus(F.Negate(n), F.Slot1)))),
                    F.Power(m, F.CN1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST0()) {
        RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
        double[] vector = rdg.nextDeviates(
            new org.hipparchus.distribution.continuous.GumbelDistribution(0.0, 1.0), size);
        return new ASTRealVector(vector, false);
      } else if (dist.isAST2()) {
        // see exception handling in RandonmVariate() function
        double n = dist.arg1().evalfNaN();
        double m = dist.arg2().evalfNaN();
        if (Double.isNaN(n) || Double.isNaN(m)) {
          return F.NIL;
        }
        RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
        double[] vector = rdg.nextDeviates(
            new org.hipparchus.distribution.continuous.GumbelDistribution(n, m), size);
        return new ASTRealVector(vector, false);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST0() || dist.isAST2()) {
        return
        // [$ -((12*Sqrt(6)*Zeta(3))/Pi^3) $]
        F.Times(F.CN1, F.ZZ(12L), F.CSqrt6, F.Power(F.Pi, F.CN3), F.Zeta(F.C3)); // $$;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST0()) {
        // (Pi^2)/6
        return F.Times(F.QQ(1, 6), F.Sqr(S.Pi));
      } else if (dist.isAST2()) {
        IExpr m = dist.arg2();
        // (m^2*Pi^2)/6
        return F.Times(F.QQ(1, 6), F.Sqr(m), F.Sqr(S.Pi));
      }
      return F.NIL;
    }
  }


  private static class Initializer {

    private static void init() {
      S.BetaDistribution.setEvaluator(new BetaDistribution());
      S.BinormalDistribution.setEvaluator(new BinormalDistribution());
      S.CauchyDistribution.setEvaluator(new CauchyDistribution());
      S.ChiSquareDistribution.setEvaluator(new ChiSquareDistribution());

      S.ErlangDistribution.setEvaluator(new ErlangDistribution());
      S.ExponentialDistribution.setEvaluator(new ExponentialDistribution());
      S.FRatioDistribution.setEvaluator(new FRatioDistribution());
      S.FisherZDistribution.setEvaluator(new FisherZDistribution());
      S.FrechetDistribution.setEvaluator(new FrechetDistribution());
      S.GammaDistribution.setEvaluator(new GammaDistribution());
      S.GompertzMakehamDistribution.setEvaluator(new GompertzMakehamDistribution());
      S.GumbelDistribution.setEvaluator(new GumbelDistribution());
      S.InverseGammaDistribution.setEvaluator(new InverseGammaDistribution());
      S.InverseGaussianDistribution.setEvaluator(new InverseGaussianDistribution());
      S.LogNormalDistribution.setEvaluator(new LogNormalDistribution());
      S.MultinormalDistribution.setEvaluator(new MultinormalDistribution());
      S.NakagamiDistribution.setEvaluator(new NakagamiDistribution());
      S.NormalDistribution.setEvaluator(new NormalDistribution());
      S.ParetoDistribution.setEvaluator(new ParetoDistribution());
      S.StudentTDistribution.setEvaluator(new StudentTDistribution());
      S.UniformDistribution.setEvaluator(new UniformDistribution());
      S.VonMisesDistribution.setEvaluator(new VonMisesDistribution());
      S.WeibullDistribution.setEvaluator(new WeibullDistribution());
      S.DavisDistribution.setEvaluator(new DavisDistribution());
      S.KDistribution.setEvaluator(new KDistribution());
      S.LaplaceDistribution.setEvaluator(new LaplaceDistribution());
      S.LogisticDistribution.setEvaluator(new LogisticDistribution());
      S.LogLogisticDistribution.setEvaluator(new LogLogisticDistribution());
      S.KumaraswamyDistribution.setEvaluator(new KumaraswamyDistribution());
      S.HalfNormalDistribution.setEvaluator(new HalfNormalDistribution());
      S.MaxwellDistribution.setEvaluator(new MaxwellDistribution());
      S.MoyalDistribution.setEvaluator(new MoyalDistribution());
      S.SechDistribution.setEvaluator(new SechDistribution());
      S.TriangularDistribution.setEvaluator(new TriangularDistribution());
      S.WignerSemicircleDistribution.setEvaluator(new WignerSemicircleDistribution());
      S.MarchenkoPasturDistribution.setEvaluator(new MarchenkoPasturDistribution());
      S.BenktanderGibratDistribution.setEvaluator(new BenktanderGibratDistribution());
      S.BenktanderWeibullDistribution.setEvaluator(new BenktanderWeibullDistribution());
      S.BetaPrimeDistribution.setEvaluator(new BetaPrimeDistribution());
      S.MeixnerDistribution.setEvaluator(new MeixnerDistribution());
      S.SinghMaddalaDistribution.setEvaluator(new SinghMaddalaDistribution());
      S.SkewNormalDistribution.setEvaluator(new SkewNormalDistribution());
      S.SuzukiDistribution.setEvaluator(new SuzukiDistribution());
      S.ExponentialPowerDistribution.setEvaluator(new ExponentialPowerDistribution());
      S.MaxStableDistribution.setEvaluator(new MaxStableDistribution());
      S.MinStableDistribution.setEvaluator(new MinStableDistribution());
      S.NoncentralChiSquareDistribution.setEvaluator(new NoncentralChiSquareDistribution());
      S.RiceDistribution.setEvaluator(new RiceDistribution());
      S.UniformSumDistribution.setEvaluator(new UniformSumDistribution());
      S.BatesDistribution.setEvaluator(new BatesDistribution());
      S.HypoexponentialDistribution.setEvaluator(new HypoexponentialDistribution());
      S.GaussianOrthogonalMatrixDistribution.setEvaluator(new GaussianMatrixEnsemble(false));
      S.GaussianUnitaryMatrixDistribution.setEvaluator(new GaussianMatrixEnsemble(true));
    }
  }

  /**
   * <code>InverseGammaDistribution(a, b)</code> with shape <code>a</code> and scale <code>b</code>,
   * and the generalized <code>InverseGammaDistribution(a, b, g, m)</code> with the second shape
   * <code>g</code> and location <code>m</code>. <code>X</code> is inverse gamma distributed if
   * <code>((X - m)/b)^(-g)</code> is <code>GammaDistribution(a, 1)</code> distributed.
   */
  private static final class InverseGammaDistribution extends AbstractEvaluator
      implements ICentralMoment, IContinuousDistribution, IRandomVariate, IStatistics, IPDF, ICDF {

    /**
     * The parameters <code>{a, b, g, m}</code> of both forms, the 2 argument form with
     * <code>g == 1</code> and <code>m == 0</code>.
     */
    private static IExpr[] parameters(IAST dist) {
      if (dist.isAST2()) {
        return new IExpr[] {dist.arg1(), dist.arg2(), F.C1, F.C0};
      }
      if (dist.isAST(S.InverseGammaDistribution, 5)) {
        return new IExpr[] {dist.arg1(), dist.arg2(), dist.arg3(), dist.arg4()};
      }
      return null;
    }

    /** The machine moments of the 4 argument form, see {@link #generalizedGammaMachineMoments}. */
    private static double[] machineMoments(IAST dist) {
      return dist.isAST(S.InverseGammaDistribution, 5) ? generalizedGammaMachineMoments(dist, -1)
          : null;
    }

    /** A parameter which is a real number but not positive. */
    private static boolean isInvalid(IExpr[] parameters) {
      for (int i = 0; i < 3; i++) {
        if (parameters[i].isReal() && !parameters[i].isPositive()) {
          return true;
        }
      }
      return false;
    }

    @Override
    // CPD-OFF generated distribution formulas with matching boilerplate
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] parameters = parameters(dist);
      if (parameters == null || isInvalid(parameters)) {
        return F.NIL;
      }
      double[] v = generalizedGammaMachineArguments(parameters, k, engine);
      if (v != null) {
        if (!(v[4] > v[3])) {
          return F.CD0;
        }
        // GammaRegularized(a, (b/(x - m))^g)
        double z = Math.exp(v[2] * Math.log(v[1] / (v[4] - v[3])));
        // CPD-ON
        return F.num(z == Double.POSITIVE_INFINITY ? 0.0 : Gamma.regularizedGammaQ(v[0], z));
      }
      IExpr a = parameters[0];
      IExpr b = parameters[1];
      IExpr g = parameters[2];
      IExpr m = parameters[3];
      if (dist.isAST2()) {
        // Piecewise({{GammaRegularized(a, b/#), # > 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.GammaRegularized(a, F.Divide(b, F.Slot1)), //
            F.Greater(F.Slot1, F.C0))), F.C0)), k);
      }
      // Piecewise({{GammaRegularized(a, (b/(# - m))^g), # > m}}, 0) &
      return callFunction(F.Function(F.Piecewise(F.list(F.list(//
          F.GammaRegularized(a, F.Power(F.Divide(b, F.Subtract(F.Slot1, m)), g)), //
          F.Greater(F.Slot1, m))), F.C0)), k);
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST3()) {
        // `1` called with `2` arguments; `3` or `4` arguments are expected.
        return Errors.printMessage(S.InverseGammaDistribution, "argt",
            F.List(S.InverseGammaDistribution, F.C3, F.C2, F.C4), engine);
      }
      // 2 or 4 arguments
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] parameters = parameters(dist);
      if (parameters == null || isInvalid(parameters)) {
        return F.NIL;
      }
      IExpr a = parameters[0];
      IExpr b = parameters[1];
      if (dist.isAST2()) {
        // ConditionalExpression(Piecewise({{b/InverseGammaRegularized(a, #), 0 < # < 1},
        // {0, # <= 0}}, Infinity), 0 <= # <= 1) &
        return callFunction(
            quantileFunction(F.Divide(b, F.InverseGammaRegularized(a, F.Slot1)), F.C0), k);
      }
      IExpr g = parameters[2];
      IExpr m = parameters[3];
      // ConditionalExpression(Piecewise({{m + b*InverseGammaRegularized(a, #)^(-1/g), 0 < # < 1},
      // {m, # <= 0}}, Infinity), 0 <= # <= 1) &
      return callFunction(quantileFunction(F.Plus(m,
          F.Times(b, F.Power(F.InverseGammaRegularized(a, F.Slot1), F.Negate(F.Power(g, F.CN1))))),
          m), k);
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      IExpr[] parameters = parameters(dist);
      if (parameters == null) {
        return F.NIL;
      }
      double[] moments = machineMoments(dist);
      if (moments != null) {
        return machineMoment(moments, 3);
      }
      IExpr a = parameters[0];
      if (dist.isAST2()) {
        // Piecewise({{3 + (-66 + 30*a)/((-4 + a)*(-3 + a)), a > 4}}, Indeterminate)
        return F.Piecewise(F.list(F.list(//
            F.Plus(F.C3,
                F.Divide(F.Plus(F.ZZ(-66), F.Times(F.ZZ(30), a)),
                    F.Times(F.Plus(F.CN4, a), F.Plus(F.CN3, a)))), //
            F.Greater(a, F.C4))), S.Indeterminate);
      }
      IExpr g = parameters[2];
      // with the moments E(Y^(-k/g)) == Gamma(a - k/g)/Gamma(a) of Y ~ GammaDistribution(a, 1):
      // Piecewise({{(Gamma(a)^3*Gamma(a - 4/g) - 4*Gamma(a)^2*Gamma(a - 1/g)*Gamma(a - 3/g)
      // + 6*Gamma(a)*Gamma(a - 1/g)^2*Gamma(a - 2/g) - 3*Gamma(a - 1/g)^4)
      // /(Gamma(a)*Gamma(a - 2/g) - Gamma(a - 1/g)^2)^2, a*g > 4}}, Indeterminate)
      IExpr gInverse = F.Power(g, F.CN1);
      IExpr gamma0 = F.Gamma(a);
      IExpr gamma1 = F.Gamma(F.Subtract(a, gInverse));
      IExpr gamma2 = F.Gamma(F.Subtract(a, F.Times(F.C2, gInverse)));
      IExpr gamma3 = F.Gamma(F.Subtract(a, F.Times(F.C3, gInverse)));
      IExpr gamma4 = F.Gamma(F.Subtract(a, F.Times(F.C4, gInverse)));
      // Times(numerator, Power(denominator, -2)) rather than a Divide by a square: the nested
      // Power(Power(denominator, 2), -1) of large exact Gamma values exceeds the recursion limit
      return F.Piecewise(F.list(F.list(//
          F.Times(
              F.Plus(F.Times(F.Power(gamma0, F.C3), gamma4),
                  F.Times(F.CN4, F.Sqr(gamma0), gamma1, gamma3),
                  F.Times(F.C6, gamma0, F.Sqr(gamma1), gamma2),
                  F.Times(F.CN3, F.Power(gamma1, F.C4))),
              F.Power(F.Subtract(F.Times(gamma0, gamma2), F.Sqr(gamma1)), F.CN2)), //
          F.Greater(F.Times(a, g), F.C4))), S.Indeterminate);
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IExpr[] parameters = parameters(dist);
      if (parameters == null) {
        return F.NIL;
      }
      double[] moments = machineMoments(dist);
      if (moments != null) {
        return machineMoment(moments, 0);
      }
      IExpr a = parameters[0];
      IExpr b = parameters[1];
      if (dist.isAST2()) {
        // Piecewise({{b/(-1 + a), a > 1}}, Indeterminate)
        return F.Piecewise(
            F.list(F.list(F.Divide(b, F.Plus(F.CN1, a)), F.Greater(a, F.C1))), S.Indeterminate);
      }
      IExpr g = parameters[2];
      IExpr m = parameters[3];
      // Piecewise({{m + (b*Gamma(a - 1/g))/Gamma(a), a*g > 1}}, Indeterminate)
      return F.Piecewise(F.list(F.list(//
          F.Plus(m, F.Divide(F.Times(b, F.Gamma(F.Subtract(a, F.Power(g, F.CN1)))), F.Gamma(a))),
          F.Greater(F.Times(a, g), F.C1))), S.Indeterminate);
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      IExpr[] parameters = parameters(dist);
      if (parameters == null) {
        return F.NIL;
      }
      IExpr a = parameters[0];
      IExpr b = parameters[1];
      if (dist.isAST2()) {
        // b/InverseGammaRegularized(a, 1/2)
        return F.Divide(b, F.InverseGammaRegularized(a, F.C1D2));
      }
      IExpr g = parameters[2];
      IExpr m = parameters[3];
      // m + b*(1/InverseGammaRegularized(a, 1/2))^(1/g)
      return F.Plus(m, F.Times(b,
          F.Power(F.Power(F.InverseGammaRegularized(a, F.C1D2), F.CN1), F.Power(g, F.CN1))));
    }

    @Override
    // CPD-OFF generated distribution formulas with matching boilerplate
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] parameters = parameters(dist);
      if (parameters == null || isInvalid(parameters)) {
        return F.NIL;
      }
      double[] v = generalizedGammaMachineArguments(parameters, k, engine);
      if (v != null) {
        if (!(v[4] > v[3])) {
          return F.CD0;
        }
        // in logarithms, so that a large shape does not overflow:
        // Log(g) - Log(b) - LogGamma(a) + (1 + a*g)*Log(z) - z^g with z = b/(x - m)
        // CPD-ON
        double logZ = Math.log(v[1] / (v[4] - v[3]));
        double logDensity = Math.log(v[2]) - Math.log(v[1]) - Gamma.logGamma(v[0])
            + (1.0 + v[0] * v[2]) * logZ - Math.exp(v[2] * logZ);
        return F.num(Math.exp(logDensity));
      }
      IExpr a = parameters[0];
      IExpr b = parameters[1];
      IExpr g = parameters[2];
      IExpr m = parameters[3];
      if (dist.isAST2()) {
        // Piecewise({{(b/#)^a/(E^(b/#)*#*Gamma(a)), # > 0}}, 0) &
        IExpr z = F.Divide(b, F.Slot1);
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Divide(F.Power(z, a), F.Times(F.Exp(z), F.Slot1, F.Gamma(a))), //
            F.Greater(F.Slot1, F.C0))), F.C0)), k);
      }
      // Piecewise({{(g*(b/(# - m))^(1 + a*g))/(E^(b/(# - m))^g*b*Gamma(a)), # > m}}, 0) &
      IExpr z = F.Divide(b, F.Subtract(F.Slot1, m));
      return callFunction(F.Function(F.Piecewise(F.list(F.list(//
          F.Divide(F.Times(g, F.Power(z, F.Plus(F.C1, F.Times(a, g)))),
              F.Times(F.Exp(F.Power(z, g)), b, F.Gamma(a))), //
          F.Greater(F.Slot1, m))), F.C0)), k);
    }

    /** <code>m + b*Y^(-1/g)</code> for <code>Y</code> distributed as <code>GammaDistribution(a, 1)</code>. */
    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      IExpr[] parameters = parameters(dist);
      if (parameters == null) {
        return F.NIL;
      }
      double a = parameters[0].evalfNaN();
      double b = parameters[1].evalfNaN();
      double g = parameters[2].evalfNaN();
      double m = parameters[3].evalfNaN();
      if (!(a > 0.0 && b > 0.0 && g > 0.0) || !Double.isFinite(a) || !Double.isFinite(b)
          || !Double.isFinite(g) || !Double.isFinite(m)) {
        return F.NIL;
      }
      RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
      double[] vector = new double[size];
      for (int i = 0; i < size; i++) {
        vector[i] = m + b * Math.exp(-Math.log(rdg.nextGamma(a, 1.0)) / g);
      }
      return new ASTRealVector(vector, false);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      IExpr[] parameters = parameters(dist);
      if (parameters == null) {
        return F.NIL;
      }
      double[] moments = machineMoments(dist);
      if (moments != null) {
        return machineMoment(moments, 2);
      }
      IExpr a = parameters[0];
      if (dist.isAST2()) {
        // Piecewise({{(4*Sqrt(-2 + a))/(-3 + a), a > 3}}, Indeterminate)
        return F.Piecewise(F.list(F.list(//
            F.Divide(F.Times(F.C4, F.Sqrt(F.Plus(F.CN2, a))), F.Plus(F.CN3, a)), //
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.Greater(a, F.C3))), S.Indeterminate);
      }
      IExpr g = parameters[2];
      // with the moments E(Y^(-k/g)) == Gamma(a - k/g)/Gamma(a) of Y ~ GammaDistribution(a, 1):
      // Piecewise({{(Gamma(a)^2*Gamma(a - 3/g) - 3*Gamma(a)*Gamma(a - 1/g)*Gamma(a - 2/g)
      // + 2*Gamma(a - 1/g)^3)/(Gamma(a)*Gamma(a - 2/g) - Gamma(a - 1/g)^2)^(3/2), a*g > 3}},
      // Indeterminate)
      IExpr gamma0 = F.Gamma(a);
      IExpr gamma1 = F.Gamma(F.Subtract(a, F.Power(g, F.CN1)));
      IExpr gamma2 = F.Gamma(F.Subtract(a, F.Times(F.C2, F.Power(g, F.CN1))));
      // CPD-ON
      IExpr gamma3 = F.Gamma(F.Subtract(a, F.Times(F.C3, F.Power(g, F.CN1))));
      return F.Piecewise(F.list(F.list(//
          F.Divide(
              F.Plus(F.Times(F.Sqr(gamma0), gamma3), F.Times(F.CN3, gamma0, gamma1, gamma2),
                  F.Times(F.C2, F.Power(gamma1, F.C3))),
              F.Power(F.Subtract(F.Times(gamma0, gamma2), F.Sqr(gamma1)), F.C3D2)), //
          F.Greater(F.Times(a, g), F.C3))), S.Indeterminate);
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IExpr[] parameters = parameters(dist);
      if (parameters == null) {
        return F.NIL;
      }
      double[] moments = machineMoments(dist);
      if (moments != null) {
        return machineMoment(moments, 1);
      }
      IExpr a = parameters[0];
      IExpr b = parameters[1];
      if (dist.isAST2()) {
        // Piecewise({{b^2/((-2 + a)*(-1 + a)^2), a > 2}}, Indeterminate)
        return F.Piecewise(F.list(F.list(//
            F.Divide(F.Sqr(b), F.Times(F.Plus(F.CN2, a), F.Sqr(F.Plus(F.CN1, a)))), //
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.Greater(a, F.C2))), S.Indeterminate);
      }
      IExpr g = parameters[2];
      // Piecewise({{(b^2*(Gamma(a)*Gamma(a - 2/g) - Gamma(a - 1/g)^2))/Gamma(a)^2, a*g > 2}},
      // Indeterminate)
      IExpr gamma0 = F.Gamma(a);
      IExpr gamma1 = F.Gamma(F.Subtract(a, F.Power(g, F.CN1)));
      IExpr gamma2 = F.Gamma(F.Subtract(a, F.Times(F.C2, F.Power(g, F.CN1))));
      return F.Piecewise(F.list(F.list(//
          F.Divide(F.Times(F.Sqr(b), F.Subtract(F.Times(gamma0, gamma2), F.Sqr(gamma1))),
          // CPD-ON
              F.Sqr(gamma0)), //
          F.Greater(F.Times(a, g), F.C2))), S.Indeterminate);
    }
  }

  /**
   * <code>InverseGaussianDistribution(m, l)</code> - the inverse Gaussian (Wald) distribution with
   * mean <code>m</code> and shape parameter <code>l</code>.
   *
   * <p>
   * See: <a href="https://en.wikipedia.org/wiki/Inverse_Gaussian_distribution">Wikipedia - Inverse
   * Gaussian distribution</a>
   */
  private static final class InverseGaussianDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics, IRandomVariate, ICentralMoment {

    private static final double SQRT2 = Math.sqrt(2.0);

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr n, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      if (dist.isAST2()) {
        // 3 + 15*m/l
        return F.Plus(F.C3, F.Times(F.ZZ(15), F.Divide(dist.arg1(), dist.arg2())));
      }
      return F.NIL;
    }

    /** The density in machine precision, <code>0.0</code> outside of the support. */
    private static double density(double m, double l, double x) {
      if (!(x > 0.0) || Double.isInfinite(x)) {
        return 0.0;
      }
      return Math.sqrt(l / (2.0 * Math.PI * x * x * x))
          * Math.exp(-l * (x - m) * (x - m) / (2.0 * m * m * x));
    }

    /**
     * The distribution function
     * <code>Phi(Sqrt(l/x)*(x/m - 1)) + E^(2*l/m)*Phi(-Sqrt(l/x)*(x/m + 1))</code> in machine
     * precision; the second term is formed from its exponent when <code>E^(2*l/m)</code> overflows.
     */
    private static double distribution(double m, double l, double x) {
      if (!(x > 0.0)) {
        return 0.0;
      }
      if (Double.isInfinite(x)) {
        return 1.0;
      }
      double r = Math.sqrt(l / x);
      double first = 0.5 * DMath.erfc(-r * (x / m - 1.0) / SQRT2);
      double t = r * (x / m + 1.0) / SQRT2;
      double exponent = 2.0 * l / m;
      double second;
      if (exponent < 700.0) {
        second = 0.5 * Math.exp(exponent) * DMath.erfc(t);
      } else {
        // t >= Sqrt(exponent): Erfc(t) == E^(-t^2)/(t*Sqrt(Pi))*(1 - 1/(2*t^2) + 3/(4*t^4) - ...)
        // and exponent - t^2 == -l*(x - m)^2/(2*m^2*x)
        double t2 = t * t;
        double sum = 1.0;
        double term = 1.0;
        for (int k = 1; k <= 12; k++) {
          term *= -(2.0 * k - 1.0) / (2.0 * t2);
          sum += term;
        }
        second = 0.5 * Math.exp(-l * (x - m) * (x - m) / (2.0 * m * m * x))
            / (t * Math.sqrt(Math.PI)) * sum;
      }
      return Math.min(1.0, first + second);
    }

    /** The quantile in machine precision by bisection of the distribution function. */
    private static double quantile(double m, double l, double p) {
      MathUtils.checkRangeInclusive(p, 0, 1);
      if (!(m > 0.0) || !(l > 0.0)) {
        return Double.NaN;
      }
      if (p == 0.0) {
        return 0.0;
      }
      if (p == 1.0) {
        return Double.POSITIVE_INFINITY;
      }
      double lower = 0.0;
      double upper = m;
      while (distribution(m, l, upper) < p) {
        lower = upper;
        upper *= 2.0;
        if (Double.isInfinite(upper)) {
          return upper;
        }
      }
      for (int i = 0; i < 2000; i++) {
        double middle = 0.5 * (lower + upper);
        if (middle <= lower || middle >= upper) {
          break;
        }
        if (distribution(m, l, middle) < p) {
          lower = middle;
        } else {
          upper = middle;
        }
      }
      return 0.5 * (lower + upper);
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr m = dist.arg1();
        IExpr l = dist.arg2();
        if (k.isReal() && ((IReal) k).isNegative() || k.isZero()) {
          return F.C0;
        }
        IExpr value = machineValue(m, l, k, engine, InverseGaussianDistribution::distribution);
        if (value.isPresent()) {
          return value;
        }
        // Piecewise({{(Erfc((Sqrt(l)*(m - #))/(Sqrt(2)*m*Sqrt(#))) +
        // E^((2*l)/m)*Erfc((Sqrt(l)*(m + #))/(Sqrt(2)*m*Sqrt(#))))/2, # > 0}}, 0) &
        IExpr denominator = F.Times(F.CSqrt2, m, F.Sqrt(F.Slot1));
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Times(F.C1D2, F.Plus(
                F.Erfc(F.Divide(F.Times(F.Sqrt(l), F.Subtract(m, F.Slot1)), denominator)),
                F.Times(F.Exp(F.Divide(F.Times(F.C2, l), m)),
                    F.Erfc(F.Divide(F.Times(F.Sqrt(l), F.Plus(m, F.Slot1)), denominator))))),
            F.Greater(F.Slot1, F.C0))), F.C0)), k);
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
      if (dist.isAST2()) {
        if (k.isList()) {
          return ((IAST) k).map(p -> inverseCDF(dist, p, engine), 1);
        }
        if (k.isZero()) {
          return F.C0;
        }
        if (k.isOne()) {
          return F.CInfinity;
        }
        return machineValue(dist.arg1(), dist.arg2(), k, engine,
            InverseGaussianDistribution::quantile);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST3()) {
        // (m*BesselK(1 + t, l/m))/BesselK(t, l/m)
        IExpr m = dist.arg1();
        IExpr t = dist.arg3();
        IExpr z = F.Divide(dist.arg2(), m);
        return F.Times(m, F.BesselK(F.Plus(F.C1, t), z), F.Power(F.BesselK(t, z), F.CN1));
      }
      return dist.isAST2() ? dist.arg1() : F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST2()) {
        return F.And(F.Greater(dist.arg1(), F.C0), F.Greater(dist.arg2(), F.C0));
      }
      return ParameterConditions.of(dist);
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST3()) {
        // the generalized inverse Gaussian distribution
        IExpr m = dist.arg1();
        IExpr l = dist.arg2();
        IExpr t = dist.arg3();
        // Piecewise({{#^(-1 + t)/(2*E^((l*(1 + #^2/m^2))/(2*#))*m^t*BesselK(t, l/m)), # > 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Times(F.Power(F.Slot1, F.Plus(F.CN1, t)),
                F.Power(F.Times(F.C2,
                    F.Exp(F.Times(F.C1D2, l, F.Plus(F.C1, F.Times(F.Sqr(F.Slot1), F.Power(m, F.CN2))),
                        F.Power(F.Slot1, F.CN1))),
                    F.Power(m, t), F.BesselK(t, F.Divide(l, m))), F.CN1)),
            F.Greater(F.Slot1, F.C0))), F.C0)), k);
      }
      if (dist.isAST2()) {
        IExpr m = dist.arg1();
        IExpr l = dist.arg2();
        IExpr value = machineValue(m, l, k, engine, InverseGaussianDistribution::density);
        if (value.isPresent()) {
          return value;
        }
        // Piecewise({{(Sqrt(l/(2*Pi))*Sqrt(#^(-3)))/E^((l*(# - m)^2)/(2*m^2*#)), # > 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Times(F.Sqrt(F.Divide(l, F.C2Pi)), F.Sqrt(F.Power(F.Slot1, F.CN3)),
                F.Exp(F.Negate(F.Divide(F.Times(l, F.Sqr(F.Subtract(F.Slot1, m))),
                    F.Times(F.C2, F.Sqr(m), F.Slot1))))),
            F.Greater(F.Slot1, F.C0))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST2()) {
        double m = dist.arg1().evalfNaN();
        double l = dist.arg2().evalfNaN();
        if (!(m > 0.0) || !(l > 0.0)) {
          return F.NIL;
        }
        // transformation with multiple roots (Michael, Schucany and Haas 1976)
        double[] vector = new double[size];
        for (int i = 0; i < size; i++) {
          double normal = random.nextGaussian();
          double y = normal * normal;
          double my = m * y;
          double x = m + m * my / (2.0 * l) - m / (2.0 * l) * Math.sqrt(4.0 * l * my + my * my);
          vector[i] = random.nextDouble() <= m / (m + x) ? x : m * m / x;
        }
        return new ASTRealVector(vector, false);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST2()) {
        // 3*Sqrt(m/l)
        return F.Times(F.C3, F.Sqrt(F.Divide(dist.arg1(), dist.arg2())));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST3()) {
        // (m^2*(-BesselK(1 + t, l/m)^2 + BesselK(t, l/m)*BesselK(2 + t, l/m)))/BesselK(t, l/m)^2
        IExpr m = dist.arg1();
        IExpr t = dist.arg3();
        IExpr z = F.Divide(dist.arg2(), m);
        return F.Times(F.Sqr(m), F.Power(F.BesselK(t, z), F.CN2),
            F.Plus(F.Negate(F.Sqr(F.BesselK(F.Plus(F.C1, t), z))),
                F.Times(F.BesselK(t, z), F.BesselK(F.Plus(F.C2, t), z))));
      }
      if (dist.isAST2()) {
        // m^3/l
        return F.Divide(F.Power(dist.arg1(), F.C3), dist.arg2());
      }
      return F.NIL;
    }
  }

  /**
   *
   *
   * <pre>
   * LogNormalDistribution(m, s)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a log-normal distribution.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Log-normal_distribution">Wikipedia - Log-normal
   * distribution</a>
   * </ul>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="CDF.md">CDF</a>, <a href="Mean.md">Mean</a>, <a href="Mean.md">Median</a>,
   * <a href="PDF.md">PDF</a>, <a href="Quantile.md">Quantile</a>,
   * <a href="StandardDeviation.md">StandardDeviation</a>, <a href="Variance.md">Variance</a>
   */
  private static final class LogNormalDistribution extends AbstractEvaluator
      // CPD-OFF generated distribution formulas with matching boilerplate
      implements ICDF, IContinuousDistribution, IPDF, IStatistics, IRandomVariate, ICentralMoment {

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        //
        IExpr value = machineValue(n, m, k, engine, //
            (nDouble, mDouble, kDouble) -> //
            new org.hipparchus.distribution.continuous.LogNormalDistribution(nDouble, mDouble) //
                .cumulativeProbability(kDouble));
                // CPD-ON
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ Piecewise({{(1/2)*Erfc((n - Log(#))/(Sqrt(2)*m)), # > 0}}, 0) & $]
            F.Function(
                F.Piecewise(
                    F.list(
                        F.list(F.Times(F.C1D2,
                            F.Erfc(F.Times(F.Power(F.Times(F.CSqrt2, m), F.CN1),
                                F.Subtract(n, F.Log(F.Slot1))))),
                            F.Greater(F.Slot1, F.C0))),
                    F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr n, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr value = machineValue(n, m, k, engine, (nDouble, mDouble, kDouble) -> {
          if (kDouble > 0.0 && kDouble < 1.0 && mDouble > 0.0) {
            // the closed form, so that the median of LogNormalDistribution(0, 1) is 1.
            // exactly rather than the result of a root search; InverseErfc keeps the digits
            // of a small probability in the tails
            return Math.exp(nDouble - mDouble * Math.sqrt(2.0) * DMath.inverseErfc(2.0 * kDouble));
          }
          return new org.hipparchus.distribution.continuous.LogNormalDistribution(nDouble,
              mDouble).inverseCumulativeProbability(kDouble);
        });
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{E^(n - Sqrt(2)*m*InverseErfc(2*#)), 0 < # <
            // 1}, {0, #
            // <= 0}}, Infinity), 0 <= # <= 1)& ) $]
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(
                        F.list(
                            F.list(
                                F.Exp(F.Plus(n,
                                    F.Times(F.CN1, F.CSqrt2, m,
                                        // CPD-OFF generated distribution formulas
                                        F.InverseErfc(F.Times(F.C2, F.Slot1))))),
                                F.Less(F.C0, F.Slot1, F.C1)),
                            F.list(F.C0, F.LessEqual(F.Slot1, F.C0))),
                        F.oo),
                    F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      if (dist.isAST2()) {
      // CPD-ON
        // IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // -3+3*E^(2*b^2)+2*E^(3*b^2)+E^(4*b^2)
        IExpr v1 = F.Sqr(b);
        return F.Plus(F.CN3, F.Times(F.C3, F.Exp(F.Times(F.C2, v1))),
            F.Times(F.C2, F.Exp(F.Times(F.C3, v1))), F.Exp(F.Times(F.C4, v1)));

      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        IExpr m = dist.arg1();
        IExpr s = dist.arg2();
        // (m,s) -> E^(m+s^2/2)
        return F.Power(S.E, F.Plus(m, F.Times(F.C1D2, F.Sqr(s))));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST2()) {
        // (m,s) -> E^(m+s^2/2)
        // CPD-OFF generated distribution formulas with matching boilerplate
        return F.Power(S.E, dist.arg1());
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr n) {
      if (dist.isAST2() && n.isInteger() && !n.isNegative()) {
        // E^(n*m+n^2*s^2/2)
        return F.Exp(F.Plus(F.Times(n, dist.arg1()),
            F.Times(F.C1D2, F.Sqr(n), F.Sqr(dist.arg2()))));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        //
        IExpr value = machineValue(n, m, k, engine, //
            (nDouble, mDouble, kDouble) -> //
            new org.hipparchus.distribution.continuous.LogNormalDistribution(nDouble, mDouble) //
                .density(kDouble));
                // CPD-ON
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ (Piecewise({{1/(E^((-n + Log(#))^2/(2*m^2))*(#*m*Sqrt(2*Pi))), # > 0}}, 0)) & $]
            F.Function(F.Piecewise(F.list(F.list(F.Power(
                F.Times(F.Exp(F.Times(F.Power(F.Times(F.C2, F.Sqr(m)), F.CN1),
                    F.Sqr(F.Plus(F.Negate(n), F.Log(F.Slot1))))), F.Slot1, m, F.Sqrt(F.C2Pi)),
                F.CN1), F.Greater(F.Slot1, F.C0))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      // CPD-OFF generated distribution formulas with matching boilerplate
      if (dist.isAST2()) {
        // see exception handling in RandonmVariate() function
        double mean = dist.arg1().evalfNaN();
        double sigma = dist.arg2().evalfNaN();
        if (Double.isNaN(mean)) {
          return F.NIL;
        }
        if (sigma > 0) {
          RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
          double[] vector = rdg.nextDeviates(
              new org.hipparchus.distribution.continuous.LogNormalDistribution(mean, sigma), size);
              // CPD-ON
          return new ASTRealVector(vector, false);
          // return F.num(Math.exp(new GaussianGenerator(mean, sigma, random).nextValue()));
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST2()) {
        // IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        return
        // [$ Sqrt(-1+E^m^2)*(2+E^m^2) $]
        F.Times(F.Sqrt(F.Plus(F.CN1, F.Exp(F.Sqr(m)))), F.Plus(F.C2, F.Exp(F.Sqr(m)))); // $$;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST2()) {
        IExpr m = dist.arg1();
        IExpr s = dist.arg2();
        // E^(2*m+s^2)*(-1+E^(s^2))
        return F.Times(F.Plus(F.CN1, F.Power(S.E, F.Sqr(s))),
            F.Power(S.E, F.Plus(F.Times(F.C2, m), F.Sqr(s))));
      }
      return F.NIL;
    }

  }

  private static final class MultinormalDistribution extends AbstractEvaluator
      implements IContinuousDistribution, ICDF, ICovariance, IPDF, IStatistics, ICentralMoment,
      IRandomVariate {

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      // No simple closed form for the CDF of a general MultinormalDistribution.
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr covariance(IAST dist, EvalEngine engine) {
      if (dist.isAST1()) {
        return dist.arg1();
      } else if (dist.isAST2()) {
        return dist.arg2();
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      // The kurtosis of a normal distribution is 3.
      // For Multinormal, this returns a vector of component-wise kurtosis values.
      IExpr mu = mean(dist);
      if (mu.isList()) {
        return F.constantArray(F.C3, mu.argSize());
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        IExpr sigmaMatrix = dist.arg2();
        if (isSigmaMatrix(dist, sigmaMatrix, F.C2)) {
          return dist.arg1();
        }
      } else if (dist.isAST1()) {
        // Assume zero mean vector, dimension inferred from Sigma
        IExpr sigmaMatrix = dist.arg1();
        if (isSigmaMatrix(dist, sigmaMatrix, F.C1)) {
          // Sigma is an nxn matrix, so mean is a vector of size n
          return F.constantArray(F.C0, sigmaMatrix.argSize());
        }
      }
      return F.NIL;
    }

    private static boolean isSigmaMatrix(IAST dist, IExpr sigmaMatrix, IInteger position) {
      int[] sigmaDimensions = sigmaMatrix.isMatrix(false);
      if (sigmaDimensions == null || sigmaDimensions[0] != sigmaDimensions[1]
          || sigmaDimensions[0] == 0) {
        // The value `1` at position `2` in `3` is expected to be a symmetric positive definite
        // matrix
        Errors.printMessage(S.MultinormalDistribution, "posdefprm",
            F.List(sigmaMatrix, position, dist));
        return false;
      }
      if (!S.SymmetricMatrixQ.ofQ(EvalEngine.get(), sigmaMatrix)) {
        // The value `1` at position `2` in `3` is expected to be a symmetric positive definite
        // matrix
        Errors.printMessage(S.MultinormalDistribution, "posdefprm",
            F.List(sigmaMatrix, position, dist));
        return false;
      }
      // TODO test symmetric positive definite
      // if (!S.PositiveDefiniteMatrixQ.ofQ(EvalEngine.get(), sigmaMatrix)) {
      // // The value `1` at position `2` in `3` is expected to be a symmetric positive definite
      // // matrix
      // Errors.printMessage(S.MultinormalDistribution, "posdefprm",
      // F.List(sigmaMatrix, position, dist));
      // return false;
      // }

      return true;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr X, EvalEngine engine) {
      IExpr mu = F.NIL;
      IExpr sigma = F.NIL;

      if (dist.isAST1()) {
        sigma = dist.arg1();
        if (sigma.isList()) {
          mu = F.constantArray(F.C0, sigma.argSize());
        }
      } else if (dist.isAST2()) {
        mu = dist.arg1();
        sigma = dist.arg2();
      }
      int[] dims = sigma.isMatrix();
      if (mu.isPresent() && dims != null && dims[0] == dims[1]) {
        // Dimension k
        int k = dims[0]; // Rows of sigma
        IExpr kExpr = F.ZZ(k);

        // PDF = (2*Pi)^(-k/2) * Det(Sigma)^(-1/2) * Exp( -1/2 * (x-mu).Inverse(Sigma).(x-mu) )

        // Pre-factor: ( (2*Pi)^k * Det(Sigma) ) ^ (-1/2)
        IExpr preFactor = F.Power(F.Times(F.Power(F.C2Pi, kExpr), F.Det(sigma)), F.CN1D2);

        // Exponent term: -1/2 * (X - Mu) . Inverse(Sigma) . (X - Mu)
        IExpr diff = F.Subtract(X, mu);
        IExpr invSigma = F.Inverse(sigma);
        IExpr exponent = F.Times(F.CN1D2, F.Dot(LinearAlgebraUtil.dotTogether(EvalEngine.get(),
            diff, invSigma), diff));

        return F.Times(preFactor, F.Exp(exponent));
      }

      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      try {
        double[] meanVector;
        double[][] covMatrix;
        IExpr sigmaExpr;
        IInteger sigmaPosition;

        if (dist.isAST1()) {
          // MultinormalDistribution(Sigma) -> Mu is zeros
          sigmaExpr = dist.arg1();
          sigmaPosition = F.C1;
          covMatrix = sigmaExpr.toDoubleMatrix();
          if (covMatrix == null) {
            return F.NIL;
          }
          int dim = covMatrix.length;
          meanVector = new double[dim]; // Java doubles default to 0.0
        } else if (dist.isAST2()) {
          // MultinormalDistribution(Mu, Sigma)
          IExpr muExpr = dist.arg1();
          sigmaExpr = dist.arg2();
          sigmaPosition = F.C2;
          meanVector = muExpr.toDoubleVector();
          covMatrix = sigmaExpr.toDoubleMatrix();
        } else {
          return F.NIL;
        }

        if (meanVector != null && covMatrix != null && covMatrix.length > 0
            && covMatrix.length == covMatrix[0].length && meanVector.length == covMatrix.length) {
          // the sampler reads only one triangle of Sigma, so an asymmetric or indefinite matrix
          // would be sampled silently
          try {
            new org.hipparchus.linear.CholeskyDecomposition(
                new org.hipparchus.linear.Array2DRowRealMatrix(covMatrix, false));
          } catch (org.hipparchus.exception.MathIllegalArgumentException miae) {
            // The value `1` at position `2` in `3` is expected to be a symmetric positive definite
            // matrix
            Errors.printMessage(S.MultinormalDistribution, "posdefprm",
                F.List(sigmaExpr, sigmaPosition, dist));
            return F.NIL;
          }
          org.hipparchus.distribution.multivariate.MultivariateNormalDistribution mnd =
              new org.hipparchus.distribution.multivariate.MultivariateNormalDistribution(RandomFunctions.hipparchusGenerator(random),
                
                  meanVector, covMatrix);

          IASTAppendable list = F.ListAlloc(size);
          for (int i = 0; i < size; i++) {
            double[] sample = mnd.sample();
            list.append(F.List(sample));
          }
          return list;
        }

      } catch (RuntimeException rex) {
        // Fallback if numerical evaluation fails (e.g., symbolic parameters)
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      // Skewness of multivariate normal distribution is a vector of zeros
      IExpr mu = mean(dist);
      if (mu.isList()) {
        return F.constantArray(F.C0, mu.argSize());
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      // Variance vector contains the diagonal elements of the covariance matrix
      IExpr sigma = F.NIL;
      if (dist.isAST1()) {
        sigma = dist.arg1();
      } else if (dist.isAST2()) {
        sigma = dist.arg2();
      }
      return diagonalOfSquareMatrix(sigma);
    }
  }

  private static final class NakagamiDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IRandomVariate, IStatistics {

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST2()) {
        return F.And(F.Greater(dist.arg1(), F.C0), F.Greater(dist.arg2(), F.C0));
      }
      return F.NIL;
    }

    @Override
    // CPD-OFF generated distribution formulas with matching boilerplate
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr value = machineValue(n, m, k, engine, //
            (nDouble, mDouble, kDouble) -> kDouble <= 0.0 ? 0.0 : //
            new org.hipparchus.distribution.continuous.NakagamiDistribution(nDouble, mDouble) //
                .cumulativeProbability(kDouble));
                // CPD-ON
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ Piecewise({{GammaRegularized(n, 0, (#^2*n)/m), # > 0}}, 0) & $]
            F.Function(F.Piecewise(F.list(
                // CPD-OFF generated distribution formulas with matching boilerplate
                F.list(F.GammaRegularized(n, F.C0, F.Times(F.Power(m, F.CN1), n, F.Sqr(F.Slot1))),
                    F.Greater(F.Slot1, F.C0))),
                F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{Sqrt((m*InverseGammaRegularized(n, 0, #))/n),
            // 0 < # <
            // 1}, {0, # <= 0}}, Infinity), 0 <= # <= 1)& ) $]
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(
                    // CPD-ON
                        F.list(
                            F.list(
                                F.Sqrt(F.Times(m, F.Power(n, F.CN1),
                                    // CPD-OFF generated distribution formulas
                                    F.InverseGammaRegularized(n, F.C0, F.Slot1))),
                                F.Less(F.C0, F.Slot1, F.C1)),
                            F.list(F.C0, F.LessEqual(F.Slot1, F.C0))),
                        F.oo),
                    F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
    // CPD-ON
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // (n,m) -> (Sqrt(m)*Pochhammer(n,1/2))/Sqrt(n)
        return F.Divide(F.Times(F.Sqrt(m), F.Pochhammer(n, F.C1D2)), F.Sqrt(n));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // (n,m) -> Sqrt((m*InverseGammaRegularized(n, 0, 1/2))/n)
        // CPD-OFF generated distribution formulas with matching boilerplate
        return F.Sqrt(F.Times(m, F.Power(n, -1), F.InverseGammaRegularized(n, F.C0, F.C1D2)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr n) {
      if (dist.isAST2() && n.isInteger() && !n.isNegative()) {
        // (w/m)^(n/2)*Gamma(m+n/2)/Gamma(m)
        IExpr half = F.Times(F.C1D2, n);
        return F.Times(F.Power(F.Divide(dist.arg2(), dist.arg1()), half),
            F.Gamma(F.Plus(dist.arg1(), half)), F.Power(F.Gamma(dist.arg1()), F.CN1));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        //
        IExpr value = machineValue(n, m, k, engine, //
            (nDouble, mDouble, kDouble) -> //
            new org.hipparchus.distribution.continuous.NakagamiDistribution(nDouble, mDouble) //
            // CPD-ON
                .density(kDouble));
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ (Piecewise({{(2*#^(-1 + 2*n)*(n/m)^n)/(E^((#^2*n)/m)*Gamma(n)), # > 0}}, 0)) & $]
            F.Function(
                F.Piecewise(F.list(F.list(
                    F.Times(F.C2, F.Power(F.Times(F.Power(m, F.CN1), n), n),
                        F.Power(F.Times(F.Exp(F.Times(F.Power(m, F.CN1), n, F.Sqr(F.Slot1))),
                            F.Gamma(n)), F.CN1),
                        F.Power(F.Slot1, F.Plus(F.CN1, F.Times(F.C2, n)))),
                    // CPD-OFF generated distribution formulas with matching boilerplate
                    F.Greater(F.Slot1, F.C0))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST2()) {
        // the same parameters as the Hipparchus generator: the square of a variate is
        // GammaDistribution(m, w/m)
        double m = dist.arg1().evalfNaN();
        double w = dist.arg2().evalfNaN();
        if (!(m > 0.0 && w > 0.0 && Double.isFinite(m) && Double.isFinite(w))) {
          return F.NIL;
        }
        org.hipparchus.random.NakagamiGenerator generator =
            new org.hipparchus.random.NakagamiGenerator(
                RandomFunctions.hipparchusGenerator(random), m, w);
        double[] vector = new double[size];
        for (int i = 0; i < size; i++) {
          vector[i] = generator.nextVariate();
        }
        return new ASTRealVector(vector, false);
        // CPD-ON
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        // IExpr m = dist.arg2();
        return
        // [$ (Pochhammer(n,1/2)*(1/2 - 2*(n - Pochhammer(n, 1/2)^2)))/(n-Pochhammer(n,
        // 1/2)^2)^(3/2) $]
        F.Times(F.Pochhammer(n, F.C1D2),
            F.Plus(F.C1D2, F.Times(F.CN2, F.Subtract(n, F.Sqr(F.Pochhammer(n, F.C1D2))))),
            F.Power(F.Subtract(n, F.Sqr(F.Pochhammer(n, F.C1D2))), F.QQ(-3L, 2L))); // $$;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST2()) {

        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // m - (m*Pochhammer(n, 1/2)^2)/n
        return F.Subtract(m, F.Divide(F.Times(m, F.Sqr(F.Pochhammer(n, F.C1D2))), n));
      }
      return F.NIL;
    }
  }


  /**
   *
   *
   * <pre>
   * NormalDistribution(m, s)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the normal distribution of mean <code>m</code> and sigma <code>s</code>.
   *
   * </blockquote>
   *
   * <pre>
   * NormalDistribution()
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the standard normal distribution for <code>m = 0</code> and <code>s = 1</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Normal_distribution">Wikipedia - Normal
   * distribution</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * The <a href="https://en.wikipedia.org/wiki/Probability_density">probability density
   * function</a> of the normal distribution is
   *
   * <pre>
   * &gt;&gt; PDF(NormalDistribution(m, s), x)
   * 1/(Sqrt(2)*E^((-m+x)^2/(2*s^2))*Sqrt(Pi)*s)
   * </pre>
   *
   * <p>
   * The <a href="https://en.wikipedia.org/wiki/Cumulative_distribution_function">cumulative
   * distribution function</a> of the standard normal distribution is
   *
   * <pre>
   * &gt;&gt; CDF(NormalDistribution( ), x)
   * 1/2*(2-Erfc(x/Sqrt(2)))
   * </pre>
   *
   * <p>
   * The <a href="https://en.wikipedia.org/wiki/Mean">mean</a> of the normal distribution is
   *
   * <pre>
   * &gt;&gt; Mean(NormalDistribution(m, s))
   * m
   * </pre>
   *
   * <p>
   * The <a href="https://en.wikipedia.org/wiki/Standard_deviation">standard deviation</a> of the
   * normal distribution is
   *
   * <pre>
   * &gt;&gt; StandardDeviation(NormalDistribution(m, s))
   * s
   * </pre>
   *
   * <p>
   * The <a href="https://en.wikipedia.org/wiki/Variance">variance</a> of the normal distribution is
   *
   * <pre>
   * &gt;&gt; Variance(NormalDistribution(m, s))
   * s^2
   * </pre>
   *
   * <p>
   * The <a href=
   * "https://en.wikipedia.org/wiki/Normal_distribution#Generating_values_from_normal_distribution">random
   * variates</a> of a normal distribution can be generated with function <code>RandomVariate</code>
   *
   * <pre>
   * &gt;&gt; RandomVariate(NormalDistribution(2,3), 10^1)
   * {1.14364,6.09674,5.16495,2.39937,-0.52143,-1.46678,3.60142,-0.85405,2.06373,-0.29795}
   * </pre>
   */
  private static final class NormalDistribution extends AbstractEvaluator implements ICentralMoment,
      IContinuousDistribution, IStatistics, IRandomVariate, IPDF, ICDF, IGeneratingFunction {

    @Override
    public @AllowNIL IExpr mgf(IAST dist, IExpr t, EvalEngine engine) {
      if (dist.isAST0()) {
        // E^(t^2/2)
        return F.Exp(F.Divide(F.Sqr(t), F.C2));
      }
      if (dist.isAST2()) {
        IExpr m = dist.arg1();
        IExpr s = dist.arg2();
        // E^(m*t + s^2*t^2/2)
        return F.Exp(F.Plus(F.Times(m, t), F.Divide(F.Times(F.Sqr(s), F.Sqr(t)), F.C2)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr n) {
      int order = n.toIntDefault();
      if (order < 0) {
        return F.NIL;
      }
      IExpr m = F.C0;
      IExpr s = F.C1;
      if (dist.isAST2()) {
        m = dist.arg1();
        s = dist.arg2();
      } else if (!dist.isAST0()) {
        return F.NIL;
      }
      // E[X^n] = Sum(Binomial(n, 2*k)*m^(n - 2*k)*s^(2*k)*(2*k - 1)!!, {k, 0, Floor(n/2)})
      IASTAppendable sum = F.PlusAlloc(order / 2 + 1);
      for (int k = 0; 2 * k <= order; k++) {
        int meanExponent = order - 2 * k;
        // avoid 0^0 for a mean of 0
        IExpr meanPower = meanExponent == 0 ? F.C1 : F.Power(m, F.ZZ(meanExponent));
        IExpr deviationPower = k == 0 ? F.C1 : F.Power(s, F.ZZ(2 * k));
        sum.append(F.Times(F.Binomial(F.ZZ(order), F.ZZ(2 * k)), meanPower, deviationPower,
            F.Factorial2(F.ZZ(2 * k - 1))));
      }
      return sum;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST0()) {
        return S.True;
      }
      if (dist.isAST2()) {
        return F.And(F.Element(dist.arg1(), S.Reals), F.Greater(dist.arg2(), F.C0));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr standardDeviation(IAST dist) {
      if (dist.isAST0()) {
        return F.C1;
      }
      if (dist.isAST2()) {
        return dist.arg2();
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST0()) {
        // Erfc(#/Sqrt(2))/2 &
        return callFunction(F.Function(F.Times(F.C1D2, F.Erfc(F.Times(F.C1DSqrt2, F.Slot1)))), k);
      }
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // Erfc((# - n)/(Sqrt(2)*m))/2 &
        return callFunction(F.Function(F.Times(F.C1D2,
            F.Erfc(F.Times(F.Power(F.Times(F.CSqrt2, m), F.CN1), F.Subtract(F.Slot1, n))))), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST0()) {
        IExpr function =
            // [$ ( (1/2)*Erfc(-(#/Sqrt(2))) & ) $]
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.Function(F.Times(F.C1D2, F.Erfc(F.Times(F.CN1, F.C1DSqrt2, F.Slot1)))); // $$;
        return callFunction(function, k);
      } else if (dist.isAST2()) {
        //
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr value = machineValue(n, m, k, engine, //
            (nDouble, mDouble, kDouble) -> //
            new org.hipparchus.distribution.continuous.NormalDistribution(nDouble, mDouble) //
                .cumulativeProbability(kDouble));
                // CPD-ON
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ ( (1/2)*Erfc((-# + n)/(Sqrt(2)*m)) &) $]
            F.Function(F.Times(F.C1D2, F.Erfc(
                F.Times(F.Power(F.Times(F.CSqrt2, m), F.CN1), F.Plus(F.Negate(F.Slot1), n))))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr n, EvalEngine engine) {
      IExpr b = F.C1;
      if (dist.isAST0() || dist.isAST2()) {
        if (dist.isAST2()) {
          b = dist.arg2();
        }
        // don't use EvenQ, it evals to false in most cases
        // Piecewise({{b^n*Factorial2(-1 + n), Mod(n,2)==0 && n >= 0}}, 0)
        IExpr function = engine.evaluate(F.Times(//
            F.Power(b, n), //
            F.Factorial2(F.Plus(F.CN1, n))));
        return F.Piecewise(
            F.List(F.List(function, F.And(F.Equal(F.Mod(n, F.C2), F.C0), F.GreaterEqual(n, F.C0)))),
            F.C0);
      }
      return F.NIL;
    }

    @Override
    public IAST checkParameters(IAST dist) {
      if (dist.isAST0()) {
        return dist;
      }
      if (dist.isAST2()) {
        // a parameter which isn't a real number gives the default Double.MIN_VALUE > 0
        double v = dist.arg2().toDoubleDefault();
        if (v <= 0.0) {
          // Parameter `1` at position `2` in `3` is expected to be positive.
          return Errors.printMessage(S.NormalDistribution, "posprm",
              F.list(dist.arg2(), F.C2, dist), EvalEngine.get());
        }
        return dist;
      }
      return F.NIL;
    }

    @Override
    public RealDistribution dist() {
      return new org.hipparchus.distribution.continuous.NormalDistribution(0, 1);
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      // 0 or 2 args are allowed
      if (ast.isAST0()) {
        return F.NormalDistribution(F.C0, F.C1);
      }
      if (ast.isAST1()) {
        // `1` called with 1 argument; `2` arguments are expected.
        return Errors.printMessage(ast.topHead(), "argr", F.List(S.NormalDistribution, F.C2),
            engine);
      }
      // quantities of one unit as mean and deviation
      return StatisticsNumericDistributions.quantityDistribution(ast, 1, 2);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST0()) {
        IExpr function =
            // [$ (ConditionalExpression((-Sqrt(2))*InverseErfc(2*#1), 0 <= #1 <= 1) & ) $]
            F.Function(F.ConditionalExpression(
                F.Times(F.CN1, F.CSqrt2, F.InverseErfc(F.Times(F.C2, F.Slot1))),
                // CPD-OFF generated distribution formulas with matching boilerplate
                F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      } else if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // InverseErfc(2*k) keeps the digits of a small probability, which 2*k-1 would lose. A
        // probability outside of [0, 1] is left to the conditional expression below.
        IExpr value = machineValue(n, m, k, engine, //
            (nDouble, mDouble, kDouble) -> {
              if (!(kDouble >= 0.0 && kDouble <= 1.0)) {
                throw new IllegalArgumentException("probability outside of [0, 1]");
              }
              return nDouble - Math.sqrt(2.0) * mDouble * DMath.inverseErfc(2.0 * kDouble);
            });
        if (value.isPresent()) {
        // CPD-ON
          return value;
        }
        IExpr function =
            // [$ ( ConditionalExpression(n - Sqrt(2)*m*InverseErfc(2*#1), 0 <= #1 <= 1) &) $]
            F.Function(F.ConditionalExpression(
                F.Plus(n, F.Times(F.CN1, F.CSqrt2, m, F.InverseErfc(F.Times(F.C2, F.Slot1)))),
                F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      if (dist.isAST0() || dist.isAST2()) {
        return F.C3;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST0()) {
        return F.C0;
      }
      if (dist.isAST2()) {
        return dist.arg1();
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST0()) {
        return F.C0;
      }
      if (dist.isAST2()) {
        return dist.arg1();
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST0()) {
        IExpr function =
            // [$ ( 1/(E^(#^2/2)*Sqrt(2*Pi)) & ) $]
            F.Function(
                // CPD-OFF generated distribution formulas with matching boilerplate
                F.Power(F.Times(F.Exp(F.Times(F.C1D2, F.Sqr(F.Slot1))), F.Sqrt(F.C2Pi)), F.CN1)); // $$;
        return callFunction(function, k);
      } else if (dist.isAST2()) {
        //
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr value = machineValue(n, m, k, engine, //
            (nDouble, mDouble, kDouble) -> //
            new org.hipparchus.distribution.continuous.NormalDistribution(nDouble, mDouble) //
                .density(kDouble));
                // CPD-ON
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ ( 1/(E^((# - n)^2/(2*m^2))*(m*Sqrt(2*Pi))) & ) $]
            F.Function(F.Power(F.Times(F.Exp(F.Times(F.Power(F.Times(F.C2, F.Sqr(m)), F.CN1),
                F.Sqr(F.Plus(F.Negate(n), F.Slot1)))), m, F.Sqrt(F.C2Pi)), F.CN1)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST0()) {
        return F.num(random.nextGaussian());
      }
      // CPD-OFF generated distribution formulas with matching boilerplate
      if (dist.isAST2()) {
        // see exception handling in RandonmVariate() function
        double mean = dist.arg1().evalfNaN();
        double sigma = dist.arg2().evalfNaN();
        if (Double.isNaN(mean)) {
          return F.NIL;
        }
        if (sigma > 0) {
          // double mean = dist.arg1().evalDouble();
          // double sigma = dist.arg2().evalDouble();
          // return F.num(new GaussianGenerator(mean, sigma, random).nextValue());
          // CPD-ON
          RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
          double[] vector = rdg.nextDeviates(
              new org.hipparchus.distribution.continuous.NormalDistribution(mean, sigma), size);
          return new ASTRealVector(vector, false);
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST0()) {
        return F.C0;
      }
      if (dist.isAST2()) {
        return F.C0;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST0()) {
        return F.C1;
      }
      if (dist.isAST2()) {
        return F.Sqr(dist.arg2());
      }
      return F.NIL;
    }
  }


  private static final class ParetoDistribution extends AbstractEvaluator
      implements IContinuousDistribution, IStatistics, IPDF, ICDF, IRandomVariate {

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      // by inversion of the distribution function: k*(1-u)^(-1/a), and for the forms with a
      // location m and a shape g: m + k*((1-u)^(-1/a) - 1)^g
      int n = dist.argSize();
      if (n < 2 || n > 4) {
        return F.NIL;
      }
      double k = dist.arg1().evalfNaN();
      double a = dist.arg2().evalfNaN();
      double g = n == 4 ? dist.arg3().evalfNaN() : 1.0;
      double m = n >= 3 ? dist.get(n).evalfNaN() : 0.0;
      if (!(k > 0.0) || !(a > 0.0) || !(g > 0.0) || Double.isNaN(m)) {
        return F.NIL;
      }
      double[] vector = new double[size];
      for (int i = 0; i < size; i++) {
        double tail = Math.pow(1.0 - random.nextDouble(), -1.0 / a);
        vector[i] = n == 2 ? k * tail : m + k * Math.pow(tail - 1.0, g);
      }
      return new ASTRealVector(vector, false);
    }

    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // Piecewise({{a^b*#^(-b), # >= a}}, 1) &
        // the expanded form (instead of (a/#)^b) lets PDF/SurvivalFunction cancel to a/# in
        // HazardFunction
        return callFunction(F.Function(
            F.Piecewise(F.list(F.list(F.Times(F.Power(a, b), F.Power(F.Slot1, F.Negate(b))),
                F.GreaterEqual(F.Slot1, a))), F.C1)),
            k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
      if (dist.isAST2()) {
        //
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();

        IExpr function =
            // [$ Piecewise({{1-(k/#)^a, #>=k}}, 0) & $]
            F.Function(F.Piecewise(
                // CPD-OFF generated distribution formulas with matching boilerplate
                F.list(F.list(F.Subtract(F.C1, F.Power(F.Times(k, F.Power(F.Slot1, F.CN1)), a)),
                    F.GreaterEqual(F.Slot1, k))),
                F.C0)); // $$;
        return callFunction(function, x);
      } else if (dist.isAST3()) {
        //
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();
        IExpr m = dist.arg3();
        IExpr function =
            // [$ Piecewise({{1-(1+(-m+#)/k)^(-a),#>=m}},0) & $]
            F.Function(F.Piecewise(F.list(F.list(F.Subtract(F.C1,
            // CPD-ON
                F.Power(F.Plus(F.C1, F.Times(F.Power(k, F.CN1), F.Plus(F.Negate(m), F.Slot1))),
                    // CPD-OFF generated distribution formulas with matching boilerplate
                    F.Negate(a))),
                F.GreaterEqual(F.Slot1, m))), F.C0)); // $$;
        return callFunction(function, x);
      } else if (dist.argSize() == 4) {
        //
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();
        IExpr g = dist.arg3();
        IExpr m = dist.arg4();
        IExpr function =
            // [$ Piecewise({{1-(1+((-m+#)/k)^(1/g))^(-a), #>=m}}, 0) & $]
            F.Function(
                F.Piecewise(
                    F.list(
                        F.list(
                            F.Subtract(F.C1,
                            // CPD-ON
                                F.Power(
                                    F.Plus(F.C1,
                                        F.Power(F.Times(F.Power(k, F.CN1),
                                            F.Plus(F.Negate(m), F.Slot1)), F.Power(g, F.CN1))),
                                    F.Negate(a))),
                            F.GreaterEqual(F.Slot1, m))),
                    F.C0)); // $$;
        return callFunction(function, x);
      }
      return F.NIL;
    }

    @Override
    public IAST checkParameters(IAST dist) {
      if (dist.isAST2()) {
        return dist;
      }
      if (dist.isAST3()) {
        return dist;
      }
      if (dist.argSize() == 4) {
        return dist;
      }
      return F.NIL;
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      // 2 up to 4 args are allowed
      // quantities of one unit as minimum and location
      return ast.argSize() == 2 ? StatisticsNumericDistributions.quantityDistribution(ast, 1)
          : StatisticsNumericDistributions.quantityDistribution(ast, 1, ast.argSize());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr x, EvalEngine engine) {
      if (dist.isAST2()) {
        //
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();

        IExpr function =
            // [$ ConditionalExpression(Piecewise({{k/(1-#)^a^(-1), #<1}}, Infinity), 0 <=#<=1) & $]
            F.Function(F.ConditionalExpression(F.Piecewise(F.list(F.list(
                F.Times(k, F.Power(F.Power(F.Subtract(F.C1, F.Slot1), F.Power(a, F.CN1)), F.CN1)),
                F.Less(F.Slot1, F.C1))), F.oo), F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, x);
      } else if (dist.isAST3()) {
        //
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();
        IExpr m = dist.arg3();
        IExpr function =
            // [$ ConditionalExpression(Piecewise({{m + k*(-1 + (1 -#)^(-a^(-1))), 0 <#< 1}, {m,
            // #<=0}}, Infinity), 0 <=#<= 1) & $]
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(
                        F.list(
                            F.list(
                                F.Plus(m,
                                    F.Times(k,
                                        F.Plus(F.CN1,
                                            F.Power(F.Subtract(F.C1, F.Slot1),
                                                // CPD-OFF generated distribution formulas
                                                F.Negate(F.Power(a, F.CN1)))))),
                                F.Less(F.C0, F.Slot1, F.C1)),
                            F.list(m, F.LessEqual(F.Slot1, F.C0))),
                        F.oo),
                    F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, x);
      } else if (dist.argSize() == 4) {
      // CPD-ON
        //
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();
        IExpr g = dist.arg3();
        IExpr m = dist.arg4();
        IExpr function =
            // [$ ConditionalExpression[Piecewise[{{m + k*(-1 + (1 - #)^(-a^(-1)))^g, 0<#< 1},
            // {m, #<=0}}, Infinity], 0 <=#<= 1] & $]
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(
                        F.list(
                            F.list(
                                F.Plus(m,
                                    F.Times(k,
                                        F.Power(F.Plus(F.CN1,
                                            F.Power(F.Subtract(F.C1, F.Slot1),
                                                F.Negate(F.Power(a, F.CN1)))),
                                            // CPD-OFF generated distribution formulas
                                            g))),
                                F.Less(F.C0, F.Slot1, F.C1)),
                            F.list(m, F.LessEqual(F.Slot1, F.C0))),
                        F.oo),
                    F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, x);
      }
      // CPD-ON
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();
        //
        IExpr function =
            // [$ Piecewise({{(k*a)/(-1 + a), a > 1}}, Indeterminate) $]
            F.Piecewise(
                F.list(F.list(F.Times(F.Power(F.Plus(F.CN1, a), F.CN1), a, k), F.Greater(a, F.C1))),
                F.Indeterminate); // $$;
        //
        return function;
      } else if (dist.isAST3()) {
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();
        IExpr m = dist.arg3();
        //
        IExpr function =
            // [$ Piecewise({{k/(-1 + a) + m, a > 1}}, Indeterminate) $]
            F.Piecewise(F.list(F.list(F.Plus(F.Times(F.Power(F.Plus(F.CN1, a), F.CN1), k), m),
                F.Greater(a, F.C1))), F.Indeterminate); // $$;
        //
        return function;
      } else if (dist.argSize() == 4) {
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();
        IExpr g = dist.arg3();
        IExpr m = dist.arg4();
        //
        IExpr function =
            // [$ Piecewise({{m + (k*Gamma(a - g)*Gamma(1 + g))/Gamma(a), a > g}}, Indeterminate) $]
            F.Piecewise(
                F.list(F.list(F.Plus(m, F.Times(k, F.Power(F.Gamma(a), F.CN1),
                    F.Gamma(F.Subtract(a, g)), F.Gamma(F.Plus(F.C1, g)))), F.Greater(a, g))),
                F.Indeterminate); // $$;
        //
        return function;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr order) {
      if (dist.isAST2() && order.toIntDefault() >= 2) {
        // Piecewise({{a*k^n/(a-n), n < a}}, Infinity)
        final IExpr a = dist.arg2();
        return F.Piecewise(F.list(F.list(
            F.Times(a, F.Power(dist.arg1(), order), F.Power(F.Subtract(a, order), F.CN1)),
            F.Less(order, a))), F.CInfinity);
      }
      final int n = order.toIntDefault();
      if (dist.isAST3() && n >= 2 && n <= 32) {
        return StandardizedMoments.paretoMoment(dist, n);
      }
      return IStatistics.super.moment(dist, order);
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST2()) {
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();
        //
        IExpr function =
            // [$ 2^(1/a)*k $]
            F.Times(F.Power(F.C2, F.Power(a, F.CN1)), k); // $$;
        //
        return function;
      } else if (dist.isAST3()) {
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();
        IExpr m = dist.arg3();
        //
        IExpr function =
            // [$ (-1 + 2^(1/a))*k + m $]
            F.Plus(F.Times(F.Plus(F.CN1, F.Power(F.C2, F.Power(a, F.CN1))), k), m); // $$;
        //
        return function;
      } else if (dist.argSize() == 4) {
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();
        IExpr g = dist.arg3();
        IExpr m = dist.arg4();
        //
        IExpr function =
            // [$ (-1 + 2^(1/a))^g*k + m $]
            F.Plus(F.Times(F.Power(F.Plus(F.CN1, F.Power(F.C2, F.Power(a, F.CN1))), g), k), m); // $$;
        //
        return function;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr x, EvalEngine engine) {
      if (dist.isAST2()) {
        //
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();

        IExpr function =
            // [$ Piecewise({{a*k^a*#^(-1 - a), # >= k}}, 0) & $]
            F.Function(F.Piecewise(
                // CPD-OFF generated distribution formulas with matching boilerplate
                F.list(F.list(F.Times(a, F.Power(k, a), F.Power(F.Slot1, F.Subtract(F.CN1, a))),
                    F.GreaterEqual(F.Slot1, k))),
                F.C0)); // $$;
        return callFunction(function, x);
      } else if (dist.isAST3()) {
        //
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();
        IExpr m = dist.arg3();
        IExpr function =
            // [$ Piecewise({{(a*((k-m+#)/k)^(-1-a))/k, #>=m}}, 0) & $]
            F.Function(F.Piecewise(F.list(F.list(F.Times(a, F.Power(k, F.CN1), F.Power(
                F.Times(F.Power(k, F.CN1), F.Plus(k, F.Negate(m), F.Slot1)), F.Subtract(F.CN1, a))),
                F.GreaterEqual(F.Slot1, m))), F.C0)); // $$;
        return callFunction(function, x);
      } else if (dist.argSize() == 4) {
        //
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();
        IExpr g = dist.arg3();
        IExpr m = dist.arg4();
        IExpr function =
            // [$ Piecewise({{(a*(-m+#)^(-1+1/g)*(1+(k/(-m+#))^(-g^(-1)))^(-1-a))/(k^g^(-1)*g),
            // #>=m}}, 0) & $]
            F.Function(
                F.Piecewise(
                    F.list(
                        F.list(
                        // CPD-ON
                            F.Times(
                                a, F.Power(F.Times(F.Power(k, F.Power(g, F.CN1)),
                                    g), F.CN1),
                                F.Power(F.Plus(F
                                    .Negate(m), F.Slot1), F.Plus(F.CN1,
                                        F.Power(g, F.CN1))),
                                F.Power(F.Plus(F.C1,
                                    F.Power(
                                        F.Times(k, F.Power(F.Plus(F.Negate(m), F.Slot1), F.CN1)),
                                        F.Negate(F.Power(g, F.CN1)))),
                                    F.Subtract(F.CN1, a))),
                            F.GreaterEqual(F.Slot1, m))),
                    F.C0)); // $$;
        return callFunction(function, x);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {//
      if (dist.isAST2() || dist.isAST3()) {
        // IExpr k = dist.arg1();
        IExpr a = dist.arg2();

        IExpr function =
            // [$ Piecewise({{(2*Sqrt[(-2 + a)/a]*(1 + a))/(-3 + a), a > 3}}, Indeterminate) $]
            F.Piecewise(F.list(F.list(
                F.Times(F.C2, F.Power(F.Plus(F.CN3, a), F.CN1),
                    F.Sqrt(F.Times(F.Power(a, F.CN1), F.Plus(F.CN2, a))), F.Plus(F.C1, a)),
                F.Greater(a, F.C3))), F.Indeterminate); // $$;
        return function;
      } else if (dist.argSize() == 4) {
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();
        IExpr g = dist.arg3();
        // IExpr m = dist.arg4();
        //
        IExpr function =
            // [$ Piecewise({{(k^3*(2*Gamma(a - g)^3*Gamma(1 + g)^3 - 3*Gamma(a)*Gamma(a -
            // 2*g)*Gamma(a - g)*Gamma(1 + g)*Gamma(1 + 2*g) + Gamma(a)^2*Gamma(a - 3*g)*Gamma(1 +
            // 3*g)))/(k^2*((-Gamma(a - g)^2)*Gamma(1 + g)^2+Gamma(a)*Gamma(a - 2*g)*Gamma(1 +
            // 2*g)))^(3/2), a > 3*g}}, Indeterminate) $]
            F.Piecewise(
                F.list(F.list(
                    F.Times(
                        F.Power(k, F.C3), F
                            .Power(
                                // CPD-OFF generated distribution formulas with matching boilerplate
                                F.Times(F.Sqr(k),
                                    F.Plus(
                                        F.Times(F.CN1, F.Sqr(F.Gamma(F.Subtract(a, g))),
                                            F.Sqr(F.Gamma(F.Plus(F.C1, g)))),
                                        F.Times(F.Gamma(a), F.Gamma(F.Plus(a, F.Times(F.CN2, g))),
                                            F.Gamma(F.Plus(F.C1, F.Times(F.C2, g)))))),
                                F.QQ(-3L, 2L)),
                                // CPD-ON
                        F.Plus(
                            F.Times(F.C2, F.Power(F.Gamma(F.Subtract(a, g)), F.C3),
                                F.Power(F.Gamma(F.Plus(F.C1, g)), F.C3)),
                            F.Times(F.CN3, F.Gamma(a), F.Gamma(F.Plus(a, F.Times(F.CN2, g))),
                                F.Gamma(F.Subtract(a, g)), F.Gamma(F.Plus(F.C1, g)),
                                F.Gamma(F.Plus(F.C1, F.Times(F.C2, g)))),
                            F.Times(F.Sqr(F.Gamma(a)), F.Gamma(F.Plus(a, F.Times(F.CN3, g))),
                                F.Gamma(F.Plus(F.C1, F.Times(F.C3, g)))))),
                    F.Greater(a, F.Times(F.C3, g)))),
                F.Indeterminate); // $$;
        //
        return function;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST2() || dist.isAST3()) {
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();
        //
        IExpr function =
            // [$ Piecewise({{(a*k^2)/((-2 + a)*(-1 + a)^2), a > 2}}, Indeterminate) $]
            F.Piecewise(F.list(
                F.list(F.Times(F.Power(F.Times(F.Plus(F.CN2, a), F.Sqr(F.Plus(F.CN1, a))), F.CN1),
                    a, F.Sqr(k)), F.Greater(a, F.C2))),
                F.Indeterminate); // $$;
        return function;
      } else if (dist.argSize() == 4) {
        IExpr k = dist.arg1();
        IExpr a = dist.arg2();
        IExpr g = dist.arg3();
        //
        IExpr function =
            // [$ Piecewise({{(k^2*((-Gamma(a - g)^2)*Gamma(1 + g)^2 + Gamma(a)*Gamma(a - 2*g)*
            // Gamma(1 + 2*g)))/Gamma(a)^2, a > 2*g}}, Indeterminate) $]
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.Piecewise(F.list(F.list(F.Times(F.Sqr(k), F.Power(F.Gamma(a), F.CN2), F.Plus(
                F.Times(F.CN1, F.Sqr(F.Gamma(F.Subtract(a, g))), F.Sqr(F.Gamma(F.Plus(F.C1, g)))),
                F.Times(F.Gamma(a), F.Gamma(F.Plus(a, F.Times(F.CN2, g))),
                    F.Gamma(F.Plus(F.C1, F.Times(F.C2, g)))))),
                F.Greater(a, F.Times(F.C2, g)))), F.Indeterminate); // $$;
        return function;
      }
      // CPD-ON
      return F.NIL;
    }


  }


  private static final class StudentTDistribution extends AbstractEvaluator implements ICDF,
      IContinuousDistribution, IPDF, IStatistics, IRandomVariate, IGeneratingFunction {

    @Override
    public @AllowNIL IExpr cf(IAST dist, IExpr t, EvalEngine engine) {
      // the moment generating function of the student t distribution does not exist
      if (dist.isAST1()) {
        IExpr v = dist.arg1();
        return studentTCharacteristic(v, F.Abs(t));
      }
      if (dist.isAST3()) {
        IExpr m = dist.arg1();
        IExpr s = dist.arg2();
        IExpr v = dist.arg3();
        return F.Times(F.Exp(F.Times(F.CI, m, t)), studentTCharacteristic(v, F.Abs(F.Times(s, t))));
      }
      return F.NIL;
    }

    /**
     * <code>(Sqrt(v)*a)^(v/2) * BesselK(v/2, Sqrt(v)*a) / (Gamma(v/2) * 2^(v/2-1))</code> with
     * <code>a == Abs(t)</code>.
     */
    private static IExpr studentTCharacteristic(IExpr v, IExpr absT) {
      IExpr halfV = F.Divide(v, F.C2);
      IExpr sqrtVAbsT = F.Times(F.Sqrt(v), absT);
      return F.Times(F.Power(sqrtVAbsT, halfV), F.BesselK(halfV, sqrtVAbsT),
          F.Power(F.C2, F.Subtract(F.C1, halfV)), F.Power(F.Gamma(halfV), F.CN1));
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST1()) {
        return F.Greater(dist.arg1(), F.C0);
      }
      if (dist.isAST3()) {
        return F.And(F.Element(dist.arg1(), S.Reals), F.Greater(dist.arg2(), F.C0),
            F.Greater(dist.arg3(), F.C0));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        IExpr value = machineValue(n, k, engine, (nDouble, kDouble) -> //
        new org.hipparchus.distribution.continuous.TDistribution(nDouble) //
            .cumulativeProbability(kDouble));
        if (value.isPresent()) {
          return value;
        }
        //
        IExpr function =
            // [$ Piecewise({{(1/2)*BetaRegularized(n/(#^2 + n), n/2, 1/2), # <= 0}}, (1/2)*(1 +
            // BetaRegularized(#^2/(#^2 + n), 1/2, n/2))) & $]
            F.Function(F.Piecewise(
                F.list(F.list(F.Times(F.C1D2,
                    F.BetaRegularized(F.Times(n, F.Power(F.Plus(F.Sqr(F.Slot1), n), F.CN1)),
                        F.Times(F.C1D2, n), F.C1D2)),
                    F.LessEqual(F.Slot1, F.C0))),
                F.Times(F.C1D2,
                    F.Plus(F.C1,
                        F.BetaRegularized(
                            F.Times(F.Power(F.Plus(F.Sqr(F.Slot1), n), F.CN1), F.Sqr(F.Slot1)),
                            // CPD-OFF generated distribution formulas with matching boilerplate
                            F.C1D2, F.Times(F.C1D2, n)))))); // $$;
        return callFunction(function, k);
      } else if (dist.isAST3()) {
        IExpr m = dist.arg1();
        IExpr s = dist.arg2();
        IExpr v = dist.arg3();
        if (!engine.isArbitraryMode() && //
            (m.isNumericArgument(true) || s.isNumericArgument(true) || v.isNumericArgument(true)
                || k.isNumericArgument(true))) {
          double vDouble = v.evalfNaN();
          // CPD-ON
          double kDouble = k.evalfNaN();
          double mDouble = m.evalfNaN();
          double sDouble = s.evalfNaN();
          if (!Double.isNaN(vDouble) && !Double.isNaN(kDouble) && !Double.isNaN(mDouble)
              && !Double.isNaN(sDouble)) {
            try {
              return F.num(new org.hipparchus.distribution.continuous.TDistribution(vDouble) //
                  .cumulativeProbability((kDouble - mDouble) / sDouble));
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
            }
          }
        }
        IExpr z = F.Times(F.Subtract(F.Slot1, m), F.Power(s, F.CN1));
        IExpr zSq = F.Sqr(z);
        IExpr frac1 = F.Times(v, F.Power(F.Plus(zSq, v), F.CN1));
        IExpr frac2 = F.Times(zSq, F.Power(F.Plus(zSq, v), F.CN1));

        IExpr function = F.Function(F.Piecewise(
            F.list(F.list(F.Times(F.C1D2, F.BetaRegularized(frac1, F.Times(F.C1D2, v), F.C1D2)),
                F.LessEqual(z, F.C0))),
            F.Times(F.C1D2, F.Plus(F.C1, F.BetaRegularized(frac2, F.C1D2, F.Times(F.C1D2, v))))));
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // 1 or 3 args
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{(-Sqrt(n))*Sqrt(-1 +
            // 1/InverseBetaRegularized(2*#,
            // n/2, 1/2)), 0 < # < 1/2}, {0, # == 1/2}, {Sqrt(n)*Sqrt(-1 +
            // 1/InverseBetaRegularized(2*(1 -
            // #), n/2, 1/2)), 1/2 < # < 1}, {-Infinity, # <= 0}}, Infinity), 0 <= # <= 1)& ) $]
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(F.List(
                        F.list(
                            F.Times(F.CN1, F.Sqrt(n),
                                F.Sqrt(
                                    F.Plus(F.CN1,
                                        F.Power(
                                            F.InverseBetaRegularized(F.Times(F.C2, F.Slot1),
                                                F.Times(F.C1D2, n), F.C1D2),
                                            F.CN1)))),
                            F.Less(F.C0, F.Slot1, F.C1D2)),
                        F.list(F.C0, F.Equal(F.Slot1, F.C1D2)),
                        F.list(
                            F.Times(F.Sqrt(n),
                                F.Sqrt(F.Plus(F.CN1,
                                    F.Power(F.InverseBetaRegularized(
                                        F.Times(F.C2, F.Subtract(F.C1, F.Slot1)),
                                        // CPD-OFF generated distribution formulas
                                        F.Times(F.C1D2, n), F.C1D2), F.CN1)))),
                            F.Less(F.C1D2, F.Slot1, F.C1)),
                        F.list(F.Negate(F.oo), F.LessEqual(F.Slot1, F.C0))), F.oo),
                    F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      } else if (dist.isAST3()) {
      // CPD-ON
        IExpr m = dist.arg1();
        IExpr s = dist.arg2();
        IExpr v = dist.arg3();
        IExpr function =
            F.Function(F.ConditionalExpression(
                F.Piecewise(F.List(
                    F.list(F.Plus(m,
                        F.Times(F.CN1, s, F.Sqrt(v), F.Sqrt(F.Plus(F.CN1,
                            F.Power(F.InverseBetaRegularized(F.Times(F.C2, F.Slot1),
                                F.Times(F.C1D2, v), F.C1D2), F.CN1))))),
                        F.Less(F.C0, F.Slot1, F.C1D2)),
                    F.list(m, F.Equal(F.Slot1,
                        F.C1D2)),
                    F.list(
                        F.Plus(m,
                            F.Times(s, F.Sqrt(v),
                                F.Sqrt(F.Plus(F.CN1,
                                    F.Power(F.InverseBetaRegularized(
                                        F.Times(F.C2, F.Subtract(F.C1, F.Slot1)),
                                        // CPD-OFF generated distribution formulas
                                        F.Times(F.C1D2, v), F.C1D2), F.CN1))))),
                        F.Less(F.C1D2, F.Slot1, F.C1)),
                    F.list(F.Negate(F.oo), F.LessEqual(F.Slot1, F.C0))), F.oo),
                F.LessEqual(F.C0, F.Slot1, F.C1)));
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST1()) {
      // CPD-ON
        IExpr arg1 = dist.arg1();
        if (EvalEngine.get().isDoubleMode() || arg1.isNumericArgument(true)) {
          double arg1Double = arg1.evalfNaN();
          if (!Double.isNaN(arg1Double)) {
            return F.num(new org.hipparchus.distribution.continuous.TDistribution(arg1Double)
                .getNumericalMean());
          }
        }
        // (v) -> Piecewise({{0, v > 1}}, Indeterminate)
        return F.Piecewise(F.list(F.list(F.C0, F.Greater(dist.arg1(), F.C1))), S.Indeterminate);
      }
      if (dist.isAST3()) {
        // (m,s,v) -> Piecewise({{m, v > 1}}, Indeterminate)
        return F.Piecewise(F.list(F.list(dist.arg1(), F.Greater(dist.arg3(), F.C1))),
            S.Indeterminate);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST1()) {
        return F.C0;
      }
      if (dist.isAST3()) {
        // (m,s,v) -> m
        return dist.arg1();
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        //
        IExpr value = machineValue(n, k, engine, (nDouble, kDouble) -> //
        new org.hipparchus.distribution.continuous.TDistribution(nDouble) //
            .density(kDouble));
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ (n/(#^2 + n))^((1 + n)/2)/(Sqrt(n)*Beta(n/2, 1/2)) & $]
            F.Function(F.Times(
                F.Power(F.Times(n, F.Power(F.Plus(F.Sqr(F.Slot1), n), F.CN1)),
                    F.Times(F.C1D2, F.Plus(F.C1, n))),
                // CPD-OFF generated distribution formulas with matching boilerplate
                F.Power(F.Times(F.Sqrt(n), F.Beta(F.Times(F.C1D2, n), F.C1D2)), F.CN1))); // $$;
        return callFunction(function, k);
      } else if (dist.isAST3()) {
        IExpr m = dist.arg1();
        IExpr s = dist.arg2();
        IExpr v = dist.arg3();
        if (!engine.isArbitraryMode() && //
            (m.isNumericArgument(true) || s.isNumericArgument(true) || v.isNumericArgument(true)
                || k.isNumericArgument(true))) {
          double sDouble = s.evalfNaN();
          // CPD-ON
          double vDouble = v.evalfNaN();
          double kDouble = k.evalfNaN();
          double mDouble = m.evalfNaN();
          if (!Double.isNaN(sDouble) && !Double.isNaN(vDouble) && !Double.isNaN(kDouble)
              && !Double.isNaN(mDouble)) {
            try {
              return F.num((1.0 / sDouble)
                  * new org.hipparchus.distribution.continuous.TDistribution(vDouble) //
                      .density((kDouble - mDouble) / sDouble));
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
            }
          }
        }
        IExpr z = F.Times(F.Subtract(F.Slot1, m), F.Power(s, F.CN1));
        IExpr function = F.Function(F.Times(F.Power(s, F.CN1),
            F.Power(F.Times(v, F.Power(F.Plus(F.Sqr(z), v), F.CN1)),
                F.Times(F.C1D2, F.Plus(F.C1, v))),
            F.Power(F.Times(F.Sqrt(v), F.Beta(F.Times(F.C1D2, v), F.C1D2)), F.CN1)));
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST1()) {
        double n = dist.arg1().evalfNaN();
        if (Double.isNaN(n)) {
          return F.NIL;
        }
        RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
        double[] vector =
            rdg.nextDeviates(new org.hipparchus.distribution.continuous.TDistribution(n), size);
        return new ASTRealVector(vector, false);
      } else if (dist.isAST3()) {
        double m = dist.arg1().evalfNaN();
        double s = dist.arg2().evalfNaN();
        double v = dist.arg3().evalfNaN();
        if (Double.isNaN(m) || Double.isNaN(s) || Double.isNaN(v)) {
          return F.NIL;
        }
        RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
        double[] vector =
            rdg.nextDeviates(new org.hipparchus.distribution.continuous.TDistribution(v), size);
        for (int i = 0; i < vector.length; i++) {
          vector[i] = m + s * vector[i];
        }
        return new ASTRealVector(vector, false);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        return F.Piecewise(F.list(F.list(F.C0, F.Greater(n, F.C3))), S.Indeterminate);
      } else if (dist.isAST3()) {
        IExpr v = dist.arg3();
        return F.Piecewise(F.list(F.list(F.C0, F.Greater(v, F.C3))), S.Indeterminate);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        if (EvalEngine.get().isDoubleMode() || n.isNumericArgument(true)) {
          double nDouble = n.evalfNaN();
          if (nDouble <= 2.0) {
            return S.Indeterminate;
          }
          if (!Double.isNaN(nDouble)) {
            return F.num(new org.hipparchus.distribution.continuous.TDistribution(nDouble)
                .getNumericalVariance());
          }
        }
        return F.Piecewise(F.list(F.list(F.Divide(n, F.Plus(F.CN2, n)), F.Greater(n, F.C2))),
            S.Indeterminate);
      } else if (dist.isAST3()) {
        IExpr s = dist.arg2();
        IExpr v = dist.arg3();
        if (EvalEngine.get().isDoubleMode()
            || (s.isNumericArgument(true) && v.isNumericArgument(true))) {
          double sDouble = s.evalfNaN();
          double vDouble = v.evalfNaN();
          if (vDouble <= 2.0) {
            return S.Indeterminate;
          }
          if (!Double.isNaN(sDouble) && !Double.isNaN(vDouble)) {
            return F.num(sDouble * sDouble
                * new org.hipparchus.distribution.continuous.TDistribution(vDouble)
                    .getNumericalVariance());
          }
        }
        return F.Piecewise(
            F.list(F.list(F.Times(F.Sqr(s), F.Divide(v, F.Plus(F.CN2, v))), F.Greater(v, F.C2))),
            S.Indeterminate);
      }
      return F.NIL;
    }
  }


  /**
   *
   *
   * <pre>
   * <code>UniformDistribution({min, max})
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a uniform distribution.
   *
   * </blockquote>
   *
   * <pre>
   * <code>UniformDistribution( )
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a uniform distribution with <code>min = 0</code> and <code>max = 1</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Uniform_distribution_(continuous)">Wikipedia -
   * Uniform distribution (continous)1</a>
   * </ul>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="CDF.md">CDF</a>, <a href="Mean.md">Mean</a>, <a href="Mean.md">Median</a>,
   * <a href="PDF.md">PDF</a>, <a href="Quantile.md">Quantile</a>,
   * <a href="StandardDeviation.md">StandardDeviation</a>, <a href="Variance.md">Variance</a>
   */
  private static final class UniformDistribution extends AbstractEvaluator implements
      IContinuousDistribution, IStatistics, ICDF, IPDF, IRandomVariate, IGeneratingFunction {
    /** The largest dimension of a unit cube which is written as a list of intervals. */
    private static final int MAX_CUBE_DIMENSION = 10_000;

    /** A lower bound which isn't less than its upper bound gives no distribution. */
    @Override
    public IAST checkParameters(IAST dist) {
      if (box(dist) == null && minmax(dist) == null && dist.argSize() == 1
          && dist.arg1().isList() && (isBoxForm((IAST) dist.arg1())
              || ((IAST) dist.arg1()).isAST2())) {
        // the bounds were reported by box() or minmax()
        return F.NIL;
      }
      return dist;
    }

    private static boolean isBoxForm(IAST list) {
      return list.argSize() >= 1 && list.forAll(x -> x.isList2());
    }

    /** Whether the bounds <code>a, b</code> are numbers and <code>a</code> isn't less. */
    private static boolean isReversed(IExpr a, IExpr b) {
      return a.isReal() && b.isReal() && !a.lessThan(b).isTrue();
    }

    private static IAST lss(IExpr a, IAST position, IAST dist, IExpr b) {
      // Parameter `1` at position `2` in `3` is expected to be less than `4`.
      Errors.printMessage(S.UniformDistribution, "lss", F.List(a, position, dist, b),
          EvalEngine.get());
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mgf(IAST dist, IExpr t, EvalEngine engine) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        IExpr a = minMax[0];
        IExpr b = minMax[1];
        // (E^(b*t) - E^(a*t))/(t*(b - a))
        return F.Divide(F.Subtract(F.Exp(F.Times(b, t)), F.Exp(F.Times(a, t))),
            F.Times(t, F.Subtract(b, a)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr n) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null && n.isInteger() && !n.isNegative()) {
        IExpr a = minMax[0];
        IExpr b = minMax[1];
        IExpr exponent = F.Plus(n, F.C1);
        // (b^(n + 1) - a^(n + 1))/((n + 1)*(b - a))
        return F.Divide(F.Subtract(F.Power(b, exponent), F.Power(a, exponent)),
            F.Times(exponent, F.Subtract(b, a)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        return F.And(F.Element(minMax[0], S.Reals), F.Element(minMax[1], S.Reals),
            F.Less(minMax[0], minMax[1]));
      }
      return ParameterConditions.of(dist);
    }

    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        IExpr a = minMax[0];
        IExpr b = minMax[1];
        // Piecewise({{(b - #)/(b - a), a <= # <= b}, {0, # > b}}, 1) &
        return callFunction(F.Function(F.Piecewise(F.list(//
            F.list(F.Times(F.Power(F.Subtract(b, a), F.CN1), F.Subtract(b, F.Slot1)),
                F.LessEqual(a, F.Slot1, b)), //
            F.list(F.C0, F.Greater(F.Slot1, b))), F.C1)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      IAST sides = box(dist);
      if (sides != null) {
        IAST point = boxPoint(sides, k);
        if (point == null) {
          return F.NIL;
        }
        // the coordinates are independent: the product of the one-dimensional distributions
        IASTAppendable product = F.TimesAlloc(sides.argSize());
        for (int i = 1; i < sides.size(); i++) {
          IAST side = (IAST) sides.get(i);
          IExpr a = side.first();
          IExpr b = side.second();
          IExpr x = point.get(i);
          product.append(F.Piecewise(F.list(
              F.list(F.Divide(F.Subtract(x, a), F.Subtract(b, a)), F.LessEqual(a, x, b)),
              F.list(F.C1, F.Greater(x, b))), F.C0));
        }
        return product;
      }
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        IExpr a = minMax[0];
        IExpr b = minMax[1];
        IExpr value = machineValue(a, b, k, engine, //
            (aDouble, bDouble, kDouble) -> //
            new org.hipparchus.distribution.continuous.UniformRealDistribution(aDouble, bDouble) //
                .cumulativeProbability(kDouble));
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ Piecewise({{(# - a)/(b - a), a <= # <= b}, {1, # > b}}, 0) & $]
            F.Function(
                F.Piecewise(F.list(
                    F.list(F.Times(F.Power(F.Plus(F.Negate(a), b), F.CN1),
                        F.Plus(F.Negate(a), F.Slot1)), F.LessEqual(a, F.Slot1, b)),
                    F.list(F.C1, F.Greater(F.Slot1, b))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return F.UniformDistribution(F.List(F.C0, F.C1));
      }
      final int dimension = ast.arg1().toIntDefault();
      if (dimension > 0 && dimension <= MAX_CUBE_DIMENSION) {
        // the unit cube
        return F.UniformDistribution(F.mapRange(0, dimension, i -> F.List(F.C0, F.C1)));
      }
      // an interval of quantities of one unit
      return StatisticsNumericDistributions.quantityDistribution(ast, 1);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }

    // CPD-OFF generated distribution formulas with matching boilerplate
    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        IExpr a = minMax[0];
        IExpr b = minMax[1];
        IExpr value = machineValue(a, b, k, engine, //
            (aDouble, bDouble, kDouble) -> //
            new org.hipparchus.distribution.continuous.UniformRealDistribution(aDouble, bDouble) //
                .inverseCumulativeProbability(kDouble));
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{(1 - #)*a + #*b, 0 < # < 1}, {a, # <= 0}}, b),
            // 0 <= #
            // <= 1)& ) $]
            F.Function(
                F.ConditionalExpression(F.Piecewise(
                    F.list(
                        F.list(F.Plus(F.Times(F.Subtract(F.C1, F.Slot1), a), F.Times(F.Slot1, b)),
                            F.Less(F.C0, F.Slot1, F.C1)),
                        F.list(a, F.LessEqual(F.Slot1, F.C0))),
                    b), F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IAST sides = box(dist);
      if (sides != null) {
        return sides.mapThread(x -> {
          IAST side = (IAST) x;
          return F.Times(F.C1D2, F.Plus(side.first(), side.second()));
        });
      }
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        // (max + min)/2
        return F.Times(F.C1D2, F.Plus(minMax[0], minMax[1]));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        IExpr l = minMax[0];
        IExpr r = minMax[1];
        return
        // [$ (l + r)/2 $]
        F.Times(F.C1D2, F.Plus(l, r)); // $$;
      }
      return F.NIL;
    }
    // CPD-ON

    public IExpr[] minmax(IAST dist) {
      if (dist.size() == 2 && dist.arg1().isList()) {
        IAST list = (IAST) dist.arg1();
        if (list.isAST2()) {
          IExpr l = list.arg1();
          IExpr r = list.arg2();
          if (l.isList() || r.isList()) {
            // a box {{a1,b1},{a2,b2}}: one {min, max} pair per coordinate
            return null;
          }
          if (isReversed(l, r)) {
            lss(l, F.List(F.C1, F.C1), dist, r);
            return null;
          }
          return new IExpr[] {l, r};
        }
      } else if (dist.isAST0()) {
        // CPD-OFF generated distribution formulas with matching boilerplate
        return new IExpr[] {F.C0, F.C1};
      }
      return null;
    }

    /**
     * The sides <code>{{a1, b1}, {a2, b2}, ...}</code> of a box <code>a1 <= x1 <= b1, ...</code>,
     * or <code>null</code> if the distribution has no box argument or, with a message, a side whose
     * lower bound isn't less than its upper bound.
     */
    private static @Nullable IAST box(IAST dist) {
      if (dist.argSize() == 1 && dist.arg1().isList()) {
        IAST sides = (IAST) dist.arg1();
        if (isBoxForm(sides)) {
          for (int i = 1; i < sides.size(); i++) {
            IAST side = (IAST) sides.get(i);
            if (isReversed(side.first(), side.second())) {
              lss(side.first(), F.List(F.C1, F.ZZ(i), F.C1), dist, side.second());
              return null;
            }
          }
          return sides;
        }
      }
      return null;
    }

    /**
     * A vector point <code>k</code> with one coordinate per side of the box, or <code>null</code>.
     */
    private static @Nullable IAST boxPoint(IAST sides, IExpr k) {
      if (k.isList() && k.argSize() == sides.argSize()) {
        return (IAST) k;
      }
      return null;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      IAST sides = box(dist);
      if (sides != null) {
        IAST point = boxPoint(sides, k);
        if (point == null) {
          return F.NIL;
        }
        IASTAppendable volume = F.TimesAlloc(sides.argSize());
        IASTAppendable inside = F.ast(S.And, sides.argSize());
        for (int i = 1; i < sides.size(); i++) {
          IAST side = (IAST) sides.get(i);
          volume.append(F.Subtract(side.second(), side.first()));
          inside.append(F.LessEqual(side.first(), point.get(i), side.second()));
        }
        return F.Piecewise(F.list(F.list(F.Power(volume, F.CN1), inside)), F.C0);
      }
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        IExpr a = minMax[0];
        IExpr b = minMax[1];
        IExpr function =
            // [$ Piecewise({{1/(b - a), a <= # <= b}}, 0)& $]
            F.Function(F.Piecewise(
                F.list(F.list(F.Power(F.Plus(F.Negate(a), b), F.CN1), F.LessEqual(a, F.Slot1, b))),
                F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
      // CPD-ON
        return randomVariate2(random, minMax[0], minMax[1], size,
            org.hipparchus.distribution.continuous.UniformRealDistribution::new);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        // IExpr n = minMax[0];
        // IExpr m = minMax[1];
        return F.C0;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr standardDeviation(IAST dist) {
      final IExpr[] minMax = box(dist) == null ? minmax(dist) : null;
      if (minMax != null) {
        // the lower bound is less than the upper one
        return F.Divide(F.Subtract(minMax[1], minMax[0]), F.Times(F.C2, F.CSqrt3));
      }
      return IStatistics.super.standardDeviation(dist);
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IAST sides = box(dist);
      if (sides != null) {
        return sides.mapThread(x -> {
          IAST side = (IAST) x;
          return F.Times(F.QQ(1L, 12L), F.Sqr(F.Subtract(side.second(), side.first())));
        });
      }
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        IExpr l = minMax[0];
        IExpr r = minMax[1];
        return
        // [$ (1/12)*(l - r)^2 $]
        F.Times(F.QQ(1L, 12L), F.Sqr(F.Subtract(l, r))); // $$;
      }

      return F.NIL;
    }
  }


  /**
   *
   *
   * <pre>
   * WeibullDistribution(a, b)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a Weibull distribution.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Weibull_distribution">Wikipedia - Weibull
   * distribution</a>
   * </ul>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="CDF.md">CDF</a>, <a href="Mean.md">Mean</a>, <a href="Mean.md">Median</a>,
   * <a href="PDF.md">PDF</a>, <a href="Quantile.md">Quantile</a>,
   * <a href="StandardDeviation.md">StandardDeviation</a>, <a href="Variance.md">Variance</a>
   */
  /**
   * <code>VonMisesDistribution(m, k)</code> - the circular normal distribution with mean direction
   * <code>m</code> and concentration <code>k</code>, supported on
   * <code>m-Pi &lt;= x &lt;= m+Pi</code>.
   *
   * <p>
   * Neither the CDF nor the variance have an elementary closed form - the CDF is evaluated by
   * quadrature of the density once all parameters are numbers, and the variance is left to the
   * numeric fallback of {@link S#Variance}.
   */
  private static final class VonMisesDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics, IRandomVariate {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr m = dist.arg1();
        IExpr n = dist.arg2();
        // Piecewise({{E^(n*Cos(k-m))/(2*Pi*BesselI(0,n)), m-Pi <= k <= m+Pi}}, 0)
        return F.Piecewise(F.list(F.list(//
            F.Divide(F.Exp(F.Times(n, F.Cos(F.Subtract(k, m)))),
                F.Times(F.C2, F.Pi, F.BesselI(F.C0, n))),
            F.LessEqual(F.Subtract(m, F.Pi), k, F.Plus(m, F.Pi)))), F.C0);
      }
      return F.NIL;
    }

    /**
     * <code>Integrate(E^(k*(Cos(u)-1)), {u, from, to})</code> by Simpson's rule.
     *
     * <p>
     * The <code>E^-k</code> factor keeps the integrand in <code>(0,1]</code> for every
     * concentration; it cancels in {@link #cdfDouble(double, double, double)}. The density is
     * peaked around <code>0</code> with a width of about <code>1/Sqrt(k)</code>, so the number of
     * panels grows with <code>Sqrt(k)</code>.
     */
    private static double shiftedIntegral(double concentration, double from, double to) {
      int panels = (int) Math.max(1000, 400.0 * Math.sqrt(concentration));
      panels += panels & 1; // Simpson needs an even number of panels
      double h = (to - from) / panels;
      double sum = 0.0;
      for (int i = 0; i <= panels; i++) {
        double weight = (i == 0 || i == panels) ? 1.0 : (((i & 1) == 1) ? 4.0 : 2.0);
        sum += weight * Math.exp(concentration * (Math.cos(from + i * h) - 1.0));
      }
      return sum * h / 3.0;
    }

    /** @return the CDF of <code>VonMisesDistribution(m, concentration)</code> at <code>x</code> */
    private static double cdfDouble(double m, double concentration, double x) {
      double z = x - m;
      if (z <= -Math.PI) {
        return 0.0;
      }
      if (z >= Math.PI) {
        return 1.0;
      }
      return shiftedIntegral(concentration, -Math.PI, z)
          / shiftedIntegral(concentration, -Math.PI, Math.PI);
    }

    /**
     * @return the three parameters as doubles or <code>null</code> if any of them isn't a real
     *         number or the concentration is negative
     */
    private static double[] doubleParameters(IAST dist, IExpr k) {
      if (!dist.isAST2()) {
        return null;
      }
      double m = dist.arg1().evalfNaN();
      double concentration = dist.arg2().evalfNaN();
      double x = k.evalfNaN();
      if (Double.isNaN(m) || Double.isNaN(concentration) || Double.isNaN(x)
          || concentration < 0.0) {
        return null;
      }
      return new double[] {m, concentration, x};
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2() && k.isNumericFunction(true) && dist.arg1().isNumericFunction(true)
          && dist.arg2().isNumericFunction(true)) {
        // no elementary closed form - integrate the density
        double[] parameters = doubleParameters(dist, k);
        if (parameters != null) {
          return F.num(cdfDouble(parameters[0], parameters[1], parameters[2]));
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2() && k.isNumericFunction(true) && dist.arg1().isNumericFunction(true)
          && dist.arg2().isNumericFunction(true)) {
        double[] parameters = doubleParameters(dist, k);
        if (parameters == null) {
          return F.NIL;
        }
        double m = parameters[0];
        double concentration = parameters[1];
        double probability = parameters[2];
        if (probability < 0.0 || probability > 1.0) {
          return F.NIL;
        }
        if (probability == 0.0) {
          return F.num(m - Math.PI);
        }
        if (probability == 1.0) {
          return F.num(m + Math.PI);
        }
        // the CDF is strictly increasing on the support, so bisection converges
        double total = shiftedIntegral(concentration, -Math.PI, Math.PI);
        double low = -Math.PI;
        double high = Math.PI;
        for (int i = 0; i < 200 && high - low > 1.0e-15 * (1.0 + Math.abs(low)); i++) {
          double middle = 0.5 * (low + high);
          if (shiftedIntegral(concentration, -Math.PI, middle) / total < probability) {
            low = middle;
          } else {
            high = middle;
          }
        }
        return F.num(m + 0.5 * (low + high));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      return dist.isAST2() ? dist.arg1() : F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return dist.isAST2() ? dist.arg1() : F.NIL;
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      // the density is symmetric around the mean direction
      return dist.isAST2() ? F.C0 : F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      // Integrate((x-m)^2*pdf) has no elementary closed form
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST2()) {
        // see exception handling in RandomVariate() function
        double m = dist.arg1().evalfNaN();
        double n = dist.arg2().evalfNaN();
        if (Double.isNaN(m) || Double.isNaN(n) || n < 0.0) {
          return F.NIL;
        }
        if (n < 1.0e-8) {
          // the density is flat, and the rejection sampling divides by the concentration
          final double[] uniform = new double[size];
          for (int i = 0; i < size; i++) {
            uniform[i] = m + Math.PI * (2.0 * random.nextDouble() - 1.0);
          }
          return new ASTRealVector(uniform, false);
        }
        // rejection sampling after Best and Fisher
        final double a = 1.0 + Math.sqrt(1.0 + 4.0 * n * n);
        final double b = (a - Math.sqrt(2.0 * a)) / (2.0 * n);
        final double r = (1.0 + b * b) / (2.0 * b);
        double[] vector = new double[size];
        for (int i = 0; i < size; i++) {
          double f;
          while (true) {
            double z = Math.cos(Math.PI * random.nextDouble());
            f = (1.0 + r * z) / (r + z);
            double c = n * (r - f);
            double u = random.nextDouble();
            if (c * (2.0 - c) > u || Math.log(c / u) + 1.0 - c >= 0.0) {
              break;
            }
          }
          double angle = Math.acos(Math.max(-1.0, Math.min(1.0, f)));
          vector[i] = m + (random.nextDouble() < 0.5 ? -angle : angle);
        }
        return new ASTRealVector(vector, false);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  private static final class WeibullDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics, IRandomVariate {

    /**
     * The CDF or PDF of <code>WeibullDistribution(n, scale, loc)</code> at <code>k</code> in
     * machine precision, if one of the arguments is numeric.
     *
     * @param loc the location, or <code>null</code> for <code>WeibullDistribution(n, scale)</code>
     * @param cdf <code>true</code> for the CDF, <code>false</code> for the PDF
     * @return {@link F#NIL} if the value is not computed numerically
     */
    private static @AllowNIL IExpr numericWeibull(IExpr n, IExpr scale, IExpr loc, IExpr k, boolean cdf,
        EvalEngine engine) {
      if (engine.isArbitraryMode() || !(n.isNumericArgument(true)
          || scale.isNumericArgument(true) || (loc != null && loc.isNumericArgument(true))
          || k.isNumericArgument(true))) {
        return F.NIL;
      }
      double nDouble = n.evalfNaN();
      double scaleDouble = scale.evalfNaN();
      double kDouble = k.evalfNaN();
      double locDouble = loc == null ? 0.0 : loc.evalfNaN();
      if (Double.isNaN(nDouble) || Double.isNaN(scaleDouble) || Double.isNaN(kDouble)
          || Double.isNaN(locDouble)) {
        return F.NIL;
      }
      try {
        org.hipparchus.distribution.continuous.WeibullDistribution weibull =
            new org.hipparchus.distribution.continuous.WeibullDistribution(nDouble, scaleDouble);
        // shift x by the location parameter
        double x = loc == null ? kDouble : kDouble - locDouble;
        return F.num(cdf ? weibull.cumulativeProbability(x) : weibull.density(x));
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr numeric = numericWeibull(n, m, null, k, true, engine);
        if (numeric.isPresent()) {
          return numeric;
        }
        IExpr function =
            // [$ Piecewise({{1 - E^(-(#/m)^n),# > 0}}, 0) & $]
            F.Function(F.Piecewise(F.list(F.list(
                // CPD-OFF generated distribution formulas with matching boilerplate
                F.Subtract(F.C1, F.Exp(F.Negate(F.Power(F.Times(F.Power(m, F.CN1), F.Slot1), n)))),
                F.Greater(F.Slot1, F.C0))), F.C0)); // $$;
        return callFunction(function, k);
      } else if (dist.isAST3()) {
        IExpr n = dist.arg1();
        IExpr scale = dist.arg2();
        IExpr loc = dist.arg3();
        IExpr numeric = numericWeibull(n, scale, loc, k, true, engine);
        // CPD-ON
        if (numeric.isPresent()) {
          return numeric;
        }
        IExpr function =
            // [$ Piecewise({{1 - E^(-((# - loc)/scale)^n),# > loc}}, 0) & $]
            F.Function(
                F.Piecewise(
                    F.list(F.list(
                        F.Subtract(F.C1,
                            F.Exp(F.Negate(F.Power(
                                F.Times(F.Power(scale, F.CN1), F.Subtract(F.Slot1, loc)), n)))),
                        F.Greater(F.Slot1, loc))),
                    F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    // CPD-OFF generated distribution formulas with matching boilerplate
    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      // E^(-((x - loc)/scale)^n) for x > loc, which 1 - CDF loses in the upper tail
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // Piecewise({{E^(-(#/m)^n), # > 0}}, 1) &
        return callFunction(F.Function(F.Piecewise(
            F.list(F.list(F.Exp(F.Negate(F.Power(F.Times(F.Power(m, F.CN1), F.Slot1), n))),
                F.Greater(F.Slot1, F.C0))),
            F.C1)), k);
      } else if (dist.isAST3()) {
        IExpr n = dist.arg1();
        IExpr scale = dist.arg2();
        IExpr loc = dist.arg3();
        // Piecewise({{E^(-((# - loc)/scale)^n), # > loc}}, 1) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(
            F.Exp(F.Negate(
                F.Power(F.Times(F.Power(scale, F.CN1), F.Subtract(F.Slot1, loc)), n))),
            F.Greater(F.Slot1, loc))), F.C1)), k);
      }
      return F.NIL;
    }
    // CPD-ON

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      // 2 or 3 args
      // quantities of one unit as scale and location
      return StatisticsNumericDistributions.quantityDistribution(ast, 2, 3);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr value = machineValue(n, m, k, engine, //
            (nDouble, mDouble, kDouble) -> //
            new org.hipparchus.distribution.continuous.WeibullDistribution(nDouble, mDouble) //
                .inverseCumulativeProbability(kDouble));
        if (value.isPresent()) {
          return value;
        }
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{m*(-Log(1 - #))^(1/n), 0 < # < 1}, {0, # <=
            // 0}},
            // Infinity), 0 <= # <= 1)& ) $]
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(
                        F.list(
                            F.list(F.Times(m,
                                F.Power(F.Negate(F.Log(F.Subtract(F.C1, F.Slot1))),
                                    // CPD-OFF generated distribution formulas
                                    F.Power(n, F.CN1))),
                                F.Less(F.C0, F.Slot1, F.C1)),
                            F.list(F.C0, F.LessEqual(F.Slot1, F.C0))),
                        F.oo),
                    F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      } else if (dist.isAST3()) {
      // CPD-ON
        IExpr n = dist.arg1();
        IExpr scale = dist.arg2();
        IExpr loc = dist.arg3();
        if (!engine.isArbitraryMode() && //
            (n.isNumericArgument(true) || scale.isNumericArgument(true)
                || loc.isNumericArgument(true) || k.isNumericArgument(true))) {
          double locDouble = loc.evalfNaN();
          double nDouble = n.evalfNaN();
          double scaleDouble = scale.evalfNaN();
          double kDouble = k.evalfNaN();
          if (!Double.isNaN(locDouble) && !Double.isNaN(nDouble) && !Double.isNaN(scaleDouble)
              && !Double.isNaN(kDouble)) {
            try {
              // Shift InverseCDF result by the location parameter
              return F.num(locDouble
                  + new org.hipparchus.distribution.continuous.WeibullDistribution(nDouble,
                      scaleDouble) //
                          .inverseCumulativeProbability(kDouble));
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
              //
            }
          }
        }
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{loc + scale*(-Log(1 - #))^(1/n), 0 < # < 1},
            // {loc,
            // # <= 0}}, Infinity), 0 <= # <= 1)& ) $]
            F.Function(F.ConditionalExpression(
                F.Piecewise(F.list(
                    F.list(F.Plus(loc,
                        F.Times(scale,
                            F.Power(F.Negate(F.Log(F.Subtract(F.C1, F.Slot1))),
                                F.Power(n, F.CN1)))),
                        F.Less(F.C0, F.Slot1, F.C1)),
                    F.list(loc, F.LessEqual(F.Slot1, F.C0))), F.oo),
                F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        // (a,b) -> b*Gamma(1 + 1/a)
        return F.Times(dist.arg2(), F.Gamma(F.Plus(F.C1, F.Power(dist.arg1(), F.CN1))));
      }
      if (dist.isAST3()) {
        // (a,b,m) -> m + b*Gamma(1 + 1/a)
        return F.Plus(dist.arg3(),
            F.Times(dist.arg2(), F.Gamma(F.Plus(F.C1, F.Power(dist.arg1(), F.CN1)))));
      }

      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr order) {
      final int n = order.toIntDefault();
      if (n < 1 || n > MAX_WEIBULL_ORDER) {
        return F.NIL;
      }
      if (dist.isAST2()) {
        return moment(dist, n);
      }
      if (!dist.isAST3()) {
        return F.NIL;
      }
      // E((m+x)^n)
      final IASTAppendable sum = F.PlusAlloc(n + 1);
      for (int k = 0; k <= n; k++) {
        sum.append(F.Times(F.Binomial(order, F.ZZ(k)), F.Power(dist.arg3(), F.ZZ(n - k)),
            moment(dist, k)));
      }
      return sum;
    }

    private static final int MAX_WEIBULL_ORDER = 1000;

    /** The moment <code>b^k*Gamma(1+k/a)</code> of the distribution with the location 0. */
    private static IExpr moment(IAST dist, int k) {
      return F.Times(F.Power(dist.arg2(), F.ZZ(k)),
          F.Gamma(F.Plus(F.C1, F.Divide(F.ZZ(k), dist.arg1()))));
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST2()) {
        // (a,b) -> b*Log(2)^(1/a)
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        return F.Times(b, F.Power(F.Log(F.C2), F.Power(a, -1)));
      }

      if (dist.isAST3()) {
        // (a,b,m) -> m + b*Log(2)^(1/a)
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr m = dist.arg3();
        return F.Plus(m, F.Times(b, F.Power(F.Log(F.C2), F.Power(a, -1))));
      }

      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr numeric = numericWeibull(n, m, null, k, false, engine);
        if (numeric.isPresent()) {
          return numeric;
        }
        IExpr function =
            // [$ Piecewise({{((#/m)^(-1 + n)*n)/(E^(#/m)^n*m), # > 0}}, 0) & $]
            F.Function(
                F.Piecewise(
                    F.list(
                        F.list(
                            F.Times(
                                F.Power(
                                    F.Times(F.Exp(F.Power(F.Times(F.Power(m, F.CN1), F.Slot1), n)),
                                        m),
                                    F.CN1),
                                // CPD-OFF generated distribution formulas with matching boilerplate
                                n, F.Power(F.Times(F.Power(m, F.CN1), F.Slot1), F.Plus(F.CN1, n))),
                            F.Greater(F.Slot1, F.C0))),
                    F.C0)); // $$;
        return callFunction(function, k);
      } else if (dist.isAST3()) {
        IExpr n = dist.arg1();
        IExpr scale = dist.arg2();
        IExpr loc = dist.arg3();
        // CPD-ON
        IExpr numeric = numericWeibull(n, scale, loc, k, false, engine);
        if (numeric.isPresent()) {
          return numeric;
        }
        IExpr function =
            // [$ Piecewise({{(((# - loc)/scale)^(-1 + n)*n)/(E^((# - loc)/scale)^n*scale), # >
            // loc}},
            // 0) & $]
            F.Function(
                F.Piecewise(
                    F.list(
                        F.list(F.Times(
                            F.Power(F.Times(
                                F.Exp(F.Power(
                                    F.Times(F.Power(scale, F.CN1), F.Subtract(F.Slot1, loc)), n)),
                                scale), F.CN1),
                            n, F.Power(F.Times(F.Power(scale, F.CN1), F.Subtract(F.Slot1, loc)),
                                F.Plus(F.CN1, n))),
                            // CPD-OFF generated distribution formulas with matching boilerplate
                            F.Greater(F.Slot1, loc))),
                    F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST2()) {
        return randomVariate2(random, dist.arg1(), dist.arg2(), size,
        // CPD-ON
            org.hipparchus.distribution.continuous.WeibullDistribution::new);
      } else if (dist.isAST3()) {
        double n = dist.arg1().evalfNaN();
        double scale = dist.arg2().evalfNaN();
        double loc = dist.arg3().evalfNaN();
        if (Double.isNaN(n) || Double.isNaN(scale) || Double.isNaN(loc)) {
          return F.NIL;
        }
        RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
        double[] vector = rdg.nextDeviates(
            new org.hipparchus.distribution.continuous.WeibullDistribution(n, scale), size);
        // Shift values by location
        for (int i = 0; i < vector.length; i++) {
          vector[i] += loc;
        }
        return new ASTRealVector(vector, false);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST2() || dist.isAST3()) {
        IExpr n = dist.arg1();
        // Shift does not affect Skewness
        return
        // [$ (2*Gamma(1+1/n)^3 - 3*Gamma(1+1/n)*Gamma(1+2/n) + Gamma(1+3/n))/ (-Gamma(1+1/n)^2 +
        // Gamma(1+2/n))^(3/2) $]
        F.Times(
            F.Power(F.Plus(F.Negate(F.Sqr(F.Gamma(F.Plus(F.C1, F.Power(n, F.CN1))))),
                F.Gamma(F.Plus(F.C1, F.Times(F.C2, F.Power(n, F.CN1))))), F.QQ(-3L, 2L)),
            F.Plus(F.Times(F.C2, F.Power(F.Gamma(F.Plus(F.C1, F.Power(n, F.CN1))), F.C3)),
                F.Times(F.CN3, F.Gamma(F.Plus(F.C1, F.Power(n, F.CN1))),
                    F.Gamma(F.Plus(F.C1, F.Times(F.C2, F.Power(n, F.CN1))))),
                F.Gamma(F.Plus(F.C1, F.Times(F.C3, F.Power(n, F.CN1)))))); // $$;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST2() || dist.isAST3()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // Shift does not affect Variance
        // m^2*(-Gamma(1 + 1/n)^2 + Gamma(1 + 2/n))
        return F.Times(F.Sqr(m), F.Plus(F.Negate(F.Sqr(F.Gamma(F.Plus(F.C1, F.Power(n, -1))))),
            F.Gamma(F.Plus(F.C1, F.Times(F.C2, F.Power(n, -1))))));
      }
      return F.NIL;
    }
  }


  public static void initialize() {
    Initializer.init();
  }


  /**
   * <code>KDistribution(nu, w)</code> - the K distribution with the shape <code>nu</code> and the
   * mean square <code>w</code>: the distribution of <code>Sqrt(s*u)</code> for <code>s</code>
   * distributed as <code>GammaDistribution(nu, w/nu)</code> and <code>u</code> distributed as
   * <code>ExponentialDistribution(1)</code>.
   *
   * <p>
   * See: <a href="https://en.wikipedia.org/wiki/K-distribution">Wikipedia - K-distribution</a>
   */
  private static final class KDistribution extends AbstractEvaluator implements ICDF,
      ICentralMoment, IContinuousDistribution, IPDF, IRandomVariate, IStatistics {

    /**
     * The mean of <code>KDistribution(nu, 1)</code>:
     * <code>(Sqrt(Pi)*Pochhammer(nu, 1/2))/(2*Sqrt(nu))</code>.
     */
    private static IExpr standardMean(IExpr nu) {
      return F.Times(F.C1D2, F.CSqrtPi, F.Pochhammer(nu, F.C1D2), F.Power(nu, F.CN1D2));
    }

    /**
     * The third central moment of <code>KDistribution(nu, 1)</code> with the standard mean
     * <code>a</code>: <code>a*(2*a^2 + 3/(4*nu) - 3/2)</code>.
     */
    private static IExpr standardCentralMoment3(IExpr nu) {
      IExpr a = standardMean(nu);
      return F.Times(a,
          F.Plus(F.Times(F.C2, F.Sqr(a)), F.Times(F.QQ(3, 4), F.Power(nu, F.CN1)), F.CN3D2));
    }

    /**
     * The fourth central moment of <code>KDistribution(nu, 1)</code> with the standard mean
     * <code>a</code>: <code>2 + 2/nu - (3*a^2)/nu - 3*a^4</code>.
     */
    private static IExpr standardCentralMoment4(IExpr nu) {
      IExpr aSquare = F.Sqr(standardMean(nu));
      IExpr inverseNu = F.Power(nu, F.CN1);
      return F.Plus(F.C2, F.Times(F.C2, inverseNu), F.Times(F.CN3, aSquare, inverseNu),
          F.Times(F.CN3, F.Sqr(aSquare)));
    }

    /** The variance of <code>KDistribution(nu, 1)</code>: <code>1 - a^2</code>. */
    private static IExpr standardVariance(IExpr nu) {
      return F.Subtract(F.C1, F.Sqr(standardMean(nu)));
    }

    /** <code>2*x*Sqrt(nu/w)</code> */
    private static IExpr besselArgument(IExpr nu, IExpr w, IExpr x) {
      return F.Times(F.C2, x, F.Sqrt(F.Divide(nu, w)));
    }

    /**
     * The survival function
     * <code>(2*(x*Sqrt(nu/w))^nu*BesselK(nu, 2*x*Sqrt(nu/w)))/Gamma(nu)</code> for
     * <code>x &gt; 0</code>.
     */
    private static IExpr survival(IExpr nu, IExpr w, IExpr x) {
      return F.Times(F.C2, F.Power(F.Times(x, F.Sqrt(F.Divide(nu, w))), nu),
          F.BesselK(nu, besselArgument(nu, w, x)), F.Power(F.Gamma(nu), F.CN1));
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr nu = dist.arg1();
        IExpr w = dist.arg2();
        // Piecewise({{1 - (2*(#*Sqrt(nu/w))^nu*BesselK(nu, 2*#*Sqrt(nu/w)))/Gamma(nu), # > 0}},
        // 0) &
        return callFunction(F.Function(F.Piecewise(F.list(
            F.list(F.Subtract(F.C1, survival(nu, w, F.Slot1)), F.Greater(F.Slot1, F.C0))),
            F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr order, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr nu = dist.arg1();
        IExpr w = dist.arg2();
        // the central moment of order k is w^(k/2) times the one of KDistribution(nu, 1)
        switch (order.toIntDefault()) {
          case 0:
            return F.C1;
          case 1:
            return F.C0;
          case 2:
            return F.Times(w, standardVariance(nu));
          case 3:
            return F.Times(F.Power(w, F.C3D2), standardCentralMoment3(nu));
          case 4:
            return F.Times(F.Sqr(w), standardCentralMoment4(nu));
          default:
            break;
        }
      }
      return F.NIL;
    }

    @Override
    public IAST checkParameters(IAST dist) {
      if (dist.isAST2()) {
        for (int i = 1; i <= 2; i++) {
          IExpr parameter = dist.get(i);
          if (parameter.isReal() && !parameter.isPositive()) {
            // Parameter `1` at position `2` in `3` is expected to be positive.
            Errors.printMessage(S.KDistribution, "posprm", F.list(parameter, F.ZZ(i), dist),
                EvalEngine.get());
            return F.NIL;
          }
        }
        return dist;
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
      // no closed form
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr nu = dist.arg1();
        // the fourth standardized moment doesn't depend on w
        return F.Times(standardCentralMoment4(nu), F.Power(standardVariance(nu), F.CN2));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        // (Sqrt(Pi)*Sqrt(w)*Pochhammer(nu, 1/2))/(2*Sqrt(nu))
        return F.Times(F.Sqrt(dist.arg2()), standardMean(dist.arg1()));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      // no closed form
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr n) {
      if (dist.isAST2() && n.isInteger() && !n.isNegative()) {
        IExpr nu = dist.arg1();
        IExpr w = dist.arg2();
        // E[X^n] == E[s^(n/2)]*E[u^(n/2)]:
        // (w/nu)^(n/2)*Pochhammer(nu, n/2)*Gamma(1 + n/2)
        IExpr halfOrder = F.Times(F.C1D2, n);
        return F.Times(F.Power(F.Divide(w, nu), halfOrder), F.Pochhammer(nu, halfOrder),
            F.Gamma(F.Plus(F.C1, halfOrder)));
      }
      return F.NIL;
    }

    @Override
    // CPD-OFF generated distribution formulas with matching boilerplate
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST2()) {
        return F.And(F.Greater(dist.arg1(), F.C0), F.Greater(dist.arg2(), F.C0));
      }
      return F.NIL;
    }
    // CPD-ON

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr nu = dist.arg1();
        IExpr w = dist.arg2();
        // Piecewise({{(4*#^nu*(nu/w)^((1 + nu)/2)*BesselK(nu - 1, 2*#*Sqrt(nu/w)))/Gamma(nu),
        // # > 0}}, 0) &
        IExpr density = F.Times(F.C4, F.Power(F.Slot1, nu),
            F.Power(F.Divide(nu, w), F.Times(F.C1D2, F.Plus(F.C1, nu))),
            F.BesselK(F.Plus(F.CN1, nu), besselArgument(nu, w, F.Slot1)),
            F.Power(F.Gamma(nu), F.CN1));
        return callFunction(
            F.Function(F.Piecewise(F.list(F.list(density, F.Greater(F.Slot1, F.C0))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST2()) {
        // see exception handling in RandomVariate() function
        double nu = dist.arg1().evalfNaN();
        double w = dist.arg2().evalfNaN();
        // Sqrt(s*u) for s from GammaDistribution(nu, w/nu) and u from ExponentialDistribution(1)
        double[] vector = gammaVariates(random, nu, w / nu, size);
        if (vector != null) {
          RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
          for (int i = 0; i < size; i++) {
            vector[i] = Math.sqrt(vector[i] * rdg.nextExponential(1.0));
          }
          return new ASTRealVector(vector, false);
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST2()) {
        IExpr nu = dist.arg1();
        // the third standardized moment doesn't depend on w
        return F.Times(standardCentralMoment3(nu), F.Power(standardVariance(nu), F.QQ(-3, 2)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        // Piecewise({{(2*(#*Sqrt(nu/w))^nu*BesselK(nu, 2*#*Sqrt(nu/w)))/Gamma(nu), # > 0}}, 1) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(
            survival(dist.arg1(), dist.arg2(), F.Slot1), F.Greater(F.Slot1, F.C0))), F.C1)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST2()) {
        // w*(1 - a^2) with the standard mean a
        return F.Times(dist.arg2(), standardVariance(dist.arg1()));
      }
      return F.NIL;
    }

    @Override
    public int status() {
      // Quantile is missing
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }


  /**
   * <code>DavisDistribution(b, n, mu)</code> - the Davis distribution with the scale
   * <code>b</code>, the shape <code>n</code> and the location <code>mu</code>.
   *
   * <p>
   * <code>X</code> is Davis distributed if <code>T == b/(X - mu)</code> has the density
   * <code>t^(n-1)/((E^t - 1)*Gamma(n)*Zeta(n))</code> for <code>t &gt; 0</code>, the shape of
   * Planck's law. Its negative moments are
   * <code>E[T^-k] == Gamma(n - k)*Zeta(n - k)/(Gamma(n)*Zeta(n))</code> for
   * <code>k &lt; n - 1</code>; the moments of <code>X</code> of higher orders are infinite.
   * </p>
   */
  private static final class DavisDistribution extends AbstractEvaluator implements ICDF,
      ICentralMoment, IContinuousDistribution, IPDF, IRandomVariate, IStatistics {

    /** The coefficients <code>B(2*m)/(2*m)!, m = 1, 2, ...</code> of <code>t/(E^t - 1)</code>. */
    private static final class BernoulliCoefficients {
      /** Enough terms for machine precision of the series for <code>t &lt; 2</code>. */
      static final double[] VALUES = new double[20];

      static {
        for (int m = 1; m <= VALUES.length; m++) {
          VALUES[m - 1] = AbstractFractionSym.bernoulliNumber(2 * m)
              .divideBy(F.ZZ(2 * m).factorial()).doubleValue();
        }
      }
    }

    /** The largest number of terms of the series in {@link #probability}. */
    private static final int MAX_TERMS = 1_000_000;

    /**
     * The largest number of terms of the series for a small lower tail, which converges like
     * <code>k^(1-n)</code>.
     */
    private static final int MAX_LOWER_TERMS = 10_000;

    /**
     * <code>E[T^-k] == Zeta(n - k)/(Pochhammer(n - k, k)*Zeta(n))</code>, which is finite for
     * <code>n &gt; k + 1</code>.
     */
    private static IExpr inverseMoment(IExpr n, int k) {
      IExpr nk = F.Plus(n, F.ZZ(-k));
      return F.Times(F.Zeta(nk), F.Power(F.Pochhammer(nk, F.ZZ(k)), F.CN1),
          F.Power(F.Zeta(n), F.CN1));
    }

    /**
     * Whether the location <code>mu</code> is a number that isn't real. The statistics that depend
     * on <code>mu</code> test this themselves, because <code>Mean</code> and <code>Moment</code>
     * don't call {@link #checkParameters(IAST)}.
     */
    private static boolean isNonRealLocation(IExpr mu) {
      return mu.isNumber() && !mu.isReal();
    }

    /** <code>Piecewise({{value, n > order + 1}}, Infinity)</code> */
    private static IExpr ifFinite(IExpr value, IExpr n, int order) {
      return F.Piecewise(F.list(F.list(value, F.Greater(n, F.ZZ(order + 1)))), F.CInfinity);
    }

    /**
     * The central moment of order <code>k</code> of <code>b/T</code> divided by
     * <code>b^k</code>, for <code>k = 2, 3, 4</code>, in terms of the moments
     * <code>m1, m2, ...</code> of <code>1/T</code>.
     */
    private static IExpr standardCentralMoment(IExpr n, int k) {
      IExpr m1 = inverseMoment(n, 1);
      IExpr m2 = inverseMoment(n, 2);
      switch (k) {
        case 2:
          // m2 - m1^2
          return F.Subtract(m2, F.Sqr(m1));
        case 3:
          // m3 - 3*m1*m2 + 2*m1^3
          return F.Plus(inverseMoment(n, 3), F.Times(F.CN3, m1, m2),
              F.Times(F.C2, F.Power(m1, F.C3)));
        case 4:
          // m4 - 4*m1*m3 + 6*m1^2*m2 - 3*m1^4
          return F.Plus(inverseMoment(n, 4), F.Times(F.CN4, m1, inverseMoment(n, 3)),
              F.Times(F.C6, F.Sqr(m1), m2), F.Times(F.CN3, F.Power(m1, F.C4)));
        default:
          throw new IllegalArgumentException("order " + k + " is not 2, 3 or 4");
      }
    }

    /**
     * The probability <code>P(T &gt; t)</code>, which is the distribution function of
     * <code>X</code> at <code>mu + b/t</code>, or <code>P(T &lt; t)</code>, which is the
     * survival function there, in machine precision.
     *
     * <p>
     * For <code>t &lt; 2</code> the lower tail is
     * <code>t^(n-1)/(Gamma(n)*Zeta(n))*Sum(c(j)*t^j/(n - 1 + j), {j, 0, Infinity})</code> with
     * the coefficients <code>c(j)</code> of <code>t/(E^t - 1)</code>, which converges like
     * <code>(t/(2*Pi))^j</code>. Otherwise the upper tail is
     * <code>Sum(GammaRegularized(n, k*t)/k^n, {k, 1, Infinity})/Zeta(n)</code>, from the
     * expansion <code>1/(E^t - 1) == Sum(E^(-k*t), {k, 1, Infinity})</code>, which converges like
     * <code>E^(-k*t)</code>. The tail that is computed directly has full relative precision; the
     * other one is its complement.
     *
     * @param n the shape, greater than <code>1</code>
     * @param t a non-negative number
     * @param upper <code>true</code> for <code>P(T &gt; t)</code>
     */
    private static double probability(double n, double t, boolean upper) {
      if (!(n > 1.0) || Double.isNaN(t)) {
        return Double.NaN;
      }
      if (t <= 0.0) {
        return upper ? 1.0 : 0.0;
      }
      if (t == Double.POSITIVE_INFINITY) {
        return upper ? 0.0 : 1.0;
      }
      double zeta = HurwitzZetaKernel.hurwitzZeta(n, 1.0);
      if (Double.isNaN(zeta)) {
        zeta = ZetaJS.zeta(n);
      }
      if (t < 2.0) {
        double[] coefficients = BernoulliCoefficients.VALUES;
        double sum = 1.0 / (n - 1.0) - 0.5 * t / n;
        double tSquare = t * t;
        double power = 1.0;
        for (int m = 1; m <= coefficients.length; m++) {
          power *= tSquare;
          double term = coefficients[m - 1] * power / (n - 1.0 + 2 * m);
          sum += term;
          if (Math.abs(term) <= 1.0e-17 * Math.abs(sum)) {
            break;
          }
        }
        double lower = Math.exp((n - 1.0) * Math.log(t) - Gamma.logGamma(n)) * sum / zeta;
        return upper ? 1.0 - lower : lower;
      }
      double upperValue = gammaSeries(n, t, true, MAX_TERMS) / zeta;
      if (upper || upperValue <= 0.5) {
        return upper ? upperValue : 1.0 - upperValue;
      }
      // a small lower tail would be lost in 1 - upperValue. For the large n where this happens
      // Sum(GammaRegularized(n, 0, k*t)/k^n) converges fast
      double lowerSum = gammaSeries(n, t, false, MAX_LOWER_TERMS);
      return Double.isNaN(lowerSum) ? 1.0 - upperValue : lowerSum / zeta;
    }

    /**
     * <code>Sum(GammaRegularized(n, k*t)/k^n, {k, 1, Infinity})</code> or
     * <code>Sum(GammaRegularized(n, 0, k*t)/k^n, {k, 1, Infinity})</code>.
     *
     * @param upper <code>true</code> for the regularized upper incomplete gamma function
     * @param maxTerms the largest number of terms
     * @return <code>NaN</code> if the series did not converge for the lower function
     */
    private static double gammaSeries(double n, double t, boolean upper, int maxTerms) {
      double sum = 0.0;
      for (int k = 1; k <= maxTerms; k++) {
        double gamma =
            upper ? Gamma.regularizedGammaQ(n, k * t) : Gamma.regularizedGammaP(n, k * t);
        double term = gamma * Math.pow(k, -n);
        sum += term;
        // the incomplete gamma function is at most 1, so the rest of Sum(k^-n) bounds the rest of
        // the series. Past k*t > n the upper terms decrease like E^(-k*t).
        if (term <= 1.0e-17 * sum && ((upper && k * t > n)
            || Math.pow(k, 1.0 - n) / (n - 1.0) <= 1.0e-17 * sum)) {
          return sum;
        }
      }
      if (upper) {
        throw new ArithmeticException("DavisDistribution: no convergence");
      }
      return Double.NaN;
    }

    /**
     * The machine value of {@link #probability(double, double, boolean)} at
     * <code>t == b/(x - mu)</code>, mapped over a list of variates. In the arbitrary precision mode
     * the value of {@link #arbitraryProbability(IExpr, IExpr, IExpr, EvalEngine, boolean)}.
     *
     * @return {@link F#NIL} for non-numeric arguments
     */
    private static @AllowNIL IExpr machineProbability(IAST dist, IExpr x, EvalEngine engine,
        boolean upper) {
      if (x.isList()) {
        ISymbol head = upper ? S.CDF : S.SurvivalFunction;
        return ((IAST) x).map(v -> F.binaryAST2(head, dist, v), 1);
      }
      IExpr mu = dist.arg3();
      if (!x.isNumber() || !mu.isNumber()) {
        return F.NIL;
      }
      // machineValue() takes two parameters; mu only shifts the variate
      IExpr shifted = engine.evaluate(F.Subtract(x, mu));
      if (engine.isArbitraryMode()) {
        return arbitraryProbability(dist.arg1(), dist.arg2(), shifted, engine, upper);
      }
      return machineValue(dist.arg1(), dist.arg2(), shifted, engine, (b, n, y) -> {
        if (y <= 0.0) {
          return upper ? 0.0 : 1.0;
        }
        return probability(n, b / y, upper);
      });
    }

    /**
     * <code>E^u - 1</code> as <code>2*E^(u/2)*Sinh(u/2)</code>, which keeps its relative precision
     * for <code>u</code> close to <code>0</code>, where <code>E^u - 1</code> cancels.
     */
    private static IExpr expM1(IExpr u) {
      IExpr half = F.Times(F.C1D2, u);
      return F.Times(F.C2, F.Exp(half), F.Sinh(half));
    }

    /**
     * The distribution function (<code>upper == true</code>) or the survival function of
     * <code>X</code> at <code>mu + y</code> in the precision of the arbitrary precision mode, by
     * <code>NIntegrate</code> of the density of <code>T</code> over a finite interval. With
     * <code>t == b/y</code> and <code>c == Gamma(n)*Zeta(n)</code>:
     *
     * <pre>
     * P(T &lt; t) == Integrate(u^(n-1)/(E^u - 1), {u, 0, t})/c
     * P(T &gt; t) == Integrate((t - Log(w))^(n-1)/(E^t - w), {w, 0, 1})/c
     * </pre>
     *
     * <p>
     * the second one by <code>u == t - Log(w)</code>. As in
     * {@link #probability(double, double, boolean)} the smaller tail, chosen by its machine value,
     * is integrated, and the other one is its complement.
     *
     * @return {@link F#NIL} for non-real arguments or if <code>NIntegrate</code> fails
     */
    private static @AllowNIL IExpr arbitraryProbability(IExpr b, IExpr n, IExpr y,
        EvalEngine engine, boolean upper) {
      if (!b.isReal() || !n.isReal() || !y.isReal() || !b.isPositive()
          || !((IReal) n).isGT(F.C1)) {
        return F.NIL;
      }
      if (!y.isPositive()) {
        return upper ? F.C0 : F.C1;
      }
      IExpr t = engine.evaluate(F.Divide(b, y));
      boolean integrateLower = true;
      try {
        integrateLower = probability(n.evalf(), t.evalf(), false) <= 0.5;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
      ISymbol v = F.Dummy("v");
      IExpr integrand;
      if (integrateLower) {
        integrand = F.Times(F.Power(v, F.Subtract(n, F.C1)), F.Power(expM1(v), F.CN1));
      } else {
        // E^t - w == (E^t - 1) + (1 - w)
        integrand = F.Times(F.Power(F.Subtract(t, F.Log(v)), F.Subtract(n, F.C1)),
            F.Power(F.Plus(expM1(t), F.C1, F.Negate(v)), F.CN1));
      }
      IExpr integral = engine.evaluate(F.NIntegrate(integrand,
          F.list(v, F.C0, integrateLower ? t : F.C1),
          F.Rule(S.WorkingPrecision, F.ZZ(engine.getNumericPrecision()))));
      if (!integral.isReal()) {
        return F.NIL;
      }
      IExpr tail = engine.evaluate(F.Divide(integral, F.Times(F.Gamma(n), F.Zeta(n))));
      // integrateLower gives P(T < t), the survival function of X
      return upper == integrateLower ? engine.evaluate(F.Subtract(F.C1, tail)) : tail;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST3() && k.isPresent()) {
        // no closed form; P(X < x) == P(T > b/(x - mu))
        return machineProbability(dist, k, engine, true);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr order, EvalEngine engine) {
      if (dist.isAST3()) {
        IExpr b = dist.arg1();
        IExpr n = dist.arg2();
        int k = order.toIntDefault();
        switch (k) {
          case 0:
            return F.C1;
          case 1:
            // undefined if the mean is infinite
            return F.Piecewise(F.list(F.list(F.C0, F.Greater(n, F.C2))), S.Indeterminate);
          case 2:
          case 3:
          case 4:
            return ifFinite(F.Times(F.Power(b, F.ZZ(k)), standardCentralMoment(n, k)), n, k);
          default:
            break;
        }
      }
      return F.NIL;
    }

    @Override
    public IAST checkParameters(IAST dist) {
      if (dist.isAST3()) {
        IExpr b = dist.arg1();
        if (b.isReal() && !b.isPositive()) {
          // Parameter `1` at position `2` in `3` is expected to be positive.
          Errors.printMessage(S.DavisDistribution, "posprm", F.list(b, F.C1, dist),
              EvalEngine.get());
          return F.NIL;
        }
        IExpr n = dist.arg2();
        if (n.isReal() && !n.isPositive()) {
          // Parameter `1` at position `2` in `3` is expected to be positive.
          Errors.printMessage(S.DavisDistribution, "posprm", F.list(n, F.C2, dist),
              EvalEngine.get());
          return F.NIL;
        }
        if (n.isReal() && !((IReal) n).isGT(F.C1)) {
          // the density is not normalizable for n <= 1
          return F.NIL;
        }
        IExpr mu = dist.arg3();
        if (isNonRealLocation(mu)) {
          // Parameter `1` at position `2` in `3` is expected to be real.
          Errors.printMessage(S.DavisDistribution, "realprm", F.list(mu, F.C3, dist),
              EvalEngine.get());
          return F.NIL;
        }
        return dist;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      // no closed form
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      if (dist.isAST3()) {
        IExpr n = dist.arg2();
        // the fourth standardized moment doesn't depend on b and mu
        return ifFinite(F.Times(standardCentralMoment(n, 4),
            F.Power(standardCentralMoment(n, 2), F.CN2)), n, 4);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST3() && !isNonRealLocation(dist.arg3())) {
        IExpr n = dist.arg2();
        // mu + (b*Zeta(n - 1))/((n - 1)*Zeta(n))
        return ifFinite(F.Plus(dist.arg3(), F.Times(dist.arg1(), inverseMoment(n, 1))), n, 1);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      // no closed form
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr order) {
      int k = order.toIntDefault();
      if (!dist.isAST3() || isNonRealLocation(dist.arg3())) {
        return F.NIL;
      }
      if (k == 0) {
        return F.C1;
      }
      if (k > 0) {
        IExpr b = dist.arg1();
        IExpr n = dist.arg2();
        IExpr mu = dist.arg3();
        // Sum(Binomial(k, i)*mu^(k - i)*b^i*E[T^-i], {i, 0, k})
        IASTAppendable sum = F.PlusAlloc(k + 1);
        for (int i = 0; i <= k; i++) {
          // the zeroth powers are 1 also for mu == 0, where Power(0, 0) is Indeterminate
          sum.append(F.Times(F.Binomial(F.ZZ(k), F.ZZ(i)),
              i == k ? F.C1 : F.Power(mu, F.ZZ(k - i)), i == 0 ? F.C1 : F.Power(b, F.ZZ(i)),
              inverseMoment(n, i)));
        }
        return ifFinite(sum, n, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST3()) {
        return F.And(F.Greater(dist.arg1(), F.C0), F.Greater(dist.arg2(), F.C1),
            F.Element(dist.arg3(), S.Reals));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST3()) {
        IExpr b = dist.arg1();
        IExpr n = dist.arg2();
        IExpr mu = dist.arg3();
        // Piecewise({{(b^n*(# - mu)^(-1 - n))/(E^(b/(# - mu))*(1 - E^(-b/(# - mu)))*Gamma(n)
        // *Zeta(n)), # > mu}}, 0) &
        // which is b^n*(# - mu)^(-1 - n)/((E^(b/(# - mu)) - 1)*Gamma(n)*Zeta(n)) without an
        // overflow of E^(b/(# - mu)) for # close to mu
        IExpr y = F.Subtract(F.Slot1, mu);
        IExpr exp = F.Exp(F.Negate(F.Divide(b, y)));
        IExpr density = F.Times(F.Power(b, n), F.Power(y, F.Subtract(F.CN1, n)), exp,
            F.Power(F.Times(F.Subtract(F.C1, exp), F.Gamma(n), F.Zeta(n)), F.CN1));
        return callFunction(
            F.Function(F.Piecewise(F.list(F.list(density, F.Greater(F.Slot1, mu))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST3()) {
        // see exception handling in RandomVariate() function
        double b = dist.arg1().evalfNaN();
        double n = dist.arg2().evalfNaN();
        double mu = dist.arg3().evalfNaN();
        if (b > 0.0 && n > 1.0 && Double.isFinite(mu)) {
          // T is a mixture of the gamma distributions with the shape n and the scale 1/k, with
          // the weights k^-n/Zeta(n) of the zeta distribution
          double[] vector = gammaVariates(random, n, 1.0, size);
          if (vector != null) {
            for (int i = 0; i < size; i++) {
              vector[i] = mu + b * zetaVariate(random, n) / vector[i];
            }
            return new ASTRealVector(vector, false);
          }
        }
      }
      return F.NIL;
    }

    /**
     * A variate of the zeta distribution with <code>P(K == k) == k^-s/Zeta(s)</code> for
     * <code>s &gt; 1</code>, by the rejection method of L. Devroye, Non-Uniform Random Variate
     * Generation, p. 551.
     */
    private static double zetaVariate(Random random, double s) {
      double exponent = s - 1.0;
      double b = Math.pow(2.0, exponent);
      while (true) {
        if (Thread.currentThread().isInterrupted()) {
          throw TimeoutException.TIMED_OUT;
        }
        double u = 1.0 - random.nextDouble();
        double v = random.nextDouble();
        double x = Math.floor(Math.pow(u, -1.0 / exponent));
        double t = Math.pow(1.0 + 1.0 / x, exponent);
        if (v * x * (t - 1.0) / (b - 1.0) <= t / b) {
          return x;
        }
      }
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST3()) {
        IExpr n = dist.arg2();
        // the third standardized moment doesn't depend on b and mu
        return ifFinite(F.Times(standardCentralMoment(n, 3),
            F.Power(standardCentralMoment(n, 2), F.QQ(-3, 2))), n, 3);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST3() && k.isPresent()) {
        // P(X > x) == P(T < b/(x - mu))
        return machineProbability(dist, k, engine, false);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST3()) {
        IExpr n = dist.arg2();
        return ifFinite(F.Times(F.Sqr(dist.arg1()), standardCentralMoment(n, 2)), n, 2);
      }
      return F.NIL;
    }

    @Override
    public int status() {
      // Quantile is missing
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }


  /**
   * <code>LaplaceDistribution(mu, beta)</code> - the Laplace (double exponential) distribution.
   */
  private static final class LaplaceDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics, IGeneratingFunction {

    @Override
    public @AllowNIL IExpr mgf(IAST dist, IExpr t, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr m = dist.arg1();
        IExpr b = dist.arg2();
        // E^(m*t)/(1 - b^2*t^2)
        return F.Divide(F.Exp(F.Times(m, t)), F.Subtract(F.C1, F.Times(F.Sqr(b), F.Sqr(t))));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // Piecewise({{E^((# - n)/m)/2, # < n}}, 1 - 1/(2*E^((# - n)/m))) &
        IExpr z = F.Divide(F.Subtract(F.Slot1, n), m);
        return callFunction(
            F.Function(F.Piecewise(F.list(F.list(F.Times(F.C1D2, F.Exp(z)), F.Less(F.Slot1, n))),
                F.Subtract(F.C1, F.Times(F.C1D2, F.Exp(F.Negate(z)))))),
            k);
      }
      // CPD-OFF generated distribution formulas with matching boilerplate
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        // the standard form of the distribution, location 0 and scale 1
        return F.binaryAST2(ast.topHead(), F.C0, F.C1);
      }
      if (ast.isAST1()) {
        // `1` called with 1 argument; `2` arguments are expected.
        return Errors.printMessage(ast.topHead(), "argr", F.List(ast.topHead(), F.C2), engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // CPD-ON
        // Piecewise({{n + m*Log(2*#), 0 < # < 1/2}, {n - m*Log(2 - 2*#), 1/2 <= # < 1}}, Infinity)
        // &
        return callFunction(F.Function(F.Piecewise(F.list(//
            F.list(F.Plus(n, F.Times(m, F.Log(F.Times(F.C2, F.Slot1)))),
                F.Less(F.C0, F.Slot1, F.C1D2)), //
            F.list(F.Subtract(n, F.Times(m, F.Log(F.Subtract(F.C2, F.Times(F.C2, F.Slot1))))),
                F.And(F.LessEqual(F.C1D2, F.Slot1), F.Less(F.Slot1, F.C1)))),
            F.oo)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      return dist.isAST2() ? dist.arg1() : F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return dist.isAST2() ? dist.arg1() : F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      return dist.isAST2()
          ? F.And(F.Element(dist.arg1(), S.Reals), F.Greater(dist.arg2(), F.C0))
          : F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // 1/(2*m*E^(Abs(# - n)/m)) &
        return callFunction(F.Function(
            F.Divide(F.C1, F.Times(F.C2, m, F.Exp(F.Divide(F.Abs(F.Subtract(F.Slot1, n)), m))))),
            k);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return dist.isAST2() ? F.C0 : F.NIL;
    }

    @Override
    public @AllowNIL IExpr standardDeviation(IAST dist) {
      return dist.isAST2() ? F.Times(F.CSqrt2, dist.arg2()) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      // 2*m^2
      return dist.isAST2() ? F.Times(F.C2, F.Sqr(dist.arg2())) : F.NIL;
    }
  }

  /**
   * <code>TriangularDistribution()</code>, <code>TriangularDistribution({min, max})</code> or
   * <code>TriangularDistribution({min, max}, c)</code> - the triangular distribution.
   */
  private static final class TriangularDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IGeneratingFunction, IPDF, IStatistics {

    @Override
    public @AllowNIL IExpr mgf(IAST dist, IExpr t, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p == null) {
        return F.NIL;
      }
      IExpr a = p[0];
      IExpr b = p[1];
      IExpr c = p[2];
      if (isSymmetric(dist)) {
        // 4*(E^(a*t/2)-E^(b*t/2))^2/((b-a)^2*t^2)
        return F.Divide(
            F.Times(F.C4,
                F.Sqr(F.Subtract(F.Exp(F.Times(F.C1D2, a, t)), F.Exp(F.Times(F.C1D2, b, t))))),
            F.Times(F.Sqr(F.Subtract(b, a)), F.Sqr(t)));
      }
      if (c.equals(a) || c.equals(b)) {
        // the limits of the formula below for a mode at an end, with the other end d:
        // 2*(E^(d*t)-E^(c*t)*(1+(d-c)*t))/((d-c)^2*t^2)
        final IExpr width = F.Subtract(c.equals(a) ? b : a, c);
        return F.Divide(
            F.Times(F.C2,
                F.Subtract(F.Exp(F.Times(c.equals(a) ? b : a, t)),
                    F.Times(F.Exp(F.Times(c, t)), F.Plus(F.C1, F.Times(width, t))))),
            F.Times(F.Sqr(width), F.Sqr(t)));
      }
      // 2*((b-c)*E^(a*t)-(b-a)*E^(c*t)+(c-a)*E^(b*t))/((b-a)*(c-a)*(b-c)*t^2)
      return F.Divide(
          F.Times(F.C2,
              F.Plus(F.Times(F.Subtract(b, c), F.Exp(F.Times(a, t))),
                  F.Times(F.Subtract(a, b), F.Exp(F.Times(c, t))),
                  F.Times(F.Subtract(c, a), F.Exp(F.Times(b, t))))),
          F.Times(F.Subtract(b, a), F.Subtract(c, a), F.Subtract(b, c), F.Sqr(t)));
    }

    /** <code>{min, max, mode}</code> or <code>null</code> if the arguments don't match. */
    private static IExpr[] parameters(IAST dist) {
      if (dist.isAST0()) {
        return new IExpr[] {F.C0, F.C1, F.C1D2};
      }
      if (dist.isAST1() && dist.arg1().isList2()) {
        IAST minMax = (IAST) dist.arg1();
        return new IExpr[] {minMax.arg1(), minMax.arg2(),
            F.Times(F.C1D2, F.Plus(minMax.arg1(), minMax.arg2()))};
      }
      if (dist.isAST2() && dist.arg1().isList2()) {
        IAST minMax = (IAST) dist.arg1();
        return new IExpr[] {minMax.arg1(), minMax.arg2(), dist.arg2()};
      }
      return null;
    }

    /** <code>true</code> for the symmetric forms, where mean/variance have a simpler form. */
    private static boolean isSymmetric(IAST dist) {
      return dist.isAST0() || dist.isAST1();
    }

    @Override
    // CPD-OFF generated distribution formulas with matching boilerplate
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        IExpr a = p[0];
        IExpr b = p[1];
        IExpr c = p[2];
        if (c.equals(a) || c.equals(b)) {
          // one of the pieces is empty, and its formula divides by 0
          final IExpr piece = c.equals(b)
              ? F.Divide(F.Sqr(F.Subtract(F.Slot1, a)), F.Sqr(F.Subtract(b, a)))
              : F.Subtract(F.C1,
                  F.Divide(F.Sqr(F.Subtract(b, F.Slot1)), F.Sqr(F.Subtract(b, a))));
          return callFunction(F.Function(F.Piecewise(F.list(//
              F.list(piece, F.LessEqual(a, F.Slot1, b)), //
              F.list(F.C1, F.Greater(F.Slot1, b))), F.C0)), k);
        }
        // Piecewise({{(# - a)^2/((b - a)*(c - a)), a <= # <= c},
        // {1 - (b - #)^2/((b - a)*(b - c)), c < # <= b}, {1, # > b}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(//
            F.list(F.Divide(F.Sqr(F.Subtract(F.Slot1, a)),
            // CPD-ON
                F.Times(F.Subtract(b, a), F.Subtract(c, a))), F.LessEqual(a, F.Slot1, c)), //
            F.list(
                F.Subtract(F.C1,
                    F.Divide(F.Sqr(F.Subtract(b, F.Slot1)),
                        F.Times(F.Subtract(b, a), F.Subtract(b, c)))),
                F.Inequality(c, S.Less, F.Slot1, S.LessEqual, b)), //
            F.list(F.C1, F.Greater(F.Slot1, b))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        IExpr a = p[0];
        IExpr b = p[1];
        IExpr c = p[2];
        if (k.isInexactNumber() && k.isReal() && c.isNumericFunction(true)) {
          // the probability of the mode: the square root of either piece loses the last digit
          IExpr peak = engine.evalN(F.Divide(F.Subtract(c, a), F.Subtract(b, a)));
          if (peak.isReal() && ((IReal) k).doubleValue() == ((IReal) peak).doubleValue()) {
            return engine.evalN(c);
          }
        }
        // the left piece holds the probability (c - a)/(b - a)
        // ConditionalExpression(Piecewise({{a + Sqrt((b - a)*(c - a)*#), # <= (c - a)/(b - a)}},
        // b - Sqrt((b - a)*(b - c)*(1 - #))), 0 <= # <= 1) &
        return callFunction(F.Function(F.ConditionalExpression(F.Piecewise(F.list(//
            F.list(F.Plus(a, F.Sqrt(F.Times(F.Subtract(b, a), F.Subtract(c, a), F.Slot1))),
                F.LessEqual(F.Slot1, F.Divide(F.Subtract(c, a), F.Subtract(b, a))))), //
            F.Subtract(b,
                F.Sqrt(F.Times(F.Subtract(b, a), F.Subtract(b, c), F.Subtract(F.C1, F.Slot1))))),
            F.LessEqual(F.C0, F.Slot1, F.C1))), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        if (isSymmetric(dist)) {
          // (a + b)/2
          return F.Times(F.C1D2, F.Plus(p[0], p[1]));
        }
        // (a + b + c)/3
        return F.Divide(F.Plus(p[0], p[1], p[2]), F.C3);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return inverseCDF(dist, F.C1D2, EvalEngine.get());
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        if (isSymmetric(dist)) {
          return F.And(F.Element(p[0], S.Reals), F.Element(p[1], S.Reals), F.Greater(p[1], p[0]));
        }
        return F.And(F.Element(p[0], S.Reals), F.Element(p[1], S.Reals),
            F.GreaterEqual(p[1], p[2]), F.LessEqual(p[0], p[2]), F.Greater(p[1], p[0]));
      }
      return F.NIL;
    }

    @Override
    // CPD-OFF generated distribution formulas with matching boilerplate
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        IExpr a = p[0];
        IExpr b = p[1];
        IExpr c = p[2];
        if (c.equals(a) || c.equals(b)) {
          // one of the pieces is empty, and its formula divides by 0
          final IExpr height = c.equals(b) ? F.Subtract(F.Slot1, a) : F.Subtract(b, F.Slot1);
          return callFunction(F.Function(F.Piecewise(
              F.list(F.list(F.Divide(F.Times(F.C2, height), F.Sqr(F.Subtract(b, a))),
                  F.LessEqual(a, F.Slot1, b))),
              F.C0)), k);
        }
        // Piecewise({{(2*(# - a))/((b - a)*(c - a)), a <= # <= c},
        // {(2*(b - #))/((b - a)*(b - c)), c < # <= b}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(//
            F.list(F.Divide(F.Times(F.C2, F.Subtract(F.Slot1, a)),
            // CPD-ON
                F.Times(F.Subtract(b, a), F.Subtract(c, a))), F.LessEqual(a, F.Slot1, c)), //
            F.list(
                F.Divide(F.Times(F.C2, F.Subtract(b, F.Slot1)),
                    F.Times(F.Subtract(b, a), F.Subtract(b, c))),
                F.Inequality(c, S.Less, F.Slot1, S.LessEqual, b))),
            F.C0)), k);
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
    public @AllowNIL IExpr standardDeviation(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p != null && isSymmetric(dist)) {
        // (b - a)/(2*Sqrt(6))
        return F.Divide(F.Subtract(p[1], p[0]), F.Times(F.C2, F.Sqrt(F.C6)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        IExpr a = p[0];
        IExpr b = p[1];
        IExpr c = p[2];
        if (isSymmetric(dist)) {
          // (b - a)^2/24
          return F.Divide(F.Sqr(F.Subtract(b, a)), F.ZZ(24));
        }
        // (a^2 - a*b + b^2 - a*c - b*c + c^2)/18
        return F.Divide(F.Plus(F.Sqr(a), F.Times(F.CN1, a, b), F.Sqr(b), F.Times(F.CN1, a, c),
            F.Times(F.CN1, b, c), F.Sqr(c)), F.ZZ(18));
      }
      return F.NIL;
    }
  }

  /**
   * <code>HalfNormalDistribution(theta)</code> - the half-normal distribution with the density
   * <code>2*theta/Pi*Exp(-x^2*theta^2/Pi)</code> for <code>x &gt;= 0</code> and the mean
   * <code>1/theta</code>: the absolute value of a normal variate with the mean 0 and the standard
   * deviation <code>Sqrt(Pi/2)/theta</code>.
   */
  private static final class HalfNormalDistribution extends AbstractEvaluator implements ICDF,
      IContinuousDistribution, IPDF, IStatistics, IRandomVariate, ICentralMoment {

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr t = dist.arg1();
        // Piecewise({{Erf((#*t)/Sqrt(Pi)), # > 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(
            F.list(F.list(F.Erf(F.Divide(F.Times(F.Slot1, t), F.Sqrt(F.Pi))),
                F.Greater(F.Slot1, F.C0))),
            F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      if (dist.isAST1() && m.isInteger() && !m.isNegative()) {
        int order = m.toIntDefault();
        if (order >= 0 && order <= 64) {
          // Sum(Binomial(m, j)*E[X^j]*(-Mean)^(m-j), {j, 0, m})
          IExpr mean = mean(dist);
          IASTAppendable sum = F.PlusAlloc(order + 1);
          for (int j = 0; j <= order; j++) {
            sum.append(F.Times(F.Binomial(F.ZZ(order), F.ZZ(j)), rawMoment(dist.arg1(), F.ZZ(j)),
                F.Power(F.Negate(mean), F.ZZ(order - j))));
          }
          // a single fraction over t^m, (-1 + Pi/2)/t^2 for m == 2
          return F.Together(sum);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr t = dist.arg1();
        // ConditionalExpression(Piecewise({{(Sqrt(Pi)*InverseErf(#))/t, 0 < # < 1},
        // {0, # <= 0}}, Infinity), 0 <= # <= 1) &
        return callFunction(
            quantileFunction(F.Divide(F.Times(F.Sqrt(F.Pi), F.InverseErf(F.Slot1)), t), F.C0), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      if (dist.isAST1()) {
        // (-12 - 4*Pi + 3*Pi^2)/(-2 + Pi)^2
        return F.Divide(F.Plus(F.ZZ(-12), F.Times(F.CN4, F.Pi), F.Times(F.C3, F.Sqr(F.Pi))),
            F.Sqr(F.Plus(F.CN2, F.Pi)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      // 1/t
      return dist.isAST1() ? F.Power(dist.arg1(), F.CN1) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      // (Sqrt(Pi)*InverseErf(1/2))/t
      return dist.isAST1()
          ? F.Divide(F.Times(F.Sqrt(F.Pi), F.InverseErf(F.C1D2)), dist.arg1())
          : F.NIL;
    }

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr n) {
      if (dist.isAST1() && n.isInteger() && !n.isNegative()) {
        return rawMoment(dist.arg1(), n);
      }
      return F.NIL;
    }

    /** The <code>n</code>-th raw moment <code>Pi^((n-1)/2)*Gamma((n+1)/2)/t^n</code>. */
    private static IExpr rawMoment(IExpr t, IExpr n) {
      return F.Times(F.Power(F.Pi, F.Times(F.C1D2, F.Plus(n, F.CN1))),
          F.Gamma(F.Times(F.C1D2, F.Plus(n, F.C1))), F.Power(t, F.Negate(n)));
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      return dist.isAST1() ? F.Greater(dist.arg1(), F.C0) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr t = dist.arg1();
        // Piecewise({{(2*t)/(E^((#^2*t^2)/Pi)*Pi), # > 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(
            F.Divide(F.Times(F.C2, t),
                F.Times(F.Exp(F.Divide(F.Times(F.Sqr(F.Slot1), F.Sqr(t)), F.Pi)), F.Pi)),
            F.Greater(F.Slot1, F.C0))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST1()) {
        double t = dist.arg1().evalfNaN();
        if (t > 0.0 && Double.isFinite(t)) {
          // the Hipparchus distribution takes the standard deviation Sqrt(Pi/2)/t of the
          // normal distribution which is folded at 0
          RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
          double[] vector = rdg.nextDeviates(
              new org.hipparchus.distribution.continuous.HalfNormalDistribution(
                  Math.sqrt(0.5 * Math.PI) / t),
              size);
          return new ASTRealVector(vector, false);
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST1()) {
        // (Sqrt(2)*(4 - Pi))/(-2 + Pi)^(3/2)
        return F.Divide(F.Times(F.CSqrt2, F.Subtract(F.C4, F.Pi)),
            F.Power(F.Plus(F.CN2, F.Pi), F.QQ(3L, 2L)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST1()) {
        // (-2 + Pi)/(2*t^2)
        return F.Divide(F.Plus(F.CN2, F.Pi), F.Times(F.C2, F.Sqr(dist.arg1())));
      }
      return F.NIL;
    }
  }

  /**
   * <code>MaxwellDistribution(sigma)</code> - the Maxwell(-Boltzmann) distribution.
   */
  private static final class MaxwellDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr s = dist.arg1();
        // Piecewise({{Erf(#/(Sqrt(2)*s)) - (Sqrt(2/Pi)*#)/(E^(#^2/(2*s^2))*s), # > 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Subtract(F.Erf(F.Divide(F.Slot1, F.Times(F.CSqrt2, s))),
                F.Divide(F.Times(F.Sqrt(F.Divide(F.C2, F.Pi)), F.Slot1),
                    F.Times(F.Exp(F.Divide(F.Sqr(F.Slot1), F.Times(F.C2, F.Sqr(s)))), s))),
            F.Greater(F.Slot1, F.C0))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr s = dist.arg1();
        // the distribution of s*Sqrt(2*X) for X gamma distributed with shape 3/2:
        // ConditionalExpression(Piecewise({{Sqrt(2)*s*Sqrt(InverseGammaRegularized(3/2, 0, #)),
        // 0 < # < 1}, {0, # <= 0}}, Infinity), 0 <= # <= 1)&
        IAST function = quantileFunction(
            F.Times(F.CSqrt2, s, F.Sqrt(F.InverseGammaRegularized(F.C3D2, F.C0, F.Slot1))),
            F.C0);
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr inverseSurvivalFunction(IAST dist, IExpr q, EvalEngine engine) {
      if (dist.isAST1() && q.isReal() && q.isPositive() && ((IReal) q).isLT(F.C1)) {
        // Sqrt(2)*s*Sqrt(InverseGammaRegularized(3/2, q))
        return F.Times(F.CSqrt2, dist.arg1(), F.Sqrt(F.InverseGammaRegularized(F.C3D2, q)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      // 2*Sqrt(2/Pi)*s
      return dist.isAST1() ? F.Times(F.C2, F.Sqrt(F.Divide(F.C2, F.Pi)), dist.arg1()) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST1()) {
        return F.Times(dist.arg1(),
            F.Sqrt(F.Times(F.C2, F.InverseGammaRegularized(F.C3D2, F.C1D2))));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      return dist.isAST1() ? F.Greater(dist.arg1(), F.C0) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr s = dist.arg1();
        // Piecewise({{(Sqrt(2/Pi)*#^2)/(E^(#^2/(2*s^2))*s^3), # > 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Divide(F.Times(F.Sqrt(F.Divide(F.C2, F.Pi)), F.Sqr(F.Slot1)), F
                .Times(F.Exp(F.Divide(F.Sqr(F.Slot1), F.Times(F.C2, F.Sqr(s)))), F.Power(s, F.C3))),
            F.Greater(F.Slot1, F.C0))), F.C0)), k);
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
      if (dist.isAST1()) {
        // ((3*Pi - 8)*s^2)/Pi
        return F.Divide(F.Times(F.Plus(F.CN8, F.Times(F.C3, F.Pi)), F.Sqr(dist.arg1())), F.Pi);
      }
      return F.NIL;
    }
  }

  /**
   * <code>WignerSemicircleDistribution(r)</code> or <code>WignerSemicircleDistribution(a, r)</code>
   * - the Wigner semicircle distribution.
   */
  private static final class WignerSemicircleDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    /** <code>{center, radius}</code> */
    private static IExpr[] parameters(IAST dist) {
      if (dist.isAST1()) {
        return new IExpr[] {F.C0, dist.arg1()};
      }
      if (dist.isAST2()) {
        return new IExpr[] {dist.arg1(), dist.arg2()};
      }
      return null;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        IExpr a = p[0];
        IExpr r = p[1];
        IExpr z = F.Subtract(F.Slot1, a);
        // Piecewise({{1/2 + (z*Sqrt(1 - z^2/r^2))/(Pi*r) + ArcSin(z/r)/Pi, a - r < # < a + r},
        // {1, # >= a + r}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(//
            F.list(
                F.Plus(F.C1D2,
                    F.Divide(F.Times(z, F.Sqrt(F.Subtract(F.C1, F.Divide(F.Sqr(z), F.Sqr(r))))),
                        F.Times(F.Pi, r)),
                    F.Divide(F.ArcSin(F.Divide(z, r)), F.Pi)),
                F.Less(F.Subtract(a, r), F.Slot1, F.Plus(a, r))), //
            F.list(F.C1, F.GreaterEqual(F.Slot1, F.Plus(a, r)))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    /**
     * The quantile has no closed form. The exact probabilities <code>0, 1/2, 1</code> give the
     * ends and the center of the support, a numeric probability or numeric parameters the root of
     * the CDF.
     */
    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p == null || k.isNIL()) {
        return F.NIL;
      }
      if (k.isList()) {
        return ((IAST) k).map(q -> F.InverseCDF(dist, q), 1);
      }
      IExpr a = p[0];
      IExpr r = p[1];
      if (!k.isReal()) {
        return F.NIL;
      }
      IReal q = (IReal) k;
      if (q.isLT(F.C0) || q.isGT(F.C1)) {
        return S.Undefined;
      }
      if (q.isZero() && !q.isInexactNumber()) {
        return F.Subtract(a, r);
      }
      if (q.isOne() && !q.isInexactNumber()) {
        return F.Plus(a, r);
      }
      if (q.equals(F.C1D2)) {
        return a;
      }
      if (!q.isInexactNumber() && !a.isInexactNumber() && !r.isInexactNumber()) {
        return F.NIL;
      }
      double aDouble = a.evalfNaN();
      double rDouble = r.evalfNaN();
      if (Double.isNaN(aDouble) || Double.isNaN(rDouble) || rDouble <= 0.0) {
        return F.NIL;
      }
      return F.num(aDouble + rDouble * standardQuantile(q.evalf()));
    }

    // CPD-OFF generated distribution formulas with matching boilerplate
    /**
     * The quantile of the semicircle on <code>[-1, 1]</code>. With <code>z = Sin(phi/2)</code>
     * the CDF is <code>1/2 + (phi + Sin(phi))/(2*Pi)</code>, so <code>phi</code> is the root of
     * the increasing function <code>phi + Sin(phi) - 2*Pi*(q - 1/2)</code> in
     * <code>[-Pi, Pi]</code>, found by bisection down to adjacent machine numbers.
     */
    private static double standardQuantile(double q) {
      double c = 2.0 * Math.PI * (q - 0.5);
      double lo = -Math.PI;
      double hi = Math.PI;
      for (int i = 0; i < 200; i++) {
        double mid = 0.5 * (lo + hi);
        if (mid <= lo || mid >= hi) {
          break;
        }
        if (mid + Math.sin(mid) < c) {
          lo = mid;
        } else {
          hi = mid;
        }
      }
      return Math.sin(0.25 * (lo + hi));
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? p[0] : F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? p[0] : F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? F.Greater(p[1], F.C0) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        IExpr a = p[0];
        IExpr r = p[1];
        IExpr z = F.Subtract(F.Slot1, a);
        // Piecewise({{(2*Sqrt(1 - z^2/r^2))/(Pi*r), a - r < # < a + r}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Divide(F.Times(F.C2, F.Sqrt(F.Subtract(F.C1, F.Divide(F.Sqr(z), F.Sqr(r))))),
                F.Times(F.Pi, r)),
            F.Less(F.Subtract(a, r), F.Slot1, F.Plus(a, r)))), F.C0)), k);
      }
      return F.NIL;
    }
    // CPD-ON

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? F.C0 : F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IExpr[] p = parameters(dist);
      // r^2/4
      return p != null ? F.Divide(F.Sqr(p[1]), F.C4) : F.NIL;
    }
  }

  /**
   * <code>MarchenkoPasturDistribution(lambda)</code> or
   * <code>MarchenkoPasturDistribution(lambda, sigma)</code> - the distribution of the eigenvalues
   * of a large random covariance matrix with the ratio <code>lambda</code> and the variance
   * <code>sigma^2</code> of its entries.
   */
  private static final class MarchenkoPasturDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    /** <code>{lambda, sigma}</code> */
    private static IExpr[] parameters(IAST dist) {
      if (dist.isAST2()) {
        return new IExpr[] {dist.arg1(), dist.arg2()};
      }
      return null;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p == null || !p[0].isRealResult()) {
        return F.NIL;
      }
      final IExpr lambda = p[0];
      final IExpr variance = F.Sqr(p[1]);
      final IExpr z = F.Divide(F.Slot1, variance);
      final IExpr sum = F.Plus(F.C1, lambda);
      final IExpr lower = F.Times(variance, F.Sqr(F.Subtract(F.C1, F.Sqrt(lambda))));
      final IExpr upper = F.Times(variance, F.Sqr(F.Plus(F.C1, F.Sqrt(lambda))));
      // for lambda > 1 the probability 1-1/lambda lies at 0
      final boolean isAtom = engine.evalTrue(F.Greater(lambda, F.C1));
      final IExpr difference =
          isAtom ? F.Subtract(lambda, F.C1) : F.Subtract(F.C1, lambda);
      final IExpr root = F.Sqrt(F.Subtract(F.Times(F.C4, lambda), F.Sqr(F.Subtract(z, sum))));
      final IASTAppendable terms = F.PlusAlloc(4);
      terms.append(isAtom ? F.Negate(S.Pi) : F.Times(lambda, S.Pi));
      terms.append(root);
      terms.append(F.Times(F.CN1, sum, F.ArcTan(F.Divide(F.Subtract(sum, z), root))));
      if (!engine.evalTrue(F.Equal(lambda, F.C1))) {
        terms.append(F.Times(F.CN1, difference,
            F.ArcTan(F.Divide(F.Subtract(F.Times(sum, z), F.Sqr(difference)),
                F.Times(difference, root)))));
      }
      final IExpr part = F.Divide(terms, F.Times(F.C2, S.Pi, lambda));
      final IASTAppendable rows = F.ListAlloc(3);
      rows.append(
          F.list(isAtom ? F.Plus(F.C1, part) : part, F.Less(lower, F.Slot1, upper)));
      rows.append(F.list(F.C1, F.GreaterEqual(F.Slot1, upper)));
      if (isAtom) {
        rows.append(F.list(F.Subtract(F.C1, F.Power(lambda, F.CN1)),
            F.LessEqual(F.C0, F.Slot1, lower)));
      }
      return callFunction(F.Function(F.Piecewise(rows, F.C0)), k);
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        // the scale sigma is 1 by default
        return F.binaryAST2(S.MarchenkoPasturDistribution, ast.arg1(), F.C1);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? F.Sqr(p[1]) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? F.And(F.Greater(p[0], F.C0), F.Greater(p[1], F.C0)) : F.NIL;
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
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p == null || !p[0].isReal() || ((IReal) p[0]).isGT(F.C1)) {
        // for lambda > 1 a part of the mass lies at 0, so the density is only that of a
        // known lambda <= 1
        return F.NIL;
      }
      IExpr lambda = p[0];
      IExpr variance = F.Sqr(p[1]);
      // the support from sigma^2*(1-Sqrt(lambda))^2 to sigma^2*(1+Sqrt(lambda))^2
      IExpr lower = F.Times(variance, F.Sqr(F.Subtract(F.C1, F.Sqrt(lambda))));
      IExpr upper = F.Times(variance, F.Sqr(F.Plus(F.C1, F.Sqrt(lambda))));
      // Piecewise({{Sqrt((upper-#)*(#-lower))/(2*Pi*lambda*sigma^2*#), lower <= # <= upper}}, 0)&
      return callFunction(F.Function(F.Piecewise(F.list(F.list(
          F.Divide(F.Sqrt(F.Times(F.Subtract(upper, F.Slot1), F.Subtract(F.Slot1, lower))),
              F.Times(F.C2, F.Pi, lambda, variance, F.Slot1)),
          F.LessEqual(lower, F.Slot1, upper))), F.C0)), k);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IExpr[] p = parameters(dist);
      // lambda*sigma^4
      return p != null ? F.Times(p[0], F.Power(p[1], F.C4)) : F.NIL;
    }
  }

  /**
   * The quantile function with <code>value</code> between <code>0</code> and <code>1</code> and the
   * ends <code>low</code> and <code>high</code> of the support.
   */
  private static IAST quantileFunction(IExpr value, IExpr low, IExpr high) {
    return F.Function(F.ConditionalExpression(
        F.Piecewise(F.list(F.list(value, F.Less(F.C0, F.Slot1, F.C1)),
            F.list(low, F.LessEqual(F.Slot1, F.C0))), high),
        F.LessEqual(F.C0, F.Slot1, F.C1)));
  }

  /**
   * <code>SechDistribution()</code> or <code>SechDistribution(mu, sigma)</code> - the hyperbolic
   * secant distribution.
   */
  // CPD-OFF generated distribution formulas with matching boilerplate
  private static final class SechDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    /** <code>{location, scale}</code> */
    private static IExpr[] parameters(IAST dist) {
      if (dist.isAST0()) {
        return new IExpr[] {F.C0, F.C1};
      }
      if (dist.isAST2()) {
        return new IExpr[] {dist.arg1(), dist.arg2()};
      }
      return null;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        // (2*ArcTan(E^((Pi*(# - m))/(2*s))))/Pi &
        IExpr z = F.Divide(F.Times(F.Pi, F.Subtract(F.Slot1, p[0])), F.Times(F.C2, p[1]));
        // CPD-ON
        return callFunction(F.Function(F.Divide(F.Times(F.C2, F.ArcTan(F.Exp(z))), F.Pi)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        // the standard form of the distribution, location 0 and scale 1
        return F.binaryAST2(ast.topHead(), F.C0, F.C1);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }

    // CPD-OFF generated distribution formulas with matching boilerplate
    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        // m + 2*s*Log(Tan(Pi*#/2))/Pi &
        IExpr value = F.Plus(p[0], F.Divide(
            F.Times(F.C2, p[1], F.Log(F.Tan(F.Times(F.C1D2, S.Pi, F.Slot1)))), S.Pi));
        return callFunction(quantileFunction(value, F.CNInfinity, F.CInfinity), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? p[0] : F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? p[0] : F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? F.Greater(p[1], F.C0) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        // Sech((Pi*(# - m))/(2*s))/(2*s) &
        IExpr z = F.Divide(F.Times(F.Pi, F.Subtract(F.Slot1, p[0])), F.Times(F.C2, p[1]));
        return callFunction(F.Function(F.Divide(F.Sech(z), F.Times(F.C2, p[1]))), k);
      }
      return F.NIL;
    }
    // CPD-ON

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? F.C0 : F.NIL;
    }

    @Override
    public @AllowNIL IExpr standardDeviation(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? p[1] : F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? F.Sqr(p[1]) : F.NIL;
    }
  }

  /**
   * <code>MoyalDistribution()</code> or <code>MoyalDistribution(mu, sigma)</code> - the Moyal
   * distribution.
   */
  // CPD-OFF generated distribution formulas with matching boilerplate
  private static final class MoyalDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    /** <code>{location, scale}</code> */
    private static IExpr[] parameters(IAST dist) {
      if (dist.isAST0()) {
        return new IExpr[] {F.C0, F.C1};
      }
      if (dist.isAST2()) {
        return new IExpr[] {dist.arg1(), dist.arg2()};
      }
      return null;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        // Erfc(1/(Sqrt(2)*E^((# - m)/(2*s)))) &
        IExpr z = F.Divide(F.Subtract(F.Slot1, p[0]), F.Times(F.C2, p[1]));
        // CPD-ON
        return callFunction(F.Function(F.Erfc(F.Divide(F.C1, F.Times(F.CSqrt2, F.Exp(z))))), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        // the standard form of the distribution, location 0 and scale 1
        return F.binaryAST2(ast.topHead(), F.C0, F.C1);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        // m - s*Log(2*InverseErfc(#)^2) for 0 < # < 1
        IExpr quantile = F.Subtract(p[0],
            F.Times(p[1], F.Log(F.Times(F.C2, F.Sqr(F.InverseErfc(F.Slot1))))));
        return callFunction(quantileFunction(quantile, F.CNInfinity), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        // m + s*(EulerGamma + Log(2))
        return F.Plus(p[0], F.Times(p[1], F.Plus(S.EulerGamma, F.Log(F.C2))));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? F.Greater(p[1], F.C0) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        IExpr m = p[0];
        IExpr s = p[1];
        // E^(-(1/2)*E^(-((# - m)/s)) - (# - m)/(2*s))/(Sqrt(2*Pi)*s) &
        IExpr z = F.Divide(F.Subtract(F.Slot1, m), s);
        return callFunction(F.Function(
            F.Divide(F.Exp(F.Subtract(F.Times(F.CN1D2, F.Exp(F.Negate(z))), F.Times(F.C1D2, z))),
                F.Times(F.Sqrt(F.Times(F.C2, F.Pi)), s))),
            k);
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
      IExpr[] p = parameters(dist);
      // (Pi^2*s^2)/2
      return p != null ? F.Divide(F.Times(F.Sqr(F.Pi), F.Sqr(p[1])), F.C2) : F.NIL;
    }
  }

  /**
   * <code>LogLogisticDistribution(gamma, sigma)</code> - the log-logistic (Fisk) distribution.
   */
  /**
   * <code>LogisticDistribution(a, b)</code> - the logistic distribution with mean <code>a</code>
   * and scale parameter <code>b</code>. <code>LogisticDistribution()</code> is equivalent to
   * <code>LogisticDistribution(0, 1)</code>.
   */
  /**
   * <code>SkewNormalDistribution(mu, sigma, alpha)</code> - the skew-normal distribution with location
   * <code>mu</code>, scale <code>sigma</code> and shape <code>alpha</code>.
   * <code>SkewNormalDistribution(alpha)</code> is <code>SkewNormalDistribution(0, 1, alpha)</code>.
   */
  private static final class SkewNormalDistribution extends AbstractEvaluator
      implements ICDF, ICentralMoment, IContinuousDistribution, IPDF, IRandomVariate, IStatistics {

    /** <code>{mu, sigma, alpha}</code>, or <code>null</code> for a wrong number of arguments. */
    private static IExpr[] parameters(IAST dist) {
      if (dist.isAST1()) {
        return new IExpr[] {F.C0, F.C1, dist.arg1()};
      }
      if (dist.isAST3()) {
        return new IExpr[] {dist.arg1(), dist.arg2(), dist.arg3()};
      }
      return null;
    }

    /** <code>Pi + (Pi-2)*alpha^2</code> */
    private static IExpr shapeDenominator(IExpr alpha) {
      return F.Plus(S.Pi, F.Times(F.Plus(F.CN2, S.Pi), F.Sqr(alpha)));
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p == null) {
        return F.NIL;
      }
      // 1/2*Erfc((mu-#)/(Sqrt(2)*sigma)) - 2*OwenT((#-mu)/sigma, alpha) &
      IExpr z = F.Divide(F.Subtract(F.Slot1, p[0]), p[1]);
      return callFunction(F.Function(F.Subtract(
          F.Times(F.C1D2, F.Erfc(F.Times(F.CN1, F.C1DSqrt2, z))),
          F.Times(F.C2, F.binaryAST2(S.OwenT, z, p[2])))), x);
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public IAST checkParameters(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p == null) {
        return F.NIL;
      }
      if (p[1].isReal() && !p[1].isPositive()) {
        // Parameter `1` at position `2` in `3` is expected to be positive.
        Errors.printMessage(S.SkewNormalDistribution, "posprm", F.list(p[1], F.C2, dist),
            EvalEngine.get());
        return F.NIL;
      }
      return dist;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return ast.isAST1() ? F.ternaryAST3(S.SkewNormalDistribution, F.C0, F.C1, ast.arg1())
          : F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    /**
     * The quantile of a machine probability, or of any probability in numeric mode, found by
     * Brent's method on <code>CDF</code>. Arbitrary-precision input refines the machine quantile by
     * Newton steps at its precision. Exact input stays unevaluated.
     */
    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p == null || !k.isReal() || !p[0].isReal() || !p[1].isReal() || !p[2].isReal()) {
        return F.NIL;
      }
      boolean numeric = engine.isNumericMode() || k.isInexactNumber() || p[0].isInexactNumber()
          || p[1].isInexactNumber() || p[2].isInexactNumber();
      if (!numeric) {
        return F.NIL;
      }
      // the precision of the result is that of its least precise argument: a machine number
      // anywhere gives a machine quantile, exact arguments the precision N(expr, p) asks for
      long precision = Long.MAX_VALUE;
      for (IExpr arg : new IExpr[] {k, p[0], p[1], p[2]}) {
        if (arg instanceof ApfloatNum) {
          precision = Math.min(precision, ((ApfloatNum) arg).precision());
        } else if (arg.isInexactNumber()) {
          precision = 0;
        }
      }
      if (precision == Long.MAX_VALUE) {
        precision = engine.getRequestedPrecision();
      }
      if (precision <= ParserConfig.MACHINE_PRECISION) {
        precision = 0;
      }
      double probability = k.evalf();
      double mu = p[0].evalf();
      double sigma = p[1].evalf();
      double alpha = p[2].evalf();
      if (!(sigma > 0) || !(probability >= 0.0 && probability <= 1.0)) {
        return F.NIL;
      }
      if (probability == 0.0) {
        return F.CNInfinity;
      }
      if (probability == 1.0) {
        return F.CInfinity;
      }
      // the standardized CDF Erfc(-z/Sqrt(2))/2 - 2*OwenT(z, alpha) minus the probability
      UnivariateFunction excess = z -> 0.5 * org.hipparchus.special.Erf.erfc(-z / Math.sqrt(2.0))
          - 2.0 * OwenTFunction.value(z, alpha) - probability;
      double lo = -1.0;
      double hi = 1.0;
      for (int i = 0; i < 64 && excess.value(lo) > 0.0; i++) {
        lo *= 2.0;
      }
      for (int i = 0; i < 64 && excess.value(hi) < 0.0; i++) {
        hi *= 2.0;
      }
      if (excess.value(lo) > 0.0 || excess.value(hi) < 0.0) {
        return F.NIL;
      }
      double z = new BrentSolver(2.0e-16, 1.0e-18).solve(500, excess, lo, hi);
      if (precision > 0) {
        return refinedQuantile(z, k, p, precision, engine);
      }
      return F.num(mu + sigma * z);
    }

    /**
     * <code>mu + sigma*z</code> with the standardized quantile <code>z</code> refined by Newton
     * steps on <code>Erfc(-z/Sqrt(2))/2 - 2*OwenT(z, alpha) == k</code>, whose derivative is
     * <code>E^(-z^2/2)*Erfc(-alpha*z/Sqrt(2))/Sqrt(2*Pi)</code>.
     */
    private static @AllowNIL IExpr refinedQuantile(double z0, IExpr k, IExpr[] p, long precision,
        EvalEngine engine) {
      // a few guard digits for the steps
      IExpr digits = F.ZZ(precision + 5);
      IExpr alpha = p[2];
      IExpr z = ApfloatNum.valueOf(Double.toString(z0), precision + 5);
      for (int i = 0; i < 8; i++) {
        engine.checkTimeLimit();
        IExpr excess = F.Subtract(
            F.Subtract(F.Times(F.C1D2, F.Erfc(F.Times(F.CN1, F.C1DSqrt2, z))),
                F.Times(F.C2, F.binaryAST2(S.OwenT, z, alpha))),
            k);
        IExpr density = F.Times(F.Exp(F.Times(F.CN1D2, F.Sqr(z))),
            F.Power(F.Times(F.C2, S.Pi), F.CN1D2),
            F.Erfc(F.Times(F.CN1, F.C1DSqrt2, alpha, z)));
        IExpr step = engine.evaluate(F.N(F.Divide(excess, density), digits));
        if (!step.isReal()) {
          return F.NIL;
        }
        z = engine.evaluate(F.N(F.Subtract(z, step), digits));
        double tolerance = Math.pow(10.0, -precision - 2) * (1.0 + Math.abs(z0));
        if (step.isZero() || step.abs().evalf() < tolerance) {
          break;
        }
      }
      return engine.evaluate(F.N(F.Plus(p[0], F.Times(p[1], z)), F.ZZ(precision)));
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p == null) {
        return F.NIL;
      }
      // 3 + (8*(Pi-3)*alpha^4)/(Pi + (Pi-2)*alpha^2)^2
      return F.Plus(F.C3, F.Times(F.C8, F.Plus(F.CN3, S.Pi), F.Power(p[2], F.C4),
          F.Power(shapeDenominator(p[2]), F.CN2)));
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p == null) {
        return F.NIL;
      }
      // mu + (Sqrt(2/Pi)*alpha*sigma)/Sqrt(1+alpha^2)
      return F.Plus(p[0], F.Times(F.Sqrt(F.Times(F.C2, F.Power(S.Pi, F.CN1))), p[2], p[1],
          F.Power(F.Plus(F.C1, F.Sqr(p[2])), F.CN1D2)));
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p == null) {
        return F.NIL;
      }
      return F.And(F.Element(p[0], S.Reals), F.Greater(p[1], F.C0), F.Element(p[2], S.Reals));
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr x, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p == null) {
        return F.NIL;
      }
      // E^(-(#-mu)^2/(2*sigma^2))*Erfc(-(alpha*(#-mu))/(Sqrt(2)*sigma))/(Sqrt(2*Pi)*sigma) &
      IExpr z = F.Divide(F.Subtract(F.Slot1, p[0]), p[1]);
      return callFunction(F.Function(F.Times(F.Exp(F.Times(F.CN1D2, F.Sqr(z))),
          F.Erfc(F.Times(F.CN1, F.C1DSqrt2, p[2], z)),
          F.Power(F.Times(F.Sqrt(F.Times(F.C2, S.Pi)), p[1]), F.CN1))), x);
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      IExpr[] p = parameters(dist);
      if (p == null) {
        return F.NIL;
      }
      double mu = p[0].evalfNaN();
      double sigma = p[1].evalfNaN();
      double alpha = p[2].evalfNaN();
      if (Double.isNaN(mu) || Double.isNaN(sigma) || Double.isNaN(alpha) || sigma <= 0.0) {
        return F.NIL;
      }
      // delta*|U0| + Sqrt(1-delta^2)*U1 for independent standard normal U0, U1
      double delta = alpha / Math.sqrt(1.0 + alpha * alpha);
      double complement = Math.sqrt(1.0 - delta * delta);
      double[] vector = new double[size];
      for (int i = 0; i < size; i++) {
        double z = delta * Math.abs(random.nextGaussian()) + complement * random.nextGaussian();
        vector[i] = mu + sigma * z;
      }
      return new ASTRealVector(vector, false);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p == null) {
        return F.NIL;
      }
      // (Sqrt(2)*(4-Pi)*alpha^3)/(Pi + (Pi-2)*alpha^2)^(3/2)
      return F.Times(F.CSqrt2, F.Subtract(F.C4, S.Pi), F.Power(p[2], F.C3),
          F.Power(shapeDenominator(p[2]), F.QQ(-3, 2)));
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p == null) {
        return F.NIL;
      }
      // (1 - (2*alpha^2)/(Pi*(1+alpha^2)))*sigma^2
      return F.Times(F.Subtract(F.C1, F.Times(F.C2, F.Sqr(p[2]),
          F.Power(F.Times(S.Pi, F.Plus(F.C1, F.Sqr(p[2]))), F.CN1))), F.Sqr(p[1]));
    }
  }

  private static final class LogisticDistribution extends AbstractEvaluator
      implements ICDF, ICentralMoment, IContinuousDistribution, IGeneratingFunction, IPDF,
      IRandomVariate, IStatistics {

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST0()) {
        if (!engine.isArbitraryMode() && k.isNumericArgument(true)) {
          double kDouble = k.evalfNaN();
          if (!Double.isNaN(kDouble)) {
            try {
              return F.num(1.0 / (1.0 + Math.exp(-kDouble)));
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
            }
          }
        }
        // 1/(1 + E^(-#)) &
        return callFunction(F.Function(F.Power(F.Plus(F.C1, F.Exp(F.Negate(F.Slot1))), F.CN1)), k);
      } else if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr value = machineValue(a, b, k, engine,
            (aDouble, bDouble, kDouble) -> 1.0 / (1.0 + Math.exp((aDouble - kDouble) / bDouble)));
        if (value.isPresent()) {
          return value;
        }
        // 1/(1 + E^((a - #)/b)) &
        return callFunction(
            F.Function(F.Power(F.Plus(F.C1, F.Exp(F.Divide(F.Subtract(a, F.Slot1), b))), F.CN1)),
            k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      // no simple closed form for a general order
      return F.NIL;
    }

    @Override
    public IAST checkParameters(IAST dist) {
      if (dist.isAST0()) {
        return dist;
      }
      if (dist.isAST2()) {
        IExpr b = dist.arg2();
        if (b.isReal() && !b.isPositive()) {
          // Parameter `1` at position `2` in `3` is expected to be positive.
          Errors.printMessage(S.LogisticDistribution, "posprm", F.list(b, F.C2, dist),
              EvalEngine.get());
          return F.NIL;
        }
        return dist;
      // CPD-OFF generated distribution formulas with matching boilerplate
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // 0 or 2 args
      if (ast.isAST0()) {
        // the standard form of the distribution, location 0 and scale 1
        return F.binaryAST2(ast.topHead(), F.C0, F.C1);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST0()) {
        IExpr value = locationScaleQuantile(F.C0, F.C1, k, engine, p -> Math.log(p / (1.0 - p)));
        if (value.isPresent()) {
        // CPD-ON
          return value;
        }
        // ConditionalExpression(Piecewise({{Log(#/(1 - #)), 0 < # < 1}, {-Infinity, # <= 0}},
        // Infinity), 0 <= # <= 1) &
        return callFunction(F.Function(F.ConditionalExpression(
            F.Piecewise(F.list(
                // CPD-OFF generated distribution formulas with matching boilerplate
                F.list(F.Log(F.Divide(F.Slot1, F.Subtract(F.C1, F.Slot1))),
                    F.Less(F.C0, F.Slot1, F.C1)),
                F.list(F.Negate(F.oo), F.LessEqual(F.Slot1, F.C0))), F.oo),
            F.LessEqual(F.C0, F.Slot1, F.C1))), k);
      } else if (dist.isAST2()) {
      // CPD-ON
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr value = locationScaleQuantile(a, b, k, engine, p -> Math.log(p / (1.0 - p)));
        if (value.isPresent()) {
          return value;
        }
        // ConditionalExpression(Piecewise({{a + b*Log(#/(1 - #)), 0 < # < 1}, {-Infinity, # <= 0}},
        // Infinity), 0 <= # <= 1) &
        return callFunction(
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(
                        F.list(
                            F.list(
                                F.Plus(a,
                                    F.Times(b,
                                        // CPD-OFF generated distribution formulas
                                        F.Log(F.Divide(F.Slot1, F.Subtract(F.C1, F.Slot1))))),
                                F.Less(F.C0, F.Slot1, F.C1)),
                            F.list(F.Negate(F.oo), F.LessEqual(F.Slot1, F.C0))),
                        F.oo),
                    F.LessEqual(F.C0, F.Slot1, F.C1))),
                    // CPD-ON
            k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      if (dist.isAST0() || dist.isAST2()) {
        // 3 + 6/5
        return F.QQ(21, 5);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST0()) {
        return F.C0;
      }
      if (dist.isAST2()) {
        return dist.arg1();
      }
      return F.NIL;
    }

    @Override
    public IExpr median(IAST dist) {
      return mean(dist);
    }

    @Override
    public @AllowNIL IExpr mgf(IAST dist, IExpr t, EvalEngine engine) {
      // the Gamma function form is used, because it evaluates to 1 for t == 0 and can be
      // differentiated symbolically;
      // Gamma(1 - b*t)*Gamma(1 + b*t) == (Pi*b*t)/Sin(Pi*b*t)
      if (dist.isAST0()) {
        // Gamma(1 - t)*Gamma(1 + t)
        return F.Times(F.Gamma(F.Subtract(F.C1, t)), F.Gamma(F.Plus(F.C1, t)));
      }
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // E^(a*t)*Gamma(1 - b*t)*Gamma(1 + b*t)
        return F.Times(F.Exp(F.Times(a, t)), F.Gamma(F.Subtract(F.C1, F.Times(b, t))),
            F.Gamma(F.Plus(F.C1, F.Times(b, t))));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr n) {
      int order = n.toIntDefault();
      if (order == 0) {
        return F.C1;
      }
      if (order == 1) {
        return mean(dist);
      }
      if (order == 2) {
        IExpr mean = mean(dist);
        IExpr variance = variance(dist);
        if (mean.isPresent() && variance.isPresent()) {
          // E[X^2] == Mean^2 + Variance
          return F.Plus(F.Sqr(mean), variance);
        }
      }
      // no simple closed form for a general order
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST2()) {
        return F.And(F.Element(dist.arg1(), S.Reals), F.Greater(dist.arg2(), F.C0));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST0()) {
        // E^(-#)/(1 + E^(-#))^2 &
        return callFunction(
            F.Function(
                F.Divide(F.Exp(F.Negate(F.Slot1)), F.Sqr(F.Plus(F.C1, F.Exp(F.Negate(F.Slot1)))))),
            k);
      } else if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // E^((a - #)/b)/(b*(1 + E^((a - #)/b))^2) &
        IExpr z = F.Divide(F.Subtract(a, F.Slot1), b);
        return callFunction(
            F.Function(F.Divide(F.Exp(z), F.Times(b, F.Sqr(F.Plus(F.C1, F.Exp(z)))))), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST0()) {
        RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
        double[] vector = rdg.nextDeviates(
            new org.hipparchus.distribution.continuous.LogisticDistribution(0.0, 1.0), size);
        return new ASTRealVector(vector, false);
      } else if (dist.isAST2()) {
        // see exception handling in RandomVariate() function
        double a = dist.arg1().evalfNaN();
        double b = dist.arg2().evalfNaN();
        if (!Double.isNaN(a) && !Double.isNaN(b) && b > 0.0) {
          RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
          double[] vector = rdg.nextDeviates(
              new org.hipparchus.distribution.continuous.LogisticDistribution(a, b), size);
          return new ASTRealVector(vector, false);
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST0() || dist.isAST2()) {
        return F.C0;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr standardDeviation(IAST dist) {
      if (dist.isAST0()) {
        // Pi/Sqrt(3)
        return F.Divide(F.Pi, F.Sqrt(F.C3));
      }
      if (dist.isAST2()) {
        // (b*Pi)/Sqrt(3)
        return F.Divide(F.Times(dist.arg2(), F.Pi), F.Sqrt(F.C3));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST0()) {
        // Pi^2/3
        return F.Divide(F.Sqr(F.Pi), F.C3);
      }
      if (dist.isAST2()) {
        // (b^2*Pi^2)/3
        return F.Divide(F.Times(F.Sqr(dist.arg2()), F.Sqr(F.Pi)), F.C3);
      }
      return F.NIL;
    }
  }


  private static final class LogLogisticDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr g = dist.arg1();
        IExpr s = dist.arg2();
        // Piecewise({{(1 + (#/s)^(-g))^(-1), # > 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Power(F.Plus(F.C1, F.Power(F.Divide(F.Slot1, s), F.Negate(g))), F.CN1),
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.Greater(F.Slot1, F.C0))), F.C0)), k);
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
      if (dist.isAST2()) {
        IExpr g = dist.arg1();
        // CPD-ON
        IExpr s = dist.arg2();
        // ConditionalExpression(Piecewise({{s*(#/(1 - #))^(1/g), 0 < # < 1}, {0, # <= 0}},
        // Infinity), 0 <= # <= 1) &
        return callFunction(F.Function(F.ConditionalExpression(F.Piecewise(F.list(//
            F.list(
                F.Times(s,
                    F.Power(F.Divide(F.Slot1, F.Subtract(F.C1, F.Slot1)), F.Power(g, F.CN1))),
                F.Less(F.C0, F.Slot1, F.C1)), //
            F.list(F.C0, F.LessEqual(F.Slot1, F.C0))), F.CInfinity),
            F.LessEqual(F.C0, F.Slot1, F.C1))), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        IExpr g = dist.arg1();
        IExpr s = dist.arg2();
        // Piecewise({{(Pi*s*Csc(Pi/g))/g, g > 1}}, Indeterminate)
        return F.Piecewise(F.list(
            F.list(F.Divide(F.Times(F.Pi, s, F.Csc(F.Divide(F.Pi, g))), g), F.Greater(g, F.C1))),
            S.Indeterminate);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      // CPD-OFF generated distribution formulas with matching boilerplate
      return dist.isAST2() ? dist.arg2() : F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST2()) {
        return F.And(F.Greater(dist.arg1(), F.C0), F.Greater(dist.arg2(), F.C0));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr g = dist.arg1();
        // CPD-ON
        IExpr s = dist.arg2();
        // Piecewise({{(g*#^(g - 1))/(s^g*(1 + (#/s)^g)^2), # > 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Divide(F.Times(g, F.Power(F.Slot1, F.Subtract(g, F.C1))),
                F.Times(F.Power(s, g), F.Sqr(F.Plus(F.C1, F.Power(F.Divide(F.Slot1, s), g))))),
            F.Greater(F.Slot1, F.C0))), F.C0)), k);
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
      if (dist.isAST2()) {
        IExpr g = dist.arg1();
        IExpr s = dist.arg2();
        // Piecewise({{(Pi*s^2*(2*g*Csc((2*Pi)/g) - Pi*Csc(Pi/g)^2))/g^2, g > 2}}, Indeterminate)
        return F.Piecewise(F.list(F.list(//
            F.Divide(F.Times(F.Pi, F.Sqr(s),
                F.Subtract(F.Times(F.C2, g, F.Csc(F.Divide(F.Times(F.C2, F.Pi), g))),
                    F.Times(F.Pi, F.Sqr(F.Csc(F.Divide(F.Pi, g)))))),
                F.Sqr(g)),
            F.Greater(g, F.C2))), S.Indeterminate);
      }
      return F.NIL;
    }
  }


  /**
   * <code>KumaraswamyDistribution(a, b)</code> - the Kumaraswamy distribution on the interval
   * <code>[0, 1]</code> with the CDF <code>1 - (1 - x^a)^b</code>.
   */
  private static final class KumaraswamyDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // Piecewise({{1 - (1 - #^a)^b, 0 < # < 1}, {1, # >= 1}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(//
            F.list(F.Subtract(F.C1, F.Power(F.Subtract(F.C1, F.Power(F.Slot1, a)), b)),
                F.Less(F.C0, F.Slot1, F.C1)), //
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.list(F.C1, F.GreaterEqual(F.Slot1, F.C1))), F.C0)), k);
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
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // ConditionalExpression((1 - (1 - #)^(1/b))^(1/a), 0 <= # <= 1) &
        return callFunction(F.Function(F.ConditionalExpression(
            F.Power(F.Subtract(F.C1, F.Power(F.Subtract(F.C1, F.Slot1), F.Power(b, F.CN1))),
            // CPD-ON
                F.Power(a, F.CN1)),
            F.LessEqual(F.C0, F.Slot1, F.C1))), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // (b*Gamma(1 + 1/a)*Gamma(b))/Gamma(1 + 1/a + b)
        IExpr aInverse = F.Power(a, F.CN1);
        return F.Divide(F.Times(b, F.Gamma(F.Plus(F.C1, aInverse)), F.Gamma(b)),
            F.Gamma(F.Plus(F.C1, aInverse, b)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST2()) {
        // (1 - 2^(-1/b))^(1/a)
        return F.Power(
            F.Subtract(F.C1, F.Power(F.C2, F.Negate(F.Power(dist.arg2(), F.CN1)))),
            F.Power(dist.arg1(), F.CN1));
      }
      return F.NIL;
    }

    /** <code>b*Beta(1 + n/a, b)</code> */
    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr n) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        return F.Times(b, F.Beta(F.Plus(F.C1, F.Divide(n, a)), b));
      }
      // CPD-OFF generated distribution formulas with matching boilerplate
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST2()) {
        return F.And(F.Greater(dist.arg1(), F.C0), F.Greater(dist.arg2(), F.C0));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // Piecewise({{a*b*#^(a - 1)*(1 - #^a)^(b - 1), 0 < # < 1}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Times(a, b, F.Power(F.Slot1, F.Subtract(a, F.C1)),
            // CPD-ON
                F.Power(F.Subtract(F.C1, F.Power(F.Slot1, a)), F.Subtract(b, F.C1))),
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.Less(F.C0, F.Slot1, F.C1))), F.C0)), k);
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
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // b*Beta(1 + 2/a, b) - b^2*Beta(1 + 1/a, b)^2
        return F.Subtract(F.Times(b, F.Beta(F.Plus(F.C1, F.Divide(F.C2, a)), b)),
        // CPD-ON
            F.Times(F.Sqr(b), F.Sqr(F.Beta(F.Plus(F.C1, F.Power(a, F.CN1)), b))));
      }
      return F.NIL;
    }
  }

  /**
   * <code>BetaPrimeDistribution(p, q)</code>, <code>BetaPrimeDistribution(p, q, beta)</code> or
   * <code>BetaPrimeDistribution(p, q, alpha, beta)</code> - the beta prime distribution.
   */
  private static final class BetaPrimeDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    /** <code>{p, q, alpha, beta}</code> - shape, shape, inner shape and scale. */
    private static IExpr[] parameters(IAST dist) {
      if (dist.isAST2()) {
        return new IExpr[] {dist.arg1(), dist.arg2(), F.C1, F.C1};
      }
      if (dist.isAST3()) {
        return new IExpr[] {dist.arg1(), dist.arg2(), F.C1, dist.arg3()};
      }
      if (dist.size() == 5) {
        return new IExpr[] {dist.arg1(), dist.arg2(), dist.arg3(), dist.arg4()};
      }
      return null;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] par = parameters(dist);
      if (par != null) {
        IExpr p = par[0];
        IExpr q = par[1];
        IExpr alpha = par[2];
        IExpr beta = par[3];
        IExpr z;
        if (dist.size() == 5) {
          // #^alpha/(beta^alpha + #^alpha)
          z = F.Divide(F.Power(F.Slot1, alpha),
              F.Plus(F.Power(beta, alpha), F.Power(F.Slot1, alpha)));
        } else {
          // #/(beta + #)
          z = F.Divide(F.Slot1, F.Plus(beta, F.Slot1));
        }
        // Piecewise({{BetaRegularized(z, p, q), # > 0}}, 0) &
        return callFunction(F.Function(F
            .Piecewise(F.list(F.list(F.BetaRegularized(z, p, q), F.Greater(F.Slot1, F.C0))), F.C0)),
            k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] par = parameters(dist);
      if (par != null) {
        // the inverse of the CDF z = BetaRegularized(x/(beta+x), p, q), with x^alpha and
        // beta^alpha in place of x and beta for the four parameter form
        IExpr quantile = tailQuantile(dist, par, F.Slot1, F.Subtract(F.C1, F.Slot1));
        return callFunction(quantileFunction(quantile, F.C0), k);
      }
      return F.NIL;
    }

    /**
     * The quantile <code>beta*(z/(1-z))^(1/alpha)</code> with
     * <code>z = InverseBetaRegularized(lower, p, q)</code> for the probabilities <code>lower</code>
     * below and <code>upper</code> above it. The complement <code>1-z</code> is computed as
     * <code>InverseBetaRegularized(upper, q, p)</code>, as <code>z</code> can be rounded to
     * <code>1.0</code>.
     */
    private static IExpr tailQuantile(IAST dist, IExpr[] par, IExpr lower, IExpr upper) {
      IExpr ratio = F.Divide(F.InverseBetaRegularized(lower, par[0], par[1]),
          F.InverseBetaRegularized(upper, par[1], par[0]));
      return F.Times(par[3],
          dist.size() == 5 ? F.Power(ratio, F.Power(par[2], F.CN1)) : ratio);
    }

    @Override
    public @AllowNIL IExpr inverseSurvivalFunction(IAST dist, IExpr q, EvalEngine engine) {
      IExpr[] par = parameters(dist);
      if (par != null && q.isReal() && q.isPositive() && ((IReal) q).isLT(F.C1)) {
        return tailQuantile(dist, par, F.Subtract(F.C1, q), q);
      }
      return F.NIL;
    }

    /**
     * The value <code>(beta^r*Gamma(p + r/alpha)*Gamma(q - r/alpha))/(Gamma(p)*Gamma(q))</code> of
     * the raw moment of order <code>r</code>, which exists for <code>r &lt; alpha*q</code>.
     */
    private static IExpr rawMoment(IExpr[] par, IExpr r) {
      IExpr p = par[0];
      IExpr q = par[1];
      IExpr ratio = F.Divide(r, par[2]);
      return F.Divide(
          F.Times(F.Power(par[3], r), F.Gamma(F.Plus(p, ratio)), F.Gamma(F.Subtract(q, ratio))),
          F.Times(F.Gamma(p), F.Gamma(q)));
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IExpr[] par = parameters(dist);
      if (par != null) {
        IExpr p = par[0];
        IExpr q = par[1];
        IExpr beta = par[3];
        if (dist.size() == 5) {
          return rawMoment(par, F.C1);
        }
        // Piecewise({{(p*beta)/(q - 1), q > 1}}, Infinity)
        return F.Piecewise(
            F.list(F.list(F.Divide(F.Times(p, beta), F.Subtract(q, F.C1)), F.Greater(q, F.C1))),
            F.oo);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      IExpr[] par = parameters(dist);
      if (par != null) {
        return F.And(F.Greater(par[0], F.C0), F.Greater(par[1], F.C0), F.Greater(par[2], F.C0),
            F.Greater(par[3], F.C0));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] par = parameters(dist);
      if (par != null) {
        IExpr p = par[0];
        IExpr q = par[1];
        IExpr alpha = par[2];
        IExpr beta = par[3];
        IExpr value;
        if (dist.size() == 5) {
          // (alpha*(#/beta)^(alpha*p - 1)*(1 + (#/beta)^alpha)^(-p - q))/(beta*Beta(p, q))
          IExpr scaled = F.Divide(F.Slot1, beta);
          value = F.Divide(
              F.Times(alpha, F.Power(scaled, F.Subtract(F.Times(alpha, p), F.C1)),
                  F.Power(F.Plus(F.C1, F.Power(scaled, alpha)), F.Subtract(F.Negate(p), q))),
              F.Times(beta, F.Beta(p, q)));
        } else if (dist.isAST3()) {
          // ((#/beta)^(p - 1)*(1 + #/beta)^(-p - q))/(beta*Beta(p, q))
          IExpr scaled = F.Divide(F.Slot1, beta);
          value = F.Divide(
              F.Times(F.Power(scaled, F.Subtract(p, F.C1)),
                  F.Power(F.Plus(F.C1, scaled), F.Subtract(F.Negate(p), q))),
              F.Times(beta, F.Beta(p, q)));
        } else {
          // (#^(p - 1)*(1 + #)^(-p - q))/Beta(p, q)
          value = F.Divide(F.Times(F.Power(F.Slot1, F.Subtract(p, F.C1)),
              F.Power(F.Plus(F.C1, F.Slot1), F.Subtract(F.Negate(p), q))), F.Beta(p, q));
        }
        return callFunction(
            F.Function(F.Piecewise(F.list(F.list(value, F.Greater(F.Slot1, F.C0))), F.C0)), k);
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
      IExpr[] par = parameters(dist);
      if (par != null && dist.size() != 5) {
        IExpr p = par[0];
        IExpr q = par[1];
        IExpr beta = par[3];
        // Piecewise({{(p*(p + q - 1)*beta^2)/((q - 2)*(q - 1)^2), q > 2}}, Indeterminate)
        return F.Piecewise(F.list(F.list(//
            F.Divide(F.Times(p, F.Plus(F.CN1, p, q), F.Sqr(beta)),
                F.Times(F.Subtract(q, F.C2), F.Sqr(F.Subtract(q, F.C1)))),
            F.Greater(q, F.C2))), S.Indeterminate);
      }
      if (par != null) {
        // Piecewise({{E(x^2) - E(x)^2, alpha*q > 2}}, Indeterminate)
        return F.Piecewise(F.list(F.list(//
            F.Subtract(rawMoment(par, F.C2), F.Sqr(rawMoment(par, F.C1))),
            F.Greater(F.Times(par[2], par[1]), F.C2))), S.Indeterminate);
      }
      return F.NIL;
    }
  }

  /**
   * <code>SinghMaddalaDistribution(q, a, b)</code> - the Singh-Maddala (Burr XII) distribution.
   */
  private static final class SinghMaddalaDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST3()) {
        IExpr q = dist.arg1();
        IExpr a = dist.arg2();
        IExpr b = dist.arg3();
        // Piecewise({{1 - (1 + (#/b)^a)^(-q), # > 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Subtract(F.C1, F.Power(F.Plus(F.C1, F.Power(F.Divide(F.Slot1, b), a)), F.Negate(q))),
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.Greater(F.Slot1, F.C0))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST3()) {
        // Piecewise({{b*((1-#)^(-1/q)-1)^(1/a), 0<#<1}, {0, #<=0}}, Infinity) &
        return callFunction(F.Function(F.ConditionalExpression(
            F.Piecewise(
                F.list(F.list(quantile(dist, F.Slot1), F.Less(F.C0, F.Slot1, F.C1)),
                    F.list(F.C0, F.LessEqual(F.Slot1, F.C0))),
                F.CInfinity),
            F.LessEqual(F.C0, F.Slot1, F.C1))), k);
      }
      return F.NIL;
    }

    /** <code>b*((1-p)^(-1/q)-1)^(1/a)</code> */
    private static IExpr quantile(IAST dist, IExpr p) {
      return F.Times(dist.arg3(),
          F.Power(
              F.Plus(F.CN1,
                  F.Power(F.Subtract(F.C1, p), F.Negate(F.Power(dist.arg1(), F.CN1)))),
              F.Power(dist.arg2(), F.CN1)));
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST3()) {
      // CPD-ON
        IExpr q = dist.arg1();
        IExpr a = dist.arg2();
        IExpr b = dist.arg3();
        IExpr inverseA = F.Power(a, F.CN1);
        // Piecewise({{(b*Gamma(1 + 1/a)*Gamma(q - 1/a))/Gamma(q), a*q > 1}}, Indeterminate)
        return F.Piecewise(F.list(F.list(//
            F.Divide(F.Times(b, F.Gamma(F.Plus(F.C1, inverseA)), F.Gamma(F.Subtract(q, inverseA))),
                F.Gamma(q)),
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.Greater(F.Times(a, q), F.C1))), S.Indeterminate);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return dist.isAST3() ? quantile(dist, F.C1D2) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST3()) {
        return F.And(F.Greater(dist.arg1(), F.C0), F.Greater(dist.arg2(), F.C0),
            F.Greater(dist.arg3(), F.C0));
            // CPD-ON
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST3()) {
        IExpr q = dist.arg1();
        IExpr a = dist.arg2();
        IExpr b = dist.arg3();
        // Piecewise({{(a*q*#^(a - 1)*(1 + (#/b)^a)^(-1 - q))/b^a, # > 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Divide(
                F.Times(a, q, F.Power(F.Slot1, F.Subtract(a, F.C1)),
                    F.Power(F.Plus(F.C1, F.Power(F.Divide(F.Slot1, b), a)), F.Subtract(F.CN1, q))),
                F.Power(b, a)),
            F.Greater(F.Slot1, F.C0))), F.C0)), k);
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
      if (dist.isAST3()) {
        IExpr q = dist.arg1();
        IExpr a = dist.arg2();
        IExpr b = dist.arg3();
        IExpr first = F.Divide(F.C1, a);
        IExpr second = F.Divide(F.C2, a);
        // the raw moment of order r is b^r*Gamma(1 + r/a)*Gamma(q - r/a)/Gamma(q) for a*q > r
        IExpr numerator = F.Subtract(
            F.Times(F.Gamma(q), F.Gamma(F.Plus(F.C1, second)), F.Gamma(F.Subtract(q, second))),
            F.Times(F.Sqr(F.Gamma(F.Plus(F.C1, first))), F.Sqr(F.Gamma(F.Subtract(q, first)))));
        return F.Piecewise(
            F.list(F.list(F.Divide(F.Times(F.Sqr(b), numerator), F.Sqr(F.Gamma(q))),
                F.Greater(F.Times(a, q), F.C2))),
            S.Indeterminate);
      }
      return F.NIL;
    }
  }

  /**
   * <code>MeixnerDistribution(a, b, m, d)</code> - the Meixner distribution. Only <code>Mean</code>
   * and <code>Variance</code> have a closed form here.
   */
  private static final class MeixnerDistribution extends AbstractEvaluator
      implements IContinuousDistribution, IStatistics {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_4_4;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.size() == 5) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr m = dist.arg3();
        IExpr d = dist.arg4();
        // m + a*d*Tan(b/2)
        return F.Plus(m, F.Times(a, d, F.Tan(F.Times(F.C1D2, b))));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.size() == 5) {
        return F.And(F.Greater(dist.arg1(), F.C0), F.Less(F.Negate(F.Pi), dist.arg2(), F.Pi),
            F.Greater(dist.arg4(), F.C0));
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
      if (dist.size() == 5) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr d = dist.arg4();
        // (a^2*d*Sec(b/2)^2)/2
        return F.Divide(F.Times(F.Sqr(a), d, F.Sqr(F.Sec(F.Times(F.C1D2, b)))), F.C2);
      }
      return F.NIL;
    }
  }

  /**
   * <code>SuzukiDistribution(mu, nu)</code> - the Suzuki distribution. Only <code>Mean</code> and
   * <code>Variance</code> have a closed form here.
   */
  private static final class SuzukiDistribution extends AbstractEvaluator
      implements IContinuousDistribution, IStatistics {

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
      if (dist.isAST2()) {
        IExpr m = dist.arg1();
        IExpr n = dist.arg2();
        // E^(m + n^2/2)*Sqrt(Pi/2)
        return F.Times(F.Exp(F.Plus(m, F.Times(F.C1D2, F.Sqr(n)))), F.Sqrt(F.Divide(F.Pi, F.C2)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      return dist.isAST2() ? F.Greater(dist.arg2(), F.C0) : F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST2()) {
        IExpr m = dist.arg1();
        IExpr n = dist.arg2();
        // E^(2*m + n^2)*(2*E^(n^2) - Pi/2)
        return F.Times(F.Exp(F.Plus(F.Times(F.C2, m), F.Sqr(n))),
            F.Subtract(F.Times(F.C2, F.Exp(F.Sqr(n))), F.Divide(F.Pi, F.C2)));
      }
      return F.NIL;
    }
  }

  /**
   * <code>BenktanderGibratDistribution(a, b)</code> - the Benktander distribution of type I.
   */
  private static final class BenktanderGibratDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    @Override
    public IAST checkParameters(IAST dist) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // 0 < b <= a*(1 + a)/2
        IExpr condition = EvalEngine.get().evaluate(
            F.And(F.Greater(b, F.C0), F.LessEqual(b, F.Times(F.C1D2, a, F.Plus(F.C1, a)))));
        return condition.isFalse() ? F.NIL : dist;
      }
      return F.NIL;
    }

    // CPD-OFF generated distribution formulas with matching boilerplate
    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (checkParameters(dist).isPresent()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // Piecewise({{1 - (#^(-1 - a)*(1 + (2*b*Log(#))/a))/E^(b*Log(#)^2), # >= 1}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Subtract(F.C1,
                F.Divide(
                    F.Times(F.Power(F.Slot1, F.Subtract(F.CN1, a)),
                        F.Plus(F.C1, F.Divide(F.Times(F.C2, b, F.Log(F.Slot1)), a))),
                    F.Exp(F.Times(b, F.Sqr(F.Log(F.Slot1)))))),
            F.GreaterEqual(F.Slot1, F.C1))), F.C0)), k);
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
    public @AllowNIL IExpr mean(IAST dist) {
      if (checkParameters(dist).isPresent()) {
        // 1 + 1/a
        return F.Plus(F.C1, F.Power(dist.arg1(), F.CN1));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        return F.And(F.Greater(a, F.C0), F.Greater(b, F.C0),
            F.LessEqual(b, F.Times(F.C1D2, a, F.Plus(F.C1, a))));
      }
      return F.NIL;
    }
    // CPD-ON

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (checkParameters(dist).isPresent()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // Piecewise({{(#^(-2 - a)*((-2*b)/a + (1 + a + 2*b*Log(#))*(1 + (2*b*Log(#))/a)))/
        // E^(b*Log(#)^2), # >= 1}}, 0) &
        IExpr log = F.Log(F.Slot1);
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Divide(
                F.Times(F.Power(F.Slot1, F.Subtract(F.CN2, a)),
                    F.Plus(F.Divide(F.Times(F.CN2, b), a),
                        F.Times(F.Plus(F.C1, a, F.Times(F.C2, b, log)),
                            F.Plus(F.C1, F.Divide(F.Times(F.C2, b, log), a))))),
                // CPD-OFF generated distribution formulas with matching boilerplate
                F.Exp(F.Times(b, F.Sqr(log)))),
            F.GreaterEqual(F.Slot1, F.C1))), F.C0)), k);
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
      if (checkParameters(dist).isPresent()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // (-1 + (a*E^((a - 1)^2/(4*b))*Sqrt(Pi)*Erfc((a - 1)/(2*Sqrt(b))))/Sqrt(b))/a^2
        return F
            .Divide(F.Plus(F.CN1,
                F.Divide(F.Times(a, F.Exp(F.Divide(F.Sqr(F.Subtract(a, F.C1)), F.Times(F.C4, b))),
                // CPD-ON
                    F.Sqrt(F.Pi), F.Erfc(F.Divide(F.Subtract(a, F.C1), F.Times(F.C2, F.Sqrt(b))))),
                    F.Sqrt(b))),
                F.Sqr(a));
      }
      return F.NIL;
    }
  }

  /**
   * <code>BenktanderWeibullDistribution(a, b)</code> - the Benktander distribution of type II.
   */
  private static final class BenktanderWeibullDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    @Override
    public IAST checkParameters(IAST dist) {
      if (dist.isAST2()) {
        IExpr condition = EvalEngine.get().evaluate(F.And(F.Greater(dist.arg1(), F.C0),
            F.Greater(dist.arg2(), F.C0), F.LessEqual(dist.arg2(), F.C1)));
        return condition.isFalse() ? F.NIL : dist;
      }
      return F.NIL;
    }

    // CPD-OFF generated distribution formulas with matching boilerplate
    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (checkParameters(dist).isPresent()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // Piecewise({{1 - E^((a*(1 - #^b))/b)*#^(b - 1), # >= 1}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Subtract(F.C1,
                F.Times(F.Exp(F.Divide(F.Times(a, F.Subtract(F.C1, F.Power(F.Slot1, b))), b)),
                    F.Power(F.Slot1, F.Subtract(b, F.C1)))),
            F.GreaterEqual(F.Slot1, F.C1))), F.C0)), k);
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
    public @AllowNIL IExpr mean(IAST dist) {
      if (checkParameters(dist).isPresent()) {
        // 1 + 1/a
        return F.Plus(F.C1, F.Power(dist.arg1(), F.CN1));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (checkParameters(dist).isPresent()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr exponential = F.Plus(F.C1, F.Divide(F.Log(F.C2), a));
        if (b.isOne()) {
          return exponential;
        }
        IExpr c = F.Power(F.Subtract(F.C1, b), F.CN1);
        // ((1-b)/a*ProductLog(2^(b/(1-b))*a*E^(a/(1-b))/(1-b)))^(1/b)
        IExpr general = F.Power(F.Times(F.Subtract(F.C1, b), F.Power(a, F.CN1),
            F.ProductLog(F.Times(F.Power(F.C2, F.Times(b, c)), a, F.Exp(F.Times(a, c)), c))),
            F.Power(b, F.CN1));
        return b.isNumericFunction(true) ? general
            : F.Piecewise(F.list(F.list(exponential, F.Equal(b, F.C1))), general);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST2()) {
        return F.And(F.Greater(dist.arg1(), F.C0), F.Greater(dist.arg2(), F.C0),
            F.LessEqual(dist.arg2(), F.C1));
      }
      return F.NIL;
    }
    // CPD-ON

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (checkParameters(dist).isPresent()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // Piecewise({{E^((a*(1 - #^b))/b)*#^(b - 2)*(1 - b + a*#^b), # >= 1}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Times(F.Exp(F.Divide(F.Times(a, F.Subtract(F.C1, F.Power(F.Slot1, b))), b)),
                F.Power(F.Slot1, F.Subtract(b, F.C2)),
                // CPD-OFF generated distribution formulas with matching boilerplate
                F.Plus(F.C1, F.Negate(b), F.Times(a, F.Power(F.Slot1, b)))),
            F.GreaterEqual(F.Slot1, F.C1))), F.C0)), k);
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
      if (checkParameters(dist).isPresent()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // (-1 + (2*a*E^(a/b)*ExpIntegralE(1 - 1/b, a/b))/b)/a^2
        return F.Divide(
            F.Plus(F.CN1,
                F.Divide(F.Times(F.C2, a, F.Exp(F.Divide(a, b)),
                // CPD-ON
                    F.ExpIntegralE(F.Subtract(F.C1, F.Power(b, F.CN1)), F.Divide(a, b))), b)),
            F.Sqr(a));
      }
      return F.NIL;
    }
  }


  /**
   * <code>ExponentialPowerDistribution(k)</code> or
   * <code>ExponentialPowerDistribution(k, mu, sigma)</code> - the exponential power (generalized
   * normal) distribution.
   */
  private static final class ExponentialPowerDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    /** <code>{shape, location, scale}</code> */
    private static IExpr[] parameters(IAST dist) {
      if (dist.isAST1()) {
        return new IExpr[] {dist.arg1(), F.C0, F.C1};
      }
      if (dist.isAST3()) {
        return new IExpr[] {dist.arg1(), dist.arg2(), dist.arg3()};
      }
      return null;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        IExpr shape = p[0];
        IExpr m = p[1];
        IExpr s = p[2];
        IExpr inverseShape = F.Power(shape, F.CN1);
        // Piecewise({{GammaRegularized(1/k, ((m - #)/s)^k/k)/2, # < m}},
        // 1 - GammaRegularized(1/k, ((# - m)/s)^k/k)/2) &
        IExpr below = F.Times(F.C1D2, F.GammaRegularized(inverseShape,
            F.Divide(F.Power(F.Divide(F.Subtract(m, F.Slot1), s), shape), shape)));
        IExpr above = F.Subtract(F.C1, F.Times(F.C1D2, F.GammaRegularized(inverseShape,
            F.Divide(F.Power(F.Divide(F.Subtract(F.Slot1, m), s), shape), shape))));
        return callFunction(
            F.Function(F.Piecewise(F.list(F.list(below, F.Less(F.Slot1, m))), above)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        // the location 0 and the scale 1
        return F.ternaryAST3(S.ExponentialPowerDistribution, ast.arg1(), F.C0, F.C1);
      }
      if (ast.isAST2()) {
        // `1` called with `2` arguments; `3` arguments are expected.
        return Errors.printMessage(S.ExponentialPowerDistribution, "argrx",
            F.list(S.ExponentialPowerDistribution, F.C2, F.C3), engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        // m -+ s*(shape*InverseGammaRegularized(1/shape, 2*Min(#, 1-#)))^(1/shape) &
        IExpr below = F.Plus(p[1], F.Times(F.CN1, p[2], deviation(p[0], F.Times(F.C2, F.Slot1))));
        IExpr above = F.Plus(p[1], F.Times(p[2],
            deviation(p[0], F.Times(F.C2, F.Subtract(F.C1, F.Slot1)))));
        return callFunction(F.Function(F.ConditionalExpression(F.Piecewise(F.List(//
            F.list(below, F.Less(F.C0, F.Slot1, F.C1D2)), //
            F.list(p[1], F.Equal(F.Slot1, F.C1D2)), //
            F.list(above, F.Less(F.C1D2, F.Slot1, F.C1)), //
            F.list(F.CNInfinity, F.LessEqual(F.Slot1, F.C0))), F.CInfinity),
            F.LessEqual(F.C0, F.Slot1, F.C1))), k);
      }
      return F.NIL;
    }

    /** The distance from the center which is exceeded with the probability <code>tail</code>. */
    private static IExpr deviation(IExpr shape, IExpr tail) {
      IExpr inverseShape = F.Power(shape, F.CN1);
      return F.Power(F.Times(shape, F.InverseGammaRegularized(inverseShape, tail)), inverseShape);
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? p[1] : F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? p[1] : F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? F.And(F.Greater(p[0], F.C0), F.Greater(p[2], F.C0)) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        IExpr shape = p[0];
        IExpr m = p[1];
        IExpr s = p[2];
        IExpr inverseShape = F.Power(shape, F.CN1);
        // 1/(2*E^(((# - m)/s)^k/k)*k^(1/k)*s*Gamma(1 + 1/k)) for # >= m, mirrored below m
        IExpr denominator =
            F.Times(F.C2, F.Power(shape, inverseShape), s, F.Gamma(F.Plus(F.C1, inverseShape)));
        IExpr above = F.Divide(F.C1,
            F.Times(F.Exp(F.Divide(F.Power(F.Divide(F.Subtract(F.Slot1, m), s), shape), shape)),
                denominator));
        IExpr below = F.Divide(F.C1,
            F.Times(F.Exp(F.Divide(F.Power(F.Divide(F.Subtract(m, F.Slot1), s), shape), shape)),
                denominator));
        IExpr function;
        IExpr evaluatedAbove = engine.evaluate(above);
        IExpr evaluatedBelow = engine.evaluate(below);
        if (evaluatedAbove.equals(evaluatedBelow)) {
          // both branches are identical, e.g. for an even shape parameter
          function = F.Function(evaluatedAbove);
        } else {
          function =
              F.Function(F.Piecewise(F.list(F.list(above, F.GreaterEqual(F.Slot1, m))), below));
        }
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? F.C0 : F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        IExpr shape = p[0];
        IExpr s = p[2];
        IExpr inverseShape = F.Power(shape, F.CN1);
        // (k^(2/k)*s^2*Gamma(3/k))/Gamma(1/k)
        return F.Divide(F.Times(F.Power(shape, F.Times(F.C2, inverseShape)), F.Sqr(s),
            F.Gamma(F.Times(F.C3, inverseShape))), F.Gamma(inverseShape));
      }
      return F.NIL;
    }
  }

  /**
   * <code>RiceDistribution(alpha, beta)</code> - the Rice distribution.
   */
  private static final class RiceDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // Piecewise({{MarcumQ(1, a/b, 0, #/b), # > 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.MarcumQ(F.C1, F.Divide(a, b), F.C0, F.Divide(F.Slot1, b)), F.Greater(F.Slot1, F.C0))),
            F.C0)), k);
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
    // CPD-ON

    /** <code>LaguerreL(1/2, -a^2/(2*b^2))</code> */
    private static IExpr laguerre(IExpr a, IExpr b) {
      return F.LaguerreL(F.C1D2, F.Times(F.CN1D2, F.Divide(F.Sqr(a), F.Sqr(b))));
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // b*Sqrt(Pi/2)*LaguerreL(1/2, -a^2/(2*b^2))
        return F.Times(b, F.Sqrt(F.Divide(F.Pi, F.C2)), laguerre(a, b));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST2()) {
        // CPD-OFF generated distribution formulas with matching boilerplate
        return F.And(F.GreaterEqual(dist.arg1(), F.C0), F.Greater(dist.arg2(), F.C0));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // Piecewise({{(E^((-a^2 - #^2)/(2*b^2))*#*BesselI(0, (a*#)/b^2))/b^2, # > 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Divide(F.Times(
            // CPD-ON
                F.Exp(F.Divide(F.Subtract(F.Negate(F.Sqr(a)), F.Sqr(F.Slot1)),
                    F.Times(F.C2, F.Sqr(b)))),
                F.Slot1, F.BesselI(F.C0, F.Divide(F.Times(a, F.Slot1), F.Sqr(b)))), F.Sqr(b)),
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.Greater(F.Slot1, F.C0))), F.C0)), k);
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
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // a^2 + 2*b^2 - (b^2*Pi*LaguerreL(1/2, -a^2/(2*b^2))^2)/2
        return F.Subtract(F.Plus(F.Sqr(a), F.Times(F.C2, F.Sqr(b))),
        // CPD-ON
            F.Divide(F.Times(F.Sqr(b), F.Pi, F.Sqr(laguerre(a, b))), F.C2));
      }
      return F.NIL;
    }
  }

  /**
   * <code>NoncentralChiSquareDistribution(nu, lambda)</code> - the noncentral chi-square
   * distribution.
   */
  private static final class NoncentralChiSquareDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr v = dist.arg1();
        IExpr l = dist.arg2();
        // Piecewise({{MarcumQ(v/2, Sqrt(l), 0, Sqrt(#)), # > 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.MarcumQ(F.Times(F.C1D2, v), F.Sqrt(l), F.C0, F.Sqrt(F.Slot1)),
            F.Greater(F.Slot1, F.C0))), F.C0)), k);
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
    // CPD-ON

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      // v + l
      return dist.isAST2() ? F.Plus(dist.arg1(), dist.arg2()) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST2()) {
        return F.And(F.Greater(dist.arg1(), F.C0), F.GreaterEqual(dist.arg2(), F.C0));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr v = dist.arg1();
        IExpr l = dist.arg2();
        IExpr halfV = F.Times(F.C1D2, v);
        // Piecewise({{(E^((-l - #)/2)*#^(v/2 - 1)*
        // Hypergeometric0F1Regularized(v/2, (l*#)/4))/2^(v/2), # > 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Divide(
                F.Times(F.Exp(F.Times(F.C1D2, F.Subtract(F.Negate(l), F.Slot1))),
                    F.Power(F.Slot1, F.Subtract(halfV, F.C1)),
                    F.Hypergeometric0F1Regularized(halfV, F.Divide(F.Times(l, F.Slot1), F.C4))),
                F.Power(F.C2, halfV)),
            F.Greater(F.Slot1, F.C0))), F.C0)), k);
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
      // 2*v + 4*l
      return dist.isAST2() ? F.Plus(F.Times(F.C2, dist.arg1()), F.Times(F.C4, dist.arg2())) : F.NIL;
    }
  }

  /**
   * <code>MinStableDistribution(mu, sigma, xi)</code> - the generalized extreme value distribution
   * of the minimum.
   */
  // CPD-OFF generated distribution formulas with matching boilerplate
  private static final class MinStableDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST3()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr g = dist.arg3();
        // z = 1 + (g*(a - #))/b
        IExpr z = F.Plus(F.C1, F.Divide(F.Times(g, F.Subtract(a, F.Slot1)), b));
        // CPD-ON
        IExpr tail = F.Subtract(F.C1, F.Exp(F.Negate(F.Power(z, F.Negate(F.Power(g, F.CN1))))));
        if (g.isNumber() && !g.isZero()) {
          // for an explicit shape the third branch covers the complement of the second one, so it
          // becomes the default value
          return callFunction(F.Function(
              F.Piecewise(F.list(F.list(tail, F.Greater(z, F.C0))), g.isPositive() ? F.C1 : F.C0)),
              k);
        }
        return callFunction(F.Function(F.Piecewise(F.list(//
            F.list(F.Subtract(F.C1, F.Exp(F.Negate(F.Exp(F.Divide(F.Subtract(F.Slot1, a), b))))),
                F.Equal(g, F.C0)), //
            F.list(tail, F.And(F.Unequal(g, F.C0), F.Greater(z, F.C0))), //
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.list(F.C1, F.And(F.Greater(g, F.C0), F.LessEqual(z, F.C0)))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      return dist.isAST3() ? callFunction(stableQuantile(dist, false), k) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST3()) {
        return stableMean(dist.arg1(), dist.arg2(), dist.arg3(), false);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return inverseCDF(dist, F.C1D2, EvalEngine.get());
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      return dist.isAST3() ? F.Greater(dist.arg2(), F.C0) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST3()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr g = dist.arg3();
        return callFunction(stablePDF(b, g, F.Subtract(a, F.Slot1), F.Subtract(F.Slot1, a)), k);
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
      if (dist.isAST3()) {
        IExpr b = dist.arg2();
        IExpr g = dist.arg3();
        return stableVariance(b, g);
      }
      return F.NIL;
    }
  }

  /**
   * The density of <code>MinStableDistribution(a, b, g)</code> and
   * <code>MaxStableDistribution(a, b, g)</code> as a pure function of <code>#1</code>.
   *
   * @param d <code>a - #1</code> for the minimum, <code>#1 - a</code> for the maximum
   * @param negD the negated <code>d</code>
   */
  private static IExpr stablePDF(IExpr b, IExpr g, IExpr d, IExpr negD) {
  // CPD-ON
    IExpr z = F.Plus(F.C1, F.Divide(F.Times(g, d), b));
    IExpr inverseG = F.Power(g, F.CN1);
    return F.Function(F.Piecewise(F.list(//
        F.list(F.Divide(F.Exp(F.Subtract(F.Negate(F.Exp(F.Divide(negD, b))), F.Divide(d, b))), b),
            F.Equal(g, F.C0)), //
        F.list(
            F.Divide(F.Power(z, F.Subtract(F.CN1, inverseG)),
                F.Times(b, F.Exp(F.Power(z, F.Negate(inverseG))))),
            F.And(F.Unequal(g, F.C0), F.Greater(z, F.C0)))),
        F.C0));
  }

  /**
   * The quantile function of <code>MaxStableDistribution(a, b, g)</code>:
   * <code>a - b*Log(-Log(q))</code> for the shape <code>g == 0</code>, else
   * <code>a - b*(1 - (-Log(q))^(-g))/g</code>, and of <code>MinStableDistribution(a, b, g)</code>,
   * the negated one of <code>MaxStableDistribution(-a, b, g)</code> at <code>1-q</code>. The
   * support ends at <code>a - b/g</code> or <code>a + b/g</code> on the side which depends on the
   * sign of <code>g</code>.
   *
   * @param max <code>true</code> for <code>MaxStableDistribution</code>
   */
  private static IExpr stableQuantile(IAST dist, boolean max) {
    final IExpr a = dist.arg1();
    final IExpr b = max ? dist.arg2() : F.Negate(dist.arg2());
    final IExpr g = dist.arg3();
    final IExpr log = F.Negate(F.Log(max ? F.Slot1 : F.Subtract(F.C1, F.Slot1)));
    final IExpr inside = F.Less(F.C0, F.Slot1, F.C1);
    final IExpr atZero = F.LessEqual(F.Slot1, F.C0);
    final IExpr atOne = F.GreaterEqual(F.Slot1, F.C1);
    final IExpr zeroShape = F.Equal(g, F.C0);
    final IASTAppendable pieces = F.ListAlloc(4);
    if (!g.isNumericFunction(true) || g.isZero()) {
      pieces.append(F.list(F.Subtract(a, F.Times(b, F.Log(log))), F.And(zeroShape, inside)));
    }
    if (!g.isZero()) {
      pieces.append(F.list(
          F.Subtract(a,
              F.Divide(F.Times(b, F.Subtract(F.C1, F.Power(log, F.Negate(g)))), g)),
          F.And(F.Unequal(g, F.C0), inside)));
      pieces.append(F.list(F.Subtract(a, F.Divide(b, g)),
          F.Or(F.And(max ? atZero : atOne, F.Greater(g, F.C0)),
              F.And(max ? atOne : atZero, F.Less(g, F.C0)))));
    }
    pieces.append(F.list(F.CNInfinity,
        F.And(atZero, max ? F.LessEqual(g, F.C0) : F.GreaterEqual(g, F.C0))));
    return F.Function(F.ConditionalExpression(F.Piecewise(pieces, F.CInfinity),
        F.LessEqual(F.C0, F.Slot1, F.C1)));
  }

  /**
   * The mean of <code>MinStableDistribution(a, b, g)</code>:
   * <code>Piecewise({{a - b*EulerGamma, g == 0}, {(b + a*g - b*Gamma(1 - g))/g,
   * g != 0 && g < 1}}, Indeterminate)</code>, and of <code>MaxStableDistribution(a, b, g)</code>
   * with the sign of <code>b</code> flipped: <code>Piecewise({{a + b*EulerGamma, g == 0},
   * {(-b + a*g + b*Gamma(1 - g))/g, g != 0 && g < 1}}, Indeterminate)</code>
   *
   * @param max <code>true</code> for <code>MaxStableDistribution</code>
   */
  private static IExpr stableMean(IExpr a, IExpr b, IExpr g, boolean max) {
    IExpr gumbel = max ? F.Plus(a, F.Times(b, S.EulerGamma))
        : F.Subtract(a, F.Times(b, S.EulerGamma));
    IExpr numerator = max
        ? F.Plus(F.Negate(b), F.Times(a, g), F.Times(b, F.Gamma(F.Subtract(F.C1, g))))
        : F.Plus(b, F.Times(a, g), F.Times(F.CN1, b, F.Gamma(F.Subtract(F.C1, g))));
    return F.Piecewise(F.list(//
        F.list(gumbel, F.Equal(g, F.C0)), //
        F.list(F.Divide(numerator, g), F.And(F.Unequal(g, F.C0), F.Less(g, F.C1)))),
        S.Indeterminate);
  }

  /**
   * The variance of <code>MinStableDistribution(a, b, g)</code> and
   * <code>MaxStableDistribution(a, b, g)</code>:
   * <code>Piecewise({{(b^2*Pi^2)/6, g == 0}, {(b^2*(Gamma(1 - 2*g) - Gamma(1 - g)^2))/g^2,
   * g != 0 && 2*g < 1}}, Indeterminate)</code>
   */
  private static IExpr stableVariance(IExpr b, IExpr g) {
    return F.Piecewise(F.list(//
        F.list(F.Divide(F.Times(F.Sqr(b), F.Sqr(F.Pi)), F.C6), F.Equal(g, F.C0)), //
        F.list(
            F.Divide(F.Times(F.Sqr(b),
                F.Subtract(F.Gamma(F.Subtract(F.C1, F.Times(F.C2, g))),
                    F.Sqr(F.Gamma(F.Subtract(F.C1, g))))),
                F.Sqr(g)),
            F.And(F.Unequal(g, F.C0), F.Less(F.Times(F.C2, g), F.C1)))),
        S.Indeterminate);
  }

  /**
   * <code>MaxStableDistribution(mu, sigma, xi)</code> - the generalized extreme value distribution
   * of the maximum.
   */
  // CPD-OFF generated distribution formulas with matching boilerplate
  private static final class MaxStableDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST3()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr g = dist.arg3();
        // z = 1 + (g*(# - a))/b
        IExpr z = F.Plus(F.C1, F.Divide(F.Times(g, F.Subtract(F.Slot1, a)), b));
        // CPD-ON
        IExpr tail = F.Exp(F.Negate(F.Power(z, F.Negate(F.Power(g, F.CN1)))));
        if (g.isNumber() && !g.isZero()) {
          // for an explicit shape the third branch covers the complement of the second one, so it
          // becomes the default value
          return callFunction(F.Function(
              F.Piecewise(F.list(F.list(tail, F.Greater(z, F.C0))), g.isPositive() ? F.C0 : F.C1)),
              k);
        }
        return callFunction(F.Function(F.Piecewise(F.list(//
            F.list(F.Exp(F.Negate(F.Exp(F.Divide(F.Subtract(a, F.Slot1), b)))), F.Equal(g, F.C0)), //
            F.list(tail, F.And(F.Unequal(g, F.C0), F.Greater(z, F.C0))), //
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.list(F.C0, F.And(F.Greater(g, F.C0), F.LessEqual(z, F.C0)))), F.C1)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      return dist.isAST3() ? callFunction(stableQuantile(dist, true), k) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST3()) {
        return stableMean(dist.arg1(), dist.arg2(), dist.arg3(), true);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return inverseCDF(dist, F.C1D2, EvalEngine.get());
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      return dist.isAST3() ? F.Greater(dist.arg2(), F.C0) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST3()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr g = dist.arg3();
        return callFunction(stablePDF(b, g, F.Subtract(F.Slot1, a), F.Subtract(a, F.Slot1)), k);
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
      if (dist.isAST3()) {
        IExpr b = dist.arg2();
        IExpr g = dist.arg3();
        return stableVariance(b, g);
      }
      return F.NIL;
    }
  }


  /**
   * <code>UniformSumDistribution(n)</code> or <code>UniformSumDistribution(n, {min, max})</code> -
   * the distribution of a sum of <code>n</code> uniformly distributed variables (Irwin-Hall).
   */
  private static final class UniformSumDistribution extends AbstractEvaluator
      implements ICDF, IContinuousDistribution, IPDF, IStatistics {

      // CPD-ON
    /** The largest number of terms for which the piecewise density is written out. */
    private static final int MAX_PIECEWISE_TERMS = 32;

    /** <code>{n, min, max}</code> */
    private static IExpr[] parameters(IAST dist) {
      if (dist.isAST1()) {
        return new IExpr[] {dist.arg1(), F.C0, F.C1};
      }
      if (dist.isAST2() && dist.arg2().isList2()) {
        IAST minMax = (IAST) dist.arg2();
        return new IExpr[] {dist.arg1(), minMax.arg1(), minMax.arg2()};
      }
      return null;
    }

    /**
     * The Irwin-Hall density on the interval <code>[j, j+1)</code>:
     * <code>Sum((-1)^i*Binomial(n,i)*(x - i)^(n-1), {i, 0, j})/(n-1)!</code>.
     *
     * <p>
     * By the symmetry <code>f(x) == f(n - x)</code> the branches of the upper half are written in
     * terms of <code>n - x</code>, which is also how they are printed in WMA.
     */
    private static IExpr densityBranch(int n, int j, IExpr x) {
      return F.Divide(irwinHallSum(n, j, x, n - 1), F.Factorial(F.ZZ(n - 1)));
    }

    /**
     * <code>Sum((-1)^i*Binomial(n,i)*(x - i)^exponent, {i, 0, j})</code> for the branch
     * <code>[j, j+1)</code>, in terms of <code>n - x</code> and the mirrored branch
     * <code>n - 1 - j</code> for the upper half.
     */
    private static IASTAppendable irwinHallSum(int n, int j, IExpr x, int exponent) {
      boolean mirror = 2 * j > n - 1;
      IExpr variable = mirror ? F.Subtract(F.ZZ(n), x) : x;
      int last = mirror ? n - 1 - j : j;
      IASTAppendable sum = F.PlusAlloc(last + 1);
      for (int i = 0; i <= last; i++) {
        sum.append(F.Times(F.ZZ(i % 2 == 0 ? 1 : -1), F.Binomial(F.ZZ(n), F.ZZ(i)),
            F.Power(F.Subtract(variable, F.ZZ(i)), F.ZZ(exponent))));
      }
      return sum;
    }

    /**
     * The Irwin-Hall distribution function on <code>[j, j+1)</code>:
     * <code>Sum((-1)^i*Binomial(n,i)*(x - i)^n, {i, 0, j})/n!</code>, mirrored as
     * <code>1 - F(n - x)</code> for the upper half.
     *
     * @param expand expand the sum into a polynomial in <code>x</code>
     */
    private static IExpr distributionBranch(int n, int j, IExpr x, boolean expand) {
      IExpr sum = irwinHallSum(n, j, x, n);
      IExpr value = F.Divide(expand ? F.Expand(sum) : sum, F.Factorial(F.ZZ(n)));
      return 2 * j > n - 1 ? F.Subtract(F.C1, value) : value;
    }

    /**
     * The condition of the branch <code>[shift + j*scale, shift + (j+1)*scale)</code>; the last one
     * includes its right end.
     */
    private static IExpr branchCondition(int n, int j, IExpr shift, IExpr scale) {
      IExpr lower = F.Plus(shift, F.Times(F.ZZ(j), scale));
      IExpr upper = F.Plus(shift, F.Times(F.ZZ(j + 1), scale));
      if (j == n - 1) {
        return F.LessEqual(lower, F.Slot1, upper);
      }
      return F.Inequality(lower, S.LessEqual, F.Slot1, S.Less, upper);
    }

    /**
     * The piecewise density or distribution function of <code>shift + scale*y</code>, as a pure
     * function of <code>#</code>, for the Irwin-Hall distributed <code>y</code> - the sum of
     * <code>n</code> variables uniformly distributed on <code>[0, 1]</code>.
     * <code>UniformSumDistribution(n)</code> is <code>shift == 0, scale == 1</code> and
     * <code>BatesDistribution(n, {min, max})</code> is
     * <code>shift == min, scale == (max - min)/n</code>.
     *
     * @param n the number of terms, a positive integer
     * @param shift the left end of the support
     * @param scale the factor of <code>y</code>, positive
     * @param density <code>true</code> for the density, <code>false</code> for the distribution
     *        function
     */
    private static IExpr irwinHallFunction(int n, IExpr shift, IExpr scale, boolean density) {
      IExpr y = F.Divide(F.Subtract(F.Slot1, shift), scale);
      // with symbolic bounds the expanded polynomials would be much longer than the sums
      boolean expand = shift.isNumber() && scale.isNumber();
      IASTAppendable branches = F.ListAlloc(n + 1);
      if (!density || n > 1) {
        // for n == 1 the density 0 left of the support is the default value of the Piecewise
        branches.append(F.list(F.C0, F.Less(F.Slot1, shift)));
      }
      for (int j = 0; j < n; j++) {
        IExpr value = density ? F.Divide(densityBranch(n, j, y), scale)
            : distributionBranch(n, j, y, expand);
        branches.append(F.list(value, branchCondition(n, j, shift, scale)));
      }
      return F.Function(F.Piecewise(branches, density ? F.C0 : F.C1));
    }

    /**
     * The piecewise density or distribution function of <code>UniformSumDistribution(n)</code> as a
     * pure function, or {@link F#NIL} if <code>n</code> is not an integer from <code>1</code> to
     * {@link #MAX_PIECEWISE_TERMS}.
     */
    private static @AllowNIL IExpr piecewiseFunction(IAST dist, boolean density) {
      IExpr[] p = parameters(dist);
      if (p != null && p[1].isZero() && p[2].isOne()) {
        int n = p[0].toIntDefault();
        if (n > 0 && n <= MAX_PIECEWISE_TERMS) {
          return irwinHallFunction(n, F.C0, F.C1, density);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr function = piecewiseFunction(dist, false);
      return function.isPresent() ? callFunction(function, k) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return ast.isAST1() ? F.binaryAST2(S.UniformSumDistribution, ast.arg1(), F.list(F.C0, F.C1))
          : F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        if (p[1].isZero() && p[2].isOne()) {
          // n/2
          return F.Divide(p[0], F.C2);
        }
        // ((a + b)*n)/2
        return F.Divide(F.Times(F.Plus(p[1], p[2]), p[0]), F.C2);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null ? mean(dist) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        return F.And(F.Greater(p[0], F.C0), F.Less(p[1], p[2]));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr function = piecewiseFunction(dist, true);
      return function.isPresent() ? callFunction(function, k) : F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        if (p[1].isZero() && p[2].isOne()) {
          // n/12
          return F.Divide(p[0], F.ZZ(12));
        }
        // ((b - a)^2*n)/12
        return F.Divide(F.Times(F.Sqr(F.Subtract(p[2], p[1])), p[0]), F.ZZ(12));
      }
      return F.NIL;
    }
  }


  /**
   * <code>BatesDistribution(n)</code> or <code>BatesDistribution(n, {min, max})</code> - the
   * distribution of the mean of <code>n</code> variables uniformly distributed on
   * <code>[min, max]</code>. <code>BatesDistribution(n)</code> is on <code>[0, 1]</code>.
   *
   * <p>
   * The mean of <code>n</code> uniform variables on <code>[min, max]</code> is
   * <code>min + (max - min)*y/n</code> for the Irwin-Hall distributed sum <code>y</code> of
   * <code>n</code> variables uniform on <code>[0, 1]</code>, so the density and the distribution
   * function are the ones of <code>UniformSumDistribution(n)</code>, rescaled.
   * </p>
   */
  private static final class BatesDistribution extends AbstractEvaluator implements ICDF,
      ICentralMoment, IContinuousDistribution, IPDF, IRandomVariate, IStatistics {

    /**
     * <code>{n, min, max}</code> or <code>null</code> if the arguments don't match or the numeric
     * bounds don't satisfy <code>min &lt; max</code>. The arguments have the same form as the ones
     * of <code>UniformSumDistribution</code>.
     */
    private static IExpr[] parameters(IAST dist) {
      IExpr[] p = UniformSumDistribution.parameters(dist);
      return p != null && !isReversed(p[1], p[2]) ? p : null;
    }

    /** Whether the bounds <code>min, max</code> are numbers and <code>min</code> isn't less. */
    private static boolean isReversed(IExpr min, IExpr max) {
      return min.isReal() && max.isReal() && !min.lessThan(max).isTrue();
    }

    /**
     * The piecewise density or distribution function as a pure function, or {@link F#NIL} if
     * <code>n</code> is not an integer from <code>1</code> to
     * {@link UniformSumDistribution#MAX_PIECEWISE_TERMS}.
     */
    private static @AllowNIL IExpr piecewiseFunction(IAST dist, boolean density) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        int n = p[0].toIntDefault();
        if (n > 0 && n <= UniformSumDistribution.MAX_PIECEWISE_TERMS) {
          // the support [min, max] is split into n pieces of length (max - min)/n
          IExpr scale = EvalEngine.get().evaluate(F.Divide(F.Subtract(p[2], p[1]), F.ZZ(n)));
          return UniformSumDistribution.irwinHallFunction(n, p[1], scale, density);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr function = piecewiseFunction(dist, false);
      return function.isPresent() ? callFunction(function, k) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr order, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null && order.isInteger() && !order.isNegative()) {
        if (order.isZero()) {
          return F.C1;
        }
        if (((IInteger) order).isOdd()) {
          // the distribution is symmetric about its mean
          return F.C0;
        }
        IExpr n = p[0];
        IExpr width = F.Subtract(p[2], p[1]);
        switch (order.toIntDefault()) {
          case 2:
            return variance(dist);
          case 4:
            // ((max - min)^4*(5*n - 2))/(240*n^3), from the fourth central moment
            // n/80 + n*(n - 1)/48 of the Irwin-Hall sum
            return F.Divide(F.Times(F.Power(width, F.C4), F.Plus(F.Times(F.C5, n), F.CN2)),
                F.Times(F.ZZ(240), F.Power(n, F.C3)));
          default:
            break;
        }
      }
      return F.NIL;
    }

    @Override
    public IAST checkParameters(IAST dist) {
      // the unchecked parameters, to report reversed bounds
      IExpr[] p = UniformSumDistribution.parameters(dist);
      if (p != null) {
        IExpr n = p[0];
        if (n.isNumber() && !(n.isInteger() && n.isPositive())) {
          // Parameter `1` at position `2` in `3` is expected to be a positive integer.
          Errors.printMessage(S.BatesDistribution, "pintprm", F.list(n, F.C1, dist),
              EvalEngine.get());
          return F.NIL;
        }
        IExpr min = p[1];
        IExpr max = p[2];
        if (isReversed(min, max)) {
          // Parameter `1` at position `2` in `3` is expected to be less than `4`.
          Errors.printMessage(S.BatesDistribution, "lss",
              F.List(min, F.List(F.C2, F.C1), dist, max), EvalEngine.get());
          return F.NIL;
        }
        return dist;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null && p[0].isOne()) {
        // the mean of one variable is UniformDistribution({min, max}); no closed form for n > 1
        IAST uniform = F.unaryAST1(S.UniformDistribution, F.list(p[1], p[2]));
        IExpr quantile = engine.evaluate(k.isPresent() ? F.binaryAST2(S.InverseCDF, uniform, k)
            : F.unaryAST1(S.InverseCDF, uniform));
        return quantile.isAST(S.InverseCDF) ? F.NIL : quantile;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        // 3 - 6/(5*n)
        return F.Subtract(F.C3, F.Divide(F.C6, F.Times(F.C5, p[0])));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        // (min + max)/2
        return F.Times(F.C1D2, F.Plus(p[1], p[2]));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return mean(dist);
    }

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr order) {
      int k = order.toIntDefault();
      if (parameters(dist) != null && k >= 0 && k <= 4) {
        // Sum(Binomial(k, i)*mean^(k - i)*CentralMoment(i), {i, 0, k})
        IExpr mean = mean(dist);
        IASTAppendable sum = F.PlusAlloc(k + 1);
        for (int i = 0; i <= k; i++) {
          IExpr centralMoment = centralMoment(dist, F.ZZ(i), EvalEngine.get());
          if (centralMoment.isNIL()) {
            return F.NIL;
          }
          // the zeroth power is 1 also for a mean of 0, where Power(0, 0) is Indeterminate
          sum.append(F.Times(F.Binomial(F.ZZ(k), F.ZZ(i)),
              i == k ? F.C1 : F.Power(mean, F.ZZ(k - i)), centralMoment));
        }
        return sum;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        return F.And(F.Element(p[0], S.Integers), F.Greater(p[0], F.C0), F.Less(p[1], p[2]));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr function = piecewiseFunction(dist, true);
      return function.isPresent() ? callFunction(function, k) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        // see exception handling in RandomVariate() function
        int n = p[0].toIntDefault();
        double min = p[1].evalfNaN();
        double max = p[2].evalfNaN();
        if (n > 0 && min < max && Double.isFinite(max - min)) {
          EvalEngine engine = EvalEngine.get();
          double[] vector = new double[size];
          for (int i = 0; i < size; i++) {
            engine.checkTimeLimit();
            double sum = 0.0;
            for (int j = 0; j < n; j++) {
              // one variate of a large n takes long by itself
              if ((j & 0x3FF) == 0x3FF) {
                engine.checkTimeLimit();
              }
              sum += random.nextDouble();
            }
            vector[i] = min + (max - min) * (sum / n);
          }
          return new ASTRealVector(vector, false);
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      // symmetric about the mean
      return parameters(dist) != null ? F.C0 : F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        // (max - min)^2/(12*n)
        return F.Divide(F.Sqr(F.Subtract(p[2], p[1])), F.Times(F.ZZ(12), p[0]));
      }
      return F.NIL;
    }
  }


  /**
   * <code>HypoexponentialDistribution({lambda1, lambda2, ...})</code> - the distribution of a sum
   * of independent exponentially distributed variables with the given rates.
   */
  private static final class HypoexponentialDistribution extends AbstractEvaluator
      implements IContinuousDistribution, IStatistics, IPDF, ICDF, IRandomVariate {

    /** The relative difference below which two machine rates are taken as equal. */
    private static final double CLOSE_RATES = 1.0e-8;

    /** The list of rates, or <code>null</code> if the argument is not a list of rates. */
    private static IAST rates(IAST dist) {
      if (dist.isAST1() && dist.arg1().isList() && dist.arg1().size() > 1) {
        return (IAST) dist.arg1();
      }
      return null;
    }

    /** By the exact sign of a real number, numerically for a constant such as <code>-Pi</code>. */
    private static boolean isNotPositive(IExpr rate) {
      if (rate.isReal()) {
        return !rate.isPositive();
      }
      return rate.isNumericFunction() && !(rate.evalfNaN() > 0.0);
    }

    /** Whether two numeric rates are one rate, at least one of them being inexact. */
    private static boolean isSameRate(IExpr a, IExpr b) {
      if (!a.isNumericFunction() || !b.isNumericFunction()) {
        return false;
      }
      if (EvalEngine.get().evaluate(F.Subtract(a, b)).isZero()) {
        return true;
      }
      if (!a.isMachineNumber() && !b.isMachineNumber()) {
        return false;
      }
      double value = a.evalfNaN();
      return Math.abs(b.evalfNaN() - value) <= CLOSE_RATES * Math.abs(value);
    }

    /**
     * The rates as machine numbers if all are numbers which stay positive, otherwise the rates.
     * Close exact rates are one rate then, where the large terms of their partial fractions would
     * cancel in machine arithmetic.
     */
    private static IAST machineRates(IAST rates, EvalEngine engine) {
      if (!rates.forAll(r -> r.isNumericFunction() && r.evalfNaN() > 0.0)) {
        return rates;
      }
      return rates.map(r -> engine.evaluate(F.N(r)), 1);
    }

    /** Whether an argument, or an element of a list argument, is a machine number. */
    private static boolean isMachineArgument(IExpr x) {
      return x.isPresent()
          && (x.isMachineNumber() || (x.isList() && ((IAST) x).exists(v -> v.isMachineNumber())));
    }

    /** The rates, or <code>null</code> if one of them is a number which is not positive. */
    private static IAST positiveRates(IAST dist) {
      IAST rates = rates(dist);
      return rates == null || rates.exists(r -> isNotPositive(r)) ? null : rates;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    /**
     * The survival function and the density from the partial fractions of the Laplace transform
     * <code>Product(lambda_i/(s+lambda_i))</code>. With the distinct rates <code>r_i</code> of the
     * multiplicities <code>m_i</code> and
     * <code>g_i(s) = r_i^m_i*Product((r_j/(s+r_j))^m_j, j != i)</code> the coefficient of
     * <code>1/(s+r_i)^k</code> is <code>c = D(g_i, {s, m_i-k})/(m_i-k)!</code> at
     * <code>s = -r_i</code>. Its part of the density is
     * <code>c*x^(k-1)*E^(-r_i*x)/(k-1)!</code>, of the survival function
     * <code>c*E^(-r_i*x)*Sum((r_i*x)^j/j!, {j, 0, k-1})/r_i^k</code>.
     *
     * @return <code>{survival, density}</code> at <code>x</code>
     */
    private static IExpr[] survivalAndDensity(IAST rates, IExpr x) {
      EvalEngine engine = EvalEngine.get();
      java.util.Map<IExpr, Integer> multiplicities = multiplicities(rates);
      ISymbol s = F.Dummy("s");
      IASTAppendable survival = F.PlusAlloc(rates.argSize());
      IASTAppendable density = F.PlusAlloc(rates.argSize());
      for (java.util.Map.Entry<IExpr, Integer> entry : multiplicities.entrySet()) {
        IExpr rate = entry.getKey();
        int multiplicity = entry.getValue();
        IASTAppendable g = F.TimesAlloc(multiplicities.size());
        g.append(F.Power(rate, F.ZZ(multiplicity)));
        multiplicities.forEach((other, m) -> {
          if (!other.equals(rate)) {
            g.append(F.Power(F.Divide(other, F.Plus(s, other)), F.ZZ(m)));
          }
        });
        IExpr derivative = g.oneIdentity1();
        IExpr decay = F.Exp(F.Times(F.CN1, rate, x));
        for (int k = multiplicity; k >= 1; k--) {
          if (k < multiplicity) {
            derivative = engine.evaluate(F.D(derivative, s));
          }
          IExpr coefficient = engine.evaluate(F.Divide(
              F.subst(derivative, s, F.Negate(rate)), F.Factorial(F.ZZ(multiplicity - k))));
          if (coefficient.isZero()) {
            continue;
          }
          density.append(F.Divide(F.Times(coefficient, F.Power(x, F.ZZ(k - 1)), decay),
              F.Factorial(F.ZZ(k - 1))));
          IASTAppendable sum = F.PlusAlloc(k);
          for (int j = 0; j < k; j++) {
            sum.append(F.Divide(F.Power(F.Times(rate, x), F.ZZ(j)), F.Factorial(F.ZZ(j))));
          }
          survival.append(F.Times(coefficient, F.Power(rate, F.ZZ(-k)), decay,
              sum.oneIdentity0()));
          engine.checkTimeLimit();
        }
      }
      return new IExpr[] {survival.oneIdentity0(), density.oneIdentity0()};
    }

    /**
     * The distinct rates with their numbers of occurrences. With an inexact rate the numeric rates
     * are compared by value, and the inexact one stands for those equal to it; machine numbers
     * closer than {@link #CLOSE_RATES} are one rate, since the partial fractions divide by their
     * difference.
     */
    private static java.util.Map<IExpr, Integer> multiplicities(IAST rates) {
      boolean inexact = rates.exists(r -> r.isInexactNumber());
      java.util.List<IExpr> ordered = new java.util.ArrayList<>(rates.argSize());
      for (IExpr rate : rates) {
        ordered.add(rate);
      }
      if (inexact) {
        // the inexact rates first, they become the keys
        ordered.sort(java.util.Comparator.comparing(r -> !r.isInexactNumber()));
      }
      java.util.Map<IExpr, Integer> multiplicities = new java.util.LinkedHashMap<>();
      for (IExpr rate : ordered) {
        IExpr key = rate;
        if (inexact) {
          for (IExpr other : multiplicities.keySet()) {
            if (isSameRate(other, rate)) {
              key = other;
              break;
            }
          }
        }
        multiplicities.merge(key, 1, Integer::sum);
      }
      return multiplicities;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr x, EvalEngine engine) {
      IAST rates = positiveRates(dist);
      if (rates == null) {
        return F.NIL;
      }
      if (isMachineArgument(x)) {
        rates = machineRates(rates, engine);
      }
      IExpr density = survivalAndDensity(rates, F.Slot1)[1];
      return callFunction(
          F.Function(F.Piecewise(F.list(F.list(density, F.Greater(F.Slot1, F.C0))), F.C0)), x);
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
      IAST rates = positiveRates(dist);
      if (rates == null) {
        return F.NIL;
      }
      if (isMachineArgument(x)) {
        rates = machineRates(rates, engine);
      }
      IExpr distribution = F.Expand(F.Subtract(F.C1, survivalAndDensity(rates, F.Slot1)[0]));
      return callFunction(F.Function(
          F.Piecewise(F.list(F.list(distribution, F.Greater(F.Slot1, F.C0))), F.C0)), x);
    }

    /** The quantile of a probability, by bisection of the CDF for numeric rates. */
    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr q, EvalEngine engine) {
      IAST rates = positiveRates(dist);
      if (rates == null || !q.isReal() || !rates.forAll(r -> r.isReal() && r.isPositive())) {
        return F.NIL;
      }
      double probability = q.evalf();
      if (!(probability > 0.0 && probability < 1.0)) {
        return F.NIL;
      }
      IExpr survival =
          engine.evaluate(F.N(survivalAndDensity(machineRates(rates, engine), F.Slot1)[0]));
      double quantile = ClosedFormDistributions.bisectQuantile(
          t -> t <= 0.0 ? 0.0
              : 1.0 - engine.evaluate(F.subst(survival, F.Slot1, F.num(t))).evalfNaN(),
          probability, engine);
      return Double.isNaN(quantile) ? F.NIL : F.num(quantile);
    }

    /** A sum of exponential samples. */
    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      IAST rates = positiveRates(dist);
      if (rates == null) {
        return F.NIL;
      }
      double[] lambda = new double[rates.argSize()];
      for (int i = 0; i < lambda.length; i++) {
        lambda[i] = rates.get(i + 1).evalfNaN();
        if (!(lambda[i] > 0.0) || Double.isInfinite(lambda[i])) {
          return F.NIL;
        }
      }
      double[] samples = new double[size];
      for (int j = 0; j < size; j++) {
        for (double l : lambda) {
          samples[j] -= Math.log1p(-random.nextDouble()) / l;
        }
        EvalEngine.get().checkTimeLimit();
      }
      return ClosedFormDistributions.reals(samples);
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IAST rates = positiveRates(dist);
      // Sum(1/lambda_i)
      return rates != null ? rates.map(S.Plus, x -> F.Power(x, F.CN1)) : F.NIL;
    }

    /**
     * The median is the solution of <code>SurvivalFunction(x) == 1/2</code>. With
     * <code>u == E^(-x)</code> the survival function <code>Sum(c_i*E^(-lambda_i*x))</code> becomes
     * a polynomial in <code>u</code> whenever all rates are integers, so the median can be solved
     * for exactly.
     */
    @Override
    public @AllowNIL IExpr median(IAST dist) {
      IAST rates = positiveRates(dist);
      if (rates == null) {
        return F.NIL;
      }
      for (int i = 1; i < rates.size(); i++) {
        if (!rates.get(i).isInteger() || !rates.get(i).isPositive()) {
          return F.NIL;
        }
      }
      EvalEngine engine = EvalEngine.get();
      ISymbol u = F.Dummy("u");
      // SurvivalFunction == Sum(Product(l_j/(l_j - l_i), j != i)*u^l_i)
      IASTAppendable survival = F.PlusAlloc(rates.argSize());
      for (int i = 1; i < rates.size(); i++) {
        IExpr rate = rates.get(i);
        IASTAppendable coefficient = F.TimesAlloc(rates.argSize());
        for (int j = 1; j < rates.size(); j++) {
          if (j != i) {
            IExpr other = rates.get(j);
            if (other.equals(rate)) {
              // repeated rates need a different partial fraction decomposition
              return F.NIL;
            }
            coefficient.append(F.Divide(other, F.Subtract(other, rate)));
          }
        }
        survival.append(F.Times(coefficient, F.Power(u, rate)));
      }
      IExpr solutions = engine.evaluate(F.SolveDistinct(F.Equal(survival, F.C1D2), u));
      if (!solutions.isListOfLists()) {
        return F.NIL;
      }
      IExpr median = F.NIL;
      for (int i = 1; i < solutions.size(); i++) {
        IAST rule = (IAST) solutions.getAt(i);
        if (!rule.isAST1() || !rule.arg1().isRuleAST()) {
          return F.NIL;
        }
        IExpr root = rule.arg1().second();
        IExpr numeric = engine.evaluate(F.N(root));
        if (!numeric.isReal()) {
          continue;
        }
        double value = numeric.evalfNaN();
        if (Double.isNaN(value) || value <= 0.0 || value >= 1.0) {
          continue;
        }
        if (median.isPresent()) {
          // not a unique root in (0, 1): don't guess
          return F.NIL;
        }
        // u == E^(-median)
        median = engine.evaluate(F.Negate(F.Log(root)));
      }
      return median;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      IAST rates = rates(dist);
      return rates != null ? rates.map(S.And, x -> F.Greater(x, F.C0)) : F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IAST rates = positiveRates(dist);
      // Sum(1/lambda_i^2)
      return rates != null ? rates.map(S.Plus, x -> F.Power(x, F.CN2)) : F.NIL;
    }
  }


  /**
   * <code>GaussianOrthogonalMatrixDistribution([sigma,] n)</code> and
   * <code>GaussianUnitaryMatrixDistribution([sigma,] n)</code> - the Gaussian ensembles of
   * <code>n x n</code> random matrices with the default scale <code>sigma = 1</code>.
   *
   * <p>
   * A sample of the orthogonal ensemble is a real symmetric matrix and a sample of the unitary
   * ensemble a Hermitian matrix. The diagonal entries are real and normally distributed with
   * variance <code>sigma^2</code>. The entries above the diagonal have variance
   * <code>sigma^2/2</code>; for the unitary ensemble the real and the imaginary part each have
   * variance <code>sigma^2/2</code>.
   */
  private static final class GaussianMatrixEnsemble extends AbstractEvaluator
      implements IDistribution, IRandomVariate {

    /** <code>true</code> for the unitary (Hermitian) ensemble. */
    private final boolean unitary;

    GaussianMatrixEnsemble(boolean unitary) {
      this.unitary = unitary;
    }

    /** The scale parameter <code>sigma</code>, the default <code>1</code> for one argument. */
    private static IExpr scale(IAST dist) {
      return dist.isAST2() ? dist.arg1() : F.C1;
    }

    /** The matrix size <code>n</code> is the last argument. */
    private static IExpr size(IAST dist) {
      return dist.isAST2() ? dist.arg2() : dist.arg1();
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        // the default scale 1
        return F.binaryAST2(ast.head(), F.C1, ast.arg1());
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST1() || dist.isAST2()) {
        int n = size(dist).toIntDefault();
        if (n > 0) {
          return F.constantArray(F.C0, n, n);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST1() || dist.isAST2()) {
        IExpr n = size(dist);
        return F.And(F.Greater(scale(dist), F.C0), F.Element(n, S.Integers),
            F.Greater(n, F.C0));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (!dist.isAST1() && !dist.isAST2()) {
        return F.NIL;
      }
      int n = size(dist).toIntDefault();
      double sigma = scale(dist).evalfNaN();
      if (n <= 0 || !(sigma > 0.0) || Double.isInfinite(sigma)) {
        return F.NIL;
      }
      long total = (long) size * n * n;
      if (total >= Config.MAX_AST_SIZE) {
        ASTElementLimitExceeded.throwIt(total);
      }
      // standard deviation of the (real and imaginary parts of the) off-diagonal entries
      final double offDiagonal = sigma / Math.sqrt(2.0);
      IASTAppendable result = F.ListAlloc(size);
      for (int k = 0; k < size; k++) {
        IExpr[][] matrix = new IExpr[n][n];
        for (int i = 0; i < n; i++) {
          matrix[i][i] = F.num(sigma * random.nextGaussian());
          for (int j = i + 1; j < n; j++) {
            double re = offDiagonal * random.nextGaussian();
            if (unitary) {
              double im = offDiagonal * random.nextGaussian();
              matrix[i][j] = F.complexNum(re, im);
              matrix[j][i] = F.complexNum(re, -im);
            } else {
              IExpr entry = F.num(re);
              matrix[i][j] = entry;
              matrix[j][i] = entry;
            }
          }
        }
        IASTAppendable rows = F.ListAlloc(n);
        for (int i = 0; i < n; i++) {
          rows.append(F.List(matrix[i]));
        }
        result.append(rows);
      }
      return result;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  /** Test if <code>expr</code> is a number of arbitrary precision, not a machine number. */
  private static boolean isArbitraryPrecision(IExpr expr) {
    return expr.isInexactNumber() && !expr.isMachineNumber();
  }

}
